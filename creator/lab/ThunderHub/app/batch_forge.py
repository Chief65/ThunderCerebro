"""
Motor de Creacion en Masa (Batch Forge) — Micro-Lotes Estrictos de 5 Disenos.
Regla obligatoria del Sr Ramos:
- Genera EXACTAMENTE 5 disenos por ronda usando 1 sola llamada Compact-DSL + Prefix Caching.
- SE DETIENE OBLIGATORIAMENTE en 'awaiting_validation' hasta que el Sr Ramos valide y pulse Continuar.
- Cada ronda nueva (+5) inyecta lo aprobado y lo descartado de la ronda previa para mejorar al vuelo.
"""
from __future__ import annotations

import json
import time
from typing import Any

from . import config, creator_pipeline, creator_registry, creator_validators, db, gemini_client, session_engine

ROUND_SIZE = config.BATCH_ROUND_SIZE  # 5 fijo

DIVERSITY_AXES: dict[str, list[dict[str, str]]] = {
    "menus": [
        {"slot": "1", "angle": "Clasico simetrico de 4 filas (size 36), fila 3 libre, lectura ultrarapida"},
        {"slot": "2", "angle": "Dashboard amplio de 6 filas (size 54) con bloque de cabecera + zona central limpia"},
        {"slot": "3", "angle": "Diseno enfocado a progresion visual por hitos / estados (bloqueado -> listo -> reclamado)"},
        {"slot": "4", "angle": "Variante con textura custom ItemsAdder (textured: true) + fallback Bedrock automatico"},
        {"slot": "5", "angle": "Enfoque minimalista de alto impacto visual pensado especialmente para jugadores movil Bedrock"},
    ],
    "items": [
        {"slot": "1", "angle": "Rareza RARA o EPICA — utilidad constante y sinergia clara sin complejidad excesiva"},
        {"slot": "2", "angle": "Rareza EPICA — mecanica de acumulacion o carga (cada N golpes / marca tactica)"},
        {"slot": "3", "angle": "Rareza MITICA — riesgo/recompensa en PvP o Mazmorras con cooldown equilibrado"},
        {"slot": "4", "angle": "Rareza DIVINA — progresion horizontal endgame (utilidad unica, sin romper topes Sharp/Prot)"},
        {"slot": "5", "angle": "Enfoque defensivo o de soporte/utilidad (escudo, armadura o reliquia tactica)"},
    ],
    "lores": [
        {"slot": "1", "angle": "Tono tecnico-epico conciso (datos claros + 2 lineas de historia fisica concreta)"},
        {"slot": "2", "angle": "Tono oscuro/misterioso estilo mazmorra antigua THUNDERVERSE"},
        {"slot": "3", "angle": "Tono heroico/solar vibrante (ideal rarezas DIVINA o eventos de temporada)"},
        {"slot": "4", "angle": "Voz seca y practica de artesano/herrero o mercader astuto (cero adornos vacios)"},
        {"slot": "5", "angle": "Ultra-compacto de alto impacto (maximo 32 chars/linea, perfecto para Bedrock movil)"},
    ],
}


def get_batch_detail(batch_id: int) -> dict[str, Any] | None:
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM creator_batch_jobs WHERE id=?", (batch_id,)).fetchone()
        if not row:
            return None
        b = dict(row)
        b["seed_examples"] = json.loads(b.get("seed_examples_json") or "[]")
        b["history_notes"] = json.loads(b.get("history_notes_json") or "[]")
        arts = []
        for a in conn.execute(
            "SELECT * FROM creator_artifacts WHERE batch_job_id=? ORDER BY round_num DESC, id ASC",
            (batch_id,),
        ).fetchall():
            ad = dict(a)
            ad["dsl"] = json.loads(ad.get("compact_dsl_json") or "{}")
            ad["preview"] = json.loads(ad.get("preview_json") or "{}")
            ad["validator_report"] = json.loads(ad.get("validator_report_json") or "{}")
            fb = conn.execute(
                "SELECT verdict, soma_json, reason_tags_json, comment FROM creator_feedback WHERE artifact_id=? ORDER BY id DESC LIMIT 1",
                (ad["id"],),
            ).fetchone()
            ad["feedback"] = {
                "verdict": fb["verdict"],
                "soma": json.loads(fb["soma_json"] or "{}"),
                "reason_tags": json.loads(fb["reason_tags_json"] or "[]"),
                "comment": fb["comment"],
            } if fb else None
            arts.append(ad)

        cur_round_arts = [x for x in arts if x["round_num"] == b["round_num"]]
        b["artifacts"] = arts
        b["current_round_artifacts"] = cur_round_arts
        b["current_round_pending"] = sum(1 for x in cur_round_arts if x["triage_state"] == "pending")
        b["current_round_validated"] = len(cur_round_arts) - b["current_round_pending"]
        in_t = max(1, int(b["total_input_tokens"] or 0))
        b["cache_hit_pct"] = round((int(b["total_cached_tokens"] or 0) * 100.0) / in_t, 1) if b["total_input_tokens"] else 0.0
        b["reject_tags_catalog"] = creator_registry.REJECT_TAGS.get(b["creator_slug"], [])
        pjob = conn.execute(
            "SELECT id, job_type, status, created_at FROM creator_session_jobs WHERE target_id=? AND job_type IN ('batch_start','batch_continue') AND status='pending' ORDER BY id DESC LIMIT 1",
            (batch_id,),
        ).fetchone()
        b["pending_session_job"] = dict(pjob) if pjob else None
        return b


def list_batch_jobs(creator_slug: str | None = None, limit: int = 20) -> list[dict[str, Any]]:
    with db.db_session() as conn:
        if creator_slug:
            rows = conn.execute(
                "SELECT * FROM creator_batch_jobs WHERE creator_slug=? ORDER BY updated_at DESC LIMIT ?",
                (creator_slug, limit),
            ).fetchall()
        else:
            rows = conn.execute("SELECT * FROM creator_batch_jobs ORDER BY updated_at DESC LIMIT ?", (limit,)).fetchall()
    return [dict(r) for r in rows]


def apply_batch_round_response(
    *,
    batch_id: int,
    round_num: int,
    prefix_hash: str,
    data: Any,
    model_used: str = "sesion-jordan",
    usage: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Compila y valida 0-token los 5 disenos recibidos (de Sesion o Gemini) y PAUSA obligatoriamente en awaiting_validation."""
    batch = get_batch_detail(batch_id)
    if not batch:
        raise ValueError(f"Batch #{batch_id} no encontrado.")
    creator_slug = batch["creator_slug"]
    modality = batch["modality"]

    designs = data.get("designs") if isinstance(data, dict) else (data if isinstance(data, list) else [])
    if not isinstance(designs, list) or not designs:
        raise gemini_client.GeminiError("La respuesta no contiene la lista 'designs' de 5 elementos.", 502)

    # Regla inmutable del Sr Ramos: exactamente 5 disenos por tanda
    designs = designs[:ROUND_SIZE]
    u = usage or {}
    now = int(time.time())

    with db.db_session() as conn:
        inserted = 0
        for idx, dsl in enumerate(designs, 1):
            if not isinstance(dsl, dict):
                continue
            compiled_yaml, preview = creator_validators.compile_artifact(creator_slug, dsl, modality)
            val_report = creator_validators.validate_artifact(creator_slug, dsl, compiled_yaml, preview)
            art_title = str(dsl.get("title") or dsl.get("name") or f"Diseno R{round_num}-{idx}")[:120]
            conn.execute(
                """
                INSERT INTO creator_artifacts
                (batch_job_id, round_num, creator_slug, variant_label, title,
                 compact_dsl_json, compiled_output, preview_json, validator_report_json, triage_state, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'pending', ?)
                """,
                (
                    batch_id,
                    round_num,
                    creator_slug,
                    f"R{round_num}-#{idx}",
                    art_title,
                    json.dumps(dsl, ensure_ascii=False),
                    compiled_yaml,
                    json.dumps(preview, ensure_ascii=False),
                    json.dumps(val_report, ensure_ascii=False),
                    now,
                ),
            )
            inserted += 1

        conn.execute(
            """
            UPDATE creator_batch_jobs
            SET status = 'awaiting_validation',
                round_num = ?,
                prefix_sha256 = ?,
                total_generated = total_generated + ?,
                total_input_tokens = total_input_tokens + ?,
                total_cached_tokens = total_cached_tokens + ?,
                total_output_tokens = total_output_tokens + ?,
                last_error = '',
                updated_at = ?
            WHERE id = ?
            """,
            (
                round_num,
                prefix_hash or batch.get("prefix_sha256") or "",
                inserted,
                int(u.get("input_tokens") or 0),
                int(u.get("cached_tokens") or 0),
                int(u.get("output_tokens") or 0),
                now,
                batch_id,
            ),
        )
    if u:
        creator_registry.record_token_usage(
            creator_slug,
            int(u.get("input_tokens") or 0),
            int(u.get("cached_tokens") or 0),
            int(u.get("output_tokens") or 0),
        )
    creator_registry.recompute_mastery_metrics(creator_slug)
    return get_batch_detail(batch_id)  # type: ignore[return-value]


async def _generate_round_of_5(
    *,
    batch_id: int,
    creator_slug: str,
    modality: str,
    topic_brief: str,
    seed_examples: list[str],
    round_num: int,
    prior_titles: list[str],
    live_feedback_summary: str,
    steer_note: str,
) -> None:
    """Ejecuta 1 sola llamada Gemini ultra-optimizada (Compact DSL x5 + Prefix Cache) y congela en awaiting_validation."""
    system_prefix, prefix_hash, _ = creator_registry.build_static_prefix(
        creator_slug, modality=modality, extra_seed_examples=seed_examples
    )
    axes = DIVERSITY_AXES.get(creator_slug, DIVERSITY_AXES["lores"])
    item_schema = creator_pipeline.DSL_SCHEMA_GUIDES[creator_slug]

    avoid_block = f"- NO repetir titulos ni ideas ya generadas: {', '.join(prior_titles[-20:])}" if prior_titles else ""
    fb_block = f"\nAPRENDIZAJE EN VIVO DE RONDAS ANTERIORES (APLICAR YA):\n{live_feedback_summary}" if live_feedback_summary else ""
    steer_block = f"\nAJUSTE DE RUMBO DEL SR RAMOS PARA ESTA RONDA #{round_num}:\n{steer_note}" if steer_note.strip() else ""

    user_prompt = f"""CREACION EN MASA OPTIMIZADA — RONDA #{round_num} (EXACTAMENTE {ROUND_SIZE} DISENOS).

TEMA / ENCARGO:
- Creador: {creator_slug}
- Modalidad: {modality}
- Objetivo: {topic_brief}
{avoid_block}
{fb_block}
{steer_block}

MATRIZ DE DIVERSIDAD ORTOGONAL (obligatorio que cada uno de los {ROUND_SIZE} disenos siga su eje):
{json.dumps(axes, ensure_ascii=False, indent=2)}

FORMATO DE CADA ELEMENTO DENTRO DE "designs":
{item_schema}

Devuelve SOLO JSON valido con esta raiz:
{{
  "designs": [ ...exactamente {ROUND_SIZE} objetos distintos, uno por eje... ]
}}"""

    with db.db_session() as conn:
        conn.execute(
            "UPDATE creator_batch_jobs SET status='generating', last_error='', updated_at=? WHERE id=?",
            (int(time.time()), batch_id),
        )

    if gemini_client.is_session_mode():
        session_engine.enqueue_job(
            job_type="batch_start" if round_num == 1 else "batch_continue",
            creator_slug=creator_slug,
            target_id=batch_id,
            title=f"Lote #{batch_id} · Ronda #{round_num} (x5 {creator_slug})",
            system_prefix=system_prefix,
            user_prompt=user_prompt,
            meta={"batch_id": batch_id, "round_num": round_num, "prefix_sha256": prefix_hash, "modality": modality},
            created_by="SrRamos",
        )
        return

    try:
        res = await gemini_client.generate_json(
            system_prefix=system_prefix,
            user_prompt=user_prompt,
            tier="fast",
            temperature=0.85,
            max_output_tokens=8192,
            timeout=150,
        )
        apply_batch_round_response(
            batch_id=batch_id,
            round_num=round_num,
            prefix_hash=prefix_hash,
            data=res["data"],
            model_used=res["model"],
            usage=res,
        )
    except Exception as exc:
        with db.db_session() as conn:
            conn.execute(
                "UPDATE creator_batch_jobs SET status='error', last_error=?, updated_at=? WHERE id=?",
                (str(exc)[:500], int(time.time()), batch_id),
            )
        raise


async def start_batch_session(
    *,
    creator_slug: str,
    title: str,
    topic_brief: str,
    modality: str = "survival",
    seed_examples: list[str] | None = None,
    created_by: str = "SrRamos",
) -> dict[str, Any]:
    """Crea una sesion de Creacion en Masa, genera la Ronda 1 (5 disenos) y PAUSA obligatoriamente."""
    if creator_slug not in ("menus", "items", "lores"):
        raise ValueError(f"Creador '{creator_slug}' no activo en Fase 1 (activos: menus, items, lores).")

    seeds = [s.strip() for s in (seed_examples or []) if s and s.strip()][:3]
    _, prefix_hash, skill_vid = creator_registry.build_static_prefix(
        creator_slug, modality=modality, extra_seed_examples=seeds
    )
    now = int(time.time())
    with db.db_session() as conn:
        cur = conn.execute(
            """
            INSERT INTO creator_batch_jobs
            (creator_slug, skill_version_id, title, modality, topic_brief, seed_examples_json,
             round_num, batch_size, status, prefix_sha256, created_by, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, 1, ?, 'generating', ?, ?, ?, ?)
            """,
            (
                creator_slug,
                skill_vid,
                title[:120],
                modality,
                topic_brief,
                json.dumps(seeds, ensure_ascii=False),
                ROUND_SIZE,
                prefix_hash,
                created_by,
                now,
                now,
            ),
        )
        batch_id = int(cur.lastrowid)

    await _generate_round_of_5(
        batch_id=batch_id,
        creator_slug=creator_slug,
        modality=modality,
        topic_brief=topic_brief,
        seed_examples=seeds,
        round_num=1,
        prior_titles=[],
        live_feedback_summary="",
        steer_note="",
    )
    return get_batch_detail(batch_id)  # type: ignore[return-value]


async def continue_next_round(
    *,
    batch_id: int,
    steer_note: str = "",
    actor: str = "SrRamos",
) -> dict[str, Any]:
    """
    Solo puede dispararse por orden explicita del Sr Ramos tras revisar la tanda actual de 5.
    Inyecta el aprendizaje inmediato de los aprobados/descartados y genera otros 5, volviendo a pausar.
    """
    batch = get_batch_detail(batch_id)
    if not batch:
        raise ValueError("Sesion de creacion en masa no encontrada.")
    if batch["status"] == "stopped":
        raise ValueError("Esta sesion ya fue detenida. Inicia una nueva si deseas generar mas rondas.")
    if batch["status"] == "generating":
        raise ValueError("Ya hay una tanda de 5 generandose en este momento.")
    if batch["current_round_validated"] == 0 and batch["current_round_artifacts"]:
        raise ValueError("Valida al menos 1 diseno de la tanda actual (Oro o Descartar) antes de pedir los siguientes 5.")

    prior_titles = [a["title"] for a in batch["artifacts"]]
    # Construir resumen vivo de que gusto y que fallo en rondas previas
    likes = []
    dislikes = []
    for a in batch["artifacts"]:
        fb = a.get("feedback")
        if not fb:
            continue
        if fb["verdict"] in ("golden", "approved"):
            likes.append(f"APROBADO '{a['title']}': {fb['comment'] or 'Buen encaje ThunderMC'}")
        elif fb["verdict"] == "rejected":
            tags = ", ".join(fb.get("reason_tags") or [])
            dislikes.append(f"RECHAZADO '{a['title']}' [{tags}]: {fb['comment'] or 'Descartado'}")

    live_summary = "\n".join((likes[:6] + dislikes[:8]))
    next_round = int(batch["round_num"]) + 1

    notes = list(batch["history_notes"])
    if steer_note.strip():
        notes.append({"round": next_round, "note": steer_note.strip(), "by": actor, "at": int(time.time())})
        with db.db_session() as conn:
            conn.execute(
                "UPDATE creator_batch_jobs SET history_notes_json=? WHERE id=?",
                (json.dumps(notes, ensure_ascii=False), batch_id),
            )

    await _generate_round_of_5(
        batch_id=batch_id,
        creator_slug=batch["creator_slug"],
        modality=batch["modality"],
        topic_brief=batch["topic_brief"],
        seed_examples=batch["seed_examples"],
        round_num=next_round,
        prior_titles=prior_titles,
        live_feedback_summary=live_summary,
        steer_note=steer_note,
    )
    return get_batch_detail(batch_id)  # type: ignore[return-value]


def stop_batch_session(batch_id: int) -> dict[str, Any]:
    with db.db_session() as conn:
        row = conn.execute("SELECT id FROM creator_batch_jobs WHERE id=?", (batch_id,)).fetchone()
        if not row:
            raise ValueError("Sesion no encontrada.")
        conn.execute(
            "UPDATE creator_batch_jobs SET status='stopped', updated_at=? WHERE id=?",
            (int(time.time()), batch_id),
        )
    return get_batch_detail(batch_id)  # type: ignore[return-value]


def record_artifact_feedback(
    *,
    artifact_id: int,
    verdict: str,
    soma_scores: dict[str, Any] | None = None,
    reason_tags: list[str] | None = None,
    comment: str = "",
    human_diff_text: str = "",
    actor: str = "SrRamos",
) -> dict[str, Any]:
    """Registra validacion HITL sobre un artefacto (de Lote o de Pipeline), actualiza Golden/Anti Bank y Maestria."""
    if verdict not in ("golden", "approved", "rejected"):
        raise ValueError("Veredicto invalido (usa golden, approved o rejected).")

    now = int(time.time())
    tags = [str(t).strip()[:40] for t in (reason_tags or []) if str(t).strip()]
    raw_soma = soma_scores or {}
    soma: dict[str, Any] = {}
    for k, v in raw_soma.items():
        if k == "_scale":
            continue
        if isinstance(v, (int, float)):
            soma[str(k)] = round(max(1.0, min(10.0, float(v))), 1)
    if soma:
        soma["_scale"] = 10

    with db.db_session() as conn:
        art = conn.execute("SELECT * FROM creator_artifacts WHERE id=?", (artifact_id,)).fetchone()
        if not art:
            raise ValueError("Artefacto no encontrado.")
        creator_slug = art["creator_slug"]
        sk = conn.execute("SELECT active_version_id FROM creator_skills WHERE slug=?", (creator_slug,)).fetchone()
        svid = sk["active_version_id"] if sk else None

        # Si el usuario edito directamente el YAML, actualizar tambien el compiled_output
        if human_diff_text.strip() and verdict in ("golden", "approved"):
            conn.execute("UPDATE creator_artifacts SET compiled_output=? WHERE id=?", (human_diff_text, artifact_id))

        conn.execute(
            """
            INSERT INTO creator_feedback
            (artifact_id, creator_slug, skill_version_id, verdict, soma_json, reason_tags_json,
             comment, human_diff_text, created_by, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                artifact_id,
                creator_slug,
                svid,
                verdict,
                json.dumps(soma, ensure_ascii=False),
                json.dumps(tags, ensure_ascii=False),
                comment.strip()[:800],
                human_diff_text[:6000],
                actor,
                now,
            ),
        )
        conn.execute("UPDATE creator_artifacts SET triage_state=? WHERE id=?", (verdict, artifact_id))

        # Si viene de un run de pipeline, marcar el run como completado/aprobado
        if art["run_id"] and verdict in ("golden", "approved"):
            conn.execute("UPDATE creator_runs SET status='approved', updated_at=? WHERE id=?", (now, art["run_id"]))

        # Recalcular contadores del batch si pertenece a uno
        if art["batch_job_id"]:
            bid = art["batch_job_id"]
            app_cnt = conn.execute(
                "SELECT COUNT(*) FROM creator_artifacts WHERE batch_job_id=? AND triage_state IN ('golden', 'approved', 'promoted')",
                (bid,),
            ).fetchone()[0]
            rej_cnt = conn.execute(
                "SELECT COUNT(*) FROM creator_artifacts WHERE batch_job_id=? AND triage_state='rejected'",
                (bid,),
            ).fetchone()[0]
            conn.execute(
                "UPDATE creator_batch_jobs SET total_approved=?, total_rejected=?, updated_at=? WHERE id=?",
                (app_cnt, rej_cnt, now, bid),
            )

        # Auto-promocion al Banco de Ejemplos (Golden o Anti-Ejemplo) — escala oficial 1-10
        num_vals = [float(v) for k, v in soma.items() if k != "_scale" and isinstance(v, (int, float))]
        if verdict == "golden":
            avg_score = round(sum(num_vals) / len(num_vals), 2) if num_vals else 9.5
            payload = (human_diff_text.strip() or art["compact_dsl_json"])[:2400]
            conn.execute(
                """
                INSERT INTO creator_examples
                (creator_slug, kind, title, tags_json, input_brief, output_payload, reason_note, score, created_by, created_at)
                VALUES (?, 'golden', ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    creator_slug,
                    art["title"][:120],
                    json.dumps(tags or [creator_slug], ensure_ascii=False),
                    f"Validado como Oro desde {'Batch #' + str(art['batch_job_id']) if art['batch_job_id'] else 'Run #' + str(art['run_id'])}",
                    payload,
                    comment.strip() or "Aprobado como referencia Oro por Sr Ramos.",
                    avg_score,
                    actor,
                    now,
                ),
            )
        elif verdict == "rejected" and (tags or comment.strip()):
            anti_score = round(sum(num_vals) / len(num_vals), 2) if num_vals else 2.0
            conn.execute(
                """
                INSERT INTO creator_examples
                (creator_slug, kind, title, tags_json, input_brief, output_payload, reason_note, score, created_by, created_at)
                VALUES (?, 'anti', ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    creator_slug,
                    f"Rechazado: {art['title'][:90]}",
                    json.dumps(tags, ensure_ascii=False),
                    "Fallo detectado en validacion HITL",
                    art["compact_dsl_json"][:900],
                    f"Motivos [{', '.join(tags)}]: {comment.strip() or 'No cumple estandar ThunderMC.'}",
                    anti_score,
                    actor,
                    now,
                ),
            )

    metrics = creator_registry.recompute_mastery_metrics(creator_slug)
    return {"ok": True, "artifact_id": artifact_id, "verdict": verdict, "metrics": metrics}


async def promote_batch_artifact_to_pipeline(artifact_id: int, actor: str = "SrRamos") -> dict[str, Any]:
    """Toma un diseno prometedor de una tanda de 5 y lo promueve a Pipeline Pro (Etapas 2 -> 5)."""
    with db.db_session() as conn:
        art = conn.execute("SELECT * FROM creator_artifacts WHERE id=?", (artifact_id,)).fetchone()
        if not art:
            raise ValueError("Artefacto no encontrado.")
        batch = conn.execute("SELECT * FROM creator_batch_jobs WHERE id=?", (art["batch_job_id"],)).fetchone() if art["batch_job_id"] else None
        creator_slug = art["creator_slug"]
        modality = batch["modality"] if batch else "survival"
        sk = conn.execute("SELECT active_version_id FROM creator_skills WHERE slug=?", (creator_slug,)).fetchone()
        svid = sk["active_version_id"] if sk else None

        dsl = json.loads(art["compact_dsl_json"] or "{}")
        sketch_obj = {
            "label": art["variant_label"] or "BATCH",
            "name": art["title"],
            "angle": "Promovido desde Creacion en Masa (tanda validada por Sr Ramos)",
            "summary": str(dsl.get("design_notes") or f"Diseno base promovido: {art['title']}"),
            "seed_dsl": dsl,
        }
        brief = {
            "title": art["title"],
            "prompt": f"Llevar a calidad produccion final este diseno base validado: {art['title']}. Contexto original: {batch['topic_brief'] if batch else ''}",
            "modality": modality,
            "options": {"promoted_from_artifact_id": artifact_id},
            "seed_examples": json.loads(batch["seed_examples_json"] or "[]") if batch else [],
        }
        now = int(time.time())
        cur = conn.execute(
            """
            INSERT INTO creator_runs
            (creator_slug, skill_version_id, title, modality, lane, status, current_stage,
             brief_json, sketches_json, selected_sketch_idx, created_by, created_at, updated_at)
            VALUES (?, ?, ?, ?, 'standard', 'awaiting_sketch_selection', 1, ?, ?, 0, ?, ?, ?)
            """,
            (
                creator_slug,
                svid,
                art["title"],
                modality,
                json.dumps(brief, ensure_ascii=False),
                json.dumps([sketch_obj], ensure_ascii=False),
                actor,
                now,
                now,
            ),
        )
        run_id = int(cur.lastrowid)
        conn.execute(
            "UPDATE creator_artifacts SET triage_state='promoted', promoted_run_id=? WHERE id=?",
            (run_id, artifact_id),
        )

    return await creator_pipeline.continue_from_sketch(
        run_id=run_id,
        sketch_idx=0,
        steer_notes="Pulir y completar este diseno promovido desde la tanda de 5 respetando su concepto ganador.",
        created_by=actor,
    )

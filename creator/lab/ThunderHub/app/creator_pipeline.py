"""
Pipeline Multi-Etapa (6 Etapas con Compuertas HITL, Model Cascading y Grounded Reflexion)
para los Creadores Acertados de ThunderHub.
"""
from __future__ import annotations

import base64
import json
import time
from typing import Any

from . import config, creator_registry, creator_validators, db, gemini_client, security, session_engine

MAX_SECURITY_RETRIES = 2
MAX_VISUAL_RETRIES = 1

DSL_SCHEMA_GUIDES: dict[str, str] = {
    "menus": """Devuelve un JSON con esta estructura EXACTA:
{
  "title": "Nombre corto del menu",
  "menu_title": "&0&l|&r &0Categoria » &#FFF275Nombre",
  "open_command": "comando_snake_case",
  "size": 36 o 54,
  "textured": false o true,
  "design_notes": "Justificacion breve de UX y ergonomia",
  "items": [
    {
      "key": "Clave_Unica",
      "slot": 11,
      "material": "MATERIAL_MC_1_21 o head-%player_name%",
      "name": "&#FFF275Nombre Boton",
      "glow": true o false,
      "amount": 1,
      "lore": ["&8Subtitulo", "", " &8| &fDato: &#FEEB00Valor", "", "&7▶ Click para accion"],
      "commands": ["[sound] UI_BUTTON_CLICK"]
    }
  ]
}""",
    "items": """Devuelve un JSON con esta estructura EXACTA:
{
  "id": "id_snake_case",
  "name": "Nombre sin codigos de color",
  "material": "MATERIAL_MC_1_21 (ej. DIAMOND_SWORD, NETHERITE_CHESTPLATE)",
  "rarity": "SUPER | RARA | EPICA | MITICA | DIVINA | LIMITED",
  "category": "weapon | armor | tool | relic",
  "target_format": "executableitems | itemsadder",
  "tier_target": "Tier y rango objetivo (ej. Tier 3 - Mazmorras 4-6)",
  "attack_damage": 9.5,
  "attack_speed": 1.6,
  "armor": 0,
  "toughness": 0,
  "max_health_bonus": 0,
  "enchantments": {"SHARPNESS": 4, "UNBREAKING": 3},
  "ability": {
    "name": "Nombre Habilidad",
    "trigger": "Cuando se activa (compatible movil Bedrock)",
    "cooldown_seconds": 8,
    "effect": "Efecto concreto y medible",
    "bedrock_friendly": true
  },
  "lore_stats": [" &8| &fDano Base: &#FEEB009.5", " &8| &fCadencia: &f1.6/s"],
  "flavor_lines": ["&7&oLinea 1 <=36 chars visibles", "&7&oLinea 2 <=36 chars visibles"],
  "design_notes": "Justificacion matematica y de balance"
}""",
    "lores": """Devuelve un JSON con esta estructura EXACTA:
{
  "mode": "item_lore | npc_dialogue | quest | tebex",
  "title": "Titulo o Nombre del Item/NPC",
  "npc_name": "Solo si mode=npc_dialogue",
  "rarity": "SUPER | RARA | EPICA | MITICA | DIVINA | LIMITED (o vacio si no aplica)",
  "lines": [
    "Cada linea <= 36 chars visibles en item_lore o <= 70 en npc_dialogue",
    "Usa &8, &f, &#FEEB00, &#FFF275, &7&o"
  ],
  "design_notes": "Enfoque de voz y ritmo"
}""",
}


def _record_stage(
    run_id: int,
    *,
    stage_num: int,
    stage_name: str,
    model_used: str,
    status: str,
    attempt_num: int = 1,
    input_tokens: int = 0,
    cached_tokens: int = 0,
    output_tokens: int = 0,
    latency_ms: int = 0,
    validator_report: dict[str, Any] | None = None,
    output_obj: Any = None,
    error_text: str = "",
) -> int:
    now = int(time.time())
    with db.db_session() as conn:
        cur = conn.execute(
            """
            INSERT INTO creator_run_stages
            (run_id, stage_num, stage_name, model_used, status, attempt_num,
             input_tokens, cached_tokens, output_tokens, latency_ms,
             validator_report_json, output_json, error_text, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                run_id,
                stage_num,
                stage_name,
                model_used,
                status,
                attempt_num,
                int(input_tokens),
                int(cached_tokens),
                int(output_tokens),
                int(latency_ms),
                json.dumps(validator_report or {}, ensure_ascii=False),
                json.dumps(output_obj if output_obj is not None else {}, ensure_ascii=False),
                error_text[:600],
                now,
            ),
        )
        conn.execute(
            """
            UPDATE creator_runs
            SET current_stage = ?,
                total_input_tokens = total_input_tokens + ?,
                total_cached_tokens = total_cached_tokens + ?,
                total_output_tokens = total_output_tokens + ?,
                updated_at = ?
            WHERE id = ?
            """,
            (stage_num, int(input_tokens), int(cached_tokens), int(output_tokens), now, run_id),
        )
        return int(cur.lastrowid)


def get_run_detail(run_id: int) -> dict[str, Any] | None:
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM creator_runs WHERE id=?", (run_id,)).fetchone()
        if not row:
            return None
        r = dict(row)
        r["brief"] = json.loads(r.get("brief_json") or "{}")
        r["sketches"] = json.loads(r.get("sketches_json") or "[]")
        stages = []
        for s in conn.execute(
            "SELECT * FROM creator_run_stages WHERE run_id=? ORDER BY stage_num ASC, attempt_num ASC, id ASC",
            (run_id,),
        ).fetchall():
            sd = dict(s)
            sd["validator_report"] = json.loads(sd.get("validator_report_json") or "{}")
            sd["output"] = json.loads(sd.get("output_json") or "{}")
            stages.append(sd)
        r["stages"] = stages
        art = None
        if r.get("final_artifact_id"):
            arow = conn.execute("SELECT * FROM creator_artifacts WHERE id=?", (r["final_artifact_id"],)).fetchone()
            if arow:
                art = dict(arow)
                art["dsl"] = json.loads(art.get("compact_dsl_json") or "{}")
                art["preview"] = json.loads(art.get("preview_json") or "{}")
                art["validator_report"] = json.loads(art.get("validator_report_json") or "{}")
        r["final_artifact"] = art
        in_t = max(1, int(r["total_input_tokens"] or 0))
        r["cache_hit_pct"] = round((int(r["total_cached_tokens"] or 0) * 100.0) / in_t, 1) if r["total_input_tokens"] else 0.0
        pjob = conn.execute(
            "SELECT id, job_type, status, created_at FROM creator_session_jobs WHERE target_id=? AND job_type LIKE 'pipeline_%' AND status='pending' ORDER BY id DESC LIMIT 1",
            (run_id,),
        ).fetchone()
        r["pending_session_job"] = dict(pjob) if pjob else None
        return r


def list_runs(creator_slug: str | None = None, limit: int = 25) -> list[dict[str, Any]]:
    with db.db_session() as conn:
        if creator_slug:
            rows = conn.execute(
                "SELECT * FROM creator_runs WHERE creator_slug=? ORDER BY updated_at DESC LIMIT ?",
                (creator_slug, limit),
            ).fetchall()
        else:
            rows = conn.execute("SELECT * FROM creator_runs ORDER BY updated_at DESC LIMIT ?", (limit,)).fetchall()
    out = []
    for row in rows:
        d = dict(row)
        d["brief"] = json.loads(d.get("brief_json") or "{}")
        out.append(d)
    return out


def apply_sketches_response(
    *,
    run_id: int,
    data: Any,
    model_used: str = "sesion-jordan",
    usage: dict[str, Any] | None = None,
) -> dict[str, Any]:
    run = get_run_detail(run_id)
    if not run:
        raise ValueError(f"Run #{run_id} no encontrado.")
    u = usage or {}
    sketches = data.get("sketches") if isinstance(data, dict) else (data if isinstance(data, list) else [])
    if not isinstance(sketches, list) or not sketches:
        raise gemini_client.GeminiError("La respuesta no contiene la lista 'sketches' para Etapa 1.", 502)
    sketches = sketches[:4]

    _record_stage(
        run_id,
        stage_num=1,
        stage_name="Sketches Divergentes (Barato)",
        model_used=model_used,
        status="ok",
        input_tokens=int(u.get("input_tokens") or 0),
        cached_tokens=int(u.get("cached_tokens") or 0),
        output_tokens=int(u.get("output_tokens") or 0),
        latency_ms=int(u.get("latency_ms") or 0),
        output_obj={"sketches_count": len(sketches), "sketches": sketches},
    )
    if u:
        creator_registry.record_token_usage(
            run["creator_slug"],
            int(u.get("input_tokens") or 0),
            int(u.get("cached_tokens") or 0),
            int(u.get("output_tokens") or 0),
        )
    with db.db_session() as conn:
        conn.execute(
            "UPDATE creator_runs SET status='awaiting_sketch_selection', sketches_json=?, error_message='', updated_at=? WHERE id=?",
            (json.dumps(sketches, ensure_ascii=False), int(time.time()), run_id),
        )
    return get_run_detail(run_id)  # type: ignore[return-value]


def apply_session_build_response(
    *,
    run_id: int,
    data: Any,
    model_used: str = "sesion-jordan",
) -> dict[str, Any]:
    """Aplica el entregable generado en la sesion de Jordan pasando Etapas 2->3->4->5 con validadores 0-token."""
    run = get_run_detail(run_id)
    if not run:
        raise ValueError(f"Run #{run_id} no encontrado.")
    creator_slug = run["creator_slug"]
    modality = run["modality"]
    sketches = run["sketches"] or []
    sidx = run.get("selected_sketch_idx") or 0
    chosen = sketches[sidx] if 0 <= sidx < len(sketches) else (sketches[0] if sketches else {"label": "PRO", "name": run["title"]})

    if not isinstance(data, dict):
        raise ValueError("La respuesta de construccion debe ser un objeto JSON.")
    dsl = data.get("dsl") if isinstance(data.get("dsl"), dict) else data
    red_team = data.get("red_team") if isinstance(data.get("red_team"), dict) else {"approved": True, "severity": "NONE", "p0_findings": [], "p1_suggestions": []}
    visual_ux = data.get("visual_ux") if isinstance(data.get("visual_ux"), dict) else {"visual_score_10": 9.0, "ux_notes": ["Revisado en sesion local."]}

    t0 = time.perf_counter()
    compiled_yaml, preview = creator_validators.compile_artifact(creator_slug, dsl, modality)
    val_report = creator_validators.validate_artifact(creator_slug, dsl, compiled_yaml, preview)
    e_ms = int((time.perf_counter() - t0) * 1000)

    _record_stage(run_id, stage_num=2, stage_name="Desarrollo Profesional (Sesion)", model_used=model_used, status="ok", validator_report=val_report, output_obj={"dsl": dsl})
    _record_stage(run_id, stage_num=3, stage_name="Bugs, Seguridad & Red Teaming", model_used=f"{model_used}+0tok", status="ok" if val_report.get("passed") else "warn", validator_report=val_report, output_obj=red_team)
    _record_stage(run_id, stage_num=4, stage_name="Pulido Visual & UX", model_used=model_used, status="ok", validator_report=val_report, output_obj=visual_ux)

    now = int(time.time())
    art_title = str(dsl.get("title") or dsl.get("name") or run["title"])[:120]
    with db.db_session() as conn:
        cur = conn.execute(
            """
            INSERT INTO creator_artifacts
            (run_id, round_num, creator_slug, variant_label, title,
             compact_dsl_json, compiled_output, preview_json, validator_report_json, triage_state, created_at)
            VALUES (?, 1, ?, ?, ?, ?, ?, ?, ?, 'pending', ?)
            """,
            (
                run_id,
                creator_slug,
                str(chosen.get("label") or "PRO"),
                art_title,
                json.dumps(dsl, ensure_ascii=False),
                compiled_yaml,
                json.dumps(preview, ensure_ascii=False),
                json.dumps(val_report, ensure_ascii=False),
                now,
            ),
        )
        art_id = int(cur.lastrowid)
        conn.execute(
            "UPDATE creator_runs SET status='awaiting_final_review', final_artifact_id=?, error_message='', updated_at=? WHERE id=?",
            (art_id, now, run_id),
        )

    _record_stage(
        run_id,
        stage_num=5,
        stage_name="Optimizacion & Empaquetado",
        model_used="deterministic",
        status="ok",
        latency_ms=e_ms,
        validator_report=val_report,
        output_obj={"artifact_id": art_id, "yaml_bytes": len(compiled_yaml.encode("utf-8")), "score_100": val_report.get("score_100", 0), "passed": val_report.get("passed", False)},
    )
    creator_registry.recompute_mastery_metrics(creator_slug)
    return get_run_detail(run_id)  # type: ignore[return-value]


def apply_rerun_response(
    *,
    run_id: int,
    stage_num: int,
    instruction: str,
    data: Any,
    model_used: str = "sesion-jordan",
    usage: dict[str, Any] | None = None,
) -> dict[str, Any]:
    run = get_run_detail(run_id)
    if not run or not run.get("final_artifact"):
        raise ValueError("La ejecucion no tiene artefacto final para actualizar.")
    art = run["final_artifact"]
    creator_slug = run["creator_slug"]
    modality = run["modality"]
    new_dsl = data.get("dsl") if (isinstance(data, dict) and isinstance(data.get("dsl"), dict)) else (data if isinstance(data, dict) else art["dsl"])
    compiled_yaml, preview = creator_validators.compile_artifact(creator_slug, new_dsl, modality)
    val_report = creator_validators.validate_artifact(creator_slug, new_dsl, compiled_yaml, preview)
    u = usage or {}
    now = int(time.time())
    with db.db_session() as conn:
        conn.execute(
            """
            UPDATE creator_artifacts
            SET compact_dsl_json=?, compiled_output=?, preview_json=?, validator_report_json=?
            WHERE id=?
            """,
            (
                json.dumps(new_dsl, ensure_ascii=False),
                compiled_yaml,
                json.dumps(preview, ensure_ascii=False),
                json.dumps(val_report, ensure_ascii=False),
                art["id"],
            ),
        )
        conn.execute("UPDATE creator_runs SET status='awaiting_final_review', error_message='', updated_at=? WHERE id=?", (now, run_id))

    _record_stage(
        run_id,
        stage_num=stage_num,
        stage_name=f"Re-Ejecucion Etapa {stage_num} (Sr Ramos)",
        model_used=model_used,
        status="ok",
        attempt_num=len(run["stages"]) + 1,
        input_tokens=int(u.get("input_tokens") or 0),
        cached_tokens=int(u.get("cached_tokens") or 0),
        output_tokens=int(u.get("output_tokens") or 0),
        latency_ms=int(u.get("latency_ms") or 0),
        validator_report=val_report,
        output_obj={"instruction": instruction, "score_100": val_report.get("score_100")},
    )
    if u:
        creator_registry.record_token_usage(
            creator_slug,
            int(u.get("input_tokens") or 0),
            int(u.get("cached_tokens") or 0),
            int(u.get("output_tokens") or 0),
        )
    return get_run_detail(run_id)  # type: ignore[return-value]


async def start_run(
    *,
    creator_slug: str,
    title: str,
    prompt: str,
    modality: str = "survival",
    lane: str = "standard",
    options: dict[str, Any] | None = None,
    seed_examples: list[str] | None = None,
    created_by: str = "SrRamos",
) -> dict[str, Any]:
    """
    Ejecuta Etapa 0 (Context Knapsack) + Etapa 1 (3 Sketches Divergentes baratos con Gemini Fast)
    y pausa obligatoriamente en Gate HITL #1 esperando eleccion del Sr Ramos.
    """
    if creator_slug not in ("menus", "items", "lores"):
        raise ValueError(f"El creador '{creator_slug}' aun esta planificado para Fase 2/3. Activos: menus, items, lores.")

    lane = lane if lane in ("express", "standard", "industrial") else "standard"
    opts = options or {}
    seeds = [s.strip() for s in (seed_examples or []) if s and s.strip()][:3]

    # Etapa 0 — Context Knapsack (0 tokens)
    t0 = time.perf_counter()
    system_prefix, prefix_hash, skill_vid = creator_registry.build_static_prefix(
        creator_slug, modality=modality, extra_seed_examples=seeds
    )
    e0_ms = int((time.perf_counter() - t0) * 1000)

    now = int(time.time())
    brief = {"title": title, "prompt": prompt, "modality": modality, "options": opts, "seed_examples": seeds}

    with db.db_session() as conn:
        cur = conn.execute(
            """
            INSERT INTO creator_runs
            (creator_slug, skill_version_id, title, modality, lane, status, current_stage,
             brief_json, prefix_sha256, created_by, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, 'running_stage_1', 0, ?, ?, ?, ?, ?)
            """,
            (creator_slug, skill_vid, title[:120], modality, lane, json.dumps(brief, ensure_ascii=False), prefix_hash, created_by, now, now),
        )
        run_id = int(cur.lastrowid)

    _record_stage(
        run_id,
        stage_num=0,
        stage_name="Brief & Context Knapsack",
        model_used="deterministic",
        status="ok",
        latency_ms=e0_ms,
        output_obj={
            "prefix_sha256": prefix_hash,
            "prefix_est_tokens": gemini_client.estimate_tokens(system_prefix),
            "skill_version_id": skill_vid,
            "lane": lane,
        },
    )

    # Etapa 1 — 3 Sketches Divergentes Baratos (Modelo Ligero)
    sketch_prompt = f"""ETAPA 1 — SKETCH DIVERGENTE BARATO (3 propuestas distintas, compactas y accionables).

ENCARGO DEL SR RAMOS:
- Creador: {creator_slug}
- Titulo: {title}
- Modalidad: {modality}
- Opciones extra: {json.dumps(opts, ensure_ascii=False)}
- Descripcion: {prompt}

INSTRUCCIONES:
Genera exactamente 3 propuestas (A, B, C) con enfoques DIFERENTES (no clones):
- Propuesta A: Equilibrada y fiel al estandar clasico ThunderMC.
- Propuesta B: Mas creativa / tactica / diferencial en UX o mecanica.
- Propuesta C: Limpia / minimalista / maxima legibilidad rapida (ideal movil Bedrock).

Devuelve SOLO JSON con este formato:
{{
  "sketches": [
    {{
      "label": "A",
      "name": "Titulo corto de la variante",
      "angle": "Enfoque diferenciador en 1 frase",
      "summary": "Resumen concreto de estructura/mecanica/tono (max 45 palabras)",
      "key_highlights": ["Punto concreto 1", "Punto concreto 2", "Punto concreto 3"],
      "estimated_fit": "Por que encaja en {modality}",
      "risk_watch": "Principal riesgo a vigilar en Etapa 3"
    }}
  ]
}}"""

    if gemini_client.is_session_mode():
        job = session_engine.enqueue_job(
            job_type="pipeline_sketches",
            creator_slug=creator_slug,
            target_id=run_id,
            title=f"Run #{run_id} · Sketches: {title}",
            system_prefix=system_prefix,
            user_prompt=sketch_prompt,
            meta={"run_id": run_id, "modality": modality, "lane": lane},
            created_by=created_by,
        )
        with db.db_session() as conn:
            conn.execute(
                "UPDATE creator_runs SET status='awaiting_session', updated_at=? WHERE id=?",
                (int(time.time()), run_id),
            )
        out = get_run_detail(run_id)
        if out:
            out["session_job"] = job
        return out  # type: ignore[return-value]

    try:
        res = await gemini_client.generate_json(
            system_prefix=system_prefix,
            user_prompt=sketch_prompt,
            tier="fast",
            max_output_tokens=2200,
        )
        return apply_sketches_response(
            run_id=run_id,
            data=res["data"],
            model_used=res["model"],
            usage=res,
        )
    except Exception as exc:
        _record_stage(
            run_id,
            stage_num=1,
            stage_name="Sketches Divergentes (Barato)",
            model_used="gemini-fast",
            status="error",
            error_text=str(exc),
        )
        with db.db_session() as conn:
            conn.execute(
                "UPDATE creator_runs SET status='error', error_message=?, updated_at=? WHERE id=?",
                (str(exc)[:500], int(time.time()), run_id),
            )
        raise

    return get_run_detail(run_id)  # type: ignore[return-value]


async def continue_from_sketch(
    *,
    run_id: int,
    sketch_idx: int = 0,
    steer_notes: str = "",
    created_by: str = "SrRamos",
) -> dict[str, Any]:
    """
    Ejecuta Etapas 2 -> 3 (Grounded Reflexion max 2 retries) -> 4 (Visual/UX) -> 5 (Optimizacion)
    a partir del Sketch aprobado por el Sr Ramos, pausando en Gate HITL #2.
    """
    run = get_run_detail(run_id)
    if not run:
        raise ValueError("Ejecucion no encontrada.")
    creator_slug = run["creator_slug"]
    modality = run["modality"]
    lane = run["lane"]
    brief = run["brief"]
    sketches = run["sketches"] or []
    chosen = sketches[sketch_idx] if 0 <= sketch_idx < len(sketches) else (sketches[0] if sketches else {"label": "A", "name": run["title"]})

    system_prefix, _, _ = creator_registry.build_static_prefix(
        creator_slug, modality=modality, extra_seed_examples=brief.get("seed_examples") or []
    )
    with db.db_session() as conn:
        conn.execute(
            "UPDATE creator_runs SET status='running_build', selected_sketch_idx=?, error_message='', updated_at=? WHERE id=?",
            (sketch_idx, int(time.time()), run_id),
        )

    build_tier = "pro" if lane == "industrial" else "standard"
    schema_guide = DSL_SCHEMA_GUIDES[creator_slug]

    # ---- ETAPA 2: DESARROLLO PROFESIONAL ----
    build_prompt = f"""ETAPA 2 — DESARROLLO PROFESIONAL (Compact DSL -> Compilacion Exacta).

ENCARGO ORIGINAL:
- Titulo: {brief.get('title')}
- Modalidad: {modality}
- Opciones: {json.dumps(brief.get('options') or {}, ensure_ascii=False)}
- Descripcion: {brief.get('prompt')}

SKETCH GANADOR ELEGIDO POR SR RAMOS:
{json.dumps(chosen, ensure_ascii=False)}

INDICACIONES ADICIONALES DEL SR RAMOS:
{steer_notes.strip() or '(Ninguna indicacion extra; ejecutar fiel al sketch)'}

{schema_guide}"""

    if gemini_client.is_session_mode():
        session_prompt = (
            build_prompt
            + "\n\nEN MODO SESION (JORDAN), incluye tambien tu auditoria Red Teaming y UX devolviendo:\n"
            + "{\n  \"dsl\": { ...objeto DSL exacto segun el esquema anterior... },\n"
            + "  \"red_team\": {\"approved\": true, \"severity\": \"NONE\", \"p0_findings\": [], \"p1_suggestions\": []},\n"
            + "  \"visual_ux\": {\"visual_score_10\": 9.0, \"ux_notes\": [\"Nota UX\"]}\n}"
        )
        job = session_engine.enqueue_job(
            job_type="pipeline_build",
            creator_slug=creator_slug,
            target_id=run_id,
            title=f"Run #{run_id} · Construir: {run['title']}",
            system_prefix=system_prefix,
            user_prompt=session_prompt,
            meta={"run_id": run_id, "sketch_idx": sketch_idx, "steer_notes": steer_notes, "modality": modality},
            created_by=created_by,
        )
        with db.db_session() as conn:
            conn.execute("UPDATE creator_runs SET status='awaiting_session', updated_at=? WHERE id=?", (int(time.time()), run_id))
        out = get_run_detail(run_id)
        if out:
            out["session_job"] = job
        return out  # type: ignore[return-value]

    attempt = 1
    dsl: dict[str, Any] = {}
    compiled_yaml = ""
    preview: dict[str, Any] = {}
    val_report: dict[str, Any] = {}
    critic_report: dict[str, Any] = {}

    try:
        res_build = await gemini_client.generate_json(
            system_prefix=system_prefix,
            user_prompt=build_prompt,
            tier=build_tier,
            max_output_tokens=4096,
        )
        dsl = res_build["data"] if isinstance(res_build["data"], dict) else {}
        compiled_yaml, preview = creator_validators.compile_artifact(creator_slug, dsl, modality)
        val_report = creator_validators.validate_artifact(creator_slug, dsl, compiled_yaml, preview)

        _record_stage(
            run_id,
            stage_num=2,
            stage_name="Desarrollo Profesional",
            model_used=res_build["model"],
            status="ok",
            attempt_num=attempt,
            input_tokens=res_build["input_tokens"],
            cached_tokens=res_build["cached_tokens"],
            output_tokens=res_build["output_tokens"],
            latency_ms=res_build["latency_ms"],
            validator_report=val_report,
            output_obj={"dsl": dsl},
        )
        creator_registry.record_token_usage(creator_slug, res_build["input_tokens"], res_build["cached_tokens"], res_build["output_tokens"])

        # ---- ETAPA 3: BUGS, SEGURIDAD Y RED TEAMING (Grounded Reflexion, max 2 retries) ----
        for retry_idx in range(MAX_SECURITY_RETRIES + 1):
            # 3A. Critic LLM adversarial alimentado con la evidencia determinista real
            critic_prompt = f"""ETAPA 3 — AUDITORIA RED TEAMING, BUGS Y SEGURIDAD (Adversarial).
Analiza el artefacto generado y el reporte determinista (0-token) buscando fallos P0 reales: exploits, dupes, power creep, colisiones, sintaxis 1.21.11 rota o problemas en Bedrock movil.
NO inventes fallos decorativos. Si todo es solido, aprueba.

ARTEFACTO COMPILADO:
```yaml
{compiled_yaml[:5000]}
```

REPORTE VALIDADOR DETERMINISTA (HECHOS COMPROBADOS):
{json.dumps(val_report, ensure_ascii=False)}

Devuelve SOLO JSON:
{{
  "approved": true o false,
  "severity": "NONE | P1 | P0",
  "p0_findings": ["Solo fallos criticos reales"],
  "p1_suggestions": ["Mejoras recomendadas"],
  "fix_instructions": "Instrucciones concretas de reparacion si approved=false"
}}"""
            res_crit = await gemini_client.generate_json(
                system_prefix=system_prefix,
                user_prompt=critic_prompt,
                tier="fast",
                temperature=0.15,
                max_output_tokens=1400,
            )
            critic_report = res_crit["data"] if isinstance(res_crit["data"], dict) else {"approved": True, "p0_findings": []}
            creator_registry.record_token_usage(creator_slug, res_crit["input_tokens"], res_crit["cached_tokens"], res_crit["output_tokens"])

            combined_p0 = list(val_report.get("p0_errors") or []) + list(critic_report.get("p0_findings") or [])
            needs_fix = (not val_report.get("passed", True)) or (critic_report.get("severity") == "P0" and bool(critic_report.get("p0_findings")))

            _record_stage(
                run_id,
                stage_num=3,
                stage_name="Bugs, Seguridad & Red Teaming",
                model_used=res_crit["model"],
                status="ok" if not needs_fix else ("retrying" if retry_idx < MAX_SECURITY_RETRIES else "warn"),
                attempt_num=retry_idx + 1,
                input_tokens=res_crit["input_tokens"],
                cached_tokens=res_crit["cached_tokens"],
                output_tokens=res_crit["output_tokens"],
                latency_ms=res_crit["latency_ms"],
                validator_report=val_report,
                output_obj=critic_report,
            )

            if not needs_fix or retry_idx >= MAX_SECURITY_RETRIES:
                break

            # Auto-reparacion grounded (re-ejecuta Etapa 2 con los fallos exactos)
            fix_prompt = f"""AUTO-CORRECCION ETAPA 2 -> 3 (Intento {retry_idx + 1}/{MAX_SECURITY_RETRIES}).
Corrige TODOS los fallos criticos detectados manteniendo intacto lo que ya funcionaba bien.

DSL ACTUAL:
{json.dumps(dsl, ensure_ascii=False)}

ERRORES P0 DETECTADOS (OBLIGATORIO RESOLVER):
{json.dumps(combined_p0, ensure_ascii=False)}

INSTRUCCIONES DEL RED-TEAM CRITIC:
{critic_report.get('fix_instructions', '')}

{schema_guide}"""
            res_fix = await gemini_client.generate_json(
                system_prefix=system_prefix,
                user_prompt=fix_prompt,
                tier=build_tier,
                max_output_tokens=4096,
            )
            dsl = res_fix["data"] if isinstance(res_fix["data"], dict) else dsl
            compiled_yaml, preview = creator_validators.compile_artifact(creator_slug, dsl, modality)
            val_report = creator_validators.validate_artifact(creator_slug, dsl, compiled_yaml, preview)
            _record_stage(
                run_id,
                stage_num=2,
                stage_name="Desarrollo (Auto-Fix Red-Team)",
                model_used=res_fix["model"],
                status="ok",
                attempt_num=retry_idx + 2,
                input_tokens=res_fix["input_tokens"],
                cached_tokens=res_fix["cached_tokens"],
                output_tokens=res_fix["output_tokens"],
                latency_ms=res_fix["latency_ms"],
                validator_report=val_report,
                output_obj={"dsl": dsl},
            )
            creator_registry.record_token_usage(creator_slug, res_fix["input_tokens"], res_fix["cached_tokens"], res_fix["output_tokens"])

        # ---- ETAPA 4: PULIDO VISUAL & UX (Saltada en carril Express si ya pasa 90+) ----
        if lane != "express" or val_report.get("score_100", 100) < 90:
            vis_prompt = f"""ETAPA 4 — PULIDO VISUAL, UX Y COHERENCIA THUNDERMC.
Evalua la jerarquia visual, paleta oficial (#FEEB00, #FFF275, divisas), limpieza del layout/lore y legibilidad en Bedrock movil.
Si la nota visual es < 8.0, entrega el DSL pulido en 'patched_dsl'. Si es >= 8.0, deja 'patched_dsl' como null.

DSL ACTUAL:
{json.dumps(dsl, ensure_ascii=False)}

VALIDADOR ACTUAL (warnings P1):
{json.dumps(val_report.get('p1_warnings') or [], ensure_ascii=False)}

Devuelve SOLO JSON:
{{
  "visual_score_10": 8.5,
  "ux_notes": ["Observacion visual 1", "Observacion visual 2"],
  "patched_dsl": null o objeto DSL completo mejorado
}}"""
            res_vis = await gemini_client.generate_json(
                system_prefix=system_prefix,
                user_prompt=vis_prompt,
                tier="fast",
                temperature=0.25,
                max_output_tokens=4096,
            )
            vis_data = res_vis["data"] if isinstance(res_vis["data"], dict) else {}
            patched = vis_data.get("patched_dsl")
            applied_patch = False
            if isinstance(patched, dict) and patched and float(vis_data.get("visual_score_10") or 10) < 8.0:
                cand_yaml, cand_prev = creator_validators.compile_artifact(creator_slug, patched, modality)
                cand_val = creator_validators.validate_artifact(creator_slug, patched, cand_yaml, cand_prev)
                # Solo aceptar el parche visual si no introduce nuevos errores P0
                if cand_val["passed"] or len(cand_val["p0_errors"]) <= len(val_report.get("p0_errors") or []):
                    dsl, compiled_yaml, preview, val_report = patched, cand_yaml, cand_prev, cand_val
                    applied_patch = True

            _record_stage(
                run_id,
                stage_num=4,
                stage_name="Pulido Visual & UX",
                model_used=res_vis["model"],
                status="ok",
                input_tokens=res_vis["input_tokens"],
                cached_tokens=res_vis["cached_tokens"],
                output_tokens=res_vis["output_tokens"],
                latency_ms=res_vis["latency_ms"],
                validator_report=val_report,
                output_obj={
                    "visual_score_10": vis_data.get("visual_score_10", 8.5),
                    "ux_notes": vis_data.get("ux_notes") or [],
                    "applied_patch": applied_patch,
                },
            )
            creator_registry.record_token_usage(creator_slug, res_vis["input_tokens"], res_vis["cached_tokens"], res_vis["output_tokens"])
        else:
            _record_stage(
                run_id,
                stage_num=4,
                stage_name="Pulido Visual & UX (Express Skip)",
                model_used="deterministic",
                status="skipped",
                output_obj={"reason": "Carril Express con score determinista >= 90"},
            )

        # ---- ETAPA 5: OPTIMIZACION Y EMPAQUETADO (0 TOKENS) ----
        t5 = time.perf_counter()
        compiled_yaml, preview = creator_validators.compile_artifact(creator_slug, dsl, modality)
        val_report = creator_validators.validate_artifact(creator_slug, dsl, compiled_yaml, preview)
        e5_ms = int((time.perf_counter() - t5) * 1000)

        now = int(time.time())
        art_title = str(dsl.get("title") or dsl.get("name") or run["title"])[:120]
        with db.db_session() as conn:
            cur = conn.execute(
                """
                INSERT INTO creator_artifacts
                (run_id, round_num, creator_slug, variant_label, title,
                 compact_dsl_json, compiled_output, preview_json, validator_report_json, triage_state, created_at)
                VALUES (?, 1, ?, ?, ?, ?, ?, ?, ?, 'pending', ?)
                """,
                (
                    run_id,
                    creator_slug,
                    str(chosen.get("label") or "PRO"),
                    art_title,
                    json.dumps(dsl, ensure_ascii=False),
                    compiled_yaml,
                    json.dumps(preview, ensure_ascii=False),
                    json.dumps(val_report, ensure_ascii=False),
                    now,
                ),
            )
            art_id = int(cur.lastrowid)
            conn.execute(
                "UPDATE creator_runs SET status='awaiting_final_review', final_artifact_id=?, updated_at=? WHERE id=?",
                (art_id, now, run_id),
            )

        _record_stage(
            run_id,
            stage_num=5,
            stage_name="Optimizacion & Empaquetado",
            model_used="deterministic",
            status="ok",
            latency_ms=e5_ms,
            validator_report=val_report,
            output_obj={
                "artifact_id": art_id,
                "yaml_bytes": len(compiled_yaml.encode("utf-8")),
                "score_100": val_report.get("score_100", 0),
                "passed": val_report.get("passed", False),
            },
        )
        creator_registry.recompute_mastery_metrics(creator_slug)
        return get_run_detail(run_id)  # type: ignore[return-value]

    except Exception as exc:
        _record_stage(
            run_id,
            stage_num=2,
            stage_name="Error en Pipeline",
            model_used="gemini",
            status="error",
            error_text=str(exc),
        )
        with db.db_session() as conn:
            conn.execute(
                "UPDATE creator_runs SET status='error', error_message=?, updated_at=? WHERE id=?",
                (str(exc)[:500], int(time.time()), run_id),
            )
        raise


async def rerun_stage(
    *,
    run_id: int,
    stage_num: int,
    instruction: str = "",
) -> dict[str, Any]:
    """Permite re-lanzar quirurgicamente solo Etapa 2 (Desarrollo) o Etapa 4 (Pulido Visual) con una instruccion puntual."""
    run = get_run_detail(run_id)
    if not run or not run.get("final_artifact"):
        raise ValueError("La ejecucion aun no tiene un artefacto generado para ajustar.")

    art = run["final_artifact"]
    creator_slug = run["creator_slug"]
    modality = run["modality"]
    dsl = art["dsl"]
    system_prefix, _, _ = creator_registry.build_static_prefix(creator_slug, modality=modality)

    if stage_num not in (2, 4):
        raise ValueError("Solo se admite re-ejecucion quirurgica de Etapa 2 (Desarrollo) o Etapa 4 (Visual/UX).")

    focus = "arquitectura, balance y estructura" if stage_num == 2 else "pulido visual, paleta ThunderMC, concision del lore y ergonomia UX"
    patch_prompt = f"""RE-EJECUCION QUIRURGICA DE ETAPA {stage_num} ({focus}).
Aplica UNICAMENTE la instruccion del Sr Ramos conservando todo lo demas intacto.

DSL ACTUAL:
{json.dumps(dsl, ensure_ascii=False)}

INSTRUCCION DEL SR RAMOS:
{instruction.strip() or 'Mejora general de calidad en esta etapa.'}

{DSL_SCHEMA_GUIDES[creator_slug]}"""

    if gemini_client.is_session_mode():
        job = session_engine.enqueue_job(
            job_type="pipeline_rerun",
            creator_slug=creator_slug,
            target_id=run_id,
            title=f"Run #{run_id} · Re-lanzar Etapa {stage_num}: {run['title']}",
            system_prefix=system_prefix,
            user_prompt=patch_prompt,
            meta={"run_id": run_id, "stage_num": stage_num, "instruction": instruction},
            created_by="SrRamos",
        )
        with db.db_session() as conn:
            conn.execute("UPDATE creator_runs SET status='awaiting_session', updated_at=? WHERE id=?", (int(time.time()), run_id))
        out = get_run_detail(run_id)
        if out:
            out["session_job"] = job
        return out  # type: ignore[return-value]

    res = await gemini_client.generate_json(
        system_prefix=system_prefix,
        user_prompt=patch_prompt,
        tier="standard" if stage_num == 2 else "fast",
        max_output_tokens=4096,
    )
    return apply_rerun_response(
        run_id=run_id,
        stage_num=stage_num,
        instruction=instruction,
        data=res["data"],
        model_used=res["model"],
        usage=res,
    )


def export_run_to_lab(run_id: int, actor: str) -> dict[str, Any]:
    """Guarda el artefacto final de un run en data/storage/lab/<slug>/ para editar, simular o descargar ZIP."""
    run = get_run_detail(run_id)
    if not run or not run.get("final_artifact"):
        raise ValueError("No hay artefacto final para exportar al Laboratorio.")

    art = run["final_artifact"]
    creator_slug = run["creator_slug"]
    base_slug = security.sanitize_slug(f"{creator_slug}_{art['title']}")[:60]
    slug = base_slug
    with db.db_session() as conn:
        n = 2
        while conn.execute("SELECT slug FROM lab_projects WHERE slug=?", (slug,)).fetchone():
            slug = f"{base_slug}_{n}"
            n += 1

    pdir = config.LAB_DIR / slug
    pdir.mkdir(parents=True, exist_ok=True)
    files: list[str] = []

    if creator_slug == "menus":
        yml_rel = f"menus/{slug}.yml"
        fp = security.safe_resolve(pdir, yml_rel)
        fp.parent.mkdir(parents=True, exist_ok=True)
        fp.write_text(art["compiled_output"], encoding="utf-8", newline="\n")
        files.append(yml_rel)

        prev = art["preview"]
        gui_meta: dict[str, Any] = {
            "name": art["title"],
            "slug": slug,
            "modality": run["modality"],
            "modality_label": run["modality"].capitalize(),
            "gui_mode": "textured" if prev.get("textured") else "vanilla",
            "rows": prev.get("rows", 4),
            "menus": {"textured" if prev.get("textured") else "vanilla": {"path": yml_rel, "spec": prev.get("spec")}},
            "texture": None,
        }
        if prev.get("texture_data_url") and "," in prev["texture_data_url"]:
            b64_part = prev["texture_data_url"].split(",", 1)[1]
            tex_rel = f"textures/{slug}_gui.png"
            tfp = security.safe_resolve(pdir, tex_rel)
            tfp.parent.mkdir(parents=True, exist_ok=True)
            tfp.write_bytes(base64.b64decode(b64_part))
            files.append(tex_rel)
            gui_meta["texture"] = {"path": tex_rel, **(prev.get("texture_info") or {})}
        (pdir / "gui_preview.json").write_text(json.dumps(gui_meta, indent=2, ensure_ascii=False), encoding="utf-8", newline="\n")
        files.append("gui_preview.json")
    else:
        ext_rel = f"{creator_slug}/{slug}.yml"
        fp = security.safe_resolve(pdir, ext_rel)
        fp.parent.mkdir(parents=True, exist_ok=True)
        fp.write_text(art["compiled_output"], encoding="utf-8", newline="\n")
        files.append(ext_rel)

    readme = (
        f"# {art['title']} — Generado por El Creador ({creator_slug})\n\n"
        f"- **Modalidad:** `{run['modality']}` · **Carril:** `{run['lane']}`\n"
        f"- **Score validador 0-token:** `{art['validator_report'].get('score_100', 0)}/100`\n"
        f"- **Tokens usados:** `{run['total_input_tokens']}` in (`{run['cache_hit_pct']}%` cache) / `{run['total_output_tokens']}` out\n"
    )
    (pdir / "README.md").write_text(readme, encoding="utf-8", newline="\n")
    files.append("README.md")

    now = int(time.time())
    with db.db_session() as conn:
        conn.execute(
            """
            INSERT INTO lab_projects (slug, name, kind, status, description, created_at, updated_at, created_by)
            VALUES (?, ?, ?, 'active', ?, ?, ?, ?)
            """,
            (slug, art["title"], f"creator:{creator_slug}", f"[El Creador · {run['modality']}] {run['brief'].get('prompt', '')[:300]}", now, now, actor),
        )
        conn.execute("UPDATE creator_runs SET lab_project_slug=?, updated_at=? WHERE id=?", (slug, now, run_id))
    return {"lab_slug": slug, "files": files}

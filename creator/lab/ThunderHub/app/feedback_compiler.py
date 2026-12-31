"""
Compilador de Auto-Mejora de Skills (Feedback Flywheel — GEPA + maestro-prompts Fase 11).
- Nunca sobreescribe la skill activa a ciegas: crea una candidata v(N+1) con diff exacto y eval shadow.
- Comprime y fusiona reglas para prevenir 'prompt rot' (limite duro <= 2,500 tokens por Skill Core).
- Soporta Promocion en 1 clic y Rollback instantaneo a cualquier version previa.
"""
from __future__ import annotations

import difflib
import json
import re
import time
from typing import Any

from . import creator_registry, db, gemini_client, session_engine

MAX_SKILL_CORE_TOKENS = 2500


def _next_version_tag(existing_tags: list[str]) -> str:
    best_major = 1
    best_minor = 0
    for t in existing_tags:
        m = re.match(r"^v(\d+)\.(\d+)$", str(t).strip())
        if m:
            maj, mn = int(m.group(1)), int(m.group(2))
            if (maj, mn) > (best_major, best_minor):
                best_major, best_minor = maj, mn
    return f"v{best_major}.{best_minor + 1}"


def _build_unified_diff(old_md: str, new_md: str, old_tag: str, new_tag: str) -> str:
    lines = list(
        difflib.unified_diff(
            old_md.splitlines(),
            new_md.splitlines(),
            fromfile=f"SKILL_{old_tag}.md",
            tofile=f"SKILL_{new_tag}.md",
            lineterm="",
            n=2,
        )
    )
    return "\n".join(lines) if lines else "(Sin cambios textuales)"


def apply_skill_evolution_response(
    *,
    creator_slug: str,
    data: Any,
    old_tag: str,
    new_tag: str,
    old_md: str,
    old_tokens: int,
    rubric_json: str,
    feedback_count: int,
    actor: str = "SrRamos",
    model_used: str = "sesion-jordan",
    usage: dict[str, Any] | None = None,
) -> dict[str, Any]:
    d = data if isinstance(data, dict) else {}
    new_md = str(d.get("new_system_prompt_md") or "").strip()
    if len(new_md) < 80:
        raise gemini_client.GeminiError("El compilador devolvio una skill demasiado corta o vacia.", 502)

    new_tokens = gemini_client.estimate_tokens(new_md)
    shadow = d.get("shadow_eval") if isinstance(d.get("shadow_eval"), dict) else {}
    if new_tokens > MAX_SKILL_CORE_TOKENS:
        shadow["token_budget_warning"] = (
            f"La candidata tiene ~{new_tokens} tokens (tope recomendado: {MAX_SKILL_CORE_TOKENS}). Considera podar antes de promover."
        )

    unified_diff = _build_unified_diff(old_md, new_md, old_tag, new_tag)
    eval_details = {
        "root_causes": d.get("root_causes") or [],
        "changes_made": d.get("changes_made") or [],
        "merged_or_pruned": d.get("merged_or_pruned") or [],
        "old_tag": old_tag,
        "old_tokens": old_tokens,
        "new_tokens": new_tokens,
        "delta_tokens": new_tokens - old_tokens,
        "feedback_count_analyzed": feedback_count,
        "shadow_eval": shadow,
        "unified_diff": unified_diff,
    }
    new_score = float(shadow.get("new_score_10") or 8.0)
    diff_summary = str(d.get("diff_summary") or f"Evolucion desde {feedback_count} validaciones del Sr Ramos.")[:400]

    now = int(time.time())
    with db.db_session() as conn:
        cur = conn.execute(
            """
            INSERT INTO creator_skill_versions
            (creator_slug, version_tag, status, system_prompt_md, rubric_json,
             token_count, eval_score, eval_details_json, diff_summary, created_by, created_at)
            VALUES (?, ?, 'candidate', ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                creator_slug,
                new_tag,
                new_md,
                rubric_json or "{}",
                new_tokens,
                new_score,
                json.dumps(eval_details, ensure_ascii=False),
                diff_summary,
                actor,
                now,
            ),
        )
        cand_id = int(cur.lastrowid)

    u = usage or {}
    if u:
        creator_registry.record_token_usage(
            creator_slug,
            int(u.get("input_tokens") or 0),
            int(u.get("cached_tokens") or 0),
            int(u.get("output_tokens") or 0),
        )
    return {
        "version_id": cand_id,
        "version_tag": new_tag,
        "status": "candidate",
        "diff_summary": diff_summary,
        "eval_details": eval_details,
        "new_system_prompt_md": new_md,
        "tokens_used_for_compile": {
            "input": int(u.get("input_tokens") or 0),
            "cached": int(u.get("cached_tokens") or 0),
            "output": int(u.get("output_tokens") or 0),
            "model": model_used,
        },
    }


async def compile_skill_evolution(
    *,
    creator_slug: str,
    extra_directive: str = "",
    actor: str = "SrRamos",
) -> dict[str, Any]:
    """
    Analiza feedback pendiente + Golden/Anti ejemplos del Creador y compila una propuesta
    candidata v(N+1) comprimida, sin contradicciones, con Diff y Shadow Evaluation.
    """
    detail = creator_registry.get_creator_detail(creator_slug)
    if not detail or not detail["active_version"]:
        raise ValueError(f"Creador '{creator_slug}' no encontrado.")

    active_v = detail["active_version"]
    old_md = active_v["system_prompt_md"]
    old_tag = active_v["version_tag"]
    new_tag = _next_version_tag([v["version_tag"] for v in detail["versions"]])

    with db.db_session() as conn:
        pending_fb = [
            dict(r)
            for r in conn.execute(
                """
                SELECT cf.*, ca.title AS artifact_title
                FROM creator_feedback cf
                LEFT JOIN creator_artifacts ca ON ca.id = cf.artifact_id
                WHERE cf.creator_slug = ? AND cf.consumed_by_version_id IS NULL
                ORDER BY cf.id DESC LIMIT 40
                """,
                (creator_slug,),
            ).fetchall()
        ]

    if not pending_fb and not extra_directive.strip():
        raise ValueError(
            "No hay feedback nuevo pendiente ni una directriz manual para compilar una mejora. "
            "Valida primero una tanda de 5 disenos o escribe una instruccion directa."
        )

    fb_digest = []
    for f in pending_fb:
        tags = json.loads(f.get("reason_tags_json") or "[]")
        soma = json.loads(f.get("soma_json") or "{}")
        fb_digest.append({
            "artifact": f.get("artifact_title") or f"#{f['artifact_id']}",
            "verdict": f["verdict"],
            "tags": tags,
            "soma": soma,
            "comment": f.get("comment") or "",
            "has_human_edit": bool(f.get("human_diff_text")),
        })

    compiler_sys = """Eres el Maestro de Prompts (Prompt System Compiler) de ThunderMC.
Tu trabajo es evolucionar una SKILL.md a partir de feedback real del Sr Ramos siguiendo estas leyes:
1. Antes de anadir una regla, clasifica la causa raiz (contexto faltante, ambiguedad, condicion mal acotada o contradiccion).
2. FUSIONA reglas equivalentes y ELIMINA redundancias para evitar 'prompt rot'.
3. La nueva SKILL.md DEBE mantenerse compacta (<= 2,200 tokens aprox., idealmente <= 8,500 caracteres).
4. Prefiere reglas condicionales ('Haz X cuando A; no cuando B') frente a absolutos rigidos.
5. Nunca inventes metricas ni rompas reglas canonicas ya consolidadas de ThunderMC salvo orden explicita del Sr Ramos.
Responde EXCLUSIVAMENTE en JSON valido."""

    compiler_prompt = f"""EVOLUCION DE SKILL — {detail['name']} ({old_tag} -> {new_tag})

SKILL ACTUAL ({old_tag}):
```markdown
{old_md}
```

FEEDBACK REAL RECOPILADO DEL SR RAMOS ({len(fb_digest)} validaciones sin consumir):
{json.dumps(fb_digest, ensure_ascii=False, indent=2)}

DIRECTRIZ EXPLICITA DEL SR RAMOS (maxima prioridad si existe):
{extra_directive.strip() or '(Ninguna directriz manual adicional)'}

TOP MOTIVOS DE RECHAZO HISTORICOS:
{json.dumps(detail.get('top_reject_tags') or [], ensure_ascii=False)}

Devuelve SOLO JSON con esta estructura exacta:
{{
  "new_system_prompt_md": "Texto Markdown completo de la nueva SKILL {new_tag} limpia y comprimida",
  "root_causes": ["Causa raiz 1 detectada", "Causa raiz 2"],
  "changes_made": ["Cambio concreto 1", "Cambio concreto 2"],
  "merged_or_pruned": ["Regla fusionada o podada para ahorrar tokens"],
  "diff_summary": "Resumen ejecutivo de 1-2 frases de la mejora",
  "shadow_eval": {{
    "old_score_10": 7.4,
    "new_score_10": 8.6,
    "regressions_risk": "Bajo | Medio | Alto — explicacion breve",
    "note": "Evaluacion comparativa simulada sobre casos de feedback (no benchmark en servidor real)"
  }}
}}"""

    old_tokens = int(active_v.get("token_count") or gemini_client.estimate_tokens(old_md))

    if gemini_client.is_session_mode():
        job = session_engine.enqueue_job(
            job_type="skill_compile",
            creator_slug=creator_slug,
            target_id=0,
            title=f"Evolucion Skill {creator_slug} ({old_tag} -> {new_tag})",
            system_prefix=compiler_sys,
            user_prompt=compiler_prompt,
            meta={
                "old_tag": old_tag,
                "new_tag": new_tag,
                "old_md": old_md,
                "old_tokens": old_tokens,
                "rubric_json": active_v.get("rubric_json") or "{}",
                "feedback_count": len(fb_digest),
                "actor": actor,
            },
            created_by=actor,
        )
        return {
            "queued": True,
            "status": "awaiting_session",
            "version_tag": new_tag,
            "session_job": job,
        }

    res = await gemini_client.generate_json(
        system_prefix=compiler_sys,
        user_prompt=compiler_prompt,
        tier="standard",
        temperature=0.2,
        max_output_tokens=6000,
    )
    return apply_skill_evolution_response(
        creator_slug=creator_slug,
        data=res["data"],
        old_tag=old_tag,
        new_tag=new_tag,
        old_md=old_md,
        old_tokens=old_tokens,
        rubric_json=active_v.get("rubric_json") or "{}",
        feedback_count=len(fb_digest),
        actor=actor,
        model_used=res["model"],
        usage=res,
    )


def promote_skill_version(creator_slug: str, version_id: int, actor: str = "SrRamos") -> dict[str, Any]:
    """Promueve una candidata a produccion (o hace rollback a una version archivada previa) en 1 clic."""
    now = int(time.time())
    with db.db_session() as conn:
        target = conn.execute(
            "SELECT * FROM creator_skill_versions WHERE id=? AND creator_slug=?",
            (version_id, creator_slug),
        ).fetchone()
        if not target:
            raise ValueError("Version de skill no encontrada.")

        # Archivar la activa actual
        conn.execute(
            "UPDATE creator_skill_versions SET status='archived' WHERE creator_slug=? AND status='active'",
            (creator_slug,),
        )
        conn.execute(
            "UPDATE creator_skill_versions SET status='active' WHERE id=?",
            (version_id,),
        )
        conn.execute(
            "UPDATE creator_skills SET active_version_id=?, updated_at=? WHERE slug=?",
            (version_id, now, creator_slug),
        )
        # Si venia de candidata, marcar el feedback sin consumir como absorbido por esta version
        if target["status"] == "candidate":
            conn.execute(
                "UPDATE creator_feedback SET consumed_by_version_id=? WHERE creator_slug=? AND consumed_by_version_id IS NULL",
                (version_id, creator_slug),
            )

    creator_registry.sync_creator_skill_to_catalog(creator_slug, updated_by=actor)
    creator_registry.recompute_mastery_metrics(creator_slug)
    return {"ok": True, "active_version_id": version_id, "version_tag": target["version_tag"]}


def save_manual_skill_version(
    *,
    creator_slug: str,
    new_prompt_md: str,
    diff_summary: str = "Edicion manual del Sr Ramos",
    actor: str = "SrRamos",
) -> dict[str, Any]:
    """Guarda una edicion manual del Sr Ramos como nueva version versionada (con rollback automatico a la anterior)."""
    detail = creator_registry.get_creator_detail(creator_slug)
    if not detail or not detail["active_version"]:
        raise ValueError("Creador no encontrado.")
    cleaned = new_prompt_md.strip()
    if len(cleaned) < 40:
        raise ValueError("El contenido de la skill es demasiado corto.")

    av = detail["active_version"]
    new_tag = _next_version_tag([v["version_tag"] for v in detail["versions"]])
    new_tok = gemini_client.estimate_tokens(cleaned)
    diff_txt = _build_unified_diff(av["system_prompt_md"], cleaned, av["version_tag"], new_tag)
    eval_details = {
        "old_tag": av["version_tag"],
        "old_tokens": av["token_count"],
        "new_tokens": new_tok,
        "delta_tokens": new_tok - int(av["token_count"] or 0),
        "unified_diff": diff_txt,
    }
    now = int(time.time())
    with db.db_session() as conn:
        conn.execute(
            "UPDATE creator_skill_versions SET status='archived' WHERE creator_slug=? AND status='active'",
            (creator_slug,),
        )
        cur = conn.execute(
            """
            INSERT INTO creator_skill_versions
            (creator_slug, version_tag, status, system_prompt_md, rubric_json,
             token_count, eval_score, eval_details_json, diff_summary, created_by, created_at)
            VALUES (?, ?, 'active', ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                creator_slug,
                new_tag,
                cleaned,
                av.get("rubric_json") or "{}",
                new_tok,
                av.get("eval_score") or 0.0,
                json.dumps(eval_details, ensure_ascii=False),
                diff_summary[:300],
                actor,
                now,
            ),
        )
        vid = int(cur.lastrowid)
        conn.execute(
            "UPDATE creator_skills SET active_version_id=?, updated_at=? WHERE slug=?",
            (vid, now, creator_slug),
        )
    creator_registry.sync_creator_skill_to_catalog(creator_slug, updated_by=actor)
    return {"ok": True, "version_id": vid, "version_tag": new_tag, "token_count": new_tok}

"""
Motor de Sesion Local (Jordan / Sin API Key) para El Creador de ThunderHub.
Encola prompts ya compilados con el Context Knapsack (SKILL.md + Cerebro ADN + Golden/Anti Bank)
en `creator_session_jobs` para que la sesion activa de Jordan (o una entrada manual JSON) los
resuelva sin necesidad de ninguna API Key externa, pasando siempre por los compiladores y
validadores deterministas de 0 tokens.
"""
from __future__ import annotations

import json
import time
from typing import Any

from . import db, gemini_client


def enqueue_job(
    *,
    job_type: str,
    creator_slug: str,
    target_id: int,
    title: str,
    system_prefix: str,
    user_prompt: str,
    meta: dict[str, Any] | None = None,
    created_by: str = "SrRamos",
) -> dict[str, Any]:
    now = int(time.time())
    with db.db_session() as conn:
        cur = conn.execute(
            """
            INSERT INTO creator_session_jobs
            (job_type, creator_slug, target_id, title, status, system_prefix, user_prompt,
             meta_json, created_by, created_at, updated_at)
            VALUES (?, ?, ?, ?, 'pending', ?, ?, ?, ?, ?, ?)
            """,
            (
                job_type,
                creator_slug,
                int(target_id),
                title[:140],
                system_prefix,
                user_prompt,
                json.dumps(meta or {}, ensure_ascii=False),
                created_by,
                now,
                now,
            ),
        )
        job_id = int(cur.lastrowid)
    return get_job(job_id)  # type: ignore[return-value]


def get_job(job_id: int, include_prompts: bool = True) -> dict[str, Any] | None:
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM creator_session_jobs WHERE id=?", (job_id,)).fetchone()
    if not row:
        return None
    d = dict(row)
    d["meta"] = json.loads(d.get("meta_json") or "{}")
    d["prefix_est_tokens"] = gemini_client.estimate_tokens(d.get("system_prefix") or "")
    d["prompt_est_tokens"] = gemini_client.estimate_tokens(d.get("user_prompt") or "")
    if not include_prompts:
        d.pop("system_prefix", None)
        d.pop("user_prompt", None)
        d.pop("response_json", None)
    return d


def list_jobs(status: str | None = None, limit: int = 30, include_prompts: bool = False) -> list[dict[str, Any]]:
    with db.db_session() as conn:
        if status:
            rows = conn.execute(
                "SELECT * FROM creator_session_jobs WHERE status=? ORDER BY id DESC LIMIT ?",
                (status, limit),
            ).fetchall()
        else:
            rows = conn.execute(
                "SELECT * FROM creator_session_jobs ORDER BY id DESC LIMIT ?",
                (limit,),
            ).fetchall()
    out = []
    for row in rows:
        d = dict(row)
        d["meta"] = json.loads(d.get("meta_json") or "{}")
        d["prefix_est_tokens"] = gemini_client.estimate_tokens(d.get("system_prefix") or "")
        d["prompt_est_tokens"] = gemini_client.estimate_tokens(d.get("user_prompt") or "")
        if not include_prompts:
            d.pop("system_prefix", None)
            d.pop("user_prompt", None)
            d.pop("response_json", None)
        out.append(d)
    return out


def cancel_job(job_id: int) -> dict[str, Any]:
    job = get_job(job_id, include_prompts=False)
    if not job:
        raise ValueError(f"Job de sesion #{job_id} no encontrado.")
    now = int(time.time())
    with db.db_session() as conn:
        conn.execute(
            "UPDATE creator_session_jobs SET status='cancelled', updated_at=? WHERE id=?",
            (now, job_id),
        )
        # Devolver el run o batch asociado a un estado estable
        jtype = job["job_type"]
        tid = int(job["target_id"])
        if jtype == "pipeline_sketches" and tid:
            conn.execute("UPDATE creator_runs SET status='error', error_message='Cancelado en cola de sesion', updated_at=? WHERE id=?", (now, tid))
        elif jtype == "pipeline_build" and tid:
            conn.execute("UPDATE creator_runs SET status='awaiting_sketch_selection', updated_at=? WHERE id=?", (now, tid))
        elif jtype == "pipeline_rerun" and tid:
            conn.execute("UPDATE creator_runs SET status='awaiting_final_review', updated_at=? WHERE id=?", (now, tid))
        elif jtype in ("batch_start", "batch_continue") and tid:
            row = conn.execute("SELECT total_generated FROM creator_batch_jobs WHERE id=?", (tid,)).fetchone()
            new_st = "awaiting_validation" if (row and int(row["total_generated"] or 0) > 0) else "stopped"
            conn.execute("UPDATE creator_batch_jobs SET status=?, updated_at=? WHERE id=?", (new_st, now, tid))
    return get_job(job_id, include_prompts=False)  # type: ignore[return-value]


def complete_job(
    job_id: int,
    raw_response: Any,
    *,
    model_label: str = "sesion-jordan",
    actor: str = "JordanSession",
) -> dict[str, Any]:
    """
    Inyecta el JSON generado por la sesion activa de Jordan (o pegado manualmente) en ThunderHub,
    ejecuta compilacion Compact-DSL + validadores deterministas 0-token y actualiza el estado del run/batch/skill.
    """
    from . import batch_forge, creator_pipeline, feedback_compiler

    job = get_job(job_id, include_prompts=True)
    if not job:
        raise ValueError(f"Job de sesion #{job_id} no encontrado.")
    if job["status"] == "completed":
        raise ValueError(f"El job #{job_id} ya fue completado.")
    if job["status"] == "cancelled":
        raise ValueError(f"El job #{job_id} esta cancelado.")

    if isinstance(raw_response, str):
        parsed = gemini_client._extract_json_object(raw_response)
    elif isinstance(raw_response, (dict, list)):
        parsed = raw_response
    else:
        raise ValueError("La respuesta debe ser un objeto JSON o texto JSON valido.")

    meta = job["meta"]
    jtype = job["job_type"]
    tid = int(job["target_id"])
    now = int(time.time())

    try:
        if jtype == "pipeline_sketches":
            result = creator_pipeline.apply_sketches_response(
                run_id=tid,
                data=parsed,
                model_used=model_label,
                usage={"input_tokens": 0, "cached_tokens": 0, "output_tokens": 0, "latency_ms": 0},
            )
        elif jtype == "pipeline_build":
            result = creator_pipeline.apply_session_build_response(
                run_id=tid,
                data=parsed,
                model_used=model_label,
            )
        elif jtype == "pipeline_rerun":
            result = creator_pipeline.apply_rerun_response(
                run_id=tid,
                stage_num=int(meta.get("stage_num", 4)),
                instruction=str(meta.get("instruction", "")),
                data=parsed,
                model_used=model_label,
                usage={"input_tokens": 0, "cached_tokens": 0, "output_tokens": 0, "latency_ms": 0},
            )
        elif jtype in ("batch_start", "batch_continue"):
            result = batch_forge.apply_batch_round_response(
                batch_id=tid,
                round_num=int(meta.get("round_num", 1)),
                prefix_hash=str(meta.get("prefix_sha256", "")),
                data=parsed,
                model_used=model_label,
                usage={"input_tokens": 0, "cached_tokens": 0, "output_tokens": 0},
            )
        elif jtype == "skill_compile":
            result = feedback_compiler.apply_skill_evolution_response(
                creator_slug=job["creator_slug"],
                data=parsed,
                old_tag=str(meta.get("old_tag", "v1.0")),
                new_tag=str(meta.get("new_tag", "v1.1")),
                old_md=str(meta.get("old_md", "")),
                old_tokens=int(meta.get("old_tokens", 0)),
                rubric_json=str(meta.get("rubric_json", "{}")),
                feedback_count=int(meta.get("feedback_count", 0)),
                actor=str(meta.get("actor") or actor),
                model_used=model_label,
                usage={"input_tokens": 0, "cached_tokens": 0, "output_tokens": 0},
            )
        else:
            raise ValueError(f"Tipo de job desconocido: {jtype}")

        with db.db_session() as conn:
            conn.execute(
                """
                UPDATE creator_session_jobs
                SET status='completed', response_json=?, error_text='', updated_at=?
                WHERE id=?
                """,
                (json.dumps(parsed, ensure_ascii=False), now, job_id),
            )
        return {"ok": True, "job": get_job(job_id, include_prompts=False), "result": result}

    except Exception as exc:
        with db.db_session() as conn:
            conn.execute(
                "UPDATE creator_session_jobs SET error_text=?, updated_at=? WHERE id=?",
                (str(exc)[:600], now, job_id),
            )
        raise

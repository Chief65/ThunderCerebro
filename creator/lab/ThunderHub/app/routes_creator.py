"""
Rutas REST API del modulo El Creador (ThunderHub).
"""
from __future__ import annotations

import json
import time

from starlette.exceptions import HTTPException
from starlette.requests import Request
from starlette.responses import JSONResponse
from starlette.routing import Route

from . import (
    agy_client,
    batch_forge,
    creator_pipeline,
    creator_registry,
    db,
    feedback_compiler,
    gemini_client,
    security,
    session_engine,
)


async def get_overview(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    creators = creator_registry.list_creators_summary()
    runs = creator_pipeline.list_runs(limit=15)
    batches = batch_forge.list_batch_jobs(limit=15)
    settings = gemini_client.get_settings()
    pending_jobs = session_engine.list_jobs(status="pending", limit=20, include_prompts=False)
    agy_bin = agy_client.find_agy_binary()
    return JSONResponse({
        "creators": creators,
        "runs": runs,
        "batches": batches,
        "session_jobs": pending_jobs,
        "gemini": {
            "engine_mode": settings.get("engine_mode", "agy_cli"),
            "agy_available": bool(agy_bin),
            "agy_binary": agy_bin or "",
            "configured": bool(gemini_client.get_api_key()),
            "masked_key": gemini_client.get_masked_key(),
            "settings": settings,
        },
    })


async def get_settings(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    settings = gemini_client.get_settings()
    agy_bin = agy_client.find_agy_binary()
    return JSONResponse({
        "engine_mode": settings.get("engine_mode", "agy_cli"),
        "agy_available": bool(agy_bin),
        "agy_binary": agy_bin or "",
        "configured": bool(gemini_client.get_api_key()),
        "masked_key": gemini_client.get_masked_key(),
        "settings": settings,
    })


async def update_settings(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    body = await request.json()
    if "api_key" in body and body["api_key"] is not None:
        raw_key = str(body["api_key"]).strip()
        if raw_key:
            gemini_client.save_api_key(raw_key)
    saved = gemini_client.save_settings(body)
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_ENGINE_CONFIG", saved["engine_mode"], f"fast={saved['model_fast']} pro={saved['model_pro']}", security.client_ip(request))
    return JSONResponse({
        "ok": True,
        "engine_mode": saved["engine_mode"],
        "configured": bool(gemini_client.get_api_key()),
        "masked_key": gemini_client.get_masked_key(),
        "settings": saved,
    })


async def test_gemini(request: Request) -> JSONResponse:
    security.require_permission(request, "write:lab")
    try:
        body = await request.json()
    except Exception:
        body = {}
    mode = str((body or {}).get("engine_mode") or gemini_client.get_settings().get("engine_mode", "agy_cli"))
    if mode == "agy_cli":
        res = await agy_client.test_agy_connection()
        return JSONResponse(res, status_code=200 if res["ok"] else 400)
    res = await gemini_client.test_connection()
    return JSONResponse(res, status_code=200 if res["ok"] else 400)


async def get_creator_skill(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    detail = creator_registry.get_creator_detail(slug)
    if not detail:
        raise HTTPException(status_code=404, detail="Creador no encontrado.")
    return JSONResponse(detail)


async def save_manual_version(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    try:
        res = feedback_compiler.save_manual_skill_version(
            creator_slug=slug,
            new_prompt_md=str(body.get("system_prompt_md", "")),
            diff_summary=str(body.get("diff_summary", "Edicion manual del Sr Ramos")),
            actor=user["username"],
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_SKILL_EDIT", slug, res["version_tag"], security.client_ip(request))
    return JSONResponse(res)


async def compile_evolution(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    try:
        res = await feedback_compiler.compile_skill_evolution(
            creator_slug=slug,
            extra_directive=str(body.get("extra_directive", "")),
            actor=user["username"],
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except gemini_client.GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_SKILL_COMPILE", slug, res["version_tag"], security.client_ip(request))
    return JSONResponse(res)


async def promote_version(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    vid = int(request.path_params["vid"])
    try:
        res = feedback_compiler.promote_skill_version(slug, vid, actor=user["username"])
    except ValueError as exc:
        raise HTTPException(status_code=404, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_SKILL_PROMOTE", slug, res["version_tag"], security.client_ip(request))
    return JSONResponse(res)


async def add_example(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    kind = str(body.get("kind", "golden")).lower()
    if kind not in ("golden", "anti"):
        raise HTTPException(status_code=400, detail="kind debe ser 'golden' o 'anti'.")
    title = str(body.get("title", "")).strip()
    payload = str(body.get("output_payload", "")).strip()
    if len(title) < 2 or len(payload) < 5:
        raise HTTPException(status_code=400, detail="Titulo y contenido del ejemplo son obligatorios.")
    tags = [str(t).strip()[:32] for t in (body.get("tags") or []) if str(t).strip()]
    now = int(time.time())
    with db.db_session() as conn:
        cur = conn.execute(
            """
            INSERT INTO creator_examples
            (creator_slug, kind, title, tags_json, input_brief, output_payload, reason_note, score, created_by, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                slug,
                kind,
                title[:120],
                json.dumps(tags, ensure_ascii=False),
                str(body.get("input_brief", "")).strip()[:500],
                payload[:4000],
                str(body.get("reason_note", "")).strip()[:500],
                10.0 if kind == "golden" else 2.0,
                user["username"],
                now,
            ),
        )
        ex_id = int(cur.lastrowid)
    creator_registry.recompute_mastery_metrics(slug)
    return JSONResponse({"id": ex_id, "ok": True}, status_code=201)


async def delete_example(request: Request) -> JSONResponse:
    security.require_permission(request, "write:lab")
    ex_id = int(request.path_params["ex_id"])
    with db.db_session() as conn:
        row = conn.execute("SELECT creator_slug FROM creator_examples WHERE id=?", (ex_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Ejemplo no encontrado.")
        conn.execute("DELETE FROM creator_examples WHERE id=?", (ex_id,))
    creator_registry.recompute_mastery_metrics(row["creator_slug"])
    return JSONResponse({"ok": True})


# ---- PIPELINE 6 ETAPAS ----

async def create_run(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    body = await request.json()
    creator_slug = security.sanitize_slug(str(body.get("creator_slug", "")))
    title = str(body.get("title", "")).strip()
    prompt = str(body.get("prompt", "")).strip()
    if len(title) < 2 or len(prompt) < 6:
        raise HTTPException(status_code=400, detail="Titulo y descripcion son obligatorios.")
    try:
        res = await creator_pipeline.start_run(
            creator_slug=creator_slug,
            title=title,
            prompt=prompt,
            modality=str(body.get("modality", "survival")).lower(),
            lane=str(body.get("lane", "standard")).lower(),
            options=body.get("options") if isinstance(body.get("options"), dict) else {},
            seed_examples=body.get("seed_examples") if isinstance(body.get("seed_examples"), list) else [],
            created_by=user["username"],
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except gemini_client.GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_RUN_START", f"{creator_slug}#{res['id']}", title, security.client_ip(request))
    return JSONResponse(res, status_code=201)


async def get_run(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    run_id = int(request.path_params["run_id"])
    detail = creator_pipeline.get_run_detail(run_id)
    if not detail:
        raise HTTPException(status_code=404, detail="Ejecucion no encontrada.")
    return JSONResponse(detail)


async def select_sketch(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    run_id = int(request.path_params["run_id"])
    body = await request.json()
    try:
        res = await creator_pipeline.continue_from_sketch(
            run_id=run_id,
            sketch_idx=int(body.get("sketch_idx", 0)),
            steer_notes=str(body.get("steer_notes", "")),
            created_by=user["username"],
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except gemini_client.GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=str(exc))
    return JSONResponse(res)


async def rerun_stage(request: Request) -> JSONResponse:
    security.require_permission(request, "write:lab")
    run_id = int(request.path_params["run_id"])
    body = await request.json()
    try:
        res = await creator_pipeline.rerun_stage(
            run_id=run_id,
            stage_num=int(body.get("stage_num", 4)),
            instruction=str(body.get("instruction", "")),
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except gemini_client.GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=str(exc))
    return JSONResponse(res)


async def export_run(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    run_id = int(request.path_params["run_id"])
    try:
        res = creator_pipeline.export_run_to_lab(run_id, actor=user["username"])
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_RUN_EXPORT", res["lab_slug"], f"run_id={run_id}", security.client_ip(request))
    return JSONResponse(res)


# ---- CREACION EN MASA (MICRO-LOTES DE 5 CON PAUSA OBLIGATORIA) ----

async def create_batch(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    body = await request.json()
    creator_slug = security.sanitize_slug(str(body.get("creator_slug", "")))
    title = str(body.get("title", "")).strip() or f"Lote {creator_slug}"
    topic = str(body.get("topic_brief", "")).strip()
    if len(topic) < 6:
        raise HTTPException(status_code=400, detail="Describe el tema o directriz del lote (min. 6 caracteres).")
    seeds = body.get("seed_examples") if isinstance(body.get("seed_examples"), list) else []
    try:
        res = await batch_forge.start_batch_session(
            creator_slug=creator_slug,
            title=title,
            topic_brief=topic,
            modality=str(body.get("modality", "survival")).lower(),
            seed_examples=seeds,
            created_by=user["username"],
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except gemini_client.GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_BATCH_START", f"{creator_slug}#{res['id']}", "round=1 size=5", security.client_ip(request))
    return JSONResponse(res, status_code=201)


async def get_batch(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    batch_id = int(request.path_params["batch_id"])
    detail = batch_forge.get_batch_detail(batch_id)
    if not detail:
        raise HTTPException(status_code=404, detail="Sesion de lote no encontrada.")
    return JSONResponse(detail)


async def continue_batch(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    batch_id = int(request.path_params["batch_id"])
    body = await request.json()
    try:
        res = await batch_forge.continue_next_round(
            batch_id=batch_id,
            steer_note=str(body.get("steer_note", "")),
            actor=user["username"],
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except gemini_client.GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_BATCH_NEXT5", f"batch#{batch_id}", f"round={res['round_num']}", security.client_ip(request))
    return JSONResponse(res)


async def stop_batch(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    batch_id = int(request.path_params["batch_id"])
    try:
        res = batch_forge.stop_batch_session(batch_id)
    except ValueError as exc:
        raise HTTPException(status_code=404, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_BATCH_STOP", f"batch#{batch_id}", "", security.client_ip(request))
    return JSONResponse(res)


# ---- FEEDBACK & PROMOCION DE ARTEFACTOS ----

async def submit_artifact_feedback(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    art_id = int(request.path_params["artifact_id"])
    body = await request.json()
    try:
        res = batch_forge.record_artifact_feedback(
            artifact_id=art_id,
            verdict=str(body.get("verdict", "")).lower(),
            soma_scores=body.get("soma_scores") if isinstance(body.get("soma_scores"), dict) else {},
            reason_tags=body.get("reason_tags") if isinstance(body.get("reason_tags"), list) else [],
            comment=str(body.get("comment", "")),
            human_diff_text=str(body.get("human_diff_text", "")),
            actor=user["username"],
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    return JSONResponse(res)


async def promote_artifact(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    art_id = int(request.path_params["artifact_id"])
    try:
        res = await batch_forge.promote_batch_artifact_to_pipeline(art_id, actor=user["username"])
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except gemini_client.GeminiError as exc:
        raise HTTPException(status_code=exc.status_code, detail=str(exc))
    return JSONResponse(res, status_code=201)


# ---- COLA DE SESION LOCAL (JORDAN / SIN API KEY) ----

async def list_session_jobs(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    st = request.query_params.get("status")
    return JSONResponse({"jobs": session_engine.list_jobs(status=st or None, limit=40, include_prompts=False)})


async def get_session_job(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    jid = int(request.path_params["job_id"])
    job = session_engine.get_job(jid, include_prompts=True)
    if not job:
        raise HTTPException(status_code=404, detail="Encargo de sesion no encontrado.")
    return JSONResponse(job)


async def complete_session_job(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    jid = int(request.path_params["job_id"])
    body = await request.json()
    raw = body.get("response") if "response" in body else body
    try:
        res = session_engine.complete_job(
            jid,
            raw,
            model_label=str(body.get("model_label") or "sesion-jordan"),
            actor=user["username"],
        )
    except (ValueError, gemini_client.GeminiError) as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_SESSION_COMPLETE", f"job#{jid}", "", security.client_ip(request))
    return JSONResponse(res)


async def cancel_session_job(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    jid = int(request.path_params["job_id"])
    try:
        res = session_engine.cancel_job(jid)
    except ValueError as exc:
        raise HTTPException(status_code=404, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "CREATOR_SESSION_CANCEL", f"job#{jid}", "", security.client_ip(request))
    return JSONResponse(res)


routes = [
    Route("/api/creator/overview", get_overview, methods=["GET"]),
    Route("/api/creator/settings", get_settings, methods=["GET"]),
    Route("/api/creator/settings", update_settings, methods=["POST"]),
    Route("/api/creator/settings/test", test_gemini, methods=["POST"]),
    Route("/api/creator/session-jobs", list_session_jobs, methods=["GET"]),
    Route("/api/creator/session-jobs/{job_id:int}", get_session_job, methods=["GET"]),
    Route("/api/creator/session-jobs/{job_id:int}/complete", complete_session_job, methods=["POST"]),
    Route("/api/creator/session-jobs/{job_id:int}/cancel", cancel_session_job, methods=["POST"]),
    Route("/api/creator/skills/{slug}", get_creator_skill, methods=["GET"]),
    Route("/api/creator/skills/{slug}/manual-version", save_manual_version, methods=["POST"]),
    Route("/api/creator/skills/{slug}/compile-evolution", compile_evolution, methods=["POST"]),
    Route("/api/creator/skills/{slug}/versions/{vid:int}/promote", promote_version, methods=["POST"]),
    Route("/api/creator/skills/{slug}/examples", add_example, methods=["POST"]),
    Route("/api/creator/examples/{ex_id:int}", delete_example, methods=["DELETE"]),
    Route("/api/creator/runs", create_run, methods=["POST"]),
    Route("/api/creator/runs/{run_id:int}", get_run, methods=["GET"]),
    Route("/api/creator/runs/{run_id:int}/select-sketch", select_sketch, methods=["POST"]),
    Route("/api/creator/runs/{run_id:int}/rerun-stage", rerun_stage, methods=["POST"]),
    Route("/api/creator/runs/{run_id:int}/export-lab", export_run, methods=["POST"]),
    Route("/api/creator/batches", create_batch, methods=["POST"]),
    Route("/api/creator/batches/{batch_id:int}", get_batch, methods=["GET"]),
    Route("/api/creator/batches/{batch_id:int}/continue", continue_batch, methods=["POST"]),
    Route("/api/creator/batches/{batch_id:int}/stop", stop_batch, methods=["POST"]),
    Route("/api/creator/artifacts/{artifact_id:int}/feedback", submit_artifact_feedback, methods=["POST"]),
    Route("/api/creator/artifacts/{artifact_id:int}/promote", promote_artifact, methods=["POST"]),
]

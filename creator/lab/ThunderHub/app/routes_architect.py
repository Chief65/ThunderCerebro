from __future__ import annotations

import time
from starlette.exceptions import HTTPException
from starlette.requests import Request
from starlette.responses import JSONResponse
from starlette.routing import Route

from . import db, security, thunder_architect, thunder_brain


async def get_brain(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    snap = thunder_brain.get_ecosystem_snapshot()
    return JSONResponse({
        "domains": thunder_brain.BRAIN_DOMAINS,
        "counts": snap["counts"],
        "pruebas_plugins": snap["pruebas_plugins"],
        "survival_plugins": snap["survival_plugins"],
        "rules": snap["rules"],
    })


async def create_brain_rule(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    body = await request.json()
    title = str(body.get("title", "")).strip()
    if len(title) < 3:
        raise HTTPException(status_code=400, detail="Titulo obligatorio (min. 3 caracteres).")
    slug = security.sanitize_slug(body.get("slug") or title)
    domain = str(body.get("domain", "lecciones")).strip()[:40] or "lecciones"
    priority = max(1, min(100, int(body.get("priority", 80) or 80)))
    summary = str(body.get("summary", "")).strip()[:300]
    content = str(body.get("content", "")).strip()
    if not content:
        raise HTTPException(status_code=400, detail="Contenido de la regla obligatorio.")

    now = int(time.time())
    with db.db_session() as conn:
        if conn.execute("SELECT slug FROM brain_rules WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=409, detail=f"Ya existe una regla con slug '{slug}'.")
        conn.execute(
            """
            INSERT INTO brain_rules (slug, domain, title, priority, summary, content, is_active, updated_at, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
            """,
            (slug, domain, title[:120], priority, summary, content, now, user["username"]),
        )
        db.log_audit(conn, user["username"], user["role"], "BRAIN_RULE_CREATE", slug, f"domain={domain}", security.client_ip(request))
    thunder_brain.sync_architect_skill(updated_by=user["username"])
    return JSONResponse({"slug": slug}, status_code=201)


async def update_brain_rule(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM brain_rules WHERE slug=?", (slug,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Regla del cerebro no encontrada.")
        title = str(body.get("title", row["title"])).strip()[:120]
        domain = str(body.get("domain", row["domain"])).strip()[:40]
        priority = max(1, min(100, int(body.get("priority", row["priority"]))))
        summary = str(body.get("summary", row["summary"])).strip()[:300]
        content = str(body.get("content", row["content"])).strip()
        is_active = 1 if body.get("is_active", bool(row["is_active"])) else 0
        conn.execute(
            """
            UPDATE brain_rules
            SET title=?, domain=?, priority=?, summary=?, content=?, is_active=?, updated_at=?, updated_by=?
            WHERE slug=?
            """,
            (title, domain, priority, summary, content, is_active, int(time.time()), user["username"], slug),
        )
        db.log_audit(conn, user["username"], user["role"], "BRAIN_RULE_UPDATE", slug, f"active={is_active}", security.client_ip(request))
    thunder_brain.sync_architect_skill(updated_by=user["username"])
    return JSONResponse({"ok": True})


async def delete_brain_rule(request: Request) -> JSONResponse:
    user = security.require_permission(request, "delete:any")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        if not conn.execute("SELECT slug FROM brain_rules WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=404, detail="Regla no encontrada.")
        conn.execute("DELETE FROM brain_rules WHERE slug=?", (slug,))
        db.log_audit(conn, user["username"], user["role"], "BRAIN_RULE_DELETE", slug, "", security.client_ip(request))
    thunder_brain.sync_architect_skill(updated_by=user["username"])
    return JSONResponse({"ok": True})


async def get_context_pack(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    md = thunder_brain.compile_master_brain_markdown()
    return JSONResponse({"markdown": md, "length": len(md)})


async def create_prototype(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    body = await request.json()
    name = str(body.get("name", "")).strip()
    prompt = str(body.get("prompt", "")).strip()
    if len(name) < 2:
        raise HTTPException(status_code=400, detail="Nombre del prototipo obligatorio.")
    if len(prompt) < 8:
        raise HTTPException(status_code=400, detail="Describe que necesita hacer el prototipo (min. 8 caracteres).")

    modality = str(body.get("modality", "boxpvp")).strip().lower()
    archetype = str(body.get("archetype", "levels")).strip().lower()
    gui_mode = str(body.get("gui_mode", "both")).strip().lower()
    gui_rows = int(body.get("gui_rows", 6) or 6)
    levels_count = int(body.get("levels_count", 25) or 25)
    target_server = str(body.get("target_server", "pruebas")).strip().lower()
    integrations = [str(x).strip() for x in (body.get("integrations") or []) if str(x).strip()]

    res = thunder_architect.generate_prototype(
        name=name,
        prompt=prompt,
        modality=modality,
        archetype=archetype,
        gui_mode=gui_mode,
        gui_rows=gui_rows,
        levels_count=levels_count,
        integrations=integrations,
        target_server=target_server,
        created_by=user["username"],
    )
    with db.db_session() as conn:
        db.log_audit(
            conn, user["username"], user["role"], "ARCHITECT_PROTOTYPE",
            res["slug"], f"mod={modality} gui={gui_mode} files={res['files_count']}",
            security.client_ip(request),
        )
    return JSONResponse(res, status_code=201)


async def regenerate_texture(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    try:
        meta = thunder_architect.regenerate_project_texture(
            slug=slug,
            modality=str(body.get("modality", "boxpvp")),
            title=body.get("title"),
            rows=body.get("rows"),
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "ARCHITECT_REGEN_TEX", slug, str(body.get("modality", "")), security.client_ip(request))
    return JSONResponse({"ok": True, "preview": meta})


routes = [
    Route("/api/architect/brain", get_brain, methods=["GET"]),
    Route("/api/architect/brain", create_brain_rule, methods=["POST"]),
    Route("/api/architect/brain/{slug}", update_brain_rule, methods=["PUT"]),
    Route("/api/architect/brain/{slug}", delete_brain_rule, methods=["DELETE"]),
    Route("/api/architect/context-pack", get_context_pack, methods=["GET"]),
    Route("/api/architect/prototype", create_prototype, methods=["POST"]),
    Route("/api/architect/regenerate-texture/{slug}", regenerate_texture, methods=["POST"]),
]

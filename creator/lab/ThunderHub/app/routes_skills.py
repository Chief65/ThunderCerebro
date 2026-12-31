from __future__ import annotations

import shutil
import time
from starlette.exceptions import HTTPException
from starlette.requests import Request
from starlette.responses import JSONResponse
from starlette.routing import Route

from . import config, db, security


async def list_skills(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    q = request.query_params.get("q", "").strip().lower()
    cat = request.query_params.get("category", "").strip().lower()
    with db.db_session() as conn:
        rows = conn.execute("SELECT * FROM skills ORDER BY category ASC, name COLLATE NOCASE ASC").fetchall()
    out = []
    cats = set()
    for r in rows:
        cats.add(r["category"])
        if cat and r["category"].lower() != cat:
            continue
        if q and q not in r["name"].lower() and q not in r["slug"].lower() and q not in r["description"].lower():
            continue
        out.append(dict(r))
    return JSONResponse({"skills": out, "categories": sorted(cats)})


async def get_skill(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM skills WHERE slug=?", (slug,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Skill no encontrada.")
    sdir = config.SKILLS_DIR / slug
    skill_md = sdir / "SKILL.md"
    content = skill_md.read_text(encoding="utf-8", errors="replace") if skill_md.is_file() else ""
    extra_files = []
    if sdir.is_dir():
        for p in sorted(sdir.rglob("*")):
            if p.is_file() and p.name != "SKILL.md":
                extra_files.append({
                    "path": str(p.relative_to(sdir)).replace("\\", "/"),
                    "size": p.stat().st_size,
                })
    return JSONResponse({"skill": dict(row), "content": content, "files": extra_files})


async def read_skill_file(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    rel = request.query_params.get("path", "")
    fp = security.safe_resolve(config.SKILLS_DIR / slug, rel)
    if not fp.is_file():
        raise HTTPException(status_code=404, detail="Archivo no encontrado.")
    return JSONResponse({"path": rel, "content": fp.read_text(encoding="utf-8", errors="replace")})


async def create_skill(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:skills")
    body = await request.json()
    name = str(body.get("name", "")).strip()
    if not name:
        raise HTTPException(status_code=400, detail="Nombre obligatorio.")
    slug = security.sanitize_slug(body.get("slug") or name)
    category = str(body.get("category", "ThunderMC")).strip()[:40]
    description = str(body.get("description", "")).strip()[:500]
    content = str(body.get("content", "")).strip() or (
        f"---\nname: {slug}\ndescription: {description or name}\n---\n\n# {name}\n\n## Procedimiento\n\n1. Paso uno.\n"
    )
    now = int(time.time())
    with db.db_session() as conn:
        if conn.execute("SELECT slug FROM skills WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=409, detail="Esa skill ya existe.")
        conn.execute(
            """
            INSERT INTO skills (slug, name, category, description, triggers, has_scripts, updated_at, updated_by)
            VALUES (?, ?, ?, ?, '', 0, ?, ?)
            """,
            (slug, name, category, description, now, user["username"]),
        )
        sdir = config.SKILLS_DIR / slug
        sdir.mkdir(parents=True, exist_ok=True)
        (sdir / "SKILL.md").write_text(content, encoding="utf-8", newline="\n")
        db.log_audit(conn, user["username"], user["role"], "SKILL_CREATE", slug, category, security.client_ip(request))
    return JSONResponse({"slug": slug}, status_code=201)


async def update_skill(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:skills")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM skills WHERE slug=?", (slug,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Skill no encontrada.")
        name = str(body.get("name", row["name"])).strip()[:80]
        category = str(body.get("category", row["category"])).strip()[:40]
        description = str(body.get("description", row["description"])).strip()[:600]
        content = body.get("content")
        conn.execute(
            "UPDATE skills SET name=?, category=?, description=?, updated_at=?, updated_by=? WHERE slug=?",
            (name, category, description, int(time.time()), user["username"], slug),
        )
        if content is not None:
            sdir = config.SKILLS_DIR / slug
            sdir.mkdir(parents=True, exist_ok=True)
            (sdir / "SKILL.md").write_text(str(content), encoding="utf-8", newline="\n")
        db.log_audit(conn, user["username"], user["role"], "SKILL_UPDATE", slug, "", security.client_ip(request))
    return JSONResponse({"ok": True})


async def delete_skill(request: Request) -> JSONResponse:
    user = security.require_permission(request, "delete:any")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        if not conn.execute("SELECT slug FROM skills WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=404, detail="Skill no encontrada.")
        conn.execute("DELETE FROM skills WHERE slug=?", (slug,))
        db.log_audit(conn, user["username"], user["role"], "SKILL_DELETE", slug, "", security.client_ip(request))
    sdir = config.SKILLS_DIR / slug
    if sdir.is_dir():
        shutil.rmtree(sdir, ignore_errors=True)
    return JSONResponse({"ok": True})


routes = [
    Route("/api/skills", list_skills, methods=["GET"]),
    Route("/api/skills", create_skill, methods=["POST"]),
    Route("/api/skills/{slug}", get_skill, methods=["GET"]),
    Route("/api/skills/{slug}", update_skill, methods=["PUT"]),
    Route("/api/skills/{slug}", delete_skill, methods=["DELETE"]),
    Route("/api/skills/{slug}/file", read_skill_file, methods=["GET"]),
]

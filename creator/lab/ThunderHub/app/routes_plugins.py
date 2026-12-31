from __future__ import annotations

import hashlib
import json
import shutil
import time
from pathlib import Path
from typing import Any

from starlette.exceptions import HTTPException
from starlette.requests import Request
from starlette.responses import FileResponse, JSONResponse
from starlette.routing import Route

from . import config, db, security


def _build_tree(root: Path, rel_prefix: str = "") -> list[dict[str, Any]]:
    if not root.is_dir():
        return []
    entries = []
    for p in sorted(root.iterdir(), key=lambda x: (not x.is_dir(), x.name.lower())):
        if p.name.startswith(".") or p.name in ("bin", "target", "build", "__pycache__"):
            continue
        rel = f"{rel_prefix}/{p.name}".lstrip("/")
        if p.is_dir():
            entries.append({"name": p.name, "path": rel, "type": "dir", "children": _build_tree(p, rel)})
        else:
            entries.append({"name": p.name, "path": rel, "type": "file", "size": p.stat().st_size, "ext": p.suffix.lower()})
    return entries


def _count_files(root: Path) -> int:
    if not root.is_dir():
        return 0
    return sum(1 for p in root.rglob("*") if p.is_file() and not any(part in ("bin", "target", "build") for part in p.parts))


async def list_plugins(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    q = request.query_params.get("q", "").strip().lower()
    cat = request.query_params.get("category", "").strip().lower()

    with db.db_session() as conn:
        rows = conn.execute("SELECT * FROM plugins ORDER BY name COLLATE NOCASE ASC").fetchall()
        rel_counts = {
            r["plugin_slug"]: {"count": r["cnt"], "latest": r["latest_ver"]}
            for r in conn.execute(
                """
                SELECT plugin_slug, COUNT(*) AS cnt,
                       (SELECT version FROM plugin_releases r2 WHERE r2.plugin_slug = r1.plugin_slug ORDER BY created_at DESC LIMIT 1) AS latest_ver
                FROM plugin_releases r1 GROUP BY plugin_slug
                """
            ).fetchall()
        }

    items = []
    categories = set()
    for r in rows:
        categories.add(r["category"])
        if q and q not in r["name"].lower() and q not in r["slug"].lower() and q not in r["description"].lower():
            continue
        if cat and r["category"].lower() != cat:
            continue
        pdir = config.PLUGINS_DIR / r["slug"]
        rc = rel_counts.get(r["slug"], {"count": 0, "latest": None})
        items.append({
            "slug": r["slug"],
            "name": r["name"],
            "version": rc["latest"] or r["version"],
            "mc_version": r["mc_version"],
            "category": r["category"],
            "status": r["status"],
            "description": r["description"],
            "main_class": r["main_class"],
            "dependencies": json.loads(r["dependencies"] or "[]"),
            "commands": json.loads(r["commands_json"] or "[]"),
            "permissions": json.loads(r["permissions_json"] or "[]"),
            "deployed_servers": json.loads(r["deployed_servers"] or "[]"),
            "updated_at": r["updated_at"],
            "updated_by": r["updated_by"],
            "code_files": _count_files(pdir / "code"),
            "doc_files": _count_files(pdir / "docs"),
            "releases_count": rc["count"],
        })
    return JSONResponse({"plugins": items, "categories": sorted(categories)})


async def create_plugin(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:plugins")
    body = await request.json()
    name = str(body.get("name", "")).strip()
    if not name or len(name) < 2:
        raise HTTPException(status_code=400, detail="Nombre de plugin obligatorio.")
    slug = security.sanitize_slug(body.get("slug") or name)
    version = str(body.get("version", "1.0.0")).strip()[:32]
    mc_version = str(body.get("mc_version", "1.21.11")).strip()[:32]
    category = str(body.get("category", "Gameplay")).strip()[:40]
    description = str(body.get("description", "")).strip()[:400]
    main_class = str(body.get("main_class", f"com.thundermc.{slug.replace('_', '')}.{name.replace(' ', '')}Plugin")).strip()
    allowed_srvs = {"pruebas", "survival", "lobby", "proxy"}
    deployed = sorted({str(s).strip().lower() for s in (body.get("deployed_servers") or []) if str(s).strip().lower() in allowed_srvs})

    now = int(time.time())
    with db.db_session() as conn:
        if conn.execute("SELECT slug FROM plugins WHERE slug = ?", (slug,)).fetchone():
            raise HTTPException(status_code=409, detail=f"El plugin '{slug}' ya existe.")
        conn.execute(
            """
            INSERT INTO plugins (slug, name, version, mc_version, category, status, description, main_class, deployed_servers, updated_at, updated_by)
            VALUES (?, ?, ?, ?, ?, 'active', ?, ?, ?, ?, ?)
            """,
            (slug, name, version, mc_version, category, description, main_class, json.dumps(deployed), now, user["username"]),
        )
        pdir = config.PLUGINS_DIR / slug
        (pdir / "code" / "resources").mkdir(parents=True, exist_ok=True)
        (pdir / "code" / "src").mkdir(parents=True, exist_ok=True)
        (pdir / "docs").mkdir(parents=True, exist_ok=True)

        (pdir / "code" / "resources" / "plugin.yml").write_text(
            f"name: {name}\nversion: '{version}'\nmain: {main_class}\napi-version: '1.21'\n",
            encoding="utf-8",
        )
        (pdir / "docs" / "01-overview.md").write_text(
            f"# {name}\n\n{description or 'Documentacion tecnica del plugin.'}\n\n"
            f"## Informacion General\n\n- **Version:** `{version}`\n- **Servidor:** Paper `{mc_version}`\n"
            f"- **Categoria:** {category}\n- **Clase principal:** `{main_class}`\n\n"
            f"## Comandos y Permisos\n\n| Comando | Permiso | Descripcion |\n| --- | --- | --- |\n| `/{slug}` | `{slug}.use` | Comando principal |\n",
            encoding="utf-8",
        )
        db.log_audit(conn, user["username"], user["role"], "PLUGIN_CREATE", slug, f"v{version} ({category})", security.client_ip(request))
    return JSONResponse({"slug": slug, "name": name}, status_code=201)


async def get_plugin(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM plugins WHERE slug = ?", (slug,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Plugin no encontrado.")
        releases = [dict(r) for r in conn.execute("SELECT * FROM plugin_releases WHERE plugin_slug = ? ORDER BY created_at DESC", (slug,)).fetchall()]

    pdir = config.PLUGINS_DIR / slug
    return JSONResponse({
        "plugin": {
            "slug": row["slug"],
            "name": row["name"],
            "version": row["version"],
            "mc_version": row["mc_version"],
            "category": row["category"],
            "status": row["status"],
            "description": row["description"],
            "main_class": row["main_class"],
            "dependencies": json.loads(row["dependencies"] or "[]"),
            "commands": json.loads(row["commands_json"] or "[]"),
            "permissions": json.loads(row["permissions_json"] or "[]"),
            "deployed_servers": json.loads(row["deployed_servers"] or "[]"),
            "updated_at": row["updated_at"],
            "updated_by": row["updated_by"],
        },
        "code_tree": _build_tree(pdir / "code", "code"),
        "docs_tree": _build_tree(pdir / "docs", "docs"),
        "releases": releases,
    })


async def update_plugin_meta(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:plugins")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM plugins WHERE slug = ?", (slug,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Plugin no encontrado.")
        allowed_srvs = {"pruebas", "survival", "lobby", "proxy"}
        if "deployed_servers" in body:
            dep_val = json.dumps(sorted({str(s).strip().lower() for s in (body.get("deployed_servers") or []) if str(s).strip().lower() in allowed_srvs}))
        else:
            dep_val = row["deployed_servers"] or "[]"
        conn.execute(
            """
            UPDATE plugins SET name=?, version=?, mc_version=?, category=?, status=?, description=?, deployed_servers=?, updated_at=?, updated_by=?
            WHERE slug=?
            """,
            (
                str(body.get("name", row["name"])).strip()[:80],
                str(body.get("version", row["version"])).strip()[:32],
                str(body.get("mc_version", row["mc_version"])).strip()[:32],
                str(body.get("category", row["category"])).strip()[:40],
                str(body.get("status", row["status"])).strip()[:24],
                str(body.get("description", row["description"])).strip()[:600],
                dep_val,
                int(time.time()),
                user["username"],
                slug,
            ),
        )
        db.log_audit(conn, user["username"], user["role"], "PLUGIN_UPDATE_META", slug, "", security.client_ip(request))
    return JSONResponse({"ok": True})


async def read_plugin_file(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    rel = request.query_params.get("path", "")
    pdir = config.PLUGINS_DIR / slug
    target = security.safe_resolve(pdir, rel)
    if not target.is_file():
        raise HTTPException(status_code=404, detail="Archivo no encontrado.")
    if target.stat().st_size > 2 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="Archivo demasiado grande para visor de texto.")
    content = target.read_text(encoding="utf-8", errors="replace")
    return JSONResponse({
        "path": rel.replace("\\", "/").lstrip("/"),
        "name": target.name,
        "ext": target.suffix.lower(),
        "size": target.stat().st_size,
        "content": content,
    })


async def save_plugin_file(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:plugins")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    rel = str(body.get("path", "")).strip()
    content = str(body.get("content", ""))
    if not rel or not (rel.startswith("code/") or rel.startswith("docs/")):
        raise HTTPException(status_code=400, detail="La ruta debe comenzar con 'code/' o 'docs/'.")
    pdir = config.PLUGINS_DIR / slug
    target = security.safe_resolve(pdir, rel)
    security.validate_filename_ext(target, allow_binary=False)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(content, encoding="utf-8", newline="\n")
    with db.db_session() as conn:
        conn.execute("UPDATE plugins SET updated_at=?, updated_by=? WHERE slug=?", (int(time.time()), user["username"], slug))
        db.log_audit(conn, user["username"], user["role"], "PLUGIN_FILE_SAVE", f"{slug}:{rel}", f"{len(content)} chars", security.client_ip(request))
    return JSONResponse({"ok": True, "path": rel, "size": target.stat().st_size})


async def delete_plugin_file(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:plugins")
    slug = security.sanitize_slug(request.path_params["slug"])
    rel = request.query_params.get("path", "").strip()
    if not rel or not (rel.startswith("code/") or rel.startswith("docs/")):
        raise HTTPException(status_code=400, detail="Ruta invalida.")
    pdir = config.PLUGINS_DIR / slug
    target = security.safe_resolve(pdir, rel)
    if not target.is_file():
        raise HTTPException(status_code=404, detail="Archivo no encontrado.")
    target.unlink()
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "PLUGIN_FILE_DELETE", f"{slug}:{rel}", "", security.client_ip(request))
    return JSONResponse({"ok": True})


async def upload_release(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:plugins")
    slug = security.sanitize_slug(request.path_params["slug"])
    form = await request.form()
    up = form.get("file")
    version = str(form.get("version", "1.0.0")).strip()[:32]
    changelog = str(form.get("changelog", "")).strip()[:2000]
    if up is None or not hasattr(up, "read"):
        raise HTTPException(status_code=400, detail="Archivo .jar obligatorio.")
    fname = Path(str(getattr(up, "filename", "plugin.jar"))).name
    if not fname.lower().endswith(".jar"):
        raise HTTPException(status_code=400, detail="Solo se permiten builds .jar.")

    raw = await up.read()
    if len(raw) > config.MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=413, detail="Archivo demasiado grande.")
    sha = hashlib.sha256(raw).hexdigest()
    now = int(time.time())

    rel_dir = config.BUILDS_DIR / slug
    rel_dir.mkdir(parents=True, exist_ok=True)
    safe_name = f"{now}_{security.sanitize_slug(Path(fname).stem)}.jar"
    (rel_dir / safe_name).write_bytes(raw)

    with db.db_session() as conn:
        if not conn.execute("SELECT slug FROM plugins WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=404, detail="Plugin no encontrado.")
        cur = conn.execute(
            """
            INSERT INTO plugin_releases (plugin_slug, version, filename, sha256, size_bytes, changelog, uploaded_by, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (slug, version, safe_name, sha, len(raw), changelog, user["username"], now),
        )
        conn.execute("UPDATE plugins SET version=?, updated_at=?, updated_by=? WHERE slug=?", (version, now, user["username"], slug))
        db.log_audit(conn, user["username"], user["role"], "PLUGIN_RELEASE_UPLOAD", f"{slug}@{version}", f"{fname} ({len(raw)} B)", security.client_ip(request))
        rel = dict(conn.execute("SELECT * FROM plugin_releases WHERE id=?", (cur.lastrowid,)).fetchone())
    return JSONResponse({"release": rel}, status_code=201)


async def download_release(request: Request) -> FileResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    rid = int(request.path_params["release_id"])
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM plugin_releases WHERE id=? AND plugin_slug=?", (rid, slug)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Release no encontrado.")
    fp = security.safe_resolve(config.BUILDS_DIR / slug, row["filename"])
    if not fp.is_file():
        raise HTTPException(status_code=404, detail="Archivo JAR no encontrado en storage.")
    return FileResponse(str(fp), filename=f"{slug}-{row['version']}.jar", media_type="application/java-archive")


async def delete_plugin(request: Request) -> JSONResponse:
    user = security.require_permission(request, "delete:any")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        if not conn.execute("SELECT slug FROM plugins WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=404, detail="Plugin no encontrado.")
        conn.execute("DELETE FROM plugins WHERE slug=?", (slug,))
        db.log_audit(conn, user["username"], user["role"], "PLUGIN_DELETE", slug, "", security.client_ip(request))
    for d in (config.PLUGINS_DIR / slug, config.BUILDS_DIR / slug):
        if d.is_dir():
            shutil.rmtree(d, ignore_errors=True)
    return JSONResponse({"ok": True})


routes = [
    Route("/api/plugins", list_plugins, methods=["GET"]),
    Route("/api/plugins", create_plugin, methods=["POST"]),
    Route("/api/plugins/{slug}", get_plugin, methods=["GET"]),
    Route("/api/plugins/{slug}", update_plugin_meta, methods=["PATCH"]),
    Route("/api/plugins/{slug}", delete_plugin, methods=["DELETE"]),
    Route("/api/plugins/{slug}/file", read_plugin_file, methods=["GET"]),
    Route("/api/plugins/{slug}/file", save_plugin_file, methods=["PUT"]),
    Route("/api/plugins/{slug}/file", delete_plugin_file, methods=["DELETE"]),
    Route("/api/plugins/{slug}/releases", upload_release, methods=["POST"]),
    Route("/api/plugins/{slug}/releases/{release_id:int}/download", download_release, methods=["GET"]),
]

from __future__ import annotations

import io
import json
import shutil
import time
import zipfile
from pathlib import Path

import yaml
from starlette.exceptions import HTTPException
from starlette.requests import Request
from starlette.responses import FileResponse, JSONResponse, Response
from starlette.routing import Route

from . import config, db, security
from .routes_plugins import _build_tree, _count_files

TEMPLATES: dict[str, dict[str, str]] = {
    "itemsadder_weapon": {
        "README.md": "# Prototipo Arma ItemsAdder\n\nDefine aqui la spec, lore, stats y comandos de prueba.\n",
        "configs/weapon_item.yml": (
            "info:\n  namespace: thunder_weapons\nitems:\n  mi_arma_custom:\n"
            "    display_name: \"&#FEEB00&lArma Prototipo\"\n"
            "    resource:\n      material: NETHERITE_SWORD\n      generate: false\n      model_path: item/mi_arma_custom\n"
        ),
    },
    "deluxemenus_gui": {
        "README.md": "# Menu DeluxeMenus ThunderMC\n\nRecuerda usar `item_flags: [HIDE_ATTRIBUTES, HIDE_ENCHANTS]` y titulo `&0&l|&r &0Categoria » &8Subtitulo`.\n",
        "menu.yml": (
            "menu_title: '&0&l|&r &0Menu » &8Prototipo'\n"
            "open_command: prototipo\n"
            "size: 54\n"
            "items:\n"
            "  ejemplo:\n"
            "    material: NETHER_STAR\n"
            "    slot: 22\n"
            "    display_name: '&#FEEB00&lAccion Principal'\n"
            "    item_flags:\n"
            "      - HIDE_ATTRIBUTES\n"
            "      - HIDE_ENCHANTS\n"
            "    lore:\n"
            "      - '&7Descripcion breve de la accion.'\n"
            "      - ''\n"
            "      - '&#FEEB00▶ &fClic para ejecutar'\n"
        ),
    },
    "mythicmobs_boss": {
        "README.md": "# Diseno Boss MythicMobs 5.11.2\n\nDocumenta EHP, TTK, fases (100% / 60% / 25%), telegrafias y pity drops.\n",
        "mobs/boss_prototipo.yml": (
            "BossPrototipo:\n"
            "  Type: IRON_GOLEM\n"
            "  Display: '&#FF4D4D&lGuardian de Pruebas'\n"
            "  Health: 2500\n"
            "  Damage: 14\n"
            "  Options:\n"
            "    MovementSpeed: 0.28\n"
            "    PreventOtherDrops: true\n"
            "  Skills:\n"
            "    - model{mid=hydra;n=false} @self ~onSpawn\n"
        ),
    },
    "plugin_spec": {
        "README.md": "# Especificacion Tecnica de Plugin (Paper 1.21.11)\n\n## 1. Objetivo\n\n## 2. Arquitectura & Persistencia\n\n## 3. Red Teaming (Concurrencia, MSPT, Bedrock)\n",
        "config.yml": "enabled: true\ndebug: false\n",
    },
    "empty": {
        "README.md": "# Nuevo Proyecto de Laboratorio\n\nNotas y prototipos del equipo.\n",
    },
}


async def list_lab_projects(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    q = request.query_params.get("q", "").strip().lower()
    with db.db_session() as conn:
        rows = conn.execute("SELECT * FROM lab_projects ORDER BY updated_at DESC, name COLLATE NOCASE ASC").fetchall()
    out = []
    for r in rows:
        if q and q not in r["name"].lower() and q not in r["slug"].lower() and q not in r["description"].lower():
            continue
        item = dict(r)
        item["files_count"] = _count_files(config.LAB_DIR / r["slug"])
        out.append(item)
    return JSONResponse({"projects": out, "templates": list(TEMPLATES.keys())})


async def create_lab_project(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    body = await request.json()
    name = str(body.get("name", "")).strip()
    if not name:
        raise HTTPException(status_code=400, detail="Nombre del proyecto obligatorio.")
    slug = security.sanitize_slug(body.get("slug") or name)
    kind = str(body.get("kind", "experiment")).strip()[:32]
    description = str(body.get("description", "")).strip()[:500]
    template = str(body.get("template", "empty")).strip()
    tpl_files = TEMPLATES.get(template, TEMPLATES["empty"])

    now = int(time.time())
    with db.db_session() as conn:
        if conn.execute("SELECT slug FROM lab_projects WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=409, detail=f"El proyecto '{slug}' ya existe en Laboratorio.")
        conn.execute(
            """
            INSERT INTO lab_projects (slug, name, kind, status, description, created_at, updated_at, created_by)
            VALUES (?, ?, ?, 'active', ?, ?, ?, ?)
            """,
            (slug, name, kind, description, now, now, user["username"]),
        )
        pdir = config.LAB_DIR / slug
        pdir.mkdir(parents=True, exist_ok=True)
        for rel, content in tpl_files.items():
            fp = security.safe_resolve(pdir, rel)
            fp.parent.mkdir(parents=True, exist_ok=True)
            fp.write_text(content, encoding="utf-8", newline="\n")
        db.log_audit(conn, user["username"], user["role"], "LAB_PROJECT_CREATE", slug, f"template={template}", security.client_ip(request))
    return JSONResponse({"slug": slug, "name": name}, status_code=201)


async def get_lab_project(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM lab_projects WHERE slug=?", (slug,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Proyecto no encontrado.")
    pdir = config.LAB_DIR / slug
    return JSONResponse({"project": dict(row), "tree": _build_tree(pdir)})


async def read_lab_file(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    rel = request.query_params.get("path", "")
    fp = security.safe_resolve(config.LAB_DIR / slug, rel)
    if not fp.is_file():
        raise HTTPException(status_code=404, detail="Archivo no encontrado.")
    if fp.stat().st_size > 2 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="Archivo demasiado grande.")
    return JSONResponse({
        "path": rel.replace("\\", "/").lstrip("/"),
        "name": fp.name,
        "ext": fp.suffix.lower(),
        "size": fp.stat().st_size,
        "content": fp.read_text(encoding="utf-8", errors="replace"),
    })


async def save_lab_file(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    body = await request.json()
    rel = str(body.get("path", "")).strip()
    content = str(body.get("content", ""))
    if not rel:
        raise HTTPException(status_code=400, detail="Ruta de archivo obligatoria.")

    fp = security.safe_resolve(config.LAB_DIR / slug, rel)
    security.validate_filename_ext(fp, allow_binary=False)

    # Validacion sintactica opcional para YAML / JSON (devuelve aviso sin bloquear si se pide, o valida)
    lint_warning = None
    if fp.suffix.lower() in (".yml", ".yaml"):
        try:
            yaml.safe_load(content)
        except Exception as exc:
            lint_warning = f"YAML syntax warning: {exc}"
    elif fp.suffix.lower() == ".json":
        try:
            json.loads(content)
        except Exception as exc:
            lint_warning = f"JSON syntax warning: {exc}"

    fp.parent.mkdir(parents=True, exist_ok=True)
    fp.write_text(content, encoding="utf-8", newline="\n")
    with db.db_session() as conn:
        conn.execute("UPDATE lab_projects SET updated_at=? WHERE slug=?", (int(time.time()), slug))
        db.log_audit(conn, user["username"], user["role"], "LAB_FILE_SAVE", f"{slug}:{rel}", f"{len(content)} chars", security.client_ip(request))
    return JSONResponse({"ok": True, "path": rel, "size": fp.stat().st_size, "lint_warning": lint_warning})


async def delete_lab_file(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    rel = request.query_params.get("path", "").strip()
    fp = security.safe_resolve(config.LAB_DIR / slug, rel)
    if not fp.is_file():
        raise HTTPException(status_code=404, detail="Archivo no encontrado.")
    fp.unlink()
    with db.db_session() as conn:
        db.log_audit(conn, user["username"], user["role"], "LAB_FILE_DELETE", f"{slug}:{rel}", "", security.client_ip(request))
    return JSONResponse({"ok": True})


async def upload_lab_file(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:lab")
    slug = security.sanitize_slug(request.path_params["slug"])
    form = await request.form()
    up = form.get("file")
    folder = str(form.get("folder", "")).strip().strip("/")
    if up is None or not hasattr(up, "read"):
        raise HTTPException(status_code=400, detail="Archivo obligatorio.")
    fname = Path(str(getattr(up, "filename", "file.txt"))).name
    rel = f"{folder}/{fname}".lstrip("/")
    fp = security.safe_resolve(config.LAB_DIR / slug, rel)
    security.validate_filename_ext(fp, allow_binary=True)
    raw = await up.read()
    if len(raw) > config.MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=413, detail="Archivo demasiado grande.")
    fp.parent.mkdir(parents=True, exist_ok=True)
    fp.write_bytes(raw)
    with db.db_session() as conn:
        conn.execute("UPDATE lab_projects SET updated_at=? WHERE slug=?", (int(time.time()), slug))
        db.log_audit(conn, user["username"], user["role"], "LAB_FILE_UPLOAD", f"{slug}:{rel}", f"{len(raw)} B", security.client_ip(request))
    return JSONResponse({"ok": True, "path": rel, "size": len(raw)}, status_code=201)


async def read_lab_raw(request: Request) -> FileResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    rel = request.query_params.get("path", "")
    fp = security.safe_resolve(config.LAB_DIR / slug, rel)
    if not fp.is_file():
        raise HTTPException(status_code=404, detail="Archivo no encontrado.")
    return FileResponse(str(fp), headers={"Cache-Control": "no-cache"})


async def download_lab_project(request: Request) -> Response:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    pdir = config.LAB_DIR / slug
    if not pdir.is_dir():
        raise HTTPException(status_code=404, detail="Proyecto no encontrado.")
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for p in sorted(pdir.rglob("*")):
            if p.is_file():
                zf.write(p, str(p.relative_to(pdir)).replace("\\", "/"))
    return Response(
        content=buf.getvalue(),
        media_type="application/zip",
        headers={"Content-Disposition": f'attachment; filename="{slug}.zip"'},
    )


async def delete_lab_project(request: Request) -> JSONResponse:
    user = security.require_permission(request, "delete:any")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        if not conn.execute("SELECT slug FROM lab_projects WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=404, detail="Proyecto no encontrado.")
        conn.execute("DELETE FROM lab_projects WHERE slug=?", (slug,))
        db.log_audit(conn, user["username"], user["role"], "LAB_PROJECT_DELETE", slug, "", security.client_ip(request))
    pdir = config.LAB_DIR / slug
    if pdir.is_dir():
        shutil.rmtree(pdir, ignore_errors=True)
    return JSONResponse({"ok": True})


routes = [
    Route("/api/lab/projects", list_lab_projects, methods=["GET"]),
    Route("/api/lab/projects", create_lab_project, methods=["POST"]),
    Route("/api/lab/projects/{slug}", get_lab_project, methods=["GET"]),
    Route("/api/lab/projects/{slug}", delete_lab_project, methods=["DELETE"]),
    Route("/api/lab/projects/{slug}/file", read_lab_file, methods=["GET"]),
    Route("/api/lab/projects/{slug}/file", save_lab_file, methods=["PUT"]),
    Route("/api/lab/projects/{slug}/file", delete_lab_file, methods=["DELETE"]),
    Route("/api/lab/projects/{slug}/raw", read_lab_raw, methods=["GET"]),
    Route("/api/lab/projects/{slug}/upload", upload_lab_file, methods=["POST"]),
    Route("/api/lab/projects/{slug}/download", download_lab_project, methods=["GET"]),
]

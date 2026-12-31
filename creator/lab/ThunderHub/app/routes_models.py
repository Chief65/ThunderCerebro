from __future__ import annotations

import base64
import io
import json
import shutil
import time
import zipfile
from pathlib import Path

from starlette.exceptions import HTTPException
from starlette.requests import Request
from starlette.responses import FileResponse, JSONResponse, Response
from starlette.routing import Route

from . import bbmodel_engine, config, db, security, thumb_renderer


async def list_models(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    q = request.query_params.get("q", "").strip().lower()
    target = request.query_params.get("target", "").strip().lower()
    with db.db_session() as conn:
        rows = conn.execute("SELECT * FROM models ORDER BY created_at DESC, name COLLATE NOCASE ASC").fetchall()
    out = []
    for r in rows:
        if target and r["target"] != target:
            continue
        if q and q not in r["name"].lower() and q not in r["slug"].lower() and q not in r["command"].lower():
            continue
        out.append({
            "slug": r["slug"],
            "name": r["name"],
            "target": r["target"],
            "namespace": r["namespace"],
            "material": r["material"],
            "command": r["command"],
            "category": r["category"],
            "bones": r["bones"],
            "cubes": r["cubes"],
            "animations": json.loads(r["animations_json"] or "[]"),
            "size_bytes": r["size_bytes"],
            "source_format": r["source_format"],
            "notes": r["notes"],
            "created_at": r["created_at"],
            "created_by": r["created_by"],
        })
    return JSONResponse({"models": out})


async def get_model(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM models WHERE slug = ?", (slug,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Modelo no encontrado.")

    mdir = config.MODELS_DIR / slug
    model_path = security.safe_resolve(mdir, row["model_file"])
    if not model_path.is_file():
        raise HTTPException(status_code=404, detail="Archivo de geometria no encontrado.")

    model_json = json.loads(model_path.read_text(encoding="utf-8", errors="replace"))
    # Para Java Item JSON con herencia "parent", resolver elementos desde el padre si existen en storage
    if "elements" not in model_json and "parent" in model_json:
        parent_ref = str(model_json["parent"]).split("/")[-1]
        for cand in config.MODELS_DIR.rglob(f"{parent_ref}.json"):
            try:
                pjson = json.loads(cand.read_text(encoding="utf-8"))
                if "elements" in pjson:
                    merged = dict(pjson)
                    merged["textures"] = {**pjson.get("textures", {}), **model_json.get("textures", {})}
                    model_json = merged
                    break
            except Exception:
                pass

    # Cargar texturas como data URLs para el visor 3D del navegador
    textures_data: dict[str, str] = {}
    if row["target"] == "itemsadder":
        for tex_rel in json.loads(row["textures_json"] or "[]"):
            tp = security.safe_resolve(mdir, tex_rel)
            if tp.is_file():
                b64 = base64.b64encode(tp.read_bytes()).decode("ascii")
                textures_data[tp.stem] = f"data:image/png;base64,{b64}"

    files_list = []
    if mdir.is_dir():
        for p in sorted(mdir.rglob("*")):
            if p.is_file():
                files_list.append({
                    "path": str(p.relative_to(mdir)).replace("\\", "/"),
                    "size": p.stat().st_size,
                })

    return JSONResponse({
        "model": {
            "slug": row["slug"],
            "name": row["name"],
            "target": row["target"],
            "namespace": row["namespace"],
            "material": row["material"],
            "command": row["command"],
            "category": row["category"],
            "bones": row["bones"],
            "cubes": row["cubes"],
            "animations": json.loads(row["animations_json"] or "[]"),
            "size_bytes": row["size_bytes"],
            "source_format": row["source_format"],
            "notes": row["notes"],
            "created_at": row["created_at"],
            "created_by": row["created_by"],
        },
        "viewer_payload": {
            "kind": "bbmodel" if model_path.suffix.lower() == ".bbmodel" else "java_json",
            "data": model_json,
            "textures": textures_data,
        },
        "files": files_list,
    })


async def convert_and_store_bbmodel(request: Request) -> JSONResponse:
    user = security.require_permission(request, "write:models")
    form = await request.form()
    up = form.get("file")
    if up is None or not hasattr(up, "read"):
        raise HTTPException(status_code=400, detail="Adjunta un archivo .bbmodel.")
    filename = Path(str(getattr(up, "filename", "model.bbmodel"))).name
    if not filename.lower().endswith(".bbmodel"):
        raise HTTPException(status_code=400, detail="Solo se admiten archivos .bbmodel.")

    raw = await up.read()
    if len(raw) > config.MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=413, detail="Archivo .bbmodel demasiado grande.")

    namespace = security.sanitize_slug(str(form.get("namespace", "thunder_weapons")) or "thunder_weapons")
    force_target = str(form.get("target", "auto")).strip().lower()
    if force_target not in ("auto", "itemsadder", "modelengine"):
        force_target = "auto"
    material_override = str(form.get("material", "")).strip().upper()
    save_to_catalog = str(form.get("save_to_catalog", "true")).lower() in ("1", "true", "yes")

    try:
        res = bbmodel_engine.process_bbmodel_bytes(
            raw_bytes=raw,
            filename=filename,
            namespace=namespace,
            force_target=force_target,
            material_override=material_override,
        )
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Error procesando .bbmodel: {exc}") from exc

    slug = res["slug"]
    now = int(time.time())
    saved_slug = slug

    if save_to_catalog:
        mdir = config.MODELS_DIR / slug
        if mdir.exists():
            shutil.rmtree(mdir)
        mdir.mkdir(parents=True, exist_ok=True)
        for rel, content in res["files"].items():
            out_p = security.safe_resolve(mdir, rel)
            out_p.parent.mkdir(parents=True, exist_ok=True)
            out_p.write_bytes(content)

        try:
            thumb_renderer.generate_and_cache_thumb(
                mdir, res["primary_model_rel"], res["target"], res.get("textures_rel", []), config.MODELS_DIR
            )
        except Exception:
            pass

        with db.db_session() as conn:
            conn.execute(
                """
                INSERT INTO models (slug, name, target, namespace, material, command, category, bones, cubes, animations_json, size_bytes, source_format, model_file, textures_json, notes, created_at, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(slug) DO UPDATE SET
                    name=excluded.name, target=excluded.target, namespace=excluded.namespace, material=excluded.material,
                    command=excluded.command, bones=excluded.bones, cubes=excluded.cubes, animations_json=excluded.animations_json,
                    size_bytes=excluded.size_bytes, model_file=excluded.model_file, textures_json=excluded.textures_json,
                    notes=excluded.notes, created_at=excluded.created_at, created_by=excluded.created_by
                """,
                (
                    slug,
                    res["name"],
                    res["target"],
                    res["namespace"],
                    res["material"],
                    res["command"],
                    "ModelEngine R4" if res["target"] == "modelengine" else "ItemsAdder 3D",
                    res["bones"],
                    res["cubes"],
                    json.dumps(res["animations"]),
                    res["optimized_bytes"],
                    res["reason"],
                    res["primary_model_rel"],
                    json.dumps(res.get("textures_rel", [])),
                    f"Optimizado desde {res['source_bytes']:,} B -> {res['optimized_bytes']:,} B ({res['reason']})",
                    now,
                    user["username"],
                ),
            )
            db.log_audit(conn, user["username"], user["role"], "MODEL_CONVERT", slug, f"target={res['target']} {res['source_bytes']}B->{res['optimized_bytes']}B", security.client_ip(request))

    savings_pct = round((1.0 - res["optimized_bytes"] / max(1, res["source_bytes"])) * 100.0, 1)
    return JSONResponse({
        "slug": saved_slug,
        "name": res["name"],
        "target": res["target"],
        "reason": res["reason"],
        "command": res["command"],
        "bones": res["bones"],
        "cubes": res["cubes"],
        "animations": res["animations"],
        "source_bytes": res["source_bytes"],
        "optimized_bytes": res["optimized_bytes"],
        "savings_pct": savings_pct,
        "files": [{"path": k, "size": len(v)} for k, v in sorted(res["files"].items())],
        "zip_base64": base64.b64encode(res["zip_bytes"]).decode("ascii"),
        "saved_to_catalog": save_to_catalog,
    })


async def download_model_zip(request: Request) -> Response:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    mdir = config.MODELS_DIR / slug
    if not mdir.is_dir():
        raise HTTPException(status_code=404, detail="Paquete del modelo no encontrado.")
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for p in sorted(mdir.rglob("*")):
            if p.is_file():
                zf.write(p, str(p.relative_to(mdir)).replace("\\", "/"))
    return Response(
        content=buf.getvalue(),
        media_type="application/zip",
        headers={"Content-Disposition": f'attachment; filename="{slug}_optimized.zip"'},
    )


async def delete_model(request: Request) -> JSONResponse:
    user = security.require_permission(request, "delete:any")
    slug = security.sanitize_slug(request.path_params["slug"])
    with db.db_session() as conn:
        if not conn.execute("SELECT slug FROM models WHERE slug=?", (slug,)).fetchone():
            raise HTTPException(status_code=404, detail="Modelo no encontrado.")
        conn.execute("DELETE FROM models WHERE slug=?", (slug,))
        db.log_audit(conn, user["username"], user["role"], "MODEL_DELETE", slug, "", security.client_ip(request))
    mdir = config.MODELS_DIR / slug
    if mdir.is_dir():
        shutil.rmtree(mdir, ignore_errors=True)
    return JSONResponse({"ok": True})


async def get_model_thumb(request: Request) -> FileResponse:
    security.require_permission(request, "read:all")
    slug = security.sanitize_slug(request.path_params["slug"])
    refresh = request.query_params.get("refresh") == "1"
    with db.db_session() as conn:
        row = conn.execute("SELECT model_file, target, textures_json FROM models WHERE slug=?", (slug,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Modelo no encontrado.")
    mdir = config.MODELS_DIR / slug
    thumb_path = mdir / "thumb.png"
    if refresh or not thumb_path.is_file():
        thumb_path = thumb_renderer.generate_and_cache_thumb(
            mdir, row["model_file"], row["target"], json.loads(row["textures_json"] or "[]"), config.MODELS_DIR
        )
    return FileResponse(str(thumb_path), media_type="image/png", headers={"Cache-Control": "private, max-age=3600"})


routes = [
    Route("/api/models", list_models, methods=["GET"]),
    Route("/api/models/convert", convert_and_store_bbmodel, methods=["POST"]),
    Route("/api/models/{slug}", get_model, methods=["GET"]),
    Route("/api/models/{slug}", delete_model, methods=["DELETE"]),
    Route("/api/models/{slug}/thumb", get_model_thumb, methods=["GET"]),
    Route("/api/models/{slug}/download", download_model_zip, methods=["GET"]),
]

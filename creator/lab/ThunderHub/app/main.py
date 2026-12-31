from __future__ import annotations

import time
from contextlib import asynccontextmanager

from starlette.applications import Starlette
from starlette.exceptions import HTTPException
from starlette.middleware import Middleware
from starlette.middleware.base import BaseHTTPMiddleware
from starlette.requests import Request
from starlette.responses import FileResponse, JSONResponse, Response
from starlette.routing import Mount, Route
from starlette.staticfiles import StaticFiles

from . import (
    config,
    creator_registry,
    db,
    mc_assets,
    routes_architect,
    routes_auth,
    routes_creator,
    routes_lab,
    routes_models,
    routes_plugins,
    routes_skills,
    security,
    thunder_brain,
)


class SessionAndSecurityMiddleware(BaseHTTPMiddleware):
    async def dispatch(self, request: Request, call_next):
        request.state.user = None
        raw_token = request.cookies.get(config.COOKIE_NAME)
        if raw_token:
            token_hash = security.hash_session_token(raw_token)
            now = int(time.time())
            with db.db_session() as conn:
                row = conn.execute(
                    """
                    SELECT u.id, u.username, u.display_name, u.role, u.is_active, u.must_change_password,
                           s.csrf_token, s.expires_at
                    FROM sessions s
                    JOIN users u ON u.id = s.user_id
                    WHERE s.token_hash = ? AND s.expires_at > ? AND u.is_active = 1
                    """,
                    (token_hash, now),
                ).fetchone()
                if row:
                    request.state.user = {
                        "id": row["id"],
                        "username": row["username"],
                        "display_name": row["display_name"],
                        "role": row["role"],
                        "must_change_password": bool(row["must_change_password"]),
                        "csrf_token": row["csrf_token"],
                        "permissions": sorted(security.ROLE_PERMISSIONS.get(row["role"], set())),
                    }

        response: Response = await call_next(request)
        response.headers.setdefault("X-Content-Type-Options", "nosniff")
        response.headers.setdefault("X-Frame-Options", "DENY")
        response.headers.setdefault("Referrer-Policy", "same-origin")
        if request.url.path.startswith("/static/") or request.url.path == "/":
            response.headers["Cache-Control"] = "no-cache"
        return response


async def health(request: Request) -> JSONResponse:
    return JSONResponse({"status": "ok", "service": "ThunderHub", "version": "1.0.0"})


async def global_search(request: Request) -> JSONResponse:
    security.require_permission(request, "read:all")
    q = request.query_params.get("q", "").strip().lower()
    if not q:
        return JSONResponse({"results": []})
    like = f"%{q}%"
    results = []
    with db.db_session() as conn:
        for r in conn.execute("SELECT slug, name, category, version FROM plugins WHERE lower(name) LIKE ? OR lower(slug) LIKE ? OR lower(description) LIKE ? LIMIT 8", (like, like, like)):
            results.append({"type": "plugin", "slug": r["slug"], "title": r["name"], "subtitle": f"{r['category']} · v{r['version']}"})
        for r in conn.execute("SELECT slug, name, target, command FROM models WHERE lower(name) LIKE ? OR lower(slug) LIKE ? OR lower(command) LIKE ? LIMIT 8", (like, like, like)):
            results.append({"type": "model", "slug": r["slug"], "title": r["name"], "subtitle": f"{r['target']} · {r['command']}"})
        for r in conn.execute("SELECT slug, name, category FROM skills WHERE lower(name) LIKE ? OR lower(slug) LIKE ? OR lower(description) LIKE ? LIMIT 8", (like, like, like)):
            results.append({"type": "skill", "slug": r["slug"], "title": r["name"], "subtitle": f"Skill · {r['category']}"})
        for r in conn.execute("SELECT slug, name, kind FROM lab_projects WHERE lower(name) LIKE ? OR lower(slug) LIKE ? OR lower(description) LIKE ? LIMIT 8", (like, like, like)):
            results.append({"type": "lab", "slug": r["slug"], "title": r["name"], "subtitle": f"Laboratorio · {r['kind']}"})
    return JSONResponse({"results": results})


async def spa_index(request: Request) -> FileResponse:
    return FileResponse(str(config.STATIC_DIR / "index.html"))


async def http_exc_handler(request: Request, exc: HTTPException) -> JSONResponse:
    return JSONResponse({"detail": exc.detail}, status_code=exc.status_code)


@asynccontextmanager
async def lifespan(app: Starlette):
    b_user, b_pass = db.init_db()
    thunder_brain.ensure_brain_seeded()
    creator_registry.ensure_creator_seeded()
    if b_user and b_pass:
        print("=" * 64)
        print(" ThunderHub :: Cuenta ADMIN inicial creada")
        print(f"  Usuario   : {b_user}")
        print(f"  Contrasena: {b_pass}")
        print(f"  Guardada  : {config.DATA_DIR / 'INITIAL_ADMIN_CREDENTIALS.txt'}")
        print("=" * 64)
    yield


routes = [
    Route("/api/health", health, methods=["GET"]),
    Route("/api/search", global_search, methods=["GET"]),
    *routes_auth.routes,
    *routes_plugins.routes,
    *routes_models.routes,
    *routes_skills.routes,
    *routes_lab.routes,
    *routes_architect.routes,
    *routes_creator.routes,
    *mc_assets.routes,
    Mount("/static", app=StaticFiles(directory=str(config.STATIC_DIR)), name="static"),
    Route("/", spa_index, methods=["GET"]),
    Route("/{path:path}", spa_index, methods=["GET"]),
]

app = Starlette(
    debug=False,
    routes=routes,
    middleware=[Middleware(SessionAndSecurityMiddleware)],
    exception_handlers={HTTPException: http_exc_handler},
    lifespan=lifespan,
)

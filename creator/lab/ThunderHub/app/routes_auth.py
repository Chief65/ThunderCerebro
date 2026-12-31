from __future__ import annotations

import secrets
import time
from typing import Any

from starlette.exceptions import HTTPException
from starlette.requests import Request
from starlette.responses import JSONResponse
from starlette.routing import Route

from . import config, db, security


def _user_payload(row: Any, csrf_token: str | None = None) -> dict[str, Any]:
    out = {
        "id": row["id"],
        "username": row["username"],
        "display_name": row["display_name"],
        "role": row["role"],
        "is_active": bool(row["is_active"]),
        "must_change_password": bool(row["must_change_password"]),
        "created_at": row["created_at"],
        "created_by": row["created_by"],
        "last_login_at": row["last_login_at"],
        "permissions": sorted(security.ROLE_PERMISSIONS.get(row["role"], set())),
    }
    if csrf_token is not None:
        out["csrf_token"] = csrf_token
    return out


async def login(request: Request) -> JSONResponse:
    try:
        body = await request.json()
    except Exception:
        raise HTTPException(status_code=400, detail="Cuerpo JSON invalido.")

    username = str(body.get("username", "")).strip()
    password = str(body.get("password", ""))
    if not username or not password:
        raise HTTPException(status_code=400, detail="Introduce usuario y contrasena.")

    ip = security.client_ip(request)
    rate_key = f"{ip}:{username.lower()}"
    security.check_login_rate_limit(rate_key)

    with db.db_session() as conn:
        row = conn.execute(
            "SELECT * FROM users WHERE username = ? COLLATE NOCASE", (username,)
        ).fetchone()
        if not row or not row["is_active"] or not security.verify_password(password, row["password_hash"]):
            security.record_login_failure(rate_key)
            db.log_audit(conn, username or "anon", "NONE", "LOGIN_FAILED", username, "Credenciales invalidas o cuenta inactiva", ip)
            raise HTTPException(status_code=401, detail="Usuario o contrasena incorrectos.")

        security.clear_login_failures(rate_key)
        now = int(time.time())
        raw_token = secrets.token_urlsafe(36)
        token_hash = security.hash_session_token(raw_token)
        csrf_token = secrets.token_urlsafe(24)
        expires_at = now + config.SESSION_TTL_SECONDS

        conn.execute("DELETE FROM sessions WHERE expires_at < ?", (now,))
        conn.execute(
            """
            INSERT INTO sessions (token_hash, user_id, csrf_token, ip_address, user_agent, created_at, expires_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (token_hash, row["id"], csrf_token, ip, request.headers.get("user-agent", "")[:200], now, expires_at),
        )
        conn.execute("UPDATE users SET last_login_at = ? WHERE id = ?", (now, row["id"]))
        db.log_audit(conn, row["username"], row["role"], "LOGIN_SUCCESS", row["username"], "Inicio de sesion correcto", ip)
        updated = conn.execute("SELECT * FROM users WHERE id = ?", (row["id"],)).fetchone()

    resp = JSONResponse({"user": _user_payload(updated, csrf_token=csrf_token)})
    resp.set_cookie(
        key=config.COOKIE_NAME,
        value=raw_token,
        max_age=config.SESSION_TTL_SECONDS,
        httponly=True,
        samesite="lax",
        secure=config.SECURE_COOKIES,
        path="/",
    )
    return resp


async def logout(request: Request) -> JSONResponse:
    user = security.require_permission(request, "read:all")
    raw_token = request.cookies.get(config.COOKIE_NAME, "")
    if raw_token:
        with db.db_session() as conn:
            conn.execute("DELETE FROM sessions WHERE token_hash = ?", (security.hash_session_token(raw_token),))
            db.log_audit(conn, user["username"], user["role"], "LOGOUT", user["username"], "", security.client_ip(request))
    resp = JSONResponse({"ok": True})
    resp.delete_cookie(config.COOKIE_NAME, path="/")
    return resp


async def me(request: Request) -> JSONResponse:
    user = security.get_current_user(request)
    with db.db_session() as conn:
        stats = {
            "plugins": conn.execute("SELECT COUNT(*) FROM plugins").fetchone()[0],
            "releases": conn.execute("SELECT COUNT(*) FROM plugin_releases").fetchone()[0],
            "models": conn.execute("SELECT COUNT(*) FROM models").fetchone()[0],
            "skills": conn.execute("SELECT COUNT(*) FROM skills").fetchone()[0],
            "lab_projects": conn.execute("SELECT COUNT(*) FROM lab_projects").fetchone()[0],
            "creator_active": conn.execute("SELECT COUNT(*) FROM creator_skills WHERE phase='active'").fetchone()[0],
            "users": conn.execute("SELECT COUNT(*) FROM users WHERE is_active = 1").fetchone()[0],
        }
    return JSONResponse({"user": user, "stats": stats})


async def change_password(request: Request) -> JSONResponse:
    user = security.require_permission(request, "read:all")
    body = await request.json()
    current_pw = str(body.get("current_password", ""))
    new_pw = str(body.get("new_password", ""))
    if len(new_pw) < 8:
        raise HTTPException(status_code=400, detail="La nueva contrasena debe tener al menos 8 caracteres.")

    with db.db_session() as conn:
        row = conn.execute("SELECT * FROM users WHERE id = ?", (user["id"],)).fetchone()
        if not row or not security.verify_password(current_pw, row["password_hash"]):
            raise HTTPException(status_code=400, detail="La contrasena actual no es correcta.")
        conn.execute(
            "UPDATE users SET password_hash = ?, must_change_password = 0 WHERE id = ?",
            (security.hash_password(new_pw), user["id"]),
        )
        # Mantener solo la sesion actual
        cur_hash = security.hash_session_token(request.cookies.get(config.COOKIE_NAME, ""))
        conn.execute("DELETE FROM sessions WHERE user_id = ? AND token_hash != ?", (user["id"], cur_hash))
        db.log_audit(conn, user["username"], user["role"], "CHANGE_PASSWORD", user["username"], "Contrasena actualizada por el usuario", security.client_ip(request))
    return JSONResponse({"ok": True})


async def admin_list_users(request: Request) -> JSONResponse:
    security.require_permission(request, "admin:users")
    with db.db_session() as conn:
        rows = conn.execute("SELECT * FROM users ORDER BY CASE role WHEN 'ADMIN' THEN 0 WHEN 'DEV' THEN 1 WHEN 'BUILDER' THEN 2 ELSE 3 END, username ASC").fetchall()
        sessions_by_user = {
            r["user_id"]: r["cnt"]
            for r in conn.execute("SELECT user_id, COUNT(*) AS cnt FROM sessions WHERE expires_at > ? GROUP BY user_id", (int(time.time()),)).fetchall()
        }
    users = []
    for r in rows:
        item = _user_payload(r)
        item["active_sessions"] = sessions_by_user.get(r["id"], 0)
        users.append(item)
    return JSONResponse({"users": users, "roles": list(security.ROLES)})


async def admin_create_user(request: Request) -> JSONResponse:
    admin = security.require_permission(request, "admin:users")
    body = await request.json()
    username = str(body.get("username", "")).strip()
    display_name = str(body.get("display_name", "")).strip() or username
    role = str(body.get("role", "VIEWER")).strip().upper()
    password = str(body.get("password", ""))
    must_change = 1 if body.get("must_change_password", False) else 0

    if not username or len(username) < 3 or len(username) > 32 or not all(c.isalnum() or c in "_-." for c in username):
        raise HTTPException(status_code=400, detail="Usuario invalido (3-32 caracteres alfanumericos, _, - o .).")
    if role not in security.ROLES:
        raise HTTPException(status_code=400, detail=f"Rol invalido. Permitidos: {', '.join(security.ROLES)}")
    if len(password) < 8:
        raise HTTPException(status_code=400, detail="La contrasena debe tener al menos 8 caracteres.")

    now = int(time.time())
    with db.db_session() as conn:
        exists = conn.execute("SELECT id FROM users WHERE username = ? COLLATE NOCASE", (username,)).fetchone()
        if exists:
            raise HTTPException(status_code=409, detail=f"El usuario '{username}' ya existe.")
        cur = conn.execute(
            """
            INSERT INTO users (username, display_name, role, password_hash, is_active, must_change_password, created_at, created_by)
            VALUES (?, ?, ?, ?, 1, ?, ?, ?)
            """,
            (username, display_name[:64], role, security.hash_password(password), must_change, now, admin["username"]),
        )
        new_row = conn.execute("SELECT * FROM users WHERE id = ?", (cur.lastrowid,)).fetchone()
        db.log_audit(conn, admin["username"], admin["role"], "USER_CREATE", username, f"Rol={role}", security.client_ip(request))
    return JSONResponse({"user": _user_payload(new_row)}, status_code=201)


async def admin_update_user(request: Request) -> JSONResponse:
    admin = security.require_permission(request, "admin:users")
    uid = int(request.path_params["user_id"])
    body = await request.json()

    with db.db_session() as conn:
        target = conn.execute("SELECT * FROM users WHERE id = ?", (uid,)).fetchone()
        if not target:
            raise HTTPException(status_code=404, detail="Usuario no encontrado.")

        new_role = str(body.get("role", target["role"])).strip().upper()
        if new_role not in security.ROLES:
            raise HTTPException(status_code=400, detail="Rol invalido.")

        new_active = int(bool(body.get("is_active", bool(target["is_active"]))))
        new_display = str(body.get("display_name", target["display_name"])).strip()[:64] or target["username"]
        new_pw = str(body.get("password", ""))

        # Proteger al ultimo admin activo
        if target["role"] == "ADMIN" and (new_role != "ADMIN" or new_active == 0):
            active_admins = conn.execute("SELECT COUNT(*) FROM users WHERE role='ADMIN' AND is_active=1").fetchone()[0]
            if active_admins <= 1:
                raise HTTPException(status_code=400, detail="No puedes desactivar o degradar al ultimo administrador activo.")

        changes = []
        if new_role != target["role"]:
            changes.append(f"role:{target['role']}->{new_role}")
        if new_active != target["is_active"]:
            changes.append(f"active:{target['is_active']}->{new_active}")
        if new_display != target["display_name"]:
            changes.append("display_name")

        if new_pw:
            if len(new_pw) < 8:
                raise HTTPException(status_code=400, detail="La nueva contrasena debe tener al menos 8 caracteres.")
            must_ch = 1 if body.get("must_change_password", False) else 0
            conn.execute(
                "UPDATE users SET display_name=?, role=?, is_active=?, password_hash=?, must_change_password=? WHERE id=?",
                (new_display, new_role, new_active, security.hash_password(new_pw), must_ch, uid),
            )
            conn.execute("DELETE FROM sessions WHERE user_id = ?", (uid,))
            changes.append("password_reset")
        else:
            conn.execute(
                "UPDATE users SET display_name=?, role=?, is_active=? WHERE id=?",
                (new_display, new_role, new_active, uid),
            )
            if new_active == 0:
                conn.execute("DELETE FROM sessions WHERE user_id = ?", (uid,))

        db.log_audit(conn, admin["username"], admin["role"], "USER_UPDATE", target["username"], ", ".join(changes) or "sin cambios", security.client_ip(request))
        updated = conn.execute("SELECT * FROM users WHERE id = ?", (uid,)).fetchone()
    return JSONResponse({"user": _user_payload(updated)})


async def admin_delete_user(request: Request) -> JSONResponse:
    admin = security.require_permission(request, "admin:users")
    uid = int(request.path_params["user_id"])
    if uid == admin["id"]:
        raise HTTPException(status_code=400, detail="No puedes eliminar tu propia cuenta.")
    with db.db_session() as conn:
        target = conn.execute("SELECT * FROM users WHERE id = ?", (uid,)).fetchone()
        if not target:
            raise HTTPException(status_code=404, detail="Usuario no encontrado.")
        if target["role"] == "ADMIN":
            active_admins = conn.execute("SELECT COUNT(*) FROM users WHERE role='ADMIN' AND is_active=1").fetchone()[0]
            if active_admins <= 1:
                raise HTTPException(status_code=400, detail="No puedes eliminar al ultimo administrador.")
        conn.execute("DELETE FROM users WHERE id = ?", (uid,))
        db.log_audit(conn, admin["username"], admin["role"], "USER_DELETE", target["username"], f"Rol previo={target['role']}", security.client_ip(request))
    return JSONResponse({"ok": True})


async def admin_audit_logs(request: Request) -> JSONResponse:
    security.require_permission(request, "admin:audit")
    limit = min(300, max(10, int(request.query_params.get("limit", "100"))))
    with db.db_session() as conn:
        rows = conn.execute("SELECT * FROM audit_logs ORDER BY id DESC LIMIT ?", (limit,)).fetchall()
    return JSONResponse({"logs": [dict(r) for r in rows]})


routes = [
    Route("/api/auth/login", login, methods=["POST"]),
    Route("/api/auth/logout", logout, methods=["POST"]),
    Route("/api/auth/me", me, methods=["GET"]),
    Route("/api/auth/change-password", change_password, methods=["POST"]),
    Route("/api/admin/users", admin_list_users, methods=["GET"]),
    Route("/api/admin/users", admin_create_user, methods=["POST"]),
    Route("/api/admin/users/{user_id:int}", admin_update_user, methods=["PATCH"]),
    Route("/api/admin/users/{user_id:int}", admin_delete_user, methods=["DELETE"]),
    Route("/api/admin/audit", admin_audit_logs, methods=["GET"]),
]

from __future__ import annotations

import base64
import hashlib
import hmac
import re
import secrets
import time
from collections import defaultdict
from pathlib import Path
from typing import Any

from starlette.exceptions import HTTPException
from starlette.requests import Request

from . import config

ROLES = ("ADMIN", "DEV", "BUILDER", "VIEWER")

ROLE_PERMISSIONS: dict[str, set[str]] = {
    "ADMIN": {
        "read:all",
        "write:plugins",
        "write:models",
        "write:skills",
        "write:lab",
        "delete:any",
        "admin:users",
        "admin:audit",
    },
    "DEV": {
        "read:all",
        "write:plugins",
        "write:models",
        "write:skills",
        "write:lab",
    },
    "BUILDER": {
        "read:all",
        "write:models",
        "write:lab",
    },
    "VIEWER": {
        "read:all",
    },
}

_LOGIN_ATTEMPTS: dict[str, list[float]] = defaultdict(list)
_RATE_WINDOW = 300.0
_RATE_MAX = 8


def hash_password(password: str) -> str:
    salt = secrets.token_bytes(16)
    dk = hashlib.scrypt(password.encode("utf-8"), salt=salt, n=16384, r=8, p=1, dklen=32)
    return "scrypt$16384$8$1$" + base64.b64encode(salt).decode("ascii") + "$" + base64.b64encode(dk).decode("ascii")


def verify_password(password: str, stored: str) -> bool:
    try:
        parts = stored.split("$")
        if len(parts) != 6 or parts[0] != "scrypt":
            return False
        n, r, p = int(parts[1]), int(parts[2]), int(parts[3])
        salt = base64.b64decode(parts[4])
        expected = base64.b64decode(parts[5])
        derived = hashlib.scrypt(password.encode("utf-8"), salt=salt, n=n, r=r, p=p, dklen=len(expected))
        return hmac.compare_digest(derived, expected)
    except Exception:
        return False


def hash_session_token(raw_token: str) -> str:
    return hmac.new(config.SECRET_KEY.encode("utf-8"), raw_token.encode("utf-8"), hashlib.sha256).hexdigest()


def client_ip(request: Request) -> str:
    xff = request.headers.get("x-forwarded-for", "").split(",")[0].strip()
    if xff:
        return xff
    if request.client:
        return request.client.host
    return "unknown"


def check_login_rate_limit(key: str) -> None:
    now = time.time()
    recent = [t for t in _LOGIN_ATTEMPTS[key] if now - t < _RATE_WINDOW]
    _LOGIN_ATTEMPTS[key] = recent
    if len(recent) >= _RATE_MAX:
        raise HTTPException(status_code=429, detail="Demasiados intentos de inicio de sesion. Espera 5 minutos.")


def record_login_failure(key: str) -> None:
    _LOGIN_ATTEMPTS[key].append(time.time())


def clear_login_failures(key: str) -> None:
    _LOGIN_ATTEMPTS.pop(key, None)


def sanitize_slug(value: str) -> str:
    slug = re.sub(r"[^a-zA-Z0-9_-]+", "_", value.strip().lower()).strip("_-")
    if not slug or len(slug) > 80:
        raise HTTPException(status_code=400, detail="Identificador invalido (usa letras, numeros, _ o -).")
    return slug


def safe_resolve(base_dir: Path, rel_path: str) -> Path:
    """Resuelve una ruta relativa garantizando contencion estricta dentro de base_dir."""
    base = base_dir.resolve()
    cleaned = rel_path.replace("\\", "/").lstrip("/")
    if not cleaned:
        return base
    if "\x00" in cleaned or ".." in Path(cleaned).parts:
        raise HTTPException(status_code=400, detail="Ruta de archivo invalida.")
    target = (base / cleaned).resolve()
    try:
        target.relative_to(base)
    except ValueError as exc:
        raise HTTPException(status_code=403, detail="Acceso fuera de directorio permitido.") from exc
    return target


def validate_filename_ext(path: Path, allow_binary: bool = False) -> None:
    ext = path.suffix.lower()
    if path.name.lower() in ("dockerfile", "makefile", ".gitignore", "license"):
        return
    allowed = config.ALLOWED_UPLOAD_EXTS if allow_binary else config.ALLOWED_TEXT_EXTS
    if ext not in allowed:
        raise HTTPException(status_code=400, detail=f"Extension no permitida: '{ext or path.name}'")


def get_current_user(request: Request) -> dict[str, Any]:
    user = getattr(request.state, "user", None)
    if not user:
        raise HTTPException(status_code=401, detail="Sesion no iniciada o expirada.")
    return user


def require_permission(request: Request, permission: str) -> dict[str, Any]:
    user = get_current_user(request)
    perms = ROLE_PERMISSIONS.get(user["role"], set())
    if permission not in perms:
        raise HTTPException(status_code=403, detail=f"Permiso denegado ({permission}) para el rol {user['role']}.")
    if request.method in ("POST", "PUT", "PATCH", "DELETE"):
        header_csrf = request.headers.get("x-thunderhub-csrf", "")
        expected = user.get("csrf_token", "")
        if not expected or not hmac.compare_digest(header_csrf, expected):
            raise HTTPException(status_code=403, detail="Token CSRF invalido o ausente.")
    return user

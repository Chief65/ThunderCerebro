from __future__ import annotations

import os
import secrets
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent


def _load_dotenv(env_path: Path) -> None:
    if not env_path.is_file():
        return
    for raw in env_path.read_text(encoding="utf-8", errors="ignore").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        k = k.strip()
        v = v.strip().strip('"').strip("'")
        if k and k not in os.environ:
            os.environ[k] = v


_load_dotenv(BASE_DIR / ".env")

DATA_DIR = Path(os.environ.get("THUNDERHUB_DATA_DIR", str(BASE_DIR / "data"))).resolve()
STORAGE_DIR = DATA_DIR / "storage"
PLUGINS_DIR = STORAGE_DIR / "plugins"
MODELS_DIR = STORAGE_DIR / "models"
SKILLS_DIR = STORAGE_DIR / "skills"
LAB_DIR = STORAGE_DIR / "lab"
BUILDS_DIR = STORAGE_DIR / "builds"
TMP_DIR = DATA_DIR / "tmp"
DB_PATH = DATA_DIR / "thunderhub.db"
STATIC_DIR = BASE_DIR / "static"

for _d in (DATA_DIR, STORAGE_DIR, PLUGINS_DIR, MODELS_DIR, SKILLS_DIR, LAB_DIR, BUILDS_DIR, TMP_DIR):
    _d.mkdir(parents=True, exist_ok=True)


def _get_or_create_secret() -> str:
    env_sec = os.environ.get("THUNDERHUB_SECRET_KEY", "").strip()
    if env_sec:
        return env_sec
    sec_file = DATA_DIR / ".secret_key"
    if sec_file.is_file():
        return sec_file.read_text(encoding="utf-8").strip()
    generated = secrets.token_urlsafe(48)
    sec_file.write_text(generated, encoding="utf-8")
    try:
        os.chmod(sec_file, 0o600)
    except OSError:
        pass
    return generated


SECRET_KEY = _get_or_create_secret()
HOST = os.environ.get("THUNDERHUB_HOST", "0.0.0.0")
PORT = int(os.environ.get("THUNDERHUB_PORT", "8080"))
COOKIE_NAME = "thunderhub_session"
SESSION_TTL_SECONDS = int(os.environ.get("THUNDERHUB_SESSION_TTL", str(60 * 60 * 24 * 7)))
SECURE_COOKIES = os.environ.get("THUNDERHUB_SECURE_COOKIES", "0").lower() in ("1", "true", "yes")
MAX_UPLOAD_BYTES = int(os.environ.get("THUNDERHUB_MAX_UPLOAD_MB", "30")) * 1024 * 1024

ADMIN_BOOTSTRAP_USER = os.environ.get("THUNDERHUB_ADMIN_USER", "SrRamos").strip() or "SrRamos"
ADMIN_BOOTSTRAP_PASS = os.environ.get("THUNDERHUB_ADMIN_PASS", "").strip()

# Configuracion Gemini Local (El Creador)
GEMINI_KEY_FILE = DATA_DIR / ".gemini_api_key"
GEMINI_SETTINGS_FILE = DATA_DIR / "creator_settings.json"
DEFAULT_GEMINI_MODEL_FAST = os.environ.get("GEMINI_MODEL_FAST", "gemini-2.5-flash-lite").strip() or "gemini-2.5-flash-lite"
DEFAULT_GEMINI_MODEL_STD = os.environ.get("GEMINI_MODEL_STANDARD", "gemini-2.5-flash").strip() or "gemini-2.5-flash"
DEFAULT_GEMINI_MODEL_PRO = os.environ.get("GEMINI_MODEL_PRO", "gemini-2.5-pro").strip() or "gemini-2.5-pro"
BATCH_ROUND_SIZE = 5  # Pausa obligatoria HITL cada 5 disenos en Creacion en Masa

ALLOWED_TEXT_EXTS = {
    ".md", ".txt", ".yml", ".yaml", ".json", ".java", ".py", ".sh", ".bat", ".ps1",
    ".xml", ".properties", ".toml", ".sql", ".css", ".js", ".ts", ".html", ".gradle",
    ".mcmeta", ".gitignore", ".cfg", ".conf", ".env.example",
}
ALLOWED_UPLOAD_EXTS = ALLOWED_TEXT_EXTS | {".jar", ".bbmodel", ".png", ".jpg", ".jpeg", ".webp", ".zip", ".ogg"}

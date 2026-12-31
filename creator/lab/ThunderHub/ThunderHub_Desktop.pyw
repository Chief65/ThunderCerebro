"""
ThunderHub Desktop — Programa nativo de escritorio Windows (pywebview + Edge WebView2).
- Arranca el servidor local ThunderHub (127.0.0.1:8080) en un hilo interno daemon.
- Abre una ventana nativa dedicada de PC con icono Thunder, seleccion de texto y sesion persistente.
- Al cerrar la ventana, apaga el servidor limpiamente sin dejar procesos colgados.
"""
from __future__ import annotations

import os
import sys
import threading
import time
import traceback
import urllib.request
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
DATA_DIR = BASE_DIR / "data"
PROFILE_DIR = DATA_DIR / "webview_profile"
ERR_LOG = DATA_DIR / "tmp" / "desktop_error.log"
ICON_PATH = BASE_DIR / "static" / "thunderhub.ico"

HOST = "127.0.0.1"
PORT = int(os.environ.get("THUNDERHUB_PORT", "8080"))
URL = f"http://{HOST}:{PORT}/#/creator"
HEALTH_URL = f"http://{HOST}:{PORT}/api/health"

sys.path.insert(0, str(BASE_DIR))


def _is_healthy() -> bool:
    try:
        with urllib.request.urlopen(HEALTH_URL, timeout=1.0) as resp:
            return resp.status == 200
    except Exception:
        return False


def _show_error(title: str, msg: str) -> None:
    try:
        import ctypes
        ctypes.windll.user32.MessageBoxW(0, msg, title, 0x10)
    except Exception:
        pass


def _set_windows_app_id() -> None:
    try:
        import ctypes
        ctypes.windll.shell32.SetCurrentProcessExplicitAppUserModelID("ThunderStudios.ThunderHub.Desktop")
    except Exception:
        pass


def _start_embedded_server() -> object | None:
    """Arranca uvicorn en un hilo daemon dentro del mismo proceso si 127.0.0.1:8080 no esta escuchando."""
    if _is_healthy():
        return None

    os.environ["THUNDERHUB_HOST"] = HOST
    os.environ["THUNDERHUB_PORT"] = str(PORT)

    import uvicorn
    from app.main import app as asgi_app

    uv_cfg = uvicorn.Config(
        asgi_app,
        host=HOST,
        port=PORT,
        log_config=None,
        log_level="warning",
        access_log=False,
    )
    server = uvicorn.Server(uv_cfg)
    # Desactivar manejadores de senales porque corre en hilo secundario
    server.install_signal_handlers = lambda: None  # type: ignore[method-assign]

    th = threading.Thread(target=server.run, name="thunderhub-uvicorn", daemon=True)
    th.start()

    deadline = time.time() + 15.0
    while time.time() < deadline:
        if _is_healthy():
            return server
        time.sleep(0.15)
    raise RuntimeError(f"El servidor local ThunderHub no respondio en {HEALTH_URL} tras 15 segundos.")


def main() -> None:
    (DATA_DIR / "tmp").mkdir(parents=True, exist_ok=True)
    PROFILE_DIR.mkdir(parents=True, exist_ok=True)
    # Bajo pythonw.exe stdout/stderr son None; redirigir a archivo evita errores de print/logging
    runtime_log = open(DATA_DIR / "tmp" / "desktop_runtime.log", "a", encoding="utf-8")
    if sys.stdout is None:
        sys.stdout = runtime_log  # type: ignore[assignment]
    if sys.stderr is None:
        sys.stderr = runtime_log  # type: ignore[assignment]
    _set_windows_app_id()

    server = None
    try:
        server = _start_embedded_server()
        import webview

        webview.create_window(
            title="ThunderHub Desktop — El Creador MC 1.21.11",
            url=URL,
            width=1460,
            height=900,
            min_size=(1024, 680),
            resizable=True,
            focus=True,
            background_color="#0f0d0a",
            text_select=True,
            zoomable=True,
        )
        webview.start(
            private_mode=False,
            storage_path=str(PROFILE_DIR),
            icon=str(ICON_PATH) if ICON_PATH.is_file() else None,
        )
    except Exception:
        tb = traceback.format_exc()
        ERR_LOG.write_text(tb, encoding="utf-8")
        _show_error("ThunderHub Desktop — Error al iniciar", f"Ocurrio un error al abrir ThunderHub:\n\n{tb[-800:]}")
    finally:
        if server is not None:
            try:
                server.should_exit = True
            except Exception:
                pass


if __name__ == "__main__":
    main()

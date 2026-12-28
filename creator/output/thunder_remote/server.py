"""
ThunderRemote - Hardened Mobile Bridge for Antigravity CLI & Real-Time PC Control
Security Hardening:
- Ephemeral in-memory HMAC session secret (invalidates all cookies on restart)
- PBKDF2-HMAC-SHA256 (260,000 iters + 128-bit salt), masked Windows password input
- Strict CIDR network whitelist (LAN + Tailscale 100.64.0.0/10 only by default)
- Origin verification on ALL POST endpoints + WebSocket (anti-CSRF & anti-CSWSH)
- CSP + X-Frame-Options + nosniff + no-referrer headers
- Idle session timeout + max active sessions (1 mobile lock) + brute-force lockout
- Dedicated safe Ctrl+C & prompt injection without enabling global control
- Frame deduplication + incremental transcript delta streaming
"""

import argparse
import asyncio
import datetime
import getpass
import hashlib
import hmac
import ipaddress
import json
import os
import secrets
import socket
import subprocess
import sys
import time
from typing import Dict, Optional, Set, Tuple
from urllib.parse import urlparse

from aiohttp import web, WSMsgType

import cli_transcript as ct
import win32_bridge as wb
import wol_diag

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
CONFIG_PATH = os.path.join(BASE_DIR, "config.json")
AUDIT_LOG_PATH = os.path.join(BASE_DIR, "audit.log")
STATIC_DIR = os.path.join(BASE_DIR, "static")

COOKIE_NAME = "thunder_remote_sid"
PBKDF2_ITERS = 260_000
MAX_PROMPT_CHARS = 8000

DEFAULT_CONFIG = {
    "host": "0.0.0.0",
    "port": 8765,
    "allowed_cidrs": [
        "127.0.0.0/8",
        "10.0.0.0/8",
        "172.16.0.0/12",
        "192.168.0.0/16",
        "100.64.0.0/10"
    ],
    "trust_local_tunnel": False,
    "max_active_sessions": 1,
    "session_ttl_hours": 12,
    "idle_timeout_minutes": 120,
    "max_failed_attempts": 5,
    "lockout_seconds": 300,
    "default_fps": 8,
    "default_quality": 60,
    "default_max_width": 1280,
    "password_salt": "",
    "password_hash": ""
}


def audit(event: str, ip: str = "local", detail: str = ""):
    ts = datetime.datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    line = f"[{ts}] [{event}] [ip={ip}] {detail}\n"
    try:
        with open(AUDIT_LOG_PATH, "a", encoding="utf-8") as f:
            f.write(line)
    except Exception:
        pass
    print(line.strip(), flush=True)


def lock_file_acl_windows(path: str):
    """Restrict sensitive files (config.json, audit.log) to current Windows user only."""
    if os.name != "nt" or not os.path.exists(path):
        return
    try:
        user = os.environ.get("USERNAME", "")
        if user:
            subprocess.run(
                ["icacls", path, "/inheritance:r", "/grant:r", f"{user}:(R,W)"],
                capture_output=True,
                timeout=3,
            )
    except Exception:
        pass


def hash_password(password: str, salt_hex: str) -> str:
    dk = hashlib.pbkdf2_hmac(
        "sha256",
        password.encode("utf-8"),
        bytes.fromhex(salt_hex),
        PBKDF2_ITERS,
    )
    return dk.hex()


def verify_password(password: str, salt_hex: str, expected_hash: str) -> bool:
    if not salt_hex or not expected_hash:
        return False
    actual = hash_password(password, salt_hex)
    return hmac.compare_digest(actual, expected_hash)


def read_password_masked(prompt: str) -> str:
    if os.name == "nt" and sys.stdin.isatty():
        import msvcrt
        sys.stdout.write(prompt)
        sys.stdout.flush()
        chars = []
        while True:
            ch = msvcrt.getwch()
            if ch in ("\r", "\n"):
                sys.stdout.write("\n")
                sys.stdout.flush()
                return "".join(chars)
            elif ch == "\x03":
                sys.stdout.write("\n")
                raise KeyboardInterrupt
            elif ch == "\x08":
                if chars:
                    chars.pop()
                    sys.stdout.write("\b \b")
                    sys.stdout.flush()
            elif ch in ("\x00", "\xe0"):
                msvcrt.getwch()
            else:
                chars.append(ch)
                sys.stdout.write("*")
                sys.stdout.flush()
    return getpass.getpass(prompt)


def load_or_init_config(force_setup: bool = False, cli_password: Optional[str] = None) -> Dict:
    cfg = dict(DEFAULT_CONFIG)
    if os.path.isfile(CONFIG_PATH):
        with open(CONFIG_PATH, "r", encoding="utf-8") as f:
            loaded = json.load(f)
            loaded.pop("session_secret", None)  # Keep session secret strictly ephemeral in RAM
            cfg.update(loaded)

    needs_pwd = force_setup or not cfg.get("password_hash") or not cfg.get("password_salt")
    if needs_pwd:
        if cli_password:
            pwd = cli_password
        else:
            print("=== CONFIGURACION INICIAL DE SEGURIDAD (ThunderRemote) ===")
            while True:
                pwd = read_password_masked("Define tu contrasena personal (min 8 caracteres): ").strip()
                if len(pwd) < 8:
                    print("Error: usa al menos 8 caracteres.")
                    continue
                pwd2 = read_password_masked("Repite la contrasena: ").strip()
                if pwd != pwd2:
                    print("Error: las contrasenas no coinciden.")
                    continue
                break
        salt = secrets.token_hex(16)
        cfg["password_salt"] = salt
        cfg["password_hash"] = hash_password(pwd, salt)
        with open(CONFIG_PATH, "w", encoding="utf-8") as f:
            json.dump(cfg, f, indent=2)
        lock_file_acl_windows(CONFIG_PATH)
        print(f"Contrasena hasheada (PBKDF2-SHA256 x{PBKDF2_ITERS}) guardada en config.json.\n")

    # Ephemeral runtime session key (dies on server restart -> instant zero-state revocation)
    cfg["_runtime_secret"] = secrets.token_hex(32)
    return cfg


def detect_local_ips() -> Dict[str, list]:
    lan_ips = []
    tailscale_ips = []
    ts_net = ipaddress.ip_network("100.64.0.0/10")

    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        primary = s.getsockname()[0]
        s.close()
        if primary:
            ip_obj = ipaddress.ip_address(primary)
            if ip_obj in ts_net:
                tailscale_ips.append(primary)
            elif ip_obj.is_private:
                lan_ips.append(primary)
    except Exception:
        pass

    try:
        hostname = socket.gethostname()
        for info in socket.getaddrinfo(hostname, None, socket.AF_INET):
            ip_str = info[4][0]
            ip_obj = ipaddress.ip_address(ip_str)
            if ip_obj.is_loopback or ip_obj.is_link_local:
                continue
            if ip_obj in ts_net:
                if ip_str not in tailscale_ips:
                    tailscale_ips.append(ip_str)
            elif ip_obj.is_private:
                if ip_str not in lan_ips:
                    lan_ips.append(ip_str)
    except Exception:
        pass

    return {"lan": lan_ips, "tailscale": tailscale_ips}


class SecurityManager:
    def __init__(self, cfg: Dict):
        self.cfg = cfg
        self.networks = [ipaddress.ip_network(c) for c in cfg.get("allowed_cidrs", DEFAULT_CONFIG["allowed_cidrs"])]
        self.secret = cfg["_runtime_secret"].encode("utf-8")
        self.sessions: Dict[str, Dict] = {}
        self.failed: Dict[str, Dict] = {}
        self.active_ws: Set[web.WebSocketResponse] = set()
        self.ws_by_sid: Dict[str, Set[web.WebSocketResponse]] = {}

    def get_peer_ip(self, request: web.Request) -> str:
        peer = request.remote or "0.0.0.0"
        if self.cfg.get("trust_local_tunnel") and peer in ("127.0.0.1", "::1"):
            cf_ip = request.headers.get("CF-Connecting-IP") or request.headers.get("X-Forwarded-For", "").split(",")[0].strip()
            if cf_ip:
                return cf_ip
        return peer

    def is_ip_allowed(self, request: web.Request) -> bool:
        peer = request.remote or ""
        if self.cfg.get("trust_local_tunnel") and peer in ("127.0.0.1", "::1"):
            return True
        try:
            ip_obj = ipaddress.ip_address(peer)
            return any(ip_obj in net for net in self.networks)
        except ValueError:
            return False

    def verify_same_origin(self, request: web.Request) -> bool:
        origin = request.headers.get("Origin")
        if not origin:
            return True
        parsed = urlparse(origin)
        return bool(parsed.netloc and request.host and parsed.netloc == request.host)

    def is_locked_out(self, ip: str) -> Tuple[bool, int]:
        rec = self.failed.get(ip)
        if not rec:
            return False, 0
        rem = int(rec.get("until", 0) - time.time())
        if rem > 0:
            return True, rem
        return False, 0

    def record_failure(self, ip: str):
        rec = self.failed.setdefault(ip, {"count": 0, "until": 0})
        rec["count"] += 1
        max_att = int(self.cfg.get("max_failed_attempts", 5))
        if rec["count"] >= max_att:
            lock_s = int(self.cfg.get("lockout_seconds", 300))
            rec["until"] = time.time() + lock_s
            rec["count"] = 0
            audit("LOCKOUT", ip, f"Bloqueado por {lock_s}s tras {max_att} intentos fallidos")

    def clear_failures(self, ip: str):
        self.failed.pop(ip, None)

    def sign_sid(self, sid: str) -> str:
        sig = hmac.new(self.secret, sid.encode("utf-8"), hashlib.sha256).hexdigest()
        return f"{sid}.{sig}"

    def create_session(self, ip: str, ua: str) -> str:
        max_sess = int(self.cfg.get("max_active_sessions", 1))
        evicted_sids = []
        if max_sess > 0 and len(self.sessions) >= max_sess:
            sorted_sids = sorted(self.sessions.keys(), key=lambda k: self.sessions[k]["created"])
            while len(self.sessions) >= max_sess and sorted_sids:
                old = sorted_sids.pop(0)
                self.sessions.pop(old, None)
                evicted_sids.append(old)
                audit("SESSION_EVICT", ip, f"Sesion previa revocada (max={max_sess})")

        if evicted_sids:
            for old_sid in evicted_sids:
                for old_ws in list(self.ws_by_sid.pop(old_sid, set())):
                    try:
                        asyncio.create_task(old_ws.close(code=4001, message=b"Session evicted"))
                    except Exception:
                        pass

        now = time.time()
        sid = secrets.token_urlsafe(24)
        ttl = int(self.cfg.get("session_ttl_hours", 12)) * 3600
        self.sessions[sid] = {
            "ip": ip,
            "ua": ua[:120],
            "created": now,
            "last_seen": now,
            "exp": now + ttl,
        }
        return self.sign_sid(sid)

    def validate_cookie(self, request: web.Request) -> Optional[str]:
        raw = request.cookies.get(COOKIE_NAME)
        if not raw or "." not in raw:
            return None
        sid, sig = raw.rsplit(".", 1)
        expected = hmac.new(self.secret, sid.encode("utf-8"), hashlib.sha256).hexdigest()
        if not hmac.compare_digest(sig, expected):
            return None
        meta = self.sessions.get(sid)
        if not meta:
            return None
        now = time.time()
        idle_s = int(self.cfg.get("idle_timeout_minutes", 120)) * 60
        if now > meta["exp"] or (idle_s > 0 and now - meta["last_seen"] > idle_s):
            self.sessions.pop(sid, None)
            return None
        meta["last_seen"] = now
        return sid

    async def revoke_all(self, reason: str, ip: str):
        self.sessions.clear()
        self.ws_by_sid.clear()
        for ws in list(self.active_ws):
            try:
                await ws.close(code=4001, message=b"Session revoked")
            except Exception:
                pass
        self.active_ws.clear()
        audit("REVOKE_ALL", ip, reason)


@web.middleware
async def security_middleware(request: web.Request, handler):
    sec: SecurityManager = request.app["sec"]
    if not sec.is_ip_allowed(request):
        audit("IP_DENIED", request.remote or "?", f"Rechazado {request.method} {request.path}")
        return web.Response(status=403, text="Forbidden: Solo acceso desde LAN privada o Tailscale.")

    if request.method in ("POST", "PUT", "DELETE") and not sec.verify_same_origin(request):
        audit("ORIGIN_BLOCK", sec.get_peer_ip(request), f"Origin invalido en {request.path}")
        return web.Response(status=403, text="Forbidden Origin")

    resp = await handler(request)
    resp.headers["X-Frame-Options"] = "DENY"
    resp.headers["X-Content-Type-Options"] = "nosniff"
    resp.headers["Referrer-Policy"] = "no-referrer"
    resp.headers["Cache-Control"] = "no-store"
    resp.headers["Permissions-Policy"] = "camera=(), microphone=(), geolocation=()"
    resp.headers["Content-Security-Policy"] = (
        "default-src 'self'; "
        "img-src 'self' blob: data:; "
        "connect-src 'self' ws: wss:; "
        "style-src 'self' 'unsafe-inline'; "
        "script-src 'self' 'unsafe-inline'; "
        "worker-src 'self'; "
        "manifest-src 'self'; "
        "frame-ancestors 'none'; "
        "base-uri 'none'; "
        "form-action 'self'"
    )
    return resp


async def handle_index(request: web.Request):
    return web.FileResponse(os.path.join(STATIC_DIR, "index.html"))


async def handle_sw(request: web.Request):
    return web.FileResponse(
        os.path.join(STATIC_DIR, "sw.js"),
        headers={
            "Content-Type": "application/javascript; charset=utf-8",
            "Service-Worker-Allowed": "/",
        },
    )


async def handle_manifest(request: web.Request):
    return web.json_response({
        "id": "/",
        "name": "ThunderRemote",
        "short_name": "ThunderRemote",
        "description": "Puente movil seguro para Consola CLI, Escritorio PC y Controles Minecraft",
        "display": "standalone",
        "orientation": "any",
        "background_color": "#090c11",
        "theme_color": "#090c11",
        "start_url": "/",
        "scope": "/",
        "icons": [
            {"src": "/static/icon-192.png", "sizes": "192x192", "type": "image/png", "purpose": "any maskable"},
            {"src": "/static/icon-512.png", "sizes": "512x512", "type": "image/png", "purpose": "any maskable"},
        ],
    })


async def handle_download_apk(request: web.Request):
    apk_path = os.path.abspath(os.path.join(BASE_DIR, "..", "thunder_remote_apk", "ThunderRemote.apk"))
    if not os.path.isfile(apk_path):
        return web.Response(status=404, text="APK no encontrado")
    return web.FileResponse(
        apk_path,
        headers={
            "Content-Type": "application/vnd.android.package-archive",
            "Content-Disposition": 'attachment; filename="ThunderRemote.apk"',
        },
    )


_apk_hash_cache = {"key": None, "sha256": ""}


async def handle_apk_version(request: web.Request):
    apk_dir = os.path.abspath(os.path.join(BASE_DIR, "..", "thunder_remote_apk"))
    apk_path = os.path.join(apk_dir, "ThunderRemote.apk")
    ver_path = os.path.join(apk_dir, "apk_version.json")
    if not os.path.isfile(apk_path):
        return web.json_response({"available": False}, status=404)
    meta = {"versionCode": 2, "versionName": "1.1"}
    if os.path.isfile(ver_path):
        try:
            with open(ver_path, "r", encoding="utf-8") as f:
                meta.update(json.load(f))
        except Exception:
            pass
    st = os.stat(apk_path)
    cache_key = (st.st_mtime_ns, st.st_size)
    if _apk_hash_cache["key"] != cache_key:
        h = hashlib.sha256()
        with open(apk_path, "rb") as f:
            while True:
                chunk = f.read(65536)
                if not chunk:
                    break
                h.update(chunk)
        _apk_hash_cache["key"] = cache_key
        _apk_hash_cache["sha256"] = h.hexdigest()
    return web.json_response({
        "available": True,
        "versionCode": int(meta.get("versionCode", 1)),
        "versionName": str(meta.get("versionName", "1.0")),
        "sha256": _apk_hash_cache["sha256"],
        "size": st.st_size,
    })


async def handle_auth_status(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    sid = sec.validate_cookie(request)
    meta = sec.sessions.get(sid) if sid else None
    return web.json_response({
        "authenticated": bool(sid),
        "active_sessions": len(sec.sessions) if sid else 0,
        "client_ip": meta["ip"] if meta else None,
    })


async def handle_login(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    ip = sec.get_peer_ip(request)

    locked, rem = sec.is_locked_out(ip)
    if locked:
        return web.json_response({"ok": False, "error": f"Demasiados intentos. Espera {rem}s."}, status=429)

    try:
        data = await request.json()
    except Exception:
        return web.json_response({"ok": False, "error": "Solicitud invalida."}, status=400)

    pwd = str(data.get("password", ""))
    cfg = request.app["cfg"]
    if not verify_password(pwd, cfg["password_salt"], cfg["password_hash"]):
        sec.record_failure(ip)
        audit("LOGIN_FAIL", ip, "Contrasena incorrecta")
        await asyncio.sleep(0.55)
        return web.json_response({"ok": False, "error": "Contrasena incorrecta."}, status=401)

    sec.clear_failures(ip)
    token = sec.create_session(ip, request.headers.get("User-Agent", ""))
    audit("LOGIN_OK", ip, "Sesion movil autorizada")

    resp = web.json_response({"ok": True})
    is_https = request.scheme == "https" or request.headers.get("X-Forwarded-Proto") == "https"
    resp.set_cookie(
        COOKIE_NAME,
        token,
        path="/",
        httponly=True,
        samesite="Strict",
        secure=is_https,
        max_age=int(cfg.get("session_ttl_hours", 12)) * 3600,
    )
    return resp


async def handle_logout(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    ip = sec.get_peer_ip(request)
    sid = sec.validate_cookie(request)
    if sid:
        sec.sessions.pop(sid, None)
        audit("LOGOUT", ip, "Sesion cerrada")
    resp = web.json_response({"ok": True})
    resp.del_cookie(COOKIE_NAME, path="/")
    return resp


async def handle_revoke_all(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    if not sec.validate_cookie(request):
        return web.json_response({"ok": False, "error": "No autenticado"}, status=401)
    await sec.revoke_all("Revocacion manual desde movil", sec.get_peer_ip(request))
    resp = web.json_response({"ok": True})
    resp.del_cookie(COOKIE_NAME, path="/")
    return resp


async def handle_windows(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    if not sec.validate_cookie(request):
        return web.json_response({"ok": False, "error": "No autenticado"}, status=401)
    wins = await asyncio.to_thread(wb.list_windows)
    mons = await asyncio.to_thread(wb.list_monitors)
    return web.json_response({"ok": True, "windows": wins, "monitors": mons})


async def handle_conversations(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    if not sec.validate_cookie(request):
        return web.json_response({"ok": False, "error": "No autenticado"}, status=401)
    convs = await asyncio.to_thread(ct.list_conversations, 12)
    return web.json_response({"ok": True, "conversations": convs})


async def handle_wol_status(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    if not sec.validate_cookie(request):
        return web.json_response({"ok": False, "error": "No autenticado"}, status=401)
    res = await asyncio.to_thread(wol_diag.get_wol_status)
    return web.json_response(res)


async def handle_wol_listen(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    if not sec.validate_cookie(request):
        return web.json_response({"ok": False, "error": "No autenticado"}, status=401)
    state = request.app["wol_listen_state"]
    if request.method == "GET":
        elapsed = int(max(0, time.time() - state.get("started_at", time.time()))) if state.get("running") else 0
        return web.json_response({"ok": True, **state, "elapsed": elapsed})

    try:
        body = await request.json()
    except Exception:
        body = {}
    expected_mac = str(body.get("mac") or "")
    timeout_sec = int(body.get("timeout", 25))
    has_native = bool(body.get("has_native", False))
    ip = sec.get_peer_ip(request)

    if state.get("running"):
        return web.json_response({"ok": True, "running": True, "already_running": True})

    state["running"] = True
    state["result"] = None
    state["started_at"] = time.time()
    audit("WOL_LISTEN_START", ip, f"timeout={timeout_sec}s mac={expected_mac} native={has_native}")

    async def _runner():
        try:
            res = await asyncio.to_thread(wol_diag.listen_magic_packet, expected_mac, timeout_sec)
            state["result"] = res
            audit("WOL_LISTEN_END", ip, f"received={res.get('received')} src={res.get('source_ip', '-')}")
        except Exception as exc:
            state["result"] = {"ok": False, "received": False, "error": str(exc)}
        finally:
            state["running"] = False

    asyncio.create_task(_runner())
    return web.json_response({"ok": True, "running": True})


async def handle_wol_selftest(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    if not sec.validate_cookie(request):
        return web.json_response({"ok": False, "error": "No autenticado"}, status=401)
    try:
        body = await request.json()
    except Exception:
        body = {}
    mac = str(body.get("mac") or "")
    broadcast = str(body.get("broadcast") or "192.168.1.255")
    port = int(body.get("port") or 9)
    res = await asyncio.to_thread(wol_diag.send_self_test_wol, mac, broadcast, port)
    audit("WOL_SELFTEST", sec.get_peer_ip(request), f"broadcast={broadcast}:{port} ok={res.get('ok')} loopback={res.get('loopback_received')}")
    return web.json_response(res)


async def handle_ws(request: web.Request):
    sec: SecurityManager = request.app["sec"]
    ip = sec.get_peer_ip(request)
    sid = sec.validate_cookie(request)
    if not sid:
        return web.Response(status=401, text="Unauthorized")
    if not sec.verify_same_origin(request):
        audit("WS_ORIGIN_BLOCK", ip, f"Origin mismatch: {request.headers.get('Origin')}")
        return web.Response(status=403, text="Forbidden Origin")

    ws = web.WebSocketResponse(heartbeat=20.0, max_msg_size=1024 * 1024)
    await ws.prepare(request)
    sec.active_ws.add(ws)
    sec.ws_by_sid.setdefault(sid, set()).add(ws)
    audit("WS_CONNECT", ip, "Puente WebSocket conectado")

    cfg = request.app["cfg"]
    state = {
        "monitor": 0,
        "fps": int(cfg.get("default_fps", 8)),
        "quality": int(cfg.get("default_quality", 60)),
        "max_width": int(cfg.get("default_max_width", 1280)),
        "control_enabled": False,
        "paused": True,
        "force_frame": True,
        "prev_frame_hash": None,
        "conv_id": "auto",
        "chat_force_full": True,
        "ack_event": asyncio.Event(),
        "held_keys": set(),
        "held_buttons": set(),
    }
    state["ack_event"].set()
    tracker = ct.IncrementalTranscriptTracker(max_events=90)

    async def release_held_inputs():
        if state["held_keys"] or state["held_buttons"]:
            ks = list(state["held_keys"])
            bs = list(state["held_buttons"])
            state["held_keys"].clear()
            state["held_buttons"].clear()
            await asyncio.to_thread(wb.release_inputs, ks, bs)

    async def stream_chat():
        try:
            while not ws.closed:
                if sid not in sec.sessions:
                    await ws.close(code=4001, message=b"Session expired")
                    break
                try:
                    force = state["chat_force_full"]
                    state["chat_force_full"] = False
                    res = await asyncio.to_thread(tracker.poll, state["conv_id"], force)
                    if res and not ws.closed:
                        await ws.send_json({"type": "chat_sync", **res})
                except Exception:
                    pass
                await asyncio.sleep(0.32)
        except asyncio.CancelledError:
            pass

    async def stream_frames():
        try:
            while not ws.closed:
                if sid not in sec.sessions:
                    await ws.close(code=4001, message=b"Session expired")
                    break
                if state["paused"]:
                    await asyncio.sleep(0.22)
                    continue

                t0 = time.monotonic()
                prev_h = None if state["force_frame"] else state["prev_frame_hash"]
                try:
                    jpeg, new_h, ow, oh = await asyncio.to_thread(
                        wb.capture_jpeg_if_changed,
                        state["monitor"],
                        state["max_width"],
                        state["quality"],
                        prev_h,
                    )
                    state["prev_frame_hash"] = new_h
                    state["force_frame"] = False
                    if jpeg is not None and not ws.closed:
                        await ws.send_bytes(jpeg)
                        state["ack_event"].clear()
                        try:
                            await asyncio.wait_for(state["ack_event"].wait(), timeout=0.75)
                        except asyncio.TimeoutError:
                            pass
                except Exception:
                    if not ws.closed:
                        await ws.send_json({"type": "status", "ok": False, "msg": "Captura pausada (pantalla bloqueada o UAC)."})
                    await asyncio.sleep(1.2)
                    continue

                interval = 1.0 / max(1, min(60, state["fps"]))
                elapsed = time.monotonic() - t0
                if elapsed < interval:
                    await asyncio.sleep(interval - elapsed)
        except asyncio.CancelledError:
            pass

    chat_task = asyncio.create_task(stream_chat())
    stream_task = asyncio.create_task(stream_frames())

    # Simple per-connection command rate limiter (max 45 input msgs/sec)
    cmd_window_t = time.monotonic()
    cmd_count = 0

    try:
        async for msg in ws:
            meta = sec.sessions.get(sid)
            if not meta:
                await ws.close(code=4001, message=b"Session expired")
                break
            meta["last_seen"] = time.time()

            if msg.type != WSMsgType.TEXT:
                continue

            try:
                cmd = json.loads(msg.data)
            except Exception:
                continue

            ctype = cmd.get("type")

            # Never rate-limit frame ACKs or key/mouse release events (prevents stuck keys in games)
            is_exempt = (
                ctype in ("ack", "release_all")
                or (ctype in ("key_state", "mouse_btn") and not bool(cmd.get("down", False)))
            )
            if not is_exempt:
                now_m = time.monotonic()
                if now_m - cmd_window_t >= 1.0:
                    cmd_window_t = now_m
                    cmd_count = 0
                cmd_count += 1
                if cmd_count > 160:
                    continue
            if ctype == "ack":
                state["ack_event"].set()

            elif ctype == "config":
                changed_visual = False
                if "monitor" in cmd:
                    m = max(0, int(cmd["monitor"]))
                    if m != state["monitor"]:
                        state["monitor"] = m
                        changed_visual = True
                if "fps" in cmd:
                    state["fps"] = max(1, min(60, int(cmd["fps"])))
                if "quality" in cmd:
                    q = max(25, min(88, int(cmd["quality"])))
                    if q != state["quality"]:
                        state["quality"] = q
                        changed_visual = True
                if "max_width" in cmd:
                    mw = max(640, min(1920, int(cmd["max_width"])))
                    if mw != state["max_width"]:
                        state["max_width"] = mw
                        changed_visual = True
                if "control_enabled" in cmd:
                    new_ctrl = bool(cmd["control_enabled"])
                    if state["control_enabled"] and not new_ctrl:
                        await release_held_inputs()
                    state["control_enabled"] = new_ctrl
                    audit("CONTROL_MODE", ip, f"control_enabled={state['control_enabled']}")
                if "paused" in cmd:
                    p = bool(cmd["paused"])
                    if state["paused"] and not p:
                        changed_visual = True
                    state["paused"] = p
                if changed_visual:
                    state["force_frame"] = True
                await ws.send_json({"type": "config_ack", "control_enabled": state["control_enabled"]})

            elif ctype == "chat_config":
                cid = str(cmd.get("conv_id", "auto")) or "auto"
                if cid == "auto" or ct.CONV_ID_RE.match(cid):
                    state["conv_id"] = cid
                    state["chat_force_full"] = True

            elif ctype == "mouse":
                if not state["control_enabled"]:
                    await ws.send_json({"type": "status", "ok": False, "msg": "Modo Solo Ver activo. Pulsa 'Solo Ver' para controlar."})
                    continue
                rx = float(cmd.get("x", 0.5))
                ry = float(cmd.get("y", 0.5))
                action = str(cmd.get("action", "left_click"))
                if action not in ("move", "left_click", "double_click", "right_click", "wheel"):
                    continue
                wheel = int(cmd.get("delta", 0))
                await asyncio.to_thread(wb.mouse_action, state["monitor"], rx, ry, action, wheel)

            elif ctype == "key":
                if not state["control_enabled"]:
                    await ws.send_json({"type": "status", "ok": False, "msg": "Activa Control ON para enviar teclas."})
                    continue
                keys = cmd.get("keys", [])
                if isinstance(keys, list) and keys:
                    await asyncio.to_thread(wb.press_key_combo, [str(k) for k in keys[:4]])

            elif ctype == "key_state":
                if not state["control_enabled"]:
                    continue
                key = str(cmd.get("key", "")).lower()
                down = bool(cmd.get("down", False))
                if key:
                    ok = await asyncio.to_thread(wb.key_state, key, down)
                    if ok:
                        if down:
                            state["held_keys"].add(key)
                        else:
                            state["held_keys"].discard(key)

            elif ctype == "mouse_rel":
                if not state["control_enabled"]:
                    continue
                dx = int(cmd.get("dx", 0))
                dy = int(cmd.get("dy", 0))
                await asyncio.to_thread(wb.mouse_relative_move, dx, dy)

            elif ctype == "mouse_btn":
                if not state["control_enabled"]:
                    continue
                btn = str(cmd.get("button", "left")).lower()
                down = bool(cmd.get("down", False))
                ok = await asyncio.to_thread(wb.mouse_button_state, btn, down)
                if ok:
                    if down:
                        state["held_buttons"].add(btn)
                    else:
                        state["held_buttons"].discard(btn)

            elif ctype == "release_all":
                await release_held_inputs()

            elif ctype == "mc_chat":
                if not state["control_enabled"]:
                    await ws.send_json({"type": "status", "ok": False, "msg": "Activa Control ON para enviar chat/comandos en Minecraft."})
                    continue
                text = str(cmd.get("text", "")).strip()
                if not text or len(text) > 256:
                    await ws.send_json({"type": "status", "ok": False, "msg": "Comando/chat vacio o mayor a 256 chars."})
                    continue
                ok, info = await asyncio.to_thread(wb.send_mc_chat_text, text)
                audit("MC_CHAT", ip, f"ok={ok} text='{text[:50]}'")
                await ws.send_json({"type": "status", "ok": ok, "msg": info})

            elif ctype == "shutdown_pc":
                if not cmd.get("confirm"):
                    continue
                await release_held_inputs()
                audit("SHUTDOWN_PC", ip, "Apagado del PC solicitado desde movil")
                await ws.send_json({"type": "status", "ok": True, "msg": "Apagando PC en 5 segundos..."})
                subprocess.Popen(["shutdown", "/s", "/t", "5", "/c", "Apagado desde ThunderRemote"])

            elif ctype == "focus_window":
                hwnd = int(cmd.get("hwnd", 0))
                maximize = bool(cmd.get("maximize", False))
                ok, info = await asyncio.to_thread(wb.focus_window_safe, hwnd, None, maximize)
                audit("FOCUS_WINDOW", ip, f"hwnd={hwnd} ok={ok}")
                if ok:
                    state["force_frame"] = True
                await ws.send_json({"type": "status", "ok": ok, "msg": f"Foco: {info}" if ok else info})

            elif ctype == "launch_minecraft":
                ok, info = await asyncio.to_thread(wb.launch_and_focus_minecraft)
                audit("LAUNCH_MINECRAFT", ip, f"ok={ok} info={info}")
                if ok:
                    state["force_frame"] = True
                await ws.send_json({"type": "status", "ok": ok, "msg": info})

            elif ctype == "launch_terminal":
                force = bool(cmd.get("force", True))
                with_ctx = bool(cmd.get("with_context", False))
                ok, info = await asyncio.to_thread(
                    wb.launch_remote_terminal,
                    r"C:\Users\PC\Desktop\ThunderCerebro",
                    force,
                    True,
                    with_ctx,
                )
                audit("LAUNCH_TERMINAL", ip, f"ok={ok} info={info}")
                await ws.send_json({"type": "status", "ok": ok, "msg": info})

            elif ctype == "send_prompt":
                hwnd = int(cmd.get("hwnd", 0))
                text = str(cmd.get("text", "")).strip()
                expected = str(cmd.get("expected_title") or "")[:40] or None
                auto_enter = bool(cmd.get("auto_enter", True))
                ctrl_shift_v = bool(cmd.get("ctrl_shift_v", False))
                if not text:
                    await ws.send_json({"type": "status", "ok": False, "msg": "Prompt vacio."})
                    continue
                if len(text) > MAX_PROMPT_CHARS:
                    await ws.send_json({"type": "status", "ok": False, "msg": f"Prompt demasiado largo (max {MAX_PROMPT_CHARS} caracteres)."})
                    continue
                if not hwnd:
                    await ws.send_json({"type": "status", "ok": False, "msg": "Selecciona tu ventana [CLI] en Ajustes."})
                    continue
                ok, info = await asyncio.to_thread(
                    wb.send_prompt_to_window,
                    hwnd, text, expected, auto_enter, ctrl_shift_v
                )
                preview = text.replace("\n", " ")[:70]
                audit("SEND_PROMPT", ip, f"hwnd={hwnd} ok={ok} len={len(text)} text='{preview}'")
                await ws.send_json({"type": "status", "ok": ok, "msg": info})

            elif ctype == "send_ctrl_c":
                hwnd = int(cmd.get("hwnd", 0))
                expected = str(cmd.get("expected_title") or "")[:40] or None
                if not hwnd:
                    await ws.send_json({"type": "status", "ok": False, "msg": "Selecciona primero la ventana [CLI]."})
                    continue
                ok, info = await asyncio.to_thread(wb.send_ctrl_c_to_window, hwnd, expected)
                audit("SEND_CTRL_C", ip, f"hwnd={hwnd} ok={ok}")
                await ws.send_json({"type": "status", "ok": ok, "msg": info})
    finally:
        chat_task.cancel()
        stream_task.cancel()
        await release_held_inputs()
        sec.active_ws.discard(ws)
        sid_set = sec.ws_by_sid.get(sid)
        if sid_set:
            sid_set.discard(ws)
            if not sid_set:
                sec.ws_by_sid.pop(sid, None)
        audit("WS_DISCONNECT", ip, "Puente WebSocket cerrado")

    return ws


def create_app(cfg: Dict) -> web.Application:
    app = web.Application(middlewares=[security_middleware])
    app["cfg"] = cfg
    app["sec"] = SecurityManager(cfg)
    app["wol_listen_state"] = {"running": False, "result": None, "started_at": 0}
    app.router.add_get("/", handle_index)
    app.router.add_get("/sw.js", handle_sw)
    app.router.add_get("/manifest.json", handle_manifest)
    app.router.add_get("/download/ThunderRemote.apk", handle_download_apk)
    app.router.add_get("/api/apk/version", handle_apk_version)
    app.router.add_static("/static/", STATIC_DIR)
    app.router.add_get("/api/auth/status", handle_auth_status)
    app.router.add_post("/api/auth/login", handle_login)
    app.router.add_post("/api/auth/logout", handle_logout)
    app.router.add_post("/api/auth/revoke_all", handle_revoke_all)
    app.router.add_get("/api/windows", handle_windows)
    app.router.add_get("/api/conversations", handle_conversations)
    app.router.add_get("/api/wol/status", handle_wol_status)
    app.router.add_get("/api/wol/listen", handle_wol_listen)
    app.router.add_post("/api/wol/listen", handle_wol_listen)
    app.router.add_post("/api/wol/selftest", handle_wol_selftest)
    app.router.add_get("/ws", handle_ws)
    return app


def main():
    parser = argparse.ArgumentParser(description="ThunderRemote - Puente Movil Seguro para CLI y Pantalla")
    parser.add_argument("--setup", action="store_true", help="Reconfigurar contrasena personal")
    parser.add_argument("--port", type=int, default=None, help="Puerto HTTP local")
    parser.add_argument("--autostart", action="store_true", help="Desplegar terminal Jordan al arrancar el PC")
    args = parser.parse_args()

    cfg = load_or_init_config(force_setup=args.setup)
    if args.port:
        cfg["port"] = args.port

    lock_file_acl_windows(CONFIG_PATH)
    lock_file_acl_windows(AUDIT_LOG_PATH)

    if args.autostart:
        ok_term, info_term = wb.launch_remote_terminal(r"C:\Users\PC\Desktop\ThunderCerebro", force=False)
        audit("AUTOSTART_TERMINAL", "local", f"ok={ok_term} {info_term}")

    app = create_app(cfg)
    ips = detect_local_ips()
    port = int(cfg["port"])

    print("=" * 66)
    print("  THUNDER REMOTE v2 - Consola CLI en Vivo + Control Seguro de PC")
    print("=" * 66)
    print(f"  Local PC      : http://127.0.0.1:{port}")
    for ip in ips["lan"]:
        print(f"  Wi-Fi Local   : http://{ip}:{port}")
    if ips["tailscale"]:
        for ip in ips["tailscale"]:
            print(f"  Tailscale 4G  : http://{ip}:{port}  [WIREGUARD CIFRADO]")
    else:
        print("  Fuera de casa : Instala Tailscale (ver SEGURIDAD_Y_ACCESO_REMOTO.md)")
    print("-" * 66)
    print(f"  Seguridad     : PBKDF2-SHA256 | Clave RAM efimera | CSP + Same-Origin")
    print(f"  Red permitida : LAN Privada + Tailscale (100.64.0.0/10) | Max sesiones: {cfg['max_active_sessions']}")
    print("  Kill Switch   : Ctrl+C en esta consola corta todo inmediatamente")
    print("=" * 66)
    audit("SERVER_START", "local", f"v2 escuchando en {cfg['host']}:{port}")

    web.run_app(app, host=cfg["host"], port=port, print=None)


if __name__ == "__main__":
    main()

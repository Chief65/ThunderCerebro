"""
ThunderRemote - Hardened Win32 Screen Capture, Window Manager & Safe Input Module
Optimizations:
- Fast frame deduplication (skip encoding/sending unchanged frames)
- Clipboard backup & restore after prompt injection
- Strict self-window protection (prevents killing ThunderRemote's own console)
- Per-monitor DPI awareness + strict HWND foreground verification
"""

import ctypes
from ctypes import wintypes
import hashlib
import io
import os
import threading
import time
from typing import Dict, List, Optional, Tuple
from PIL import Image, ImageGrab
try:
    import mss
except ImportError:
    mss = None

_tls = threading.local()
_monitors_cache: List[Dict] = []
_monitors_cache_ts: float = 0.0

try:
    ctypes.windll.shcore.SetProcessDpiAwareness(2)
except Exception:
    try:
        ctypes.windll.user32.SetProcessDPIAware()
    except Exception:
        pass

user32 = ctypes.windll.user32
kernel32 = ctypes.windll.kernel32

SELF_PID = os.getpid()

SW_MAXIMIZE = 3
SW_RESTORE = 9
SW_SHOW = 5
CF_UNICODETEXT = 13
GMEM_MOVEABLE = 0x0002

INPUT_MOUSE = 0
INPUT_KEYBOARD = 1

MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004
MOUSEEVENTF_RIGHTDOWN = 0x0008
MOUSEEVENTF_RIGHTUP = 0x0010
MOUSEEVENTF_MIDDLEDOWN = 0x0020
MOUSEEVENTF_MIDDLEUP = 0x0040
MOUSEEVENTF_WHEEL = 0x0800
MOUSEEVENTF_ABSOLUTE = 0x8000
MOUSEEVENTF_VIRTUALDESK = 0x4000

KEYEVENTF_EXTENDEDKEY = 0x0001
KEYEVENTF_KEYUP = 0x0002
KEYEVENTF_SCANCODE = 0x0008

SM_XVIRTUALSCREEN = 76
SM_YVIRTUALSCREEN = 77
SM_CXVIRTUALSCREEN = 78
SM_CYVIRTUALSCREEN = 79

VK_MAP = {
    "enter": 0x0D,
    "esc": 0x1B,
    "escape": 0x1B,
    "backspace": 0x08,
    "tab": 0x09,
    "space": 0x20,
    "up": 0x26,
    "down": 0x28,
    "left": 0x25,
    "right": 0x27,
    "pgup": 0x21,
    "pgdn": 0x22,
    "home": 0x24,
    "end": 0x23,
    "delete": 0x2E,
    "ctrl": 0x11,
    "shift": 0x10,
    "alt": 0x12,
    "win": 0x5B,
    "slash": 0xBF,
    "1": 0x31,
    "2": 0x32,
    "3": 0x33,
    "4": 0x34,
    "5": 0x35,
    "6": 0x36,
    "7": 0x37,
    "8": 0x38,
    "9": 0x39,
    "0": 0x30,
    "a": 0x41,
    "b": 0x42,
    "c": 0x43,
    "d": 0x44,
    "e": 0x45,
    "f": 0x46,
    "g": 0x47,
    "h": 0x48,
    "i": 0x49,
    "j": 0x4A,
    "k": 0x4B,
    "l": 0x4C,
    "m": 0x4D,
    "n": 0x4E,
    "o": 0x4F,
    "p": 0x50,
    "q": 0x51,
    "r": 0x52,
    "s": 0x53,
    "t": 0x54,
    "u": 0x55,
    "v": 0x56,
    "w": 0x57,
    "x": 0x58,
    "y": 0x59,
    "z": 0x5A,
    "f1": 0x70,
    "f2": 0x71,
    "f3": 0x72,
    "f4": 0x73,
    "f5": 0x74,
    "f11": 0x7A,
}

# Explicit 64-bit ctypes signatures
kernel32.GlobalAlloc.argtypes = [wintypes.UINT, ctypes.c_size_t]
kernel32.GlobalAlloc.restype = wintypes.HGLOBAL
kernel32.GlobalFree.argtypes = [wintypes.HGLOBAL]
kernel32.GlobalFree.restype = wintypes.HGLOBAL
kernel32.GlobalLock.argtypes = [wintypes.HGLOBAL]
kernel32.GlobalLock.restype = wintypes.LPVOID
kernel32.GlobalUnlock.argtypes = [wintypes.HGLOBAL]
kernel32.GlobalUnlock.restype = wintypes.BOOL
user32.OpenClipboard.argtypes = [wintypes.HWND]
user32.OpenClipboard.restype = wintypes.BOOL
user32.EmptyClipboard.argtypes = []
user32.EmptyClipboard.restype = wintypes.BOOL
user32.GetClipboardData.argtypes = [wintypes.UINT]
user32.GetClipboardData.restype = wintypes.HANDLE
user32.SetClipboardData.argtypes = [wintypes.UINT, wintypes.HANDLE]
user32.SetClipboardData.restype = wintypes.HANDLE
user32.CloseClipboard.argtypes = []
user32.CloseClipboard.restype = wintypes.BOOL
user32.IsClipboardFormatAvailable.argtypes = [wintypes.UINT]
user32.IsClipboardFormatAvailable.restype = wintypes.BOOL


class MOUSEINPUT(ctypes.Structure):
    _fields_ = [
        ("dx", wintypes.LONG),
        ("dy", wintypes.LONG),
        ("mouseData", wintypes.DWORD),
        ("dwFlags", wintypes.DWORD),
        ("time", wintypes.DWORD),
        ("dwExtraInfo", ctypes.POINTER(wintypes.ULONG)),
    ]


class KEYBDINPUT(ctypes.Structure):
    _fields_ = [
        ("wVk", wintypes.WORD),
        ("wScan", wintypes.WORD),
        ("dwFlags", wintypes.DWORD),
        ("time", wintypes.DWORD),
        ("dwExtraInfo", ctypes.POINTER(wintypes.ULONG)),
    ]


class HARDWAREINPUT(ctypes.Structure):
    _fields_ = [
        ("uMsg", wintypes.DWORD),
        ("wParamL", wintypes.WORD),
        ("wParamH", wintypes.WORD),
    ]


class INPUT_UNION(ctypes.Union):
    _fields_ = [
        ("mi", MOUSEINPUT),
        ("ki", KEYBDINPUT),
        ("hi", HARDWAREINPUT),
    ]


class INPUT(ctypes.Structure):
    _fields_ = [
        ("type", wintypes.DWORD),
        ("union", INPUT_UNION),
    ]


class RECT(ctypes.Structure):
    _fields_ = [
        ("left", wintypes.LONG),
        ("top", wintypes.LONG),
        ("right", wintypes.LONG),
        ("bottom", wintypes.LONG),
    ]


def list_monitors(use_cache: bool = False) -> List[Dict]:
    global _monitors_cache, _monitors_cache_ts
    now = time.monotonic()
    if use_cache and _monitors_cache and (now - _monitors_cache_ts) < 3.0:
        return _monitors_cache

    monitors = []

    @ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HMONITOR, wintypes.HDC, ctypes.POINTER(RECT), wintypes.LPARAM)
    def callback(hmon, hdc, rect_ptr, lparam):
        r = rect_ptr.contents
        monitors.append({
            "index": len(monitors),
            "left": r.left,
            "top": r.top,
            "right": r.right,
            "bottom": r.bottom,
            "width": r.right - r.left,
            "height": r.bottom - r.top,
        })
        return True

    user32.EnumDisplayMonitors(0, 0, callback, 0)
    if not monitors:
        w = user32.GetSystemMetrics(0)
        h = user32.GetSystemMetrics(1)
        monitors.append({"index": 0, "left": 0, "top": 0, "right": w, "bottom": h, "width": w, "height": h})
    _monitors_cache = monitors
    _monitors_cache_ts = now
    return monitors


def _get_thread_mss():
    sct = getattr(_tls, "mss_instance", None)
    if sct is None and mss is not None:
        sct = mss.mss()
        _tls.mss_instance = sct
    return sct


def capture_jpeg_if_changed(
    monitor_index: int = 0,
    max_width: int = 1280,
    quality: int = 62,
    prev_hash: Optional[bytes] = None,
) -> Tuple[Optional[bytes], bytes, int, int]:
    """
    Capture monitor and skip JPEG encoding if pixels are identical to prev_hash.
    Reuses per-thread mss handle and cached monitor bounds for low CPU overhead.
    Returns (jpeg_bytes_or_None, new_hash, orig_w, orig_h).
    """
    mons = list_monitors(use_cache=True)
    mon = mons[monitor_index] if 0 <= monitor_index < len(mons) else mons[0]
    if mss is not None:
        sct = _get_thread_mss()
        try:
            sct_img = sct.grab({"left": mon["left"], "top": mon["top"], "width": mon["width"], "height": mon["height"]})
        except Exception:
            # Recreate handle once if display mode or desktop session switched
            try:
                sct.close()
            except Exception:
                pass
            _tls.mss_instance = mss.mss()
            sct_img = _tls.mss_instance.grab({"left": mon["left"], "top": mon["top"], "width": mon["width"], "height": mon["height"]})
        img = Image.frombytes("RGB", sct_img.size, sct_img.bgra, "raw", "BGRX")
    else:
        bbox = (mon["left"], mon["top"], mon["right"], mon["bottom"])
        img = ImageGrab.grab(bbox=bbox, all_screens=True).convert("RGB")
    orig_w, orig_h = img.size

    # Fast structural hash on 160x90 grayscale thumbnail (~0.2ms, huge bandwidth saver when idle)
    thumb = img.resize((160, 90), Image.Resampling.NEAREST).convert("L")
    cur_hash = hashlib.blake2b(thumb.tobytes(), digest_size=16).digest()
    if prev_hash is not None and cur_hash == prev_hash:
        return None, cur_hash, orig_w, orig_h

    if orig_w > max_width:
        ratio = max_width / float(orig_w)
        new_h = max(1, int(orig_h * ratio))
        img = img.resize((max_width, new_h), Image.Resampling.BILINEAR)

    buf = io.BytesIO()
    img.save(buf, format="JPEG", quality=quality, optimize=False)
    return buf.getvalue(), cur_hash, orig_w, orig_h


def _get_window_pid(hwnd: int) -> int:
    pid = wintypes.DWORD(0)
    user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
    return int(pid.value)


def _is_self_bridge_window(hwnd: int, title: str) -> bool:
    if _get_window_pid(hwnd) == SELF_PID:
        return True
    if "thunderremote" in title.lower():
        return True
    return False


def list_windows() -> List[Dict]:
    windows = []
    # Strict CLI terminal keywords (excludes code editors like VS Code / Cursor from Consola CLI filter)
    cli_keywords = (
        "antigravity", "agy", "powershell", "windows terminal",
        "command prompt", "cmd.exe", "bash", "thundercerebro"
    )
    exclude_cli_keywords = ("visual studio code", "cursor -", "notepad", "chrome", "edge", "firefox")
    skip_titles = ("Program Manager", "Settings", "Windows Input Experience")

    @ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)
    def enum_cb(hwnd, lparam):
        if not user32.IsWindowVisible(hwnd):
            return True
        length = user32.GetWindowTextLengthW(hwnd)
        if length <= 0:
            return True
        buf = ctypes.create_unicode_buffer(length + 1)
        user32.GetWindowTextW(hwnd, buf, length + 1)
        title = buf.value.strip()
        if not title or title in skip_titles:
            return True
        if _is_self_bridge_window(int(hwnd), title):
            return True
        lower = title.lower()
        is_cli = any(k in lower for k in cli_keywords) and not any(ex in lower for ex in exclude_cli_keywords)
        windows.append({
            "hwnd": int(hwnd),
            "title": title,
            "is_cli": is_cli,
            "minimized": bool(user32.IsIconic(hwnd)),
        })
        return True

    user32.EnumWindows(enum_cb, 0)
    windows.sort(key=lambda w: (not w["is_cli"], w["title"].lower()))
    return windows


def get_window_title(hwnd: int) -> str:
    if not hwnd or not user32.IsWindow(hwnd):
        return ""
    length = user32.GetWindowTextLengthW(hwnd)
    if length <= 0:
        return ""
    buf = ctypes.create_unicode_buffer(length + 1)
    user32.GetWindowTextW(hwnd, buf, length + 1)
    return buf.value.strip()


def focus_window_safe(hwnd: int, expected_title_substr: Optional[str] = None, maximize: bool = False) -> Tuple[bool, str]:
    if not hwnd or not user32.IsWindow(hwnd) or not user32.IsWindowVisible(hwnd):
        return False, "La ventana seleccionada no esta disponible."

    actual_title = get_window_title(hwnd)
    if _is_self_bridge_window(hwnd, actual_title):
        return False, "Bloqueado por seguridad: no se puede controlar la propia consola de ThunderRemote."

    if expected_title_substr and expected_title_substr.lower() not in actual_title.lower():
        return False, f"La ventana cambio de titulo ('{actual_title}'). Refresca y seleccionala de nuevo."

    if maximize:
        user32.ShowWindow(hwnd, SW_MAXIMIZE)
    elif user32.IsIconic(hwnd):
        user32.ShowWindow(hwnd, SW_RESTORE)
    else:
        user32.ShowWindow(hwnd, SW_SHOW)

    fg_hwnd = user32.GetForegroundWindow()
    if fg_hwnd != hwnd:
        cur_tid = kernel32.GetCurrentThreadId()
        fg_tid = user32.GetWindowThreadProcessId(fg_hwnd, None) if fg_hwnd else 0
        tgt_tid = user32.GetWindowThreadProcessId(hwnd, None)
        attached_fg = False
        attached_tgt = False
        try:
            if fg_tid and fg_tid != cur_tid:
                attached_fg = bool(user32.AttachThreadInput(cur_tid, fg_tid, True))
            if tgt_tid and tgt_tid != cur_tid:
                attached_tgt = bool(user32.AttachThreadInput(cur_tid, tgt_tid, True))
            user32.BringWindowToTop(hwnd)
            user32.SetForegroundWindow(hwnd)
        finally:
            if attached_tgt:
                user32.AttachThreadInput(cur_tid, tgt_tid, False)
            if attached_fg:
                user32.AttachThreadInput(cur_tid, fg_tid, False)

    time.sleep(0.11)
    if user32.GetForegroundWindow() != hwnd:
        return False, "Windows bloqueo el foco (ventana Admin/UAC o sesion bloqueada)."
    return True, actual_title


def _send_inputs(inputs: List[INPUT]):
    arr = (INPUT * len(inputs))(*inputs)
    user32.SendInput(len(inputs), arr, ctypes.sizeof(INPUT))


def _norm_virtual_coords(abs_x: int, abs_y: int) -> Tuple[int, int]:
    vx = user32.GetSystemMetrics(SM_XVIRTUALSCREEN)
    vy = user32.GetSystemMetrics(SM_YVIRTUALSCREEN)
    vw = max(1, user32.GetSystemMetrics(SM_CXVIRTUALSCREEN) - 1)
    vh = max(1, user32.GetSystemMetrics(SM_CYVIRTUALSCREEN) - 1)
    nx = int(round(((abs_x - vx) * 65535.0) / vw))
    ny = int(round(((abs_y - vy) * 65535.0) / vh))
    return max(0, min(65535, nx)), max(0, min(65535, ny))


def mouse_action(monitor_index: int, rel_x: float, rel_y: float, action: str = "left_click", wheel_delta: int = 0):
    mons = list_monitors()
    mon = mons[monitor_index] if 0 <= monitor_index < len(mons) else mons[0]
    abs_x = int(mon["left"] + max(0.0, min(1.0, rel_x)) * mon["width"])
    abs_y = int(mon["top"] + max(0.0, min(1.0, rel_y)) * mon["height"])
    nx, ny = _norm_virtual_coords(abs_x, abs_y)
    base_flags = MOUSEEVENTF_MOVE | MOUSEEVENTF_ABSOLUTE | MOUSEEVENTF_VIRTUALDESK

    def mk_mouse(flags, data=0):
        inp = INPUT(type=INPUT_MOUSE)
        inp.union.mi = MOUSEINPUT(dx=nx, dy=ny, mouseData=data, dwFlags=flags, time=0, dwExtraInfo=None)
        return inp

    if action == "move":
        _send_inputs([mk_mouse(base_flags)])
    elif action == "left_click":
        _send_inputs([mk_mouse(base_flags), mk_mouse(base_flags | MOUSEEVENTF_LEFTDOWN), mk_mouse(base_flags | MOUSEEVENTF_LEFTUP)])
    elif action == "double_click":
        _send_inputs([mk_mouse(base_flags), mk_mouse(base_flags | MOUSEEVENTF_LEFTDOWN), mk_mouse(base_flags | MOUSEEVENTF_LEFTUP)])
        time.sleep(0.055)
        _send_inputs([mk_mouse(base_flags | MOUSEEVENTF_LEFTDOWN), mk_mouse(base_flags | MOUSEEVENTF_LEFTUP)])
    elif action == "right_click":
        _send_inputs([mk_mouse(base_flags), mk_mouse(base_flags | MOUSEEVENTF_RIGHTDOWN), mk_mouse(base_flags | MOUSEEVENTF_RIGHTUP)])
    elif action == "wheel":
        delta_dword = max(-1200, min(1200, int(wheel_delta))) & 0xFFFFFFFF
        _send_inputs([mk_mouse(base_flags), mk_mouse(MOUSEEVENTF_WHEEL, data=delta_dword)])


def press_key_combo(keys: List[str]):
    # Cap combo length to prevent abuse
    vks = [VK_MAP[k.lower()] for k in keys[:4] if k.lower() in VK_MAP]
    if not vks:
        return
    downs = []
    ups = []
    for vk in vks:
        d = INPUT(type=INPUT_KEYBOARD)
        d.union.ki = KEYBDINPUT(wVk=vk, wScan=0, dwFlags=0, time=0, dwExtraInfo=None)
        downs.append(d)
    for vk in reversed(vks):
        u = INPUT(type=INPUT_KEYBOARD)
        u.union.ki = KEYBDINPUT(wVk=vk, wScan=0, dwFlags=KEYEVENTF_KEYUP, time=0, dwExtraInfo=None)
        ups.append(u)
    _send_inputs(downs)
    time.sleep(0.03)
    _send_inputs(ups)


def get_clipboard_text() -> Optional[str]:
    if not user32.IsClipboardFormatAvailable(CF_UNICODETEXT):
        return None
    for _ in range(4):
        if user32.OpenClipboard(0):
            break
        time.sleep(0.02)
    else:
        return None
    try:
        handle = user32.GetClipboardData(CF_UNICODETEXT)
        if not handle:
            return None
        ptr = kernel32.GlobalLock(handle)
        if not ptr:
            return None
        try:
            return ctypes.wstring_at(ptr)
        finally:
            kernel32.GlobalUnlock(handle)
    finally:
        user32.CloseClipboard()


def set_clipboard_text(text: str) -> bool:
    for _ in range(5):
        if user32.OpenClipboard(0):
            break
        time.sleep(0.025)
    else:
        return False
    try:
        user32.EmptyClipboard()
        encoded = text.encode("utf-16-le") + b"\x00\x00"
        h_mem = kernel32.GlobalAlloc(GMEM_MOVEABLE, len(encoded))
        if not h_mem:
            return False
        ptr = kernel32.GlobalLock(h_mem)
        if not ptr:
            kernel32.GlobalFree(h_mem)
            return False
        try:
            ctypes.memmove(ptr, encoded, len(encoded))
        finally:
            kernel32.GlobalUnlock(h_mem)
        if not user32.SetClipboardData(CF_UNICODETEXT, h_mem):
            kernel32.GlobalFree(h_mem)
            return False
        return True
    finally:
        user32.CloseClipboard()


def send_prompt_to_window(
    hwnd: int,
    text: str,
    expected_title: Optional[str] = None,
    auto_enter: bool = True,
    use_ctrl_shift_v: bool = False,
) -> Tuple[bool, str]:
    ok, msg = focus_window_safe(hwnd, expected_title_substr=expected_title)
    if not ok:
        return False, msg

    prev_clip = get_clipboard_text()
    if not set_clipboard_text(text):
        return False, "No se pudo acceder al portapapeles de Windows."

    time.sleep(0.05)
    if user32.GetForegroundWindow() != hwnd:
        if prev_clip is not None:
            set_clipboard_text(prev_clip)
        return False, "Se perdio el foco de la ventana antes de pegar. Envio cancelado."

    press_key_combo(["ctrl", "shift", "v"] if use_ctrl_shift_v else ["ctrl", "v"])
    if auto_enter:
        time.sleep(0.10)
        press_key_combo(["enter"])

    # Restore previous clipboard after paste finishes
    if prev_clip is not None:
        time.sleep(0.18)
        set_clipboard_text(prev_clip)

    return True, f"Enviado a: {msg}"


def send_ctrl_c_to_window(hwnd: int, expected_title: Optional[str] = None) -> Tuple[bool, str]:
    """Safely send Ctrl+C exclusively to a verified target CLI window (never ThunderRemote itself)."""
    ok, msg = focus_window_safe(hwnd, expected_title_substr=expected_title)
    if not ok:
        return False, msg
    if user32.GetForegroundWindow() != hwnd:
        return False, "Se perdio el foco antes de enviar Ctrl+C."
    press_key_combo(["ctrl", "c"])
    return True, f"Ctrl+C enviado a: {msg}"


_EXTENDED_VKS = {0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27, 0x28, 0x2E}


def key_state(key: str, down: bool) -> bool:
    """Press or release a single whitelisted key with hardware scancode (for games like Minecraft)."""
    vk = VK_MAP.get(key.lower())
    if not vk:
        return False
    scan = user32.MapVirtualKeyW(vk, 0)
    flags = 0 if down else KEYEVENTF_KEYUP
    if vk in _EXTENDED_VKS:
        flags |= KEYEVENTF_EXTENDEDKEY
    inp = INPUT(type=INPUT_KEYBOARD)
    inp.union.ki = KEYBDINPUT(wVk=vk, wScan=scan, dwFlags=flags, time=0, dwExtraInfo=None)
    _send_inputs([inp])
    return True


def mouse_relative_move(dx: int, dy: int):
    """Send relative mouse delta for 3D camera look (Minecraft raw/pointer-lock)."""
    dx = max(-350, min(350, int(dx)))
    dy = max(-350, min(350, int(dy)))
    if dx == 0 and dy == 0:
        return
    inp = INPUT(type=INPUT_MOUSE)
    inp.union.mi = MOUSEINPUT(dx=dx, dy=dy, mouseData=0, dwFlags=MOUSEEVENTF_MOVE, time=0, dwExtraInfo=None)
    _send_inputs([inp])


def mouse_button_state(button: str, down: bool) -> bool:
    """Press or release left/right/middle mouse button at current cursor position."""
    btn_map = {
        "left": (MOUSEEVENTF_LEFTDOWN, MOUSEEVENTF_LEFTUP),
        "right": (MOUSEEVENTF_RIGHTDOWN, MOUSEEVENTF_RIGHTUP),
        "middle": (MOUSEEVENTF_MIDDLEDOWN, MOUSEEVENTF_MIDDLEUP),
    }
    pair = btn_map.get(button.lower())
    if not pair:
        return False
    flag = pair[0] if down else pair[1]
    inp = INPUT(type=INPUT_MOUSE)
    inp.union.mi = MOUSEINPUT(dx=0, dy=0, mouseData=0, dwFlags=flag, time=0, dwExtraInfo=None)
    _send_inputs([inp])
    return True


def release_inputs(keys: List[str], buttons: List[str]):
    """Release any held keys and mouse buttons on disconnect or control-off."""
    for k in keys:
        key_state(k, False)
    for b in buttons:
        mouse_button_state(b, False)


def send_mc_chat_text(text: str) -> Tuple[bool, str]:
    """Open Minecraft chat ('t'), paste text safely via clipboard, and press Enter."""
    clean = text.strip()
    if not clean:
        return False, "Mensaje vacio."
    prev_clip = get_clipboard_text()
    if not set_clipboard_text(clean):
        return False, "No se pudo acceder al portapapeles."
    key_state("t", True)
    time.sleep(0.03)
    key_state("t", False)
    time.sleep(0.11)
    press_key_combo(["ctrl", "v"])
    time.sleep(0.07)
    press_key_combo(["enter"])
    if prev_clip is not None:
        time.sleep(0.18)
        set_clipboard_text(prev_clip)
    return True, f"Chat MC enviado: {clean[:36]}"


def _find_window_by_title_regex(pattern: str, exclude_pattern: Optional[str] = None) -> Optional[Dict]:
    import re
    rx = re.compile(pattern, re.IGNORECASE)
    ex = re.compile(exclude_pattern, re.IGNORECASE) if exclude_pattern else None
    for w in list_windows():
        title = w.get("title", "")
        if rx.search(title) and not (ex and ex.search(title)):
            return w
    return None


def _is_window_fullscreen(hwnd: int) -> bool:
    rect = wintypes.RECT()
    if not user32.GetWindowRect(hwnd, ctypes.byref(rect)):
        return False
    mons = list_monitors(use_cache=True)
    if not mons:
        return False
    cx = (rect.left + rect.right) // 2
    cy = (rect.top + rect.bottom) // 2
    target = mons[0]
    for m in mons:
        if m["left"] <= cx <= m["right"] and m["top"] <= cy <= m["bottom"]:
            target = m
            break
    return (
        rect.left <= target["left"] + 2
        and rect.top <= target["top"] + 2
        and rect.right >= target["right"] - 2
        and rect.bottom >= target["bottom"] - 2
    )


def ensure_minecraft_fullscreen_option() -> bool:
    """Ensure fullscreen:true in .minecraft/options.txt before launching."""
    opts_path = os.path.join(os.environ.get("APPDATA", ""), ".minecraft", "options.txt")
    if not os.path.isfile(opts_path):
        return False
    try:
        with open(opts_path, "r", encoding="utf-8", errors="ignore") as f:
            lines = f.readlines()
        changed = False
        new_lines = []
        found = False
        for line in lines:
            if line.startswith("fullscreen:"):
                found = True
                if line.strip() != "fullscreen:true":
                    new_lines.append("fullscreen:true\n")
                    changed = True
                else:
                    new_lines.append(line)
            else:
                new_lines.append(line)
        if not found:
            new_lines.append("fullscreen:true\n")
            changed = True
        if changed:
            with open(opts_path, "w", encoding="utf-8") as f:
                f.writelines(new_lines)
        return True
    except Exception:
        return False


def launch_remote_terminal(
    workspace_dir: str = r"C:\Users\PC\Desktop\ThunderCerebro",
    force: bool = False,
    skip_permissions: bool = True,
    with_context: bool = True,
) -> Tuple[bool, str]:
    """Open Windows Terminal in workspace_dir running agy (--dangerously-skip-permissions)."""
    import shutil
    import subprocess

    if not force:
        existing = _find_window_by_title_regex(r"ThunderCerebro|agy|Jordan|Antigravity|PowerShell")
        if existing:
            return True, f"Terminal ya activo: {existing['title']}"

    wt_exe = shutil.which("wt.exe") or os.path.join(
        os.environ.get("LOCALAPPDATA", ""), "Microsoft", "WindowsApps", "wt.exe"
    )
    flags = "--dangerously-skip-permissions " if skip_permissions else ""
    stamp = time.strftime("%H:%M")
    title_cmd = f'$Host.UI.RawUI.WindowTitle = "PowerShell CLI · ThunderCerebro ({stamp})"; '
    if with_context:
        prompt = (
            "Contexto de sistema: El PC acaba de iniciarse de forma remota mediante ThunderRemote (Wake-on-LAN). "
            "Esta terminal se ha desplegado automaticamente en C:\\Users\\PC\\Desktop\\ThunderCerebro. "
            "Estas operando en sesion remota con el Sr Ramos; espera sus instrucciones desde el movil o escritorio."
        )
        ps_cmd = f'{title_cmd}agy {flags}-i "{prompt}"'
    else:
        ps_cmd = f'{title_cmd}agy {flags}'.strip()

    try:
        if os.path.isfile(wt_exe):
            subprocess.Popen(
                [wt_exe, "--title", f"PowerShell CLI · {stamp}", "-d", workspace_dir, "powershell.exe", "-NoExit", "-Command", ps_cmd],
                cwd=workspace_dir,
                creationflags=0x00000010,  # CREATE_NEW_CONSOLE
            )
        else:
            subprocess.Popen(
                ["powershell.exe", "-NoExit", "-Command", f'Set-Location "{workspace_dir}"; {ps_cmd}'],
                cwd=workspace_dir,
                creationflags=0x00000010,
            )
        return True, "Nuevo chat CLI abierto en ThunderCerebro."
    except Exception as e:
        return False, f"Error lanzando terminal: {e}"


_mc_launch_lock = None


def _get_mc_lock():
    global _mc_launch_lock
    if _mc_launch_lock is None:
        import threading
        _mc_launch_lock = threading.Lock()
    return _mc_launch_lock


def _click_minecraft_launcher_play() -> bool:
    """Use Windows UIAutomation to locate and invoke the Play/Jugar button in Minecraft Launcher."""
    import subprocess
    ps_script = r'''
Add-Type -AssemblyName UIAutomationClient
$root = [System.Windows.Automation.AutomationElement]::RootElement
$wins = $root.FindAll([System.Windows.Automation.TreeScope]::Children, [System.Windows.Automation.Condition]::TrueCondition)
foreach ($w in $wins) {
    $name = $w.Current.Name
    if ($name -match "Minecraft Launcher") {
        $btnCond = New-Object System.Windows.Automation.PropertyCondition(
            [System.Windows.Automation.AutomationElement]::ControlTypeProperty,
            [System.Windows.Automation.ControlType]::Button
        )
        $btns = $w.FindAll([System.Windows.Automation.TreeScope]::Descendants, $btnCond)
        foreach ($b in $btns) {
            $bName = $b.Current.Name
            if ($bName -match "^(Jugar|Play|JUGAR|PLAY)") {
                try {
                    $inv = $b.GetCurrentPattern([System.Windows.Automation.InvokePattern]::Pattern)
                    $inv.Invoke()
                    Write-Output "INVOKED:$bName"
                    exit 0
                } catch {
                    try {
                        $b.SetFocus()
                        Write-Output "FOCUSED:$bName"
                        exit 0
                    } catch {}
                }
            }
        }
    }
}
exit 1
'''
    try:
        res = subprocess.run(
            ["powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", ps_script],
            capture_output=True,
            text=True,
            timeout=10,
        )
        out = (res.stdout or "").strip()
        if out.startswith("FOCUSED:"):
            time.sleep(0.15)
            press_key_combo(["enter"])
            return True
        return out.startswith("INVOKED:")
    except Exception:
        return False


def launch_and_focus_minecraft() -> Tuple[bool, str]:
    """Focus Minecraft in fullscreen if running, or launch Launcher -> Play -> Fullscreen."""
    import subprocess
    import threading

    game_win = _find_window_by_title_regex(
        r"Minecraft\*?\s*(1\.|2[0-9]\.|Snapshot)|Badlion|Lunar Client|Feather",
        exclude_pattern=r"Launcher",
    )
    if game_win:
        hwnd = int(game_win["hwnd"])
        ok, info = focus_window_safe(hwnd, maximize=True)
        if ok and not _is_window_fullscreen(hwnd):
            time.sleep(0.15)
            press_key_combo(["f11"])
        return ok, f"Minecraft enfocado en pantalla completa ({info})"

    lock = _get_mc_lock()
    if not lock.acquire(blocking=False):
        return True, "Minecraft ya se esta iniciando en segundo plano..."

    def _worker():
        try:
            ensure_minecraft_fullscreen_option()
            launcher_win = _find_window_by_title_regex(r"Minecraft Launcher")
            if not launcher_win:
                exe_path = r"C:\XboxGames\Minecraft Launcher\Content\Minecraft.exe"
                if os.path.isfile(exe_path):
                    subprocess.Popen([exe_path])
                else:
                    subprocess.Popen(["cmd.exe", "/c", "start", "", "minecraft:"])

            # Wait for Launcher window and click Jugar/Play
            clicked_play = False
            deadline = time.time() + 35.0
            while time.time() < deadline:
                gwin = _find_window_by_title_regex(
                    r"Minecraft\*?\s*(1\.|2[0-9]\.|Snapshot)|Badlion|Lunar Client|Feather",
                    exclude_pattern=r"Launcher",
                )
                if gwin:
                    break
                lwin = _find_window_by_title_regex(r"Minecraft Launcher")
                if lwin and not clicked_play:
                    focus_window_safe(int(lwin["hwnd"]), maximize=False)
                    time.sleep(2.0)
                    if _click_minecraft_launcher_play():
                        clicked_play = True
                time.sleep(1.5)

            # Wait for game window and force fullscreen
            game_deadline = time.time() + 50.0
            while time.time() < game_deadline:
                gwin = _find_window_by_title_regex(
                    r"Minecraft\*?\s*(1\.|2[0-9]\.|Snapshot)|Badlion|Lunar Client|Feather",
                    exclude_pattern=r"Launcher",
                )
                if gwin:
                    hwnd = int(gwin["hwnd"])
                    time.sleep(1.0)
                    focus_window_safe(hwnd, maximize=True)
                    if not _is_window_fullscreen(hwnd):
                        time.sleep(0.2)
                        press_key_combo(["f11"])
                    break
                time.sleep(1.2)
        finally:
            lock.release()

    threading.Thread(target=_worker, daemon=True).start()
    return True, "Iniciando Minecraft Launcher -> Jugar -> Pantalla Completa..."

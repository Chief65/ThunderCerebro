"""
Cliente local oficial para Google Antigravity CLI (`agy.exe --print --output-format json`).
Permite que ThunderHub Desktop ejecute todo El Creador de forma 100% automatica en PC
usando la sesion local de Antigravity (0 API Key externa, sin ventana negra de consola).
"""
from __future__ import annotations

import asyncio
import json
import os
import shutil
import subprocess
import time
from pathlib import Path
from typing import Any

from . import config

AGY_RUNNER_DIR = config.TMP_DIR / "agy_runner"
AGY_RUNNER_DIR.mkdir(parents=True, exist_ok=True)

DEFAULT_AGY_MODEL_FAST = os.environ.get("AGY_MODEL_FAST", "gemini-helium-low").strip() or "gemini-helium-low"
DEFAULT_AGY_MODEL_STD = os.environ.get("AGY_MODEL_STANDARD", "gemini-4-neon-medium").strip() or "gemini-4-neon-medium"
DEFAULT_AGY_MODEL_PRO = os.environ.get("AGY_MODEL_PRO", "gemini-4-neon-high").strip() or "gemini-4-neon-high"

# Limite seguro para argv en Windows CreateProcessW (32,767 chars max)
MAX_WIN_PROMPT_CHARS = 26000


def find_agy_binary() -> str | None:
    env_bin = os.environ.get("THUNDERHUB_AGY_BIN", "").strip()
    if env_bin and Path(env_bin).is_file():
        return env_bin
    found = shutil.which("agy")
    if found:
        return found
    local_app = os.environ.get("LOCALAPPDATA", "")
    candidates = [
        Path(local_app) / "agy" / "bin" / "agy.exe",
        Path.home() / "AppData" / "Local" / "agy" / "bin" / "agy.exe",
        Path.home() / ".local" / "bin" / "agy",
    ]
    for c in candidates:
        if c.is_file():
            return str(c)
    return None


def _creation_flags() -> int:
    return getattr(subprocess, "CREATE_NO_WINDOW", 0)


def _compose_prompt(system_prefix: str, user_prompt: str) -> str:
    guard = (
        "MODO COMPILADOR JSON PURO (THUNDERHUB LOCAL):\n"
        "- NO llames ninguna herramienta, NO leas archivos, NO ejecutes comandos.\n"
        "- Toda la informacion y reglas necesarias estan incluidas abajo.\n"
        "- Responde EXCLUSIVAMENTE con el objeto JSON valido solicitado (sin markdown ni texto fuera del JSON).\n\n"
    )
    sys_clean = (system_prefix or "").strip()
    usr_clean = (user_prompt or "").strip()
    full = f"{guard}=== REGLAS Y CONTEXTO ===\n{sys_clean}\n\n=== TAREA ACTUAL ===\n{usr_clean}"
    if len(full) > MAX_WIN_PROMPT_CHARS:
        budget_sys = max(4000, MAX_WIN_PROMPT_CHARS - len(guard) - len(usr_clean) - 120)
        sys_clean = sys_clean[:budget_sys] + "\n[...contexto recortado por limite CLI Windows...]"
        full = f"{guard}=== REGLAS Y CONTEXTO ===\n{sys_clean}\n\n=== TAREA ACTUAL ===\n{usr_clean}"
        if len(full) > MAX_WIN_PROMPT_CHARS:
            full = full[:MAX_WIN_PROMPT_CHARS]
    return full


def _sync_generate_via_agy(
    *,
    system_prefix: str,
    user_prompt: str,
    model: str,
    timeout: int = 180,
) -> dict[str, Any]:
    from . import gemini_client

    agy_bin = find_agy_binary()
    if not agy_bin:
        raise gemini_client.GeminiError(
            "No se encontro `agy.exe` (Antigravity CLI) en el PC. Cambia a Modo Sesion o Gemini API en Motor IA.",
            503,
        )

    full_prompt = _compose_prompt(system_prefix, user_prompt)
    cmd = [
        agy_bin,
        "--output-format", "json",
        "--disable-slash-commands",
        "--model", model,
        "--print-timeout", f"{max(30, int(timeout))}s",
        f"-p={full_prompt}",
    ]

    t0 = time.perf_counter()
    try:
        proc = subprocess.run(
            cmd,
            cwd=str(AGY_RUNNER_DIR),
            stdin=subprocess.DEVNULL,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=max(45, int(timeout) + 20),
            creationflags=_creation_flags(),
        )
    except subprocess.TimeoutExpired:
        raise gemini_client.GeminiError(
            f"Antigravity CLI ({model}) excedio el tiempo limite de {timeout}s. Prueba un modelo mas rapido (gemini-helium-low).",
            504,
        )
    except OSError as exc:
        raise gemini_client.GeminiError(f"Error ejecutando Antigravity CLI: {exc}", 500)

    wall_ms = int((time.perf_counter() - t0) * 1000)
    stdout = (proc.stdout or "").strip()
    stderr = (proc.stderr or "").strip()

    if proc.returncode != 0:
        detail = stderr or stdout or f"codigo {proc.returncode}"
        raise gemini_client.GeminiError(f"Antigravity CLI fallo ({proc.returncode}): {detail[:420]}", 502)

    envelope: dict[str, Any] = {}
    try:
        envelope = json.loads(stdout)
    except json.JSONDecodeError:
        # Si stdout tuviera alguna linea previa, intentar leer la ultima linea JSON
        for line in reversed(stdout.splitlines()):
            line = line.strip()
            if line.startswith("{") and line.endswith("}"):
                try:
                    envelope = json.loads(line)
                    break
                except json.JSONDecodeError:
                    pass
    if not envelope or not isinstance(envelope, dict):
        raise gemini_client.GeminiError(f"Salida inesperada de Antigravity CLI: {stdout[:300]}", 502)

    if str(envelope.get("status", "")).upper() not in ("SUCCESS", "OK", ""):
        raise gemini_client.GeminiError(
            f"Antigravity CLI devolvio estado {envelope.get('status')}: {str(envelope.get('error') or envelope.get('response') or '')[:350]}",
            502,
        )

    raw_response = envelope.get("structured_output")
    if raw_response is None:
        resp_text = str(envelope.get("response") or "").strip()
        parsed = gemini_client._extract_json_object(resp_text)
    else:
        parsed = raw_response
        resp_text = json.dumps(raw_response, ensure_ascii=False)

    usage = envelope.get("usage") if isinstance(envelope.get("usage"), dict) else {}
    in_tok = int(usage.get("input_tokens") or gemini_client.estimate_tokens(full_prompt))
    cached_tok = int(usage.get("cache_read_tokens") or 0)
    out_tok = int(usage.get("output_tokens") or gemini_client.estimate_tokens(resp_text))

    return {
        "data": parsed,
        "raw_text": resp_text,
        "model": f"agy:{model}",
        "prefix_sha256": gemini_client.hash_prefix(system_prefix),
        "input_tokens": in_tok,
        "cached_tokens": cached_tok,
        "output_tokens": out_tok,
        "est_cost_usd": 0.0,
        "latency_ms": wall_ms,
        "conversation_id": str(envelope.get("conversation_id") or ""),
    }


async def generate_json_via_agy(
    *,
    system_prefix: str,
    user_prompt: str,
    model: str,
    timeout: int = 180,
) -> dict[str, Any]:
    return await asyncio.to_thread(
        _sync_generate_via_agy,
        system_prefix=system_prefix,
        user_prompt=user_prompt,
        model=model,
        timeout=timeout,
    )


def _sync_test_agy() -> dict[str, Any]:
    agy_bin = find_agy_binary()
    if not agy_bin:
        return {"ok": False, "error": "No se encontro agy.exe en este PC.", "binary": "", "models": []}
    try:
        proc = subprocess.run(
            [agy_bin, "models"],
            cwd=str(AGY_RUNNER_DIR),
            stdin=subprocess.DEVNULL,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=25,
            creationflags=_creation_flags(),
        )
    except Exception as exc:
        return {"ok": False, "error": str(exc), "binary": agy_bin, "models": []}

    if proc.returncode != 0:
        return {"ok": False, "error": (proc.stderr or proc.stdout or "Error agy models")[:300], "binary": agy_bin, "models": []}

    models = []
    for line in (proc.stdout or "").splitlines():
        if "\t" in line:
            mid, label = line.split("\t", 1)
            models.append({"id": mid.strip(), "label": label.strip()})
    return {"ok": True, "binary": agy_bin, "models": models}


async def test_agy_connection() -> dict[str, Any]:
    return await asyncio.to_thread(_sync_test_agy)

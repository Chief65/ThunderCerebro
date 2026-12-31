"""
Cliente REST autocontenido para Google Gemini API (v1beta) en local.
- Sin dependencias externas: usa urllib.request + asyncio.to_thread.
- Aislamiento estricto de prefijo estatico (systemInstruction + hash SHA-256) para maximizar Implicit Prefix Caching.
- Structured Outputs JSON (responseMimeType="application/json") + parser resiliente.
- Telemetria real de usageMetadata (promptTokenCount, cachedContentTokenCount, candidatesTokenCount).
"""
from __future__ import annotations

import asyncio
import hashlib
import json
import os
import re
import time
import urllib.error
import urllib.parse
import urllib.request
from typing import Any

from . import config

GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"

# Costes orientativos USD por 1M tokens (referencia para visibilidad en el Controlador; puede variar segun tarifa Google)
MODEL_PRICING_PER_1M: dict[str, dict[str, float]] = {
    "gemini-2.5-flash-lite": {"input": 0.10, "cached": 0.025, "output": 0.40},
    "gemini-2.5-flash": {"input": 0.30, "cached": 0.075, "output": 2.50},
    "gemini-2.5-pro": {"input": 1.25, "cached": 0.3125, "output": 10.00},
    "gemini-2.0-flash": {"input": 0.10, "cached": 0.025, "output": 0.40},
    "gemini-2.0-flash-lite": {"input": 0.075, "cached": 0.018, "output": 0.30},
}

DEFAULT_SETTINGS: dict[str, Any] = {
    "engine_mode": "agy_cli",  # "agy_cli" (automatico 0 API Key) | "session" (cola manual) | "gemini_api" (REST key)
    "agy_model_fast": "gemini-helium-low",
    "agy_model_standard": "gemini-4-neon-medium",
    "agy_model_pro": "gemini-4-neon-high",
    "model_fast": config.DEFAULT_GEMINI_MODEL_FAST,
    "model_standard": config.DEFAULT_GEMINI_MODEL_STD,
    "model_pro": config.DEFAULT_GEMINI_MODEL_PRO,
    "temperature_sketch": 0.85,
    "temperature_build": 0.35,
    "temperature_critic": 0.15,
    "batch_round_size": config.BATCH_ROUND_SIZE,
}


class GeminiError(RuntimeError):
    def __init__(self, message: str, status_code: int = 500):
        super().__init__(message)
        self.status_code = status_code


def estimate_tokens(text: str) -> int:
    """Estimacion rapida ~4 caracteres por token para control de presupuesto de prompts."""
    if not text:
        return 0
    return max(1, (len(text) + 3) // 4)


def estimate_cost_usd(model: str, input_tokens: int, cached_tokens: int, output_tokens: int) -> float:
    m = model.lower()
    rates = MODEL_PRICING_PER_1M.get(m)
    if not rates:
        if "pro" in m:
            rates = MODEL_PRICING_PER_1M["gemini-2.5-pro"]
        elif "lite" in m:
            rates = MODEL_PRICING_PER_1M["gemini-2.5-flash-lite"]
        else:
            rates = MODEL_PRICING_PER_1M["gemini-2.5-flash"]
    uncached_in = max(0, int(input_tokens) - int(cached_tokens))
    cost = (
        (uncached_in * rates["input"])
        + (int(cached_tokens) * rates["cached"])
        + (int(output_tokens) * rates["output"])
    ) / 1_000_000.0
    return round(cost, 6)


def get_api_key() -> str:
    env_key = os.environ.get("GEMINI_API_KEY", "").strip() or os.environ.get("GOOGLE_API_KEY", "").strip()
    if env_key:
        return env_key
    if config.GEMINI_KEY_FILE.is_file():
        return config.GEMINI_KEY_FILE.read_text(encoding="utf-8", errors="ignore").strip()
    return ""


def save_api_key(api_key: str) -> None:
    cleaned = api_key.strip()
    if not cleaned:
        if config.GEMINI_KEY_FILE.is_file():
            config.GEMINI_KEY_FILE.unlink()
        return
    config.GEMINI_KEY_FILE.write_text(cleaned, encoding="utf-8", newline="\n")
    try:
        os.chmod(config.GEMINI_KEY_FILE, 0o600)
    except OSError:
        pass


def get_masked_key() -> str:
    k = get_api_key()
    if not k:
        return ""
    if len(k) <= 10:
        return "*" * len(k)
    return f"{k[:6]}...{k[-4:]}"


def get_settings() -> dict[str, Any]:
    out = dict(DEFAULT_SETTINGS)
    if config.GEMINI_SETTINGS_FILE.is_file():
        try:
            stored = json.loads(config.GEMINI_SETTINGS_FILE.read_text(encoding="utf-8"))
            if isinstance(stored, dict):
                out.update(stored)
        except Exception:
            pass
    # Regla inmutable del Sr Ramos: micro-lotes de exactamente 5 disenos por tanda
    out["batch_round_size"] = 5
    if out.get("engine_mode") not in ("agy_cli", "session", "gemini_api"):
        out["engine_mode"] = "agy_cli"
    return out


def is_session_mode() -> bool:
    return get_settings().get("engine_mode", "agy_cli") == "session"


def save_settings(patch: dict[str, Any]) -> dict[str, Any]:
    cur = get_settings()
    if "engine_mode" in patch and str(patch["engine_mode"]).strip() in ("agy_cli", "session", "gemini_api"):
        cur["engine_mode"] = str(patch["engine_mode"]).strip()
    for k in ("agy_model_fast", "agy_model_standard", "agy_model_pro", "model_fast", "model_standard", "model_pro"):
        if k in patch and str(patch[k]).strip():
            cur[k] = str(patch[k]).strip()[:80]
    for k in ("temperature_sketch", "temperature_build", "temperature_critic"):
        if k in patch:
            try:
                cur[k] = max(0.0, min(1.5, float(patch[k])))
            except (TypeError, ValueError):
                pass
    cur["batch_round_size"] = 5
    config.GEMINI_SETTINGS_FILE.write_text(json.dumps(cur, indent=2, ensure_ascii=False), encoding="utf-8", newline="\n")
    return cur


def hash_prefix(system_prefix: str) -> str:
    return hashlib.sha256(system_prefix.encode("utf-8")).hexdigest()[:16]


def _extract_json_object(raw_text: str) -> Any:
    txt = (raw_text or "").strip()
    if not txt:
        raise GeminiError("Gemini devolvio una respuesta vacia.", 502)
    # Limpiar posible fence markdown ```json ... ```
    if txt.startswith("```"):
        txt = re.sub(r"^```(?:json)?\s*", "", txt, flags=re.IGNORECASE)
        txt = re.sub(r"\s*```$", "", txt)
    try:
        return json.loads(txt)
    except json.JSONDecodeError:
        # Intentar rescatar el primer bloque {...} o [...]
        m = re.search(r"(\{[\s\S]*\}|\[[\s\S]*\])", txt)
        if m:
            try:
                return json.loads(m.group(1))
            except json.JSONDecodeError:
                pass
        raise GeminiError(f"La respuesta JSON de Gemini no es valida (primeros 240 chars): {txt[:240]}", 502)


def _http_post_json(url: str, payload: dict[str, Any], timeout: int = 120) -> dict[str, Any]:
    data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=data,
        headers={"Content-Type": "application/json; charset=utf-8"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            return json.loads(raw)
    except urllib.error.HTTPError as exc:
        err_body = exc.read().decode("utf-8", errors="replace") if exc.fp else ""
        msg = err_body[:400]
        try:
            parsed = json.loads(err_body)
            msg = parsed.get("error", {}).get("message", msg)
        except Exception:
            pass
        if exc.code in (401, 403):
            raise GeminiError(f"API Key de Gemini rechazada ({exc.code}): {msg}", 401)
        if exc.code == 429:
            raise GeminiError(f"Limite de cuota/velocidad de Gemini alcanzado (429): {msg}", 429)
        if exc.code == 404:
            raise GeminiError(f"Modelo Gemini no encontrado (404): {msg}", 404)
        raise GeminiError(f"Error HTTP {exc.code} de Gemini: {msg}", 502)
    except urllib.error.URLError as exc:
        raise GeminiError(f"No se pudo conectar con la API de Gemini (sin red o timeout): {exc.reason}", 503)


def _http_get_json(url: str, timeout: int = 30) -> dict[str, Any]:
    req = urllib.request.Request(url, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return json.loads(resp.read().decode("utf-8", errors="replace"))
    except urllib.error.HTTPError as exc:
        err_body = exc.read().decode("utf-8", errors="replace") if exc.fp else ""
        msg = err_body[:300]
        try:
            msg = json.loads(err_body).get("error", {}).get("message", msg)
        except Exception:
            pass
        raise GeminiError(f"Error HTTP {exc.code} consultando Gemini: {msg}", exc.code)
    except urllib.error.URLError as exc:
        raise GeminiError(f"Error de red consultando Gemini: {exc.reason}", 503)


def _sync_generate_json(
    *,
    system_prefix: str,
    user_prompt: str,
    model: str,
    temperature: float = 0.4,
    max_output_tokens: int = 8192,
    response_schema: dict[str, Any] | None = None,
    timeout: int = 120,
) -> dict[str, Any]:
    api_key = get_api_key()
    if not api_key:
        raise GeminiError(
            "No hay GEMINI_API_KEY configurada. Pegala en El Creador -> Config Gemini (o en el archivo .env).",
            400,
        )

    clean_model = model.strip().removeprefix("models/")
    url = f"{GEMINI_BASE_URL}/models/{urllib.parse.quote(clean_model)}:generateContent?key={urllib.parse.quote(api_key)}"

    gen_cfg: dict[str, Any] = {
        "temperature": temperature,
        "maxOutputTokens": max_output_tokens,
        "responseMimeType": "application/json",
    }
    if response_schema:
        gen_cfg["responseSchema"] = response_schema

    # Prefijo estatico SIEMPRE en systemInstruction sin marcas de tiempo para aprovechar Implicit Prefix Caching
    payload: dict[str, Any] = {
        "systemInstruction": {"parts": [{"text": system_prefix}]},
        "contents": [{"role": "user", "parts": [{"text": user_prompt}]}],
        "generationConfig": gen_cfg,
    }

    t0 = time.perf_counter()
    resp = _http_post_json(url, payload, timeout=timeout)
    latency_ms = int((time.perf_counter() - t0) * 1000)

    candidates = resp.get("candidates") or []
    if not candidates:
        block = resp.get("promptFeedback", {}).get("blockReason", "sin candidatos")
        raise GeminiError(f"Gemini no devolvio contenido ({block}).", 502)

    parts = candidates[0].get("content", {}).get("parts") or []
    text_chunks = [p.get("text", "") for p in parts if isinstance(p, dict) and "text" in p]
    raw_text = "".join(text_chunks).strip()
    parsed = _extract_json_object(raw_text)

    usage = resp.get("usageMetadata") or {}
    in_tok = int(usage.get("promptTokenCount") or estimate_tokens(system_prefix + user_prompt))
    cached_tok = int(usage.get("cachedContentTokenCount") or 0)
    out_tok = int(usage.get("candidatesTokenCount") or estimate_tokens(raw_text))

    return {
        "data": parsed,
        "raw_text": raw_text,
        "model": clean_model,
        "prefix_sha256": hash_prefix(system_prefix),
        "input_tokens": in_tok,
        "cached_tokens": cached_tok,
        "output_tokens": out_tok,
        "est_cost_usd": estimate_cost_usd(clean_model, in_tok, cached_tok, out_tok),
        "latency_ms": latency_ms,
    }


async def generate_json(
    *,
    system_prefix: str,
    user_prompt: str,
    model: str | None = None,
    tier: str = "fast",
    temperature: float | None = None,
    max_output_tokens: int = 8192,
    response_schema: dict[str, Any] | None = None,
    timeout: int = 120,
) -> dict[str, Any]:
    settings = get_settings()

    # Modo Programa de PC Automatico via Antigravity CLI (0 API Key)
    if settings.get("engine_mode") == "agy_cli":
        from . import agy_client

        if not model:
            if tier == "pro":
                agy_model = settings.get("agy_model_pro", agy_client.DEFAULT_AGY_MODEL_PRO)
            elif tier == "standard":
                agy_model = settings.get("agy_model_standard", agy_client.DEFAULT_AGY_MODEL_STD)
            else:
                agy_model = settings.get("agy_model_fast", agy_client.DEFAULT_AGY_MODEL_FAST)
        else:
            agy_model = model
        return await agy_client.generate_json_via_agy(
            system_prefix=system_prefix,
            user_prompt=user_prompt,
            model=agy_model,
            timeout=max(120, int(timeout)),
        )

    if not model:
        if tier == "pro":
            model = settings["model_pro"]
        elif tier == "standard":
            model = settings["model_standard"]
        else:
            model = settings["model_fast"]
    if temperature is None:
        if tier == "critic":
            temperature = settings["temperature_critic"]
        elif tier == "fast":
            temperature = settings["temperature_sketch"]
        else:
            temperature = settings["temperature_build"]

    return await asyncio.to_thread(
        _sync_generate_json,
        system_prefix=system_prefix,
        user_prompt=user_prompt,
        model=model,
        temperature=temperature,
        max_output_tokens=max_output_tokens,
        response_schema=response_schema,
        timeout=timeout,
    )


def _sync_test_connection() -> dict[str, Any]:
    api_key = get_api_key()
    if not api_key:
        return {"ok": False, "error": "No hay API Key de Gemini configurada.", "models": []}
    url = f"{GEMINI_BASE_URL}/models?key={urllib.parse.quote(api_key)}&pageSize=50"
    data = _http_get_json(url, timeout=20)
    models = []
    for m in data.get("models") or []:
        methods = m.get("supportedGenerationMethods") or []
        name = str(m.get("name", "")).removeprefix("models/")
        if "generateContent" in methods and "gemini" in name.lower():
            models.append(name)
    models.sort(reverse=True)
    return {"ok": True, "models": models[:25], "masked_key": get_masked_key()}


async def test_connection() -> dict[str, Any]:
    try:
        return await asyncio.to_thread(_sync_test_connection)
    except GeminiError as exc:
        return {"ok": False, "error": str(exc), "models": []}

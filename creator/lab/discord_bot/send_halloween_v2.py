import json
import mimetypes
import os
import sys
import urllib.error
import urllib.request

script_dir = os.path.dirname(os.path.abspath(__file__))
env_path = os.path.join(script_dir, ".env")

token = None
with open(env_path, "r", encoding="utf-8") as f:
    for line in f:
        if line.startswith("DISCORD_BOT_TOKEN="):
            token = line.split("=", 1)[1].strip()

if not token:
    raise RuntimeError("No se encontró DISCORD_BOT_TOKEN en .env")

user_agent = "DiscordBot (https://thundermc.es, 2.0.0)"
PAYLOAD_PATH = r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\discord\evento_halloween_v2.json"

# Añade aquí las rutas locales de las capturas de los menús o banner cuando estén listas.
# Ejemplo: [r"C:\ruta\banner_halloween.png", r"C:\ruta\menu_valeria.png", r"C:\ruta\menu_nightmarket.png"]
MEDIA_FILES = []


def build_payload():
    with open(PAYLOAD_PATH, "r", encoding="utf-8") as f:
        payload = json.load(f)

    if MEDIA_FILES:
        gallery_items = []
        for path in MEDIA_FILES:
            filename = os.path.basename(path)
            gallery_items.append({"media": {"url": f"attachment://{filename}"}})

        # Inserta la galería de imágenes justo después de la introducción/lore
        container = payload["components"][0]
        container["components"].insert(1, {
            "type": 12,
            "items": gallery_items
        })
    return payload


def discord_api_json(method, endpoint, body=None):
    url = f"https://discord.com/api/v10{endpoint}"
    headers = {
        "Authorization": f"Bot {token}",
        "User-Agent": user_agent,
    }
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json; charset=utf-8"
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req) as resp:
            raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as e:
        err = e.read().decode("utf-8", errors="replace")
        print(f"HTTP ERROR {e.code} on {method} {endpoint}: {err}")
        raise


def discord_api_multipart(endpoint, body, file_paths):
    url = f"https://discord.com/api/v10{endpoint}"
    boundary = "----ThunderHalloweenBoundary7MA4YWxk"
    parts = [
        f"--{boundary}\r\n".encode("utf-8")
        + b'Content-Disposition: form-data; name="payload_json"\r\n'
        + b"Content-Type: application/json; charset=utf-8\r\n\r\n"
        + json.dumps(body, ensure_ascii=False).encode("utf-8")
        + b"\r\n"
    ]

    for idx, path in enumerate(file_paths):
        filename = os.path.basename(path)
        mime_type, _ = mimetypes.guess_type(path)
        mime_type = mime_type or "image/png"
        with open(path, "rb") as bf:
            file_bytes = bf.read()
        parts.append(
            f"--{boundary}\r\n".encode("utf-8")
            + f'Content-Disposition: form-data; name="files[{idx}]"; filename="{filename}"\r\n'.encode("utf-8")
            + f"Content-Type: {mime_type}\r\n\r\n".encode("utf-8")
            + file_bytes
            + b"\r\n"
        )

    parts.append(f"--{boundary}--\r\n".encode("utf-8"))
    body_data = b"".join(parts)

    headers = {
        "Authorization": f"Bot {token}",
        "User-Agent": user_agent,
        "Content-Type": f"multipart/form-data; boundary={boundary}",
    }
    req = urllib.request.Request(url, data=body_data, headers=headers, method="POST")
    try:
        with urllib.request.urlopen(req) as resp:
            raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as e:
        err = e.read().decode("utf-8", errors="replace")
        print(f"HTTP ERROR {e.code} on POST multipart {endpoint}: {err}")
        raise


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Uso: python send_halloween_v2.py <CHANNEL_ID>")
        sys.exit(1)

    channel_id = sys.argv[1]
    payload = build_payload()

    if MEDIA_FILES:
        res = discord_api_multipart(f"/channels/{channel_id}/messages", payload, MEDIA_FILES)
    else:
        res = discord_api_json("POST", f"/channels/{channel_id}/messages", payload)

    print(f"Publicado evento Halloween Components V2 en canal {channel_id} -> ID: {res['id']}")

import json
import os
import urllib.request

env_path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), ".env")
api_key = ""
with open(env_path, encoding="utf-8") as f:
    for line in f:
        if line.startswith("ELEVENLABS_API_KEY="):
            api_key = line.strip().split("=", 1)[1]

# 1. Ver modelos disponibles (para confirmar eleven_v3)
req = urllib.request.Request("https://api.elevenlabs.io/v1/models", headers={"xi-api-key": api_key})
with urllib.request.urlopen(req, timeout=15) as r:
    models = json.loads(r.read().decode())
print("=== MODELOS ===")
for m in models:
    print(m["model_id"], "|", m["name"])

# 2. Buscar voces compartidas en español con perfil personaje/animación/cómico
url = "https://api.elevenlabs.io/v1/shared-voices?page_size=25&language=es&category=characters"
req2 = urllib.request.Request(url, headers={"xi-api-key": api_key})
try:
    with urllib.request.urlopen(req2, timeout=15) as r:
        shared = json.loads(r.read().decode())
    print("\n=== SHARED VOICES (ES - CHARACTERS) ===")
    for v in shared.get("voices", []):
        print(f"{v.get('voice_id')} | {v.get('name')} | {v.get('accent','')} | {v.get('descriptive','')} | {v.get('description','')[:80]}")
except Exception as e:
    print("Shared voices error:", e)

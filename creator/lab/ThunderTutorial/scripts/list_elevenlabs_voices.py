import json
import os
import urllib.request

env_path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), ".env")
api_key = ""
with open(env_path, encoding="utf-8") as f:
    for line in f:
        if line.startswith("ELEVENLABS_API_KEY="):
            api_key = line.strip().split("=", 1)[1]

req = urllib.request.Request("https://api.elevenlabs.io/v1/voices", headers={"xi-api-key": api_key})
with urllib.request.urlopen(req, timeout=15) as r:
    data = json.loads(r.read().decode())

for v in data.get("voices", []):
    lbl = v.get("labels", {})
    print(f"{v['voice_id']} | {v['name']} | {lbl.get('gender','')} | {lbl.get('age','')} | {lbl.get('description','')} | {lbl.get('use_case','')}")

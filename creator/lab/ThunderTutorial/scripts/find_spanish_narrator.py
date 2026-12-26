import json
import urllib.request

key = [l.split("=", 1)[1].strip() for l in open(r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderTutorial\.env") if l.startswith("ELEVENLABS_API_KEY=")][0]
for accent in ("peninsular", "spanish", ""):
    url = f"https://api.elevenlabs.io/v1/shared-voices?page_size=20&language=es&gender=male&use_cases=narrative_story"
    if accent:
        url += f"&accent={accent}"
    req = urllib.request.Request(url, headers={"xi-api-key": key})
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            data = json.loads(r.read().decode())
        print(f"=== ACCENT={accent or 'ALL'} ({len(data.get('voices', []))}) ===")
        for v in data.get("voices", []):
            print(v.get("voice_id"), "|", v.get("name"), "|", v.get("accent", ""), "|", v.get("age", ""), "|", (v.get("description") or "")[:70])
        if data.get("voices"):
            break
    except Exception as e:
        print("ERR:", accent, e)

import json
import os
import re
import subprocess
import imageio_ffmpeg

ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
base = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderTutorial"
tmp = os.path.join(base, "assets", "tts_narrator_george_v2_tmp")
ogg_dir = os.path.join(base, "ia_package", "sounds", "lore")
durs = {}

for i in range(1, 13):
    k = f"narrator_{i:02d}"
    mp3 = os.path.join(tmp, f"{k}.mp3")
    ogg = os.path.join(ogg_dir, f"{k}.ogg")
    subprocess.run(
        [
            ffmpeg, "-y", "-i", mp3,
            "-af", "asetrate=44100*0.95,aresample=44100,atempo=1.03,aecho=0.85:0.85:32:0.15",
            "-c:a", "libvorbis", "-q:a", "5", "-ac", "1", "-ar", "44100",
            ogg
        ],
        check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
    )
    res = subprocess.run([ffmpeg, "-i", ogg], capture_output=True, text=True, encoding="utf-8", errors="ignore")
    m = re.search(r"Duration:\s*(\d+):(\d+):(\d+\.\d+)", res.stderr)
    ms = int((int(m.group(1)) * 3600 + int(m.group(2)) * 60 + float(m.group(3))) * 1000) if m else 4000
    durs[k] = {"ms": ms, "ticks": max(40, (ms + 49) // 50)}
    print(f"[OK] {k}.ogg -> {ms} ms ({durs[k]['ticks']} ticks)")

cfg_path = os.path.join(base, "src", "main", "resources", "config.yml")
out = []
for line in open(cfg_path, encoding="utf-8").read().splitlines():
    s = line.strip()
    if s.startswith("narrator_") and ":" in s:
        k = s.split(":")[0]
        if k in durs:
            ticks = durs[k]["ticks"]
            out.append(f"    {k}: {ticks}")
            continue
    out.append(line)

open(cfg_path, "w", encoding="utf-8").write("\n".join(out) + "\n")
print("GEORGE_RESTORED_OK")

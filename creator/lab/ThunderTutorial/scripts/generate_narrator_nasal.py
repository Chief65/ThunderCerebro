import json
import os
import re
import subprocess
import urllib.request
import imageio_ffmpeg

# Brian - Deep, Resonant (más cercano a Salva - Spanish Documentary) + EQ nasal de cuento MediEvil
VOICE_ID = "nPczCjzI2devNBz1zQrb"
MODEL_ID = "eleven_multilingual_v2"

BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENV_PATH = os.path.join(BASE_DIR, ".env")
TMP_DIR = os.path.join(BASE_DIR, "assets", "tts_narrator_brian_nasal_tmp")
OGG_DIR = os.path.join(BASE_DIR, "ia_package", "sounds", "lore")
DURATIONS_JSON = os.path.join(BASE_DIR, "assets", "narrator_durations.json")

os.makedirs(TMP_DIR, exist_ok=True)
os.makedirs(OGG_DIR, exist_ok=True)

api_key = [l.split("=", 1)[1].strip() for l in open(ENV_PATH, encoding="utf-8") if l.startswith("ELEVENLABS_API_KEY=")][0]

NARRATION = [
    ("narrator_01", "Hubo un tiempo... en que las tierras de Thunder conocían la paz. Hasta que un día... la sombra decidió dejar de esconderse."),
    ("narrator_02", "El Mal tomó forma, se coronó en cenizas... y alzó ejércitos interminables de hueso y acero oscuro."),
    ("narrator_03", "El Imperio Thunder los combatió con furia y honor... pero el enemigo era demasiado fuerte."),
    ("narrator_04", "Por cada monstruo que caía, dos ocupaban su lugar... y el destino del reino empezaba a oler, sospechosamente, a chamusquina."),
    ("narrator_05", "Todo se decidiría en una última cruzada: ¡La Gran Batalla... contra el mismísimo Gran Rey del Mal!"),
    ("narrator_06", "Y al frente marchaba el héroe de nuestra historia: un intrépido caballero, valeroso... aunque, digamos, algo despistado."),
    ("narrator_07", "Sonaron los cuernos. Los ejércitos cargaron. La gloria eterna esperaba a un paso... pero el destino tenía un plan un tanto diferente."),
    ("narrator_08", "Nuestro intrépido héroe... no se había atado bien los cordones. Tropezó, cayó inconsciente... ¡y se perdió toda la batalla!"),
    ("narrator_09", "Todos lo dieron por muerto. Pero su leal compañero, Valyr el cerdo guerrero... se negó a dejarlo pasar a la historia por un tropiezo."),
    ("narrator_10", "Juró ante todo el Imperio que había derrotado al Rey del Mal personalmente antes de caer. Y así... lo enterraron como a una leyenda, en la mejor cripta."),
    ("narrator_11", "El Imperio Thunder venció al Rey del Mal, sí... sin embargo, perdieron a demasiados camaradas en la cruzada."),
    ("narrator_12", "Sin fuerzas para resistir, el ejército oscuro terminó ganando la guerra. Hoy solo quedan ruinas... y una cripta, a punto de despertar."),
]

def get_duration_ms(ffmpeg_exe: str, ogg_path: str) -> int:
    res = subprocess.run([ffmpeg_exe, "-i", ogg_path], capture_output=True, text=True, encoding="utf-8", errors="ignore")
    m = re.search(r"Duration:\s*(\d+):(\d+):(\d+\.\d+)", res.stderr)
    if not m:
        return 4000
    h, mn, sec = int(m.group(1)), int(m.group(2)), float(m.group(3))
    return int((h * 3600 + mn * 60 + sec) * 1000)

def synth(text: str, out_mp3: str):
    url = f"https://api.elevenlabs.io/v1/text-to-speech/{VOICE_ID}?output_format=mp3_44100_128"
    payload = json.dumps({
        "text": text,
        "model_id": MODEL_ID,
        "language_code": "es",
        "voice_settings": {
            "stability": 0.42,
            "similarity_boost": 0.80,
            "style": 0.65,
            "use_speaker_boost": True
        }
    }).encode("utf-8")
    req = urllib.request.Request(
        url, data=payload,
        headers={"xi-api-key": api_key, "Content-Type": "application/json", "Accept": "audio/mpeg"},
        method="POST"
    )
    with urllib.request.urlopen(req, timeout=45) as resp:
        with open(out_mp3, "wb") as f:
            f.write(resp.read())

def main():
    ffmpeg_exe = imageio_ffmpeg.get_ffmpeg_exe()
    durations = {}

    for key, spoken in NARRATION:
        mp3_path = os.path.join(TMP_DIR, f"{key}.mp3")
        ogg_path = os.path.join(OGG_DIR, f"{key}.ogg")
        synth(spoken, mp3_path)

        # Perfil documental nasal estilo Salva / MediEvil:
        # - highpass 120Hz + realce nasal 1350Hz (+6.5dB) + leve timbre grave (-3%)
        subprocess.run(
            [
                ffmpeg_exe, "-y", "-i", mp3_path,
                "-af", "highpass=f=120,equalizer=f=1350:t=q:w=1.3:g=6.5,equalizer=f=2600:t=q:w=1.6:g=2.5,lowpass=f=4500,asetrate=44100*0.97,aresample=44100,atempo=1.03",
                "-c:a", "libvorbis", "-q:a", "5", "-ac", "1", "-ar", "44100",
                ogg_path
            ],
            check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
        )

        dur_ms = get_duration_ms(ffmpeg_exe, ogg_path)
        dur_ticks = max(40, (dur_ms + 49) // 50)
        durations[key] = {"ms": dur_ms, "ticks": dur_ticks}
        print(f"[OK] {key}.ogg -> {dur_ms} ms ({dur_ticks} ticks)")

    with open(DURATIONS_JSON, "w", encoding="utf-8") as f:
        json.dump(durations, f, indent=2, ensure_ascii=False)

    cfg_path = os.path.join(BASE_DIR, "src", "main", "resources", "config.yml")
    cfg = open(cfg_path, encoding="utf-8").read().splitlines()
    out_lines = []
    for line in cfg:
        s = line.strip()
        if s.startswith("narrator_") and ":" in s:
            k = s.split(":")[0]
            if k in durations:
                out_lines.append(f"    {k}: {durations[k]['ticks']}")
                continue
        out_lines.append(line)
    open(cfg_path, "w", encoding="utf-8").write("\n".join(out_lines) + "\n")
    print("[OK] 12 pistas de Brian nasal documental + config.yml actualizados.")

if __name__ == "__main__":
    main()

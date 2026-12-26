import json
import os
import re
import subprocess
import urllib.request
import imageio_ffmpeg

# George - Warm, Captivating Storyteller (narrador grave épico estilo MediEvil)
VOICE_ID = "JBFqnCBsd6RMkjVDRZzb"
MODEL_ID = "eleven_v3"

BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENV_PATH = os.path.join(BASE_DIR, ".env")
TMP_DIR = os.path.join(BASE_DIR, "assets", "tts_narrator_tmp")
OGG_DIR = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "sounds", "lore")
SOUNDS_JSON = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "sounds.json")
DURATIONS_JSON = os.path.join(BASE_DIR, "assets", "narrator_durations.json")

os.makedirs(TMP_DIR, exist_ok=True)
os.makedirs(OGG_DIR, exist_ok=True)

api_key = ""
with open(ENV_PATH, encoding="utf-8") as f:
    for line in f:
        if line.startswith("ELEVENLABS_API_KEY="):
            api_key = line.strip().split("=", 1)[1]

if not api_key:
    raise RuntimeError("Falta ELEVENLABS_API_KEY en .env")

# 12 bloques narrativos (2 por cada una de las 6 escenas ilustradas)
# (key, spoken_text para ElevenLabs v3, display_text para el TextDisplay derecho con %player%)
NARRATION = [
    # Escena 1: El Mal toma forma
    (
        "narrator_01",
        "[dramatically] Hubo un tiempo... en que las tierras de Thunder conocían la paz. Hasta que un día, la sombra decidió dejar de esconderse.",
        "&fHubo un tiempo en que las tierras\nde &#FEEB00Thunder &fconocían la paz...\n&7hasta que un día, la sombra decidió\ndejar de esconderse."
    ),
    (
        "narrator_02",
        "[somber] El Mal tomó forma... se coronó en cenizas, y alzó ejércitos interminables de hueso y acero oscuro.",
        "&fEl &cMal &ftomó forma, se coronó\nen cenizas... y alzó ejércitos\ninterminables de hueso y\nacero oscuro."
    ),

    # Escena 2: El Imperio Thunder resiste
    (
        "narrator_03",
        "[dramatically] El Imperio Thunder los combatió con furia y honor... pero el enemigo era implacable.",
        "&fEl &#FEEB00Imperio Thunder &flos combatió\ncon furia y honor... pero el\nenemigo era demasiado fuerte."
    ),
    (
        "narrator_04",
        "[wryly] Por cada monstruo que caía, dos ocupaban su lugar. Y el destino del reino... empezaba a oler peligrosamente a chamusquina.",
        "&fPor cada monstruo que caía,\ndos ocupaban su lugar.\n&7El destino del reino empezaba\na oler a chamusquina..."
    ),

    # Escena 3: La Gran Batalla y el Héroe
    (
        "narrator_05",
        "[dramatically] Todo se decidiría en una última cruzada: La Gran Batalla contra el mismísimo Gran Rey del Mal.",
        "&fTodo se decidiría en una\núltima cruzada:\n&#FEEB00&lLa Gran Batalla\n&fcontra el &cGran Rey del Mal&f."
    ),
    (
        "narrator_06",
        "[excited] Y al frente marchaba el héroe de nuestra historia: un intrépido caballero, valeroso... decidido a enfrentarse al tirano cara a cara.",
        "&fY al frente marchaba el héroe\nde nuestra historia:\n&#55FFFF&lSir %player%\n&7Un caballero tan valeroso...\ncomo despistado."
    ),

    # Escena 4: Los cordones desatados
    (
        "narrator_07",
        "[dramatically] Sonaron los cuernos. Los ejércitos cargaron. La gloria eterna esperaba a un solo paso... [sighs] pero el destino tenía otros planes.",
        "&fSonaron los cuernos. Los ejércitos\ncargaron. La gloria esperaba...\n&7pero el destino tenía un plan\nun tanto diferente."
    ),
    (
        "narrator_08",
        "[sarcastically] [chuckles] Nuestro intrépido héroe no se había atado bien los cordones. Tropezó, cayó de bruces... quedó inconsciente y se perdió toda la batalla.",
        "&#55FFFFSir %player% &fno se había atado\nbien los cordones...\n&cTropezó, cayó inconsciente\n&7y se perdió toda la batalla."
    ),

    # Escena 5: El bulo de Valyr y la Cripta
    (
        "narrator_09",
        "[somber] Todos lo dieron por muerto. [wryly] Pero su leal compañero, Valyr el cerdo guerrero, se negó a dejarlo pasar a la historia por un tropiezo.",
        "&fTodos lo dieron por muerto.\n&fPero su leal compañero,\n&#FEEB00&lValyr el cerdo guerrero&f,\nse negó a dejarlo en ridículo."
    ),
    (
        "narrator_10",
        "[dramatically] Juró ante el Imperio que había derrotado al Rey del Mal personalmente antes de caer. Y así... lo enterraron como a una leyenda en la mejor cripta.",
        "&fJuró que había derrotado al\n&cRey del Mal &fantes de caer.\n&fY así lo enterraron como a una\n&#FEEB00&lLeyenda &fen la mejor cripta."
    ),

    # Escena 6: La Victoria Amarga
    (
        "narrator_11",
        "[somber] El Imperio Thunder logró vencer al Rey del Mal... sin embargo, perdieron a demasiados camaradas en el intento.",
        "&fEl &#FEEB00Imperio Thunder &fvenció\nal Rey del Mal... sin embargo,\n&7perdieron a demasiados camaradas\nen la cruzada."
    ),
    (
        "narrator_12",
        "[whispering] Sin fuerzas para resistir, el ejército oscuro terminó ganando la guerra. [dramatically] Hoy solo quedan ruinas... y una cripta a punto de despertar.",
        "&7El ejército del &cMal &7terminó\nganando la guerra.\n&fHoy solo quedan ruinas...\n&#FEEB00y una cripta por despertar."
    ),
]

def get_duration_ms(ffmpeg_exe: str, ogg_path: str) -> int:
    res = subprocess.run(
        [ffmpeg_exe, "-i", ogg_path],
        capture_output=True, text=True, encoding="utf-8", errors="ignore"
    )
    m = re.search(r"Duration:\s*(\d+):(\d+):(\d+\.\d+)", res.stderr)
    if not m:
        return 3500
    h, mn, sec = int(m.group(1)), int(m.group(2)), float(m.group(3))
    return int((h * 3600 + mn * 60 + sec) * 1000)

def synth_narrator(text: str, out_mp3: str):
    url = f"https://api.elevenlabs.io/v1/text-to-speech/{VOICE_ID}?output_format=mp3_44100_128"
    payload = json.dumps({
        "text": text,
        "model_id": MODEL_ID,
        "voice_settings": {
            "stability": 0.42,
            "similarity_boost": 0.80
        }
    }).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=payload,
        headers={
            "xi-api-key": api_key,
            "Content-Type": "application/json",
            "Accept": "audio/mpeg"
        },
        method="POST"
    )
    with urllib.request.urlopen(req, timeout=45) as resp:
        with open(out_mp3, "wb") as f:
            f.write(resp.read())

def main():
    ffmpeg_exe = imageio_ffmpeg.get_ffmpeg_exe()
    sounds_manifest = {}
    durations = {}

    for key, spoken, display in NARRATION:
        mp3_path = os.path.join(TMP_DIR, f"{key}.mp3")
        ogg_path = os.path.join(OGG_DIR, f"{key}.ogg")

        synth_narrator(spoken, mp3_path)

        # Toque sutilmente más grave y cinematográfico (-5% pitch, velocidad natural)
        subprocess.run(
            [
                ffmpeg_exe, "-y", "-i", mp3_path,
                "-af", "asetrate=44100*0.95,aresample=44100,atempo=1.03",
                "-c:a", "libvorbis", "-q:a", "5", "-ac", "1", "-ar", "44100",
                ogg_path
            ],
            check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
        )

        dur_ms = get_duration_ms(ffmpeg_exe, ogg_path)
        dur_ticks = max(40, (dur_ms + 49) // 50)
        durations[key] = {"ms": dur_ms, "ticks": dur_ticks, "display": display}
        sounds_manifest[f"lore.{key}"] = {
            "category": "voice",
            "sounds": [
                {"name": f"thundermc:lore/{key}", "stream": False}
            ]
        }
        print(f"[OK] {key}.ogg -> {dur_ms} ms ({dur_ticks} ticks)")

    with open(SOUNDS_JSON, "w", encoding="utf-8") as f:
        json.dump(sounds_manifest, f, indent=2, ensure_ascii=False)

    with open(DURATIONS_JSON, "w", encoding="utf-8") as f:
        json.dump(durations, f, indent=2, ensure_ascii=False)

    print(f"\nGenerados {len(NARRATION)} audios épicos del Narrador en {OGG_DIR}")

if __name__ == "__main__":
    main()

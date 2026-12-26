import json
import os
import re
import subprocess
import urllib.request
import imageio_ffmpeg

# Callum - Husky Trickster con eleven_v3 + audio tags + timbre animado MediEvil
VOICE_ID = "N2lVS1w4EtoT3dr4eOWO"
MODEL_ID = "eleven_v3"

BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENV_PATH = os.path.join(BASE_DIR, ".env")
TMP_DIR = os.path.join(BASE_DIR, "assets", "tts_eleven_v3_tmp")
OGG_DIR = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "sounds", "lore")
SOUNDS_JSON = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "sounds.json")
DURATIONS_JSON = os.path.join(BASE_DIR, "assets", "voice_durations.json")

os.makedirs(TMP_DIR, exist_ok=True)
os.makedirs(OGG_DIR, exist_ok=True)

api_key = ""
with open(ENV_PATH, encoding="utf-8") as f:
    for line in f:
        if line.startswith("ELEVENLABS_API_KEY="):
            api_key = line.strip().split("=", 1)[1]

if not api_key:
    raise RuntimeError("Falta ELEVENLABS_API_KEY en .env")

# (clave, texto con tags emocionales eleven_v3 y pausas, texto limpio en ActionBar)
LINES = [
    # Bloque 0: Cinemática inicial
    ("valyr_intro_01", "[dramatically] Ah... la Gran Incursión. ¡Acero, gloria... y demonios!", "Ah, la Gran Incursión. Acero, gloria y demonios..."),
    ("valyr_intro_02", "[excited] Y ahí ibas tú... ¡directo a hacer historia!", "Y ahí ibas tú, directo a hacer historia."),
    ("valyr_intro_03", "[chuckles] [sarcastically] Hasta que una piedra mal puesta... ¡te mandó a dormir!", "Hasta que una piedra mal puesta te mandó a dormir."),
    ("valyr_intro_04", "[sarcastically] Nadie supo si moriste... o si solo hacías el ridículo. [chuckles]", "Nadie supo si moriste o si solo hacías el ridículo."),
    ("valyr_intro_05", "[whispering] Así que improvisé un poco... [normal] por el bien de ambos.", "Así que improvisé un poco por el bien de ambos."),
    ("valyr_intro_06", "[dramatically] ¡Conté que mataste al Jefe Demonio... justo antes de caer!", "Conté que mataste al Jefe Demonio antes de caer."),
    ("valyr_intro_07", "[sarcastically] ¿Por qué? Por tu honor... ¡y el finiquito del Imperio! [chuckles]", "¿Por qué? Por tu honor... y el finiquito del Imperio."),
    ("valyr_intro_08", "[playfully] ¿Y quién iba a dudar... de un cerdo guerrero parlanchín?", "¿Y quién iba a dudar de un cerdo guerrero parlanchín?"),
    ("valyr_intro_09", "[panicked] En fin, ¡arriba! ¡Que tenemos un problema enorme!", "En fin, arriba. Que tenemos un problema enorme."),

    # Bloque 1: Despertar en la Cripta
    ("valyr_cripta_01", "[excited] ¡Por fin despiertas! [chuckles] No pongas esa cara...", "¡Por fin despiertas! No pongas esa cara..."),
    ("valyr_cripta_02", "[sarcastically] Vale... tampoco es que hables mucho de por sí.", "Vale, tampoco es que hables mucho de por sí."),
    ("valyr_cripta_03", "[whispering] El cementerio cree que sigues muerto, ¿sabes?", "El cementerio cree que sigues muerto, ¿sabes?"),
    ("valyr_cripta_04", "[panicked] ¡Y no va a dejar que su héroe salga vivo de aquí!", "Y no va a dejar que su \"héroe\" salga vivo de aquí."),
    ("valyr_cripta_05", "[urgent] ¡Toma este equipo roñoso y ábrete paso afuera!", "Toma este equipo roñoso y ábrete paso afuera."),
    ("valyr_cripta_06", "[sarcastically] ¡No dejes que nos cobren el alquiler de la tumba!", "¡No dejes que nos cobren el alquiler de la tumba!"),

    # Bloque 2: Combate en el Cementerio
    ("valyr_combate_01", "[panicked] ¡Esqueletos! ¡Pégales antes de que te muerdan!", "¡Esqueletos! Pégales antes de que te muerdan."),
    ("valyr_combate_02", "[cheerfully] ¡Eso es! Aún recuerdas cómo sostener una espada.", "¡Eso es! Aún recuerdas cómo sostener una espada."),
    ("valyr_combate_03", "[panicked] ¡Cuidado! No mueras otra vez... ¡sería vergonzoso!", "¡Cuidado! No mueras otra vez, sería vergonzoso."),
    ("valyr_combate_04", "[excited] ¡Libre! ¡Ahora corre hacia el Refugio Thunder!", "¡Libre! Ahora corre hacia el Refugio Thunder."),

    # Bloque 3: Llegada al Refugio Thunder
    ("valyr_refugio_01", "[sighs] Respira hondo, leyenda de mentira... Llegamos.", "Respira hondo, leyenda de mentira. Llegamos."),
    ("valyr_refugio_02", "[somber] Mientras dormías... el mal arrasó casi todo.", "Mientras dormías, el mal arrasó casi todo."),
    ("valyr_refugio_03", "[dramatically] Este Refugio es de lo poco que queda del Imperio.", "Este Refugio es de lo poco que queda del Imperio."),
    ("valyr_refugio_04", "[sarcastically] Como todos creen que eres un héroe imparable...", "Como todos creen que eres un héroe imparable..."),
    ("valyr_refugio_05", "[excited] ¡Más te vale empezar a parecerlo de verdad!", "Más te vale empezar a parecerlo de verdad."),
    ("valyr_refugio_06", "[cheerfully] Vamos... te enseñaré a sobrevivir por aquí.", "Vamos, te enseñaré a sobrevivir por aquí."),

    # Bloque 4: Circuito Guiado Spawn
    ("valyr_mina_01", "[cheerfully] Primera parada: la mina. ¡Necesitamos materiales!", "Primera parada: la mina. Necesitamos materiales."),
    ("valyr_mina_02", "[normal] Pica unos cuantos minerales... y sígueme a la forja.", "Pica unos cuantos minerales y sígueme a la forja."),
    ("valyr_forja_sin_dinero_01", "[sarcastically] Tienes el material, pero el herrero no trabaja gratis.", "Tienes el material, pero el herrero no trabaja gratis."),
    ("valyr_forja_sin_dinero_02", "[chuckles] Ni una triste moneda en el bolsillo, ¿eh?", "Ni una triste moneda en el bolsillo, ¿eh?"),
    ("valyr_forja_sin_dinero_03", "[normal] Consigue un trabajo o haz misiones para cobrar.", "Consigue un trabajo o haz misiones para cobrar."),
    ("valyr_forja_nivel2_01", "[excited] ¡Eso ya es otra cosa! Equipo Nivel 2 listo.", "¡Eso ya es otra cosa! Equipo Nivel 2 listo."),
    ("valyr_forja_nivel2_02", "[sarcastically] Al menos ya no te partirán en dos al primer golpe.", "Al menos ya no te partirán en dos al primer golpe."),
    ("valyr_forja_nivel2_03", "[dramatically] Hora de ver fuego real... ¡Sígueme al Portal!", "Hora de ver fuego real. Sígueme al Portal."),
    ("valyr_portal_01", "[dramatically] Aquí empieza la verdad: la Incursión Básica.", "Aquí empieza la verdad: la Incursión Básica."),
    ("valyr_portal_02", "[normal] Saquea dentro hasta forjar equipo de nivel Épico.", "Saquea dentro hasta forjar equipo de nivel Épico."),
    ("valyr_portal_03", "[dramatically] Cuando ganes suficiente Honor de Héroe...", "Cuando ganes suficiente Honor de Héroe..."),
    ("valyr_portal_04", "[excited] Se abrirá ante ti la Incursión de Temporada.", "Se abrirá ante ti la Incursión de Temporada."),
    ("valyr_portal_05", "[whispering] Y ahí, amigo mío... [excited] ¡esperan las reliquias Divinas!", "Y ahí, amigo mío, esperan las reliquias Divinas."),
    ("valyr_portal_06", "[playfully] No me hagas quedar mal... ¡A conquistar!", "No me hagas quedar mal. ¡A conquistar!"),
]

def get_duration_ms(ffmpeg_exe: str, ogg_path: str) -> int:
    res = subprocess.run(
        [ffmpeg_exe, "-i", ogg_path],
        capture_output=True, text=True, encoding="utf-8", errors="ignore"
    )
    m = re.search(r"Duration:\s*(\d+):(\d+):(\d+\.\d+)", res.stderr)
    if not m:
        return 2500
    h, mn, sec = int(m.group(1)), int(m.group(2)), float(m.group(3))
    return int((h * 3600 + mn * 60 + sec) * 1000)

def synth_v3(text: str, out_mp3: str):
    url = f"https://api.elevenlabs.io/v1/text-to-speech/{VOICE_ID}?output_format=mp3_44100_128"
    payload = json.dumps({
        "text": text,
        "model_id": MODEL_ID,
        "voice_settings": {
            "stability": 0.25,
            "similarity_boost": 0.75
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
    with urllib.request.urlopen(req, timeout=30) as resp:
        with open(out_mp3, "wb") as f:
            f.write(resp.read())

def main():
    ffmpeg_exe = imageio_ffmpeg.get_ffmpeg_exe()
    sounds_manifest = {}
    durations = {}

    for key, spoken_text, display_text in LINES:
        mp3_path = os.path.join(TMP_DIR, f"{key}.mp3")
        ogg_path = os.path.join(OGG_DIR, f"{key}.ogg")

        synth_v3(spoken_text, mp3_path)

        # Pitch +12% animado estilo criatura MediEvil manteniendo ritmo natural
        subprocess.run(
            [
                ffmpeg_exe, "-y", "-i", mp3_path,
                "-af", "asetrate=44100*1.12,aresample=44100,atempo=0.92",
                "-c:a", "libvorbis", "-q:a", "4", "-ac", "1", "-ar", "44100",
                ogg_path
            ],
            check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
        )

        dur_ms = get_duration_ms(ffmpeg_exe, ogg_path)
        dur_ticks = max(20, (dur_ms + 49) // 50)
        durations[key] = {"ms": dur_ms, "ticks": dur_ticks, "text": display_text}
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

    print(f"\nRegenerados {len(LINES)} audios OGG con eleven_v3 + pitch MediEvil.")

if __name__ == "__main__":
    main()

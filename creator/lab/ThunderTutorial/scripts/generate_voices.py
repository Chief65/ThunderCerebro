import asyncio
import json
import os
import re
import subprocess
import edge_tts
import imageio_ffmpeg

VOICE = "es-ES-AlvaroNeural"
RATE = "+6%"
PITCH = "+2Hz"

BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TMP_DIR = os.path.join(BASE_DIR, "assets", "tts_tmp")
OGG_DIR = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "sounds", "lore")
SOUNDS_JSON = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "sounds.json")
DURATIONS_JSON = os.path.join(BASE_DIR, "assets", "voice_durations.json")

os.makedirs(TMP_DIR, exist_ok=True)
os.makedirs(OGG_DIR, exist_ok=True)

LINES = [
    # Bloque 0: Cinemática inicial (Planos 1-3)
    ("valyr_intro_01", "Ah, la Gran Incursión. Acero, gloria y demonios..."),
    ("valyr_intro_02", "Y ahí ibas tú, directo a hacer historia."),
    ("valyr_intro_03", "Hasta que una piedra mal puesta te mandó a dormir."),
    ("valyr_intro_04", "Nadie supo si moriste o si solo hacías el ridículo."),
    ("valyr_intro_05", "Así que improvisé un poco por el bien de ambos."),
    ("valyr_intro_06", "Conté que mataste al Jefe Demonio antes de caer."),
    ("valyr_intro_07", "¿Por qué? Por tu honor... y el finiquito del Imperio."),
    ("valyr_intro_08", "¿Y quién iba a dudar de un cerdo guerrero parlanchín?"),
    ("valyr_intro_09", "En fin, arriba. Que tenemos un problema enorme."),

    # Bloque 1: Despertar en la Cripta
    ("valyr_cripta_01", "¡Por fin despiertas! No pongas esa cara..."),
    ("valyr_cripta_02", "Vale, tampoco es que hables mucho de por sí."),
    ("valyr_cripta_03", "El cementerio cree que sigues muerto, ¿sabes?"),
    ("valyr_cripta_04", "Y no va a dejar que su héroe salga vivo de aquí."),
    ("valyr_cripta_05", "Toma este equipo roñoso y ábrete paso afuera."),
    ("valyr_cripta_06", "¡No dejes que nos cobren el alquiler de la tumba!"),

    # Bloque 2: Combate en el Cementerio
    ("valyr_combate_01", "¡Esqueletos! Pégales antes de que te muerdan."),
    ("valyr_combate_02", "¡Eso es! Aún recuerdas cómo sostener una espada."),
    ("valyr_combate_03", "¡Cuidado! No mueras otra vez, sería vergonzoso."),
    ("valyr_combate_04", "¡Libre! Ahora corre hacia el Refugio Thunder."),

    # Bloque 3: Llegada al Refugio Thunder
    ("valyr_refugio_01", "Respira hondo, leyenda de mentira. Llegamos."),
    ("valyr_refugio_02", "Mientras dormías, el mal arrasó casi todo."),
    ("valyr_refugio_03", "Este Refugio es de lo poco que queda del Imperio."),
    ("valyr_refugio_04", "Como todos creen que eres un héroe imparable..."),
    ("valyr_refugio_05", "Más te vale empezar a parecerlo de verdad."),
    ("valyr_refugio_06", "Vamos, te enseñaré a sobrevivir por aquí."),

    # Bloque 4: Circuito Guiado Spawn
    ("valyr_mina_01", "Primera parada: la mina. Necesitamos materiales."),
    ("valyr_mina_02", "Pica unos cuantos minerales y sígueme a la forja."),
    ("valyr_forja_sin_dinero_01", "Tienes el material, pero el herrero no trabaja gratis."),
    ("valyr_forja_sin_dinero_02", "Ni una triste moneda en el bolsillo, ¿eh?"),
    ("valyr_forja_sin_dinero_03", "Consigue un trabajo o haz misiones para cobrar."),
    ("valyr_forja_nivel2_01", "¡Eso ya es otra cosa! Equipo Nivel 2 listo."),
    ("valyr_forja_nivel2_02", "Al menos ya no te partirán en dos al primer golpe."),
    ("valyr_forja_nivel2_03", "Hora de ver fuego real. Sígueme al Portal."),
    ("valyr_portal_01", "Aquí empieza la verdad: la Incursión Básica."),
    ("valyr_portal_02", "Saquea dentro hasta forjar equipo de nivel Épico."),
    ("valyr_portal_03", "Cuando ganes suficiente Honor de Héroe..."),
    ("valyr_portal_04", "Se abrirá ante ti la Incursión de Temporada."),
    ("valyr_portal_05", "Y ahí, amigo mío, esperan las reliquias Divinas."),
    ("valyr_portal_06", "No me hagas quedar mal. ¡A conquistar!"),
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

async def main():
    ffmpeg_exe = imageio_ffmpeg.get_ffmpeg_exe()
    sounds_manifest = {}
    durations = {}

    for key, text in LINES:
        mp3_path = os.path.join(TMP_DIR, f"{key}.mp3")
        ogg_path = os.path.join(OGG_DIR, f"{key}.ogg")

        communicate = edge_tts.Communicate(text, VOICE, rate=RATE, pitch=PITCH)
        await communicate.save(mp3_path)

        subprocess.run(
            [
                ffmpeg_exe, "-y", "-i", mp3_path,
                "-c:a", "libvorbis", "-q:a", "4", "-ac", "1", "-ar", "44100",
                ogg_path
            ],
            check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
        )

        dur_ms = get_duration_ms(ffmpeg_exe, ogg_path)
        dur_ticks = max(20, (dur_ms + 49) // 50)
        durations[key] = {"ms": dur_ms, "ticks": dur_ticks, "text": text}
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

    print(f"\nGenerados {len(LINES)} audios OGG en {OGG_DIR}")

if __name__ == "__main__":
    asyncio.run(main())

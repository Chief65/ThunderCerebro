import json
import os
import shutil
import subprocess
import numpy as np
from scipy.io import wavfile
import imageio_ffmpeg

BASE_DIR = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderTutorial"
IA_ROOT = os.path.join(BASE_DIR, "ia_package")
IA_CFG_DIR = os.path.join(IA_ROOT, "configs")
IA_MOD_DIR = os.path.join(IA_ROOT, "models", "item")
IA_TEX_ITEM_DIR = os.path.join(IA_ROOT, "textures", "item")
IA_TEX_FONT_DIR = os.path.join(IA_ROOT, "textures", "font")
IA_SOUNDS_DIR = os.path.join(IA_ROOT, "resourcepack", "assets", "thundermc", "sounds", "lore")

for d in (IA_CFG_DIR, IA_MOD_DIR, IA_TEX_ITEM_DIR, IA_TEX_FONT_DIR, IA_SOUNDS_DIR):
    os.makedirs(d, exist_ok=True)

# =====================================================================
# 1. Sintetizar música de fondo gótica-épica estilo MediEvil (125 seg)
# =====================================================================
SR = 44100
DUR = 125.0
t = np.linspace(0, DUR, int(SR * DUR), endpoint=False)

# Progresión gótica en Re menor (Dm -> Bb -> Gm -> A7) cada 4 segundos
chords = [
    (73.42, 146.83, 174.61, 220.00),  # Dm
    (58.27, 116.54, 174.61, 233.08),  # Bb
    (98.00, 146.83, 196.00, 233.08),  # Gm
    (55.00, 110.00, 164.81, 207.65),  # A7 (tensión oscura)
]

organ = np.zeros_like(t)
bells = np.zeros_like(t)
chord_len = 4.0
num_chords = int(DUR // chord_len) + 1

for i in range(num_chords):
    s = int(i * chord_len * SR)
    e = min(len(t), int((i + 1) * chord_len * SR))
    if s >= e:
        break
    seg_t = t[s:e] - t[s]
    env = np.minimum(1.0, seg_t / 0.35) * np.minimum(1.0, (chord_len - seg_t) / 0.45)
    freqs = chords[i % len(chords)]

    # Órgano tétrico suave (armónicos pares + ligero vibrato)
    vib = 1.0 + 0.003 * np.sin(2 * np.pi * 4.5 * seg_t)
    sig = np.zeros_like(seg_t)
    for idx, f in enumerate(freqs):
        w = 0.28 if idx == 0 else 0.16
        sig += w * (np.sin(2 * np.pi * f * vib * seg_t) + 0.35 * np.sin(2 * np.pi * 2 * f * seg_t))
    organ[s:e] += sig * env

    # Arpegio de campana/celesta gótica cada 0.5s
    arp_notes = [freqs[1] * 2, freqs[2] * 2, freqs[3] * 2, freqs[2] * 2]
    for step in range(8):
        ns = s + int(step * 0.5 * SR)
        ne = min(e, ns + int(0.9 * SR))
        if ns >= ne:
            continue
        nt = np.linspace(0, (ne - ns) / SR, ne - ns, endpoint=False)
        nf = arp_notes[step % len(arp_notes)]
        bell_env = np.exp(-nt * 4.2)
        bells[ns:ne] += 0.11 * (np.sin(2 * np.pi * nf * nt) + 0.25 * np.sin(2 * np.pi * nf * 2.01 * nt)) * bell_env

# Rumor suave de viento oscuro / tormenta lejana (ruido filtrado low-pass simple)
rng = np.random.default_rng(42)
noise = rng.normal(0, 1, len(t))
# Media móvil para filtro paso bajo (viento grave)
kernel = np.ones(120) / 120.0
wind = np.convolve(noise, kernel, mode="same") * 0.18 * (0.7 + 0.3 * np.sin(2 * np.pi * 0.09 * t))

mix = (organ * 0.50 + bells * 0.42 + wind * 0.55)
# Fade in y fade out limpios
fade_in = int(2.0 * SR)
fade_out = int(3.0 * SR)
mix[:fade_in] *= np.linspace(0, 1, fade_in)
mix[-fade_out:] *= np.linspace(1, 0, fade_out)

# Normalizar a nivel de música de fondo (-12 dB aprox para no tapar al narrador)
peak = np.max(np.abs(mix)) + 1e-6
mix = (mix / peak) * 0.42
pcm16 = np.int16(np.clip(mix, -1.0, 1.0) * 32767)

wav_path = os.path.join(BASE_DIR, "assets", "intro_bgm.wav")
ogg_bgm = os.path.join(IA_SOUNDS_DIR, "intro_bgm.ogg")
wavfile.write(wav_path, SR, pcm16)

ffmpeg_exe = imageio_ffmpeg.get_ffmpeg_exe()
subprocess.run(
    [ffmpeg_exe, "-y", "-i", wav_path, "-c:a", "libvorbis", "-q:a", "4", "-ac", "1", "-ar", "44100", ogg_bgm],
    check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
)
print("[OK] Música de fondo gótica generada:", ogg_bgm)

# =====================================================================
# 2. Construir paquete nativo de ItemsAdder 4.0.18 (thundertutorial)
# =====================================================================
ITEM_NAMES = [
    "intro_logo_thunder",
    "intro_slide_1",
    "intro_slide_2",
    "intro_slide_3",
    "intro_slide_4",
    "intro_slide_5",
    "intro_slide_6",
]

src_item_tex = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "textures", "item")
src_font_tex = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "textures", "font")

for name in ITEM_NAMES:
    shutil.copy2(os.path.join(src_item_tex, f"{name}.png"), os.path.join(IA_TEX_ITEM_DIR, f"{name}.png"))
    model_json = {
        "textures": {
            "panel": f"thundertutorial:item/{name}"
        },
        "elements": [
            {
                "from": [0, 0, 7.95],
                "to": [16, 16, 8.05],
                "faces": {
                    "north": {"uv": [0, 0, 16, 16], "texture": "#panel"},
                    "south": {"uv": [0, 0, 16, 16], "texture": "#panel"}
                }
            }
        ],
        "display": {
            "fixed": {
                "rotation": [0, 0, 0],
                "translation": [0, 0, 0],
                "scale": [1, 1, 1]
            }
        }
    }
    with open(os.path.join(IA_MOD_DIR, f"{name}.json"), "w", encoding="utf-8") as f:
        json.dump(model_json, f, indent=2)

for fname in ("valyr_normal.png", "valyr_sarcastico.png", "valyr_asustado.png", "valyr_epico.png"):
    shutil.copy2(os.path.join(src_font_tex, fname), os.path.join(IA_TEX_FONT_DIR, fname))

ia_yml = """info:
  namespace: thundertutorial
font_images:
  valyr_normal:
    path: font/valyr_normal
    scale_ratio: 16
    y_position: 11
    symbol: "\\uE201"
  valyr_sarcastico:
    path: font/valyr_sarcastico
    scale_ratio: 16
    y_position: 11
    symbol: "\\uE202"
  valyr_asustado:
    path: font/valyr_asustado
    scale_ratio: 16
    y_position: 11
    symbol: "\\uE203"
  valyr_epico:
    path: font/valyr_epico
    scale_ratio: 16
    y_position: 11
    symbol: "\\uE204"
items:
"""
for name in ITEM_NAMES:
    ia_yml += f"""  {name}:
    display_name: " "
    resource:
      material: PAPER
      generate: false
      model_path: item/{name}
"""

with open(os.path.join(IA_CFG_DIR, "thundertutorial.yml"), "w", encoding="utf-8") as f:
    f.write(ia_yml)

print("[OK] Paquete ItemsAdder 4.0.18 generado en:", IA_ROOT)

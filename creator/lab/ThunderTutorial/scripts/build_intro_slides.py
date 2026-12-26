import json
import os
from PIL import Image

BASE_DIR = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderTutorial"
BRAIN_DIR = r"C:\Users\PC\.gemini\antigravity-cli\brain\fc4cc54e-63b0-4e50-97c1-020145394eaa"
LOGO_SRC = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\backups\tab_pruebas_latest\logo_thunder.png"

SLIDES = [
    ("intro_slide_1", os.path.join(BRAIN_DIR, "escena_1_el_mal_toma_forma_1798240159910.jpg")),
    ("intro_slide_2", os.path.join(BRAIN_DIR, "scene_2_thunder_empire_resists_1798240162022.jpg")),
    ("intro_slide_3", os.path.join(BRAIN_DIR, "escena_3_gran_batalla_heroe_v2_1798240195665.jpg")),
    ("intro_slide_4", os.path.join(BRAIN_DIR, "escena_4_tropiezo_cordones_v2_1798240210428.jpg")),
    ("intro_slide_5", os.path.join(BRAIN_DIR, "scene5_valyr_crypt_v2_1798240206952.jpg")),
    ("intro_slide_6", os.path.join(BRAIN_DIR, "escena6_victoria_amarga_mundo_ruinas_1798240171290.jpg")),
]

TEX_DIR = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "textures", "item")
MODEL_DIR = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "models", "item")
ITEMS_DIR = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "items")
BACKUP_DIR = os.path.join(BASE_DIR, "assets", "slides")

for d in (TEX_DIR, MODEL_DIR, ITEMS_DIR, BACKUP_DIR):
    os.makedirs(d, exist_ok=True)

def write_flat_panel_model(name: str):
    # Panel plano 16x16 HD sin extrusión voxel para que las ilustraciones 512x512 se vean nítidas
    model_json = {
        "textures": {
            "panel": f"thundermc:item/{name}"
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
    with open(os.path.join(MODEL_DIR, f"{name}.json"), "w", encoding="utf-8") as f:
        json.dump(model_json, f, indent=2)

    item_def = {
        "model": {
            "type": "minecraft:model",
            "model": f"thundermc:item/{name}"
        }
    }
    with open(os.path.join(ITEMS_DIR, f"{name}.json"), "w", encoding="utf-8") as f:
        json.dump(item_def, f, indent=2)

# 1. Procesar las 6 ilustraciones cuadradas a 512x512 PNG
for name, src in SLIDES:
    img = Image.open(src).convert("RGBA")
    img = img.resize((512, 512), Image.Resampling.LANCZOS)
    img.save(os.path.join(TEX_DIR, f"{name}.png"), "PNG", optimize=True)
    img.save(os.path.join(BACKUP_DIR, f"{name}.png"), "PNG", optimize=True)
    write_flat_panel_model(name)
    print(f"[OK] {name}.png + model + item_def")

# 2. Procesar logo oficial THUNDER manteniendo proporción en lienzo 512x512 transparente
logo = Image.open(LOGO_SRC).convert("RGBA")
lw, lh = logo.size
target_w = 480
target_h = max(1, int(lh * (target_w / lw)))
logo_resized = logo.resize((target_w, target_h), Image.Resampling.LANCZOS)
canvas = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
canvas.paste(logo_resized, ((512 - target_w) // 2, (512 - target_h) // 2), logo_resized)
canvas.save(os.path.join(TEX_DIR, "intro_logo_thunder.png"), "PNG", optimize=True)
write_flat_panel_model("intro_logo_thunder")
print("[OK] intro_logo_thunder.png + model + item_def")

# 3. Actualizar config.yml con las duraciones exactas del narrador
with open(os.path.join(BASE_DIR, "assets", "narrator_durations.json"), encoding="utf-8") as f:
    ndurs = json.load(f)

cfg = [
    "dialogue:",
    "  chars-per-tick: 1",
    "",
    "sprites:",
    "  enabled: true",
    '  normal: "\\uE201"',
    '  sarcastic: "\\uE202"',
    '  scared: "\\uE203"',
    '  epic: "\\uE204"',
    "",
    "cinematic:",
    "  auto-start-on-first-join: true",
    "  skip-unlock-ticks: 100",
    "",
    "crypt:",
    "  required-kills: 3",
    "  spawn-count: 3",
    "  prevent-death: true",
    "",
    "narrator:",
    "  durations:",
]
for k, v in ndurs.items():
    cfg.append(f"    {k}: {v['ticks']}")

cfg += [
    "",
    "locations:",
    "  crypt:",
    '    spawn: { world: "world", x: 60.0, y: 72.0, z: 6.0, yaw: 0.0, pitch: 0.0 }',
    '    mob-spawn: { world: "world", x: 66.0, y: 72.0, z: 12.0, yaw: 0.0, pitch: 0.0 }',
    "  refuge:",
    '    spawn: { world: "world", x: 100.0, y: 72.0, z: 100.0, yaw: 0.0, pitch: 0.0 }',
    '    forge: { world: "world", x: 112.0, y: 72.0, z: 100.0, yaw: 0.0, pitch: 0.0 }',
    '    portal: { world: "world", x: 125.0, y: 72.0, z: 100.0, yaw: 0.0, pitch: 0.0 }',
]

with open(os.path.join(BASE_DIR, "src", "main", "resources", "config.yml"), "w", encoding="utf-8") as f:
    f.write("\n".join(cfg) + "\n")

print("[OK] config.yml actualizado con narrator.durations.")

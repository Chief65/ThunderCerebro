import json
import os
from PIL import Image, ImageEnhance

BASE_DIR = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderTutorial"
BG_SRC = r"C:\Users\PC\.gemini\antigravity-cli\brain\fc4cc54e-63b0-4e50-97c1-020145394eaa\medievil_gothic_castle_backdrop_1798243099758.jpg"
IA_ROOT = os.path.join(BASE_DIR, "ia_package")
IA_MOD_DIR = os.path.join(IA_ROOT, "models", "item")
IA_TEX_ITEM_DIR = os.path.join(IA_ROOT, "textures", "item")
IA_CFG_FILE = os.path.join(IA_ROOT, "configs", "thundertutorial.yml")

# 1. Procesar fondo 16:9 del castillo gótico (1024x576, ligeramente oscurecido para contraste AAA con texto blanco)
img = Image.open(BG_SRC).convert("RGBA")
img = img.resize((1024, 576), Image.Resampling.LANCZOS)
img = ImageEnhance.Brightness(img).enhance(0.85)
out_png = os.path.join(IA_TEX_ITEM_DIR, "intro_bg_castle.png")
img.save(out_png, "PNG", optimize=True)

# 2. Modelo plano 16:9 exacto dentro del rango permitido [-16, 32] (ancho 32, alto 18 -> 16:9)
model_json = {
    "textures": {
        "panel": "thundertutorial:item/intro_bg_castle"
    },
    "elements": [
        {
            "from": [-8, -1, 7.95],
            "to": [24, 17, 8.05],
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
with open(os.path.join(IA_MOD_DIR, "intro_bg_castle.json"), "w", encoding="utf-8") as f:
    json.dump(model_json, f, indent=2)

# 3. Registrar intro_bg_castle en configs/thundertutorial.yml si no existe
yml = open(IA_CFG_FILE, encoding="utf-8").read()
if "intro_bg_castle:" not in yml:
    yml += """  intro_bg_castle:
    display_name: " "
    resource:
      material: PAPER
      generate: false
      model_path: item/intro_bg_castle
"""
    open(IA_CFG_FILE, "w", encoding="utf-8").write(yml)

# 4. Parchear ia_config.yml (compress-png-files: false) y cuboss-frosty-particles.yml (4534107)
ia_cfg_path = os.path.join(BASE_DIR, "ia_audit", "ia_config.yml")
ia_cfg = open(ia_cfg_path, encoding="utf-8").read()
ia_cfg_fixed = ia_cfg.replace("compress-png-files: true", "compress-png-files: false")
open(os.path.join(BASE_DIR, "ia_audit", "ia_config_fixed.yml"), "w", encoding="utf-8").write(ia_cfg_fixed)

frosty_path = os.path.join(BASE_DIR, "ia_audit", "cuboss-frosty-particles.yml")
frosty = open(frosty_path, encoding="utf-8").read()
frosty_fixed = frosty.replace(
    "      - particles/frost_breathing_7\n      model_id: 4534101",
    "      - particles/frost_breathing_7\n      model_id: 4534107"
)
open(os.path.join(BASE_DIR, "ia_audit", "cuboss-frosty-particles-fixed.yml"), "w", encoding="utf-8").write(frosty_fixed)

# 5. Generar los 90 JSONs corregidos de thunder_ranks/items/*.json
ranks_dir = os.path.join(BASE_DIR, "ia_audit", "thunder_ranks_items_fixed")
os.makedirs(ranks_dir, exist_ok=True)
tiers = ["amatista", "bronce", "diamante", "esmeralda", "magenta", "oro", "plata", "rubi", "zafiro"]
count = 0
for tier in tiers:
    for n in range(2, 12):
        name = f"{tier}_{n:02d}"
        with open(os.path.join(ranks_dir, f"{name}.json"), "w", encoding="utf-8") as f:
            json.dump({"model": {"type": "minecraft:model", "model": f"thunder_ranks:item/{name}"}}, f)
        count += 1

print(f"[OK] intro_bg_castle listo, ia_config_fixed listo, frosty_fixed listo, {count} thunder_ranks items corregidos.")

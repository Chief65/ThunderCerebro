import json
import os
import shutil
from collections import deque
from PIL import Image

SRC_IMG = r"C:\Users\PC\.gemini\antigravity-cli\brain\fc4cc54e-63b0-4e50-97c1-020145394eaa\valyr_spritesheet_raw_v2_1798219668949.jpg"
BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW_COPY = os.path.join(BASE_DIR, "assets", "valyr_spritesheet_raw.jpg")
FONT_TEX_DIR = os.path.join(BASE_DIR, "resourcepack", "assets", "thundermc", "textures", "font")
FONT_JSON = os.path.join(BASE_DIR, "resourcepack", "assets", "minecraft", "font", "default.json")
PACK_MCMETA = os.path.join(BASE_DIR, "resourcepack", "pack.mcmeta")

os.makedirs(os.path.dirname(RAW_COPY), exist_ok=True)
os.makedirs(FONT_TEX_DIR, exist_ok=True)
os.makedirs(os.path.dirname(FONT_JSON), exist_ok=True)

shutil.copy2(SRC_IMG, RAW_COPY)

QUADRANTS = [
    ("valyr_normal", 0, 0, "\uE201"),
    ("valyr_sarcastico", 1, 0, "\uE202"),
    ("valyr_asustado", 0, 1, "\uE203"),
    ("valyr_epico", 1, 1, "\uE204"),
]

def remove_outer_white_floodfill(img: Image.Image, threshold: int = 240) -> Image.Image:
    rgba = img.convert("RGBA")
    w, h = rgba.size
    px = rgba.load()
    visited = set()
    q = deque()

    def is_white(r, g, b):
        return r >= threshold and g >= threshold and b >= threshold

    for x in range(w):
        q.append((x, 0))
        q.append((x, h - 1))
    for y in range(h):
        q.append((0, y))
        q.append((w - 1, y))

    while q:
        cx, cy = q.popleft()
        if (cx, cy) in visited or cx < 0 or cy < 0 or cx >= w or cy >= h:
            continue
        visited.add((cx, cy))
        r, g, b, a = px[cx, cy]
        if is_white(r, g, b):
            px[cx, cy] = (255, 255, 255, 0)
            q.append((cx + 1, cy))
            q.append((cx - 1, cy))
            q.append((cx, cy + 1))
            q.append((cx, cy - 1))
    return rgba

img = Image.open(RAW_COPY)
W, H = img.size
half_w, half_h = W // 2, H // 2

providers = []

for name, col, row, glyph in QUADRANTS:
    crop = img.crop((col * half_w, row * half_h, (col + 1) * half_w, (row + 1) * half_h))
    clean = remove_outer_white_floodfill(crop, threshold=235)
    bbox = clean.getbbox()
    if bbox:
        clean = clean.crop(bbox)

    # Ajustar a lienzo cuadrado 64x64 manteniendo proporción con NEAREST
    cw, ch = clean.size
    side = max(cw, ch)
    square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    square.paste(clean, ((side - cw) // 2, (side - ch) // 2))
    out_64 = square.resize((64, 64), Image.Resampling.NEAREST)

    out_path = os.path.join(FONT_TEX_DIR, f"{name}.png")
    out_64.save(out_path, "PNG")
    print(f"[OK] Sprite guardado: {out_path}")

    providers.append({
        "type": "bitmap",
        "file": f"thundermc:font/{name}.png",
        "ascent": 11,
        "height": 16,
        "chars": [glyph]
    })

with open(FONT_JSON, "w", encoding="utf-8") as f:
    json.dump({"providers": providers}, f, indent=2, ensure_ascii=False)

with open(PACK_MCMETA, "w", encoding="utf-8") as f:
    json.dump({
        "pack": {
            "pack_format": 46,
            "supported_formats": [34, 64],
            "description": "ThunderTutorial - Sprites 2D de Valyr & Voces Lore"
        }
    }, f, indent=2, ensure_ascii=False)

print("[OK] font/default.json y pack.mcmeta generados.")

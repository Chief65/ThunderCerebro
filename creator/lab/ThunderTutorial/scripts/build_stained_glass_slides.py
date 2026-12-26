import json
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageEnhance

BASE_DIR = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\ThunderTutorial"
WALL_SRC = r"C:\Users\PC\.gemini\antigravity-cli\brain\fc4cc54e-63b0-4e50-97c1-020145394eaa\medievil_gothic_window_frame_final_1798243890383.jpg"
SLIDES_BACKUP = os.path.join(BASE_DIR, "assets", "slides")
IA_MOD_DIR = os.path.join(BASE_DIR, "ia_package", "models", "item")
IA_TEX_DIR = os.path.join(BASE_DIR, "ia_package", "textures", "item")
PREVIEW_OUT = os.path.join(BASE_DIR, "assets", "preview_slide_1_stained_glass.png")

W, H = 1024, 576

# 1. Cargar muro de ladrillos 16:9 y hacer chroma-key verde limpio con despill
wall_img = Image.open(WALL_SRC).convert("RGBA").resize((W, H), Image.Resampling.LANCZOS)
arr = np.array(wall_img, dtype=np.float32)
r, g, b, a = arr[:, :, 0], arr[:, :, 1], arr[:, :, 2], arr[:, :, 3]

# Máscara suave de verde chroma
green_excess = g - np.maximum(r, b)
is_green = (green_excess > 28) & (g > 90)
# Borde de transición suave para antialiasing del arco de piedra
alpha_hole = np.clip((green_excess - 18) / 38.0, 0.0, 1.0)
wall_alpha = np.where(g > 60, (1.0 - alpha_hole) * 255.0, 255.0)

# Despill: elimina halo verde en los bordes de piedra del marco
spill_mask = green_excess > 8
g_clean = np.where(spill_mask, np.minimum(g, np.maximum(r, b) * 1.02), g)

arr[:, :, 1] = g_clean
arr[:, :, 3] = wall_alpha
wall_cutout = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA")

# Oscurecer ligeramente la mitad derecha del muro para máximo contraste del texto blanco
grad = Image.new("RGBA", (W, H), (0, 0, 0, 0))
gd = ImageDraw.Draw(grad)
for x in range(int(W * 0.45), W):
    frac = (x - W * 0.45) / (W * 0.55)
    alpha_dark = int(70 * min(1.0, frac * 1.4))
    gd.line([(x, 0), (x, H)], fill=(5, 4, 12, alpha_dark))
wall_cutout = Image.alpha_composite(wall_cutout, grad)
# Reaplicar canal alpha original para no teñir el hueco del ventanal
wc_arr = np.array(wall_cutout)
wc_arr[:, :, 3] = np.clip(wall_alpha, 0, 255).astype(np.uint8)
wall_cutout = Image.fromarray(wc_arr, "RGBA")

# Encontrar bounding box exacto del hueco transparente
hole_ys, hole_xs = np.where(wall_alpha < 128)
x0, x1 = int(hole_xs.min()), int(hole_xs.max())
y0, y1 = int(hole_ys.min()), int(hole_ys.max())
# Margen extra de 12px para cubrir bien detrás del arco de piedra
pad = 12
bx0, by0 = max(0, x0 - pad), max(0, y0 - pad)
bx1, by1 = min(W, x1 + pad), min(H, y1 + pad)
bw, bh = bx1 - bx0, by1 - by0
print(f"[INFO] Hueco ventanal detectado: ({x0},{y0})-({x1},{y1}) -> box {bw}x{bh}")

# Crear overlay sutil de cristal / plomado de vidriera (líneas finas oscuras + brillo cálido)
glass_overlay = Image.new("RGBA", (bw, bh), (0, 0, 0, 0))
gdraw = ImageDraw.Draw(glass_overlay)
# Líneas diagonales muy sutiles de cristal emplomado
step = 56
for offset in range(-bh, bw + bh, step):
    gdraw.line([(offset, 0), (offset + bh, bh)], fill=(12, 8, 22, 42), width=2)
    gdraw.line([(offset, bh), (offset + bh, 0)], fill=(12, 8, 22, 42), width=2)
# Brillo sutil en la parte superior del cristal
for y in range(bh):
    v = int(28 * max(0.0, 1.0 - (y / (bh * 0.55))))
    gdraw.line([(0, y), (bw, y)], fill=(170, 145, 255, v))

# Sombra interior del arco de piedra proyectada sobre la vidriera
hole_mask_img = Image.fromarray(np.where(wall_alpha < 128, 255, 0).astype(np.uint8), "L")
inner_shadow = hole_mask_img.filter(ImageFilter.GaussianBlur(radius=14))
sh_arr = np.array(inner_shadow, dtype=np.float32)
shadow_rgba = np.zeros((H, W, 4), dtype=np.uint8)
shadow_rgba[:, :, 0] = 6
shadow_rgba[:, :, 1] = 4
shadow_rgba[:, :, 2] = 14
shadow_rgba[:, :, 3] = np.clip((255.0 - sh_arr) * 0.65, 0, 180).astype(np.uint8)
shadow_layer = Image.fromarray(shadow_rgba, "RGBA")

def write_16x9_model(name: str):
    model_json = {
        "textures": {"panel": f"thundertutorial:item/{name}"},
        "elements": [{
            "from": [-8, -1, 7.95],
            "to": [24, 17, 8.05],
            "faces": {
                "north": {"uv": [0, 0, 16, 16], "texture": "#panel"},
                "south": {"uv": [0, 0, 16, 16], "texture": "#panel"}
            }
        }],
        "display": {"fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}
    }
    with open(os.path.join(IA_MOD_DIR, f"{name}.json"), "w", encoding="utf-8") as f:
        json.dump(model_json, f, indent=2)

for idx in range(1, 7):
    name = f"intro_slide_{idx}"
    src = os.path.join(SLIDES_BACKUP, f"{name}.png")
    art = Image.open(src).convert("RGBA")

    # Escalar cover para llenar el ventanal vertical sin deformar (recorte centrado)
    scale = max(bw / art.width, bh / art.height)
    nw, nh = int(art.width * scale), int(art.height * scale)
    art_resized = art.resize((nw, nh), Image.Resampling.LANCZOS)
    cx = (nw - bw) // 2
    cy = (nh - bh) // 2
    art_crop = art_resized.crop((cx, cy, cx + bw, cy + bh))

    # Realce ligeramente luminoso tipo vidriera iluminada
    art_crop = ImageEnhance.Color(art_crop).enhance(1.18)
    art_crop = ImageEnhance.Brightness(art_crop).enhance(1.06)
    art_crop = Image.alpha_composite(art_crop, glass_overlay)

    # Componer: Fondo negro -> Ilustración en ventanal -> Sombra interior -> Muro de ladrillos con hueco
    canvas = Image.new("RGBA", (W, H), (8, 6, 14, 255))
    canvas.paste(art_crop, (bx0, by0), art_crop)
    canvas = Image.alpha_composite(canvas, shadow_layer)
    canvas = Image.alpha_composite(canvas, wall_cutout)

    out_path = os.path.join(IA_TEX_DIR, f"{name}.png")
    canvas.save(out_path, "PNG", optimize=True)
    write_16x9_model(name)
    if idx == 1:
        canvas.save(PREVIEW_OUT, "PNG")
    print(f"[OK] {name}.png compuesto dentro de la vidriera gótica (1024x576).")

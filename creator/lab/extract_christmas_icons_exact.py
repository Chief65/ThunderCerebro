import os
from collections import deque
import numpy as np
from PIL import Image

SRC = r"C:\Users\PC\.gemini\antigravity-cli\brain\e7da4592-67d3-47ea-b651-f3018c17fe99\.user_uploaded\uploaded_media_1796413930047.webp"
OUT_DIR = os.path.join("creator", "output", "christmas_icons")
TEX_DIR = os.path.join(OUT_DIR, "assets", "christmas_icons", "textures", "item")
os.makedirs(TEX_DIR, exist_ok=True)

NAMES = [
    "baston_caramelo", "bola_navidad", "arbol_navidad", "galleta_jengibre",
    "reno", "cabeza_santa", "duende_rojo", "trineo",
    "vaso_leche", "regalo", "santa_completo", "duende_verde",
    "estrella", "gorro_santa", "santa_saco", "corona_navidad",
]

COL_BOUNDS = [
    (60, 235),
    (225, 365),
    (365, 515),
    (515, 650),
    (650, 795),
    (795, 935),
    (935, 1065),
    (1065, 1230),
]
ROW_BOUNDS = [
    (15, 220),
    (225, 376),
]


def remove_bg_floodfill(crop: np.ndarray, name: str) -> np.ndarray:
    h, w, _ = crop.shape
    edge_pixels = np.concatenate([crop[:, :6, :], crop[:, -6:, :]], axis=1)
    bg_row = np.median(edge_pixels, axis=1).astype(np.float32)  # (h, 3)

    c_f = crop.astype(np.float32)
    diff = np.linalg.norm(c_f - bg_row[:, None, :], axis=-1)
    r, g, b = c_f[:, :, 0], c_f[:, :, 1], c_f[:, :, 2]

    if name == "estrella":
        is_bg_candidate = diff < 50.0
    elif name in ("baston_caramelo", "arbol_navidad", "santa_saco", "trineo"):
        is_bg_candidate = (diff < 46.0) | (
            (r > 205) & (g > 135) & (b < 165) & ((r - b) > 55) & (diff < 82.0)
        )
    else:
        # Iconos sin glow (duendes, galleta, bola, reno, etc.): umbral estricto para proteger piel y tonos cálidos
        is_bg_candidate = diff < 25.0

    # Flood-fill BFS desde todos los píxeles del borde del recorte
    bg_mask = np.zeros((h, w), dtype=bool)
    q: deque[tuple[int, int]] = deque()
    for y in range(h):
        for x in (0, w - 1):
            if is_bg_candidate[y, x] and not bg_mask[y, x]:
                bg_mask[y, x] = True
                q.append((y, x))
    for x in range(w):
        for y in (0, h - 1):
            if is_bg_candidate[y, x] and not bg_mask[y, x]:
                bg_mask[y, x] = True
                q.append((y, x))

    while q:
        cy, cx = q.popleft()
        for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            ny, nx = cy + dy, cx + dx
            if 0 <= ny < h and 0 <= nx < w and not bg_mask[ny, nx] and is_bg_candidate[ny, nx]:
                bg_mask[ny, nx] = True
                q.append((ny, nx))

    fg_mask = ~bg_mask

    # Conservar solo el componente conectado principal del primer plano (elimina motas aisladas)
    visited = np.zeros((h, w), dtype=bool)
    comps: list[list[tuple[int, int]]] = []
    for y in range(h):
        for x in range(w):
            if fg_mask[y, x] and not visited[y, x]:
                cq = deque([(y, x)])
                visited[y, x] = True
                comp = []
                while cq:
                    cy, cx = cq.popleft()
                    comp.append((cy, cx))
                    for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                        ny, nx = cy + dy, cx + dx
                        if 0 <= ny < h and 0 <= nx < w and fg_mask[ny, nx] and not visited[ny, nx]:
                            visited[ny, nx] = True
                            cq.append((ny, nx))
                comps.append(comp)

    clean_fg = np.zeros((h, w), dtype=bool)
    if comps:
        comps.sort(key=len, reverse=True)
        for comp in comps:
            if len(comp) >= max(40, int(len(comps[0]) * 0.15)):
                for cy, cx in comp:
                    clean_fg[cy, cx] = True

    rgba = np.zeros((h, w, 4), dtype=np.uint8)
    rgba[:, :, :3] = crop
    rgba[clean_fg, 3] = 255
    return rgba


def main() -> None:
    im = Image.open(SRC).convert("RGB")
    arr = np.array(im)

    preview = Image.new("RGBA", (8 * 32 * 3, 2 * 32 * 3), (36, 36, 42, 255))

    for idx, name in enumerate(NAMES):
        r_idx = idx // 8
        c_idx = idx % 8
        x1, x2 = COL_BOUNDS[c_idx]
        y1, y2 = ROW_BOUNDS[r_idx]
        crop = arr[y1:y2, x1:x2]
        rgba = remove_bg_floodfill(crop, name)

        ys, xs = np.where(rgba[:, :, 3] > 0)
        if len(xs) == 0:
            print(f"WARN: {name} vacio")
            continue
        bx1, bx2 = int(xs.min()), int(xs.max()) + 1
        by1, by2 = int(ys.min()), int(ys.max()) + 1
        tight = Image.fromarray(rgba[by1:by2, bx1:bx2], "RGBA")

        tw, th = tight.size
        scale = min(30.0 / tw, 30.0 / th)
        nw = max(1, int(round(tw * scale)))
        nh = max(1, int(round(th * scale)))
        resized = tight.resize((nw, nh), Image.NEAREST)

        canvas = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        ox = (32 - nw) // 2
        oy = (32 - nh) // 2
        canvas.paste(resized, (ox, oy), resized)
        canvas.save(os.path.join(TEX_DIR, f"{name}.png"))

        up = canvas.resize((32 * 3, 32 * 3), Image.NEAREST)
        preview.paste(up, (c_idx * 32 * 3, r_idx * 32 * 3), up)
        print(f"{name}: bbox=({bx2-bx1}x{by2-by1}) -> 32x32 ({nw}x{nh})")

    preview.save(os.path.join(OUT_DIR, "preview_16_icons_v2.png"))
    print("Preview v3 guardado.")


if __name__ == "__main__":
    main()

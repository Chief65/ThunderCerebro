from __future__ import annotations

import io
from typing import Any

from PIL import Image, ImageDraw

# Paletas fieles al ADN visual de ThunderMC por modalidad
THEMES: dict[str, dict[str, tuple[int, int, int, int]]] = {
    "boxpvp": {
        "outline": (8, 6, 6, 255),
        "bg": (28, 22, 21, 255),
        "bg_alt": (33, 26, 25, 255),
        "tray_bg": (20, 15, 15, 255),
        "panel_hi": (72, 56, 52, 255),
        "panel_lo": (14, 11, 10, 255),
        "header_bg": (16, 12, 12, 255),
        "navbar_bg": (20, 16, 16, 255),
        "gold_hi": (255, 246, 165, 255),
        "gold": (254, 235, 0, 255),       # #FEEB00 Thunder Gold
        "gold_mid": (204, 160, 24, 255),
        "gold_lo": (122, 88, 14, 255),
        "accent_hi": (248, 118, 102, 255),
        "accent": (217, 56, 41, 255),      # Carmesi Forja BoxPvP
        "accent_lo": (122, 30, 24, 255),
        "slot_bg": (16, 13, 13, 255),
        "slot_dark": (8, 6, 6, 255),
        "slot_light": (60, 48, 45, 255),
        "text": (252, 247, 232, 255),
        "text_shadow": (10, 8, 8, 255),
    },
    "survival": {
        "outline": (8, 7, 6, 255),
        "bg": (28, 24, 20, 255),
        "bg_alt": (33, 28, 23, 255),
        "tray_bg": (20, 17, 14, 255),
        "panel_hi": (72, 62, 50, 255),
        "panel_lo": (14, 12, 9, 255),
        "header_bg": (17, 14, 11, 255),
        "navbar_bg": (21, 18, 14, 255),
        "gold_hi": (255, 246, 165, 255),
        "gold": (254, 235, 0, 255),
        "gold_mid": (204, 160, 24, 255),
        "gold_lo": (122, 88, 14, 255),
        "accent_hi": (124, 236, 154, 255),
        "accent": (52, 180, 94, 255),      # Esmeralda Survival
        "accent_lo": (26, 94, 48, 255),
        "slot_bg": (17, 15, 12, 255),
        "slot_dark": (9, 8, 6, 255),
        "slot_light": (62, 54, 44, 255),
        "text": (252, 250, 242, 255),
        "text_shadow": (10, 9, 7, 255),
    },
    "skyblock": {
        "outline": (7, 9, 12, 255),
        "bg": (22, 28, 36, 255),
        "bg_alt": (26, 33, 42, 255),
        "tray_bg": (15, 20, 27, 255),
        "panel_hi": (56, 70, 88, 255),
        "panel_lo": (11, 14, 18, 255),
        "header_bg": (13, 18, 24, 255),
        "navbar_bg": (17, 22, 29, 255),
        "gold_hi": (255, 246, 165, 255),
        "gold": (254, 235, 0, 255),
        "gold_mid": (200, 160, 34, 255),
        "gold_lo": (116, 88, 18, 255),
        "accent_hi": (132, 228, 246, 255),
        "accent": (47, 183, 211, 255),     # Cian Skyblock
        "accent_lo": (24, 96, 114, 255),
        "slot_bg": (14, 18, 24, 255),
        "slot_dark": (7, 9, 13, 255),
        "slot_light": (50, 62, 78, 255),
        "text": (244, 250, 255, 255),
        "text_shadow": (8, 10, 14, 255),
    },
    "eventos": {
        "outline": (9, 7, 12, 255),
        "bg": (27, 22, 35, 255),
        "bg_alt": (32, 26, 41, 255),
        "tray_bg": (19, 15, 26, 255),
        "panel_hi": (68, 56, 86, 255),
        "panel_lo": (13, 10, 18, 255),
        "header_bg": (16, 13, 22, 255),
        "navbar_bg": (20, 16, 28, 255),
        "gold_hi": (255, 246, 165, 255),
        "gold": (254, 235, 0, 255),
        "gold_mid": (204, 160, 24, 255),
        "gold_lo": (122, 88, 14, 255),
        "accent_hi": (224, 192, 255, 255),
        "accent": (189, 138, 239, 255),    # Purpura Eventos
        "accent_lo": (96, 58, 138, 255),
        "slot_bg": (16, 13, 22, 255),
        "slot_dark": (8, 6, 12, 255),
        "slot_light": (60, 48, 76, 255),
        "text": (252, 248, 255, 255),
        "text_shadow": (10, 8, 14, 255),
    },
    "lobby": {
        "outline": (8, 7, 6, 255),
        "bg": (26, 22, 19, 255),
        "bg_alt": (31, 26, 22, 255),
        "tray_bg": (19, 16, 13, 255),
        "panel_hi": (68, 59, 49, 255),
        "panel_lo": (13, 11, 9, 255),
        "header_bg": (16, 13, 11, 255),
        "navbar_bg": (20, 17, 14, 255),
        "gold_hi": (255, 246, 168, 255),
        "gold": (254, 235, 0, 255),
        "gold_mid": (204, 160, 24, 255),
        "gold_lo": (122, 88, 14, 255),
        "accent_hi": (255, 240, 140, 255),
        "accent": (245, 197, 24, 255),     # Oro puro Thunder
        "accent_lo": (128, 96, 14, 255),
        "slot_bg": (16, 14, 11, 255),
        "slot_dark": (8, 7, 5, 255),
        "slot_light": (58, 50, 41, 255),
        "text": (252, 251, 245, 255),
        "text_shadow": (9, 8, 6, 255),
    },
}

# Fuente pixel bitmap 3x5 ultra nitida para encabezados de textura Minecraft
PIXEL_FONT_3X5: dict[str, tuple[str, ...]] = {
    "A": ("010", "101", "111", "101", "101"),
    "B": ("110", "101", "110", "101", "110"),
    "C": ("011", "100", "100", "100", "011"),
    "D": ("110", "101", "101", "101", "110"),
    "E": ("111", "100", "110", "100", "111"),
    "F": ("111", "100", "110", "100", "100"),
    "G": ("011", "100", "101", "101", "011"),
    "H": ("101", "101", "111", "101", "101"),
    "I": ("111", "010", "010", "010", "111"),
    "J": ("001", "001", "001", "101", "010"),
    "K": ("101", "101", "110", "101", "101"),
    "L": ("100", "100", "100", "100", "111"),
    "M": ("101", "111", "111", "101", "101"),
    "N": ("1001", "1101", "1111", "1011", "1001"),
    "O": ("010", "101", "101", "101", "010"),
    "P": ("110", "101", "110", "100", "100"),
    "Q": ("010", "101", "101", "111", "011"),
    "R": ("110", "101", "110", "101", "101"),
    "S": ("011", "100", "010", "001", "110"),
    "T": ("111", "010", "010", "010", "010"),
    "U": ("101", "101", "101", "101", "111"),
    "V": ("101", "101", "101", "010", "010"),
    "W": ("1001", "1001", "1011", "1111", "1001"),
    "X": ("101", "101", "010", "101", "101"),
    "Y": ("101", "101", "010", "010", "010"),
    "Z": ("111", "001", "010", "100", "111"),
    "0": ("111", "101", "101", "101", "111"),
    "1": ("010", "110", "010", "010", "111"),
    "2": ("110", "001", "010", "100", "111"),
    "3": ("110", "001", "010", "001", "110"),
    "4": ("101", "101", "111", "001", "001"),
    "5": ("111", "100", "110", "001", "110"),
    "6": ("011", "100", "111", "101", "111"),
    "7": ("111", "001", "010", "010", "010"),
    "8": ("111", "101", "111", "101", "111"),
    "9": ("111", "101", "111", "001", "110"),
    "-": ("000", "000", "111", "000", "000"),
    ".": ("000", "000", "000", "000", "010"),
    "·": ("000", "000", "010", "000", "000"),
    ":": ("000", "010", "000", "010", "000"),
    "|": ("010", "010", "010", "010", "010"),
    "/": ("001", "001", "010", "100", "100"),
    " ": ("00", "00", "00", "00", "00"),
}


def _clean_ascii(text: str) -> str:
    rep = str.maketrans("ÁÉÍÓÚÜÑáéíóúüñ", "AEIOUUNAEIOUUN")
    raw = text.translate(rep).upper()
    out = "".join(ch if ch in PIXEL_FONT_3X5 else " " for ch in raw)
    return " ".join(out.split())


def _draw_pixel_text(img: Image.Image, text: str, cx: int, y: int, color: tuple[int, int, int, int], shadow: tuple[int, int, int, int]) -> None:
    clean = _clean_ascii(text)[:34]
    if not clean:
        return
    px = img.load()
    glyphs = [PIXEL_FONT_3X5.get(ch, PIXEL_FONT_3X5[" "]) for ch in clean]
    w = sum(len(g[0]) + 1 for g in glyphs) - 1
    x0 = max(10, cx - w // 2)
    cur_x = x0
    for glyph in glyphs:
        gw = len(glyph[0])
        for gy, row in enumerate(glyph):
            for rx, bit in enumerate(row):
                if bit == "1":
                    if 0 <= cur_x + rx + 1 < img.width and 0 <= y + gy + 1 < img.height:
                        px[cur_x + rx + 1, y + gy + 1] = shadow
                    if 0 <= cur_x + rx < img.width and 0 <= y + gy < img.height:
                        px[cur_x + rx, y + gy] = color
        cur_x += gw + 1


def _draw_rivet(px: Any, x: int, y: int, pal: dict[str, tuple[int, int, int, int]]) -> None:
    # Remache dorado pixel art 3x3
    for dy in range(3):
        for dx in range(3):
            px[x + dx, y + dy] = pal["gold_mid"]
    px[x, y] = pal["gold_hi"]
    px[x + 1, y] = pal["gold"]
    px[x, y + 1] = pal["gold"]
    px[x + 2, y + 1] = pal["gold_lo"]
    px[x + 1, y + 2] = pal["gold_lo"]
    px[x + 2, y + 2] = pal["outline"]


def _draw_slot(px: Any, x: int, y: int, style: str, pal: dict[str, tuple[int, int, int, int]]) -> None:
    """Dibuja una ranura 18x18 pixel-exact estilo Minecraft/ThunderMC."""
    if style == "empty":
        return

    fill = pal["slot_bg"]
    tl = pal["slot_dark"]
    br = pal["slot_light"]

    if style == "milestone":
        fill = (28, 22, 13, 255)
        tl = pal["gold_lo"]
        br = pal["gold_mid"]
    elif style == "accent":
        fill = (
            max(8, (pal["slot_bg"][0] * 3 + pal["accent_lo"][0]) // 4),
            max(8, (pal["slot_bg"][1] * 3 + pal["accent_lo"][1]) // 4),
            max(8, (pal["slot_bg"][2] * 3 + pal["accent_lo"][2]) // 4),
            255,
        )
        tl = pal["accent_lo"]
        br = pal["accent"]
    elif style == "navbar":
        fill = (13, 11, 10, 255)
        tl = pal["outline"]
        br = pal["panel_hi"]

    for sy in range(18):
        for sx in range(18):
            px[x + sx, y + sy] = fill

    # Bisel hundido 1px (top/left oscuro, bottom/right luz)
    for i in range(18):
        px[x + i, y] = tl
        px[x, y + i] = tl
        px[x + i, y + 17] = br
        px[x + 17, y + i] = br
    px[x + 17, y] = pal["bg"]
    px[x, y + 17] = pal["bg"]

    # Detalles pixel-art para slots hito o acento
    if style == "milestone":
        for cx, cy in ((1, 1), (16, 1), (1, 16), (16, 16)):
            px[x + cx, y + cy] = pal["gold"]
        px[x + 8, y] = pal["gold"]
        px[x + 9, y] = pal["gold"]
    elif style == "accent":
        for cx, cy in ((1, 1), (16, 1), (1, 16), (16, 16)):
            px[x + cx, y + cy] = pal["accent_hi"]


def generate_gui_texture_png(
    title: str,
    modality: str = "boxpvp",
    rows: int = 6,
    slot_styles: dict[int, str] | None = None,
    include_player_inv: bool = True,
    show_progress_trim: bool = True,
) -> tuple[bytes, dict[str, Any]]:
    """Genera una textura PNG 256x256 RGBA pixel-art lista para ItemsAdder 4.0.18.

    Coordenadas 100% compatibles con el contenedor Vanilla generic_54 / generic_36:
    - Panel ancho: 176 px (x = 0..175)
    - 6 filas (size 54): alto total 222 px (chest y=17..124, inv y=139..192, hotbar y=197..214)
    - 4 filas (size 36): alto total 186 px (chest y=17..88,  inv y=103..156, hotbar y=161..178)
    """
    rows = 4 if rows <= 4 else 6
    pal = THEMES.get(modality.lower(), THEMES["lobby"])
    styles = slot_styles or {}

    panel_w = 176
    chest_end_y = 17 + rows * 18  # 125 (6 rows) o 89 (4 rows)
    panel_h = (chest_end_y + 97) if include_player_inv else (chest_end_y + 9)  # 222 o 186

    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    px = img.load()

    # 1. Base con micro-textura pixelada sutil (efecto piedra/carbon tallado, sin ruido molesto)
    for y in range(panel_h):
        for x in range(panel_w):
            # Esquinas recortadas 2px estilo Minecraft UI
            if (x == 0 and y in (0, 1, panel_h - 2, panel_h - 1)) or (x == 1 and y in (0, panel_h - 1)):
                continue
            if (x == panel_w - 1 and y in (0, 1, panel_h - 2, panel_h - 1)) or (x == panel_w - 2 and y in (0, panel_h - 1)):
                continue
            checker = ((x // 2 + y // 2) % 2 == 0) and ((x + y * 3) % 7 == 0)
            px[x, y] = pal["bg_alt"] if checker else pal["bg"]

    # 2. Franja de cabecera esculpida (y = 2..14) con respiro limpio antes de y=17
    for y in range(2, 15):
        for x in range(3, panel_w - 3):
            px[x, y] = pal["header_bg"]
    # Linea dorada + acento bajo cabecera (sin tocar slot 4 en y=17)
    for x in range(5, panel_w - 5):
        px[x, 14] = pal["gold_lo"]
        px[x, 15] = pal["outline"]
    if show_progress_trim:
        for x in range(18, panel_w - 18):
            px[x, 14] = pal["accent"] if (x < 34 or x > panel_w - 35) else pal["gold_mid"]
        cx = panel_w // 2
        px[cx - 2, 14] = pal["gold"]
        px[cx - 1, 14] = pal["gold_hi"]
        px[cx, 13] = pal["gold_hi"]
        px[cx, 14] = pal["gold_hi"]
        px[cx + 1, 14] = pal["gold_hi"]
        px[cx + 2, 14] = pal["gold"]

    # 2b. Bandeja interior esculpida alrededor de la zona activa de contenido (filas 1..rows-2)
    active_mid = [s for s, st in styles.items() if st != "empty" and 9 <= s < (rows - 1) * 9]
    if active_mid:
        min_c = min(s % 9 for s in active_mid)
        max_c = max(s % 9 for s in active_mid)
        min_r = min(s // 9 for s in active_mid)
        max_r = max(s // 9 for s in active_mid)
        tx0 = 7 + min_c * 18 - 2
        ty0 = 17 + min_r * 18 - 2
        tx1 = 7 + (max_c + 1) * 18 + 1
        ty1 = 17 + (max_r + 1) * 18 + 1
        for y in range(ty0, ty1 + 1):
            for x in range(tx0, tx1 + 1):
                px[x, y] = pal["tray_bg"]
        for x in range(tx0, tx1 + 1):
            px[x, ty0] = pal["outline"]
            px[x, ty1] = pal["panel_hi"]
        for y in range(ty0, ty1 + 1):
            px[tx0, y] = pal["outline"]
            px[tx1, y] = pal["panel_hi"]
        for cx, cy in ((tx0, ty0), (tx1, ty0), (tx0, ty1), (tx1, ty1)):
            px[cx, cy] = pal["gold_mid"]

    # 3. Fondo diferenciado para fila navbar (ultima fila del cofre)
    nav_y0 = 17 + (rows - 1) * 18 - 1
    nav_y1 = chest_end_y + 1
    for y in range(nav_y0, min(nav_y1, panel_h - 3)):
        for x in range(4, panel_w - 4):
            px[x, y] = pal["navbar_bg"]
    for x in range(6, panel_w - 6):
        px[x, nav_y0] = pal["panel_hi"]
        px[x, nav_y0 - 1] = pal["outline"]

    # 4. Contorno exterior 1px + bisel 3D pixel art + acento lateral
    for x in range(2, panel_w - 2):
        px[x, 0] = pal["outline"]
        px[x, panel_h - 1] = pal["outline"]
        px[x, 1] = pal["panel_hi"]
        px[x, panel_h - 2] = pal["panel_lo"]
    for y in range(2, panel_h - 2):
        px[0, y] = pal["outline"]
        px[panel_w - 1, y] = pal["outline"]
        px[1, y] = pal["panel_hi"]
        px[panel_w - 2, y] = pal["panel_lo"]
    # Pixeles de esquina interior
    for cx, cy in ((1, 1), (panel_w - 2, 1), (1, panel_h - 2), (panel_w - 2, panel_h - 2)):
        px[cx, cy] = pal["outline"]

    # Filetes dorados superiores/laterales (identidad ThunderMC)
    for x in range(8, panel_w - 8):
        px[x, 1] = pal["gold_mid"]
    for x in range(32, panel_w - 32):
        px[x, 1] = pal["gold"]
    # Barra de acento de modalidad a los lados del header
    for y in range(4, 13):
        px[3, y] = pal["accent"]
        px[4, y] = pal["accent_lo"]
        px[panel_w - 4, y] = pal["accent"]
        px[panel_w - 5, y] = pal["accent_lo"]

    # 4 remaches dorados en esquinas
    _draw_rivet(px, 2, 2, pal)
    _draw_rivet(px, panel_w - 5, 2, pal)
    _draw_rivet(px, 2, panel_h - 5, pal)
    _draw_rivet(px, panel_w - 5, panel_h - 5, pal)

    # 5. Dibujar los slots del cofre (9 x rows)
    for r in range(rows):
        for c in range(9):
            slot_idx = r * 9 + c
            default_st = "navbar" if r == rows - 1 else "normal"
            st = styles.get(slot_idx, default_st)
            _draw_slot(px, 7 + c * 18, 17 + r * 18, st, pal)

    # 6. Zona de Inventario del Jugador (3 filas + hotbar) pixel-exact
    if include_player_inv:
        div_y = chest_end_y + 4
        for x in range(7, panel_w - 7):
            px[x, div_y] = pal["outline"]
            px[x, div_y + 1] = pal["panel_hi"]
        _draw_pixel_text(img, "INVENTARIO", 32, chest_end_y + 7, (142, 134, 121, 255), pal["text_shadow"])

        inv_y0 = chest_end_y + 14
        for r in range(3):
            for c in range(9):
                _draw_slot(px, 7 + c * 18, inv_y0 + r * 18, "normal", pal)
        hotbar_y = inv_y0 + 3 * 18 + 4
        for c in range(9):
            _draw_slot(px, 7 + c * 18, hotbar_y, "normal", pal)

    # 7. Titulo pixel art grabado en la placa superior
    _draw_pixel_text(img, title, panel_w // 2, 5, pal["gold"], pal["text_shadow"])

    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True, compress_level=9)
    meta = {
        "canvas_w": 256,
        "canvas_h": 256,
        "panel_w": panel_w,
        "panel_h": panel_h,
        "chest_rows": rows,
        "grid_x": 7,
        "grid_y": 17,
        "slot_px": 18,
        "modality": modality,
        "include_player_inv": include_player_inv,
    }
    return buf.getvalue(), meta

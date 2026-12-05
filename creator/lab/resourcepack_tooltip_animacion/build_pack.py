import os
import json
import math
import zipfile
from PIL import Image

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
PACK_DIR = os.path.join(BASE_DIR, "pack")
ZIP_PATH = os.path.join(BASE_DIR, "ThunderMC_Tooltip_Navidad_Proto.zip")

TOOLTIP_DIR = os.path.join(
    PACK_DIR, "assets", "thundermc", "textures", "gui", "sprites", "tooltip"
)
FONT_TEX_DIR = os.path.join(
    PACK_DIR, "assets", "thundermc", "textures", "font"
)
FONT_JSON_DIR = os.path.join(
    PACK_DIR, "assets", "thundermc", "font"
)

os.makedirs(TOOLTIP_DIR, exist_ok=True)
os.makedirs(FONT_TEX_DIR, exist_ok=True)
os.makedirs(FONT_JSON_DIR, exist_ok=True)


def write_json(path: str, data: dict) -> None:
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)


# Fuente pixel-art 5x7 / 4x7 de alta definición para badges 22px
GLYPHS_7 = {
    "A": [
        "01110",
        "10001",
        "10001",
        "11111",
        "10001",
        "10001",
        "10001",
    ],
    "C": [
        "01111",
        "10000",
        "10000",
        "10000",
        "10000",
        "10000",
        "01111",
    ],
    "D": [
        "11110",
        "10001",
        "10001",
        "10001",
        "10001",
        "10001",
        "11110",
    ],
    "E": [
        "11111",
        "10000",
        "10000",
        "11110",
        "10000",
        "10000",
        "11111",
    ],
    "I": [
        "1111",
        "0110",
        "0110",
        "0110",
        "0110",
        "0110",
        "1111",
    ],
    "L": [
        "1000",
        "1000",
        "1000",
        "1000",
        "1000",
        "1000",
        "1111",
    ],
    "M": [
        "100001",
        "110011",
        "101101",
        "101101",
        "100001",
        "100001",
        "100001",
    ],
    "N": [
        "10001",
        "11001",
        "10101",
        "10011",
        "10001",
        "10001",
        "10001",
    ],
    "P": [
        "11110",
        "10001",
        "10001",
        "11110",
        "10000",
        "10000",
        "10000",
    ],
    "R": [
        "11110",
        "10001",
        "10001",
        "11110",
        "10100",
        "10010",
        "10001",
    ],
    "S": [
        "01111",
        "10000",
        "10000",
        "01110",
        "00001",
        "00001",
        "11110",
    ],
    "T": [
        "11111",
        "00100",
        "00100",
        "00100",
        "00100",
        "00100",
        "00100",
    ],
    "U": [
        "10001",
        "10001",
        "10001",
        "10001",
        "10001",
        "10001",
        "01110",
    ],
    "V": [
        "10001",
        "10001",
        "10001",
        "10001",
        "01010",
        "01010",
        "00100",
    ],
}


def lerp_color(c1: tuple, c2: tuple, t: float) -> tuple:
    t = max(0.0, min(1.0, t))
    return (
        int(c1[0] * (1 - t) + c2[0] * t),
        int(c1[1] * (1 - t) + c2[1] * t),
        int(c1[2] * (1 - t) + c2[2] * t),
        255,
    )


def scale_color(col: tuple, factor: float, alpha: int = 255) -> tuple:
    return (
        max(0, min(255, int(col[0] * factor))),
        max(0, min(255, int(col[1] * factor))),
        max(0, min(255, int(col[2] * factor))),
        alpha,
    )


def hsv_to_rgb(h: float, s: float, v: float) -> tuple:
    h = h % 1.0
    i = int(h * 6.0)
    f = h * 6.0 - i
    p = v * (1.0 - s)
    q = v * (1.0 - f * s)
    t = v * (1.0 - (1.0 - f) * s)
    i = i % 6
    if i == 0:
        r, g, b = v, t, p
    elif i == 1:
        r, g, b = q, v, p
    elif i == 2:
        r, g, b = p, v, t
    elif i == 3:
        r, g, b = p, q, v
    elif i == 4:
        r, g, b = t, p, v
    else:
        r, g, b = v, p, q
    return (int(r * 255), int(g * 255), int(b * 255), 255)


def build_quality_badges() -> None:
    """Genera 6 badges RPG 2x (22px alto en PNG, height:10 en pantalla) + space provider."""
    tiers = [
        ("super", "SUPER", "\uE001", (75, 253, 0), (45, 200, 20), (14, 34, 14), False),
        ("rara", "RARA", "\uE002", (0, 141, 255), (45, 215, 255), (10, 24, 44), False),
        ("epica", "EPICA", "\uE003", (180, 90, 240), (115, 42, 226), (28, 12, 44), False),
        ("mitica", "MITICA", "\uE004", (220, 32, 32), (255, 110, 45), (40, 10, 12), False),
        ("divina", "DIVINA", "\uE005", (253, 165, 0), (255, 245, 80), (42, 28, 8), False),
        ("limited", "LIMITED", "\uE006", (255, 75, 75), (84, 137, 255), (22, 16, 36), True),
    ]

    # Registrar espacio normal para evitar cuadrados rotos si alguien incluye un espacio en thundermc:badges
    providers = [
        {
            "type": "space",
            "advances": {
                " ": 4
            },
        }
    ]

    height = 22

    for key, label, char, c1, c2, bg_col, rainbow in tiers:
        text_w = sum(len(GLYPHS_7[ch][0]) * 2 for ch in label) + (len(label) - 1) * 2
        # Izquierda: 4px margen + 12px gema + 4px hueco + texto + 6px margen der
        width = 4 + 12 + 4 + text_w + 6
        img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
        px = img.load()

        # 1. Marco RPG biselado con contorno oscuro exterior y brillo metálico interior
        for y in range(height):
            for x in range(width):
                # Esquinas redondeadas 2px
                dist_corner = min(x, width - 1 - x) + min(y, height - 1 - y)
                if dist_corner < 2:
                    continue

                t = x / max(1, width - 1)
                base_b = hsv_to_rgb(t * 0.85, 0.80, 1.0) if rainbow else lerp_color(c1, c2, t)

                # Borde exterior negro (1px)
                if dist_corner == 2 or x == 0 or x == width - 1 or y == 0 or y == height - 1:
                    px[x, y] = (10, 10, 14, 255)
                # Filete metálico color calidad (2px grosor)
                elif x in (1, 2, width - 2, width - 3) or y in (1, 2, height - 2, height - 3) or dist_corner == 3:
                    if y <= 2 or x <= 2:
                        px[x, y] = scale_color(base_b, 1.25)
                    elif y >= height - 3:
                        px[x, y] = scale_color(base_b, 0.55)
                    else:
                        px[x, y] = base_b
                # Filete interior oscuro para profundidad
                elif x == 3 or x == width - 4 or y == 3 or y == height - 4:
                    px[x, y] = (14, 14, 20, 250)
                else:
                    # Fondo con degradado vertical sutil
                    v_t = (y - 4) / max(1, height - 9)
                    shade = 1.20 * (1.0 - v_t) + 0.72 * v_t
                    px[x, y] = scale_color(bg_col, shade, 248)

        # Remates brillantes en las 4 esquinas para tiers altos (DIVINA / LIMITED / MITICA)
        if key in ("divina", "limited", "mitica"):
            accent = (255, 245, 160, 255) if key != "mitica" else (255, 160, 90, 255)
            for cx, cy in [(2, 2), (width - 3, 2), (2, height - 3), (width - 3, height - 3)]:
                px[cx, cy] = accent

        # 2. Gema facetada 10x10 a la izquierda (centro x=10, y=10..11)
        gcx, gcy = 10, 10
        for dy in range(-5, 6):
            for dx in range(-5, 6):
                d = abs(dx) + abs(dy)
                if d <= 5:
                    gx, gy = gcx + dx, gcy + dy
                    if d == 5:
                        px[gx, gy] = (12, 12, 18, 255)
                    else:
                        gt = (dx + 5) / 10.0
                        g_base = hsv_to_rgb(gt, 0.75, 1.0) if rainbow else lerp_color(c1, c2, gt)
                        if dx <= -1 and dy <= -1:
                            px[gx, gy] = (255, 255, 255, 255) if d <= 2 else scale_color(g_base, 1.35)
                        elif dx >= 1 and dy >= 1:
                            px[gx, gy] = scale_color(g_base, 0.55)
                        else:
                            px[gx, gy] = g_base

        # 3. Texto 2x nítido (14px alto) con contorno oscuro completo y degradado limpio
        start_x = 20
        start_y = 4
        cur_x = start_x

        # Primera pasada: contorno oscuro 1px alrededor de cada letra (legibilidad máxima)
        for ch in label:
            glyph = GLYPHS_7[ch]
            gw = len(glyph[0]) * 2
            for gy_idx, row in enumerate(glyph):
                for gx_idx, bit in enumerate(row):
                    if bit == "1":
                        for sy in range(2):
                            for sx in range(2):
                                px_x = cur_x + gx_idx * 2 + sx
                                px_y = start_y + gy_idx * 2 + sy
                                for oy in (-1, 0, 1):
                                    for ox in (-1, 0, 1):
                                        nx, ny = px_x + ox, px_y + oy
                                        if 4 <= nx < width - 4 and 4 <= ny < height - 4:
                                            px[nx, ny] = (8, 8, 12, 240)
            cur_x += gw + 2

        # Segunda pasada: relleno blanco/gradiente de la letra
        cur_x = start_x
        for ch in label:
            glyph = GLYPHS_7[ch]
            gw = len(glyph[0]) * 2
            for gy_idx, row in enumerate(glyph):
                for gx_idx, bit in enumerate(row):
                    if bit == "1":
                        for sy in range(2):
                            for sx in range(2):
                                tx = cur_x + gx_idx * 2 + sx
                                ty = start_y + gy_idx * 2 + sy
                                ht = (tx - start_x) / max(1, text_w - 1)
                                tint = hsv_to_rgb(ht * 0.85, 0.45, 1.0) if rainbow else lerp_color(c1, c2, ht)
                                # Brillo superior en las 2 filas altas, color más vivo abajo
                                v_mix = 0.78 if gy_idx <= 2 else 0.50
                                px[tx, ty] = (
                                    int(255 * v_mix + tint[0] * (1.0 - v_mix)),
                                    int(255 * v_mix + tint[1] * (1.0 - v_mix)),
                                    int(255 * v_mix + tint[2] * (1.0 - v_mix)),
                                    255,
                                )
            cur_x += gw + 2

        tex_name = f"badge_{key}.png"
        img.save(os.path.join(FONT_TEX_DIR, tex_name))

        providers.append(
            {
                "type": "bitmap",
                "file": f"thundermc:font/{tex_name}",
                "ascent": 8,
                "height": 10,
                "chars": [char],
            }
        )

    # Icono Etiqueta RPG (\uE010) 22x22: Tag diagonal clásico con ojal dorado y centro brillante
    m_size = 22
    m_img = Image.new("RGBA", (m_size, m_size), (0, 0, 0, 0))
    m_px = m_img.load()

    OUTLINE = (12, 12, 18, 255)
    TAG_HI = (255, 226, 110, 255)
    TAG_MID = (224, 162, 34, 255)
    TAG_DARK = (146, 92, 16, 255)
    INNER_GEM = (90, 215, 255, 255)
    INNER_HI = (210, 248, 255, 255)

    # Silueta diagonal de tag: en coordenadas rotadas u = x + y, v = x - y
    # u va desde 6 (punta sup-izq) hasta 34 (base inf-der), v de -7 a +7
    for y in range(2, m_size - 1):
        for x in range(2, m_size - 1):
            u = x + y
            v = abs(x - y)
            # Forma octogonal/punta arriba-izquierda y cuadrada abajo-derecha
            in_tag = (7 <= u <= 34) and (v <= 6) and not (u < 11 and v > (u - 5))
            if in_tag:
                is_edge = (
                    u == 7
                    or u == 34
                    or v == 6
                    or (u < 11 and v == (u - 5))
                    or (u == 8 and v >= 5)
                )
                if is_edge:
                    m_px[x, y] = OUTLINE
                else:
                    # Ojal hueco arriba-izquierda en (7,7) area
                    if 6 <= x <= 8 and 6 <= y <= 8:
                        if x == 7 and y == 7:
                            m_px[x, y] = (0, 0, 0, 0)
                        else:
                            m_px[x, y] = OUTLINE
                    # Pequeña gema/marca en el centro del tag (x=12..14, y=12..14)
                    elif 12 <= x <= 14 and 12 <= y <= 14 and (abs(x - 13) + abs(y - 13) <= 1):
                        m_px[x, y] = INNER_HI if (x <= 13 and y <= 13) else INNER_GEM
                    else:
                        # Sombreado biselado: arriba-izquierda claro, abajo-derecha oscuro
                        if (x - y) < -2 or u <= 13:
                            m_px[x, y] = TAG_HI
                        elif (x - y) > 3 or u >= 30:
                            m_px[x, y] = TAG_DARK
                        else:
                            m_px[x, y] = TAG_MID

    # Pequeña anilla/cordon saliendo del ojal arriba-izquierda
    for ax, ay in ((4, 4), (5, 4), (4, 5), (5, 5), (6, 5), (5, 6)):
        m_px[ax, ay] = (210, 220, 235, 255) if (ax == 5 and ay == 5) else OUTLINE

    m_img.save(os.path.join(FONT_TEX_DIR, "icon_calidad.png"))
    providers.append(
        {
            "type": "bitmap",
            "file": "thundermc:font/icon_calidad.png",
            "ascent": 8,
            "height": 10,
            "chars": ["\uE010"],
        }
    )

    write_json(os.path.join(FONT_JSON_DIR, "badges.json"), {"providers": providers})


def build_navidad_background() -> None:
    """Fondo vanilla (#100010F0) con ligera entrada de escarcha/nieve en el borde interior (64x64, border: 14)."""
    size = 64
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()

    for y in range(5, size - 5):
        for x in range(5, size - 5):
            dist_edge = min(x - 5, size - 6 - x, y - 5, size - 6 - y)
            if dist_edge <= 3:
                frost = (4 - dist_edge) * 0.14
                r = int(16 * (1 - frost) + 255 * frost)
                g = int(2 * (1 - frost) + 48 * frost)
                b = int(4 * (1 - frost) + 56 * frost)
                px[x, y] = (r, g, b, 240)
            else:
                px[x, y] = (16, 2, 4, 240)

    edge_flakes = [
        (9, 9), (11, 10), (14, 9), (49, 9), (53, 10), (51, 12),
        (9, 52), (12, 54), (50, 53), (53, 51), (10, 26), (53, 35),
    ]
    for fx, fy in edge_flakes:
        px[fx, fy] = (220, 242, 255, 70)

    img.save(os.path.join(TOOLTIP_DIR, "navidad_background.png"))
    write_json(
        os.path.join(TOOLTIP_DIR, "navidad_background.png.mcmeta"),
        {
            "gui": {
                "scaling": {
                    "type": "nine_slice",
                    "width": 64,
                    "height": 64,
                    "border": 14,
                }
            }
        },
    )


def draw_christmas_bulb(px, size: int, cx: int, cy: int, col: tuple, glow: tuple, orientation: str = "down") -> None:
    """Dibuja una bombilla navideña clásica tipo gota con casquillo y halo cálido."""
    SOCKET = (42, 92, 48, 255)
    SOCKET_HI = (175, 145, 55, 255)
    CORE = (
        min(255, col[0] + 110),
        min(255, col[1] + 110),
        min(255, col[2] + 110),
        255,
    )

    for dy in range(-2, 3):
        for dx in range(-2, 3):
            nx, ny = cx + dx, cy + dy
            if 0 <= nx < size and 0 <= ny < size:
                if abs(dx) + abs(dy) <= 3 and px[nx, ny][3] < 90:
                    px[nx, ny] = glow

    if orientation == "down":
        px[cx, cy - 1] = SOCKET
        px[cx + 1, cy - 1] = SOCKET_HI
        for dx in (-1, 0, 1):
            px[cx + dx, cy] = col
            px[cx + dx, cy + 1] = col
        px[cx, cy + 2] = col
        px[cx, cy] = CORE
        px[cx, cy + 1] = CORE
    elif orientation == "up":
        px[cx, cy + 1] = SOCKET
        px[cx - 1, cy + 1] = SOCKET_HI
        for dx in (-1, 0, 1):
            px[cx + dx, cy] = col
            px[cx + dx, cy - 1] = col
        px[cx, cy - 2] = col
        px[cx, cy] = CORE
        px[cx, cy - 1] = CORE
    elif orientation == "left":
        px[cx + 1, cy] = SOCKET
        for dy in (-1, 0, 1):
            px[cx, cy + dy] = col
            px[cx - 1, cy + dy] = col
        px[cx - 2, cy] = col
        px[cx, cy] = CORE
        px[cx - 1, cy] = CORE
    else:
        px[cx - 1, cy] = SOCKET
        for dy in (-1, 0, 1):
            px[cx, cy + dy] = col
            px[cx + 1, cy + dy] = col
        px[cx + 2, cy] = col
        px[cx, cy] = CORE
        px[cx + 1, cy] = CORE


def build_navidad_frame() -> None:
    """Marco vanilla 64x64 (border: 14) con nieve exterior y entrada sutil de nieve interior."""
    size = 64
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()

    OUTER_DARK = (38, 2, 4, 240)
    RED_TOP = (255, 22, 32, 235)
    RED_BOT = (205, 8, 18, 235)

    SNOW_HI = (248, 252, 255, 255)
    SNOW_MID = (218, 238, 255, 255)

    WIRE = (24, 72, 32, 240)
    BULBS = [
        ((255, 42, 42, 255), (255, 50, 50, 75)),
        ((40, 225, 82, 255), (40, 225, 82, 70)),
        ((255, 205, 45, 255), (255, 205, 45, 80)),
        ((55, 195, 255, 255), (55, 195, 255, 70)),
    ]

    m0 = 5
    m1 = size - 6
    for i in range(m0, m1 + 1):
        t = (i - m0) / max(1, (m1 - m0))
        r = int(RED_TOP[0] * (1 - t) + RED_BOT[0] * t)
        g = int(RED_TOP[1] * (1 - t) + RED_BOT[1] * t)
        b = int(RED_TOP[2] * (1 - t) + RED_BOT[2] * t)
        a = int(RED_TOP[3] * (1 - t) + RED_BOT[3] * t)

        px[i, m0] = OUTER_DARK
        px[i, m1] = OUTER_DARK
        px[m0, i] = OUTER_DARK
        px[m1, i] = OUTER_DARK

        if (m0 + 1) <= i <= (m1 - 1):
            px[i, m0 + 1] = RED_TOP
            px[i, m1 - 1] = RED_BOT
            px[m0 + 1, i] = (r, g, b, a)
            px[m1 - 1, i] = (r, g, b, a)

    for x in range(4, size - 4):
        sag_t = int(round(math.sin(x * 0.35) * 0.8))
        px[x, max(3, 4 + sag_t)] = WIRE
        px[x, min(size - 4, size - 5 - sag_t)] = WIRE
    for y in range(4, size - 4):
        sag_s = int(round(math.sin(y * 0.35) * 0.8))
        px[max(3, 4 + sag_s), y] = WIRE
        px[min(size - 4, size - 5 - sag_s), y] = WIRE

    for x in range(3, size - 3):
        wave_up = 2 + int(round(1.6 * math.sin(x * 0.29) + 0.9 * math.cos(x * 0.63)))
        h_up = max(1, min(4, wave_up))
        for dy in range(h_up):
            yy = 4 - dy
            if 0 <= yy < size:
                px[x, yy] = SNOW_HI if dy >= h_up - 1 else SNOW_MID
        in_drip = int(max(0, round(1.8 * math.sin(x * 0.43 + 0.8) + 0.7 * math.cos(x * 0.77))))
        for dy in range(1, min(4, in_drip + 1)):
            yy = 5 + dy
            px[x, yy] = SNOW_MID if dy < in_drip else (168, 212, 248, 210)

    for x in range(3, size - 3):
        h_bot = max(1, min(3, 1 + int(round(1.2 * math.sin(x * 0.37 + 0.7) + 0.7 * math.cos(x * 0.71)))))
        for dy in range(h_bot):
            yy = (size - 5) + dy
            if 0 <= yy < size:
                px[x, yy] = SNOW_MID if dy == 0 else SNOW_HI
        in_bot = int(max(0, round(1.1 * math.sin(x * 0.51 + 1.3))))
        for dy in range(1, min(3, in_bot + 1)):
            px[x, (size - 6) - dy] = (185, 222, 250, 195)

    for y in range(5, size - 5):
        w_l = 1 + int(max(0, round(1.3 * math.sin(y * 0.43 + 0.4))))
        w_r = 1 + int(max(0, round(1.3 * math.cos(y * 0.39 + 1.5))))
        for dx in range(w_l):
            px[4 - dx, y] = SNOW_HI if dx == w_l - 1 else SNOW_MID
        for dx in range(w_r):
            px[(size - 5) + dx, y] = SNOW_HI if dx == w_r - 1 else SNOW_MID
        if (y * 5) % 11 < 3:
            px[6, y] = (175, 218, 250, 185)
        if (y * 7) % 13 < 3:
            px[size - 7, y] = (175, 218, 250, 185)

    bulbs = [
        (11, 4, 0, "down"),
        (29, 3, 2, "down"),
        (49, 4, 1, "down"),
        (15, 59, 3, "up"),
        (36, 60, 0, "up"),
        (52, 59, 2, "up"),
        (3, 19, 2, "left"),
        (4, 43, 1, "left"),
        (60, 23, 0, "right"),
        (59, 47, 3, "right"),
    ]
    for bx, by, idx, orient in bulbs:
        col, glow = BULBS[idx % len(BULBS)]
        draw_christmas_bulb(px, size, bx, by, col, glow, orient)

    img.save(os.path.join(TOOLTIP_DIR, "navidad_frame.png"))
    write_json(
        os.path.join(TOOLTIP_DIR, "navidad_frame.png.mcmeta"),
        {
            "gui": {
                "scaling": {
                    "type": "nine_slice",
                    "width": 64,
                    "height": 64,
                    "border": 14,
                }
            }
        },
    )


def build_pack_mcmeta() -> None:
    write_json(
        os.path.join(PACK_DIR, "pack.mcmeta"),
        {
            "pack": {
                "pack_format": 75,
                "description": "§bThunderMC §7- §cTooltip Navidad §f& §eBadges de Calidades",
            }
        },
    )


def build_zip() -> None:
    with zipfile.ZipFile(ZIP_PATH, "w", zipfile.ZIP_DEFLATED) as zf:
        for root, _, files in os.walk(PACK_DIR):
            for file in files:
                full_path = os.path.join(root, file)
                rel_path = os.path.relpath(full_path, PACK_DIR)
                zf.write(full_path, rel_path)


if __name__ == "__main__":
    build_pack_mcmeta()
    build_navidad_background()
    build_navidad_frame()
    build_quality_badges()
    build_zip()
    print("Generated pack assets and zip:", ZIP_PATH)

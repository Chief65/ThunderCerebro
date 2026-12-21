import json
import math
from pathlib import Path
from PIL import Image, ImageDraw

OUT_ROOT = Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\thunder_crates")
LAB_ROOT = Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\thunder_crates")

VALID_ANGLES = {-45.0, -22.5, 0.0, 22.5, 45.0}

# ==============================================================================
#  MOTOR TEXEL UNIFORME BLOCKBENCH 1.5 px/unidad (v9 — Estándar Phoenix Store)
#  - 1.0 unidad de modelo = 1.5 píxeles de textura (24x24 por bloque, idéntico
#    a Skeleton Crate y Demon Crate).
#  - CERO micro-píxeles HD (antes foot/cloth/lid/gem llegaban a 160x160!).
#  - CERO estiramiento UV: todos los píxeles de todo el cofre son CUADRADOS
#    y del MISMO tamaño físico exacto.
#  - Paletas cuantizadas estrictas (30-55 colores planos) + escultura heroica.
# ==============================================================================
ATLAS_W = 64
ATLAS_H = 64
TEXEL = 1.5  # píxeles por unidad de modelo (100% uniforme en todas las caras!)

# Regiones empaquetadas (x0, y0, w, h) en píxeles sobre el atlas 64x64
RECTS = {
    "body":     (0,  0,  24, 10),  # cuerpo 12x5.3u -> 18x8 px exactos
    "lid_lo":   (24, 0,  22, 8),   # bóveda inferior (c1 -> c2)
    "lid_hi":   (24, 8,  22, 8),   # bóveda superior (c2 -> c3/c4)
    "metal":    (46, 0,  18, 16),  # acero/oro mate plano con bisel limpio

    "cloth":    (0,  16, 24, 6),   # cojín terciopelo 2-3 px de alto real!
    "dark":     (0,  24, 24, 8),   # hierro/obsidiana oscura
    "gold":     (24, 16, 22, 16),  # oro escalonado Phoenix Store
    "strap":    (46, 16, 6,  16),  # cincho vertical 2 px de ancho real
    "foot":     (52, 16, 4,  4),   # pata 4x4 px EXACTOS (como Skeleton Crate!)
    "gem":      (52, 24, 4,  4),   # gema 4x4 px EXACTOS (cero micro-píxeles!)

    "sculpt_a": (0,  32, 20, 14),  # banda escultórica continua 1 (base)
    "sculpt_b": (20, 32, 20, 14),  # banda escultórica continua 2 (medio)
    "sculpt_c": (40, 32, 20, 14),  # banda escultórica continua 3 (punta)

    "portrait": (0,  48, 10, 9),   # rostro personaje 10x9 px (mismo tamaño de píxel!)
    "clasp":    (12, 48, 6,  6),   # escudo cerradura 6x6 px (Super / Rara)
    "face":     (20, 48, 14, 14),  # laterales/techo limpios del bloque de rostro
    "accent":   (34, 48, 15, 14),  # barba / punta de ala / hombrera
    "banner":   (49, 48, 15, 14),  # estandarte / ribete secundario
}


def clamp(v, lo=0, hi=255):
    return max(lo, min(hi, int(round(v))))


def paint_rect(img, name, ramp, kind, extra_ramp=None):
    """Pinta cada rectángulo del atlas a su RESOLUCIÓN REAL EXACTA (1.5 px/u) en pixel art puro."""
    ox, oy, w, h = RECTS[name]
    px = img.load()
    c0, c1, c2, c3, c4 = ramp

    def put(x, y, col):
        if 0 <= x < w and 0 <= y < h:
            px[ox + x, oy + y] = (*col, 255)

    if kind == "planks_chunky":
        # Madera estilo Skeleton Crate a 8 px de alto real: 2-3 tablones GRUESOS y legibles!
        # y=0: sombra AO bajo cornisa | y=1..2: tabla 1 | y=3: ranura | y=4..6: tabla 2 | y=7: sombra base
        for y in range(h):
            for x in range(w):
                col = c2
                if y == 0:
                    col = c0 if (x % 5 != 2) else c1
                elif y == 1:
                    col = c3 if (x % 6 in (1, 2, 3)) else c2
                elif y == 3:
                    col = c0 if (x % 7 != 3) else c1
                elif y == 4:
                    col = c3 if (x % 5 in (0, 1, 2)) else c2
                elif y == 5:
                    col = c1 if (x % 8 in (2, 3)) else c2
                elif y == 6:
                    col = c1 if (x % 4 == 0) else c2
                elif y >= 7:
                    col = c0 if (x % 3 == 0) else c1
                put(x, y, col)

    elif kind == "bricks_chunky":
        # Mampostería estilo Demon Crate a 8 px de alto real: sillares GRUESOS y limpios!
        for y in range(h):
            row = 0 if y < 4 else 1
            joints = (5, 12, 19) if row == 0 else (2, 9, 16, 22)
            for x in range(w):
                col = c2
                if y == 0:
                    col = c0
                elif y == 4 or x in joints:
                    col = c1 if not (y == 4 and x in joints) else c0
                elif y in (1, 5):
                    col = c3 if (x % 4 != 0) else c2
                elif y >= 7:
                    col = c1 if (x % 3 != 1) else c0
                elif (x in (3, 14) and y == 2) or (x in (6, 18) and y == 6):
                    col = c1
                if extra_ramp is not None and (x, y) in ((7, 2), (13, 6)):
                    col = extra_ramp[3]
                put(x, y, col)

    elif kind == "lid_lo_chunky":
        # Bóveda inferior limpia (2-3 px de altura visible): c1 abajo -> c2 arriba
        for y in range(h):
            for x in range(w):
                if y >= 5:
                    col = c0
                elif y >= 2:
                    col = c1 if (x % 7 == 0 and y == 2) else c2
                else:
                    col = c2 if (x % 5 != 2) else c3
                put(x, y, col)

    elif kind == "lid_hi_chunky":
        # Bóveda superior limpia: c2 abajo (encaja con lid_lo!) -> c3 arriba + destello c4
        for y in range(h):
            for x in range(w):
                if y == 0:
                    col = c4 if (x % 6 in (2, 3)) else c3
                elif y <= 2:
                    col = c3 if (x % 5 != 0) else c2
                else:
                    col = c2
                put(x, y, col)

    elif kind == "metal_chunky":
        # Metal mate Phoenix Store: bloque limpio c2, bisel 1px c3 arriba, 1px c1 abajo, glint mínimo!
        for y in range(h):
            for x in range(w):
                col = c2
                if y == 0:
                    col = c4 if (x in (2, 3, 10)) else c3
                elif y == 1 and x in (3, 11):
                    col = c3
                elif y >= h - 1:
                    col = c0 if (x % 4 == 0) else c1
                elif y == h - 2 and x % 3 == 0:
                    col = c1
                elif (x, y) in ((5, 4), (6, 4), (12, 7)):
                    col = c3
                elif (x, y) in ((9, 9), (10, 9), (14, 11)):
                    col = c1
                put(x, y, col)

    elif kind == "strap_chunky":
        # Cincho de 2-3 px de ancho real: borde izquierdo claro, centro c2 con remaches de 1px!
        for y in range(h):
            for x in range(w):
                if x == 0:
                    col = c3
                elif x >= w - 1:
                    col = c1
                else:
                    col = c2
                put(x, y, col)
        # Remaches discretos de 1-2px
        for ry in (3, 9, 13):
            if ry + 1 < h:
                put(1, ry, c4); put(2, ry, c3)
                put(1, ry + 1, c1); put(2, ry + 1, c0)

    elif kind == "cloth_chunky":
        # Terciopelo mate estilo base roja de Skeleton Crate (2-3 px visibles de alto!):
        # y=0 sombra profunda bajo cornisa | y=1..2 pliegue diagonal limpio en 2 tonos mate!
        for y in range(h):
            for x in range(w):
                if y == 0:
                    col = c0
                elif y == 1:
                    col = c2 if ((x % 5) in (1, 2, 3)) else c1
                elif y == 2:
                    col = c3 if ((x % 5) in (2, 3)) else (c2 if (x % 5 == 1) else c1)
                else:
                    col = c1 if ((x + y) % 4 == 0) else c0
                put(x, y, col)

    elif kind == "sculpt_flat":
        # Banda escultórica limpia de 3 tonos suaves (c_bot -> c_mid -> c_top) SIN rayas!
        c_bot, c_mid, c_top = ramp[0], ramp[1], ramp[2]
        for y in range(h):
            for x in range(w):
                if y <= 1:
                    col = c_top
                elif y <= h - 4:
                    col = c_mid if not (y == 2 and x % 4 == 1) else c_top
                else:
                    col = c_bot
                put(x, y, col)

    elif kind == "foot_4x4":
        # Pata EXACTA de 4x4 píxeles (idéntica a Skeleton Crate!): marco 1px + hueco 2x2 oscuro!
        grid = [
            (c4, c3, c3, c2),
            (c3, c0, c0, c1),
            (c2, c0, c0, c1),
            (c2, c1, c1, c0),
        ]
        for y in range(4):
            for x in range(4):
                put(x, y, grid[y][x])

    elif kind == "gem_4x4":
        # Gema facetada EXACTA de 4x4 píxeles (cero micro-píxeles!)
        grid = [
            (c2, c3, c2, c1),
            (c3, c4, c3, c2),
            (c2, c3, c2, c1),
            (c1, c2, c1, c0),
        ]
        for y in range(4):
            for x in range(4):
                put(x, y, grid[y][x])

    elif kind == "banner_px":
        # Estandarte frontal esculpido (estilo Demon Crate: borde claro + centro plano + runa 2px)
        for y in range(h):
            for x in range(w):
                if x == 0 or x == w - 1:
                    col = c1
                elif y == 0:
                    col = c3
                elif y == h - 1:
                    col = c0
                else:
                    col = c2
                if extra_ramp is not None and y in (3, 6, 9) and x in (w // 2 - 1, w // 2):
                    col = extra_ramp[3]
                put(x, y, col)

    elif kind == "dark_chunky":
        for y in range(h):
            for x in range(w):
                col = c1
                if y == 0:
                    col = c2 if (x % 4 != 0) else c1
                elif y >= h - 1:
                    col = c0
                elif (x + y * 3) % 9 == 0:
                    col = c0
                put(x, y, col)


def paint_portrait_10x9(img, theme, pals):
    """Pinta el rostro de personaje en 10x9 píxeles EXACTOS (mismo tamaño de píxel que el resto del cofre!)."""
    ox, oy, w, h = RECTS["portrait"]
    px = img.load()

    def setp(x, y, col):
        if 0 <= x < w and 0 <= y < h:
            px[ox + x, oy + y] = (*col, 255)

    def rect(x0, y0, x1, y1, col):
        for y in range(max(0, y0), min(h, y1)):
            for x in range(max(0, x0), min(w, x1)):
                px[ox + x, oy + y] = (*col, 255)

    if theme == "epica":
        fc = pals["face"]; sk = pals["socket"]; gd = pals["gold"]; ey = pals["eye"]; iv = pals["accent"]
        rect(0, 0, 10, 9, fc[2])
        # Ribete dorado superior y laterales
        rect(0, 0, 10, 1, gd[3]); setp(2, 0, gd[4]); setp(3, 0, gd[4]); setp(0, 0, gd[2]); setp(9, 0, gd[2])
        rect(0, 1, 1, 9, gd[1]); rect(9, 1, 10, 9, gd[1])
        # Interior oscuro de la capucha
        rect(1, 1, 9, 6, sk[0])
        # Cejas doradas expresivas
        setp(2, 2, gd[3]); setp(3, 2, gd[2])
        setp(6, 2, gd[2]); setp(7, 2, gd[3])
        # Ojos cian nítidos 2x2
        rect(2, 3, 4, 5, ey[2]); setp(2, 3, ey[4]); setp(3, 4, ey[1])
        rect(6, 3, 8, 5, ey[2]); setp(7, 3, ey[4]); setp(6, 4, ey[1])
        # Barba blanca-lavanda en 3 tonos discretos conectada al bloque de barba 3D inferior
        rect(1, 6, 9, 8, iv[3]); rect(2, 8, 8, 9, iv[2])
        setp(4, 6, iv[4]); setp(5, 6, iv[4]); setp(4, 7, iv[4]); setp(5, 7, iv[3])
        setp(2, 7, iv[1]); setp(7, 7, iv[1])

    elif theme == "mitica":
        fc = pals["face"]; sk = pals["socket"]; ey = pals["eye"]; iv = pals["bone"]; dk = pals["dark"]; gd = pals["gold"]
        rect(0, 0, 10, 9, fc[2])
        rect(1, 0, 9, 2, fc[3]); setp(4, 0, fc[4]); setp(5, 0, fc[4])
        rect(0, 0, 1, 9, fc[1]); rect(9, 0, 10, 9, fc[1])
        # Ceño fruncido en V
        for x, y in ((1, 2), (2, 2), (3, 2), (3, 3), (6, 2), (7, 2), (8, 2), (6, 3)):
            setp(x, y, dk[0])
        # Cuencas negras + ojos de brasa nítidos (2x1)
        rect(1, 3, 4, 5, sk[0]); rect(6, 3, 9, 5, sk[0])
        setp(2, 3, ey[4]); setp(1, 3, ey[2]); setp(2, 4, ey[1])
        setp(7, 3, ey[4]); setp(8, 3, ey[2]); setp(7, 4, ey[1])
        # Pómulos y nariz
        setp(1, 5, fc[3]); setp(8, 5, fc[3]); setp(4, 5, sk[0]); setp(5, 5, sk[0])
        # Boca oscura + colmillos gruesos de hueso
        rect(1, 6, 9, 8, sk[0])
        setp(2, 6, iv[4]); setp(2, 7, iv[2])
        setp(7, 6, iv[4]); setp(7, 7, iv[2])
        setp(4, 6, iv[3]); setp(5, 6, iv[3])
        # Mentón con remate dorado
        rect(1, 8, 9, 9, fc[1]); rect(3, 8, 7, 9, gd[2]); setp(4, 8, gd[3]); setp(5, 8, gd[3])

    elif theme == "divina":
        gd = pals["gold"]; iv = pals["face"]; sk = pals["socket"]; ey = pals["eye"]; ac = pals["gem"]
        rect(0, 0, 10, 9, iv[2])
        rect(0, 0, 10, 2, gd[2]); rect(1, 0, 9, 1, gd[3]); setp(2, 0, gd[4])
        rect(0, 0, 1, 9, gd[2]); rect(9, 0, 10, 9, gd[1]); rect(0, 8, 10, 9, gd[1])
        # Gema zafiro en la frente
        setp(4, 0, ac[4]); setp(5, 0, ac[3]); setp(4, 1, ac[2]); setp(5, 1, ac[1])
        # Visor azul profundo + puente nasal dorado
        rect(1, 2, 9, 6, sk[0])
        rect(4, 2, 6, 8, gd[2]); rect(4, 2, 5, 7, gd[3]); setp(4, 3, gd[4])
        # Ojos celestes nobles 2x2
        rect(2, 3, 4, 5, ey[2]); setp(2, 3, ey[4]); setp(3, 4, ey[1])
        rect(6, 3, 8, 5, ey[2]); setp(7, 3, ey[4]); setp(6, 4, ey[1])
        # Mejillas marfil + mentón dorado
        rect(1, 6, 4, 8, iv[3]); rect(6, 6, 9, 8, iv[2])
        rect(3, 7, 7, 9, gd[2]); setp(4, 7, gd[3]); setp(5, 7, gd[3])


def paint_clasp_6x6(img, pals):
    """Escudo de cerradura en 6x6 píxeles EXACTOS para cofres puros (Super / Rara)."""
    ox, oy, w, h = RECTS["clasp"]
    px = img.load()
    gd = pals["gold"]; dk = pals["dark"]; gm = pals["gem"]
    grid = [
        (gd[3], gd[4], gd[3], gd[3], gd[2], gd[2]),
        (gd[3], dk[0], dk[0], dk[0], dk[0], gd[1]),
        (gd[2], dk[0], gm[4], gm[3], dk[0], gd[1]),
        (gd[2], dk[0], gm[3], gm[2], dk[0], gd[1]),
        (gd[2], dk[0], dk[0], dk[0], dk[0], gd[1]),
        (gd[1], gd[1], gd[1], gd[1], gd[1], gd[0]),
    ]
    for y in range(6):
        for x in range(6):
            px[ox + x, oy + y] = (*grid[y][x], 255)


def create_uniform_atlas_64(path: Path, theme: str, pals: dict):
    img = Image.new("RGBA", (ATLAS_W, ATLAS_H), (0, 0, 0, 255))

    paint_rect(img, "body",     pals["body"],     pals.get("body_kind", "planks_chunky"), pals.get("body_top"))
    paint_rect(img, "lid_lo",   pals["lid"],      "lid_lo_chunky")
    paint_rect(img, "lid_hi",   pals["lid"],      "lid_hi_chunky")
    paint_rect(img, "metal",    pals["metal"],    "metal_chunky")

    paint_rect(img, "cloth",    pals["cloth"],    "cloth_chunky")
    paint_rect(img, "dark",     pals["dark"],     "dark_chunky")
    paint_rect(img, "gold",     pals["gold"],     "metal_chunky")
    paint_rect(img, "strap",    pals["metal"],    "strap_chunky")
    paint_rect(img, "foot",     pals["metal"],    "foot_4x4")
    paint_rect(img, "gem",      pals["gem"],      "gem_4x4")

    paint_rect(img, "sculpt_a", pals["sculpt_a"], "sculpt_flat")
    paint_rect(img, "sculpt_b", pals["sculpt_b"], "sculpt_flat")
    paint_rect(img, "sculpt_c", pals["sculpt_c"], "sculpt_flat")

    paint_portrait_10x9(img, theme, pals)
    paint_clasp_6x6(img, pals)
    paint_rect(img, "face",     pals["face"],     "metal_chunky")
    paint_rect(img, "accent",   pals["accent"],   pals.get("accent_kind", "metal_chunky"))
    paint_rect(img, "banner",   pals.get("banner", pals["cloth"]), "banner_px", pals.get("gold"))

    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    return img


def create_chunky_anim_strip(path: Path, ramp, frames=4):
    """
    Tira animada 16x64 pintada como una cuadrícula GRUESA de 4x4 píxeles lógicos
    (cada píxel lógico = 4x4 subpíxeles) para que las gemas emisivas tengan EXACTAMENTE
    el mismo tamaño de píxel grueso que el resto del cofre (CERO micro-píxeles!).
    """
    img = Image.new("RGBA", (16, 16 * frames), (0, 0, 0, 255))
    px = img.load()
    c0, c1, c2, c3, c4 = ramp
    grids = [
        [(c2, c3, c2, c1), (c3, c4, c3, c2), (c2, c3, c2, c1), (c1, c2, c1, c0)],
        [(c2, c3, c3, c1), (c3, c4, c4, c2), (c3, c3, c2, c1), (c1, c2, c2, c1)],
        [(c3, c4, c3, c2), (c4, c4, c3, c2), (c3, c3, c3, c2), (c2, c2, c2, c1)],
        [(c2, c3, c3, c1), (c3, c4, c4, c2), (c3, c3, c2, c1), (c1, c2, c2, c1)],
    ]
    for f in range(frames):
        g = grids[f]
        for gy in range(4):
            for gx in range(4):
                col = g[gy][gx]
                for dy in range(4):
                    for dx in range(4):
                        px[gx * 4 + dx, f * 16 + gy * 4 + dy] = (*col, 255)
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    with open(str(path) + ".mcmeta", "w", encoding="utf-8") as mf:
        json.dump({"animation": {"frametime": 6, "interpolate": False}}, mf, indent=2)


def uniform_uv(region_name: str, face_w: float, face_h: float, exact_fit=False):
    """
    Calcula UV estrictamente proporcional a TEXEL = 1.5 px/unidad sobre el atlas 64x64.
    1 píxel del atlas = 16.0 / 64.0 = 0.25 unidades UV.
    """
    rx, ry, rw, rh = RECTS[region_name]
    if exact_fit:
        u1 = (rx + 0.05) * 0.25
        v1 = (ry + 0.05) * 0.25
        u2 = (rx + rw - 0.05) * 0.25
        v2 = (ry + rh - 0.05) * 0.25
        return [round(u1, 3), round(v1, 3), round(u2, 3), round(v2, 3)]

    pw = max(0.8, min(rw - 0.1, face_w * TEXEL))
    ph = max(0.8, min(rh - 0.1, face_h * TEXEL))
    # Centrado horizontal, anclado arriba verticalmente (para que las sombras AO queden arriba!)
    ox = (rw - pw) * 0.5
    u1 = (rx + ox + 0.04) * 0.25
    v1 = (ry + 0.04) * 0.25
    u2 = (rx + ox + pw - 0.04) * 0.25
    v2 = (ry + ph - 0.04) * 0.25
    return [round(u1, 3), round(v1, 3), round(u2, 3), round(v2, 3)]


def box(frm, to, region="body", tex="#0", rot=None, shade=True, north_region=None, exact_fit=False):
    x1, y1, z1 = [round(float(v), 3) for v in frm]
    x2, y2, z2 = [round(float(v), 3) for v in to]
    for v in (x1, y1, z1, x2, y2, z2):
        if v < -16.0 or v > 32.0:
            raise ValueError(f"Coordenada fuera de [-16, 32]: {frm} -> {to}")
    dx, dy, dz = x2 - x1, y2 - y1, z2 - z1

    def face_uv(fname, fw, fh):
        if tex == "#1":
            return [0.25, 0.25, 15.75, 15.75]
        if fname == "north" and north_region is not None:
            return uniform_uv(north_region, fw, fh, exact_fit=True)
        return uniform_uv(region, fw, fh, exact_fit=exact_fit)

    el = {
        "from": [x1, y1, z1],
        "to": [x2, y2, z2],
        "faces": {
            "north": {"uv": face_uv("north", dx, dy), "texture": tex},
            "south": {"uv": face_uv("south", dx, dy), "texture": tex},
            "east":  {"uv": face_uv("east",  dz, dy), "texture": tex},
            "west":  {"uv": face_uv("west",  dz, dy), "texture": tex},
            "up":    {"uv": face_uv("up",    dx, dz), "texture": tex},
            "down":  {"uv": face_uv("down",  dx, dz), "texture": tex},
        }
    }
    if not shade:
        el["shade"] = False
    if rot is not None:
        angle, axis, origin = rot
        if float(angle) not in VALID_ANGLES:
            raise ValueError(f"Ángulo inválido: {angle}")
        el["rotation"] = {
            "angle": float(angle),
            "axis": axis,
            "origin": [round(float(x), 3) for x in origin],
        }
    return el


def audit_z_fighting(crate_key: str, elements: list):
    issues = 0
    axis_aligned = [(i, el) for i, el in enumerate(elements) if "rotation" not in el]

    def ov(a1, a2, b1, b2):
        return min(a2, b2) - max(a1, b1) > 0.02

    for ia in range(len(axis_aligned)):
        i, a = axis_aligned[ia]
        ax1, ay1, az1 = a["from"]; ax2, ay2, az2 = a["to"]
        for ib in range(ia + 1, len(axis_aligned)):
            j, b = axis_aligned[ib]
            bx1, by1, bz1 = b["from"]; bx2, by2, bz2 = b["to"]
            if ov(ay1, ay2, by1, by2) and ov(az1, az2, bz1, bz2) and (abs(ax1 - bx1) < 0.02 or abs(ax2 - bx2) < 0.02):
                print(f"  [ZF-X] {crate_key}: #{i} {a['from']}..{a['to']} vs #{j} {b['from']}..{b['to']}")
                issues += 1
            if ov(ax1, ax2, bx1, bx2) and ov(az1, az2, bz1, bz2) and (abs(ay1 - by1) < 0.02 or abs(ay2 - by2) < 0.02):
                print(f"  [ZF-Y] {crate_key}: #{i} {a['from']}..{a['to']} vs #{j} {b['from']}..{b['to']}")
                issues += 1
            if ov(ax1, ax2, bx1, bx2) and ov(ay1, ay2, by1, by2) and (abs(az1 - bz1) < 0.02 or abs(az2 - bz2) < 0.02):
                print(f"  [ZF-Z] {crate_key}: #{i} {a['from']}..{a['to']} vs #{j} {b['from']}..{b['to']}")
                issues += 1
    return issues


# ==============================================================================
#  CHASIS MONOLÍTICO HEROICO (TEXELS 100% UNIFORMES 1.5 px/u)
# ==============================================================================
def build_hero_chassis(include_vault_lid=True, side_style="ribbed_armor", corner_claws=False):
    e = []
    # 1. Cuatro patas robustas 2.4x2.2u (exactamente 4x4 píxeles estilo Skeleton Crate!)
    for x in (0.9, 12.7):
        for z in (2.5, 11.1):
            e.append(box([x, 0.35, z], [x + 2.4, 1.25, z + 2.4], "metal"))
            e.append(box([x + 0.15, 1.25, z + 0.15], [x + 2.25, 3.10, z + 2.25], "foot", exact_fit=True))

    # Garras/esquineros diagonales a ±45° estilo Demon Crate (opcional para Mítica/Divina/Rara)
    if corner_claws:
        for sx, cx in ((-1, 1.3), (1, 14.7)):
            for sz, cz in ((-1, 3.0), (1, 13.0)):
                e.append(box([cx - 0.8, 0.45, cz - 0.8], [cx + 0.8, 2.25, cz + 0.8], "gold",
                             rot=(45.0, "y", [cx, 1.35, cz])))

    # 2. Pedestal continuo + terciopelo mate (1.4u = 2px gruesos!)
    e.append(box([3.15, 1.20, 3.30], [12.85, 1.85, 12.70], "metal"))
    e.append(box([2.20, 1.85, 3.45], [13.80, 3.05, 12.55], "cloth"))
    e.append(box([1.45, 3.05, 3.05], [14.55, 3.65, 12.95], "dark"))

    # 3. Cuerpo principal macizo (12.0 x 5.2u -> 18x8 píxeles exactos!)
    e.append(box([2.0, 3.65, 3.60], [14.0, 8.85, 12.40], "body"))

    # 4. Cuatro columnas continuas de esquina
    for x in (1.60, 13.15):
        for z in (3.20, 11.55):
            e.append(box([x, 3.55, z], [x + 1.25, 9.14, z + 1.25], "metal"))

    # 5. Línea de apertura fina y sobria
    e.append(box([2.30, 8.85, 3.90], [13.70, 9.20, 12.10], "dark"))

    # 6. Dos cinchos metálicos verticales continuos (encuadran la cara/cerradura!)
    for x in (3.95, 10.85):
        e.append(box([x, 3.60, 3.28], [x + 1.20, 9.12, 12.72], "strap"))

    # 7. Costados esculpidos al ras (Estilo Skeleton Crate 3-capas o escudo compacto)
    if side_style == "ribbed_armor":
        # Armadura lateral escalonada con 3 costillas metálicas al ras (inspiración directa Skeleton Crate!)
        for side, ox, ang in (("L", 2.15, 22.5), ("R", 13.85, -22.5)):
            x1 = 0.70 if side == "L" else 13.85
            x2 = 2.15 if side == "L" else 15.30
            e.append(box([x1, 4.3, 4.6], [x2, 9.5, 11.4], "metal", rot=(ang, "z", [ox, 4.6, 8.0])))
            # Núcleo oscuro hundido
            ix1 = 1.05 if side == "L" else 13.65
            ix2 = 2.35 if side == "L" else 14.95
            e.append(box([ix1, 5.0, 5.4], [ix2, 8.8, 10.6], "dark", rot=(ang, "z", [ox, 4.6, 8.0])))
            # Tres costillas en relieve en la cresta superior de la mejilla (como Skeleton Crate!)
            rx1 = 0.35 if side == "L" else 13.85
            rx2 = 2.15 if side == "L" else 15.65
            e.append(box([rx1, 8.7, 4.7], [rx2, 9.8, 6.4], "metal", rot=(ang, "z", [ox, 4.6, 8.0])))
            e.append(box([rx1, 8.8, 7.1], [rx2, 9.9, 8.9], "accent", rot=(ang, "z", [ox, 4.6, 8.0])))
            e.append(box([rx1, 8.7, 9.6], [rx2, 9.8, 11.3], "metal", rot=(ang, "z", [ox, 4.6, 8.0])))
    elif side_style == "cloak_mantle":
        # Hombreras de capa esculpidas en 2 niveles para el Mago Arcano
        e.append(box([0.90, 5.4, 4.8], [2.10, 8.9, 11.2], "sculpt_a"))
        e.append(box([0.55, 6.2, 5.8], [1.20, 8.3, 10.2], "gold"))
        e.append(box([13.90, 5.4, 4.8], [15.10, 8.9, 11.2], "sculpt_a"))
        e.append(box([14.80, 6.2, 5.8], [15.45, 8.3, 10.2], "gold"))
    elif side_style == "vault_handles":
        # Escudos/asas de bóveda macizos para Cofre Super
        e.append(box([1.05, 5.0, 4.9], [2.10, 8.4, 11.1], "dark"))
        e.append(box([0.65, 5.6, 5.7], [1.25, 7.8, 10.3], "gold"))
        e.append(box([13.90, 5.0, 4.9], [14.95, 8.4, 11.1], "dark"))
        e.append(box([14.75, 5.6, 5.7], [15.35, 7.8, 10.3], "gold"))

    # 8. Bóveda superior monolítica en 3 tramos continuos
    if include_vault_lid:
        e.append(box([1.55, 9.20, 3.15], [14.45, 10.15, 12.85], "metal"))
        e.append(box([2.00, 10.15, 3.80], [14.00, 11.55, 12.20], "lid_lo"))
        e.append(box([2.50, 11.55, 4.70], [13.50, 12.60, 11.30], "lid_hi"))
        e.append(box([3.10, 12.60, 5.80], [12.90, 13.30, 10.20], "lid_hi"))

        for x in (3.95, 10.85):
            e.append(box([x, 9.12, 3.00], [x + 1.20, 10.30, 13.00], "strap"))
            e.append(box([x, 10.30, 3.65], [x + 1.20, 11.70, 12.35], "strap"))
            e.append(box([x, 11.70, 4.55], [x + 1.20, 12.75, 11.45], "strap"))
            e.append(box([x, 12.75, 5.65], [x + 1.20, 13.45, 10.35], "strap"))

    # 9. Bisagras traseras sólidas
    for x in (3.85, 10.75):
        e.append(box([x, 8.10, 12.72], [x + 1.40, 10.00, 13.25], "metal"))

    return e


# ------------------------------------------------------------------------------
# 1. SUPER — Cofre del Tesoro Esmeralda (Cofre Puro Heroico)
#    Cierre vertical dorado 3-capas + emblema de llave/corona dorada esculpida
#    en la cima (inspirado en el remate icónico superior de Skeleton Crate!).
# ------------------------------------------------------------------------------
def build_crate_super():
    e = build_hero_chassis(include_vault_lid=True, side_style="vault_handles", corner_claws=False)
    # Cierre escultórico que puentea cornisa y cuerpo
    e.append(box([6.2, 8.95, 2.70], [9.8, 10.45, 3.70], "gold"))
    e.append(box([5.9, 5.55, 2.50], [10.1, 8.95, 3.70], "gold", north_region="clasp"))
    e.append(box([7.0, 6.55, 2.18], [9.0, 8.15, 2.54], "gem", tex="#1", shade=False))

    # Emblema superior en corona dorada con gema esmeralda engarzada y aletas laterales
    e.append(box([5.3, 13.20, 6.40], [10.7, 13.95, 9.60], "gold"))
    e.append(box([5.7, 13.95, 7.10], [6.8, 15.10, 8.90], "gold"))
    e.append(box([9.2, 13.95, 7.10], [10.3, 15.10, 8.90], "gold"))
    e.append(box([6.9, 13.90, 6.90], [9.1, 15.90, 9.10], "gem", tex="#1", rot=(45.0, "y", [8.0, 14.9, 8.0]), shade=False))
    return e


# ------------------------------------------------------------------------------
# 2. RARA — Cofre Glaciar Zafiro (Cofre Puro Heroico)
#    Esquineros de acero + costillas blindadas + corona de 3 agujas de cristal
#    enraizadas profundamente en el lomo de la bóveda.
# ------------------------------------------------------------------------------
def build_crate_rara():
    e = build_hero_chassis(include_vault_lid=True, side_style="ribbed_armor", corner_claws=True)
    # Cierre romboidal dorado puenteando cornisa y cuerpo
    e.append(box([6.4, 8.90, 2.75], [9.6, 10.45, 3.70], "gold"))
    e.append(box([6.1, 5.75, 2.42], [9.9, 9.55, 3.55], "gold", rot=(45.0, "z", [8.0, 7.65, 2.95])))
    e.append(box([7.0, 6.65, 2.08], [9.0, 8.65, 2.48], "gem", tex="#1", rot=(45.0, "z", [8.0, 7.65, 2.28]), shade=False))

    # Corona de 3 cristales zafiro-hielo emergiendo desde un engaste metálico central
    e.append(box([5.2, 13.15, 6.20], [10.8, 13.95, 9.80], "gold"))
    e.append(box([6.9, 13.80, 6.90], [9.1, 16.50, 9.10], "gem", tex="#1", rot=(45.0, "y", [8.0, 15.1, 8.0]), shade=False))
    e.append(box([5.1, 13.10, 7.05], [6.8, 15.50, 8.95], "sculpt_b", rot=(22.5, "z", [6.5, 13.4, 8.0])))
    e.append(box([9.2, 13.10, 7.05], [10.9, 15.50, 8.95], "sculpt_b", rot=(-22.5, "z", [9.5, 13.4, 8.0])))
    # Cristales empotrados en los hombros
    e.append(box([0.5, 9.6, 6.7], [2.1, 12.1, 9.3], "sculpt_c", rot=(22.5, "z", [2.1, 9.7, 8.0])))
    e.append(box([13.9, 9.6, 6.7], [15.5, 12.1, 9.3], "sculpt_c", rot=(-22.5, "z", [13.9, 9.7, 8.0])))
    return e


# ------------------------------------------------------------------------------
# 3. ÉPICA — Cofre-Personaje Mago Arcano (Silueta Icónica)
#    Sombrero de mago curvo y dramático como tapa monolítica + orbe arcano
#    colgando de la punta doblada + barba cascada hasta la base.
# ------------------------------------------------------------------------------
def build_crate_epica():
    e = build_hero_chassis(include_vault_lid=False, side_style="cloak_mantle", corner_claws=False)

    # Rostro encapuchado 10x9 px exactos encajado entre los 2 cinchos dorados!
    e.append(box([5.00, 4.95, 2.50], [11.00, 9.20, 3.85], "face", north_region="portrait"))
    # Barba esculpida cayendo en 2 niveles sobre el zócalo
    e.append(box([5.85, 3.70, 2.40], [10.15, 4.95, 3.60], "accent"))
    e.append(box([6.75, 2.65, 2.50], [9.25, 3.70, 3.50], "accent"))

    # SOMBRERO DE MAGO = TAPA MONOLÍTICA
    e.append(box([0.7, 9.20, 2.1], [15.3, 10.30, 13.9], "sculpt_a"))
    e.append(box([1.15, 10.30, 2.55], [14.85, 10.85, 13.45], "gold"))

    # Cinta dorada + hebilla rúnica emisiva
    e.append(box([2.4, 10.85, 3.6], [13.6, 12.25, 12.4], "gold"))
    e.append(box([6.6, 10.75, 3.15], [9.4, 12.40, 3.72], "gold"))
    e.append(box([7.15, 11.10, 2.90], [8.85, 12.05, 3.20], "gem", tex="#1", shade=False))

    # Cono torcido dramático en 6 niveles continuos (sculpt_a -> b -> c) + orbe arcano colgante!
    e.append(box([3.0, 12.25, 4.2], [13.0, 14.00, 11.8], "sculpt_a"))
    e.append(box([4.0, 14.00, 5.0], [12.0, 15.65, 11.0], "sculpt_b"))
    e.append(box([5.1, 15.65, 5.8], [11.1, 17.20, 10.2], "sculpt_b"))
    e.append(box([6.5, 17.20, 6.6], [10.7, 18.55, 9.4], "sculpt_c"))
    e.append(box([8.4, 17.85, 7.0], [11.9, 19.20, 9.0], "sculpt_c"))
    e.append(box([10.9, 16.90, 7.45], [12.2, 17.90, 8.55], "gold"))
    # Orbe arcano brillante colgando de la punta del sombrero!
    e.append(box([10.85, 15.35, 7.35], [12.25, 16.75, 8.65], "gem", tex="#1", rot=(45.0, "y", [11.55, 16.05, 8.0]), shade=False))
    return e


# ------------------------------------------------------------------------------
# 4. MÍTICA — Cofre-Personaje Demonio de la Forja (Rivalizando con Skeleton Crate!)
#    Costillas blindadas de 3 nervios, rostro demoníaco esculpido con ceño
#    saliente + colmillos 3D integrados + CUERNOS GRANDES CURVOS DE 7 TRAMOS
#    que abrazan la bóveda en 3D y se curvan dramáticamente hacia adentro!
# ------------------------------------------------------------------------------
def build_crate_mitica():
    e = build_hero_chassis(include_vault_lid=True, side_style="ribbed_armor", corner_claws=True)

    # Máscara demoníaca encajada entre los 2 cinchos + ceño metálico + mandíbula anclada
    e.append(box([5.00, 4.60, 2.20], [11.00, 9.85, 3.85], "face", north_region="portrait"))
    e.append(box([4.65, 9.55, 1.98], [11.35, 10.50, 3.55], "metal"))
    e.append(box([5.60, 3.62, 2.50], [10.40, 4.60, 3.65], "dark"))

    # CUERNOS DEMONÍACOS HEROICOS (7 segmentos por lado en curva 3D envolvente, estilo Skeleton Crate!)
    # Izquierdo: nace grueso en la sien -> sale ancho -> sube arqueado hacia atrás -> se curva y afila hacia adentro!
    e.append(box([3.00, 8.55, 2.30], [5.04, 10.28, 3.78], "sculpt_a"))
    e.append(box([1.45, 9.35, 2.65], [3.40, 11.20, 4.05], "sculpt_a"))
    e.append(box([0.25, 10.55, 3.15], [2.10, 12.60, 4.45], "sculpt_b"))
    e.append(box([-0.25, 12.05, 3.70], [1.45, 14.20, 4.90], "sculpt_b"))
    e.append(box([0.25, 13.75, 4.20], [1.75, 15.65, 5.25], "sculpt_c"))
    e.append(box([1.15, 15.20, 4.55], [2.45, 16.80, 5.45], "sculpt_c"))
    e.append(box([2.10, 16.35, 4.80], [3.05, 17.55, 5.55], "sculpt_c"))

    # Derecho (espejo exacto)
    e.append(box([10.96, 8.55, 2.30], [13.00, 10.28, 3.78], "sculpt_a"))
    e.append(box([12.60, 9.35, 2.65], [14.55, 11.20, 4.05], "sculpt_a"))
    e.append(box([13.90, 10.55, 3.15], [15.75, 12.60, 4.45], "sculpt_b"))
    e.append(box([14.55, 12.05, 3.70], [16.25, 14.20, 4.90], "sculpt_b"))
    e.append(box([14.25, 13.75, 4.20], [15.75, 15.65, 5.25], "sculpt_c"))
    e.append(box([13.55, 15.20, 4.55], [14.85, 16.80, 5.45], "sculpt_c"))
    e.append(box([12.95, 16.35, 4.80], [13.90, 17.55, 5.55], "sculpt_c"))

    # Corona de hierro forjado en la bóveda con núcleo de brasa engarzado
    e.append(box([5.7, 13.20, 6.40], [10.3, 13.95, 9.60], "metal"))
    e.append(box([6.9, 13.70, 6.90], [9.1, 15.75, 9.10], "gem", tex="#1", rot=(45.0, "y", [8.0, 14.7, 8.0]), shade=False))
    return e


# ------------------------------------------------------------------------------
# 5. DIVINA — Cofre-Personaje Guardián Celestial (Relicario Alado Heroico)
#    Yelmo dorado + estandarte azul real cayendo hasta la base (estilo Demon Crate!),
#    ALAS HEROICAS EN ABANICO DE 2 CAPAS SIN HUECOS y corona solar con halo.
# ------------------------------------------------------------------------------
def build_crate_divina():
    e = build_hero_chassis(include_vault_lid=True, side_style="none", corner_claws=True)

    # Yelmo celestial encajado entre los cinchos dorados + cresta alta + estandarte real cayendo a la base!
    e.append(box([5.00, 4.95, 2.25], [11.00, 9.95, 3.85], "gold", north_region="portrait"))
    e.append(box([6.85, 9.95, 2.50], [9.15, 11.40, 4.30], "gold"))
    # Estandarte azul real drapeado que une el yelmo con el pedestal inferior (como Demon Crate!)
    e.append(box([6.10, 2.25, 2.55], [9.90, 4.95, 3.55], "banner"))
    e.append(box([6.70, 1.45, 2.65], [9.30, 2.25, 3.45], "gold"))

    # ALAS ANGELICALES HEROICAS EN ABANICO MACIZO CONTINUO (CERO HUECOS ENTRE PLUMAS!)
    # Izquierda
    e.append(box([-0.1, 7.4, 6.5], [2.2, 10.4, 9.5], "gold"))          # hombrera dorada anclada al cuerpo
    e.append(box([-2.2, 8.2, 6.7], [0.3, 11.8, 9.3], "sculpt_a"))      # raíz del ala
    e.append(box([-4.4, 9.4, 6.85], [-1.7, 13.3, 9.15], "sculpt_b"))   # arco principal
    e.append(box([-6.4, 11.0, 7.0], [-3.8, 14.9, 9.0], "sculpt_c"))    # punta superior heroica en oro-perla
    e.append(box([-4.9, 13.8, 7.15], [-2.8, 16.0, 8.85], "sculpt_c"))  # remate elevado del ala
    e.append(box([-3.5, 6.8, 6.95], [-0.5, 8.7, 9.05], "sculpt_b"))    # capa media pegada abajo
    e.append(box([-1.8, 5.4, 7.10], [0.8, 7.1, 8.90], "accent"))       # remate zafiro-celeste

    # Derecha (espejo exacto)
    e.append(box([13.8, 7.4, 6.5], [16.1, 10.4, 9.5], "gold"))
    e.append(box([15.7, 8.2, 6.7], [18.2, 11.8, 9.3], "sculpt_a"))
    e.append(box([17.7, 9.4, 6.85], [20.4, 13.3, 9.15], "sculpt_b"))
    e.append(box([19.8, 11.0, 7.0], [22.4, 14.9, 9.0], "sculpt_c"))
    e.append(box([18.8, 13.8, 7.15], [20.9, 16.0, 8.85], "sculpt_c"))
    e.append(box([16.5, 6.8, 6.95], [19.5, 8.7, 9.05], "sculpt_b"))
    e.append(box([15.2, 5.4, 7.10], [17.8, 7.1, 8.90], "accent"))

    # Corona celestial + núcleo brillante + halo solar compacto bien enmarcado
    e.append(box([5.4, 13.20, 6.00], [10.6, 14.05, 10.00], "gold"))
    e.append(box([6.9, 13.90, 6.90], [9.1, 15.85, 9.10], "gem", tex="#1", rot=(45.0, "y", [8.0, 14.85, 8.0]), shade=False))
    e.append(box([4.1, 16.25, 4.85], [11.9, 17.15, 5.80], "gold"))
    e.append(box([4.1, 16.25, 10.20], [11.9, 17.15, 11.15], "gold"))
    e.append(box([4.1, 16.25, 5.80], [5.05, 17.15, 10.20], "gold"))
    e.append(box([10.95, 16.25, 5.80], [11.9, 17.15, 10.20], "gold"))
    return e


def standard_display():
    return {
        "fixed":  {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "gui":    {"rotation": [28, 218, 0], "translation": [0, -0.5, 0], "scale": [0.64, 0.64, 0.64]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2.5, 0], "scale": [0.55, 0.55, 0.55]},
        "head":   {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "thirdperson_righthand": {"rotation": [60, 45, 0], "translation": [0, 2.0, 0], "scale": [0.42, 0.42, 0.42]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 1.0, 0], "scale": [0.45, 0.45, 0.45]},
    }


def save_model(crate_key: str, elements: list):
    model = {
        "credit": "ThunderStudios — ThunderMC 3D Crates v9 (Uniform 1.5px/u Heroic Pixel Art)",
        "texture_size": [ATLAS_W, ATLAS_H],
        "textures": {
            "0": f"thunder_crates:item/{crate_key}",
            "1": f"thunder_crates:item/{crate_key}_anim",
            "particle": f"thunder_crates:item/{crate_key}",
        },
        "elements": elements,
        "display": standard_display(),
    }
    out_path = OUT_ROOT / "models" / "item" / f"{crate_key}.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    return model


def rotate_point(pt, angle_deg, axis, origin):
    x, y, z = pt[0] - origin[0], pt[1] - origin[1], pt[2] - origin[2]
    rad = math.radians(angle_deg)
    c, s = math.cos(rad), math.sin(rad)
    if axis == "x":
        ny, nz = y * c - z * s, y * s + z * c
        nx = x
    elif axis == "y":
        nx, nz = x * c + z * s, -x * s + z * c
        ny = y
    else:
        nx, ny = x * c - y * s, x * s + y * c
        nz = z
    return (nx + origin[0], ny + origin[1], nz + origin[2])


def render_preview_clean(elements, atlas_img, anim_img, width=380, height=380, title="", yaw_deg=-26, pitch_deg=-18):
    img = Image.new("RGBA", (width, height), (225, 226, 230, 255))
    px = img.load()
    zbuf = [[-1e9] * width for _ in range(height)]

    yaw = math.radians(yaw_deg)
    pitch = math.radians(pitch_deg)
    cy, sy = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(pitch), math.sin(pitch)
    scale = 9.0
    cx, cy_scr = width * 0.5, height * 0.66

    def project(p):
        x, y, z = p[0] - 8.0, p[1] - 8.5, p[2] - 8.0
        rx = x * cy - z * sy
        rz = x * sy + z * cy
        ry = y * cp - rz * sp
        rz2 = y * sp + rz * cp
        return (cx + rx * scale, cy_scr - ry * scale, -rz2)

    face_defs = [
        ("north", (3, 2, 1, 0), 0.98),
        ("south", (6, 7, 4, 5), 0.72),
        ("west",  (7, 3, 0, 4), 0.80),
        ("east",  (2, 6, 5, 1), 0.86),
        ("up",    (7, 6, 2, 3), 1.00),
        ("down",  (0, 1, 5, 4), 0.55),
    ]

    def raster_tri(v0, v1, v2, tex_img, shade_mul):
        minx = max(0, int(math.floor(min(v0[0], v1[0], v2[0]))))
        maxx = min(width - 1, int(math.ceil(max(v0[0], v1[0], v2[0]))))
        miny = max(0, int(math.floor(min(v0[1], v1[1], v2[1]))))
        maxy = min(height - 1, int(math.ceil(max(v0[1], v1[1], v2[1]))))
        denom = (v1[1] - v2[1]) * (v0[0] - v2[0]) + (v2[0] - v1[0]) * (v0[1] - v2[1])
        if abs(denom) < 1e-6: return
        inv_d = 1.0 / denom
        tw, th = tex_img.size
        tpx = tex_img.load()
        for py in range(miny, maxy + 1):
            for px_i in range(minx, maxx + 1):
                w0 = ((v1[1] - v2[1]) * (px_i - v2[0]) + (v2[0] - v1[0]) * (py - v2[1])) * inv_d
                if w0 < -1e-4: continue
                w1 = ((v2[1] - v0[1]) * (px_i - v2[0]) + (v0[0] - v2[0]) * (py - v2[1])) * inv_d
                if w1 < -1e-4: continue
                w2 = 1.0 - w0 - w1
                if w2 < -1e-4: continue
                depth = w0 * v0[2] + w1 * v1[2] + w2 * v2[2]
                if depth <= zbuf[py][px_i]: continue
                u = w0 * v0[3] + w1 * v1[3] + w2 * v2[3]
                v = w0 * v0[4] + w1 * v1[4] + w2 * v2[4]
                ix = max(0, min(tw - 1, int(u * tw)))
                iy = max(0, min(th - 1, int(v * th)))
                rgba = tpx[ix, iy]
                zbuf[py][px_i] = depth
                px[px_i, py] = (clamp(rgba[0] * shade_mul), clamp(rgba[1] * shade_mul), clamp(rgba[2] * shade_mul), 255)

    for el in elements:
        x1, y1, z1 = el["from"]
        x2, y2, z2 = el["to"]
        verts = [
            (x1, y1, z1), (x2, y1, z1), (x2, y2, z1), (x1, y2, z1),
            (x1, y1, z2), (x2, y1, z2), (x2, y2, z2), (x1, y2, z2),
        ]
        if "rotation" in el:
            r = el["rotation"]
            verts = [rotate_point(v, r["angle"], r["axis"], r["origin"]) for v in verts]
        proj = [project(v) for v in verts]
        is_emissive = (el.get("shade", True) is False)

        for fname, idxs, sm in face_defs:
            fd = el["faces"][fname]
            tex_key = fd["texture"]
            tex_img = atlas_img if tex_key == "#0" else anim_img
            uv = fd["uv"]
            u1, v1, u2, v2 = uv[0] / 16.0, uv[1] / 16.0, uv[2] / 16.0, uv[3] / 16.0
            if tex_key == "#1":
                v1 *= (1.0 / 4.0)
                v2 *= (1.0 / 4.0)
            uvs = [(u1, v1), (u2, v1), (u2, v2), (u1, v2)]
            quad = [(proj[idxs[k]][0], proj[idxs[k]][1], proj[idxs[k]][2], uvs[k][0], uvs[k][1]) for k in range(4)]
            mul = 1.04 if is_emissive else sm
            raster_tri(quad[0], quad[1], quad[2], tex_img, mul)
            raster_tri(quad[0], quad[2], quad[3], tex_img, mul)

    draw = ImageDraw.Draw(img)
    draw.text((12, 10), title, fill=(30, 32, 40, 255))
    return img


def main():
    # Paletas discretas estilo Phoenix Store (60-30-10)
    STEEL_PHOENIX = ((44, 48, 60),  (68, 74, 90),   (104, 112, 130), (146, 156, 174), (190, 200, 214))
    SILVER_COOL   = ((54, 62, 82),  (86, 98, 122),  (132, 146, 170), (178, 192, 212), (220, 232, 244))
    GOLD_PHOENIX  = ((132, 68, 24), (178, 108, 34), (222, 166, 46),  (246, 212, 86),  (252, 242, 156))
    DARK_SLATE    = ((22, 20, 30),  (36, 34, 48),   (54, 52, 70),    (76, 74, 94),    (102, 100, 122))
    WOOD_OAK      = ((46, 26, 20),  (74, 44, 30),   (106, 66, 44),   (138, 92, 60),   (170, 122, 82))
    WOOD_CHARRED  = ((32, 18, 20),  (54, 30, 28),   (80, 46, 38),    (108, 66, 52),   (138, 90, 70))
    BONE_WARM     = ((96, 84, 66),  (140, 126, 98), (186, 172, 138), (222, 210, 174), (244, 236, 206))

    specs = [
        ("crate_super", "super", "SUPER - Cofre Esmeralda v9", build_crate_super, {
            "body_kind": "planks_chunky",
            "body":      WOOD_OAK,
            "lid":       ((18, 46, 42), (28, 76, 50), (46, 118, 62), (82, 162, 82), (138, 204, 114)),
            "metal":     STEEL_PHOENIX,
            "dark":      DARK_SLATE,
            "cloth":     ((14, 38, 38), (22, 64, 48), (36, 98, 60), (62, 138, 76), (104, 176, 104)),
            "gold":      GOLD_PHOENIX,
            "accent":    GOLD_PHOENIX,
            "sculpt_a":  ((28, 76, 50), (46, 118, 62), (82, 162, 82), (82, 162, 82), (82, 162, 82)),
            "sculpt_b":  ((46, 118, 62), (82, 162, 82), (138, 204, 114), (138, 204, 114), (138, 204, 114)),
            "sculpt_c":  ((82, 162, 82), (138, 204, 114), (194, 240, 168), (194, 240, 168), (194, 240, 168)),
            "face":      WOOD_OAK,
            "socket":    DARK_SLATE,
            "gem":       ((18, 74, 52), (34, 134, 66), (68, 196, 88), (136, 234, 132), (212, 250, 198)),
        }, ((18, 74, 52), (34, 134, 66), (68, 196, 88), (136, 234, 132), (212, 250, 198))),

        ("crate_rara", "rara", "RARA - Cofre Zafiro v9", build_crate_rara, {
            "body_kind": "bricks_chunky",
            "body":      ((22, 28, 54), (34, 48, 86), (52, 76, 124), (78, 112, 164), (116, 154, 204)),
            "body_top":  ((36, 116, 174), (62, 162, 214), (108, 202, 240), (170, 230, 250), (222, 248, 255)),
            "lid":       ((20, 36, 72), (32, 62, 116), (50, 100, 164), (86, 148, 206), (140, 196, 236)),
            "metal":     SILVER_COOL,
            "dark":      ((18, 22, 38), (30, 38, 62), (46, 60, 92), (68, 86, 124), (96, 116, 156)),
            "cloth":     ((14, 38, 64), (22, 68, 106), (34, 108, 148), (62, 152, 188), (116, 196, 222)),
            "gold":      ((124, 90, 34), (168, 130, 56), (210, 176, 92), (236, 214, 144), (250, 242, 200)),
            "accent":    ((34, 86, 142), (56, 136, 194), (98, 186, 230), (162, 224, 246), (220, 246, 255)),
            "sculpt_a":  ((26, 60, 120), (42, 102, 170), (74, 154, 214), (74, 154, 214), (74, 154, 214)),
            "sculpt_b":  ((42, 102, 170), (74, 154, 214), (132, 204, 242), (132, 204, 242), (132, 204, 242)),
            "sculpt_c":  ((74, 154, 214), (132, 204, 242), (206, 242, 254), (206, 242, 254), (206, 242, 254)),
            "face":      ((22, 28, 54), (34, 48, 86), (52, 76, 124), (78, 112, 164), (116, 154, 204)),
            "socket":    ((14, 18, 34), (24, 32, 54), (38, 50, 80), (56, 74, 110), (80, 102, 142)),
            "gem":       ((22, 76, 152), (42, 136, 206), (86, 192, 238), (158, 228, 250), (222, 248, 255)),
        }, ((22, 76, 152), (42, 136, 206), (86, 192, 238), (158, 228, 250), (222, 248, 255))),

        ("crate_epica", "epica", "EPICA - Mago Arcano v9", build_crate_epica, {
            "body_kind": "bricks_chunky",
            "body":      ((26, 22, 38), (42, 36, 62), (62, 54, 90), (88, 78, 122), (120, 110, 154)),
            "lid":       ((32, 22, 56), (54, 36, 92), (82, 54, 134), (118, 82, 174), (158, 120, 210)),
            "metal":     GOLD_PHOENIX,
            "dark":      DARK_SLATE,
            "cloth":     ((52, 16, 52), (88, 26, 78), (132, 42, 108), (176, 72, 144), (214, 122, 184)),
            "gold":      GOLD_PHOENIX,
            "accent":    ((116, 112, 138), (154, 150, 174), (196, 194, 210), (226, 226, 236), (246, 246, 252)),
            "sculpt_a":  ((32, 22, 66), (56, 36, 112), (88, 54, 154), (88, 54, 154), (88, 54, 154)),
            "sculpt_b":  ((88, 54, 154), (124, 72, 186), (162, 98, 210), (162, 98, 210), (162, 98, 210)),
            "sculpt_c":  ((162, 98, 210), (196, 134, 228), (228, 182, 246), (228, 182, 246), (228, 182, 246)),
            "face":      ((32, 22, 58), (54, 36, 96), (82, 56, 138), (116, 84, 176), (156, 122, 210)),
            "socket":    ((14, 10, 24), (24, 18, 40), (38, 30, 62), (56, 44, 88), (78, 64, 118)),
            "eye":       ((24, 86, 142), (44, 148, 198), (92, 206, 236), (164, 236, 248), (226, 250, 255)),
            "gem":       ((24, 86, 142), (44, 148, 198), (92, 206, 236), (164, 236, 248), (226, 250, 255)),
        }, ((24, 86, 142), (44, 148, 198), (92, 206, 236), (164, 236, 248), (226, 250, 255))),

        ("crate_mitica", "mitica", "MITICA - Demonio v9", build_crate_mitica, {
            "body_kind": "planks_chunky",
            "body":      WOOD_CHARRED,
            "lid":       ((30, 20, 28), (50, 30, 40), (74, 44, 54), (104, 64, 74), (138, 92, 100)),
            "metal":     STEEL_PHOENIX,
            "dark":      DARK_SLATE,
            "cloth":     ((42, 12, 18), (74, 18, 26), (112, 28, 38), (152, 48, 54), (192, 86, 84)),
            "gold":      GOLD_PHOENIX,
            "accent":    ((102, 28, 26), (154, 48, 32), (206, 94, 38), (238, 158, 62), (252, 224, 134)),
            "sculpt_a":  ((34, 24, 22), (58, 42, 34), (92, 68, 50), (92, 68, 50), (92, 68, 50)),
            "sculpt_b":  ((92, 68, 50), (134, 104, 76), (176, 146, 112), (176, 146, 112), (176, 146, 112)),
            "sculpt_c":  ((176, 146, 112), (212, 190, 152), (242, 230, 200), (242, 230, 200), (242, 230, 200)),
            "face":      ((64, 16, 22), (106, 26, 30), (156, 42, 40), (198, 72, 58), (232, 118, 92)),
            "socket":    ((18, 10, 14), (32, 16, 22), (48, 26, 32), (68, 38, 44), (92, 54, 60)),
            "eye":       ((136, 38, 14), (196, 86, 20), (238, 148, 34), (250, 208, 78), (254, 244, 176)),
            "gem":       ((124, 28, 18), (184, 64, 24), (232, 126, 38), (248, 194, 78), (254, 240, 168)),
            "bone":      BONE_WARM,
        }, ((124, 28, 18), (184, 64, 24), (232, 126, 38), (248, 194, 78), (254, 240, 168))),

        ("crate_divina", "divina", "DIVINA - Guardian Celestial v9", build_crate_divina, {
            "body_kind": "bricks_chunky",
            "body":      ((108, 108, 128), (144, 144, 162), (186, 184, 194), (218, 214, 214), (242, 238, 232)),
            "body_top":  GOLD_PHOENIX,
            "lid":       ((118, 118, 138), (156, 156, 174), (196, 194, 202), (226, 222, 220), (246, 244, 238)),
            "metal":     GOLD_PHOENIX,
            "dark":      ((88, 48, 26), (126, 74, 30), (168, 110, 42), (206, 154, 68), (236, 202, 116)),
            "cloth":     ((20, 28, 70), (30, 52, 118), (46, 86, 166), (78, 128, 206), (126, 174, 232)),
            "banner":    ((20, 28, 70), (30, 52, 118), (46, 86, 166), (78, 128, 206), (126, 174, 232)),
            "gold":      GOLD_PHOENIX,
            "accent":    ((30, 74, 138), (48, 122, 188), (86, 174, 224), (150, 216, 244), (214, 242, 252)),
            "sculpt_a":  ((142, 146, 168), (182, 184, 200), (214, 212, 218), (214, 212, 218), (214, 212, 218)),
            "sculpt_b":  ((214, 212, 218), (234, 230, 226), (246, 242, 232), (246, 242, 232), (246, 242, 232)),
            "sculpt_c":  ((246, 242, 232), (248, 232, 176), (246, 212, 98), (246, 212, 98), (246, 212, 98)),
            "face":      ((134, 138, 160), (174, 176, 192), (212, 210, 214), (236, 232, 226), (248, 246, 238)),
            "socket":    ((16, 22, 48), (28, 42, 82), (44, 68, 120), (68, 100, 160), (102, 138, 198)),
            "eye":       ((26, 88, 162), (52, 148, 212), (102, 202, 242), (172, 234, 252), (230, 250, 255)),
            "gem":       ((26, 88, 162), (52, 148, 212), (102, 202, 242), (172, 234, 252), (230, 250, 255)),
        }, ((26, 88, 162), (52, 148, 212), (102, 202, 242), (172, 234, 252), (230, 250, 255))),
    ]

    row_front = []
    row_alt = []
    for key, theme, label, builder, pals, anim_ramp in specs:
        tex_path  = OUT_ROOT / "textures" / "item" / f"{key}.png"
        anim_path = OUT_ROOT / "textures" / "item" / f"{key}_anim.png"
        atlas_img = create_uniform_atlas_64(tex_path, theme, pals)
        create_chunky_anim_strip(anim_path, anim_ramp, frames=4)

        unique_colors = len(set(atlas_img.getdata()))
        elements = builder()
        zf = audit_z_fighting(key, elements)
        save_model(key, elements)
        print(f"[OK] {key}: {len(elements)} cubos | Z-fighting={zf} | unique_colors={unique_colors} (Uniform 1.5px/u v9)")

        at_im = Image.open(tex_path).convert("RGBA")
        an_im = Image.open(anim_path).convert("RGBA")
        row_front.append(render_preview_clean(elements, at_im, an_im, title=f"{label} (c={unique_colors}, zf={zf})", yaw_deg=-26, pitch_deg=-18))
        row_alt.append(render_preview_clean(elements, at_im, an_im, title=f"{key} - Vista lateral", yaw_deg=42, pitch_deg=-22))

    sheet = Image.new("RGBA", (380 * 5, 380 * 2), (210, 212, 218, 255))
    for i in range(5):
        sheet.paste(row_front[i], (i * 380, 0))
        sheet.paste(row_alt[i],   (i * 380, 380))
    LAB_ROOT.mkdir(parents=True, exist_ok=True)
    preview_file = LAB_ROOT / "preview_5_crates_v9.png"
    sheet.save(preview_file)
    print(f"[PREVIEW] Guardado en: {preview_file}")


if __name__ == "__main__":
    main()

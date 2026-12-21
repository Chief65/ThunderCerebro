import json
import os
from PIL import Image

BASE_L1 = os.path.join("creator", "lab", "christmas_set", "armor", "layer_1.png")
BASE_L2 = os.path.join("creator", "lab", "christmas_set", "armor", "layer_2.png")
OUT_ROOT = os.path.join("creator", "output", "christmas_set", "assets", "christmas_set")
ARMOR_DIR = os.path.join(OUT_ROOT, "textures", "armor")
TEX_ITEM_DIR = os.path.join(OUT_ROOT, "textures", "item")

TIERS = [
    "tejida",
    "reforzada",
    "guarnecida",
    "guardia_del_norte",
    "estrella_del_norte",
]

# Paleta Hue-Shifted estilo MCModels (Khan's Keep / LRPG Series):
# Oro: crema cálido -> oro vivo -> naranja ámbar -> terracota cálido (sin marrón sucio ni negro)
G_SPEC = (255, 248, 204, 255)
G_HI = (255, 224, 96, 255)
G_MID = (242, 174, 34, 255)
G_SH = (204, 112, 22, 255)
G_DEEP = (158, 72, 16, 255)

# Turquesa / Hielo real (estilo Royal Champion)
TURQ_HI = (210, 255, 250, 255)
TURQ_MID = (56, 224, 212, 255)
TURQ_SH = (24, 146, 158, 255)

# Marfil / Pelaje limpio (sin blanco plano quemado)
IVORY_HI = (252, 250, 246, 255)
IVORY_MID = (230, 234, 242, 255)
IVORY_SH = (188, 198, 214, 255)

# Correa cuero oscuro cálido (hue-shifted hacia púrpura-café, no negro plano)
LEATHER_MID = (52, 34, 42, 255)
LEATHER_SH = (36, 22, 30, 255)


def soften_base_palette(img: Image.Image) -> Image.Image:
    """Suaviza los blancos puros del traje base hacia marfil limpio estilo MCModels sin alterar UVs."""
    out = img.copy()
    px = out.load()
    w, h = out.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            if r > 235 and g > 235 and b > 235:
                px[x, y] = IVORY_HI if (x + y) % 2 == 0 else IVORY_MID
    return out


def lrpg_gold(px, x1: int, y1: int, x2: int, y2: int, bright: bool = False, round_corners: bool = False) -> None:
    """Pinta una placa metálica con hue-shifting cálido y agrupación limpia de valores."""
    w = max(1, x2 - x1 + 1)
    h = max(1, y2 - y1 + 1)
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            ix = x - x1
            iy = y - y1
            if round_corners and w >= 4 and h >= 3:
                if (ix == 0 or ix == w - 1) and (iy == 0 or iy == h - 1):
                    continue

            if h == 1:
                px[x, y] = G_HI if ix < w - 1 else G_MID
            elif h == 2:
                if iy == 0:
                    px[x, y] = G_SPEC if (bright and ix == 0) else (G_HI if ix < w - 1 else G_MID)
                else:
                    px[x, y] = G_MID if ix == 0 else (G_DEEP if ix == w - 1 else G_SH)
            else:
                if (ix == 0 and iy == 0) or (bright and ix == 1 and iy == 1):
                    px[x, y] = G_SPEC
                elif iy == 0 or ix == 0:
                    px[x, y] = G_HI
                elif iy == h - 1 or ix == w - 1:
                    px[x, y] = G_SH if bright else G_DEEP
                else:
                    px[x, y] = G_HI if (bright and iy == 1) else G_MID


def build_lrpg_armor() -> None:
    orig_l1 = soften_base_palette(Image.open(BASE_L1).convert("RGBA"))
    orig_l2 = soften_base_palette(Image.open(BASE_L2).convert("RGBA"))

    for idx, tier in enumerate(TIERS, start=1):
        l1 = orig_l1.copy()
        l2 = orig_l2.copy()
        p1 = l1.load()
        p2 = l2.load()

        # Cinturón cuero limpio completo con hebilla centrada hue-shifted
        for x in range(16, 40):
            p1[x, 27] = LEATHER_MID
            p1[x, 28] = LEATHER_SH
        for x in range(22, 26):
            p1[x, 26] = G_HI if x < 25 else G_MID
            p1[x, 29] = G_SH if x > 22 else G_MID
        p1[22, 27] = G_MID
        p1[25, 27] = G_SH
        p1[22, 28] = G_SH
        p1[25, 28] = G_DEEP

        # TIER 2 (Reforzada): Puños dorados limpios sobre pelaje + cintura y puntera de botas definida
        if idx >= 2:
            lrpg_gold(p1, 22, 26, 25, 29, bright=True)
            p1[23, 27] = LEATHER_MID
            p1[24, 27] = LEATHER_SH
            p1[23, 28] = LEATHER_SH
            p1[24, 28] = LEATHER_SH

            # Brazales limpios en mangas (y=26..27)
            for bx in (40, 44, 48, 52):
                lrpg_gold(p1, bx, 26, bx + 3, 27)
            # Bota: doblez superior limpio (y=25..26)
            for bx in (0, 4, 8, 12):
                lrpg_gold(p1, bx, 25, bx + 3, 26)
            # Pantalones: cintura dorada (layer_2)
            for bx in (16, 20, 28, 32):
                lrpg_gold(p2, bx, 20, bx + 3, 21)

        # TIER 3 (Guarnecida): Hombreras redondeadas LRPG + escote en V dorado + rodilleras limpias
        if idx >= 3:
            lrpg_gold(p1, 44, 16, 47, 19)
            for bx in (40, 44, 48, 52):
                lrpg_gold(p1, bx, 20, bx + 3, 22, round_corners=True)
            lrpg_gold(p1, 20, 20, 27, 21)
            lrpg_gold(p1, 22, 22, 25, 23)
            lrpg_gold(p1, 32, 20, 39, 21)
            lrpg_gold(p2, 4, 24, 7, 26, round_corners=True)

        # TIER 4 (Guardia del Norte): Placas pectorales estructuradas + muslos y caña de botas
        if idx >= 4:
            lrpg_gold(p1, 20, 20, 27, 24)
            p1[23, 24] = (164, 24, 38, 255)
            p1[24, 24] = (164, 24, 38, 255)
            for bx in (0, 4, 8, 12):
                lrpg_gold(p2, bx, 20, bx + 3, 22)
            lrpg_gold(p1, 4, 22, 7, 24)

        # TIER 5 (Estrella del Norte): Acabado Royal Champion (oro cálido brillante + gema turquesa real)
        if idx >= 5:
            lrpg_gold(p1, 44, 16, 47, 19, bright=True)
            for bx in (40, 44, 48, 52):
                lrpg_gold(p1, bx, 20, bx + 3, 22, bright=True, round_corners=True)
                lrpg_gold(p1, bx, 26, bx + 3, 27, bright=True)
            p1[41, 21] = TURQ_HI
            p1[42, 21] = TURQ_MID
            p1[49, 21] = TURQ_HI
            p1[50, 21] = TURQ_MID

            lrpg_gold(p1, 20, 20, 27, 24, bright=True)
            lrpg_gold(p1, 32, 20, 39, 21, bright=True)
            lrpg_gold(p1, 34, 22, 37, 23, bright=True)
            p1[23, 22] = TURQ_HI
            p1[24, 22] = TURQ_MID
            p1[23, 23] = TURQ_MID
            p1[24, 23] = TURQ_SH
            p1[35, 22] = TURQ_HI
            p1[36, 22] = TURQ_MID

            for bx in (0, 4, 8, 12):
                lrpg_gold(p1, bx, 25, bx + 3, 26, bright=True)
            lrpg_gold(p1, 4, 22, 7, 24, bright=True)
            p1[5, 23] = TURQ_HI
            p1[6, 23] = TURQ_MID

            lrpg_gold(p2, 4, 24, 7, 26, bright=True, round_corners=True)
            p2[5, 25] = TURQ_HI
            p2[6, 25] = TURQ_MID
            lrpg_gold(p2, 1, 23, 2, 25, bright=True)
            lrpg_gold(p2, 9, 23, 10, 25, bright=True)

        out_dir = os.path.join(ARMOR_DIR, tier)
        os.makedirs(out_dir, exist_ok=True)
        l1.save(os.path.join(out_dir, "layer_1.png"))
        l2.save(os.path.join(out_dir, "layer_2.png"))


def build_unified_helmet_palette() -> None:
    """Suaviza santahead.png (elimina trazos oscuros bruscos en barba y gorro) y unifica gold_trim/star_glow."""
    santa_src = os.path.join(
        "creator", "lab", "packs_staging", "ChristmasSet",
        "Configurations", "Itemsadder", "christmas_set",
        "resourcepack", "assets", "christmas_set", "textures", "santahead.png"
    )
    santa_img = Image.open(santa_src).convert("RGBA")
    s_px = santa_img.load()
    sw, sh = santa_img.size
    color_map = {
        # Barba y pelaje: usar EXACTAMENTE la paleta blanca suave de layer_1.png (eliminando #536174 duro)
        (83, 97, 116): (208, 220, 220),
        (189, 205, 207): (208, 220, 220),
        (208, 220, 220): (208, 220, 220),
        (232, 246, 246): (232, 246, 246),
        (255, 255, 255): (252, 250, 246),
        # Gorro rojo: usar EXACTAMENTE la paleta roja de layer_1.png (suavizando el más oscuro #80082F -> #A80A2F)
        (128, 8, 47): (168, 10, 47),
        (168, 10, 47): (168, 10, 47),
        (207, 14, 29): (207, 14, 29),
        (224, 49, 25): (224, 49, 25),
    }
    for y in range(sh):
        for x in range(sw):
            r, g, b, a = s_px[x, y]
            if a == 0:
                continue
            if (r, g, b) in color_map:
                nr, ng, nb = color_map[(r, g, b)]
                s_px[x, y] = (nr, ng, nb, a)
    santa_img.save(os.path.join(TEX_ITEM_DIR, "santahead.png"))

    # gold_trim.png limpio sin patrón de cuadraditos (tablero de ajedrez)
    trim = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    tpx = trim.load()
    # Cuadrante 0..8 x 0..8: Oro limpio sólido con leve luz en borde superior
    for y in range(8):
        for x in range(8):
            tpx[x, y] = G_HI if y == 0 else G_MID
    # Cuadrante 8..16 x 0..8: Oro luminoso sólido
    for y in range(8):
        for x in range(8, 16):
            tpx[x, y] = G_HI
    # Cuadrante 0..8 x 8..16: Franja dorada limpia y uniforme
    for y in range(8, 16):
        for x in range(8):
            tpx[x, y] = G_HI if y <= 9 else G_MID
    # Cuadrante 8..16 x 8..16: Gema turquesa limpia (sin cuadraditos)
    for y in range(8, 16):
        for x in range(8, 16):
            tpx[x, y] = TURQ_HI if (x <= 9 and y <= 9) else TURQ_MID
    trim.save(os.path.join(TEX_ITEM_DIR, "gold_trim.png"))

    star_img = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
    spx = star_img.load()
    frames = [G_MID, G_HI, G_SPEC, G_HI]
    for fi, col in enumerate(frames):
        for y in range(16):
            for x in range(16):
                spx[x, fi * 16 + y] = col
    star_dir = os.path.join(TEX_ITEM_DIR, "estrella_del_norte")
    os.makedirs(star_dir, exist_ok=True)
    star_img.save(os.path.join(star_dir, "star_glow.png"))
    with open(os.path.join(star_dir, "star_glow.png.mcmeta"), "w", encoding="utf-8") as f:
        json.dump({"animation": {"frametime": 4, "interpolate": True, "frames": [0, 1, 2, 3]}}, f, indent=2)


if __name__ == "__main__":
    build_lrpg_armor()
    build_unified_helmet_palette()
    print("Applied MCModels (Khan's Keep / LRPG) hue-shifted palette and clean grouping to christmas_set.")

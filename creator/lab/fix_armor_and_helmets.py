import os
import shutil
from PIL import Image

BASE_L1 = os.path.join("creator", "lab", "christmas_set", "armor", "layer_1.png")
BASE_L2 = os.path.join("creator", "lab", "christmas_set", "armor", "layer_2.png")
BASE_ITEM_DIR = os.path.join("creator", "lab", "christmas_set", "item")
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

GOLD_SPEC = (255, 253, 212, 255)
GOLD_HI = (255, 232, 92, 255)
GOLD_MID = (236, 174, 28, 255)
GOLD_SH = (176, 110, 14, 255)
GOLD_DEEP = (132, 76, 8, 255)
BELT_DARK = (36, 30, 34, 255)


def gold_plate(px, x1: int, y1: int, x2: int, y2: int, bright: bool = False) -> None:
    """Oro metálico equilibrado (4 tonos: destello en esquina sup-izq, luz, centro rico, sombra cálida inf-der)."""
    spec = (255, 253, 212, 255)
    hi = (255, 242, 138, 255) if bright else (255, 232, 98, 255)
    mid = (246, 198, 52, 255) if bright else (236, 176, 30, 255)
    sh = (198, 134, 22, 255) if bright else (178, 114, 16, 255)
    deep = (162, 102, 14, 255) if bright else (142, 86, 10, 255)

    w = max(1, x2 - x1 + 1)
    h = max(1, y2 - y1 + 1)
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            ix = x - x1
            iy = y - y1
            if (ix == 0 and iy == 0) or (w >= 4 and h >= 3 and ix == 1 and iy == 1):
                px[x, y] = spec
            elif ix == w - 1 and iy == h - 1:
                px[x, y] = deep
            elif y == y1 or x == x1:
                px[x, y] = hi
            elif y == y2 or x == x2:
                px[x, y] = sh
            else:
                px[x, y] = mid


def revert_armor_layers() -> None:
    orig_l1 = Image.open(BASE_L1).convert("RGBA")
    orig_l2 = Image.open(BASE_L2).convert("RGBA")

    for idx, tier in enumerate(TIERS, start=1):
        l1 = orig_l1.copy()
        l2 = orig_l2.copy()
        p1 = l1.load()
        p2 = l2.load()

        for x in range(16, 40):
            for y in (27, 28):
                p1[x, y] = (GOLD_MID if x in (22, 25) else BELT_DARK) if 22 <= x <= 25 else BELT_DARK
        for x in range(22, 26):
            p1[x, 26] = GOLD_HI if x < 25 else GOLD_MID
            p1[x, 29] = GOLD_SH if x > 22 else GOLD_MID

        if idx >= 2:
            gold_plate(p1, 22, 26, 25, 29, bright=True)
            p1[23, 27] = BELT_DARK
            p1[24, 27] = BELT_DARK
            p1[23, 28] = BELT_DARK
            p1[24, 28] = BELT_DARK
            for bx in (40, 44, 48, 52):
                gold_plate(p1, bx, 26, bx + 3, 27)
            for bx in (16, 20, 28, 32):
                gold_plate(p2, bx, 20, bx + 3, 21)

        if idx >= 3:
            gold_plate(p1, 44, 16, 47, 19)
            for bx in (40, 44, 48, 52):
                gold_plate(p1, bx, 20, bx + 3, 22)
            gold_plate(p1, 20, 20, 27, 21)
            gold_plate(p1, 32, 20, 39, 21)
            for bx in (0, 4, 8, 12):
                gold_plate(p1, bx, 24, bx + 3, 25)
            gold_plate(p2, 4, 24, 7, 26)

        if idx >= 4:
            gold_plate(p1, 20, 21, 21, 24)
            gold_plate(p1, 26, 21, 27, 24)
            for bx in (0, 4, 8, 12):
                gold_plate(p2, bx, 20, bx + 3, 22)
            gold_plate(p1, 4, 21, 7, 23)

        if idx >= 5:
            # Tier 5 (Estrella del Norte): Equilibrado y elegante (sin sobrecargar), con detalles Azul Hielo
            ICE_HI = (225, 250, 255, 255)
            ICE_MID = (64, 200, 255, 255)

            gold_plate(p1, 44, 16, 47, 19, bright=True)
            for bx in (40, 44, 48, 52):
                gold_plate(p1, bx, 20, bx + 3, 22, bright=True)
                gold_plate(p1, bx, 26, bx + 3, 27, bright=True)
            # Toque azul hielo en lateral de hombreras
            p1[41, 21] = ICE_HI
            p1[42, 21] = ICE_MID
            p1[49, 21] = ICE_HI
            p1[50, 21] = ICE_MID

            # Pecho dorado + broche superior en espalda (sin cubrir toda la espalda ni faldón)
            gold_plate(p1, 20, 20, 27, 21, bright=True)
            gold_plate(p1, 32, 20, 39, 21, bright=True)
            gold_plate(p1, 20, 21, 21, 24, bright=True)
            gold_plate(p1, 26, 21, 27, 24, bright=True)
            gold_plate(p1, 22, 21, 25, 24, bright=True)
            gold_plate(p1, 34, 21, 37, 23, bright=True)

            # Gema Azul Hielo en pecho y broche trasero
            p1[23, 22] = ICE_HI
            p1[24, 22] = ICE_MID
            p1[23, 23] = ICE_MID
            p1[24, 23] = ICE_MID
            p1[35, 22] = ICE_HI
            p1[36, 22] = ICE_MID

            # Botas: refuerzo limpio + toque azul hielo en caña frontal
            for bx in (0, 4, 8, 12):
                gold_plate(p1, bx, 24, bx + 3, 25, bright=True)
            gold_plate(p1, 4, 21, 7, 23, bright=True)
            p1[5, 22] = ICE_HI
            p1[6, 22] = ICE_MID

            # Pantalones (layer_2): rodillera con gema azul hielo + pequeño acento lateral (3px)
            gold_plate(p2, 4, 24, 7, 26, bright=True)
            p2[5, 25] = ICE_HI
            p2[6, 25] = ICE_MID
            gold_plate(p2, 1, 23, 2, 25, bright=True)
            gold_plate(p2, 9, 23, 10, 25, bright=True)

        out_dir = os.path.join(ARMOR_DIR, tier)
        os.makedirs(out_dir, exist_ok=True)
        l1.save(os.path.join(out_dir, "layer_1.png"))
        l2.save(os.path.join(out_dir, "layer_2.png"))


def revert_item_icons() -> None:
    for tier in TIERS:
        out_dir = os.path.join(TEX_ITEM_DIR, tier)
        os.makedirs(out_dir, exist_ok=True)
        for slot in ("chestplate", "leggings", "boots"):
            shutil.copy2(
                os.path.join(BASE_ITEM_DIR, f"{slot}.png"),
                os.path.join(out_dir, f"{slot}.png"),
            )


if __name__ == "__main__":
    revert_armor_layers()
    revert_item_icons()
    print("Reverted armor layers and restored original item icons.")

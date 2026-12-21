import os
import shutil
from PIL import Image

BASE = os.path.join(
    "creator",
    "scratch",
    "christmas_progression",
    "christmas_progression",
    "textures",
    "armor",
)
BACKUP = os.path.join("creator", "scratch", "christmas_progression_backup")


def backup_originals() -> None:
    for lvl in (4, 5):
        src_dir = os.path.join(BASE, f"christmas_nivel_{lvl}")
        dst_dir = os.path.join(BACKUP, f"christmas_nivel_{lvl}")
        if not os.path.exists(dst_dir):
            shutil.copytree(src_dir, dst_dir)


def load_from_backup(lvl: int, fname: str) -> Image.Image:
    return Image.open(os.path.join(BACKUP, f"christmas_nivel_{lvl}", fname)).convert("RGBA")


def save_out(img: Image.Image, lvl: int, fname: str) -> None:
    img.save(os.path.join(BASE, f"christmas_nivel_{lvl}", fname))


def rect(px, x1: int, y1: int, x2: int, y2: int, col: tuple[int, int, int, int]) -> None:
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            if 0 <= x < 128 and 0 <= y < 64 and px[x, y][3] > 0:
                px[x, y] = col


def bevel(px, x1: int, y1: int, x2: int, y2: int, hi, mid, sh, out=None) -> None:
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            if not (0 <= x < 128 and 0 <= y < 64) or px[x, y][3] == 0:
                continue
            if out and (x == x2 or y == y2) and x > x1 and y > y1:
                px[x, y] = out
            elif x == x1 or y == y1:
                px[x, y] = hi
            elif x == x2 or y == y2:
                px[x, y] = sh
            else:
                px[x, y] = mid


GOLD_HI = (255, 244, 138, 255)
GOLD = (232, 182, 52, 255)
GOLD_SH = (168, 114, 24, 255)
GOLD_OUT = (98, 62, 12, 255)

SAPPHIRE_HI = (145, 238, 255, 255)
SAPPHIRE = (45, 168, 245, 255)
SAPPHIRE_SH = (22, 96, 175, 255)

EMERALD_HI = (54, 152, 82, 255)
EMERALD = (28, 102, 52, 255)
EMERALD_SH = (16, 62, 32, 255)

CRIMSON_HI = (196, 36, 48, 255)
CRIMSON = (148, 20, 32, 255)
CRIMSON_SH = (96, 10, 20, 255)

FUR_HI = (252, 253, 255, 255)
FUR = (232, 238, 244, 255)
FUR_SH = (186, 198, 212, 255)


def enhance_level_4() -> None:
    """Nivel 4: Hombreras doradas + detalles verde esmeralda + zafiro azul en pecho/rodillas + botas carmesí/oro."""
    l1 = load_from_backup(4, "layer_1.png")
    l2 = load_from_backup(4, "layer_2.png")
    p1 = l1.load()
    p2 = l2.load()

    # 1. Pechera (layer_1): Hombreras doradas completas en brazos (x=80..112, y=32..46)
    bevel(p1, 88, 32, 95, 39, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)  # shoulder top
    bevel(p1, 80, 40, 111, 46, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)  # upper arm band
    # Banda verde esmeralda en medio brazo
    bevel(p1, 80, 47, 111, 51, EMERALD_HI, EMERALD, EMERALD_SH)

    # Pecho frontal (x=40..55, y=40..63): placa zafiro + borde dorado en centro
    bevel(p1, 44, 46, 51, 52, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
    bevel(p1, 46, 47, 49, 50, SAPPHIRE_HI, SAPPHIRE, SAPPHIRE_SH)
    # Detalle verde esmeralda en costados y espalda
    bevel(p1, 32, 46, 39, 54, EMERALD_HI, EMERALD, EMERALD_SH)
    bevel(p1, 56, 46, 63, 54, EMERALD_HI, EMERALD, EMERALD_SH)

    # 2. Botas (layer_1, x=0..31, y=32..63): Rojo carmesí con cuello blanco y puntera dorada
    bevel(p1, 0, 50, 31, 63, CRIMSON_HI, CRIMSON, CRIMSON_SH)
    bevel(p1, 0, 50, 31, 53, FUR_HI, FUR, FUR_SH)
    bevel(p1, 0, 58, 31, 61, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
    bevel(p1, 8, 56, 15, 61, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)

    # 3. Pantalones (layer_2, x=0..31, y=32..63): Carmesí + rodilleras doradas con zafiro + franja lateral
    bevel(p2, 0, 40, 31, 63, CRIMSON_HI, CRIMSON, CRIMSON_SH)
    bevel(p2, 8, 48, 15, 53, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)  # rodillera frontal
    rect(p2, 10, 49, 13, 51, SAPPHIRE_HI)
    bevel(p2, 0, 42, 3, 60, GOLD_HI, GOLD, GOLD_SH)  # franja lateral exterior
    bevel(p2, 16, 42, 19, 60, GOLD_HI, GOLD, GOLD_SH)  # franja lateral interior
    # Cinturón con hebilla zafiro
    bevel(p2, 46, 40, 49, 43, SAPPHIRE_HI, SAPPHIRE, SAPPHIRE_SH)

    save_out(l1, 4, "layer_1.png")
    save_out(l2, 4, "layer_2.png")


def enhance_level_5() -> None:
    """Nivel 5: Gala Imperial Dorada — Peto dorado con estrella central, mangas doradas/blancas, grebas y botas de oro."""
    l1 = load_from_backup(5, "layer_1.png")
    l2 = load_from_backup(5, "layer_2.png")
    p1 = l1.load()
    p2 = l2.load()

    # 1. Pechera (layer_1): Peto central de oro imperial con núcleo estrella blanco-celeste
    bevel(p1, 42, 42, 53, 55, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
    bevel(p1, 44, 44, 51, 52, FUR_HI, GOLD_HI, GOLD, GOLD_OUT)
    # Estrella del Norte en el centro del pecho
    for dx, dy in ((0, -2), (0, -1), (-2, 0), (-1, 0), (0, 0), (1, 0), (2, 0), (0, 1), (0, 2)):
        px_x, px_y = 47 + dx, 48 + dy
        p1[px_x, px_y] = SAPPHIRE_HI if (dx == 0 and dy == 0) else FUR_HI

    # Espalda imperial dorada
    bevel(p1, 66, 42, 77, 55, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
    bevel(p1, 69, 45, 74, 51, FUR_HI, GOLD_HI, GOLD)

    # Mangas/Brazos casi completamente dorados con puños de piel blanca luminosa
    bevel(p1, 88, 32, 95, 39, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
    bevel(p1, 80, 40, 111, 56, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
    bevel(p1, 80, 57, 111, 61, FUR_HI, FUR, FUR_SH)
    bevel(p1, 80, 62, 111, 63, GOLD_SH, GOLD_OUT, GOLD_OUT)

    # 2. Botas (layer_1, x=0..31, y=32..63): Botas completas de oro imperial con cuello blanco nieve
    bevel(p1, 0, 50, 31, 63, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
    bevel(p1, 0, 50, 31, 52, FUR_HI, FUR, FUR_SH)
    bevel(p1, 8, 55, 15, 58, SAPPHIRE_HI, SAPPHIRE, SAPPHIRE_SH)  # detalle gema en bota

    # 3. Pantalones (layer_2, x=0..31, y=32..63): Grebas doradas amplias sobre base blanca/carmesí
    bevel(p2, 0, 40, 31, 63, CRIMSON_HI, CRIMSON, CRIMSON_SH)
    bevel(p2, 7, 42, 16, 61, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)  # placa frontal oro
    bevel(p2, 1, 44, 6, 59, GOLD_HI, GOLD, GOLD_SH)
    bevel(p2, 17, 44, 22, 59, GOLD_HI, GOLD, GOLD_SH)
    rect(p2, 10, 49, 13, 52, SAPPHIRE_HI)  # gema en rodilla
    # Cinturón dorado brillante
    bevel(p2, 32, 40, 79, 43, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
    rect(p2, 46, 40, 49, 43, FUR_HI)

    save_out(l1, 5, "layer_1.png")
    save_out(l2, 5, "layer_2.png")


def main() -> None:
    backup_originals()
    enhance_level_4()
    enhance_level_5()
    print("Actualizados layer_1.png y layer_2.png para niveles 4 y 5.")


if __name__ == "__main__":
    main()

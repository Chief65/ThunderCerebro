import os
from PIL import Image

OUT_DIR = os.path.join("creator", "output", "thundermc_sb")
FONT_TEX_DIR = os.path.join(OUT_DIR, "assets", "thundermc_sb", "textures", "font")
os.makedirs(FONT_TEX_DIR, exist_ok=True)

OUT = (16, 16, 22, 255)

STAR_GRID = [
    "................",
    ".......OO.......",
    "......OHHO......",
    "......OHGO......",
    "..OOOOHGGDOOOO..",
    ".OHHHHHCCGGGGDO.",
    "..OHGGCCCCGGDO..",
    "...OGGGCCGGDO...",
    "....OGGCCGDO....",
    "....OGGGGGDO....",
    "....OGGDDGDO....",
    "...OGGOOOOGDO...",
    "...OGDO..ODGO...",
    "....OO....OO....",
    "................",
    "................",
]


def draw_tier_star(
    name: str,
    main: tuple[int, int, int, int],
    highlight: tuple[int, int, int, int],
    shadow: tuple[int, int, int, int],
    core: tuple[int, int, int, int],
) -> None:
    """Genera una insignia estrella 16x16 biselada con contorno oscuro."""
    assert len(STAR_GRID) == 16
    palette = {"O": OUT, "G": main, "H": highlight, "D": shadow, "C": core}
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(STAR_GRID):
        assert len(row) == 16, f"{name} row {y}: width {len(row)} != 16"
        for x, ch in enumerate(row):
            if ch in palette:
                px[x, y] = palette[ch]
    out_path = os.path.join(FONT_TEX_DIR, f"{name}.png")
    img.save(out_path)
    print(f"Saved {out_path}")


def build_level_tier_icons() -> None:
    # 1. Bronce (1-20)
    draw_tier_star(
        "ico_lvl_bronce",
        main=(205, 127, 50, 255),
        highlight=(244, 184, 114, 255),
        shadow=(136, 76, 24, 255),
        core=(255, 220, 175, 255),
    )
    # 2. Plata (21-40)
    draw_tier_star(
        "ico_lvl_plata",
        main=(190, 202, 218, 255),
        highlight=(255, 255, 255, 255),
        shadow=(116, 128, 146, 255),
        core=(242, 248, 255, 255),
    )
    # 3. Oro (41-60)
    draw_tier_star(
        "ico_lvl_oro",
        main=(254, 216, 20, 255),
        highlight=(255, 250, 165, 255),
        shadow=(204, 130, 0, 255),
        core=(255, 255, 225, 255),
    )
    # 4. Diamante (61-80)
    draw_tier_star(
        "ico_lvl_diamante",
        main=(52, 176, 243, 255),
        highlight=(196, 246, 255, 255),
        shadow=(20, 108, 184, 255),
        core=(232, 252, 255, 255),
    )
    # 5. Netherite (81-100)
    draw_tier_star(
        "ico_lvl_netherite",
        main=(138, 86, 140, 255),
        highlight=(224, 136, 255, 255),
        shadow=(74, 46, 76, 255),
        core=(255, 112, 168, 255),
    )


if __name__ == "__main__":
    build_level_tier_icons()

import os
from PIL import Image

OUT_DIR = os.path.join("creator", "output", "thundermc_sb")
FONT_TEX_DIR = os.path.join(OUT_DIR, "assets", "thundermc_sb", "textures", "font")
os.makedirs(FONT_TEX_DIR, exist_ok=True)

OUT = (16, 16, 22, 255)


def draw_cube_icon(
    name: str,
    grid: list[str],
    main: tuple[int, int, int, int],
    highlight: tuple[int, int, int, int],
    shadow: tuple[int, int, int, int],
    symbol: tuple[int, int, int, int],
) -> None:
    """Genera un icono 16x16 en formato cubo 13x13 con símbolo en tono más claro del mismo color."""
    assert len(grid) == 16, f"{name}: height {len(grid)} != 16"
    palette = {"O": OUT, "G": main, "H": highlight, "D": shadow, "L": symbol}
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(grid):
        assert len(row) == 16, f"{name} row {y}: width {len(row)} != 16"
        for x, ch in enumerate(row):
            if ch in palette:
                px[x, y] = palette[ch]
    out_path = os.path.join(FONT_TEX_DIR, f"{name}.png")
    img.save(out_path)
    print(f"Saved {out_path}")


def build_all_cube_icons() -> None:
    # 1. Nivel / Rank (Cubo dorado profundo + estrella con la misma forma que ico_lvl_*)
    draw_cube_icon(
        "ico_rank",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGGLGGGGDO..",
            ".OHGGGGLGGGGDO..",
            ".OGGGGLLLGGGDO..",
            ".OGLLLLLLLLLDO..",
            ".OGGLLLLLLLGDO..",
            ".OGGGLLLLLGGDO..",
            ".OGGGLLLLLGGDO..",
            ".OGGGLLGLLGGDO..",
            ".OGGLDDDDDLGDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        main=(178, 116, 12, 255),
        highlight=(225, 165, 36, 255),
        shadow=(128, 78, 6, 255),
        symbol=(255, 244, 160, 255),
    )

    # 2. Zafiros (Cubo azul profundo + gema azul hielo claro)
    draw_cube_icon(
        "ico_zafiros",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGGGGGGDDO..",
            ".OHGGLLLLLGGDO..",
            ".OGGLLLLLLLGDO..",
            ".OGLLLLLLLHHDO..",
            ".OGGLLLLLHHGDO..",
            ".OGGGLLLHHGGDO..",
            ".OGGGGLHHGGGDO..",
            ".OGGGGGLGGGGDO..",
            ".OGDDDDDDDDDDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        main=(18, 92, 182, 255),
        highlight=(48, 142, 235, 255),
        shadow=(10, 58, 128, 255),
        symbol=(175, 236, 255, 255),
    )

    # 3. Dinero (Cubo verde esmeralda + $ alargado verticalmente 5x9)
    draw_cube_icon(
        "ico_dinero",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGGLGGGGDO..",
            ".OGGGLLLLLGGDO..",
            ".OGGGLGLGGGGDO..",
            ".OGGGLGLGGGGDO..",
            ".OGGGLLLLLGGDO..",
            ".OGGGGGLGLGGDO..",
            ".OGGGGGLGLGGDO..",
            ".OGGGLLLLLGGDO..",
            ".OGGGGGLGGGGDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        main=(24, 122, 16, 255),
        highlight=(58, 186, 32, 255),
        shadow=(14, 82, 8, 255),
        symbol=(180, 255, 155, 255),
    )

    # 4. Almas (Cubo turquesa profundo + calavera aqua muy claro)
    draw_cube_icon(
        "ico_almas",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGGGGGGDDO..",
            ".OHGGLLLLLGGDO..",
            ".OGLLLLLLLLLDO..",
            ".OGLOOLLLOOLDO..",
            ".OGLOOLLLOOLDO..",
            ".OGLLLLGLLLLDO..",
            ".OGGGLLLLLGGDO..",
            ".OGGGLGLGLGGDO..",
            ".OGDDDDDDDDDDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        main=(0, 88, 82, 255),
        highlight=(16, 152, 140, 255),
        shadow=(0, 54, 50, 255),
        symbol=(225, 255, 252, 255),
    )

    # 5. Jugado (Cubo púrpura profundo + reloj más redondito 9x9)
    draw_cube_icon(
        "ico_jugado",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGLLLGGGDO..",
            ".OHGLLLLLLLGDO..",
            ".OGGLLLGLLLGDO..",
            ".OGLLLLGLLLLDO..",
            ".OGLLLLGGGLLDO..",
            ".OGLLLLLLLLLDO..",
            ".OGGLLLLLLLGDO..",
            ".OGGLLLLLLLGDO..",
            ".OGDDDLLLDDDDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        main=(112, 18, 152, 255),
        highlight=(176, 42, 220, 255),
        shadow=(72, 10, 104, 255),
        symbol=(245, 190, 255, 255),
    )

    # 6. Kills (Cubo naranja profundo + espada melocotón claro)
    draw_cube_icon(
        "ico_kills",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGGGGGGDDO..",
            ".OHGGGGGGGLLDO..",
            ".OGGGGGGLLLGDO..",
            ".OGGGGGLLLGGDO..",
            ".OGGLGLLLGGGDO..",
            ".OGGGLLLLGGGDO..",
            ".OGGGLLGLGGGDO..",
            ".OGGLGGGGGGGDO..",
            ".OGDDDDDDDDDDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        main=(166, 74, 12, 255),
        highlight=(228, 126, 28, 255),
        shadow=(112, 44, 6, 255),
        symbol=(255, 220, 165, 255),
    )

    # 7. Muertes (Cubo rojo carmesí + calavera coral claro con ojos 2x2)
    draw_cube_icon(
        "ico_muertes",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGGGGGGDDO..",
            ".OHGGLLLLLGGDO..",
            ".OGLLLLLLLLLDO..",
            ".OGLOOLLLOOLDO..",
            ".OGLOOLLLOOLDO..",
            ".OGLLLLGLLLLDO..",
            ".OGGGLLLLLGGDO..",
            ".OGGGLGLGLGGDO..",
            ".OGDDDDDDDDDDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        main=(152, 18, 18, 255),
        highlight=(218, 42, 42, 255),
        shadow=(98, 10, 10, 255),
        symbol=(255, 185, 185, 255),
    )

    # 8. Team (Cubo ocre-amarillo + silueta de 2 personas limón claro)
    draw_cube_icon(
        "ico_team",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGGGGGGDDO..",
            ".OHGLLGGGLLGDO..",
            ".OGGLLGGGLLGDO..",
            ".OGGGGGGGGGGDO..",
            ".OGLLLLGLLLLDO..",
            ".OGLLLLGLLLLDO..",
            ".OGLLLLGLLLLDO..",
            ".OGLLLLGLLLLDO..",
            ".OGDDDDDDDDDDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        main=(168, 132, 0, 255),
        highlight=(228, 192, 16, 255),
        shadow=(116, 86, 0, 255),
        symbol=(255, 250, 155, 255),
    )


if __name__ == "__main__":
    build_all_cube_icons()

import math
import os
from PIL import Image

OUT_DIR = os.path.join("creator", "output", "thundermc_sb")
FONT_TEX_DIR = os.path.join(OUT_DIR, "assets", "thundermc_sb", "textures", "font")
CONFIG_DIR = os.path.join(OUT_DIR, "configs")

os.makedirs(FONT_TEX_DIR, exist_ok=True)
os.makedirs(CONFIG_DIR, exist_ok=True)

SNOW_HI = (248, 252, 255, 255)
SNOW_MID = (218, 238, 255, 255)
SNOW_SH = (165, 206, 242, 245)
WIRE = (24, 78, 34, 255)

BULBS_ON = [
    ((255, 48, 48, 255), (255, 60, 60, 90)),     # Rojo
    ((45, 235, 92, 255), (45, 235, 92, 85)),     # Verde
    ((255, 212, 48, 255), (255, 212, 48, 90)),   # Dorado
    ((58, 198, 255, 255), (58, 198, 255, 85)),   # Azul hielo
]


def draw_bulb(px, w: int, h: int, cx: int, cy: int, idx: int, down: bool = True) -> None:
    col, glow = BULBS_ON[idx % 4]
    core = (min(255, col[0] + 105), min(255, col[1] + 105), min(255, col[2] + 105), 255)
    for dy in range(-2, 3):
        for dx in range(-2, 3):
            nx, ny = cx + dx, cy + dy
            if 0 <= nx < w and 0 <= ny < h and abs(dx) + abs(dy) <= 3 and px[nx, ny][3] < 80:
                px[nx, ny] = glow

    dy_dir = 1 if down else -1
    for dx in (-1, 0, 1):
        for step in (0, 1):
            nx, ny = cx + dx, cy + step * dy_dir
            if 0 <= nx < w and 0 <= ny < h:
                px[nx, ny] = core if (dx == 0) else col
    tip_y = cy + 2 * dy_dir
    if 0 <= tip_y < h:
        px[cx, tip_y] = col


def build_top_garland() -> None:
    """Tira superior estática 128x16: nieve + cable + todas las luces navideñas encendidas."""
    w, h = 128, 16
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()

    for x in range(2, w - 2):
        depth = 3 + int(round(1.6 * math.sin(x * 0.14) + 0.8 * math.cos(x * 0.25)))
        depth = max(2, min(6, depth))
        for y in range(1, 1 + depth):
            px[x, y] = SNOW_HI if y == 1 else (SNOW_MID if y < depth else SNOW_SH)

    for x in range(2, w - 2):
        wy = 6 + int(round(1.2 * math.sin(x * 0.19)))
        px[x, wy] = WIRE
        if wy + 1 < h:
            px[x, wy + 1] = WIRE

    positions = [10, 26, 42, 58, 74, 90, 106, 118]
    for i, bx in enumerate(positions):
        wy = 7 + int(round(1.2 * math.sin(bx * 0.19)))
        draw_bulb(px, w, h, bx, wy + 1, i, down=True)

    img.save(os.path.join(FONT_TEX_DIR, "sb_top_1.png"))


def build_bot_garland() -> None:
    """Tira inferior estática 128x16: nieve en la base + cable + todas las luces encendidas."""
    w, h = 128, 16
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()

    for x in range(2, w - 2):
        height = 3 + int(round(1.4 * math.sin(x * 0.16 + 0.8) + 0.7 * math.cos(x * 0.27)))
        height = max(2, min(5, height))
        for dy in range(height):
            y = (h - 2) - dy
            px[x, y] = SNOW_HI if dy == height - 1 else (SNOW_MID if dy >= 1 else SNOW_SH)

    for x in range(2, w - 2):
        wy = 9 - int(round(1.1 * math.sin(x * 0.19 + 0.5)))
        px[x, wy] = WIRE
        px[x, wy - 1] = WIRE

    positions = [12, 28, 44, 60, 76, 92, 108, 118]
    for i, bx in enumerate(positions):
        wy = 8 - int(round(1.1 * math.sin(bx * 0.19 + 0.5)))
        draw_bulb(px, w, h, bx, wy - 1, i + 1, down=False)

    img.save(os.path.join(FONT_TEX_DIR, "sb_bot_1.png"))


def draw_icon_pattern(name: str, grid: list, palette: dict) -> None:
    """Dibuja un icono 16x16 limpio a partir de un patrón de 16x16 caracteres."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            if ch in palette:
                px[x, y] = palette[ch]
    img.save(os.path.join(FONT_TEX_DIR, f"{name}.png"))


def build_line_icons() -> None:
    """8 iconos específicos 16x16 para cada estadística de la scoreboard."""
    OUT = (16, 16, 22, 255)

    # 1. Rank (Corona dorada)
    draw_icon_pattern("ico_rank", [
        "................",
        "................",
        "...O........O...",
        "..OYO..OO..OYO..",
        "..OYO.OYYO.OYO..",
        "..OYOOYYGYOOYO..",
        "..OYYYYYYYYYYO..",
        "..OYYRYYYYBYYO..",
        "..OYYYYYYYYYYO..",
        "..OOOOOOOOOOOO..",
        "..OYYYYYYYYYYO..",
        "..ODDDDDDDDDDO..",
        "...OOOOOOOOOO...",
        "................",
        "................",
        "................",
    ], {
        "O": OUT, "Y": (255, 222, 72, 255), "D": (212, 152, 24, 255),
        "G": (255, 250, 180, 255), "R": (235, 52, 62, 255), "B": (64, 200, 255, 255),
    })

    # 2. Zafiros (Gema azul #34B0F3)
    draw_icon_pattern("ico_zafiros", [
        "................",
        ".....OOOOOO.....",
        "....OBBBBBBO....",
        "...OBHHBBBBBO...",
        "..OBHHBBBBBBBO..",
        "..OBBBBBBBBBBO..",
        "..OBBBBBBBBDBO..",
        "...OBBBBBBDBO...",
        "....OBBBBDBO....",
        ".....OBBDBO.....",
        "......OBDO......",
        ".......OO.......",
        "................",
        "................",
        "................",
        "................",
    ], {
        "O": OUT, "B": (52, 176, 243, 255), "H": (190, 242, 255, 255), "D": (24, 108, 178, 255),
    })

    # 3. Dinero (Moneda verde/oro #59E91F)
    draw_icon_pattern("ico_dinero", [
        "................",
        ".....OOOOOO.....",
        "...OOGGGGGGOO...",
        "..OGGHHHHHHGGO..",
        "..OGHGGGGGGDGO..",
        ".OGHGGOOOOGGDGO.",
        ".OGHGGOGGGOGDGO.",
        ".OGHGGOOOOGGDGO.",
        ".OGHGGGGGGOGDGO.",
        ".OGHGGOOOOGGDGO.",
        "..OGGGGGGGGDGO..",
        "..OOGDDDDDDGOO..",
        "...OOGGGGGGOO...",
        ".....OOOOOO.....",
        "................",
        "................",
    ], {
        "O": OUT, "G": (89, 233, 31, 255), "H": (195, 255, 165, 255), "D": (42, 158, 16, 255),
    })

    # 4. Almas (Llama turquesa #00A896)
    draw_icon_pattern("ico_almas", [
        "................",
        ".......OO.......",
        "......OTTO......",
        ".....OTHHTO.....",
        ".....OTTTTO.....",
        "....OTTTTTTO....",
        "...OTTHHHTTTO...",
        "...OTTHHHHTTO...",
        "...OTTHHHHTTO...",
        "...OTTTTTTTTO...",
        "....OTTTTTDO....",
        ".....OTTDDO.....",
        "......OOOO......",
        "................",
        "................",
        "................",
    ], {
        "O": OUT, "T": (0, 168, 150, 255), "H": (135, 255, 238, 255), "D": (0, 108, 98, 255),
    })

    # 5. Jugado (Reloj púrpura #CF27F5)
    draw_icon_pattern("ico_jugado", [
        "................",
        "....OOOOOOOO....",
        "...OPPPPPPPPO...",
        "..OPHHHHHHHHPO..",
        "..OPHPPOPPPPPO..",
        "..OPPPPOPPPPPO..",
        "..OPPPPOOOPPPO..",
        "..OPPPPPPPPPPO..",
        "..OPPPPPPPPPDO..",
        "...OPPPPPPPDO...",
        "....OOOOOOOO....",
        "................",
        "................",
        "................",
        "................",
        "................",
    ], {
        "O": OUT, "P": (207, 39, 245, 255), "H": (244, 175, 255, 255), "D": (132, 18, 164, 255),
    })

    # 6. Kills (Espada naranja #F58E27)
    draw_icon_pattern("ico_kills", [
        "................",
        "..........OOOO..",
        ".........OAHHO..",
        "........OAHHAO..",
        ".......OAHHAO...",
        "......OAHHAO....",
        ".....OAHHAO.....",
        "...OOAHHAO......",
        "..OYYAAAO.......",
        "...OYYYO........",
        "..OWOYYO........",
        ".OWWO.OO........",
        ".OOO............",
        "................",
        "................",
        "................",
    ], {
        "O": OUT, "A": (245, 142, 39, 255), "H": (255, 224, 145, 255),
        "Y": (255, 210, 62, 255), "W": (148, 86, 36, 255),
    })

    # 7. Muertes (Calavera roja #F52727)
    draw_icon_pattern("ico_muertes", [
        "................",
        "....OOOOOOOO....",
        "...ORRRRRRRRO...",
        "..ORHHHHHHHHRO..",
        "..ORRRRRRRRRRO..",
        "..ORROORROORRO..",
        "..ORROORROORRO..",
        "..ORRRRRRRRRRO..",
        "...ORRRRRRRRO...",
        "....ORRORROR....",
        "....ORRORROR....",
        ".....OOOOOO.....",
        "................",
        "................",
        "................",
        "................",
    ], {
        "O": OUT, "R": (245, 39, 39, 255), "H": (255, 165, 165, 255),
    })

    # 8. Team (Estandarte amarillo #FEEB00)
    draw_icon_pattern("ico_team", [
        "................",
        "..OO............",
        "..OWOOOOOOOOO...",
        "..OWOYYYYYYYYO..",
        "..OWOYHHHHHHYO..",
        "..OWOYYYYYYYYO..",
        "..OWOYYYYDDYYO..",
        "..OWOYYYYYYYYO..",
        "..OWOOOOOOOOO...",
        "..OWO...........",
        "..OWO...........",
        "..OWO...........",
        "..OOO...........",
        "................",
        "................",
        "................",
    ], {
        "O": OUT, "W": (220, 226, 236, 255), "Y": (254, 235, 0, 255),
        "H": (255, 250, 175, 255), "D": (198, 156, 12, 255),
    })


def build_ia_config() -> None:
    yml = """info:
  namespace: thundermc_sb
font_images:
  sb_top_1:
    path: font/sb_top_1
    scale_ratio: 10
    y_position: 8
    symbol: "\\uE951"
  sb_bot_1:
    path: font/sb_bot_1
    scale_ratio: 10
    y_position: 8
    symbol: "\\uE953"
  ico_rank:
    path: font/ico_rank
    scale_ratio: 9
    y_position: 8
    symbol: "\\uE955"
  ico_zafiros:
    path: font/ico_zafiros
    scale_ratio: 9
    y_position: 8
    symbol: "\\uE956"
  ico_dinero:
    path: font/ico_dinero
    scale_ratio: 9
    y_position: 8
    symbol: "\\uE957"
  ico_almas:
    path: font/ico_almas
    scale_ratio: 9
    y_position: 8
    symbol: "\\uE958"
  ico_jugado:
    path: font/ico_jugado
    scale_ratio: 9
    y_position: 8
    symbol: "\\uE959"
  ico_kills:
    path: font/ico_kills
    scale_ratio: 9
    y_position: 8
    symbol: "\\uE95A"
  ico_muertes:
    path: font/ico_muertes
    scale_ratio: 9
    y_position: 8
    symbol: "\\uE95B"
  ico_team:
    path: font/ico_team
    scale_ratio: 9
    y_position: 8
    symbol: "\\uE95C"
"""
    with open(os.path.join(CONFIG_DIR, "scoreboard_navidad.yml"), "w", encoding="utf-8") as f:
        f.write(yml)


if __name__ == "__main__":
    build_top_garland()
    build_bot_garland()
    build_line_icons()
    build_ia_config()
    print("Generated static garlands + 8 line icons in:", OUT_DIR)

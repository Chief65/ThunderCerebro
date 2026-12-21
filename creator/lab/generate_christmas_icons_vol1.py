import os
from PIL import Image

OUT_DIR = os.path.join("creator", "output", "christmas_icons")
TEX_DIR = os.path.join(OUT_DIR, "assets", "christmas_icons", "textures", "item")
CFG_DIR = os.path.join(OUT_DIR, "configs")
os.makedirs(TEX_DIR, exist_ok=True)
os.makedirs(CFG_DIR, exist_ok=True)

# Paleta fiel al pack Christmas Icons Vol.1
PAL = {
    ".": (0, 0, 0, 0),
    # Rojos
    "R": (228, 30, 38, 255),      # rojo vivo
    "r": (168, 18, 26, 255),      # rojo sombra
    "D": (110, 10, 16, 255),      # rojo muy oscuro / contorno
    "H": (255, 110, 110, 255),    # brillo rojo
    # Blancos / Nieve / Leche
    "W": (248, 248, 250, 255),    # blanco puro
    "w": (210, 214, 224, 255),    # blanco sombra
    "M": (242, 236, 218, 255),    # leche crema
    "m": (216, 208, 188, 255),    # leche sombra
    # Verdes
    "G": (36, 178, 86, 255),      # verde brillante
    "g": (20, 122, 56, 255),      # verde medio
    "v": (12, 74, 34, 255),       # verde oscuro
    "L": (86, 220, 120, 255),     # verde luz
    # Dorados / Amarillos
    "Y": (255, 224, 72, 255),     # amarillo oro brillante
    "y": (218, 162, 34, 255),     # oro sombra
    "o": (146, 94, 18, 255),      # oro oscuro
    "C": (255, 248, 200, 255),    # crema brillante (centro estrella)
    # Marrones (jengibre, reno, botas)
    "B": (176, 106, 52, 255),     # jengibre
    "b": (128, 72, 32, 255),      # jengibre sombra
    "N": (118, 78, 52, 255),      # reno marrón
    "n": (78, 48, 32, 255),       # reno sombra
    "K": (42, 30, 28, 255),       # negro/carbón suave
    "k": (22, 18, 22, 255),       # negro puro
    # Piel
    "P": (244, 192, 152, 255),    # piel clara
    "p": (208, 148, 112, 255),    # piel sombra
    # Grises / Cristal / Patines / Saco
    "S": (182, 188, 200, 255),    # gris claro
    "s": (124, 130, 144, 255),    # gris medio
    "z": (74, 78, 92, 255),       # gris oscuro
    # Fucsia / Rosa regalo
    "F": (232, 34, 106, 255),     # fucsia vivo
    "f": (172, 18, 74, 255),      # fucsia sombra
    "e": (112, 10, 48, 255),      # fucsia oscuro
}

ICONS: dict[str, tuple[str, list[str]]] = {
    "baston_caramelo": (
        "&c&lBastón de Caramelo",
        [
            ".......rrrr.....",
            "......rRRRRR....",
            ".....rRWWRWWR...",
            ".....RWW..RWR...",
            ".....rWR..rWr...",
            "......r...WW....",
            ".........rWR....",
            "........rRW.....",
            ".......rWW......",
            "......rWR.......",
            ".....rRW........",
            "....rWW.........",
            "...rWR..........",
            "..rRW...........",
            "..WW............",
            "..w.............",
        ],
    ),
    "bola_navidad": (
        "&c&lBola de Navidad",
        [
            ".......yY.......",
            "......oYYo......",
            "......oyyo......",
            ".....rRRRRr.....",
            "....rRRHHHRr....",
            "...rRRHWWWRRr...",
            "...RWRWWRRRRR...",
            "...RRRRRRRRRr...",
            "...RRRRRRRRrr...",
            "...RRRRRRRrrD...",
            "....rRRRRrrD....",
            "....rRrrrrDD....",
            ".....rDDDDD.....",
            "................",
            "................",
            "................",
        ],
    ),
    "arbol_navidad": (
        "&a&lÁrbol de Navidad",
        [
            ".......YY.......",
            ".......yy.......",
            "......gGGg......",
            ".....gGRGGg.....",
            ".....gGGGGg.....",
            "....gGGYGGGg....",
            "...gLGGGGGRGg...",
            "...gGGGGGGGGv...",
            "..gGGRGGYGGGGv..",
            "..gGGGGGGGGGGv..",
            ".gLGGGGGRGGGGgv.",
            ".gGGGGGGGGYGGgv.",
            "gGGGGGvGGGGGggv.",
            ".vvvv..bb..vvv..",
            ".......bb.......",
            "......bbbb......",
        ],
    ),
    "galleta_jengibre": (
        "&6&lGalleta de Jengibre",
        [
            "......bBBb......",
            ".....bBBBBb.....",
            ".....BKBKBb.....",
            ".....BRRRBb.....",
            "......bBBb......",
            "..bBBBBBBBBBBb..",
            ".bBBBBWWWWBBBBb.",
            ".bBBbBWWWWBbBBb.",
            "..bb.BBRRBB.bb..",
            ".....BBBBBb.....",
            ".....BBWWBb.....",
            ".....BBBBBb.....",
            "....bBB..BBb....",
            "...bBBb..bBBb...",
            "...bbb....bbb...",
            "................",
        ],
    ),
    "reno": (
        "&6&lReno Navideño",
        [
            "..w...w.........",
            "...w.w..........",
            "...sSs..........",
            "..nNNNn.........",
            ".RNNNNn.........",
            ".rNNNnn.........",
            "..nRRn..........",
            "...nRRNNNNNn....",
            "...nNNNNNNNNn...",
            "...nNNNNNNNNNn..",
            "...nNNNNNNNNnn..",
            "...nNNn...nNNn..",
            "...nNNn...nNNn..",
            "...nKKn...nKKn..",
            "................",
            "................",
        ],
    ),
    "cabeza_santa": (
        "&c&lCabeza de Santa",
        [
            ".....rRRRRr.....",
            "....rRRRRRRr....",
            "...rRRRRRRRRr...",
            "...wWWWWWWWWw...",
            "..wWWWWWWWWWWw..",
            "..wPPPPPPPPPPw..",
            "..wPKPPPKPPPPw..",
            "..wPPPRRPPPPPp..",
            "..wWWWWWWWWWWw..",
            "..wWWWWWWWWWWw..",
            "...wWWWWWWWWw...",
            "...wWWWWWWWWw...",
            "....wWWWWWWw....",
            ".....wwwwww.....",
            "................",
            "................",
        ],
    ),
    "duende_rojo": (
        "&a&lDuende Navideño",
        [
            "......rRRr......",
            ".....rRRRRr.....",
            "....rRRRRRRr....",
            "....wWWWWWWw....",
            "...pPPPPPPPPp...",
            "..pPPKPPPKPPp...",
            "...pPPPPPPPPp...",
            "....pPPRRPPp....",
            "....gGGGGGGg....",
            "...gGGGGGGGGg...",
            "...pGYYYYYYGp...",
            "....gGGGGGGg....",
            "....gGG..GGg....",
            "....bBb..bBb....",
            "....bbb..bbb....",
            "................",
        ],
    ),
    "trineo": (
        "&c&lTrineo Navideño",
        [
            "................",
            "......yYYy......",
            ".....yYYYYy.....",
            "....rFFYYFFr....",
            "...rRRRRRRRRr...",
            "..rRRRRYYRRRRr..",
            "..rRRRRRRRRRRr..",
            "..DrrrrrrrrrrD..",
            "...yyyyyyyyyy...",
            "..zSSSSSSSSSSz..",
            ".zSs........sSz.",
            ".zz..........zz.",
            "................",
            "................",
            "................",
            "................",
        ],
    ),
    "vaso_leche": (
        "&f&lVaso de Leche",
        [
            "................",
            "....sSSSSSSs....",
            "...sSWWWWWWSs...",
            "...sSMMMMMMSs...",
            "...sSMMMMMMSs...",
            "...sSMMMMMMSs...",
            "...sSMMMmmMSs...",
            "...sSMMMmmMSs...",
            "...sSMMMmmMSs...",
            "....sSMmmMSs....",
            "....sSMmmMSs....",
            "....sSMmmMSs....",
            "....sSmmmmSs....",
            ".....ssssss.....",
            "................",
            "................",
        ],
    ),
    "regalo": (
        "&d&lRegalo Festivo",
        [
            ".....yY..Yy.....",
            "....yYYyyYYy....",
            ".....yyYYyy.....",
            "...fFFFYYFFFf...",
            "..fFFFFYYFFFFf..",
            "..fFFFFYYFFFFf..",
            "..YYYYYYYYYYYY..",
            "..YYYYYYYYYYYY..",
            "..fFFFFYYFFFFf..",
            "..fFFFFYYFFFFf..",
            "..effffyyffffe..",
            "...efffyyfffe...",
            "....eeeeeeee....",
            "................",
            "................",
            "................",
        ],
    ),
    "santa_completo": (
        "&c&lPapá Noel",
        [
            ".....rRRRRr.....",
            "....rRRRRRRr....",
            "....wWWWWWWw....",
            "....pPPPPPPp....",
            "....wWWWWWWw....",
            "....wWWWWWWw....",
            "...rRRRRRRRRr...",
            "..rRRRRRRRRRRr..",
            "..wRkkKYYKkkRw..",
            "...rRRRRRRRRr...",
            "...wWWWWWWWWw...",
            "....rRR..RRr....",
            "....kKK..KKk....",
            "....kkk..kkk....",
            "................",
            "................",
        ],
    ),
    "duende_verde": (
        "&2&lElfo del Taller",
        [
            "......gGGg......",
            ".....gGGGGg.....",
            "....gGGGGGGggw..",
            "....gGGGGGGg....",
            "...pPPPPPPPPp...",
            "..pPPKPPPKPPp...",
            "...pPPPPPPPPp...",
            "....gGGGGGGg....",
            "...vGGGGGGGGv...",
            "...pGkkYYkkGp...",
            "....vGGGGGGv....",
            "....vGG..GGv....",
            "....kKK..KKk....",
            "....kkk..kkk....",
            "................",
            "................",
        ],
    ),
    "estrella": (
        "&e&lEstrella de Navidad",
        [
            ".......YY.......",
            "......yYYy......",
            "......YCCY......",
            ".....yYCCYy.....",
            ".yYYYYCCCCYYYYy.",
            "..yYYCCCCCCYYy..",
            "...yYCCCCCCYy...",
            "....yCCCCCCy....",
            "....yCCCCCCy....",
            "...yYCCYYCCYy...",
            "...YCCy..yCCY...",
            "..yCYy....yYCy..",
            "..yy........yy..",
            "................",
            "................",
            "................",
        ],
    ),
    "gorro_santa": (
        "&c&lGorro de Santa",
        [
            "................",
            "..........yY....",
            "........rrYY....",
            "......rRRRRr....",
            ".....rRRRRRRr...",
            "....rRRRRRRRRr..",
            "...rRRRRRRRRRr..",
            "...rRRRRRRRRr...",
            "..wWWWWWWWWWWw..",
            ".wWWWWWWWWWWWWw.",
            ".wWWWWWWWWWWWWw.",
            "..wwwwwwwwwwww..",
            "................",
            "................",
            "................",
            "................",
        ],
    ),
    "santa_saco": (
        "&c&lSanta con Saco",
        [
            ".....rRRRRr.....",
            "....rRRRRRRr....",
            "....wWWWWWWw....",
            "....pPPPPPPp....",
            "....wWWWWWWw....",
            "...rRRRRRRRRr...",
            "..rRRRRRRRRRRr..",
            ".sSrkkKYYKkkRr..",
            "sSSSrRRRRRRRRr..",
            "sSSswWWWWWWWWw..",
            ".zz..rRR..RRr...",
            ".....kKK..KKk...",
            ".....kkk..kkk...",
            "................",
            "................",
            "................",
        ],
    ),
    "corona_navidad": (
        "&2&lCorona Navideña",
        [
            "................",
            ".....gGGGGg.....",
            "...gGGLGGGgGg...",
            "..gGGGgvvgGGGg..",
            "..gGGv....vGGg..",
            ".gGGv......vGGg.",
            ".gGGv......vGGg.",
            ".gGGv......vGGg.",
            "..gGGv....vGGg..",
            "..gGGgrRRrgGGg..",
            "...gGRRRRRRGg...",
            "....rRRrRrRRr...",
            "...rRRr..rRRr...",
            "...rrr....rrr...",
            "................",
            "................",
        ],
    ),
}


def render_icon(grid: list[str]) -> Image.Image:
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(grid[:16]):
        for x, ch in enumerate(row[:16]):
            px[x, y] = PAL.get(ch, (0, 0, 0, 0))
    return im


def main() -> None:
    preview = Image.new("RGBA", (8 * 16 * 6, 2 * 16 * 6), (36, 36, 42, 255))
    yml_lines = [
        "info:",
        "  namespace: christmas_icons",
        "items:",
    ]

    for idx, (item_id, (disp_name, grid)) in enumerate(ICONS.items()):
        im = render_icon(grid)
        im.save(os.path.join(TEX_DIR, f"{item_id}.png"))

        col = idx % 8
        row = idx // 8
        up = im.resize((16 * 6, 16 * 6), Image.NEAREST)
        preview.paste(up, (col * 16 * 6, row * 16 * 6), up)

        yml_lines.extend([
            f"  {item_id}:",
            f'    display_name: "{disp_name}"',
            "    resource:",
            "      material: PAPER",
            "      generate: true",
            "      textures:",
            f"        - item/{item_id}",
        ])

    preview.save(os.path.join(OUT_DIR, "preview_16_icons.png"))
    with open(os.path.join(CFG_DIR, "christmas_icons.yml"), "w", encoding="utf-8") as f:
        f.write("\n".join(yml_lines) + "\n")

    print(f"Generados {len(ICONS)} iconos en {TEX_DIR} y config en {CFG_DIR}/christmas_icons.yml")


if __name__ == "__main__":
    main()

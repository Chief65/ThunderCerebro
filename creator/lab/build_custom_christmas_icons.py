import os
from PIL import Image

OUT_DIR = os.path.join("creator", "output", "christmas_icons_custom")
TEX_DIR = os.path.join(OUT_DIR, "assets", "christmas_icons_custom", "textures", "item")
CFG_DIR = os.path.join(OUT_DIR, "configs")
os.makedirs(TEX_DIR, exist_ok=True)
os.makedirs(CFG_DIR, exist_ok=True)

PAL_SANTA = {
    ".": (0, 0, 0, 0),
    "O": (132, 22, 32, 255),
    "r": (182, 28, 40, 255),
    "R": (228, 42, 54, 255),
    "H": (255, 92, 98, 255),
    "Q": (146, 164, 192, 255),
    "w": (198, 212, 232, 255),
    "M": (230, 238, 248, 255),
    "W": (252, 254, 255, 255),
    "K": (168, 108, 82, 255),
    "p": (228, 164, 130, 255),
    "P": (252, 198, 164, 255),
    "B": (248, 148, 144, 255),
    "N": (236, 62, 72, 255),
    "n": (196, 36, 48, 255),
    "E": (38, 34, 48, 255),
}

SANTA_BALANCED_16 = [
    ".....OOOOOO.....",
    "....OHRRRRRO....",
    "...OHRRRRRrrO...",
    "...ORRRRRRrOOQ..",
    "..QWWWWWWWWQMWQ.",
    "..QMMMMMMMMwWWQ.",
    "..KPPEPPPPPEPKQ.",
    "..KPBPPNNPPBPK..",
    "..QWWwwNNwwWWQ..",
    "..QWWWWWWWWWWQ..",
    "..QMWWWWWWWWMQ..",
    "...QMWWWWWWMQ...",
    "...QwMMMMMMwQ...",
    "....QwwwwwwQ....",
    ".....QQQQQQ.....",
    "................",
]

# Paleta refinada 5 tonos oro + muérdago verde/rojo en esquina
PAL_MONEDA = {
    ".": (0, 0, 0, 0),
    "C": (255, 246, 194, 255),   # brillo crema suave
    "L": (255, 224, 102, 255),   # oro claro
    "Y": (248, 186, 42, 255),    # oro medio
    "M": (222, 148, 24, 255),    # oro sombra suave
    "O": (186, 108, 16, 255),    # oro grabado / profundo
    "G": (52, 192, 84, 255),     # muérdago verde luz
    "g": (24, 126, 54, 255),     # muérdago verde sombra
    "R": (242, 52, 62, 255),     # baya roja luz
    "r": (184, 26, 38, 255),     # baya roja sombra
}

# Moneda 14x14 centrada (1px margen en los 4 lados), totalmente simétrica y refinada con calavera centrada
MONEDA_BASE_16 = [
    "................",
    ".....LLLLLL.....",
    "...LLCCCCCCLL...",
    "..LCYYMMMMYYCL..",
    "..LYMCCCCCCMYL..",
    ".LYMCYYYYYYCMYL.",
    ".LYMCYYYYYYCMYL.",
    ".LYMCYOYYOYCMYL.",
    ".LYMCYYYYYYCMYL.",
    ".LYMMOYOOYOMMYL.",
    "..LYMOOOOOOMYL..",
    "..LMYYMMMMYYML..",
    "...MMOOOOOOMM...",
    ".....MMMMMM.....",
    "................",
    "................",
]

# Moneda navideña simétrica con sombrero de Santa visible y muérdago verde/rojo en esquina superior derecha
MONEDA_GRABADA_16 = [
    "................",
    ".....LLLLLgG....",
    "...LLCCCCgGRr...",
    "..LCYYMMMMYYgG..",
    "..LYMCCCCCCMYg..",
    ".LYMCOOOOOOCMYL.",
    ".LYMCOOOOOOCMYL.",
    ".LYMCCCCCCCCMYL.",
    ".LYMCYOYYOYCMYL.",
    ".LYMCCCOOCCCMYL.",
    "..LYMCCCCCCMYL..",
    "..LMYYCCCCYYML..",
    "...MMOOOOOOMM...",
    ".....MMMMMM.....",
    "................",
    "................",
]


def build_grid_16(grid: list[str], pal: dict[str, tuple[int, int, int, int]]) -> Image.Image:
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            px[x, y] = pal[ch]
    return im


def save_preview(img: Image.Image, path: str) -> None:
    prev = img.resize((16 * 12, 16 * 12), Image.NEAREST)
    bg = Image.new("RGBA", prev.size, (34, 34, 42, 255))
    bg.paste(prev, (0, 0), prev)
    bg.save(path)


def main() -> None:
    santa = build_grid_16(SANTA_BALANCED_16, PAL_SANTA)
    santa.save(os.path.join(TEX_DIR, "cabeza_santa.png"))
    save_preview(santa, os.path.join(OUT_DIR, "preview_cabeza_santa.png"))

    moneda = build_grid_16(MONEDA_GRABADA_16, PAL_MONEDA)
    moneda.save(os.path.join(TEX_DIR, "moneda_navidad.png"))
    save_preview(moneda, os.path.join(OUT_DIR, "preview_moneda_navidad.png"))

    moneda_base = build_grid_16(MONEDA_BASE_16, PAL_MONEDA)
    moneda_base.save(os.path.join(TEX_DIR, "moneda_base.png"))
    save_preview(moneda_base, os.path.join(OUT_DIR, "preview_moneda_base.png"))

    yml = "\n".join([
        "info:",
        "  namespace: christmas_icons_custom",
        "items:",
        "  cabeza_santa:",
        '    display_name: "&c&lCabeza de Santa Claus"',
        "    resource:",
        "      material: PAPER",
        "      generate: true",
        "      textures:",
        "        - item/cabeza_santa",
        "  moneda_navidad:",
        '    display_name: "&6&lMoneda de Oro Navideña"',
        "    resource:",
        "      material: PAPER",
        "      generate: true",
        "      textures:",
        "        - item/moneda_navidad",
        "  moneda_base:",
        '    display_name: "&6&lMoneda de Oro Base"',
        "    resource:",
        "      material: PAPER",
        "      generate: true",
        "      textures:",
        "        - item/moneda_base",
        "",
    ])
    with open(os.path.join(CFG_DIR, "christmas_icons_custom.yml"), "w", encoding="utf-8") as f:
        f.write(yml)
    print("Generados cabeza_santa, moneda_base y moneda_navidad")


if __name__ == "__main__":
    main()

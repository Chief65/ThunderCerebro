"""
Generador de 5 llaves 16x16 para las cajas de ThunderMC (Super, Rara, Epica, Mitica, Divina)
siguiendo el estilo Chunky Beveled 2.5D de la skill pixelart-llaves-thundermc.
"""

from pathlib import Path
from typing import Dict, List, Tuple
from PIL import Image, ImageDraw

RGBA = Tuple[int, int, int, int]


def hex_rgba(h: str) -> RGBA:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


TRANSPARENT: RGBA = (0, 0, 0, 0)

# Matrices 16x16 (16 filas x 16 columnas)
# Leyenda común:
# . = transparente
# O = outline tintado oscuro
# S = shadow (sombra profunda con hue-shift)
# M = mid (tono medio)
# B = base (color principal)
# H = highlight (brillo especular top-left)
# W = blanco radiante / brillo extremo
# G/g = gema o metal secundario (G = brillo gema, g = sombra gema)
# A/a = acento dorado/secundario (A = brillo, a = sombra)

KEYS: Dict[str, Tuple[List[str], Dict[str, RGBA]]] = {
    # 1. SUPER (Verde esmeralda/menta - Cabeza compacta hexagonal con agujero central)
    "key_super": (
        [
            "................",
            ".....OOOOOO.....",
            "....OHHBBBBO....",
            "...OHBBOOOBSO...",
            "...OBBO..OBSO...",
            "...OBBOOOOBSO...",
            "...OBBBBBSSSO...",
            "....OSSSSSSO....",
            ".....OHBBBO.....",
            ".....OBBSO......",
            ".....OBBSOOO....",
            ".....OBBSBBO....",
            ".....OBBSOOO....",
            ".....OBBSBBO....",
            ".....OSSSSSO....",
            "......OOOOO.....",
        ],
        {
            ".": TRANSPARENT,
            "O": hex_rgba("#0B3B1E"),
            "S": hex_rgba("#146E3A"),
            "M": hex_rgba("#22A856"),
            "B": hex_rgba("#45E068"),
            "H": hex_rgba("#A8FFAC"),
        },
    ),
    # 2. RARA (Cian/Azul hielo - Cabeza rombo/diamante facetado con nucleo brillante y collarin)
    "key_rara": (
        [
            "................",
            "......OOOO......",
            "....OOHBBBOO....",
            "...OHHBWWBBSO...",
            "..OHBBWGGWBBSO..",
            "..OBBBGGGGgBSO..",
            "...OBBBggBBSSO..",
            "....OOBBBSSOO...",
            ".....OOHBBO.....",
            "....OHBBBBBO....",
            ".....OOBBSO.....",
            ".....OBBSOOO....",
            ".....OBBSBBBO...",
            ".....OBBSO......",
            ".....OBBSBBBO...",
            "......OOOOOOO...",
        ],
        {
            ".": TRANSPARENT,
            "O": hex_rgba("#0A2A52"),
            "S": hex_rgba("#125B9E"),
            "B": hex_rgba("#2EB8FF"),
            "H": hex_rgba("#9CEBFF"),
            "W": hex_rgba("#E8FCFF"),
            "G": hex_rgba("#70F5FF"),
            "g": hex_rgba("#1987D1"),
        },
    ),
    # 3. EPICA (Morado amatista - Cabeza de caliz/corona con puntas laterales y gema magenta)
    "key_epica": (
        [
            "................",
            "...OO......OO...",
            "..OHBOOOOOOBSO..",
            "..OBBHHBBBBBSSO.",
            "..OHBBGGGGgBSSO.",
            "...OBBGGGGgSSO..",
            "....OOBBBBSSO...",
            "....OOHBBBOO....",
            "...OHBBBBSSSO...",
            "....OOBBSSOO....",
            ".....OBBSOOOO...",
            ".....OBBSBBBO...",
            ".....OBBSOOOO...",
            ".....OBBSBBBO...",
            ".....OSSSSSSO...",
            "......OOOOOO....",
        ],
        {
            ".": TRANSPARENT,
            "O": hex_rgba("#2A0C45"),
            "S": hex_rgba("#591D8A"),
            "B": hex_rgba("#9B4DFF"),
            "H": hex_rgba("#DFB3FF"),
            "G": hex_rgba("#FF6BFF"),
            "g": hex_rgba("#B81DD1"),
        },
    ),
    # 4. MITICA (Rojo rubi + acentos dorados - Silueta amplia con cuernos/cresta y gema solar)
    "key_mitica": (
        [
            "..OO........OO..",
            ".OHBO..OO..OBSO.",
            ".OBBOOOBBOOOBSO.",
            "..OBHHBBBWWBBSO.",
            "..OHBBWAAAWBBSO.",
            "...OBBAAaaABSSO.",
            "....OOBBBBSSOO..",
            ".....OOAAOO.....",
            "....OAAaaAAO....",
            ".....OOBBSO.....",
            ".....OBBSOOO....",
            ".....OBBSAAAO...",
            ".....OBBSO......",
            ".....OBBSAAAO...",
            ".....OSSSSSSO...",
            "......OOOOOO....",
        ],
        {
            ".": TRANSPARENT,
            "O": hex_rgba("#420715"),
            "S": hex_rgba("#8F1126"),
            "B": hex_rgba("#E8273E"),
            "H": hex_rgba("#FF8F9B"),
            "W": hex_rgba("#FFF0B8"),
            "A": hex_rgba("#FFCC29"),
            "a": hex_rgba("#C7720E"),
        },
    ),
    # 5. DIVINA (Oro solar + alas radiantes blancas + gema celeste celestial)
    "key_divina": (
        [
            "......OOOO......",
            ".OOO.OHWWBO.OOO.",
            "OWWBOOBWWBOOOBWO",
            "OWWWHHBBBBBBWWWO",
            ".OOWBBGGGGgBWWO.",
            "..OOBBGGGGgSSO..",
            "...OOOBBBBSSOO..",
            "....OOHWWBBOO...",
            "...OHWBBBBWSSO..",
            "....OOBBSSOO....",
            ".....OBBSOOOO...",
            ".....OBBSWWBBO..",
            ".....OBBSOOOO...",
            ".....OBBSWWBBO..",
            ".....OSSSSSSSO..",
            "......OOOOOOO...",
        ],
        {
            ".": TRANSPARENT,
            "O": hex_rgba("#592A04"),
            "S": hex_rgba("#B85B06"),
            "B": hex_rgba("#FFB81C"),
            "H": hex_rgba("#FFEE66"),
            "W": hex_rgba("#FFFFFF"),
            "G": hex_rgba("#80F5FF"),
            "g": hex_rgba("#24A8E0"),
        },
    ),
}


def render_key(grid: List[str], palette: Dict[str, RGBA]) -> Image.Image:
    assert len(grid) == 16, f"Expected 16 rows, got {len(grid)}"
    img = Image.new("RGBA", (16, 16), TRANSPARENT)
    for y, row in enumerate(grid):
        assert len(row) == 16, f"Row {y} length {len(row)} != 16"
        for x, ch in enumerate(row):
            img.putpixel((x, y), palette[ch])
    return img


def build_preview_sheet(keys: List[Tuple[str, Image.Image]], out_path: Path) -> None:
    scale = 12
    slot_pad = 16
    slot_size = 16 * scale + 24
    cols = len(keys)
    w = cols * slot_size + (cols + 1) * slot_pad
    h = slot_size + 70
    canvas = Image.new("RGBA", (w, h), hex_rgba("#1E122B"))
    draw = ImageDraw.Draw(canvas)

    for idx, (name, icon) in enumerate(keys):
        sx = slot_pad + idx * (slot_size + slot_pad)
        sy = 20
        # Marco estilo slot GUI Minecraft
        draw.rectangle([sx, sy, sx + slot_size, sy + slot_size], fill=hex_rgba("#8B8B8B"))
        draw.line([(sx, sy), (sx + slot_size, sy)], fill=hex_rgba("#373737"), width=3)
        draw.line([(sx, sy), (sx, sy + slot_size)], fill=hex_rgba("#373737"), width=3)
        draw.line([(sx + slot_size, sy), (sx + slot_size, sy + slot_size)], fill=hex_rgba("#FFFFFF"), width=3)
        draw.line([(sx, sy + slot_size), (sx + slot_size, sy + slot_size)], fill=hex_rgba("#FFFFFF"), width=3)

        scaled = icon.resize((16 * scale, 16 * scale), Image.Resampling.NEAREST)
        canvas.paste(scaled, (sx + 12, sy + 12), scaled)
        label = name.replace("key_", "").upper()
        draw.text((sx + slot_size // 2 - len(label) * 3, sy + slot_size + 14), label, fill=hex_rgba("#FFFFFF"))

    canvas.save(out_path)


def main() -> None:
    out_dir = Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\textures\keys")
    out_dir.mkdir(parents=True, exist_ok=True)
    rendered: List[Tuple[str, Image.Image]] = []
    for name, (grid, palette) in KEYS.items():
        img = render_key(grid, palette)
        img.save(out_dir / f"{name}.png")
        rendered.append((name, img))
        print(f"Saved {name}.png (16x16)")

    preview_path = out_dir / "keys_preview_sheet.png"
    build_preview_sheet(rendered, preview_path)
    print(f"Saved preview: {preview_path}")


if __name__ == "__main__":
    main()

"""
Genera el glifo de "píldora" de título (estilo cabeceras Lootbox) para teñir dinámicamente
desde el título del inventario (el color del texto multiplica el bitmap en escala de grises).

Salidas (pack thunder_menu, compartido por ThunderMenu y ThunderAtlas):
  - textures/font/title_pill.png   (52x15, escala de grises)
  - assets/thunder_menu/font/row4.json   (+ provider bitmap \\uE200 = píldora, height 15, ascent -5)
  - assets/thunder_menu/font/row4s.json  (ascii height 7, ascent -11 -> sombra 1px más abajo)
"""
import json
from pathlib import Path
from PIL import Image

PACK = Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\thunder_menu_pack")
W, H = 52, 15

BORDER = 82          # ~0.32 x color -> borde profundo (igual que col_sh del Lootbox)
HIGHLIGHT = 255      # brillo superior
TOP, BOT = 236, 166  # degradado vertical interior (top -> bottom)


def build_pill():
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = im.load()
    for y in range(H):
        for x in range(W):
            if x == 0 or x == W - 1 or y == 0 or y == H - 1:
                v = BORDER
            elif y == 1:
                v = HIGHLIGHT
            else:
                t = (y - 2) / max(1, (H - 2) - 2)
                v = round(TOP + (BOT - TOP) * t)
            px[x, y] = (v, v, v, 255)
    out = PACK / "textures" / "font" / "title_pill.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    im.save(out)
    return out


def patch_fonts():
    font_dir = PACK / "assets" / "thunder_menu" / "font"
    row4_path = font_dir / "row4.json"
    row4 = json.loads(row4_path.read_text(encoding="utf-8"))
    providers = [p for p in row4["providers"] if not (p.get("type") == "bitmap" and "title_pill" in p.get("file", ""))]
    providers.append({
        "type": "bitmap",
        "file": "thunder_menu:font/title_pill.png",
        "height": 15,
        "ascent": -5,
        "chars": ["\ue200"],
    })
    row4["providers"] = providers
    row4_path.write_text(json.dumps(row4, indent=2), encoding="utf-8")

    ascii_provider = next(p for p in providers if p.get("file") == "minecraft:font/ascii.png")
    shadow = dict(ascii_provider)
    shadow["ascent"] = ascii_provider["ascent"] - 1
    row4s = {"providers": [shadow]}
    (font_dir / "row4s.json").write_text(json.dumps(row4s, indent=2), encoding="utf-8")


if __name__ == "__main__":
    p = build_pill()
    patch_fonts()
    print("OK pill:", p)

import os
from PIL import Image

OUT_DIR = os.path.join("creator", "output", "thundermc_sb")
FONT_TEX_DIR = os.path.join(OUT_DIR, "assets", "thundermc_sb", "textures", "font")
os.makedirs(FONT_TEX_DIR, exist_ok=True)

OUT = (16, 16, 22, 255)


def draw_icon_pattern(name: str, grid: list[str], palette: dict[str, tuple[int, int, int, int]]) -> None:
    """Dibuja un icono 16x16 limpio a partir de un patrón de 16x16 caracteres."""
    assert len(grid) == 16, f"{name}: height {len(grid)} != 16"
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


def build_top_icons() -> None:
    # 1. Ping / Conexión (3 barras en progreso en gris &7 #AAAAAA, bajadas a filas 2..13)
    draw_icon_pattern(
        "ico_ping",
        [
            "................",
            "................",
            ".........OOOOO..",
            ".........OHHHO..",
            ".........OGGGO..",
            ".....OOOOOGGGO..",
            ".....OHHHOGGGO..",
            ".....OGGGOGGGO..",
            ".OOOOOGGGOGGGO..",
            ".OHHHOGGGOGGGO..",
            ".OGGGOGGGOGDDO..",
            ".OGGDOGGDOGDDO..",
            ".ODDDODDDODDDO..",
            ".OOOOOOOOOOOOO..",
            "................",
            "................",
        ],
        {
            "O": OUT,
            "G": (170, 170, 170, 255),  # &7 (#AAAAAA)
            "H": (224, 224, 224, 255),  # Highlight
            "D": (112, 112, 112, 255),  # Sombra interna
        },
    )

    # 2. Jugadores conectados (Silueta simétrica en gris &7 + punto verde online, bajada a filas 2..13)
    draw_icon_pattern(
        "ico_online",
        [
            "................",
            "................",
            ".....OOOOOO.....",
            "....OHHHHHHO....",
            "....OHGGGGHO....",
            "....OGGGGGGO....",
            ".....OOOOOO.....",
            "...OOOOOOOOOO...",
            "..OHHHHHHHHHHO..",
            "..OGGGGGGGGGGO..",
            "..OGGGGGGGGOOO..",
            "..OGGGGGGGOEELO.",
            "..ODDDDDDDOEELO.",
            "...OOOOOOOOOOO..",
            "................",
            "................",
        ],
        {
            "O": OUT,
            "G": (170, 170, 170, 255),  # &7 (#AAAAAA)
            "H": (224, 224, 224, 255),  # Highlight
            "D": (112, 112, 112, 255),  # Sombra interna
            "E": (89, 233, 31, 255),    # Punto verde online (#59E91F)
            "L": (185, 255, 155, 255),  # Brillo punto verde
        },
    )

    # 3. IP / Jugar (Mando compacto estilo consola con D-Pad oscuro y 2 botones nítidos)
    draw_icon_pattern(
        "ico_ip",
        [
            "................",
            "................",
            "................",
            "...OOOOOOOOOO...",
            "..OHHHHHHHHHHO..",
            ".OHGGGGGGGGGGHO.",
            ".OGGKGGGGGGGYGO.",
            ".OGKKKGGGGGGGGO.",
            ".OGGKGGGGGEGGGO.",
            ".OGGDDDDDDDDGGO.",
            ".ODDDDOOOODDDDO.",
            "..OOOO....OOOO..",
            "................",
            "................",
            "................",
            "................",
        ],
        {
            "O": OUT,
            "G": (176, 182, 192, 255),  # Cuerpo plata
            "H": (232, 236, 242, 255),  # Highlight superior
            "D": (112, 118, 128, 255),  # Sombra inferior
            "K": (42, 46, 56, 255),     # D-Pad oscuro
            "Y": (254, 235, 0, 255),    # Botón dorado (#FEEB00)
            "E": (89, 233, 31, 255),    # Botón verde (#59E91F)
        },
    )

    # 4. Dinero (Cubo verde #59E91F con símbolo $ completo y barra vertical)
    draw_icon_pattern(
        "ico_dinero",
        [
            "................",
            "..OOOOOOOOOOO...",
            ".OHHHHHHHHHHHO..",
            ".OHGGGGGGGGDDO..",
            ".OHGGGGOGGGGDO..",
            ".OGGOOOOOOOGDO..",
            ".OGGOGGOGGGGDO..",
            ".OGGOOOOOOOGDO..",
            ".OGGGGGOGGOGDO..",
            ".OGGOOOOOOOGDO..",
            ".OGGGGGOGGGGDO..",
            ".OGDDDDDDDDDDO..",
            ".ODDDDDDDDDDDO..",
            "..OOOOOOOOOOO...",
            "................",
            "................",
        ],
        {
            "O": OUT,
            "G": (89, 233, 31, 255),    # Verde dinero (#59E91F)
            "H": (195, 255, 165, 255),  # Highlight
            "D": (42, 158, 16, 255),    # Sombra interna
        },
    )


if __name__ == "__main__":
    build_top_icons()

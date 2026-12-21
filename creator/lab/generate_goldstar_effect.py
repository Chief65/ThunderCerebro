import os
from PIL import Image

OUT_DIR = os.path.join("creator", "output", "thundermc_sb")
FONT_TEX_DIR = os.path.join(OUT_DIR, "assets", "thundermc_sb", "textures", "font")
os.makedirs(FONT_TEX_DIR, exist_ok=True)

W, H = 96, 32

BG = (20, 17, 26, 255)        # #14111A (purplish-black)
BORDER = (56, 49, 70, 255)    # #383146 (subtle dashed border)

# Metallic gold shading stops (top -> bottom)
GOLD_TOP = (255, 246, 184, 255)   # Bright cream
GOLD_HI = (255, 232, 102, 255)    # Pale yellow
GOLD_MID = (245, 184, 40, 255)    # Warm golden-yellow
GOLD_LOW = (216, 138, 20, 255)    # Amber-orange

SHADOW_BROWN = (90, 44, 8, 255)   # #5A2C08
SHADOW_BLACK = (10, 8, 12, 255)   # #0A080C

# Chunky 8-bit/16-bit pixel font (11px tall, rows 0..10)
GLYPHS = {
    "G": [
        ".######.",
        "##....##",
        "##......",
        "##......",
        "##..####",
        "##....##",
        "##....##",
        "##....##",
        ".######.",
    ],
    "o": [
        "........",
        "........",
        ".#####..",
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##.",
        ".#####..",
    ],
    "l": [
        ".##..",
        ".##..",
        ".##..",
        ".##..",
        ".##..",
        ".##..",
        ".##..",
        ".##..",
        "..##.",
    ],
    "d": [
        ".....##.",
        ".....##.",
        ".######.",
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##.",
        "##...##.",
        ".######.",
    ],
    "S": [
        ".######.",
        "##....##",
        "##......",
        ".#####..",
        ".....##.",
        "......##",
        "......##",
        "##....##",
        ".######.",
    ],
    "t": [
        "..##...",
        "..##...",
        "######.",
        "..##...",
        "..##...",
        "..##...",
        "..##...",
        "..##...",
        "...###.",
    ],
    "a": [
        "........",
        "........",
        ".#####..",
        ".....##.",
        ".######.",
        "##...##.",
        "##...##.",
        "##...##.",
        ".######.",
    ],
    "r": [
        "........",
        "........",
        "##.###..",
        "###..##.",
        "##......",
        "##......",
        "##......",
        "##......",
        "##......",
    ],
}


def render_base_banner() -> Image.Image:
    img = Image.new("RGBA", (W, H), BG)
    px = img.load()

    # Subtle dashed border inset 2px from edges
    for x in range(2, W - 2):
        if (x // 2) % 2 == 0:
            px[x, 2] = BORDER
            px[x, H - 3] = BORDER
    for y in range(2, H - 2):
        if (y // 2) % 2 == 0:
            px[2, y] = BORDER
            px[W - 3, y] = BORDER

    # Compute total text width for "Gold Star"
    text = "Gold Star"
    total_w = 0
    for ch in text:
        if ch == " ":
            total_w += 5
        else:
            total_w += len(GLYPHS[ch][0]) + 1
    total_w -= 1

    start_x = (W - total_w) // 2
    start_y = 11

    # Collect foreground pixels
    fg = set()
    cur_x = start_x
    for ch in text:
        if ch == " ":
            cur_x += 5
            continue
        g = GLYPHS[ch]
        for gy, row in enumerate(g):
            for gx, c in enumerate(row):
                if c == "#":
                    fg.add((cur_x + gx, start_y + gy))
        cur_x += len(g[0]) + 1

    # 1. Black deep drop shadow (+2,+2) and (+1,+2)
    for x, y in fg:
        for dx, dy in [(2, 2), (1, 2), (2, 1)]:
            nx, ny = x + dx, y + dy
            if 0 <= nx < W and 0 <= ny < H and (nx, ny) not in fg:
                px[nx, ny] = SHADOW_BLACK

    # 2. Dark brown bevel (+1,+1), (+1,0), (0,+1)
    for x, y in fg:
        for dx, dy in [(1, 1), (1, 0), (0, 1)]:
            nx, ny = x + dx, y + dy
            if 0 <= nx < W and 0 <= ny < H and (nx, ny) not in fg:
                px[nx, ny] = SHADOW_BROWN

    # 3. Metallic gold fill with top-left highlight & vertical gradient
    for x, y in fg:
        rel_y = y - start_y
        top_open = (x, y - 1) not in fg
        left_open = (x - 1, y) not in fg
        if rel_y <= 1 or (top_open and left_open):
            px[x, y] = GOLD_TOP
        elif rel_y <= 3 or top_open:
            px[x, y] = GOLD_HI
        elif rel_y <= 6:
            px[x, y] = GOLD_MID
        else:
            px[x, y] = GOLD_LOW

    return img


def draw_cross_star(px, cx: int, cy: int, intensity: int) -> None:
    """
    intensity:
      3 = large bright 4-point cross star (radius 2)
      2 = medium bright cross star (radius 1)
      1 = dim grey cross/glint
      0 = single faint pixel
    """
    if intensity == 3:
        center = (255, 255, 255, 255)
        inner = (220, 216, 235, 255)
        outer = (128, 122, 150, 255)
        px[cx, cy] = center
        for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            px[cx + dx, cy + dy] = inner
        for dx, dy in [(-2, 0), (2, 0), (0, -2), (0, 2)]:
            px[cx + dx, cy + dy] = outer
    elif intensity == 2:
        center = (245, 245, 255, 255)
        arm = (145, 140, 168, 255)
        px[cx, cy] = center
        for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            px[cx + dx, cy + dy] = arm
    elif intensity == 1:
        center = (165, 160, 185, 255)
        arm = (82, 76, 98, 255)
        px[cx, cy] = center
        for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            px[cx + dx, cy + dy] = arm
    elif intensity == 0:
        px[cx, cy] = (95, 90, 112, 255)


def build_frames() -> None:
    base = render_base_banner()

    # Coordinates around "Gold Star" matching the video's sparkle positions:
    # (cx, cy): [frame0..frame7 intensities] (-1 = off)
    sparkles = {
        (68, 6):  [3, 2, 1, 2, 3, 2, 3, 2],   # Above space between 't' and 'a'
        (78, 25): [3, 2, 1, 3, 2, 1, 2, 3],   # Bottom-right below 'r'
        (82, 7):  [1, 3, 2, 1, 0, 2, 1, 1],   # Upper-right above 'r'
        (85, 17): [0, 1, 2, 1, 3, 2, 1, 0],   # Mid-right beside 'r'
        (36, 7):  [0, 1, 2, 1, 0, 1, 2, 1],   # Above 'l'
        (29, 8):  [1, 0, 2, 1, 1, 0, 1, 2],   # Above 'o'
        (43, 7):  [0, 0, 1, 2, 1, 0, 0, 1],   # Above 'd'
        (16, 15): [0, 1, 0, 0, 1, 0, 1, 0],   # Left of 'G'
        (64, 24): [1, 0, 1, 0, 0, 1, 0, 1],   # Below 'a'
    }

    for frame_idx in range(8):
        img = base.copy()
        px = img.load()
        for (cx, cy), seq in sparkles.items():
            lvl = seq[frame_idx]
            if lvl >= 0:
                draw_cross_star(px, cx, cy, lvl)
        out_path = os.path.join(FONT_TEX_DIR, f"goldstar_{frame_idx + 1}.png")
        img.save(out_path)
        print(f"Saved {out_path}")


if __name__ == "__main__":
    build_frames()

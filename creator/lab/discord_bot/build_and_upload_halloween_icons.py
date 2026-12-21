import base64
import json
import os
import time
import urllib.error
import urllib.request
from PIL import Image, ImageDraw

script_dir = r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\discord_bot"
icons_dir = r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\renders\discord_icons"
os.makedirs(icons_dir, exist_ok=True)
env_path = os.path.join(script_dir, ".env")

token = None
with open(env_path, "r", encoding="utf-8") as f:
    for line in f:
        if line.startswith("DISCORD_BOT_TOKEN="):
            token = line.split("=", 1)[1].strip()

if not token:
    raise RuntimeError("No se encontró DISCORD_BOT_TOKEN en .env")

APP_ID = "1552716487100342404"
SIZE = 512
FINAL_QUAD_MASTER = 256

ORANGE = (255, 122, 0, 255)
TRANSPARENT_ORANGE = (255, 122, 0, 0)


def clean_rgba(img, target_size, solid_color, transparent_color):
    resized = img.resize((target_size, target_size), Image.Resampling.LANCZOS)
    alpha = resized.split()[3]
    clean = Image.new("RGBA", (target_size, target_size), transparent_color)
    solid = Image.new("RGBA", (target_size, target_size), solid_color)
    clean.paste(solid, mask=alpha)
    return clean


def add_corner_anchors(tile, rgb=(255, 122, 0)):
    px = tile.load()
    w, h = tile.size
    for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        if px[x, y][3] == 0:
            px[x, y] = (rgb[0], rgb[1], rgb[2], 1)
    return tile


def save_quad_icon(img, prefix):
    master = clean_rgba(img, FINAL_QUAD_MASTER, ORANGE, TRANSPARENT_ORANGE)
    quads = {
        "tl": master.crop((0, 0, 128, 128)),
        "tr": master.crop((128, 0, 256, 128)),
        "bl": master.crop((0, 128, 128, 256)),
        "br": master.crop((128, 128, 256, 256)),
    }
    paths = {}
    for qname, tile in quads.items():
        tile = add_corner_anchors(tile, ORANGE[:3])
        p = os.path.join(icons_dir, f"quad_hw_{prefix}_{qname}.png")
        tile.save(p, "PNG")
        paths[qname] = p
    return paths


# 1. Calabaza Jack-o'-lantern
def make_calabaza():
    img = Image.new("RGBA", (SIZE, SIZE), TRANSPARENT_ORANGE)
    d = ImageDraw.Draw(img)
    # Tallo
    d.polygon([(236, 48), (288, 38), (274, 128), (228, 128)], fill=ORANGE)
    # Cuerpo calabaza
    d.ellipse((56, 120, 456, 456), fill=ORANGE)
    # Ojos triangulares
    d.polygon([(142, 268), (186, 198), (222, 268)], fill=TRANSPARENT_ORANGE)
    d.polygon([(290, 268), (326, 198), (370, 268)], fill=TRANSPARENT_ORANGE)
    # Boca dentada
    d.polygon([
        (132, 330), (182, 362), (218, 332), (256, 366),
        (294, 332), (330, 362), (380, 330),
        (356, 396), (298, 412), (256, 396), (214, 412), (156, 396)
    ], fill=TRANSPARENT_ORANGE)
    return img


# 2. Zona & Combate (Espadas cruzadas)
def make_zona():
    img = Image.new("RGBA", (SIZE, SIZE), TRANSPARENT_ORANGE)
    d = ImageDraw.Draw(img)
    # Espada 1 (abajo-izq a arriba-der)
    d.polygon([(130, 352), (390, 92), (432, 78), (418, 120), (158, 380)], fill=ORANGE)
    d.line([(92, 314), (196, 418)], fill=ORANGE, width=30)
    d.line([(80, 432), (138, 374)], fill=ORANGE, width=32)
    d.ellipse((56, 408, 104, 456), fill=ORANGE)
    # Espada 2 (abajo-der a arriba-izq)
    d.polygon([(382, 352), (122, 92), (80, 78), (94, 120), (354, 380)], fill=ORANGE)
    d.line([(420, 314), (316, 418)], fill=ORANGE, width=30)
    d.line([(432, 432), (374, 374)], fill=ORANGE, width=32)
    d.ellipse((408, 408, 456, 456), fill=ORANGE)
    return img


# 3. Valeria / Nightmarket & Caja (Cofre)
def make_valeria():
    img = Image.new("RGBA", (SIZE, SIZE), TRANSPARENT_ORANGE)
    d = ImageDraw.Draw(img)
    # Tapa redondeada
    d.rounded_rectangle((64, 96, 448, 224), radius=48, fill=ORANGE)
    # Base del cofre
    d.rounded_rectangle((64, 240, 448, 424), radius=28, fill=ORANGE)
    # Separación tapa/base
    d.rectangle((56, 214, 456, 246), fill=TRANSPARENT_ORANGE)
    # Cerradura central
    d.rounded_rectangle((222, 196, 290, 290), radius=14, fill=ORANGE)
    d.ellipse((242, 224, 270, 252), fill=TRANSPARENT_ORANGE)
    return img


# 4. Actividades (Estrella / Misiones y Tops)
def make_actividades():
    img = Image.new("RGBA", (SIZE, SIZE), TRANSPARENT_ORANGE)
    d = ImageDraw.Draw(img)
    import math
    cx, cy = 256, 256
    pts = []
    for i in range(10):
        angle = math.radians(-90 + i * 36)
        r = 210 if i % 2 == 0 else 92
        pts.append((cx + r * math.cos(angle), cy + r * math.sin(angle)))
    d.polygon(pts, fill=ORANGE)
    d.ellipse((214, 214, 298, 298), fill=TRANSPARENT_ORANGE)
    return img


# 5. Rescate de Boss (Candado abierto)
def make_rescate():
    img = Image.new("RGBA", (SIZE, SIZE), TRANSPARENT_ORANGE)
    d = ImageDraw.Draw(img)
    # Arco abierto del candado
    d.arc((148, 48, 364, 268), start=180, end=340, fill=ORANGE, width=38)
    # Cuerpo del candado
    d.rounded_rectangle((104, 210, 408, 452), radius=44, fill=ORANGE)
    # Ojo de llave
    d.ellipse((226, 286, 286, 346), fill=TRANSPARENT_ORANGE)
    d.polygon([(242, 334), (270, 334), (280, 404), (232, 404)], fill=TRANSPARENT_ORANGE)
    return img


# 6. Premios Exclusivos (Corona)
def make_premios():
    img = Image.new("RGBA", (SIZE, SIZE), TRANSPARENT_ORANGE)
    d = ImageDraw.Draw(img)
    d.polygon([
        (72, 360), (72, 160), (168, 256), (256, 112),
        (344, 256), (440, 160), (440, 360)
    ], fill=ORANGE)
    d.rounded_rectangle((72, 382, 440, 428), radius=16, fill=ORANGE)
    d.ellipse((54, 134, 96, 176), fill=ORANGE)
    d.ellipse((235, 86, 277, 128), fill=ORANGE)
    d.ellipse((416, 134, 458, 176), fill=ORANGE)
    return img


def discord_api(method, endpoint, body=None):
    url = f"https://discord.com/api/v10{endpoint}"
    headers = {
        "Authorization": f"Bot {token}",
        "User-Agent": "DiscordBot (https://thundermc.es, 2.0.0)",
        "Content-Type": "application/json; charset=utf-8",
    }
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req) as resp:
        raw = resp.read().decode("utf-8")
        return json.loads(raw) if raw else {}


if __name__ == "__main__":
    makers = {
        "calabaza": make_calabaza,
        "zona": make_zona,
        "valeria": make_valeria,
        "actividades": make_actividades,
        "rescate": make_rescate,
        "premios": make_premios,
    }

    print("1. Generando iconos 2x2 de Halloween...")
    all_paths = {}
    for prefix, fn in makers.items():
        all_paths[prefix] = save_quad_icon(fn(), prefix)

    print("2. Limpiando emojis hw_* previos en la aplicación...")
    existing = discord_api("GET", f"/applications/{APP_ID}/emojis")
    for e in existing.get("items", []):
        if e["name"].startswith("hw_"):
            discord_api("DELETE", f"/applications/{APP_ID}/emojis/{e['id']}")
            time.sleep(0.2)

    print("3. Subiendo 24 emojis 2x2 (6 iconos x 4 piezas)...")
    emoji_map = {}
    for prefix, qpaths in all_paths.items():
        emoji_map[prefix] = {}
        for qname, path in qpaths.items():
            ename = f"hw_{prefix}_{qname}"
            with open(path, "rb") as f:
                b64 = base64.b64encode(f.read()).decode("ascii")
            res = discord_api("POST", f"/applications/{APP_ID}/emojis", {
                "name": ename,
                "image": f"data:image/png;base64,{b64}"
            })
            emoji_map[prefix][qname] = f"<:{ename}:{res['id']}>"
            time.sleep(0.25)
        print(f"   Subido 2x2: hw_{prefix}_[tl,tr,bl,br]")

    out_json = os.path.join(icons_dir, "halloween_quad_emojis.json")
    with open(out_json, "w", encoding="utf-8") as f:
        json.dump(emoji_map, f, ensure_ascii=False, indent=2)
    print(f"4. Mapa guardado en {out_json}")

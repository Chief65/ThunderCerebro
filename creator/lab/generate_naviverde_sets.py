import copy
import json
import os
from PIL import Image

BASE_SANTA_JSON = os.path.join(
    "creator", "lab", "packs_staging", "ChristmasSet",
    "Configurations", "Itemsadder", "christmas_set",
    "resourcepack", "assets", "christmas_set", "models", "santahead.json"
)
BASE_SANTA_PNG = os.path.join(
    "creator", "lab", "packs_staging", "ChristmasSet",
    "Configurations", "Itemsadder", "christmas_set",
    "resourcepack", "assets", "christmas_set", "textures", "santahead.png"
)
BASE_L1 = os.path.join("creator", "lab", "christmas_set", "armor", "layer_1.png")
BASE_L2 = os.path.join("creator", "lab", "christmas_set", "armor", "layer_2.png")
BASE_ITEM_DIR = os.path.join("creator", "lab", "christmas_set", "item")

OUT_DIR = os.path.join("creator", "output", "naviverde")
ASSETS_DIR = os.path.join(OUT_DIR, "assets", "naviverde")
CONFIGS_DIR = os.path.join(OUT_DIR, "configs")

TIERS = [
    ("bosque", "&2&l", "Bosque", 275, 398, 371, 324, 9, 7, 5, 3, 1.0),
    ("acebo", "&a&l", "Acebo", 340, 493, 459, 401, 10, 8, 6, 3, 1.5),
    ("duende", "&e&l", "Duende", 415, 602, 560, 490, 11, 9, 7, 4, 2.0),
    ("guardian_pinos", "&6&l", "Guardián Pinos", 500, 726, 675, 591, 12, 10, 8, 4, 2.5),
    ("aurora_navidena", "&b&l", "Aurora Navideña", 600, 871, 810, 709, 13, 11, 9, 5, 3.0),
]

# Paletas
GOLD_SPEC = (255, 253, 212, 255)
GOLD_HI = (255, 232, 92, 255)
GOLD_MID = (236, 174, 28, 255)
GOLD_SH = (176, 110, 14, 255)
GOLD_DEEP = (132, 76, 8, 255)

RUBY_HI = (255, 110, 120, 255)
RUBY_MID = (212, 28, 48, 255)
EMERALD_HI = (175, 255, 210, 255)
EMERALD_MID = (42, 224, 120, 255)

BELT_DARK = (32, 28, 34, 255)


def recolor_red_to_pine(img: Image.Image) -> Image.Image:
    """Recolorea únicamente los tonos rojos del traje/gorro de Santa a Verde Pino Navideño conservando blanco y sombras."""
    out = img.copy()
    px = out.load()
    w, h = out.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            # Detectar rojo dominante (traje o gorro rojo, sin tocar blanco ni negro)
            if r > 85 and r > g * 1.45 and r > b * 1.45:
                # Mapear intensidad roja a verde pino navideño rico
                lum = r / 255.0
                ng = int(min(255, 65 + lum * 125))
                nr = int(min(255, 12 + lum * 32))
                nb = int(min(255, 24 + lum * 44))
                px[x, y] = (nr, ng, nb, a)
    return out


def plate(px, x1: int, y1: int, x2: int, y2: int, bright: bool = False) -> None:
    w = max(1, x2 - x1 + 1)
    h = max(1, y2 - y1 + 1)
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            ix = x - x1
            iy = y - y1
            if h <= 2:
                if iy == 0:
                    px[x, y] = GOLD_SPEC if (ix == 0 or (bright and ix % 2 == 0)) else (GOLD_MID if ix == w - 1 else GOLD_HI)
                else:
                    px[x, y] = GOLD_MID if ix == 0 else (GOLD_DEEP if (ix == w - 1 or (ix % 2 == 1 and not bright)) else GOLD_SH)
            else:
                if (ix == 0 and iy == 0) or (bright and ix == 1 and iy == 1):
                    px[x, y] = GOLD_SPEC
                elif iy == 0 or ix == 0:
                    px[x, y] = GOLD_HI
                elif iy == h - 1 or ix == w - 1:
                    px[x, y] = GOLD_SH if bright else GOLD_DEEP
                elif ix == iy:
                    px[x, y] = GOLD_SPEC if bright else GOLD_HI
                else:
                    px[x, y] = GOLD_HI if bright else GOLD_MID


def make_box(frm, to, uv=(0, 0, 8, 8), tex="#2", rot=None):
    faces = {f: {"uv": list(uv), "texture": tex} for f in ("north", "east", "south", "west", "up", "down")}
    box = {"from": frm, "to": to, "faces": faces}
    if rot:
        box["rotation"] = rot
    return box


def build_textures_and_models() -> None:
    tex_item_dir = os.path.join(ASSETS_DIR, "textures", "item")
    tex_armor_dir = os.path.join(ASSETS_DIR, "textures", "armor")
    models_item_dir = os.path.join(ASSETS_DIR, "models", "item")
    os.makedirs(tex_item_dir, exist_ok=True)
    os.makedirs(tex_armor_dir, exist_ok=True)
    os.makedirs(models_item_dir, exist_ok=True)

    # 1. Recolorear santahead.png -> verde pino
    santa_orig = Image.open(BASE_SANTA_PNG).convert("RGBA")
    santa_green = recolor_red_to_pine(santa_orig)
    santa_green.save(os.path.join(tex_item_dir, "santa_verde.png"))

    # 2. Textura plana oro/rubí/esmeralda para detalles del casco 3D
    trim = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    tpx = trim.load()
    for y in range(16):
        for x in range(16):
            if x >= 8 and y >= 8:
                tpx[x, y] = RUBY_MID
            elif x >= 8 and y < 8:
                tpx[x, y] = (255, 228, 108, 255)
            else:
                tpx[x, y] = (246, 198, 54, 255)
    trim.save(os.path.join(tex_item_dir, "gold_trim.png"))

    # 3. Estrella animada Aurora Navideña (verde esmeralda <-> oro claro plano)
    aurora_dir = os.path.join(tex_item_dir, "aurora_navidena")
    os.makedirs(aurora_dir, exist_ok=True)
    star_img = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
    spx = star_img.load()
    star_frames = [
        (42, 224, 120, 255),   # Esmeralda
        (165, 255, 190, 255),  # Menta brillante
        (255, 245, 165, 255),  # Destello oro aurora
        (165, 255, 190, 255),
    ]
    for fi, col in enumerate(star_frames):
        for y in range(16):
            for x in range(16):
                spx[x, fi * 16 + y] = col
    star_img.save(os.path.join(aurora_dir, "star_aurora.png"))
    with open(os.path.join(aurora_dir, "star_aurora.png.mcmeta"), "w", encoding="utf-8") as f:
        json.dump({"animation": {"frametime": 4, "interpolate": True, "frames": [0, 1, 2, 3]}}, f, indent=2)

    # 4. Modelos 3D progresivos de casco (verdecasco1..5)
    with open(BASE_SANTA_JSON, "r", encoding="utf-8") as f:
        base_model = json.load(f)

    t1 = [make_box([7.35, 8.15, 4.82], [8.65, 9.35, 5.10], uv=(0, 0, 8, 8), tex="#2")]
    t2 = [
        make_box([4.92, 8.00, 4.90], [11.08, 8.30, 5.12], uv=(0, 0, 8, 8), tex="#2"),
        make_box([7.20, 8.10, 4.78], [8.80, 9.45, 5.12], uv=(8, 8, 16, 16), tex="#2"),
        make_box([4.90, 8.00, 4.90], [5.12, 8.30, 11.08], uv=(0, 0, 8, 8), tex="#2"),
        make_box([10.88, 8.00, 4.90], [11.10, 8.30, 11.08], uv=(0, 0, 8, 8), tex="#2"),
        make_box([6.90, 9.85, 10.60], [9.10, 11.55, 11.15], uv=(0, 0, 8, 8), tex="#2"),
    ]
    t3 = copy.deepcopy(t2) + [
        make_box([4.92, 9.25, 4.90], [11.08, 9.55, 5.12], uv=(0, 0, 8, 8), tex="#2"),
        make_box([4.92, 9.25, 10.88], [11.08, 9.55, 11.10], uv=(0, 0, 8, 8), tex="#2"),
        make_box([4.90, 9.25, 4.92], [5.12, 9.55, 11.08], uv=(0, 0, 8, 8), tex="#2"),
        make_box([10.88, 9.25, 4.92], [11.10, 9.55, 11.08], uv=(0, 0, 8, 8), tex="#2"),
        make_box([7.55, 9.50, 4.82], [8.45, 10.45, 5.12], uv=(8, 0, 16, 8), tex="#2"),
        make_box([5.55, 9.50, 4.86], [6.25, 10.15, 5.12], uv=(8, 0, 16, 8), tex="#2"),
        make_box([9.75, 9.50, 4.86], [10.45, 10.15, 5.12], uv=(8, 0, 16, 8), tex="#2"),
        make_box([5.08, 5.45, 6.70], [5.45, 6.10, 7.60], uv=(0, 0, 8, 8), tex="#2", rot={"angle": 22.5, "axis": "x", "origin": [8.05, 7.26, 7.23]}),
        make_box([10.55, 5.45, 6.70], [10.92, 6.10, 7.60], uv=(0, 0, 8, 8), tex="#2", rot={"angle": 22.5, "axis": "x", "origin": [7.05, 7.26, 7.23]}),
    ]
    t4 = copy.deepcopy(t3) + [
        make_box([4.86, 9.50, 7.55], [5.14, 10.25, 8.45], uv=(8, 0, 16, 8), tex="#2"),
        make_box([10.86, 9.50, 7.55], [11.14, 10.25, 8.45], uv=(8, 0, 16, 8), tex="#2"),
        make_box([7.55, 9.50, 10.86], [8.45, 10.20, 11.14], uv=(8, 0, 16, 8), tex="#2"),
        make_box([7.60, 8.45, 4.70], [8.40, 9.15, 4.92], uv=(8, 8, 16, 16), tex="#2"),
        make_box([5.92, 9.65, 6.05], [10.08, 10.00, 10.22], uv=(0, 0, 8, 8), tex="#2", rot={"angle": 22.5, "axis": "x", "origin": [7.5, 9.51576, 9.42314]}),
    ]
    t5 = copy.deepcopy(t4) + [
        make_box([7.55, 9.55, 4.62], [8.45, 10.45, 4.98], uv=(0, 0, 16, 16), tex="#3"),
        make_box([7.80, 9.05, 4.68], [8.20, 11.10, 4.92], uv=(0, 0, 16, 16), tex="#3"),
        make_box([6.85, 9.80, 4.68], [9.15, 10.20, 4.92], uv=(0, 0, 16, 16), tex="#3"),
        make_box([7.35, 9.35, 4.72], [8.65, 10.65, 4.88], uv=(0, 0, 16, 16), tex="#3", rot={"angle": 45, "axis": "z", "origin": [8.0, 10.0, 4.80]}),
        make_box([7.15, 9.38, 11.45], [8.85, 11.58, 13.68], uv=(0, 0, 16, 16), tex="#3", rot={"angle": 22.5, "axis": "x", "origin": [8.0, 10.34569, 11.29713]}),
    ]
    extras = [t1, t2, t3, t4, t5]

    orig_l1 = recolor_red_to_pine(Image.open(BASE_L1).convert("RGBA"))
    orig_l2 = recolor_red_to_pine(Image.open(BASE_L2).convert("RGBA"))

    for idx, (tier_id, *_rest) in enumerate(TIERS, start=1):
        # Modelo casco
        m_dir = os.path.join(models_item_dir, tier_id)
        t_dir = os.path.join(tex_item_dir, tier_id)
        a_dir = os.path.join(tex_armor_dir, tier_id)
        os.makedirs(m_dir, exist_ok=True)
        os.makedirs(t_dir, exist_ok=True)
        os.makedirs(a_dir, exist_ok=True)

        model = copy.deepcopy(base_model)
        model["textures"] = {
            "1": "naviverde:item/santa_verde",
            "2": "naviverde:item/gold_trim",
        }
        if tier_id == "aurora_navidena":
            model["textures"]["3"] = "naviverde:item/aurora_navidena/star_aurora"
        model["elements"].extend(extras[idx - 1])
        model["groups"] = [{"name": f"verdesanta_{tier_id}", "origin": [0, 0, 0], "color": 0, "children": list(range(len(model["elements"])))}]
        with open(os.path.join(m_dir, "helmet.json"), "w", encoding="utf-8") as f:
            json.dump(model, f, separators=(",", ":"))

        # Iconos de inventario recoloreados en verde pino
        for slot in ("chestplate", "leggings", "boots"):
            im_slot = recolor_red_to_pine(Image.open(os.path.join(BASE_ITEM_DIR, f"{slot}.png")).convert("RGBA"))
            im_slot.save(os.path.join(t_dir, f"{slot}.png"))

        # Capas de armadura con progresión marcada
        l1 = orig_l1.copy()
        l2 = orig_l2.copy()
        p1 = l1.load()
        p2 = l2.load()

        for x in range(16, 40):
            for y in (27, 28):
                p1[x, y] = (GOLD_MID if x in (22, 25) else BELT_DARK) if 22 <= x <= 25 else BELT_DARK
        for x in range(22, 26):
            p1[x, 26] = GOLD_HI if x < 25 else GOLD_MID
            p1[x, 29] = GOLD_SH if x > 22 else GOLD_MID

        if idx >= 2:
            plate(p1, 22, 26, 25, 29, bright=True)
            p1[23, 27] = RUBY_HI
            p1[24, 27] = RUBY_MID
            p1[23, 28] = RUBY_MID
            p1[24, 28] = RUBY_MID
            for bx in (40, 44, 48, 52):
                plate(p1, bx, 25, bx + 3, 27)
            for bx in (16, 20, 28, 32):
                plate(p2, bx, 20, bx + 3, 21)

        if idx >= 3:
            plate(p1, 44, 16, 47, 19)
            for bx in (40, 44, 48, 52):
                plate(p1, bx, 20, bx + 3, 22)
            plate(p1, 20, 20, 27, 21)
            plate(p1, 32, 20, 39, 21)
            for bx in (0, 4, 8, 12):
                plate(p1, bx, 24, bx + 3, 26)
            plate(p2, 4, 24, 7, 26)

        if idx >= 4:
            plate(p1, 20, 21, 21, 24)
            plate(p1, 26, 21, 27, 24)
            p1[23, 22] = RUBY_HI
            p1[24, 22] = RUBY_MID
            for bx in (0, 4, 8, 12):
                plate(p2, bx, 20, bx + 3, 22)
            plate(p1, 4, 21, 7, 23)

        if idx >= 5:
            plate(p1, 44, 16, 47, 19, bright=True)
            for bx in (40, 44, 48, 52):
                plate(p1, bx, 20, bx + 3, 22, bright=True)
                plate(p1, bx, 25, bx + 3, 27, bright=True)
            p1[41, 21] = EMERALD_HI
            p1[42, 21] = EMERALD_MID
            p1[49, 21] = EMERALD_HI
            p1[50, 21] = EMERALD_MID

            plate(p1, 20, 20, 27, 21, bright=True)
            plate(p1, 32, 20, 39, 21, bright=True)
            plate(p1, 20, 21, 21, 24, bright=True)
            plate(p1, 26, 21, 27, 24, bright=True)
            plate(p1, 22, 21, 25, 24, bright=True)
            plate(p1, 34, 21, 37, 25, bright=True)
            p1[23, 22] = EMERALD_HI
            p1[24, 22] = EMERALD_MID
            p1[23, 23] = EMERALD_MID
            p1[24, 23] = EMERALD_MID
            p1[35, 22] = EMERALD_HI
            p1[36, 22] = EMERALD_MID
            p1[35, 23] = EMERALD_MID
            p1[36, 23] = EMERALD_MID

            for bx in (0, 4, 8, 12):
                plate(p1, bx, 24, bx + 3, 26, bright=True)
            plate(p1, 4, 21, 7, 23, bright=True)
            p1[5, 22] = EMERALD_HI
            p1[6, 22] = EMERALD_MID

            plate(p2, 4, 24, 7, 26, bright=True)
            p2[5, 25] = EMERALD_HI
            p2[6, 25] = EMERALD_MID
            plate(p2, 1, 23, 2, 27, bright=True)
            plate(p2, 9, 23, 10, 27, bright=True)

        l1.save(os.path.join(a_dir, "layer_1.png"))
        l2.save(os.path.join(a_dir, "layer_2.png"))


def build_yaml_config() -> None:
    os.makedirs(CONFIGS_DIR, exist_ok=True)
    lines = [
        "info:",
        "  namespace: naviverde",
        "equipments:",
    ]
    for tier_id, *_ in TIERS:
        lines.extend([
            f"  {tier_id}:",
            "    type: armor",
            f"    layer_1: armor/{tier_id}/layer_1",
            f"    layer_2: armor/{tier_id}/layer_2",
        ])

    lines.append("items:")
    for idx, (tier_id, color, label, d_h, d_c, d_l, d_b, a_h, a_c, a_l, a_b, tough) in enumerate(TIERS, start=1):
        lines.extend([
            f"  verdecasco{idx}:",
            f'    name: "{color}Casco Navideño {label}"',
            f"    permission: {tier_id}",
            "    material: IRON_HELMET",
            "    graphics:",
            f"      model: item/{tier_id}/helmet",
            "    durability:",
            f"      max_durability: {d_h}",
            "    equipment:",
            "      slot_attribute_modifiers:",
            f"        armor: {a_h}",
            f"        armor_toughness: {tough}",
            f"  verdepechera{idx}:",
            f'    display_name: "{color}Pechera Navideña {label}"',
            f"    permission: {tier_id}",
            "    resource:",
            "      material: IRON_CHESTPLATE",
            "      generate: true",
            "      textures:",
            f"      - item/{tier_id}/chestplate",
            "    durability:",
            f"      max_custom_durability: {d_c}",
            "    equipment:",
            f"      id: naviverde:{tier_id}",
            "    specific_properties:",
            "      armor:",
            "        slot: chest",
            "    attribute_modifiers:",
            "      chest:",
            f"        armor: {a_c}",
            f"        armorToughness: {tough}",
            f"  verdepantalones{idx}:",
            f'    display_name: "{color}Pantalones Navideños {label}"',
            f"    permission: {tier_id}",
            "    resource:",
            "      material: IRON_LEGGINGS",
            "      generate: true",
            "      textures:",
            f"      - item/{tier_id}/leggings",
            "    durability:",
            f"      max_custom_durability: {d_l}",
            "    equipment:",
            f"      id: naviverde:{tier_id}",
            "    specific_properties:",
            "      armor:",
            "        slot: legs",
            "    attribute_modifiers:",
            "      legs:",
            f"        armor: {a_l}",
            f"        armorToughness: {tough}",
            f"  verdebotas{idx}:",
            f'    display_name: "{color}Botas Navideñas {label}"',
            f"    permission: {tier_id}",
            "    resource:",
            "      material: IRON_BOOTS",
            "      generate: true",
            "      textures:",
            f"      - item/{tier_id}/boots",
            "    durability:",
            f"      max_custom_durability: {d_b}",
            "    equipment:",
            f"      id: naviverde:{tier_id}",
            "    specific_properties:",
            "      armor:",
            "        slot: FEET",
            "    attribute_modifiers:",
            "      feet:",
            f"        armor: {a_b}",
            f"        armorToughness: {tough}",
        ])

    with open(os.path.join(CONFIGS_DIR, "naviverde_sets.yml"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


if __name__ == "__main__":
    build_textures_and_models()
    build_yaml_config()
    print("Generated 5 new naviverde Santa sets in:", OUT_DIR)

"""
Generador v5 de 5 sets progresivos navideños para ItemsAdder (christmas_set):
- navicasco1..5 usan modelo 3D equipable como IRON_HELMET (equipment.slot_attribute_modifiers, sin equipment.id),
  con borde grueso 3D, progresión de oro/platino y luces navideñas parpadeantes nativas (.png.mcmeta) en tiers 3..5.
- navipechera1..5, navipantalones1..5 y navibotas1..5 conservan sus texturas layer_1/layer_2 con cinturón intacto,
  hombros/botas doradas y guirnaldas.
"""

import json
import os
from PIL import Image

BASE_DIR = os.path.join("creator", "lab", "christmas_set")
OUT_DIR = os.path.join("creator", "output", "christmas_set")

GOLD_HI = (255, 244, 140, 255)
GOLD = (242, 190, 42, 255)
GOLD_SH = (168, 110, 16, 255)
GOLD_OUT = (98, 60, 10, 255)

PLAT_HI = (236, 248, 255, 255)
PLAT = (180, 208, 236, 255)
PLAT_SH = (108, 140, 176, 255)
PLAT_OUT = (54, 72, 98, 255)

CRIMSON_HI = (228, 52, 62, 255)
CRIMSON = (176, 22, 34, 255)
CRIMSON_SH = (116, 12, 22, 255)
OCCLUSION = (64, 10, 18, 255)

FUR_HI = (255, 255, 255, 255)
FUR = (236, 244, 248, 255)
FUR_SH = (182, 198, 212, 255)

WIRE_GREEN = (20, 88, 36, 255)

LIGHTS_BRIGHT = [
    (255, 64, 64, 255),
    (72, 248, 108, 255),
    (255, 234, 80, 255),
    (96, 224, 255, 255),
]

LIGHTS_OFF = [
    (96, 20, 24, 255),
    (20, 72, 32, 255),
    (102, 74, 18, 255),
    (24, 68, 96, 255),
]


def load_base():
    l1 = Image.open(os.path.join(BASE_DIR, "armor", "layer_1.png")).convert("RGBA")
    l2 = Image.open(os.path.join(BASE_DIR, "armor", "layer_2.png")).convert("RGBA")
    items = {}
    for slot in ("helmet", "chestplate", "leggings", "boots"):
        items[slot] = Image.open(os.path.join(BASE_DIR, "item", f"{slot}.png")).convert("RGBA")
    return l1, l2, items


def safe_set(px, x, y, col, w=64, h=32):
    if 0 <= x < w and 0 <= y < h:
        px[x, y] = col


def add_bevel_rect(px, x1, y1, x2, y2, hi, mid, sh, outline=None):
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            if outline and (y == y2 or x == x2) and (y > y1 and x > x1):
                safe_set(px, x, y, outline)
            elif y == y1 or x == x1:
                safe_set(px, x, y, hi)
            elif y == y2 or x == x2:
                safe_set(px, x, y, sh)
            else:
                safe_set(px, x, y, mid)


def paint_relief_and_trim(l1, l2, level):
    p1 = l1.load()
    p2 = l2.load()

    for x in range(0, 32):
        safe_set(p1, x, 10, FUR_HI if level < 3 else GOLD_HI)
        safe_set(p1, x, 11, FUR if level < 2 else (GOLD if level >= 3 else FUR_SH))
        safe_set(p1, x, 12, OCCLUSION)

    for x in range(16, 40):
        safe_set(p1, x, 25, OCCLUSION)
        safe_set(p1, x, 29, OCCLUSION)
    for x in range(16, 40):
        safe_set(p2, x, 23, OCCLUSION)

    for x in range(40, 56):
        safe_set(p1, x, 28, OCCLUSION)
        safe_set(p1, x, 29, FUR_HI)
        safe_set(p1, x, 30, FUR)
        safe_set(p1, x, 31, FUR_SH)

    for x in range(0, 16):
        safe_set(p1, x, 25, FUR_HI if level < 2 else GOLD_HI)
        safe_set(p1, x, 26, FUR_SH if level < 2 else GOLD)
        safe_set(p1, x, 27, OCCLUSION)
        safe_set(p1, x, 31, (32, 34, 42, 255))

    if level >= 2:
        add_bevel_rect(p1, 44, 16, 47, 19, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
        add_bevel_rect(p1, 44, 20, 47, 22, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
        add_bevel_rect(p1, 40, 20, 43, 22, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
        add_bevel_rect(p1, 52, 20, 55, 22, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
        add_bevel_rect(p2, 4, 25, 7, 27, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)

    if level >= 3:
        add_bevel_rect(p1, 20, 20, 27, 21, GOLD_HI, GOLD, GOLD_OUT)
        add_bevel_rect(p1, 32, 20, 39, 21, GOLD_HI, GOLD, GOLD_OUT)
        add_bevel_rect(p1, 40, 29, 55, 31, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
        add_bevel_rect(p2, 4, 28, 7, 31, GOLD, GOLD_SH, GOLD_OUT)

    if level >= 4:
        add_bevel_rect(p1, 44, 17, 47, 18, PLAT_HI, PLAT, PLAT_OUT)
        add_bevel_rect(p1, 21, 21, 22, 24, PLAT_HI, PLAT, PLAT_SH, PLAT_OUT)
        add_bevel_rect(p1, 25, 21, 26, 24, PLAT_HI, PLAT, PLAT_SH, PLAT_OUT)
        add_bevel_rect(p2, 5, 27, 6, 30, PLAT_HI, PLAT, PLAT_SH, PLAT_OUT)
        add_bevel_rect(p1, 5, 28, 6, 29, PLAT_HI, PLAT, PLAT_OUT)

    if level >= 5:
        safe_set(p1, 23, 21, GOLD_HI)
        safe_set(p1, 24, 21, GOLD_HI)
        safe_set(p1, 23, 22, GOLD)
        safe_set(p1, 24, 22, GOLD)


def draw_bulb(px, x, y, color_idx):
    col = LIGHTS_BRIGHT[color_idx % len(LIGHTS_BRIGHT)]
    safe_set(px, x, y, (255, 255, 240, 255))
    safe_set(px, x, y + 1, col)


def paint_lights(l1, l2, level):
    p1 = l1.load()
    p2 = l2.load()
    if level < 3:
        return
    for x in range(21, 27):
        safe_set(p1, x, 22, WIRE_GREEN)
    draw_bulb(p1, 21, 22, 0)
    draw_bulb(p1, 23, 22, 1)
    draw_bulb(p1, 25, 22, 2)

    if level >= 4:
        for x in range(44, 48):
            safe_set(p1, x, 23, WIRE_GREEN)
        draw_bulb(p1, 44, 23, 3)
        draw_bulb(p1, 46, 23, 0)
        for x in range(33, 39):
            safe_set(p1, x, 22, WIRE_GREEN)
        draw_bulb(p1, 33, 22, 1)
        draw_bulb(p1, 35, 22, 2)
        draw_bulb(p1, 37, 22, 3)
        draw_bulb(p1, 5, 28, 0)
        draw_bulb(p1, 6, 28, 1)

    if level >= 5:
        for x in range(4, 8):
            safe_set(p2, x, 26, WIRE_GREEN)
        draw_bulb(p2, 4, 26, 2)
        draw_bulb(p2, 6, 26, 3)


def tint_item_icon(base_img, level, frame=0):
    im = base_img.copy()
    px = im.load()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            if level >= 4 and r > 200 and g > 200 and b > 200:
                px[x, y] = (224, 240, 255, a)
    if level >= 2:
        for y in (2, 3, 12, 13):
            for x in range(w):
                if px[x, y][3] > 0 and (x in (3, 4, 11, 12)):
                    px[x, y] = GOLD if level < 5 else GOLD_HI
    if level >= 3:
        spots = [(4, 4), (11, 4), (5, 11), (10, 11)]
        for idx, (x, y) in enumerate(spots[: (2 if level == 3 else 4)]):
            if px[x, y][3] > 0:
                pal = LIGHTS_BRIGHT if (idx + frame) % 2 == 0 else LIGHTS_OFF
                px[x, y] = pal[(idx + frame) % len(pal)]
    return im


def build_animated_strip(base_img, level, frames=4):
    strip = Image.new("RGBA", (16, 16 * frames), (0, 0, 0, 0))
    for f in range(frames):
        fr = tint_item_icon(base_img, level, frame=f)
        strip.paste(fr, (0, f * 16))
    return strip


def build_santa_hat_3d(set_id, level):
    """
    Genera modelo 3D de Gorro de Papá Noel progresivo (tiers 1..5) con:
    - Borde grueso de pelaje blanco 3D que sobresale alrededor de la cabeza.
    - Copa roja carmesí escalonada y cola caída con pompón 3D.
    - Tier 2+: Refuerzos dorados en visera/borde.
    - Tier 3+: Guirnalda con luces navideñas parpadeantes (.mcmeta).
    - Tier 4+: Corona/placas de platino-hielo y oro.
    - Tier 5 : Estrella del Norte dorada pulsante coronando el frente y luces en toda la cola.
    """
    frames = 6 if level >= 3 else 1
    fw, fh = 32, 32
    atlas = Image.new("RGBA", (fw, fh * frames), (0, 0, 0, 0))

    for f in range(frames):
        frame_img = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
        px = frame_img.load()

        # [0..15, 0..15]: Tela carmesí del gorro + luces parpadeantes en tier 3+
        add_bevel_rect(px, 0, 0, 15, 15, CRIMSON_HI, CRIMSON, CRIMSON_SH)
        if level >= 3:
            for x in range(1, 15):
                px[x, 12] = WIRE_GREEN
            for i, lx in enumerate((2, 5, 9, 13)):
                on = ((i + f) % 2 == 0)
                px[lx, 13] = LIGHTS_BRIGHT[(i + f) % 4] if on else LIGHTS_OFF[(i + f) % 4]
                if on:
                    px[lx, 12] = (255, 255, 240, 255)

        # [16..31, 0..15]: Pelaje blanco grueso (+ hilo dorado en tier 2+)
        add_bevel_rect(px, 16, 0, 31, 15, FUR_HI, FUR, FUR_SH)
        if level >= 2:
            for x in range(16, 32):
                px[x, 0] = GOLD_HI
                px[x, 15] = GOLD_SH

        # [0..15, 16..31]: Refuerzos dorados / Estrella pulsante
        add_bevel_rect(px, 0, 16, 15, 31, GOLD_HI, GOLD, GOLD_SH, GOLD_OUT)
        if level >= 5:
            pulse = f % 3
            core = (255, 255, 240, 255) if pulse == 0 else ((255, 244, 130, 255) if pulse == 1 else (120, 236, 255, 255))
            for y in range(20, 28):
                for x in range(4, 12):
                    px[x, y] = core

        # [16..31, 16..31]: Platino-hielo (tier 4+) o carmesí oscuro
        if level >= 4:
            add_bevel_rect(px, 16, 16, 31, 31, PLAT_HI, PLAT, PLAT_SH, PLAT_OUT)
        else:
            add_bevel_rect(px, 16, 16, 31, 31, CRIMSON, CRIMSON_SH, OCCLUSION)

        atlas.paste(frame_img, (0, f * fh))

    mcmeta = {"animation": {"frametime": 4, "interpolate": False}} if frames > 1 else None

    def cube(name, frm, to, uv_rect, rot=None):
        u1, v1, u2, v2 = uv_rect
        faces = {d: {"uv": [u1, v1, u2, v2], "texture": "#0"} for d in ("north", "south", "east", "west", "up", "down")}
        el = {"name": name, "from": frm, "to": to, "faces": faces}
        if rot:
            el["rotation"] = rot
        return el

    UV_RED = [0, 0, 8, 8]
    UV_FUR = [8, 0, 16, 8]
    UV_GOLD = [0, 8, 8, 16]
    UV_PLAT = [8, 8, 16, 16]

    elements = [
        # Borde grueso de pelaje blanco 3D que sobresale alrededor de la cabeza
        cube("brim_front", [1.5, 9.2, 1.3], [14.5, 11.4, 2.7], UV_FUR),
        cube("brim_back", [1.5, 9.2, 13.3], [14.5, 11.4, 14.7], UV_FUR),
        cube("brim_right", [1.3, 9.2, 2.7], [2.7, 11.4, 13.3], UV_FUR),
        cube("brim_left", [13.3, 9.2, 2.7], [14.7, 11.4, 13.3], UV_FUR),
        # Cuerpo del gorro de Papá Noel escalonado y curvado atrás
        cube("cap_base", [2.2, 11.2, 2.2], [13.8, 14.0, 13.8], UV_RED),
        cube("cap_mid", [3.2, 13.8, 3.8], [12.8, 16.4, 13.5], UV_RED, rot={"angle": -10, "axis": "x", "origin": [8, 14.0, 8]}),
        cube("cap_tip", [4.8, 15.2, 9.5], [11.2, 17.8, 16.2], UV_RED, rot={"angle": -25, "axis": "x", "origin": [8, 15.8, 12.5]}),
        cube("pompom", [6.2, 12.6, 14.8], [9.8, 16.0, 18.2], UV_FUR),
    ]

    if level >= 2:
        # Refuerzos dorados en la banda y hebilla frontal
        elements.append(cube("gold_band_f", [1.4, 10.9, 1.2], [14.6, 11.6, 2.5], UV_GOLD))
        elements.append(cube("gold_buckle", [6.8, 9.5, 1.0], [9.2, 11.3, 1.6], UV_GOLD))

    if level >= 4:
        # Corona/placas de platino-hielo de la Guardia del Norte
        elements.append(cube("crown_r", [1.2, 11.3, 3.0], [2.3, 13.2, 6.5], UV_PLAT))
        elements.append(cube("crown_l", [13.7, 11.3, 3.0], [14.8, 13.2, 6.5], UV_PLAT))
        elements.append(cube("crown_front", [5.2, 11.4, 1.5], [10.8, 13.4, 2.5], UV_PLAT))

    if level >= 5:
        # Estrella del Norte pulsante coronando el frente del gorro
        elements.append(cube("star_v", [7.3, 12.2, 0.8], [8.7, 15.4, 1.7], UV_GOLD))
        elements.append(cube("star_h", [6.3, 13.1, 0.8], [9.7, 14.5, 1.7], UV_GOLD))
        elements.append(cube("star_diag", [6.8, 12.6, 0.75], [9.2, 15.0, 1.65], UV_GOLD, rot={"angle": 45, "axis": "z", "origin": [8, 13.8, 1.2]}))

    model_json = {
        "credit": f"ThunderMC - {set_id}",
        "texture_size": [32, 32],
        "textures": {
            "0": f"christmas_set:item/{set_id}/helmet_3d",
            "particle": f"christmas_set:item/{set_id}/helmet_3d",
        },
        "elements": elements,
        "display": {
            "head": {"rotation": [0, 0, 0], "translation": [0, 4.2, 0], "scale": [1.55, 1.55, 1.55]},
            "gui": {"rotation": [28, 148, 0], "translation": [0, -2.5, 0], "scale": [0.78, 0.78, 0.78]},
            "ground": {"translation": [0, 2, 0], "scale": [0.45, 0.45, 0.45]},
            "thirdperson_righthand": {"rotation": [0, 180, 0], "scale": [0.45, 0.45, 0.45]},
            "firstperson_righthand": {"rotation": [0, 160, 0], "scale": [0.55, 0.55, 0.55]},
        },
    }
    return atlas, mcmeta, model_json


def main():
    l1_base, l2_base, items_base = load_base()

    sets = [
        ("tejida", "Armadura Tejida", "&f&l", 1, 275, [9, 7, 5, 3], 1.0, False),
        ("reforzada", "Armadura Reforzada", "&e&l", 2, 340, [10, 8, 6, 4], 1.5, False),
        ("guarnecida", "Armadura Guarnecida", "&6&l", 3, 410, [11, 9, 7, 5], 2.0, True),
        ("guardia_del_norte", "Guardia del Norte", "&b&l", 4, 490, [12, 10, 8, 6], 2.5, True),
        ("estrella_del_norte", "Estrella del Norte", "&6&l★ ", 5, 600, [13, 11, 9, 7], 3.0, True),
    ]

    equipments_cfg = {}
    items_cfg = {}

    for set_id, display_base, color_prefix, level, dur_base, armors, tough, anim_icons in sets:
        armor_dir = os.path.join(OUT_DIR, "assets", "christmas_set", "textures", "armor", set_id)
        item_dir = os.path.join(OUT_DIR, "assets", "christmas_set", "textures", "item", set_id)
        models_dir = os.path.join(OUT_DIR, "assets", "christmas_set", "models", "item", set_id)
        os.makedirs(armor_dir, exist_ok=True)
        os.makedirs(item_dir, exist_ok=True)
        os.makedirs(models_dir, exist_ok=True)

        l1 = l1_base.copy()
        l2 = l2_base.copy()
        paint_relief_and_trim(l1, l2, level)
        paint_lights(l1, l2, level)
        l1.save(os.path.join(armor_dir, "layer_1.png"))
        l2.save(os.path.join(armor_dir, "layer_2.png"))

        equipments_cfg[set_id] = {
            "type": "armor",
            "layer_1": f"armor/{set_id}/layer_1",
            "layer_2": f"armor/{set_id}/layer_2",
        }

        slot_meta = [
            ("helmet", "navicasco", "Casco", "IRON_HELMET", "head", armors[0], dur_base),
            ("chestplate", "navipechera", "Pechera", "IRON_CHESTPLATE", "chest", armors[1], int(dur_base * 1.45)),
            ("leggings", "navipantalones", "Pantalones", "IRON_LEGGINGS", "legs", armors[2], int(dur_base * 1.35)),
            ("boots", "navibotas", "Botas", "IRON_BOOTS", "FEET", armors[3], int(dur_base * 1.18)),
        ]

        for slot, id_prefix, slot_label, mat, eq_slot, arm_val, max_dur in slot_meta:
            item_key = f"{id_prefix}{level}"
            suffix = " ★" if set_id == "estrella_del_norte" else ""
            disp = f"{color_prefix}{slot_label} {display_base}{suffix}"

            if slot == "helmet":
                atlas_3d, mcmeta_3d, model_json = build_santa_hat_3d(set_id, level)
                atlas_3d.save(os.path.join(item_dir, "helmet_3d.png"))
                mcmeta_path = os.path.join(item_dir, "helmet_3d.png.mcmeta")
                if mcmeta_3d:
                    with open(mcmeta_path, "w", encoding="utf-8") as f:
                        json.dump(mcmeta_3d, f, indent=2)
                elif os.path.exists(mcmeta_path):
                    os.remove(mcmeta_path)
                with open(os.path.join(models_dir, "helmet.json"), "w", encoding="utf-8") as f:
                    json.dump(model_json, f, indent=2)

                items_cfg[item_key] = {
                    "is_3d_helmet": True,
                    "display_name": disp,
                    "permission": set_id,
                    "material": mat,
                    "model": f"item/{set_id}/helmet",
                    "max_durability": max_dur,
                    "armor": arm_val,
                    "toughness": tough,
                }
            else:
                if anim_icons:
                    strip = build_animated_strip(items_base[slot], level, frames=4)
                    strip.save(os.path.join(item_dir, f"{slot}.png"))
                    with open(os.path.join(item_dir, f"{slot}.png.mcmeta"), "w", encoding="utf-8") as f:
                        json.dump({"animation": {"frametime": 5}}, f, indent=2)
                else:
                    icon = tint_item_icon(items_base[slot], level)
                    icon.save(os.path.join(item_dir, f"{slot}.png"))

                attr_slot = eq_slot.lower()
                items_cfg[item_key] = {
                    "is_3d_helmet": False,
                    "display_name": disp,
                    "permission": set_id,
                    "resource": {"material": mat, "generate": True, "textures": [f"item/{set_id}/{slot}"]},
                    "durability": {"max_custom_durability": max_dur},
                    "equipment": {"id": f"christmas_set:{set_id}"},
                    "specific_properties": {"armor": {"slot": eq_slot}},
                    "attribute_modifiers": {attr_slot: {"armor": arm_val, "armorToughness": tough}},
                }

    cfg_dir = os.path.join(OUT_DIR, "configs")
    os.makedirs(cfg_dir, exist_ok=True)
    yml_lines = ["info:", "  namespace: christmas_set", "equipments:"]
    for eq_id, eq_data in equipments_cfg.items():
        yml_lines.append(f"  {eq_id}:")
        yml_lines.append(f"    type: {eq_data['type']}")
        yml_lines.append(f"    layer_1: {eq_data['layer_1']}")
        yml_lines.append(f"    layer_2: {eq_data['layer_2']}")

    yml_lines.append("items:")
    for it_id, it_data in items_cfg.items():
        yml_lines.append(f"  {it_id}:")
        if it_data.get("is_3d_helmet"):
            yml_lines.append(f"    name: \"{it_data['display_name']}\"")
            yml_lines.append(f"    permission: {it_data['permission']}")
            yml_lines.append(f"    material: {it_data['material']}")
            yml_lines.append("    graphics:")
            yml_lines.append(f"      model: {it_data['model']}")
            yml_lines.append("    durability:")
            yml_lines.append(f"      max_durability: {it_data['max_durability']}")
            yml_lines.append("    equipment:")
            yml_lines.append("      slot_attribute_modifiers:")
            yml_lines.append(f"        armor: {it_data['armor']}")
            yml_lines.append(f"        armor_toughness: {it_data['toughness']}")
        else:
            yml_lines.append(f"    display_name: \"{it_data['display_name']}\"")
            yml_lines.append(f"    permission: {it_data['permission']}")
            yml_lines.append("    resource:")
            yml_lines.append(f"      material: {it_data['resource']['material']}")
            yml_lines.append("      generate: true")
            yml_lines.append("      textures:")
            for t in it_data["resource"]["textures"]:
                yml_lines.append(f"      - {t}")
            yml_lines.append("    durability:")
            yml_lines.append(f"      max_custom_durability: {it_data['durability']['max_custom_durability']}")
            yml_lines.append("    equipment:")
            yml_lines.append(f"      id: {it_data['equipment']['id']}")
            yml_lines.append("    specific_properties:")
            yml_lines.append("      armor:")
            yml_lines.append(f"        slot: {it_data['specific_properties']['armor']['slot']}")
            yml_lines.append("    attribute_modifiers:")
            for aslot, aval in it_data["attribute_modifiers"].items():
                yml_lines.append(f"      {aslot}:")
                yml_lines.append(f"        armor: {aval['armor']}")
                yml_lines.append(f"        armorToughness: {aval['armorToughness']}")

    cfg_path = os.path.join(cfg_dir, "christmas_sets.yml")
    with open(cfg_path, "w", encoding="utf-8") as f:
        f.write("\n".join(yml_lines) + "\n")

    print(f"Generado v5 (5 cascos 3D + sets) en {OUT_DIR}")


if __name__ == "__main__":
    main()

"""
Generador v3 de Cerdo Rey Caballero con Jetpack (.bbmodel + .png) para ModelEngine + MythicMobs.
- Misma contextura chibi aprobada (cabeza 11x8x8.4, ojos pegados al hocico, 2 px en medio).
- Corona de Rey dorada con terciopelo carmesí y gemas.
- Armadura de Caballero real: coraza de acero pulido con emblema dorado, hombreras (pauldrons),
  brazaletes/guanteletes, cinturón oscuro con hebilla dorada y grebas metálicas hasta la rodilla.
- Jetpack doble en la espalda con vibración rápida.
- Animación 'idle' (2.4s): levitación alta (y=7.5..10.5) con movimiento zumbeante lateral y vertical.
"""

import base64
import io
import json
import os
import uuid
from PIL import Image

ATLAS_W = 128
ATLAS_H = 128
SCALE = 1.15

C = {
    # Piel de cerdo
    "pig_hi": (248, 184, 180, 255),
    "pig": (236, 148, 144, 255),
    "pig_mid": (218, 122, 120, 255),
    "pig_sh": (196, 98, 98, 255),
    # Hocico
    "snout_hi": (252, 206, 202, 255),
    "snout": (244, 168, 164, 255),
    "snout_sh": (212, 126, 124, 255),
    "nostril": (106, 40, 46, 255),
    # Ojos y pezuñas
    "eye": (34, 14, 18, 255),
    "hoof_hi": (148, 64, 68, 255),
    "hoof": (114, 42, 48, 255),
    "hoof_sh": (80, 26, 32, 255),
    # Oro real (corona, emblema, ribetes)
    "gold_hi": (255, 236, 112, 255),
    "gold": (242, 192, 42, 255),
    "gold_sh": (184, 132, 18, 255),
    # Gemas y terciopelo
    "ruby": (224, 38, 52, 255),
    "sapphire": (46, 152, 236, 255),
    "emerald": (44, 204, 96, 255),
    "crimson_hi": (198, 48, 62, 255),
    "crimson": (162, 32, 46, 255),
    "crimson_sh": (116, 20, 32, 255),
    # Armadura de caballero (placas plateadas brillantes vs cota de malla oscura)
    "armor_hi": (240, 246, 252, 255),
    "armor": (196, 208, 224, 255),
    "armor_sh": (124, 138, 158, 255),
    "chain_hi": (88, 96, 112, 255),
    "chain": (58, 64, 76, 255),
    "chain_sh": (38, 42, 52, 255),
    "steel_hi": (140, 150, 164, 255),
    "steel": (96, 104, 118, 255),
    "steel_sh": (58, 64, 76, 255),
    "dark_metal": (38, 44, 54, 255),
    "flame": (255, 148, 36, 255),
    "flame_hi": (255, 222, 92, 255),
}


def uid():
    return str(uuid.uuid4())


class AtlasPacker:
    def __init__(self, width=ATLAS_W, height=ATLAS_H):
        self.width = width
        self.height = height
        self.x = 0
        self.y = 0
        self.row_h = 0
        self.img = Image.new("RGBA", (width, height), (0, 0, 0, 0))

    def alloc(self, w, h):
        w = max(1, int(round(w)))
        h = max(1, int(round(h)))
        if self.x + w > self.width:
            self.x = 0
            self.y += self.row_h + 1
            self.row_h = 0
        if self.y + h > self.height:
            raise RuntimeError(f"Atlas {self.width}x{self.height} lleno al pedir {w}x{h}")
        rx, ry = self.x, self.y
        self.x += w + 1
        self.row_h = max(self.row_h, h)
        return rx, ry, w, h

    def paint_clean(self, x, y, w, h, base, sh, hi, pattern=None):
        px = self.img.load()
        for dy in range(h):
            for dx in range(w):
                col = base
                if dy == h - 1 or dx == w - 1:
                    col = sh
                elif dy == 0 and dx < w - 1:
                    col = hi

                if pattern == "tank":
                    if dy == 0:
                        col = C["steel_hi"]
                    elif dy == 1 and h >= 4:
                        col = C["gold"]
                    elif dy == h - 1:
                        col = C["dark_metal"]
                elif pattern == "armor_plate":
                    if dy == 0 or dx == 0:
                        col = C["armor_hi"]
                    elif dy == h - 1 or dx == w - 1:
                        col = C["armor_sh"]
                elif pattern == "chainmail":
                    col = C["chain_hi"] if (dx + dy) % 2 == 0 else C["chain"]
                px[x + dx, y + dy] = col


def add_cube(elements, packer, name, frm, to, origin=None, rotation=None, style="pig", painter=None, pattern=None, skip_atlas=False, uv_override=None):
    if origin is None:
        origin = [round((frm[i] + to[i]) / 2, 3) for i in range(3)]
    if rotation is None:
        rotation = [0, 0, 0]

    sx = max(1, int(round(abs(to[0] - frm[0]))))
    sy = max(1, int(round(abs(to[1] - frm[1]))))
    sz = max(1, int(round(abs(to[2] - frm[2]))))

    frm_s = [round(v * SCALE, 3) for v in frm]
    to_s = [round(v * SCALE, 3) for v in to]
    origin_s = [round(v * SCALE, 3) for v in origin]

    styles = {
        "pig": (C["pig"], C["pig_sh"], C["pig_hi"]),
        "snout": (C["snout"], C["snout_sh"], C["snout_hi"]),
        "hoof": (C["hoof"], C["hoof_sh"], C["hoof_hi"]),
        "gold": (C["gold"], C["gold_sh"], C["gold_hi"]),
        "crimson": (C["crimson"], C["crimson_sh"], C["crimson_hi"]),
        "armor": (C["armor"], C["armor_sh"], C["armor_hi"]),
        "chain": (C["chain"], C["chain_sh"], C["chain_hi"]),
        "steel": (C["steel"], C["steel_sh"], C["steel_hi"]),
        "dark_metal": (C["dark_metal"], C["dark_metal"], C["steel_sh"]),
        "flame": (C["flame"], C["flame"], C["flame_hi"]),
    }
    base, sh, hi = styles[style]

    dims = {
        "north": (sx, sy),
        "south": (sx, sy),
        "east": (sz, sy),
        "west": (sz, sy),
        "up": (sx, sz),
        "down": (sx, sz),
    }
    if uv_override:
        dims.update(uv_override)

    faces = {}
    for fname, (fw, fh) in dims.items():
        if skip_atlas:
            faces[fname] = {"uv": [0, 0, 1, 1], "texture": 0}
            continue
        ux, uy, uw, uh = packer.alloc(fw, fh)
        if fname == "down":
            packer.paint_clean(ux, uy, uw, uh, sh, sh, base)
        elif fname == "up":
            packer.paint_clean(ux, uy, uw, uh, hi, base, hi, pattern=pattern)
        else:
            packer.paint_clean(ux, uy, uw, uh, base, sh, hi, pattern=pattern)

        if painter is not None:
            painter(packer.img, fname, ux, uy, uw, uh)

        faces[fname] = {"uv": [ux, uy, ux + uw, uy + uh], "texture": 0}

    el_id = uid()
    elements.append(
        {
            "name": name,
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "from": frm_s,
            "to": to_s,
            "autouv": 0,
            "color": 0,
            "origin": origin_s,
            "rotation": rotation,
            "faces": faces,
            "type": "cube",
            "uuid": el_id,
        }
    )
    return el_id


def paint_pig_face(img, fname, ux, uy, uw, uh):
    px = img.load()
    if fname == "north" and uw >= 11 and uh >= 8:
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["pig_sh"] if dx % 4 != 2 else C["pig_mid"]
            px[ux + dx, uy + 1] = C["pig_hi"] if dx in (2, 3, 6, 7) else C["pig"]
        for dy in (3, 4):
            px[ux + 2, uy + dy] = C["eye"]
            px[ux + uw - 3, uy + dy] = C["eye"]
        px[ux + 1, uy + 5] = C["pig_hi"]
        px[ux + uw - 2, uy + 5] = C["pig_hi"]
    elif fname in ("east", "west", "south"):
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["pig_sh"]


def paint_snout(img, fname, ux, uy, uw, uh):
    if fname == "north" and uw >= 6 and uh >= 3:
        px = img.load()
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["snout_hi"]
            px[ux + dx, uy + uh - 1] = C["snout_sh"]
        px[ux + 1, uy + 1] = C["nostril"]
        px[ux + uw - 2, uy + 1] = C["nostril"]


def paint_crown_band(img, fname, ux, uy, uw, uh):
    if fname in ("north", "south", "east", "west") and uw >= 6:
        px = img.load()
        mid = uw // 2
        px[ux + mid, uy + 0] = C["ruby"] if fname in ("north", "south") else C["sapphire"]
        if uw >= 9:
            px[ux + 2, uy + 0] = C["emerald"]
            px[ux + uw - 3, uy + 0] = C["emerald"]


def paint_chestplate(img, fname, ux, uy, uw, uh):
    if fname == "north" and uw >= 7 and uh >= 4:
        px = img.load()
        mid = uw // 2
        # Borde dorado superior y remaches en esquinas
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["gold"]
        px[ux + mid - 1, uy + 0] = C["gold_hi"]
        px[ux + mid, uy + 0] = C["gold_hi"]
        # Cruz/emblema real en el centro del peto
        px[ux + mid - 1, uy + 1] = C["gold_hi"]
        px[ux + mid, uy + 1] = C["gold_hi"]
        px[ux + mid - 1, uy + 2] = C["gold"]
        px[ux + mid, uy + 2] = C["gold"]
        # Remaches en esquinas inferiores
        px[ux + 1, uy + uh - 2] = C["armor_hi"]
        px[ux + uw - 2, uy + uh - 2] = C["armor_hi"]


def paint_arm_grad(img, fname, ux, uy, uw, uh):
    if fname in ("north", "south", "east", "west") and uh >= 3:
        px = img.load()
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["pig_hi"]
            px[ux + dx, uy + uh - 1] = C["pig_sh"]


def make_group(name, origin, children):
    return {
        "name": name,
        "origin": [round(v * SCALE, 3) for v in origin],
        "color": 0,
        "uuid": uid(),
        "export": True,
        "mirror_uv": False,
        "isOpen": True,
        "locked": False,
        "visibility": True,
        "autouv": 0,
        "children": children,
    }


def kf(channel, time, x, y, z, interp="catmullrom"):
    return {
        "channel": channel,
        "data_points": [{"x": str(x), "y": str(y), "z": str(z)}],
        "uuid": uid(),
        "time": time,
        "color": -1,
        "interpolation": interp,
    }


def build_cerdo_rey():
    packer = AtlasPacker()
    elements = []

    # --- PIERNAS CON GREBAS, RODILLERAS 3D Y PEZUÑAS ---
    r_leg = [
        add_cube(elements, packer, "greave_r", [-4.3, 2.2, -2.2], [-0.5, 4.0, 2.2], [-2.3, 3.4, 0.0], style="armor", pattern="armor_plate"),
        add_cube(elements, packer, "knee_r", [-3.6, 3.1, -2.65], [-1.2, 4.4, -2.1], [-2.3, 3.4, 0.0], style="gold"),
        add_cube(elements, packer, "leg_r", [-4.0, 1.1, -1.9], [-0.7, 2.3, 1.9], [-2.3, 3.4, 0.0], style="chain", pattern="chainmail"),
        add_cube(elements, packer, "hoof_r", [-4.1, 0.0, -2.1], [-0.6, 1.2, 2.0], [-2.3, 3.4, 0.0], style="hoof"),
    ]
    l_leg = [
        add_cube(elements, packer, "greave_l", [0.5, 2.2, -2.2], [4.3, 4.0, 2.2], [2.3, 3.4, 0.0], style="armor", pattern="armor_plate"),
        add_cube(elements, packer, "knee_l", [1.2, 3.1, -2.65], [3.6, 4.4, -2.1], [2.3, 3.4, 0.0], style="gold"),
        add_cube(elements, packer, "leg_l", [0.7, 1.1, -1.9], [4.0, 2.3, 1.9], [2.3, 3.4, 0.0], style="chain", pattern="chainmail"),
        add_cube(elements, packer, "hoof_l", [0.6, 0.0, -2.1], [4.1, 1.2, 2.0], [2.3, 3.4, 0.0], style="hoof"),
    ]

    # --- ARMADURA DE CABALLERO EN CAPAS 3D (COTA BASE + PETO + ESCARCELAS + CINTURÓN) ---
    body = [
        add_cube(elements, packer, "under_chain", [-4.3, 3.4, -2.7], [4.3, 9.0, 2.7], [0, 6.0, 0], style="chain", pattern="chainmail"),
        add_cube(elements, packer, "breastplate", [-4.1, 5.1, -3.25], [4.1, 8.8, 3.1], [0, 6.0, 0], style="armor", painter=paint_chestplate, pattern="armor_plate"),
        add_cube(elements, packer, "tunic_skirt", [-2.2, 3.0, -2.95], [2.2, 4.8, 2.95], [0, 6.0, 0], style="crimson"),
        add_cube(elements, packer, "tasset_r", [-4.6, 3.0, -3.15], [-1.3, 4.9, 2.9], [0, 6.0, 0], style="armor", pattern="armor_plate"),
        add_cube(elements, packer, "tasset_l", [1.3, 3.0, -3.15], [4.6, 4.9, 2.9], [0, 6.0, 0], style="armor", pattern="armor_plate"),
        add_cube(elements, packer, "belt", [-4.6, 4.7, -3.35], [4.6, 5.4, 3.15], [0, 6.0, 0], style="dark_metal"),
        add_cube(elements, packer, "belt_buckle", [-1.3, 4.5, -3.55], [1.3, 5.6, -3.1], [0, 6.0, 0], style="gold"),
        add_cube(elements, packer, "gorget", [-3.6, 8.6, -2.7], [3.6, 9.4, 2.7], [0, 6.0, 0], style="gold"),
        add_cube(elements, packer, "strap_r", [-3.3, 7.6, -3.35], [-2.2, 9.5, 3.2], [0, 6.0, 0], style="dark_metal"),
        add_cube(elements, packer, "strap_l", [2.2, 7.6, -3.35], [3.3, 9.5, 3.2], [0, 6.0, 0], style="dark_metal"),
    ]

    # --- JETPACK EN LA ESPALDA ---
    jetpack = [
        add_cube(elements, packer, "jp_plate", [-3.2, 4.4, 2.9], [3.2, 8.8, 3.7], [0, 6.5, 3.3], style="dark_metal"),
        add_cube(elements, packer, "jp_tank_r", [-4.0, 4.0, 3.4], [-1.2, 9.8, 5.8], [0, 6.5, 3.3], style="steel", pattern="tank"),
        add_cube(elements, packer, "jp_tank_l", [1.2, 4.0, 3.4], [4.0, 9.8, 5.8], [0, 6.5, 3.3], style="steel", pattern="tank"),
        add_cube(elements, packer, "jp_nozzle_r", [-3.6, 2.8, 3.7], [-1.6, 4.1, 5.5], [0, 6.5, 3.3], style="dark_metal"),
        add_cube(elements, packer, "jp_nozzle_l", [1.6, 2.8, 3.7], [3.6, 4.1, 5.5], [0, 6.5, 3.3], style="dark_metal"),
        add_cube(elements, packer, "jp_core_r", [-3.2, 2.4, 4.0], [-2.0, 2.9, 5.2], [0, 6.5, 3.3], style="flame"),
        add_cube(elements, packer, "jp_core_l", [2.0, 2.4, 4.0], [3.2, 2.9, 5.2], [0, 6.5, 3.3], style="flame"),
    ]

    # --- BRAZOS CON HOMBRERAS ESCALONADAS, COTA Y GUANTELETES ---
    r_arm = [
        add_cube(elements, packer, "pauldron_top_r", [-8.2, 7.5, -2.1], [-4.2, 9.6, 2.1], [-4.5, 8.4, 0.0], rotation=[0, 0, -14], style="armor", pattern="armor_plate"),
        add_cube(elements, packer, "pauldron_trim_r", [-8.3, 7.1, -2.15], [-4.3, 7.6, 2.15], [-4.5, 8.4, 0.0], rotation=[0, 0, -14], style="gold"),
        add_cube(elements, packer, "arm_r", [-7.3, 5.1, -1.5], [-4.5, 7.2, 1.5], [-4.5, 8.4, 0.0], rotation=[0, 0, -14], style="chain", pattern="chainmail"),
        add_cube(elements, packer, "gauntlet_r", [-7.6, 3.8, -1.75], [-4.3, 5.3, 1.75], [-4.5, 8.4, 0.0], rotation=[0, 0, -14], style="armor", pattern="armor_plate"),
    ]
    l_arm = [
        add_cube(elements, packer, "pauldron_top_l", [4.2, 7.5, -2.1], [8.2, 9.6, 2.1], [4.5, 8.4, 0.0], rotation=[0, 0, 14], style="armor", pattern="armor_plate"),
        add_cube(elements, packer, "pauldron_trim_l", [4.3, 7.1, -2.15], [8.3, 7.6, 2.15], [4.5, 8.4, 0.0], rotation=[0, 0, 14], style="gold"),
        add_cube(elements, packer, "arm_l", [4.5, 5.1, -1.5], [7.3, 7.2, 1.5], [4.5, 8.4, 0.0], rotation=[0, 0, 14], style="chain", pattern="chainmail"),
        add_cube(elements, packer, "gauntlet_l", [4.3, 3.8, -1.75], [7.6, 5.3, 1.75], [4.5, 8.4, 0.0], rotation=[0, 0, 14], style="armor", pattern="armor_plate"),
    ]

    # --- CABEZA DE CERDO + OREJAS + CORONA ---
    head_base = [
        add_cube(elements, packer, "head_cube", [-5.5, 8.8, -4.2], [5.5, 16.8, 4.2], [0, 9.0, 0], style="pig", painter=paint_pig_face),
        add_cube(
            elements,
            packer,
            "snout",
            [-2.5, 11.2, -5.65],
            [2.5, 14.2, -4.15],
            [0, 12.7, -4.2],
            style="snout",
            painter=paint_snout,
            uv_override={"north": (6, 3)},
        ),
    ]

    ear_r = [
        add_cube(elements, packer, "ear_r_cube", [-7.0, 11.6, -1.3], [-5.3, 15.0, 1.4], [-5.5, 14.8, 0.0], rotation=[0, 0, -28], style="pig"),
    ]
    ear_l = [
        add_cube(elements, packer, "ear_l_cube", [5.3, 11.6, -1.3], [7.0, 15.0, 1.4], [5.5, 14.8, 0.0], rotation=[0, 0, 28], style="pig"),
    ]

    crown = [
        add_cube(elements, packer, "crown_velvet", [-4.6, 16.8, -3.6], [4.6, 19.0, 3.6], [0, 16.8, 0], style="crimson"),
        add_cube(elements, packer, "crown_base", [-5.4, 16.4, -4.4], [5.4, 18.0, 4.4], [0, 16.8, 0], style="gold", painter=paint_crown_band),
        add_cube(elements, packer, "crown_peak_f_mid", [-1.2, 18.0, -4.5], [1.2, 20.1, -3.5], [0, 16.8, 0], style="gold"),
        add_cube(elements, packer, "crown_peak_f_r", [-4.8, 18.0, -4.5], [-2.8, 19.6, -3.5], [0, 16.8, 0], style="gold"),
        add_cube(elements, packer, "crown_peak_f_l", [2.8, 18.0, -4.5], [4.8, 19.6, -3.5], [0, 16.8, 0], style="gold"),
        add_cube(elements, packer, "crown_peak_b_r", [-4.8, 18.0, 3.5], [-2.8, 19.6, 4.5], [0, 16.8, 0], style="gold"),
        add_cube(elements, packer, "crown_peak_b_l", [2.8, 18.0, 3.5], [4.8, 19.6, 4.5], [0, 16.8, 0], style="gold"),
    ]

    hitbox_id = add_cube(elements, packer, "hitbox", [-6.5, 0.0, -6.5], [6.5, 25.0, 6.5], [0, 0, 0], style="pig", skip_atlas=True)

    ear_r_g = make_group("ear_right", [-5.5, 14.8, 0.0], ear_r)
    ear_l_g = make_group("ear_left", [5.5, 14.8, 0.0], ear_l)
    crown_g = make_group("crown", [0, 16.8, 0], crown)
    head_g = make_group("head", [0, 9.0, 0], head_base + [ear_r_g, ear_l_g, crown_g])
    jetpack_g = make_group("jetpack", [0, 6.5, 3.3], jetpack)
    body_g = make_group("body", [0, 6.0, 0], body + [jetpack_g])
    r_arm_g = make_group("right_arm", [-4.5, 8.4, 0.0], r_arm)
    l_arm_g = make_group("left_arm", [4.5, 8.4, 0.0], l_arm)
    r_leg_g = make_group("right_leg", [-2.3, 3.4, 0.0], r_leg)
    l_leg_g = make_group("left_leg", [2.3, 3.4, 0.0], l_leg)
    hitbox_g = make_group("hitbox", [0, 0, 0], [hitbox_id])

    outliner = [body_g, head_g, r_arm_g, l_arm_g, r_leg_g, l_leg_g, hitbox_g]

    # Levitación ambiental suave (4.8s): flotación estable y orgánica
    buzz_pos = [
        (0.0,  0.0,  7.6,  0.0),
        (1.2,  0.2,  8.8, -0.1),
        (2.4,  0.0,  7.8,  0.1),
        (3.6, -0.2,  8.9, -0.1),
        (4.8,  0.0,  7.6,  0.0),
    ]
    shared_kfs = [kf("position", t, x, y, z) for (t, x, y, z) in buzz_pos]

    idle_anim = {
        "uuid": uid(),
        "name": "idle",
        "loop": "loop",
        "override": False,
        "length": 4.8,
        "snapping": 24,
        "selected": True,
        "anim_time_update": "",
        "blend_weight": "",
        "start_delay": "",
        "loop_delay": "",
        "animators": {
            body_g["uuid"]: {
                "name": "body",
                "type": "bone",
                "keyframes": shared_kfs + [
                    kf("rotation", 0.0, 8, 0, -1),
                    kf("rotation", 1.2, 11, 2, 2),
                    kf("rotation", 2.4, 7, 0, -2),
                    kf("rotation", 3.6, 11, -2, 1),
                    kf("rotation", 4.8, 8, 0, -1),
                ],
            },
            jetpack_g["uuid"]: {
                "name": "jetpack",
                "type": "bone",
                "keyframes": [
                    kf("position", t, 0, (0.15 if i % 2 == 1 else 0.0), 0)
                    for i, t in enumerate([0.0, 0.6, 1.2, 1.8, 2.4, 3.0, 3.6, 4.2, 4.8])
                ],
            },
            head_g["uuid"]: {
                "name": "head",
                "type": "bone",
                "keyframes": [kf("position", t, x, y + 0.05, z) for (t, x, y, z) in buzz_pos] + [
                    kf("rotation", 0.0, -2, 0, 0),
                    kf("rotation", 1.2, -4, 12, 2),
                    kf("rotation", 2.4, 1, 0, -1),
                    kf("rotation", 3.6, -4, -12, -2),
                    kf("rotation", 4.8, -2, 0, 0),
                ],
            },
            ear_r_g["uuid"]: {
                "name": "ear_right",
                "type": "bone",
                "keyframes": [
                    kf("rotation", 0.0, 0, 0, -4),
                    kf("rotation", 1.2, 0, 0, -10),
                    kf("rotation", 2.4, 0, 0, -4),
                    kf("rotation", 3.6, 0, 0, -10),
                    kf("rotation", 4.8, 0, 0, -4),
                ],
            },
            ear_l_g["uuid"]: {
                "name": "ear_left",
                "type": "bone",
                "keyframes": [
                    kf("rotation", 0.0, 0, 0, 4),
                    kf("rotation", 1.2, 0, 0, 10),
                    kf("rotation", 2.4, 0, 0, 4),
                    kf("rotation", 3.6, 0, 0, 10),
                    kf("rotation", 4.8, 0, 0, 4),
                ],
            },
            r_arm_g["uuid"]: {
                "name": "right_arm",
                "type": "bone",
                "keyframes": shared_kfs + [
                    kf("rotation", 0.0, 2, 0, -12),
                    kf("rotation", 1.2, -3, 0, -17),
                    kf("rotation", 2.4, 3, 0, -11),
                    kf("rotation", 3.6, -3, 0, -17),
                    kf("rotation", 4.8, 2, 0, -12),
                ],
            },
            l_arm_g["uuid"]: {
                "name": "left_arm",
                "type": "bone",
                "keyframes": shared_kfs + [
                    kf("rotation", 0.0, 2, 0, 12),
                    kf("rotation", 1.2, -3, 0, 17),
                    kf("rotation", 2.4, 3, 0, 11),
                    kf("rotation", 3.6, -3, 0, 17),
                    kf("rotation", 4.8, 2, 0, 12),
                ],
            },
            r_leg_g["uuid"]: {
                "name": "right_leg",
                "type": "bone",
                "keyframes": shared_kfs + [
                    kf("rotation", 0.0, 14, 0, -4),
                    kf("rotation", 1.2, 19, 0, -6),
                    kf("rotation", 2.4, 13, 0, -4),
                    kf("rotation", 3.6, 19, 0, -6),
                    kf("rotation", 4.8, 14, 0, -4),
                ],
            },
            l_leg_g["uuid"]: {
                "name": "left_leg",
                "type": "bone",
                "keyframes": shared_kfs + [
                    kf("rotation", 0.0, 17, 0, 4),
                    kf("rotation", 1.2, 22, 0, 6),
                    kf("rotation", 2.4, 16, 0, 4),
                    kf("rotation", 3.6, 22, 0, 6),
                    kf("rotation", 4.8, 17, 0, 4),
                ],
            },
        },
    }

    buf = io.BytesIO()
    packer.img.save(buf, format="PNG")
    b64_tex = base64.b64encode(buf.getvalue()).decode("ascii")

    bbmodel = {
        "meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
        "name": "cerdo_rey",
        "model_identifier": "cerdo_rey",
        "visible_box": [1.6, 2.4, 0.0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "resolution": {"width": ATLAS_W, "height": ATLAS_H},
        "elements": elements,
        "outliner": outliner,
        "textures": [
            {
                "path": "cerdo_rey.png",
                "name": "cerdo_rey.png",
                "folder": "",
                "namespace": "",
                "id": "0",
                "particle": False,
                "render_mode": "default",
                "render_sides": "auto",
                "frame_time": 1,
                "frame_order_type": "loop",
                "frame_order": "",
                "frame_interpolate": False,
                "visible": True,
                "saved": True,
                "uuid": uid(),
                "source": f"data:image/png;base64,{b64_tex}",
                "width": ATLAS_W,
                "height": ATLAS_H,
                "uv_width": ATLAS_W,
                "uv_height": ATLAS_H,
            }
        ],
        "animations": [idle_anim],
    }

    out_dir = os.path.join("creator", "output", "models")
    os.makedirs(out_dir, exist_ok=True)
    png_path = os.path.join(out_dir, "cerdo_rey.png")
    bb_path = os.path.join(out_dir, "cerdo_rey.bbmodel")

    packer.img.save(png_path, format="PNG")
    with open(bb_path, "w", encoding="utf-8") as f:
        json.dump(bbmodel, f, indent=2)

    print(f"Generado v3: {bb_path} (atlas y={packer.y + packer.row_h}/{ATLAS_H}, cubos={len(elements)})")


if __name__ == "__main__":
    build_cerdo_rey()

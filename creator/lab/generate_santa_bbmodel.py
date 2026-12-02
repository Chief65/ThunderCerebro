"""
Generador v3 de Santa Claus (.bbmodel + .png) refinado para máxima fidelidad a referencia Grumblin.
- Geometría: brazos con codo adelantado, barba en 3 capas escalonadas, bigote handlebar con ganchos finos,
  gorro con doble pliegue y pompón grande, chaqueta con ribetes y bolsillos naranjas, botas compactas.
- Animación 'idle' (4.8s): respiración + pestañeo + risa "Jo, jo, jo" sujetándose la barriga.
"""

import base64
import io
import json
import os
import uuid
from PIL import Image

ATLAS_W = 128
ATLAS_H = 128
SCALE = 1.22

C = {
    "red": (198, 48, 32, 255),
    "red_hi": (224, 72, 42, 255),
    "red_orange": (226, 92, 44, 255),
    "red_sh": (146, 30, 26, 255),
    "red_deep": (112, 20, 26, 255),
    "pants": (138, 28, 36, 255),
    "pants_sh": (100, 20, 28, 255),
    "cream": (246, 236, 212, 255),
    "cream_hi": (255, 250, 238, 255),
    "cream_sh": (212, 194, 166, 255),
    "white": (252, 248, 242, 255),
    "white_hi": (255, 255, 255, 255),
    "white_sh": (226, 218, 206, 255),
    "skin": (248, 184, 144, 255),
    "skin_hi": (255, 206, 172, 255),
    "skin_sh": (214, 142, 104, 255),
    "cheek": (238, 132, 108, 255),
    "nose": (216, 54, 42, 255),
    "nose_hi": (242, 88, 70, 255),
    "nose_sh": (164, 32, 28, 255),
    "belt": (110, 66, 38, 255),
    "belt_hi": (136, 86, 52, 255),
    "belt_sh": (76, 44, 24, 255),
    "boot": (134, 86, 50, 255),
    "boot_hi": (158, 106, 64, 255),
    "boot_sh": (92, 56, 32, 255),
    "sole": (72, 42, 24, 255),
    "gold": (246, 190, 52, 255),
    "gold_hi": (255, 226, 108, 255),
    "gold_sh": (184, 128, 22, 255),
    "eye_blk": (28, 22, 26, 255),
    "eye_wht": (255, 255, 255, 255),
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

    def paint_clean(self, x, y, w, h, base, sh, hi, stripe=None):
        px = self.img.load()
        for dy in range(h):
            for dx in range(w):
                col = base
                if dy == h - 1 or dx == w - 1:
                    col = sh
                elif dy == 0 and dx < w - 1:
                    col = hi
                if stripe == "vertical" and dx % 2 == 1 and 0 < dy < h - 1:
                    col = hi if col == base else col
                elif stripe == "pocket" and w >= 4 and h >= 4 and dy == 1:
                    col = hi
                elif stripe == "wool" and ((dx + dy) % 4 == 0) and 0 < dy < h - 1:
                    col = sh if col == base else col
                px[x + dx, y + dy] = col


def add_cube(elements, packer, name, frm, to, origin=None, rotation=None, style="red", painter=None, stripe=None, skip_atlas=False):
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
        "red": (C["red"], C["red_sh"], C["red_hi"]),
        "red_orange": (C["red_orange"], C["red"], C["red_hi"]),
        "red_deep": (C["red_sh"], C["red_deep"], C["red"]),
        "pants": (C["pants"], C["pants_sh"], C["red_sh"]),
        "cream": (C["cream"], C["cream_sh"], C["cream_hi"]),
        "white": (C["white"], C["white_sh"], C["white_hi"]),
        "skin": (C["skin"], C["skin_sh"], C["skin_hi"]),
        "nose": (C["nose"], C["nose_sh"], C["nose_hi"]),
        "belt": (C["belt"], C["belt_sh"], C["belt_hi"]),
        "boot": (C["boot"], C["boot_sh"], C["boot_hi"]),
        "sole": (C["sole"], C["sole"], C["boot_sh"]),
        "gold": (C["gold"], C["gold_sh"], C["gold_hi"]),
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

    faces = {}
    for fname, (fw, fh) in dims.items():
        if skip_atlas:
            faces[fname] = {"uv": [0, 0, 1, 1], "texture": 0}
            continue
        ux, uy, uw, uh = packer.alloc(fw, fh)
        if fname == "down":
            packer.paint_clean(ux, uy, uw, uh, sh, sh, base)
        elif fname == "up":
            packer.paint_clean(ux, uy, uw, uh, hi, base, hi, stripe=stripe if stripe == "wool" else None)
        else:
            packer.paint_clean(ux, uy, uw, uh, base, sh, hi, stripe=stripe)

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


def paint_face(img, fname, ux, uy, uw, uh):
    if fname != "north" or uw < 8 or uh < 7:
        return
    px = img.load()
    # Ojos bajados 2 píxeles (filas 4 y 5) + mejillas en fila 6
    px[ux + 1, uy + 4] = C["eye_wht"]
    px[ux + 1, uy + 5] = C["eye_wht"]
    px[ux + 2, uy + 4] = C["eye_blk"]
    px[ux + 2, uy + 5] = C["eye_blk"]
    px[ux + uw - 2, uy + 4] = C["eye_wht"]
    px[ux + uw - 2, uy + 5] = C["eye_wht"]
    px[ux + uw - 3, uy + 4] = C["eye_blk"]
    px[ux + uw - 3, uy + 5] = C["eye_blk"]
    # Mejillas cálidas
    px[ux + 1, uy + 6] = C["cheek"]
    px[ux + uw - 2, uy + 6] = C["cheek"]


def paint_buckle(img, fname, ux, uy, uw, uh):
    if fname != "north" or uw < 4 or uh < 3:
        return
    px = img.load()
    for dy in range(1, uh - 1):
        for dx in range(1, uw - 1):
            px[ux + dx, uy + dy] = C["belt"]


def paint_hand(img, fname, ux, uy, uw, uh):
    px = img.load()
    if fname in ("north", "east", "west") and uw >= 3 and uh >= 3:
        px[ux + 1, uy + uh - 1] = C["skin_sh"]
        px[ux + 1, uy + uh - 2] = C["skin_sh"]
        if uw >= 4:
            px[ux + uw - 2, uy + uh - 1] = C["skin_sh"]
            px[ux + uw - 2, uy + uh - 2] = C["skin_sh"]


def paint_coat_front(img, fname, ux, uy, uw, uh):
    if fname == "north" and uw >= 8 and uh >= 4:
        px = img.load()
        mid = uw // 2
        for dy in range(uh):
            px[ux + mid, uy + dy] = C["red_sh"]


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


def build_santa():
    packer = AtlasPacker()
    elements = []

    # --- PIERNA DERECHA (-X), compacta ---
    r_leg = [
        add_cube(elements, packer, "sole_r", [-4.6, 0.0, -3.3], [-0.4, 1.3, 2.7], [-2.5, 6.0, 0.0], style="sole"),
        add_cube(elements, packer, "boot_r", [-4.5, 1.3, -3.0], [-0.5, 3.8, 2.6], [-2.5, 6.0, 0.0], style="boot"),
        add_cube(elements, packer, "pants_r", [-4.4, 3.8, -2.4], [-0.6, 6.4, 2.3], [-2.5, 6.0, 0.0], style="pants"),
    ]

    # --- PIERNA IZQUIERDA (+X) ---
    l_leg = [
        add_cube(elements, packer, "sole_l", [0.4, 0.0, -3.3], [4.6, 1.3, 2.7], [2.5, 6.0, 0.0], style="sole"),
        add_cube(elements, packer, "boot_l", [0.5, 1.3, -3.0], [4.5, 3.8, 2.6], [2.5, 6.0, 0.0], style="boot"),
        add_cube(elements, packer, "pants_l", [0.6, 3.8, -2.4], [4.4, 6.4, 2.3], [2.5, 6.0, 0.0], style="pants"),
    ]

    # --- TORSO / CHAQUETA / CINTURÓN ---
    body = [
        add_cube(elements, packer, "coat_hem", [-6.2, 5.7, -4.3], [6.2, 6.7, 3.8], [0, 6.5, 0], style="red_deep"),
        add_cube(elements, packer, "coat_skirt", [-6.1, 6.7, -4.2], [6.1, 9.6, 3.7], [0, 6.5, 0], style="red", painter=paint_coat_front),
        add_cube(elements, packer, "pocket_r", [-5.8, 6.5, -4.85], [-1.1, 9.5, -4.2], [0, 6.5, 0], style="red_orange", stripe="pocket"),
        add_cube(elements, packer, "pocket_l", [1.1, 6.5, -4.85], [5.8, 9.5, -4.2], [0, 6.5, 0], style="red_orange", stripe="pocket"),
        add_cube(elements, packer, "belt", [-6.5, 9.6, -5.35], [6.5, 12.0, 4.0], [0, 6.5, 0], style="belt"),
        add_cube(elements, packer, "buckle", [-2.1, 9.4, -5.85], [2.1, 12.2, -5.3], [0, 6.5, 0], style="gold", painter=paint_buckle),
        add_cube(elements, packer, "torso_upper", [-6.2, 12.0, -4.0], [6.2, 19.2, 3.8], [0, 6.5, 0], style="red"),
    ]

    # --- SUBHUESO BARRIGA (movimiento propio al respirar y reír) ---
    belly = [
        add_cube(elements, packer, "belly_main", [-5.6, 12.0, -5.2], [5.6, 16.0, -3.95], [0, 14.0, -4.0], style="red_orange"),
        add_cube(elements, packer, "belly_top", [-5.0, 16.0, -4.7], [5.0, 18.2, -3.95], [0, 14.0, -4.0], style="red"),
    ]

    # --- BRAZO DERECHO (-X), codo ligeramente adelantado (+8 en X = -Z) ---
    r_arm = [
        add_cube(elements, packer, "shoulder_r", [-9.7, 15.0, -2.5], [-6.1, 18.9, 2.4], [-6.2, 17.6, 0.0], style="red_orange"),
        add_cube(elements, packer, "sleeve_r", [-9.5, 11.4, -2.8], [-6.2, 15.0, 2.0], [-6.2, 17.6, 0.0], rotation=[8, 0, 0], style="red"),
        add_cube(elements, packer, "cuff_r", [-9.8, 9.6, -3.2], [-6.0, 11.4, 1.9], [-6.2, 17.6, 0.0], rotation=[8, 0, 0], style="cream", stripe="wool"),
        add_cube(elements, packer, "hand_r", [-9.6, 6.8, -3.0], [-6.2, 9.6, 1.6], [-6.2, 17.6, 0.0], rotation=[8, 0, 0], style="skin", painter=paint_hand),
    ]

    # --- BRAZO IZQUIERDO (+X) ---
    l_arm = [
        add_cube(elements, packer, "shoulder_l", [6.1, 15.0, -2.5], [9.7, 18.9, 2.4], [6.2, 17.6, 0.0], style="red_orange"),
        add_cube(elements, packer, "sleeve_l", [6.2, 11.4, -2.8], [9.5, 15.0, 2.0], [6.2, 17.6, 0.0], rotation=[8, 0, 0], style="red"),
        add_cube(elements, packer, "cuff_l", [6.0, 9.6, -3.2], [9.8, 11.4, 1.9], [6.2, 17.6, 0.0], rotation=[8, 0, 0], style="cream", stripe="wool"),
        add_cube(elements, packer, "hand_l", [6.2, 6.8, -3.0], [9.6, 9.6, 1.6], [6.2, 17.6, 0.0], rotation=[8, 0, 0], style="skin", painter=paint_hand),
    ]

    # --- CABEZA, CARA, BIGOTE HANDLEBAR, MELENA ---
    head_base = [
        add_cube(elements, packer, "head_skin", [-4.4, 19.0, -4.1], [4.4, 26.8, 4.0], [0, 19.0, 0], style="skin", painter=paint_face),
        add_cube(elements, packer, "nose", [-1.25, 20.4, -5.45], [1.25, 22.8, -4.05], [0, 21.6, -4.1], style="nose"),
        # Cejas en subhueso propio (justo encima del ojo y=[20.95..22.9])
    ]

    eyebrows = [
        add_cube(elements, packer, "brow_r", [-3.5, 23.1, -4.65], [-1.4, 24.0, -4.12], [-2.45, 23.55, -4.38], rotation=[0, 0, 0], style="white"),
        add_cube(elements, packer, "brow_l", [1.4, 23.1, -4.65], [3.5, 24.0, -4.12], [2.45, 23.55, -4.38], rotation=[0, 0, 0], style="white"),
    ]

    head_extra = [
        # Bigote base + ganchos laterales finos curvados hacia arriba
        add_cube(elements, packer, "stache_base_r", [-3.1, 19.7, -6.2], [-0.3, 21.1, -5.0], [-1.7, 20.4, -5.6], rotation=[0, 0, -5], style="white"),
        add_cube(elements, packer, "stache_base_l", [0.3, 19.7, -6.2], [3.1, 21.1, -5.0], [1.7, 20.4, -5.6], rotation=[0, 0, 5], style="white"),
        add_cube(elements, packer, "stache_hook_r", [-4.8, 20.5, -5.95], [-2.8, 21.4, -5.1], [-3.2, 20.6, -5.5], rotation=[0, 0, 34], style="white"),
        add_cube(elements, packer, "stache_hook_l", [2.8, 20.5, -5.95], [4.8, 21.4, -5.1], [3.2, 20.6, -5.5], rotation=[0, 0, -34], style="white"),
        # Patillas y melena blanca esponjosa
        add_cube(elements, packer, "sideburn_r", [-4.8, 19.5, -2.8], [-4.1, 24.8, 1.2], [0, 19.0, 0], style="white"),
        add_cube(elements, packer, "sideburn_l", [4.1, 19.5, -2.8], [4.8, 24.8, 1.2], [0, 19.0, 0], style="white"),
        add_cube(elements, packer, "hair_back", [-4.8, 18.8, 1.0], [4.8, 25.5, 4.9], [0, 19.0, 0], style="white", stripe="vertical"),
        add_cube(elements, packer, "hair_curl", [-4.2, 17.4, 2.5], [4.2, 19.4, 5.1], [0, 19.0, 0], style="white"),
    ]

    eyelids = [
        add_cube(elements, packer, "eyelid_r", [-3.45, 23.15, -4.45], [-1.45, 24.0, -4.12], [-2.45, 23.55, -4.28], style="skin"),
        add_cube(elements, packer, "eyelid_l", [1.45, 23.15, -4.45], [3.45, 24.0, -4.12], [2.45, 23.55, -4.28], style="skin"),
    ]

    # --- BARBA EN 3 CAPAS ESCALONADAS (sin z-fighting) ---
    beard = [
        add_cube(elements, packer, "beard_top", [-4.3, 17.5, -5.3], [4.3, 20.2, -3.9], [0, 19.5, -4.6], style="white", stripe="vertical"),
        add_cube(elements, packer, "beard_mid", [-3.2, 14.5, -6.05], [3.2, 18.2, -4.3], [0, 18.0, -5.1], style="white", stripe="vertical"),
        add_cube(elements, packer, "beard_tip", [-2.2, 12.8, -5.8], [2.2, 14.8, -4.5], [0, 14.5, -5.1], style="white", stripe="vertical"),
        add_cube(elements, packer, "beard_wing_r", [-4.7, 15.3, -5.6], [-3.25, 19.8, -4.0], [-3.9, 19.0, -4.8], rotation=[0, -8, 8], style="white", stripe="vertical"),
        add_cube(elements, packer, "beard_wing_l", [3.25, 15.3, -5.6], [4.7, 19.8, -4.0], [3.9, 19.0, -4.8], rotation=[0, 8, -8], style="white", stripe="vertical"),
    ]

    # --- GORRO CON DOBLE PLIEGUE Y POMPÓN GRANDE (+X) ---
    hat = [
        add_cube(elements, packer, "hat_rim", [-5.2, 24.7, -4.9], [5.2, 27.1, 4.9], [0, 25.8, 0], style="cream", stripe="wool"),
        add_cube(elements, packer, "hat_fold_1", [-4.5, 26.9, -3.9], [4.5, 29.5, 4.1], [0, 26.9, 0], rotation=[-8, 0, -6], style="red"),
        add_cube(elements, packer, "hat_fold_2", [-3.0, 28.7, -2.5], [4.6, 31.0, 3.3], [0.5, 29.0, 0.2], rotation=[-12, 0, -20], style="red_deep"),
        add_cube(elements, packer, "hat_pompom", [3.5, 26.7, -1.8], [6.7, 29.9, 1.4], [5.1, 28.3, -0.2], style="cream", stripe="wool"),
    ]

    hitbox_id = add_cube(elements, packer, "hitbox", [-7.0, 0.0, -7.0], [7.0, 30.0, 7.0], [0, 0, 0], style="red", skip_atlas=True)

    eyelids_g = make_group("eyelids", [0, 23.65, -4.19], eyelids)
    eyebrows_g = make_group("eyebrows", [0, 23.45, -4.2], eyebrows)
    beard_g = make_group("beard", [0, 19.5, -5.0], beard)
    hat_g = make_group("hat", [0, 25.8, 0], hat)
    head_g = make_group("head", [0, 19.0, 0], head_base + head_extra + [eyelids_g, eyebrows_g, beard_g, hat_g])
    belly_g = make_group("belly", [0, 14.0, -4.0], belly)
    body_g = make_group("body", [0, 6.5, 0], body + [belly_g])
    r_arm_g = make_group("right_arm", [-6.2, 17.6, 0.0], r_arm)
    l_arm_g = make_group("left_arm", [6.2, 17.6, 0.0], l_arm)
    r_leg_g = make_group("right_leg", [-2.5, 6.0, 0.0], r_leg)
    l_leg_g = make_group("left_leg", [2.5, 6.0, 0.0], l_leg)
    hitbox_g = make_group("hitbox", [0, 0, 0], [hitbox_id])

    outliner = [body_g, head_g, r_arm_g, l_arm_g, r_leg_g, l_leg_g, hitbox_g]

    # Animación 'idle' 4.8s:
    # 0.0 - 2.2s: respiración relajada + pestañeo rápido (1.0 - 1.22s)
    # 2.2 - 4.4s: Risa "Jo, jo, jo" echándose atrás y sujetándose la barriga con ambas manos
    # 4.4 - 4.8s: retorno suave a reposo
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
                "keyframes": [
                    kf("position", 0.0, 0, 0, 0),
                    kf("position", 1.1, 0, 0.7, 0),
                    kf("position", 2.2, 0, 0, 0),
                    # 3 rebotes de risa ("Jo, jo, jo")
                    kf("position", 2.55, 0, 0.9, 0),
                    kf("position", 2.85, 0, 0.15, 0),
                    kf("position", 3.15, 0, 0.95, 0),
                    kf("position", 3.45, 0, 0.15, 0),
                    kf("position", 3.75, 0, 0.9, 0),
                    kf("position", 4.15, 0, 0.2, 0),
                    kf("position", 4.8, 0, 0, 0),
                    kf("rotation", 0.0, 0, 0, 0),
                    kf("rotation", 1.1, 2, 0, 0),
                    kf("rotation", 2.2, 0, 0, 0),
                    kf("rotation", 2.55, -5.5, 0, 0),
                    kf("rotation", 3.15, -7.0, 0, 0),
                    kf("rotation", 3.75, -5.5, 0, 0),
                    kf("rotation", 4.8, 0, 0, 0),
                ],
            },
            head_g["uuid"]: {
                "name": "head",
                "type": "bone",
                "keyframes": [
                    kf("position", 0.0, 0, 0, 0),
                    kf("position", 1.1, 0, 0.65, 0),
                    kf("position", 2.2, 0, 0, 0),
                    kf("position", 2.55, 0, 0.95, 0),
                    kf("position", 2.85, 0, 0.2, 0),
                    kf("position", 3.15, 0, 1.0, 0),
                    kf("position", 3.45, 0, 0.2, 0),
                    kf("position", 3.75, 0, 0.95, 0),
                    kf("position", 4.8, 0, 0, 0),
                    kf("rotation", 0.0, -1, -2, 0),
                    kf("rotation", 1.1, 2, 2, 1),
                    kf("rotation", 2.2, 0, 0, 0),
                    kf("rotation", 2.55, -8, 0, 2),
                    kf("rotation", 3.15, -10, 0, -2),
                    kf("rotation", 3.75, -7, 0, 2),
                    kf("rotation", 4.8, -1, -2, 0),
                ],
            },
            eyelids_g["uuid"]: {
                "name": "eyelids",
                "type": "bone",
                "keyframes": [
                    kf("position", 0.0, 0, 0, 0, "linear"),
                    kf("position", 1.0, 0, 0, 0, "linear"),
                    kf("position", 1.1, 0, -2.1, 0, "linear"),
                    kf("position", 1.22, 0, 0, 0, "linear"),
                    # Ojos semicerrados alegres al reír
                    kf("position", 2.35, 0, 0, 0, "linear"),
                    kf("position", 2.55, 0, -1.0, 0, "linear"),
                    kf("position", 3.9, 0, -1.0, 0, "linear"),
                    kf("position", 4.2, 0, 0, 0, "linear"),
                    kf("position", 4.8, 0, 0, 0, "linear"),
                ],
            },
            eyebrows_g["uuid"]: {
                "name": "eyebrows",
                "type": "bone",
                "keyframes": [
                    kf("position", 0.0, 0, 0, 0),
                    kf("position", 1.0, 0, 0, 0),
                    kf("position", 1.1, 0, -0.35, 0),
                    kf("position", 1.22, 0, 0, 0),
                    kf("position", 2.55, 0, 0.55, 0),
                    kf("position", 3.15, 0, 0.7, 0),
                    kf("position", 3.75, 0, 0.55, 0),
                    kf("position", 4.8, 0, 0, 0),
                ],
            },
            belly_g["uuid"]: {
                "name": "belly",
                "type": "bone",
                "keyframes": [
                    kf("position", 0.0, 0, 0, 0),
                    kf("position", 1.1, 0, 0.35, -0.2),
                    kf("position", 2.2, 0, 0, 0),
                    kf("position", 2.55, 0, 0.75, -0.45),
                    kf("position", 2.85, 0, -0.2, 0.1),
                    kf("position", 3.15, 0, 0.8, -0.5),
                    kf("position", 3.45, 0, -0.2, 0.1),
                    kf("position", 3.75, 0, 0.75, -0.45),
                    kf("position", 4.8, 0, 0, 0),
                    kf("rotation", 0.0, 0, 0, 0),
                    kf("rotation", 1.1, 3, 0, 0),
                    kf("rotation", 2.2, 0, 0, 0),
                    kf("rotation", 2.55, -5, 0, 0),
                    kf("rotation", 2.85, 2, 0, 0),
                    kf("rotation", 3.15, -6, 0, 0),
                    kf("rotation", 3.45, 2, 0, 0),
                    kf("rotation", 3.75, -5, 0, 0),
                    kf("rotation", 4.8, 0, 0, 0),
                ],
            },
            r_arm_g["uuid"]: {
                "name": "right_arm",
                "type": "bone",
                "keyframes": [
                    kf("position", 0.0, 0, 0, 0),
                    kf("position", 1.1, 0, 0.6, 0),
                    kf("position", 2.2, 0, 0, 0),
                    kf("position", 2.55, 0.9, 1.1, -0.5),
                    kf("position", 3.75, 0.9, 1.1, -0.5),
                    kf("position", 4.8, 0, 0, 0),
                    # X=+58° sube la mano a y~13.6 delante (-Z), Z=+22° mete la mano al centro de la tripa
                    kf("rotation", 0.0, 3, 0, 3),
                    kf("rotation", 1.1, -2, 0, 6),
                    kf("rotation", 2.2, 3, 0, 3),
                    kf("rotation", 2.55, 58, 0, 22),
                    kf("rotation", 2.85, 52, 0, 20),
                    kf("rotation", 3.15, 60, 0, 24),
                    kf("rotation", 3.45, 52, 0, 20),
                    kf("rotation", 3.75, 58, 0, 22),
                    kf("rotation", 4.8, 3, 0, 3),
                ],
            },
            l_arm_g["uuid"]: {
                "name": "left_arm",
                "type": "bone",
                "keyframes": [
                    kf("position", 0.0, 0, 0, 0),
                    kf("position", 1.1, 0, 0.6, 0),
                    kf("position", 2.2, 0, 0, 0),
                    kf("position", 2.55, -0.9, 1.1, -0.5),
                    kf("position", 3.75, -0.9, 1.1, -0.5),
                    kf("position", 4.8, 0, 0, 0),
                    # X=+58° sube la mano a y~13.6 delante (-Z), Z=-22° mete la mano al centro de la tripa
                    kf("rotation", 0.0, -2, 0, -3),
                    kf("rotation", 1.1, 3, 0, -6),
                    kf("rotation", 2.2, -2, 0, -3),
                    kf("rotation", 2.55, 58, 0, -22),
                    kf("rotation", 2.85, 52, 0, -20),
                    kf("rotation", 3.15, 60, 0, -24),
                    kf("rotation", 3.45, 52, 0, -20),
                    kf("rotation", 3.75, 58, 0, -22),
                    kf("rotation", 4.8, -2, 0, -3),
                ],
            },
            beard_g["uuid"]: {
                "name": "beard",
                "type": "bone",
                "keyframes": [
                    kf("rotation", 0.0, 0, 0, 0),
                    kf("rotation", 1.1, -3, 0, 0),
                    kf("rotation", 2.2, 0, 0, 0),
                    kf("rotation", 2.55, -9, 0, 0),
                    kf("rotation", 2.85, -3, 0, 0),
                    kf("rotation", 3.15, -10, 0, 0),
                    kf("rotation", 3.45, -3, 0, 0),
                    kf("rotation", 3.75, -9, 0, 0),
                    kf("rotation", 4.8, 0, 0, 0),
                ],
            },
            hat_g["uuid"]: {
                "name": "hat",
                "type": "bone",
                "keyframes": [
                    kf("rotation", 0.0, 0, 0, 0),
                    kf("rotation", 1.1, 2, 0, -2),
                    kf("rotation", 2.2, 0, 0, 0),
                    kf("rotation", 2.65, 5, 0, -5),
                    kf("rotation", 3.25, 6, 0, -4),
                    kf("rotation", 3.85, 5, 0, -5),
                    kf("rotation", 4.8, 0, 0, 0),
                ],
            },
        },
    }

    buf = io.BytesIO()
    packer.img.save(buf, format="PNG")
    b64_tex = base64.b64encode(buf.getvalue()).decode("ascii")

    bbmodel = {
        "meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
        "name": "santa_claus",
        "model_identifier": "santa_claus",
        "visible_box": [1.8, 2.5, 0.0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "resolution": {"width": ATLAS_W, "height": ATLAS_H},
        "elements": elements,
        "outliner": outliner,
        "textures": [
            {
                "path": "santa_claus.png",
                "name": "santa_claus.png",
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
    png_path = os.path.join(out_dir, "santa_claus.png")
    bb_path = os.path.join(out_dir, "santa_claus.bbmodel")

    packer.img.save(png_path, format="PNG")
    with open(bb_path, "w", encoding="utf-8") as f:
        json.dump(bbmodel, f, indent=2)

    print(f"Generado v3: {bb_path} (atlas y={packer.y + packer.row_h}/{ATLAS_H}, cubos={len(elements)})")


if __name__ == "__main__":
    build_santa()

"""
Generador v4 de Cerdo Granjero Chibi (.bbmodel + .png) para ModelEngine + MythicMobs.
Texturas hand-painted fieles a la referencia visual:
- Sombrero de paja tejido con variación cálida, cinta terracota y ala con borde calado (alfa).
- Cara de cerdo con oclusión bajo el sombrero, trazos claros en la frente, mejillas sombreadas,
  ojos integrados con cuenca suave y hocico con relieve + 2 fosas nasales (2 px en medio).
- Camisa/mangas blanco-grisáceo con sombreado frío, overol denim con ruido sutil de tela,
  tirantes, botones amarillos brillantes y pantalones hasta la rodilla.
- Brazos y piernas con degradado rosa-salmón y pezuñas oscuras definidas.
"""

import base64
import io
import json
import os
import random
import uuid
from PIL import Image

ATLAS_W = 128
ATLAS_H = 128
SCALE = 1.15

C = {
    # Piel de cerdo (rosa cálido vivo, sin palidez)
    "pig_hi": (248, 184, 180, 255),
    "pig": (236, 148, 144, 255),
    "pig_mid": (218, 122, 120, 255),
    "pig_sh": (196, 98, 98, 255),
    "pig_deep": (166, 76, 80, 255),
    "pig_dark": (132, 54, 58, 255),
    # Hocico
    "snout_hi": (252, 206, 202, 255),
    "snout": (244, 168, 164, 255),
    "snout_sh": (212, 126, 124, 255),
    "nostril": (106, 40, 46, 255),
    # Ojos y pezuñas
    "eye": (34, 14, 18, 255),
    "eye_socket": (146, 62, 66, 255),
    "hoof_hi": (148, 64, 68, 255),
    "hoof": (114, 42, 48, 255),
    "hoof_sh": (80, 26, 32, 255),
    # Sombrero de paja (dorado cálido saturado)
    "straw_hi": (248, 204, 66, 255),
    "straw": (234, 174, 40, 255),
    "straw_mid": (210, 142, 28, 255),
    "straw_sh": (184, 114, 22, 255),
    "ribbon_hi": (234, 118, 30, 255),
    "ribbon": (212, 88, 18, 255),
    "ribbon_sh": (170, 64, 14, 255),
    # Camisa y Overol denim
    "shirt_hi": (244, 244, 242, 255),
    "shirt": (224, 228, 232, 255),
    "shirt_sh": (184, 192, 202, 255),
    "denim_hi": (76, 134, 164, 255),
    "denim": (52, 102, 134, 255),
    "denim_mid": (40, 84, 112, 255),
    "denim_sh": (28, 62, 86, 255),
    "button": (248, 218, 56, 255),
    "button_hi": (255, 244, 128, 255),
    "clear": (0, 0, 0, 0),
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

    def paint_clean(self, x, y, w, h, base, sh, hi, pattern=None, seed=0):
        px = self.img.load()
        rng = random.Random(seed)
        for dy in range(h):
            for dx in range(w):
                col = base
                if dy == h - 1 or dx == w - 1:
                    col = sh
                elif dy == 0 and dx < w - 1:
                    col = hi

                if pattern == "straw":
                    if (dx + dy) % 2 == 0:
                        col = C["straw_hi"] if (dx % 3 != 0) else C["straw"]
                    else:
                        col = C["straw_mid"] if ((dx + dy * 2) % 3 == 0) else C["straw"]
                elif pattern == "straw_brim":
                    is_corner = (w >= 6 and h >= 6 and dx in (0, w - 1) and dy in (0, h - 1))
                    if is_corner:
                        col = C["clear"]
                    elif (dx + dy) % 2 == 0:
                        col = C["straw"]
                    else:
                        col = C["straw_mid"] if (dx % 2 == 0) else C["straw_hi"]
                elif pattern == "denim":
                    if dy == 0:
                        col = C["denim_hi"]
                    elif dy == h - 1 or dx == 0 or dx == w - 1:
                        col = C["denim_sh"]
                    else:
                        col = C["denim"]
                elif pattern == "pig_soft":
                    if dy == h - 1 or dx == w - 1:
                        col = C["pig_mid"]
                    elif dy == 0 and dx < w - 1:
                        col = C["pig_hi"]
                    else:
                        col = C["pig"]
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
        "straw": (C["straw"], C["straw_sh"], C["straw_hi"]),
        "ribbon": (C["ribbon"], C["ribbon_sh"], C["ribbon_hi"]),
        "shirt": (C["shirt"], C["shirt_sh"], C["shirt_hi"]),
        "denim": (C["denim"], C["denim_sh"], C["denim_hi"]),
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
    for idx, (fname, (fw, fh)) in enumerate(dims.items()):
        if skip_atlas:
            faces[fname] = {"uv": [0, 0, 1, 1], "texture": 0}
            continue
        ux, uy, uw, uh = packer.alloc(fw, fh)
        seed = sum(ord(c) for c in (name + fname))
        if fname == "down":
            packer.paint_clean(ux, uy, uw, uh, sh, sh, base, pattern=pattern if pattern == "straw_brim" else None, seed=seed)
        elif fname == "up":
            packer.paint_clean(ux, uy, uw, uh, hi, base, hi, pattern=pattern, seed=seed)
        else:
            packer.paint_clean(ux, uy, uw, uh, base, sh, hi, pattern=pattern, seed=seed)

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
        # Sombra sutil solo en la fila 0 bajo el ala del sombrero
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["pig_sh"] if dx % 4 != 2 else C["pig_mid"]
            px[ux + dx, uy + 1] = C["pig_hi"] if dx in (2, 3, 6, 7) else C["pig"]
        # Ojos pegados a ambos lados del hocico (filas 3 y 4, columnas 2 y uw-3)
        for dy in (3, 4):
            px[ux + 2, uy + dy] = C["eye"]
            px[ux + uw - 3, uy + dy] = C["eye"]
        # Pómulo sutilmente iluminado debajo de los ojos, sin barba oscura abajo
        px[ux + 1, uy + 5] = C["pig_hi"]
        px[ux + uw - 2, uy + 5] = C["pig_hi"]
    elif fname in ("east", "west", "south"):
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["pig_sh"]


def paint_snout(img, fname, ux, uy, uw, uh):
    if fname == "north" and uw >= 6 and uh >= 3:
        px = img.load()
        # Borde superior iluminado y base sombreada
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["snout_hi"]
            px[ux + dx, uy + uh - 1] = C["snout_sh"]
        # Dos fosas nasales separadas por 2 px rosas en el centro (col 1 y col 4 de 6)
        px[ux + 1, uy + 1] = C["nostril"]
        px[ux + uw - 2, uy + 1] = C["nostril"]


def paint_overalls_front(img, fname, ux, uy, uw, uh):
    if fname == "north" and uw >= 8 and uh >= 4:
        px = img.load()
        # Escote de camisa con sombreado suave
        for dx in range(uw):
            px[ux + dx, uy + 0] = C["shirt_hi"] if 2 < dx < uw - 3 else C["shirt"]
        # Tirantes azules en columnas 2 y uw-3
        px[ux + 2, uy + 0] = C["denim_hi"]
        px[ux + uw - 3, uy + 0] = C["denim_hi"]
        # Botones amarillos con brillo
        px[ux + 2, uy + 1] = C["button_hi"]
        px[ux + uw - 3, uy + 1] = C["button"]
        # Hombros de camisa fila 1
        px[ux + 0, uy + 1] = C["shirt_sh"]
        px[ux + 1, uy + 1] = C["shirt"]
        px[ux + uw - 2, uy + 1] = C["shirt"]
        px[ux + uw - 1, uy + 1] = C["shirt_sh"]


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


def build_cerdo_granjero():
    packer = AtlasPacker()
    elements = []

    # --- PIERNAS GRUESAS CON PANTALÓN DEL MONO HASTA LA RODILLA Y PEZUÑAS ---
    r_leg = [
        add_cube(elements, packer, "pants_r", [-4.3, 2.3, -2.2], [-0.4, 3.8, 2.2], [-2.3, 3.4, 0.0], style="denim", pattern="denim"),
        add_cube(elements, packer, "leg_r", [-4.0, 1.1, -1.9], [-0.6, 2.4, 1.9], [-2.3, 3.4, 0.0], style="pig", pattern="pig_soft"),
        add_cube(elements, packer, "hoof_r", [-4.1, 0.0, -2.1], [-0.5, 1.2, 2.0], [-2.3, 3.4, 0.0], style="hoof"),
    ]
    l_leg = [
        add_cube(elements, packer, "pants_l", [0.4, 2.3, -2.2], [4.3, 3.8, 2.2], [2.3, 3.4, 0.0], style="denim", pattern="denim"),
        add_cube(elements, packer, "leg_l", [0.6, 1.1, -1.9], [4.0, 2.4, 1.9], [2.3, 3.4, 0.0], style="pig", pattern="pig_soft"),
        add_cube(elements, packer, "hoof_l", [0.5, 0.0, -2.1], [4.1, 1.2, 2.0], [2.3, 3.4, 0.0], style="hoof"),
    ]

    # --- TORSO GORDITO Y PETO DE GRANJERO ---
    body = [
        add_cube(elements, packer, "shirt_top", [-4.3, 6.8, -2.8], [4.3, 9.2, 2.8], [0, 6.0, 0], style="shirt"),
        add_cube(elements, packer, "overalls_main", [-4.5, 3.2, -3.0], [4.5, 7.6, 3.0], [0, 6.0, 0], style="denim", painter=paint_overalls_front, pattern="denim"),
        add_cube(elements, packer, "overalls_pocket", [-2.4, 4.0, -3.25], [2.4, 6.0, -2.95], [0, 6.0, 0], style="denim", pattern="denim"),
        add_cube(elements, packer, "strap_back_r", [-3.2, 7.4, 2.6], [-1.6, 9.2, 3.05], [0, 6.0, 0], style="denim", pattern="denim"),
        add_cube(elements, packer, "strap_back_l", [1.6, 7.4, 2.6], [3.2, 9.2, 3.05], [0, 6.0, 0], style="denim", pattern="denim"),
    ]

    # --- BRAZOS GRUESOS CON MANGAS DE CAMISETA ---
    r_arm = [
        add_cube(elements, packer, "sleeve_r", [-7.6, 6.6, -1.7], [-4.3, 9.0, 1.7], [-4.5, 8.4, 0.0], rotation=[0, 0, -14], style="shirt"),
        add_cube(elements, packer, "arm_r", [-7.4, 3.9, -1.55], [-4.4, 6.8, 1.55], [-4.5, 8.4, 0.0], rotation=[0, 0, -14], style="pig", painter=paint_arm_grad, pattern="pig_soft"),
    ]
    l_arm = [
        add_cube(elements, packer, "sleeve_l", [4.3, 6.6, -1.7], [7.6, 9.0, 1.7], [4.5, 8.4, 0.0], rotation=[0, 0, 14], style="shirt"),
        add_cube(elements, packer, "arm_l", [4.4, 3.9, -1.55], [7.4, 6.8, 1.55], [4.5, 8.4, 0.0], rotation=[0, 0, 14], style="pig", painter=paint_arm_grad, pattern="pig_soft"),
    ]

    # --- CABEZA DE CERDO (11px ancho) + HOCICO ANCHO (2 px en medio) + OREJAS ---
    head_base = [
        add_cube(elements, packer, "head_cube", [-5.5, 8.8, -4.2], [5.5, 16.8, 4.2], [0, 9.0, 0], style="pig", painter=paint_pig_face, pattern="pig_soft"),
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
        add_cube(elements, packer, "ear_r_cube", [-7.0, 11.6, -1.3], [-5.3, 15.0, 1.4], [-5.5, 14.8, 0.0], rotation=[0, 0, -28], style="pig", pattern="pig_soft"),
    ]
    ear_l = [
        add_cube(elements, packer, "ear_l_cube", [5.3, 11.6, -1.3], [7.0, 15.0, 1.4], [5.5, 14.8, 0.0], rotation=[0, 0, 28], style="pig", pattern="pig_soft"),
    ]

    # --- SOMBRERO DE PAJA CON BORDE CALADO ---
    hat = [
        add_cube(elements, packer, "hat_brim", [-7.8, 16.1, -6.7], [7.8, 16.8, 6.7], [0, 16.5, 0], style="straw", pattern="straw_brim"),
        add_cube(elements, packer, "hat_ribbon", [-5.7, 16.8, -4.5], [5.7, 18.0, 4.5], [0, 16.5, 0], style="ribbon"),
        add_cube(elements, packer, "hat_crown", [-5.5, 18.0, -4.3], [5.5, 21.4, 4.3], [0, 16.5, 0], style="straw", pattern="straw"),
    ]

    hitbox_id = add_cube(elements, packer, "hitbox", [-6.5, 0.0, -6.5], [6.5, 21.5, 6.5], [0, 0, 0], style="pig", skip_atlas=True)

    ear_r_g = make_group("ear_right", [-5.5, 14.8, 0.0], ear_r)
    ear_l_g = make_group("ear_left", [5.5, 14.8, 0.0], ear_l)
    hat_g = make_group("hat", [0, 16.5, 0], hat)
    head_g = make_group("head", [0, 9.0, 0], head_base + [ear_r_g, ear_l_g, hat_g])
    body_g = make_group("body", [0, 6.0, 0], body)
    r_arm_g = make_group("right_arm", [-4.5, 8.4, 0.0], r_arm)
    l_arm_g = make_group("left_arm", [4.5, 8.4, 0.0], l_arm)
    r_leg_g = make_group("right_leg", [-2.3, 3.4, 0.0], r_leg)
    l_leg_g = make_group("left_leg", [2.3, 3.4, 0.0], l_leg)
    hitbox_g = make_group("hitbox", [0, 0, 0], [hitbox_id])

    outliner = [body_g, head_g, r_arm_g, l_arm_g, r_leg_g, l_leg_g, hitbox_g]

    # Animación 'idle' 4.0s: viendo a los lados (+18° / -18°), respiración, orejas y brazos
    idle_anim = {
        "uuid": uid(),
        "name": "idle",
        "loop": "loop",
        "override": False,
        "length": 4.0,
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
                    kf("position", 1.0, 0, 0.65, 0),
                    kf("position", 2.0, 0, 0, 0),
                    kf("position", 3.0, 0, 0.65, 0),
                    kf("position", 4.0, 0, 0, 0),
                ],
            },
            head_g["uuid"]: {
                "name": "head",
                "type": "bone",
                "keyframes": [
                    kf("position", 0.0, 0, 0, 0),
                    kf("position", 1.0, 0, 0.7, 0),
                    kf("position", 2.0, 0, 0, 0),
                    kf("position", 3.0, 0, 0.7, 0),
                    kf("position", 4.0, 0, 0, 0),
                    kf("rotation", 0.0, 0, 0, 0),
                    kf("rotation", 0.8, -4, 18, 3),
                    kf("rotation", 1.4, -3, 18, 2),
                    kf("rotation", 2.0, 2, 0, 0),
                    kf("rotation", 2.8, -4, -18, -3),
                    kf("rotation", 3.4, -3, -18, -2),
                    kf("rotation", 4.0, 0, 0, 0),
                ],
            },
            ear_r_g["uuid"]: {
                "name": "ear_right",
                "type": "bone",
                "keyframes": [
                    kf("rotation", 0.0, 0, 0, 0),
                    kf("rotation", 0.8, 0, 0, -12),
                    kf("rotation", 2.0, 0, 0, 0),
                    kf("rotation", 2.8, 0, 0, -10),
                    kf("rotation", 4.0, 0, 0, 0),
                ],
            },
            ear_l_g["uuid"]: {
                "name": "ear_left",
                "type": "bone",
                "keyframes": [
                    kf("rotation", 0.0, 0, 0, 0),
                    kf("rotation", 0.8, 0, 0, 10),
                    kf("rotation", 2.0, 0, 0, 0),
                    kf("rotation", 2.8, 0, 0, 12),
                    kf("rotation", 4.0, 0, 0, 0),
                ],
            },
            r_arm_g["uuid"]: {
                "name": "right_arm",
                "type": "bone",
                "keyframes": [
                    kf("rotation", 0.0, -5, 0, 0),
                    kf("rotation", 1.0, 8, 0, -6),
                    kf("rotation", 2.0, -5, 0, 0),
                    kf("rotation", 3.0, 8, 0, -6),
                    kf("rotation", 4.0, -5, 0, 0),
                ],
            },
            l_arm_g["uuid"]: {
                "name": "left_arm",
                "type": "bone",
                "keyframes": [
                    kf("rotation", 0.0, 5, 0, 0),
                    kf("rotation", 1.0, -8, 0, 6),
                    kf("rotation", 2.0, 5, 0, 0),
                    kf("rotation", 3.0, -8, 0, 6),
                    kf("rotation", 4.0, 5, 0, 0),
                ],
            },
        },
    }

    buf = io.BytesIO()
    packer.img.save(buf, format="PNG")
    b64_tex = base64.b64encode(buf.getvalue()).decode("ascii")

    bbmodel = {
        "meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
        "name": "cerdo_granjero",
        "model_identifier": "cerdo_granjero",
        "visible_box": [1.6, 2.1, 0.0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "resolution": {"width": ATLAS_W, "height": ATLAS_H},
        "elements": elements,
        "outliner": outliner,
        "textures": [
            {
                "path": "cerdo_granjero.png",
                "name": "cerdo_granjero.png",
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
    png_path = os.path.join(out_dir, "cerdo_granjero.png")
    bb_path = os.path.join(out_dir, "cerdo_granjero.bbmodel")

    packer.img.save(png_path, format="PNG")
    with open(bb_path, "w", encoding="utf-8") as f:
        json.dump(bbmodel, f, indent=2)

    print(f"Generado v4: {bb_path} (atlas y={packer.y + packer.row_h}/{ATLAS_H}, cubos={len(elements)})")


if __name__ == "__main__":
    build_cerdo_granjero()

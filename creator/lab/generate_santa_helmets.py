import copy
import json
import os
import shutil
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

OUT_ROOT = os.path.join("creator", "output", "christmas_set", "assets", "christmas_set")
TEX_ITEM_DIR = os.path.join(OUT_ROOT, "textures", "item")
MODELS_ITEM_DIR = os.path.join(OUT_ROOT, "models", "item")

TIERS = [
    "tejida",
    "reforzada",
    "guarnecida",
    "guardia_del_norte",
    "estrella_del_norte",
]


def ensure_dirs() -> None:
    os.makedirs(TEX_ITEM_DIR, exist_ok=True)
    for tier in TIERS:
        os.makedirs(os.path.join(TEX_ITEM_DIR, tier), exist_ok=True)
        os.makedirs(os.path.join(MODELS_ITEM_DIR, tier), exist_ok=True)


def build_gold_trim_texture() -> None:
    """Textura 16x16 de oro limpio sin bordes oscuros/negros, acorde al estilo suave del resto del set."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()

    GOLD_HI = (255, 245, 165, 255)
    GOLD_MID = (246, 200, 62, 255)
    GOLD_SOFT = (224, 168, 38, 255)

    GEM_HI = (215, 252, 255, 255)
    GEM_MID = (70, 205, 255, 255)
    GEM_SOFT = (42, 160, 230, 255)

    # Cuadrante 0..8 x 0..8: Oro luminoso limpio (sin borde oscuro)
    for y in range(8):
        for x in range(8):
            if y <= 2 or x <= 1:
                px[x, y] = GOLD_HI
            elif y >= 6:
                px[x, y] = GOLD_SOFT
            else:
                px[x, y] = GOLD_MID

    # Cuadrante 8..16 x 0..8: Oro medio cálido uniforme (sin contorno negro)
    for y in range(8):
        for x in range(8, 16):
            px[x, y] = GOLD_MID if y < 5 else GOLD_SOFT

    # Cuadrante 0..8 x 8..16: Franja ornamental dorada limpia (sin filete oscuro)
    for y in range(8, 16):
        for x in range(8):
            if y in (9, 10, 13, 14):
                px[x, y] = GOLD_HI
            else:
                px[x, y] = GOLD_MID

    # Cuadrante 8..16 x 8..16: Gema Azul Hielo limpia (borde dorado claro, sin oscuro)
    for y in range(8, 16):
        for x in range(8, 16):
            if x in (8, 15) or y in (8, 15):
                px[x, y] = GOLD_MID
            elif x <= 10 and y <= 10:
                px[x, y] = GEM_HI
            elif x >= 13 or y >= 13:
                px[x, y] = GEM_SOFT
            else:
                px[x, y] = GEM_MID

    img.save(os.path.join(TEX_ITEM_DIR, "gold_trim.png"))


def build_star_glow_texture() -> None:
    """Textura animada 16x64 (4 frames de 16x16) con brillo estelar pulsante para la Estrella del Norte."""
    img = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
    px = img.load()

    frames = [
        # Frame 0: Oro cálido
        ((255, 224, 95, 255), (242, 178, 30, 255), (186, 120, 14, 255)),
        # Frame 1: Oro brillante
        ((255, 246, 170, 255), (255, 212, 68, 255), (218, 152, 24, 255)),
        # Frame 2: Destello estelar blanco-dorado
        ((255, 255, 255, 255), (255, 246, 175, 255), (245, 198, 56, 255)),
        # Frame 3: Transición suave
        ((255, 244, 160, 255), (252, 206, 60, 255), (208, 142, 20, 255)),
    ]

    for f_idx, (hi, mid, sh) in enumerate(frames):
        y0 = f_idx * 16
        for y in range(16):
            for x in range(16):
                dist = abs(x - 7.5) + abs(y - 7.5)
                if dist <= 3.5:
                    px[x, y0 + y] = hi
                elif dist <= 7.5:
                    px[x, y0 + y] = mid
                else:
                    px[x, y0 + y] = sh

    star_dir = os.path.join(TEX_ITEM_DIR, "estrella_del_norte")
    img.save(os.path.join(star_dir, "star_glow.png"))
    with open(os.path.join(star_dir, "star_glow.png.mcmeta"), "w", encoding="utf-8") as f:
        json.dump(
            {
                "animation": {
                    "frametime": 4,
                    "interpolate": True,
                    "frames": [0, 1, 2, 3],
                }
            },
            f,
            indent=2,
        )


def make_box(frm, to, uv=(0, 0, 8, 8), tex="#2", rot=None):
    faces = {}
    for face in ("north", "east", "south", "west", "up", "down"):
        faces[face] = {"uv": list(uv), "texture": tex}
    box = {"from": frm, "to": to, "faces": faces}
    if rot:
        box["rotation"] = rot
    return box


def build_models() -> None:
    shutil.copy2(BASE_SANTA_PNG, os.path.join(TEX_ITEM_DIR, "santahead.png"))
    with open(BASE_SANTA_JSON, "r", encoding="utf-8") as f:
        base_model = json.load(f)

    # Tier 1: Tejida -> Gorro + barba Santa + broche dorado sutil delante de la nube suavizada
    t1_extra = [
        make_box([7.45, 8.25, 4.88], [8.55, 9.25, 5.02], uv=(0, 0, 8, 8), tex="#2"),
    ]

    # Tier 2: Reforzada -> Broche frontal + línea dorada más gruesa verticalmente en base del cuello (y=9.40..10.05)
    t2_extra = [
        make_box([7.30, 8.20, 4.86], [8.70, 9.30, 5.02], uv=(0, 0, 8, 8), tex="#2"),
        make_box([5.33, 9.40, 5.33], [10.67, 10.05, 10.67], uv=(0, 8, 8, 16), tex="#2"),
    ]

    # Tier 3: Guarnecida -> Línea en cuello + emblema frontal integrado
    t3_extra = copy.deepcopy(t2_extra) + [
        make_box([7.45, 9.75, 5.25], [8.55, 10.30, 5.42], uv=(0, 0, 8, 8), tex="#2"),
    ]

    # Tier 4: Guardia del Norte -> Acentos bajos pegados sobre la banda + gema turquesa limpia frontal
    t4_extra = copy.deepcopy(t3_extra) + [
        make_box([5.31, 10.05, 7.50], [5.40, 10.35, 8.50], uv=(0, 0, 8, 8), tex="#2"),
        make_box([10.60, 10.05, 7.50], [10.69, 10.35, 8.50], uv=(0, 0, 8, 8), tex="#2"),
        make_box([7.50, 10.05, 10.60], [8.50, 10.35, 10.69], uv=(0, 0, 8, 8), tex="#2"),
        # Gema turquesa limpia incrustada al ras en el broche frontal
        make_box([7.65, 8.45, 4.83], [8.35, 9.05, 4.92], uv=(8, 8, 16, 16), tex="#2"),
    ]

    # Tier 5: Estrella del Norte -> Estrella compacta integrada al frente del cuello rojo
    t5_extra = copy.deepcopy(t4_extra) + [
        make_box([7.60, 9.85, 5.20], [8.40, 10.65, 5.38], uv=(0, 0, 16, 16), tex="#3"),
        make_box([7.82, 9.50, 5.22], [8.18, 11.15, 5.36], uv=(0, 0, 16, 16), tex="#3"),
        make_box([7.15, 10.08, 5.22], [8.85, 10.42, 5.36], uv=(0, 0, 16, 16), tex="#3"),
    ]

    tier_extras = {
        "tejida": t1_extra,
        "reforzada": t2_extra,
        "guarnecida": t3_extra,
        "guardia_del_norte": t4_extra,
        "estrella_del_norte": t5_extra,
    }

    for tier in TIERS:
        model = copy.deepcopy(base_model)

        # Reemplazar los elementos cuadrados del gorro (1=copa, 7=cola, 8=pompón) por silueta cónica escalonada suave
        red_faces = {
            "north": {"uv": [5, 4, 7, 5], "texture": "#1"},
            "east": {"uv": [5, 5, 7, 6], "texture": "#1"},
            "south": {"uv": [0, 6, 2, 7], "texture": "#1"},
            "west": {"uv": [5, 6, 7, 7], "texture": "#1"},
            "up": {"uv": [5, 2, 3, 0], "texture": "#1"},
            "down": {"uv": [5, 2, 3, 4], "texture": "#1"},
        }
        pom_faces = copy.deepcopy(model["elements"][8]["faces"])

        band_faces = copy.deepcopy(model["elements"][0]["faces"])

        # Lóbulos esponjosos tipo nube suavizados (sobresalen 0.10 en lugar de 0.18)
        cloud_lobes = [
            # Frente (izquierda y derecha del broche central)
            {"from": [5.25, 8.15, 4.90], "to": [7.00, 9.28, 5.10], "faces": copy.deepcopy(band_faces)},
            {"from": [9.00, 8.15, 4.90], "to": [10.75, 9.28, 5.10], "faces": copy.deepcopy(band_faces)},
            # Laterales (ondulación suave)
            {"from": [4.90, 8.18, 5.40], "to": [5.10, 9.28, 7.40], "faces": copy.deepcopy(band_faces)},
            {"from": [4.91, 8.10, 8.20], "to": [5.10, 9.20, 10.50], "faces": copy.deepcopy(band_faces)},
            {"from": [10.90, 8.18, 5.40], "to": [11.10, 9.28, 7.40], "faces": copy.deepcopy(band_faces)},
            {"from": [10.90, 8.10, 8.20], "to": [11.09, 9.20, 10.50], "faces": copy.deepcopy(band_faces)},
            # Parte trasera
            {"from": [5.35, 8.15, 10.90], "to": [7.70, 9.28, 11.10], "faces": copy.deepcopy(band_faces)},
            {"from": [8.30, 8.18, 10.90], "to": [10.65, 9.24, 11.09], "faces": copy.deepcopy(band_faces)},
        ]

        # Conservar banda blanca (0) + nubes y barba completa (2..6)
        clean_elements = [
            model["elements"][0],
            *cloud_lobes,
            # Copa nivel 1 (base ancha cónica, ángulo 0 válido)
            {"from": [5.35, 9.40, 5.35], "to": [10.65, 10.55, 10.65], "faces": copy.deepcopy(red_faces)},
            # Copa nivel 2 (cono medio inclinado 22.5° válido)
            {"from": [5.95, 10.30, 6.05], "to": [10.05, 11.40, 10.15], "rotation": {"angle": 22.5, "axis": "x", "origin": [8.0, 10.4, 8.0]}, "faces": copy.deepcopy(red_faces)},
            # Copa nivel 3 (punta curvada hacia atrás 22.5° válido)
            {"from": [6.65, 11.05, 7.15], "to": [9.35, 12.05, 10.25], "rotation": {"angle": 22.5, "axis": "x", "origin": [8.0, 11.1, 8.5]}, "faces": copy.deepcopy(red_faces)},
            # Barba (elementos 2..6 originales)
            model["elements"][2],
            model["elements"][3],
            model["elements"][4],
            model["elements"][5],
            model["elements"][6],
            # Cola caída fluida hacia atrás (sale directo de Nivel 3 sin hueco, inclinada +22.5° hacia abajo)
            {"from": [7.15, 10.85, 9.55], "to": [8.85, 12.05, 12.55], "rotation": {"angle": 22.5, "axis": "x", "origin": [8.0, 11.45, 9.8]}, "faces": copy.deepcopy(red_faces)},
            # Pompón limpio (2 cajas suaves sin exceso de aristas)
            {"from": [7.20, 10.75, 12.25], "to": [8.80, 12.15, 13.65], "rotation": {"angle": 22.5, "axis": "x", "origin": [8.0, 11.45, 9.8]}, "faces": copy.deepcopy(pom_faces)},
            {"from": [7.35, 10.65, 12.35], "to": [8.65, 12.25, 13.55], "rotation": {"angle": 22.5, "axis": "x", "origin": [8.0, 11.45, 9.8]}, "faces": copy.deepcopy(pom_faces)},
        ]
        model["elements"] = clean_elements

        model["textures"] = {
            "1": "christmas_set:item/santahead",
            "2": "christmas_set:item/gold_trim",
        }
        if tier == "estrella_del_norte":
            model["textures"]["3"] = "christmas_set:item/estrella_del_norte/star_glow"

        base_count = len(model["elements"])
        extra = tier_extras[tier]
        model["elements"].extend(extra)

        # Actualizar lista de hijos del grupo para Blockbench / limpieza
        all_indices = list(range(base_count + len(extra)))
        model["groups"] = [{"name": f"santa_{tier}", "origin": [0, 0, 0], "color": 0, "children": all_indices}]

        out_path = os.path.join(MODELS_ITEM_DIR, tier, "helmet.json")
        with open(out_path, "w", encoding="utf-8") as f:
            json.dump(model, f, separators=(",", ":"))


if __name__ == "__main__":
    ensure_dirs()
    build_gold_trim_texture()
    build_star_glow_texture()
    build_models()
    print("Generated 5 progressive Santa beard helmets in:", MODELS_ITEM_DIR)

"""
Generador de Grupo 3D v2 (Sin Z-fighting, degradado suave 32x32 y animacion .mcmeta para Mitica y Divina)
para las 5 cajas de ThunderMC (Super, Rara, Epica, Mitica, Divina) en ItemsAdder 4.0.18 (Paper 1.21.11).
"""

import json
import math
from pathlib import Path
from typing import Any, Dict, List, Tuple
from PIL import Image
import yaml

RGBA = Tuple[int, int, int, int]


def hex_rgba(h: str) -> RGBA:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def lerp_rgba(c1: RGBA, c2: RGBA, t: float) -> RGBA:
    t = max(0.0, min(1.0, t))
    return (
        int(c1[0] + (c2[0] - c1[0]) * t),
        int(c1[1] + (c2[1] - c1[1]) * t),
        int(c1[2] + (c2[2] - c1[2]) * t),
        255,
    )


DISPLAY_BLOCK: Dict[str, Any] = {
    "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_lefthand": {"rotation": [0, -90, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, 75, -10], "translation": [1.5, 3.2, 1.0], "scale": [0.6, 0.6, 0.6]},
    "firstperson_lefthand": {"rotation": [0, -75, 10], "translation": [1.5, 3.2, 1.0], "scale": [0.6, 0.6, 0.6]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
    "gui": {"rotation": [20, -35, 0], "translation": [0, 0.5, 0], "scale": [0.88, 0.88, 0.88]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 14, 0], "scale": [1, 1, 1]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.85, 0.85, 0.85]},
}

# Textura 32x32 dividida en cuadrantes de 8x8 (en espacio UV 0..16 de Minecraft: cada bloque es 4x4 unidades UV).
# Usamos margen interno de 0.5 UV para evitar bleeding entre cuadrantes.
UV_SLOTS = {
    "base": [0.5, 0.5, 3.5, 3.5],
    "highlight": [4.5, 0.5, 7.5, 3.5],
    "shadow": [8.5, 0.5, 11.5, 3.5],
    "outline": [12.5, 0.5, 15.5, 3.5],
    "gem_bright": [0.5, 4.5, 3.5, 7.5],
    "gem_dark": [4.5, 4.5, 7.5, 7.5],
    "accent_bright": [8.5, 4.5, 11.5, 7.5],
    "accent_dark": [12.5, 4.5, 15.5, 7.5],
}


def render_smooth_frame(colors: Dict[str, str], pulse: float = 0.0) -> Image.Image:
    """
    Genera un frame 32x32 con degradados suaves (8x8 px por cuadrante) y bajo contraste de ruido.
    `pulse` (0..1) ilumina sutilmente gemas y acentos para animaciones.
    """
    frame = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    white = hex_rgba("#FFFFFF")

    base_c = hex_rgba(colors["base"])
    hi_c = hex_rgba(colors["highlight"])
    sh_c = hex_rgba(colors["shadow"])
    out_c = hex_rgba(colors["outline"])
    gb_c = lerp_rgba(hex_rgba(colors["gem_bright"]), white, pulse * 0.45)
    gd_c = lerp_rgba(hex_rgba(colors["gem_dark"]), gb_c, pulse * 0.35)
    ab_c = lerp_rgba(hex_rgba(colors["accent_bright"]), white, pulse * 0.35)
    ad_c = lerp_rgba(hex_rgba(colors["accent_dark"]), ab_c, pulse * 0.25)

    # Gradientes suaves de 2 tonos cercanos (sin saltos bruscos)
    quads = [
        (0, 0, lerp_rgba(hi_c, base_c, 0.35), lerp_rgba(base_c, sh_c, 0.25)),
        (8, 0, lerp_rgba(hi_c, white, 0.15), base_c),
        (16, 0, base_c, sh_c),
        (24, 0, lerp_rgba(sh_c, out_c, 0.4), out_c),
        (0, 8, lerp_rgba(gb_c, white, 0.2), gd_c),
        (8, 8, gb_c, lerp_rgba(gd_c, out_c, 0.25)),
        (16, 8, lerp_rgba(ab_c, white, 0.15), ad_c),
        (24, 8, ab_c, lerp_rgba(ad_c, out_c, 0.25)),
    ]

    for ox, oy, c1, c2 in quads:
        for y in range(8):
            for x in range(8):
                t = (x * 0.4 + y * 0.6) / 7.0
                frame.putpixel((ox + x, oy + y), lerp_rgba(c1, c2, t))
    return frame


def make_texture(colors: Dict[str, str], out_path: Path, animated: bool = False) -> None:
    if not animated:
        render_smooth_frame(colors, 0.0).save(out_path)
        return

    frames = 8
    sheet = Image.new("RGBA", (32, 32 * frames), (0, 0, 0, 0))
    for i in range(frames):
        pulse = 0.5 - 0.5 * math.cos((i / frames) * math.pi * 2.0)
        fr = render_smooth_frame(colors, pulse=pulse)
        sheet.paste(fr, (0, i * 32))
    sheet.save(out_path)

    mcmeta = {
        "animation": {
            "frametime": 3,
            "interpolate": True,
        }
    }
    mcmeta_path = Path(str(out_path) + ".mcmeta")
    mcmeta_path.write_text(json.dumps(mcmeta, indent=2), encoding="utf-8")


def make_box(
    frm: List[float],
    to: List[float],
    top: str = "highlight",
    front: str = "base",
    side: str = "shadow",
    bottom: str = "outline",
    rotation: Dict[str, Any] | None = None,
) -> Dict[str, Any]:
    el: Dict[str, Any] = {
        "from": frm,
        "to": to,
        "faces": {
            "north": {"uv": UV_SLOTS[front], "texture": "#0"},
            "south": {"uv": UV_SLOTS[front], "texture": "#0"},
            "east": {"uv": UV_SLOTS[side], "texture": "#0"},
            "west": {"uv": UV_SLOTS[side], "texture": "#0"},
            "up": {"uv": UV_SLOTS[top], "texture": "#0"},
            "down": {"uv": UV_SLOTS[bottom], "texture": "#0"},
        },
    }
    if rotation:
        el["rotation"] = rotation
    return el


def base_shaft_and_teeth(
    shaft_mat: Tuple[str, str, str, str] = ("highlight", "base", "shadow", "outline"),
    tooth_mat: Tuple[str, str, str, str] = ("highlight", "base", "shadow", "outline"),
    collar_mat: Tuple[str, str, str, str] | None = None,
) -> List[Dict[str, Any]]:
    t, f, s, b = shaft_mat
    tt, tf, ts, tb = tooth_mat
    els = [
        # Tallo vertical (z: 7.0 .. 9.0, y: 1.0 .. 8.75)
        make_box([7.0, 1.0, 7.0], [9.0, 8.75, 9.0], top=t, front=f, side=s, bottom=b),
        # Dientes desplazados ligeramente en Z (7.2 .. 8.8) y pegados en X=9.0 sin solape
        make_box([9.0, 1.5, 7.2], [11.5, 3.0, 8.8], top=tt, front=tf, side=ts, bottom=tb),
        make_box([9.0, 4.0, 7.2], [11.5, 5.5, 8.8], top=tt, front=tf, side=ts, bottom=tb),
    ]
    if collar_mat:
        ct, cf, cs, cb = collar_mat
        # Collarin en y: 7.75 .. 9.0 con mayor grosor Z (6.4 .. 9.6) para cero Z-fighting con el tallo
        els.append(make_box([6.25, 7.75, 6.4], [9.75, 9.0, 9.6], top=ct, front=cf, side=cs, bottom=cb))
    return els


def build_models() -> Dict[str, Tuple[Dict[str, str], List[Dict[str, Any]], bool]]:
    models: Dict[str, Tuple[Dict[str, str], List[Dict[str, Any]], bool]] = {}

    # 1. SUPER 3D (Sin caras coplanares: barras horizontales Z=6.6..9.4, columnas Z=6.8..9.2)
    models["key_super_3d"] = (
        {
            "base": "#3DD662",
            "highlight": "#98F5AC",
            "shadow": "#18753E",
            "outline": "#0B3B1E",
            "gem_bright": "#98F5AC",
            "gem_dark": "#22A856",
            "accent_bright": "#98F5AC",
            "accent_dark": "#18753E",
        },
        base_shaft_and_teeth()
        + [
            make_box([5.0, 13.5, 6.6], [11.0, 15.0, 9.4], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([5.0, 8.75, 6.6], [11.0, 10.25, 9.4], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([4.75, 10.25, 6.85], [6.5, 13.5, 9.15], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([9.5, 10.25, 6.85], [11.25, 13.5, 9.15], top="highlight", front="base", side="shadow", bottom="outline"),
        ],
        False,
    )

    # 2. RARA 3D (Diamante Z=6.7..9.3, nucleo sobresaliente Z=6.1..9.9)
    models["key_rara_3d"] = (
        {
            "base": "#2EB8FF",
            "highlight": "#9CEBFF",
            "shadow": "#125B9E",
            "outline": "#0A2A52",
            "gem_bright": "#E8FCFF",
            "gem_dark": "#62ECFF",
            "accent_bright": "#9CEBFF",
            "accent_dark": "#1987D1",
        },
        base_shaft_and_teeth(collar_mat=("highlight", "base", "shadow", "outline"))
        + [
            make_box(
                [5.5, 9.5, 6.7],
                [10.5, 14.5, 9.3],
                top="highlight",
                front="base",
                side="shadow",
                bottom="outline",
                rotation={"angle": 45, "axis": "z", "origin": [8.0, 12.0, 8.0]},
            ),
            make_box(
                [6.75, 10.75, 6.1],
                [9.25, 13.25, 9.9],
                top="gem_bright",
                front="gem_bright",
                side="gem_dark",
                bottom="gem_dark",
                rotation={"angle": 45, "axis": "z", "origin": [8.0, 12.0, 8.0]},
            ),
        ],
        False,
    )

    # 3. EPICA 3D (Calavera morada sin cuernos - capas Z/Y separadas sin solape coplanar)
    models["key_epica_3d"] = (
        {
            "base": "#9B4DFF",
            "highlight": "#D9AEFF",
            "shadow": "#591D8A",
            "outline": "#2A0C45",
            "gem_bright": "#FF75FF",
            "gem_dark": "#B81DD1",
            "accent_bright": "#D9AEFF",
            "accent_dark": "#591D8A",
        },
        base_shaft_and_teeth(collar_mat=("gem_bright", "base", "shadow", "outline"))
        + [
            # Boveda craneal (y: 11.25..14.5, z: 6.3..9.7)
            make_box([4.75, 11.25, 6.3], [11.25, 14.5, 9.7], top="highlight", front="base", side="shadow", bottom="outline"),
            # Coronilla superior (y: 14.5..15.25 pegada arriba, z: 6.7..9.3)
            make_box([5.5, 14.5, 6.7], [10.5, 15.25, 9.3], top="highlight", front="highlight", side="base", bottom="shadow"),
            # Mandibula (y: 9.0..11.25 pegada abajo, z: 6.6..9.4)
            make_box([5.75, 9.0, 6.6], [10.25, 11.25, 9.4], top="base", front="base", side="shadow", bottom="outline"),
            # Cuencas oscuras sobresaliendo en Z (z: 6.0..10.0)
            make_box([5.5, 11.6, 6.0], [7.25, 13.1, 10.0], top="outline", front="outline", side="outline", bottom="outline"),
            make_box([8.75, 11.6, 6.0], [10.5, 13.1, 10.0], top="outline", front="outline", side="outline", bottom="outline"),
            # Pupilas magenta sobresaliendo un poco mas (z: 5.85..10.15)
            make_box([6.0, 12.0, 5.85], [6.75, 12.75, 10.15], top="gem_bright", front="gem_bright", side="gem_dark", bottom="gem_dark"),
            make_box([9.25, 12.0, 5.85], [10.0, 12.75, 10.15], top="gem_bright", front="gem_bright", side="gem_dark", bottom="gem_dark"),
            # Nariz (z: 6.1..9.9)
            make_box([7.5, 10.25, 6.1], [8.5, 11.15, 9.9], top="outline", front="outline", side="outline", bottom="outline"),
        ],
        False,
    )

    # 4. MITICA 3D (Calavera rubi + oro con cuernos curvos + ANIMACION)
    models["key_mitica_3d"] = (
        {
            "base": "#E3263E",
            "highlight": "#FF8F9B",
            "shadow": "#8F1126",
            "outline": "#420715",
            "gem_bright": "#FFF2B2",
            "gem_dark": "#FFCC29",
            "accent_bright": "#FFCC29",
            "accent_dark": "#C7720E",
        },
        base_shaft_and_teeth(
            tooth_mat=("gem_bright", "accent_bright", "accent_dark", "outline"),
            collar_mat=("gem_bright", "accent_bright", "accent_dark", "outline"),
        )
        + [
            # Craneo rubi (y: 11.25..14.4, z: 6.3..9.7)
            make_box([4.75, 11.25, 6.3], [11.25, 14.4, 9.7], top="highlight", front="base", side="shadow", bottom="outline"),
            # Coronilla (y: 14.4..15.1, z: 6.7..9.3)
            make_box([5.5, 14.4, 6.7], [10.5, 15.1, 9.3], top="highlight", front="highlight", side="base", bottom="shadow"),
            # Mandibula dorada (y: 9.0..11.25, z: 6.6..9.4)
            make_box([5.75, 9.0, 6.6], [10.25, 11.25, 9.4], top="gem_bright", front="accent_bright", side="accent_dark", bottom="outline"),
            # Cuencas oscuras (z: 6.0..10.0)
            make_box([5.5, 11.6, 6.0], [7.25, 13.1, 10.0], top="outline", front="outline", side="outline", bottom="outline"),
            make_box([8.75, 11.6, 6.0], [10.5, 13.1, 10.0], top="outline", front="outline", side="outline", bottom="outline"),
            # Pupilas doradas animadas (z: 5.85..10.15)
            make_box([6.0, 12.0, 5.85], [6.75, 12.75, 10.15], top="gem_bright", front="gem_bright", side="gem_dark", bottom="outline"),
            make_box([9.25, 12.0, 5.85], [10.0, 12.75, 10.15], top="gem_bright", front="gem_bright", side="gem_dark", bottom="outline"),
            # Nariz (z: 6.1..9.9)
            make_box([7.5, 10.25, 6.1], [8.5, 11.15, 9.9], top="outline", front="outline", side="outline", bottom="outline"),
            # Cuernos laterales en Z separado (7.1..8.9 y 7.3..8.7)
            make_box(
                [2.75, 12.25, 7.1],
                [4.75, 13.9, 8.9],
                top="gem_bright",
                front="accent_bright",
                side="accent_dark",
                bottom="outline",
                rotation={"angle": 22.5, "axis": "z", "origin": [4.75, 13.0, 8.0]},
            ),
            make_box(
                [1.85, 13.5, 7.3],
                [3.4, 15.9, 8.7],
                top="gem_bright",
                front="gem_bright",
                side="accent_bright",
                bottom="accent_dark",
                rotation={"angle": -22.5, "axis": "z", "origin": [2.75, 13.5, 8.0]},
            ),
            make_box(
                [11.25, 12.25, 7.1],
                [13.25, 13.9, 8.9],
                top="gem_bright",
                front="accent_bright",
                side="accent_dark",
                bottom="outline",
                rotation={"angle": -22.5, "axis": "z", "origin": [11.25, 13.0, 8.0]},
            ),
            make_box(
                [12.6, 13.5, 7.3],
                [14.15, 15.9, 8.7],
                top="gem_bright",
                front="gem_bright",
                side="accent_bright",
                bottom="accent_dark",
                rotation={"angle": 22.5, "axis": "z", "origin": [13.25, 13.5, 8.0]},
            ),
        ],
        True,
    )

    # 5. DIVINA 3D (Oro Solar + Alas blancas + Gema celeste + ANIMACION)
    models["key_divina_3d"] = (
        {
            "base": "#FFB81C",
            "highlight": "#FFEE66",
            "shadow": "#B85B06",
            "outline": "#592A04",
            "gem_bright": "#80F5FF",
            "gem_dark": "#24A8E0",
            "accent_bright": "#FFFFFF",
            "accent_dark": "#FFE680",
        },
        base_shaft_and_teeth(
            tooth_mat=("accent_bright", "highlight", "base", "shadow"),
            collar_mat=("accent_bright", "base", "shadow", "outline"),
        )
        + [
            # Cuerpo dorado (z: 6.5..9.5)
            make_box([5.5, 9.0, 6.5], [10.5, 13.75, 9.5], top="highlight", front="base", side="shadow", bottom="outline"),
            # Corona superior pegada en y=13.75 (z: 6.9..9.1)
            make_box([6.75, 13.75, 6.9], [9.25, 15.5, 9.1], top="accent_bright", front="highlight", side="base", bottom="shadow"),
            # Gema celeste animada sobresaliente (z: 5.9..10.1)
            make_box([6.75, 10.5, 5.9], [9.25, 12.75, 10.1], top="gem_bright", front="gem_bright", side="gem_dark", bottom="gem_dark"),
            # Alas blancas en Z separado (7.15..8.85) para cero Z-fighting
            make_box(
                [1.75, 11.0, 7.15],
                [5.45, 14.0, 8.85],
                top="accent_bright",
                front="accent_bright",
                side="highlight",
                bottom="base",
                rotation={"angle": 22.5, "axis": "z", "origin": [5.45, 11.5, 8.0]},
            ),
            make_box(
                [10.55, 11.0, 7.15],
                [14.25, 14.0, 8.85],
                top="accent_bright",
                front="accent_bright",
                side="highlight",
                bottom="base",
                rotation={"angle": -22.5, "axis": "z", "origin": [10.55, 11.5, 8.0]},
            ),
        ],
        True,
    )

    return models


def main() -> None:
    out_dir = Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\textures\keys\grupo_3d")
    models_dir = out_dir / "models" / "item"
    tex_dir = out_dir / "textures" / "item"
    models_dir.mkdir(parents=True, exist_ok=True)
    tex_dir.mkdir(parents=True, exist_ok=True)

    models = build_models()
    ia_items: Dict[str, Any] = {}
    display_names = {
        "key_super_3d": "&#45E068&lLlave Super 3D",
        "key_rara_3d": "&#2EB8FF&lLlave Rara 3D",
        "key_epica_3d": "&#9B4DFF&lLlave Epica 3D",
        "key_mitica_3d": "&#E8273E&lLlave Mitica 3D",
        "key_divina_3d": "&#FFB81C&lLlave Divina 3D",
    }

    for name, (colors, elements, animated) in models.items():
        tex_path = tex_dir / f"{name}.png"
        make_texture(colors, tex_path, animated=animated)

        model_json = {
            "credit": "ThunderStudios",
            "texture_size": [32, 32],
            "textures": {
                "0": f"thunder_keys:item/{name}",
                "particle": f"thunder_keys:item/{name}",
            },
            "elements": elements,
            "display": DISPLAY_BLOCK,
        }
        (models_dir / f"{name}.json").write_text(json.dumps(model_json, indent=2), encoding="utf-8")

        rarity = name.split("_")[1]
        ia_items[name] = {
            "display_name": display_names[name],
            "permission": f"thunder.keys.{rarity}",
            "resource": {
                "material": "PAPER",
                "generate": False,
                "model_path": f"item/{name}",
            },
        }
        print(f"Generated 3D v2 ({'animated' if animated else 'static'}): {name}")

    ia_doc = {"info": {"namespace": "thunder_keys"}, "items": ia_items}
    (out_dir / "keys_3d_itemsadder.yml").write_text(
        yaml.safe_dump(ia_doc, sort_keys=False, allow_unicode=True), encoding="utf-8"
    )


if __name__ == "__main__":
    main()

"""
Generador de Grupos de Texturas para los 5 modelos 3D (Super, Rara, Epica, Mitica, Divina).
Grupo 1: Estilo Metalico Pulido / Cristal Biselado (16x16 limpio, sin .mcmeta).
"""

import argparse
import json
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


def make_beveled_metallic_texture(colors: Dict[str, str], out_path: Path) -> None:
    """Grupo 1: Acabado metalico pulido / cristal biselado (16x16 limpio)."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    white = hex_rgba("#FFFFFF")

    base_c = hex_rgba(colors["base"])
    hi_c = hex_rgba(colors["highlight"])
    sh_c = hex_rgba(colors["shadow"])
    out_c = hex_rgba(colors["outline"])
    gb_c = hex_rgba(colors["gem_bright"])
    gd_c = hex_rgba(colors["gem_dark"])
    ab_c = hex_rgba(colors["accent_bright"])
    ad_c = hex_rgba(colors["accent_dark"])

    quads = [
        ("base", 0, 0, hi_c, base_c, sh_c),
        ("highlight", 4, 0, lerp_rgba(hi_c, white, 0.4), hi_c, base_c),
        ("shadow", 8, 0, base_c, sh_c, out_c),
        ("outline", 12, 0, sh_c, out_c, out_c),
        ("gem_bright", 0, 4, lerp_rgba(gb_c, white, 0.5), gb_c, gd_c),
        ("gem_dark", 4, 4, gb_c, gd_c, out_c),
        ("accent_bright", 8, 4, lerp_rgba(ab_c, white, 0.35), ab_c, ad_c),
        ("accent_dark", 12, 4, ab_c, ad_c, out_c),
    ]

    for _, ox, oy, c_hi, c_mid, c_sh in quads:
        for y in range(4):
            for x in range(4):
                if x == 0 or y == 0:
                    col = lerp_rgba(c_hi, c_mid, 0.35)
                elif x == 3 or y == 3:
                    col = lerp_rgba(c_mid, c_sh, 0.65)
                else:
                    col = c_mid
                img.putpixel((ox + x, oy + y), col)
    img.save(out_path)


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
        make_box([7.0, 1.0, 7.0], [9.0, 8.75, 9.0], top=t, front=f, side=s, bottom=b),
        make_box([9.0, 1.5, 7.2], [11.5, 3.0, 8.8], top=tt, front=tf, side=ts, bottom=tb),
        make_box([9.0, 4.0, 7.2], [11.5, 5.5, 8.8], top=tt, front=tf, side=ts, bottom=tb),
    ]
    if collar_mat:
        ct, cf, cs, cb = collar_mat
        els.append(make_box([6.25, 7.75, 6.4], [9.75, 9.0, 9.6], top=ct, front=cf, side=cs, bottom=cb))
    return els


def build_models() -> Dict[str, Tuple[Dict[str, str], List[Dict[str, Any]]]]:
    models: Dict[str, Tuple[Dict[str, str], List[Dict[str, Any]]]] = {}

    models["key_super_3d"] = (
        {
            "base": "#2ECC71",
            "highlight": "#82F0B0",
            "shadow": "#167A43",
            "outline": "#0A3D20",
            "gem_bright": "#82F0B0",
            "gem_dark": "#22A856",
            "accent_bright": "#82F0B0",
            "accent_dark": "#167A43",
        },
        base_shaft_and_teeth()
        + [
            make_box([5.0, 13.5, 6.6], [11.0, 15.0, 9.4], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([5.0, 8.75, 6.6], [11.0, 10.25, 9.4], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([4.75, 10.25, 6.85], [6.5, 13.5, 9.15], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([9.5, 10.25, 6.85], [11.25, 13.5, 9.15], top="highlight", front="base", side="shadow", bottom="outline"),
        ],
    )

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
    )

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
            make_box([4.75, 11.25, 6.3], [11.25, 14.5, 9.7], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([5.5, 14.5, 6.7], [10.5, 15.25, 9.3], top="highlight", front="highlight", side="base", bottom="shadow"),
            make_box([5.75, 9.0, 6.6], [10.25, 11.25, 9.4], top="base", front="base", side="shadow", bottom="outline"),
            make_box([5.5, 11.6, 6.0], [7.25, 13.1, 10.0], top="outline", front="outline", side="outline", bottom="outline"),
            make_box([8.75, 11.6, 6.0], [10.5, 13.1, 10.0], top="outline", front="outline", side="outline", bottom="outline"),
            make_box([6.0, 12.0, 5.85], [6.75, 12.75, 10.15], top="gem_bright", front="gem_bright", side="gem_dark", bottom="gem_dark"),
            make_box([9.25, 12.0, 5.85], [10.0, 12.75, 10.15], top="gem_bright", front="gem_bright", side="gem_dark", bottom="gem_dark"),
            make_box([7.5, 10.25, 6.1], [8.5, 11.15, 9.9], top="outline", front="outline", side="outline", bottom="outline"),
        ],
    )

    # MITICA 3D: Calavera rubi con cuernos bien conectados y simetricos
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
            make_box([4.75, 11.25, 6.3], [11.25, 14.4, 9.7], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([5.5, 14.4, 6.7], [10.5, 15.1, 9.3], top="highlight", front="highlight", side="base", bottom="shadow"),
            make_box([5.75, 9.0, 6.6], [10.25, 11.25, 9.4], top="base", front="base", side="shadow", bottom="outline"),
            make_box([5.5, 11.6, 6.0], [7.25, 13.1, 10.0], top="outline", front="outline", side="outline", bottom="outline"),
            make_box([8.75, 11.6, 6.0], [10.5, 13.1, 10.0], top="outline", front="outline", side="outline", bottom="outline"),
            make_box([6.0, 12.0, 5.85], [6.75, 12.75, 10.15], top="gem_bright", front="gem_bright", side="gem_dark", bottom="outline"),
            make_box([9.25, 12.0, 5.85], [10.0, 12.75, 10.15], top="gem_bright", front="gem_bright", side="gem_dark", bottom="outline"),
            make_box([7.5, 10.25, 6.1], [8.5, 11.15, 9.9], top="outline", front="outline", side="outline", bottom="outline"),
            # Cuernos robustos conectados al lateral del craneo (x=4.75 y x=11.25)
            make_box(
                [2.25, 12.25, 7.1],
                [4.9, 13.85, 8.9],
                top="gem_bright",
                front="accent_bright",
                side="accent_dark",
                bottom="outline",
                rotation={"angle": 22.5, "axis": "z", "origin": [4.9, 13.0, 8.0]},
            ),
            make_box(
                [1.8, 13.2, 7.3],
                [3.4, 15.8, 8.7],
                top="gem_bright",
                front="gem_bright",
                side="accent_bright",
                bottom="accent_dark",
                rotation={"angle": -22.5, "axis": "z", "origin": [2.6, 13.2, 8.0]},
            ),
            make_box(
                [11.1, 12.25, 7.1],
                [13.75, 13.85, 8.9],
                top="gem_bright",
                front="accent_bright",
                side="accent_dark",
                bottom="outline",
                rotation={"angle": -22.5, "axis": "z", "origin": [11.1, 13.0, 8.0]},
            ),
            make_box(
                [12.6, 13.2, 7.3],
                [14.2, 15.8, 8.7],
                top="gem_bright",
                front="gem_bright",
                side="accent_bright",
                bottom="accent_dark",
                rotation={"angle": 22.5, "axis": "z", "origin": [13.4, 13.2, 8.0]},
            ),
        ],
    )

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
            make_box([5.5, 9.0, 6.5], [10.5, 13.75, 9.5], top="highlight", front="base", side="shadow", bottom="outline"),
            make_box([6.75, 13.75, 6.9], [9.25, 15.5, 9.1], top="accent_bright", front="highlight", side="base", bottom="shadow"),
            make_box([6.75, 10.5, 5.9], [9.25, 12.75, 10.1], top="gem_bright", front="gem_bright", side="gem_dark", bottom="gem_dark"),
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
    )

    return models


def make_runic_vein_texture(colors: Dict[str, str], out_path: Path, soft: bool = True) -> None:
    """Grupo 2 (suavizado): Energia runica / Vetas luminosas suaves (16x16 limpio)."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    white = hex_rgba("#FFFFFF")

    base_c = hex_rgba(colors["base"])
    hi_c = hex_rgba(colors["highlight"])
    sh_c = hex_rgba(colors["shadow"])
    out_c = hex_rgba(colors["outline"])
    gb_c = hex_rgba(colors["gem_bright"])
    gd_c = hex_rgba(colors["gem_dark"])
    ab_c = hex_rgba(colors["accent_bright"])
    ad_c = hex_rgba(colors["accent_dark"])

    quads = [
        ("base", 0, 0, base_c, hi_c, sh_c),
        ("highlight", 4, 0, hi_c, lerp_rgba(hi_c, white, 0.35), base_c),
        ("shadow", 8, 0, sh_c, base_c, out_c),
        ("outline", 12, 0, out_c, sh_c, out_c),
        ("gem_bright", 0, 4, gb_c, lerp_rgba(gb_c, white, 0.65), gd_c),
        ("gem_dark", 4, 4, gd_c, gb_c, out_c),
        ("accent_bright", 8, 4, ab_c, lerp_rgba(ab_c, white, 0.35), ad_c),
        ("accent_dark", 12, 4, ad_c, ab_c, out_c),
    ]

    v_peak = 0.55 if soft else 1.0
    v_side = 0.25 if soft else 0.45
    e_drop = 0.45 if soft else 1.0

    for _, ox, oy, c_mid, c_vein, c_edge in quads:
        for y in range(4):
            for x in range(4):
                d = x + y
                if d == 2:
                    col = lerp_rgba(c_mid, c_vein, v_peak)
                elif d in (1, 3):
                    col = lerp_rgba(c_mid, c_vein, v_side)
                elif d in (0, 6):
                    col = lerp_rgba(c_mid, c_edge, e_drop)
                else:
                    col = c_mid
                img.putpixel((ox + x, oy + y), col)
    img.save(out_path)


def make_super_jade_texture(colors: Dict[str, str], out_path: Path) -> None:
    """Textura equilibrada para Super 3D: jade forjado con sombreado sutil y textura discreta."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    base_c = hex_rgba(colors["base"])
    hi_c = hex_rgba(colors["highlight"])
    sh_c = hex_rgba(colors["shadow"])
    out_c = hex_rgba(colors["outline"])

    quads = [
        (0, 0, lerp_rgba(hi_c, base_c, 0.45), base_c, lerp_rgba(base_c, sh_c, 0.55)),
        (4, 0, hi_c, lerp_rgba(hi_c, base_c, 0.45), base_c),
        (8, 0, lerp_rgba(base_c, sh_c, 0.25), sh_c, lerp_rgba(sh_c, out_c, 0.45)),
        (12, 0, sh_c, lerp_rgba(sh_c, out_c, 0.5), out_c),
        (0, 4, hi_c, base_c, sh_c),
        (4, 4, base_c, sh_c, out_c),
        (8, 4, hi_c, base_c, sh_c),
        (12, 4, base_c, sh_c, out_c),
    ]
    # Patron discreto de micro-textura forjada (valores 0.0 .. 0.14)
    grain = [
        [0.00, 0.06, 0.02, 0.10],
        [0.08, 0.00, 0.12, 0.04],
        [0.03, 0.10, 0.02, 0.08],
        [0.10, 0.05, 0.14, 0.06],
    ]
    for ox, oy, c_hi, c_mid, c_sh in quads:
        for y in range(4):
            for x in range(4):
                # Sombra sutil abajo/derecha + luz discreta arriba/izquierda + grano leve
                t_grad = (x * 0.4 + y * 0.6) / 3.0
                base_tone = lerp_rgba(c_hi, c_mid, t_grad * 1.3) if t_grad < 0.5 else lerp_rgba(c_mid, c_sh, (t_grad - 0.5) * 1.6)
                col = lerp_rgba(base_tone, c_sh, grain[y][x] * 1.4)
                img.putpixel((ox + x, oy + y), col)
    img.save(out_path)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--group", type=int, default=1, choices=[1, 2, 3])
    args = parser.parse_args()

    out_dir = Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\textures\keys\grupo_3d")
    models_dir = out_dir / "models" / "item"
    tex_dir = out_dir / "textures" / "item"
    models_dir.mkdir(parents=True, exist_ok=True)
    tex_dir.mkdir(parents=True, exist_ok=True)

    # Limpiar .mcmeta antiguos si existen
    for old_mcmeta in tex_dir.glob("*.mcmeta"):
        old_mcmeta.unlink()

    models = build_models()
    for name, (colors, elements) in models.items():
        if args.group == 1:
            make_beveled_metallic_texture(colors, tex_dir / f"{name}.png")
        else:
            if name == "key_super_3d":
                make_super_jade_texture(colors, tex_dir / f"{name}.png")
            else:
                make_runic_vein_texture(colors, tex_dir / f"{name}.png", soft=True)
        model_json = {
            "credit": "ThunderStudios",
            "texture_size": [16, 16],
            "textures": {
                "0": f"thunder_keys:item/{name}",
                "particle": f"thunder_keys:item/{name}",
            },
            "elements": elements,
            "display": DISPLAY_BLOCK,
        }
        (models_dir / f"{name}.json").write_text(json.dumps(model_json, indent=2), encoding="utf-8")
        print(f"Grupo {args.group} -> {name}")


if __name__ == "__main__":
    main()

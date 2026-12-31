"""
Motor autocontenido de analisis, optimizacion y conversion .bbmodel -> ItemsAdder / ModelEngine R4.2.0.
Sin dependencias de rutas externas ni ejecucion de shells; 100% portable Linux/Windows.
"""
from __future__ import annotations

import base64
import io
import json
import os
import re
import zipfile
from typing import Any

from PIL import Image

EDITOR_BLOAT_ELEM_KEYS = {
    "locked", "selected", "autouv", "allow_mirror_modeling",
    "render_order", "scope", "color", "isOpen",
}


def clean_num(v: float, decimals: int = 4) -> int | float:
    r = round(float(v), decimals)
    if abs(r) < 1e-9:
        return 0
    if abs(r - round(r)) < 1e-6:
        return int(round(r))
    return r


def slugify(name: str) -> str:
    s = os.path.splitext(os.path.basename(name))[0].lower()
    s = re.sub(r"\s*\(\d+\)\s*$", "", s)
    s = re.sub(r"[^a-z0-9]+", "_", s).strip("_")
    return s or "custom_model"


def nice_title(slug: str) -> str:
    return " ".join(w.capitalize() for w in slug.split("_") if w)


def optimize_png_bytes(raw_png: bytes, allow_palette: bool = True) -> tuple[bytes, tuple[int, int], str]:
    im = Image.open(io.BytesIO(raw_png)).convert("RGBA")
    orig_pixels = list(im.get_flattened_data() if hasattr(im, "get_flattened_data") else im.getdata())

    buf_rgba = io.BytesIO()
    im.save(buf_rgba, "PNG", optimize=True, compress_level=9)
    best_bytes = buf_rgba.getvalue()
    best_mode = "RGBA"

    if allow_palette:
        colors = im.getcolors(maxcolors=257)
        if colors is not None and len(colors) <= 256:
            palette_list = sorted(
                [c[1] for c in colors],
                key=lambda rgba: (rgba[3], rgba[0], rgba[1], rgba[2]),
            )
            idx_map = {rgba: idx for idx, rgba in enumerate(palette_list)}
            p_im = Image.new("P", im.size)
            p_im.putdata([idx_map[px] for px in orig_pixels])
            rgb_pal: list[int] = []
            for r, g, b, _ in palette_list:
                rgb_pal.extend([r, g, b])
            rgb_pal.extend([0] * (768 - len(rgb_pal)))
            p_im.putpalette(rgb_pal)
            trans = bytes(a for _, _, _, a in palette_list)

            buf_p = io.BytesIO()
            if any(a < 255 for _, _, _, a in palette_list):
                p_im.save(buf_p, "PNG", optimize=True, compress_level=9, transparency=trans)
            else:
                p_im.save(buf_p, "PNG", optimize=True, compress_level=9)
            cand = buf_p.getvalue()
            if len(cand) < len(best_bytes):
                chk = Image.open(io.BytesIO(cand)).convert("RGBA")
                chk_px = list(chk.get_flattened_data() if hasattr(chk, "get_flattened_data") else chk.getdata())
                if chk_px == orig_pixels:
                    best_bytes = cand
                    best_mode = f"P({len(colors)})"
    return best_bytes, im.size, best_mode


def _count_outliner_groups(nodes: list[Any]) -> int:
    c = 0
    for n in nodes:
        if isinstance(n, dict):
            c += 1 + _count_outliner_groups(n.get("children", []))
    return c


def classify_bbmodel(bb: dict[str, Any], slug: str, force_target: str = "auto") -> tuple[str, str]:
    if force_target in ("itemsadder", "modelengine"):
        return force_target, f"manual ({force_target})"

    fmt = bb.get("meta", {}).get("model_format", "")
    els = bb.get("elements", [])
    anims = bb.get("animations", [])
    g_cnt = max(len(bb.get("groups", [])), _count_outliner_groups(bb.get("outliner", [])))

    if fmt == "java_block":
        return "itemsadder", "java_block nativo"

    hard_multi_rot = 0
    for e in els:
        rot = e.get("rotation") or [0, 0, 0]
        nz = [r for r in rot if abs(r) > 1e-6]
        if len(nz) > 1:
            non_90 = [r for r in nz if abs(r % 90) > 1e-4 and abs((r % 90) - 90) > 1e-4]
            if len(non_90) > 1 or len(nz) > 2:
                hard_multi_rot += 1

    if g_cnt > 1:
        return "modelengine", f"multi-hueso ({g_cnt} huesos, {len(anims)} anims)"
    if hard_multi_rot > 0 or len(els) > 80:
        return "modelengine", f"geometria compleja ({len(els)} cubos)"

    weapon_kw = (
        "sword", "axe", "rifle", "gun", "bow", "dagger", "spear",
        "hammer", "mace", "staff", "wand", "pickaxe", "shovel", "hoe",
        "shield", "blade", "breaker",
    )
    if anims and not any(k in slug for k in weapon_kw):
        return "modelengine", f"animado ({len(anims)} anims)"
    return "itemsadder", f"item 1-hueso ({len(els)} cubos)"


def _infer_material(slug: str) -> tuple[str, str, str]:
    if any(k in slug for k in ("rifle", "gun", "musket")):
        return "rifle", "CARROT_ON_A_STICK", "&#FF9B38"
    if any(k in slug for k in ("sword", "blade", "katana")):
        if "netherite" in slug:
            return "sword", "NETHERITE_SWORD", "&#A855F7"
        if "diamond" in slug:
            return "sword", "DIAMOND_SWORD", "&#38E8FF"
        if "gold" in slug:
            return "sword", "GOLDEN_SWORD", "&#FFD84D"
        return "sword", "IRON_SWORD", "&#D8E2EC"
    if any(k in slug for k in ("axe", "breaker", "hammer")):
        if "gold" in slug:
            return "axe", "GOLDEN_AXE", "&#FFD84D"
        if "copper" in slug:
            return "axe", "STONE_AXE", "&#E68A5C"
        if "iron" in slug:
            return "axe", "IRON_AXE", "&#D8E2EC"
        return "axe", "NETHERITE_AXE", "&#38E8FF"
    return "generic", "PAPER", "&#FEEB00"


def _default_display(cat: str) -> dict[str, Any]:
    if cat == "axe":
        return {
            "thirdperson_righthand": {"translation": [0, 2.5, 1.0]},
            "thirdperson_lefthand": {"translation": [0, 2.5, 1.0]},
            "firstperson_righthand": {"rotation": [-10, 0, 0], "translation": [1.0, 1.5, -1.5], "scale": [0.85, 0.85, 0.85]},
            "firstperson_lefthand": {"rotation": [-10, 0, 0], "translation": [1.0, 1.5, -1.5], "scale": [0.85, 0.85, 0.85]},
            "ground": {"translation": [0, 6.0, 0], "scale": [0.75, 0.75, 0.75]},
            "gui": {"rotation": [90, 45, -90], "translation": [-0.75, -0.75, 0], "scale": [0.65, 0.65, 0.65]},
            "fixed": {"rotation": [0, -90, 0], "scale": [1.35, 1.35, 1.35]},
        }
    if cat == "sword":
        return {
            "thirdperson_righthand": {"translation": [0, 3.0, 1.25]},
            "thirdperson_lefthand": {"translation": [0, 3.0, 1.25]},
            "firstperson_righthand": {"rotation": [-8, 0, 0], "translation": [2.0, 2.0, 0], "scale": [0.72, 0.72, 0.72]},
            "firstperson_lefthand": {"rotation": [-8, 0, 0], "translation": [2.0, 2.0, 0], "scale": [0.72, 0.72, 0.72]},
            "ground": {"translation": [0, 8.0, 0], "scale": [0.7, 0.7, 0.7]},
            "gui": {"rotation": [90, 45, -90], "translation": [-1.5, -1.5, 0], "scale": [0.52, 0.52, 0.52]},
            "fixed": {"rotation": [0, -90, 0], "scale": [1.35, 1.35, 1.35]},
        }
    if cat == "rifle":
        return {
            "thirdperson_righthand": {"translation": [0, 2.0, -1.5], "scale": [1.05, 1.05, 1.05]},
            "thirdperson_lefthand": {"translation": [0, 2.0, -1.5], "scale": [1.05, 1.05, 1.05]},
            "firstperson_righthand": {"rotation": [4, 2, 0], "translation": [-0.5, 3.5, -2.5], "scale": [0.95, 0.95, 0.95]},
            "ground": {"translation": [0, 4.0, 0], "scale": [0.8, 0.8, 0.8]},
            "gui": {"rotation": [20, 135, -15], "translation": [0.5, 0.5, 0], "scale": [0.95, 0.95, 0.95]},
            "fixed": {"rotation": [0, -90, 0], "scale": [1.25, 1.25, 1.25]},
        }
    return {
        "thirdperson_righthand": {"translation": [0, 2, 0]},
        "firstperson_righthand": {"translation": [0, 2, 0]},
        "gui": {"rotation": [30, 225, 0], "scale": [0.625, 0.625, 0.625]},
        "ground": {"translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
    }


def _apply_rx90(fr, to, orig, faces, angle_x):
    ox, oy, oz = orig
    steps = int(round((angle_x % 360) / 90)) % 4
    cur_fr, cur_to = list(fr), list(to)
    cur_faces = {k: dict(v) for k, v in faces.items()}
    face_map = {
        "up": ("south", 0), "south": ("down", 0),
        "down": ("north", 0), "north": ("up", 0),
        "east": ("east", 270), "west": ("west", 90),
    }
    for _ in range(steps):
        ys = [-(cur_fr[2] - oz) + oy, -(cur_to[2] - oz) + oy]
        zs = [(cur_fr[1] - oy) + oz, (cur_to[1] - oy) + oz]
        cur_fr = [cur_fr[0], min(ys), min(zs)]
        cur_to = [cur_to[0], max(ys), max(zs)]
        nf_map = {}
        for old_f, fdata in cur_faces.items():
            if old_f not in face_map:
                continue
            nf, add_r = face_map[old_f]
            fd = dict(fdata)
            if add_r:
                fd["rotation"] = (int(fd.get("rotation") or 0) + add_r) % 360
                if fd["rotation"] == 0:
                    fd.pop("rotation", None)
            nf_map[nf] = fd
        cur_faces = nf_map
    return cur_fr, cur_to, cur_faces


def _rotate_y_minus_90(elements: list[dict[str, Any]]) -> None:
    face_map = {
        "east": ("south", 0), "west": ("north", 0),
        "south": ("west", 0), "north": ("east", 0),
        "up": ("up", 270), "down": ("down", 90),
    }
    for el in elements:
        x0, y0, z0 = el["from"]
        x1, y1, z1 = el["to"]
        inv_x, inv_z = x0 > x1, z0 > z1
        nx0, nx1 = (max(-z0, -z1), min(-z0, -z1)) if inv_z else (min(-z0, -z1), max(-z0, -z1))
        nz0, nz1 = (max(x0, x1), min(x0, x1)) if inv_x else (min(x0, x1), max(x0, x1))
        el["from"] = [nx0, y0, nz0]
        el["to"] = [nx1, y1, nz1]
        if el.get("rotation"):
            r = el["rotation"]
            ox, oy, oz = r["origin"]
            r["origin"] = [-oz, oy, ox]
            if r["axis"] == "z":
                r["axis"] = "x"
                r["angle"] = -r["angle"]
            elif r["axis"] == "x":
                r["axis"] = "z"
        nf_map = {}
        for old_f, fdata in el["faces"].items():
            if old_f not in face_map:
                continue
            nf, add_r = face_map[old_f]
            fd = dict(fdata)
            if add_r:
                fd["rotation"] = (int(fd.get("rotation") or 0) + add_r) % 360
                if fd["rotation"] == 0:
                    fd.pop("rotation", None)
            nf_map[nf] = fd
        el["faces"] = nf_map


def process_bbmodel_bytes(
    raw_bytes: bytes,
    filename: str,
    namespace: str = "thunder_weapons",
    force_target: str = "auto",
    material_override: str = "",
) -> dict[str, Any]:
    """Convierte y optimiza un .bbmodel en memoria devolviendo archivos generados y un ZIP descargable."""
    bb = json.loads(raw_bytes.decode("utf-8"))
    slug = slugify(filename)
    target, reason = classify_bbmodel(bb, slug, force_target)

    files_out: dict[str, bytes] = {}
    if target == "modelengine":
        out: dict[str, Any] = {}
        meta = dict(bb.get("meta", {}))
        meta["format_version"] = "4.10"
        meta["model_format"] = "free"
        out["meta"] = meta
        out["name"] = slug
        out["model_identifier"] = slug
        out["visible_box"] = bb.get("visible_box", [1, 1, 0])
        out["variable_placeholders"] = bb.get("variable_placeholders", "")
        out["resolution"] = bb.get("resolution", {"width": 64, "height": 64})

        clean_els = []
        for el in bb.get("elements", []):
            if not el.get("export", True):
                continue
            ce = {}
            for k, v in el.items():
                if k in EDITOR_BLOAT_ELEM_KEYS:
                    continue
                if k in ("from", "to", "origin", "rotation") and isinstance(v, list):
                    ce[k] = [clean_num(c) for c in v]
                elif k == "faces" and isinstance(v, dict):
                    cf = {}
                    for fn, fv in v.items():
                        fc = dict(fv)
                        if "uv" in fc and isinstance(fc["uv"], list):
                            fc["uv"] = [clean_num(c) for c in fc["uv"]]
                        cf[fn] = fc
                    ce[k] = cf
                else:
                    ce[k] = v
            clean_els.append(ce)
        out["elements"] = clean_els

        groups_by_uuid = {g["uuid"]: g for g in bb.get("groups", []) if isinstance(g, dict) and "uuid" in g}
        bone_count = 0

        def rebuild(nodes):
            nonlocal bone_count
            res = []
            for n in nodes:
                if isinstance(n, str):
                    res.append(n)
                elif isinstance(n, dict):
                    bone_count += 1
                    g = groups_by_uuid.get(n.get("uuid"), n)
                    res.append({
                        "name": g.get("name", n.get("name", f"bone_{bone_count}")),
                        "type": "group",
                        "uuid": g.get("uuid", n.get("uuid", "")),
                        "origin": [clean_num(c) for c in g.get("origin", [0, 0, 0])],
                        "rotation": [clean_num(c) for c in g.get("rotation", [0, 0, 0])],
                        "export": g.get("export", True),
                        "visibility": g.get("visibility", True),
                        "mirror_uv": g.get("mirror_uv", False),
                        "shade": g.get("shade", True),
                        "isOpen": False,
                        "children": rebuild(n.get("children", [])),
                    })
            return res

        out["outliner"] = rebuild(bb.get("outliner", []))

        clean_texs = []
        tex_before, tex_after = 0, 0
        for tex in bb.get("textures", []):
            ct = {k: v for k, v in tex.items() if k not in ("path", "relative_path", "saved", "layers_enabled", "sync_to_project")}
            src = tex.get("source", "")
            if src.startswith("data:image/png;base64,"):
                raw_png = base64.b64decode(src.split(",", 1)[1])
                tex_before += len(raw_png)
                opt_png, _, _ = optimize_png_bytes(raw_png)
                tex_after += len(opt_png)
                ct["source"] = "data:image/png;base64," + base64.b64encode(opt_png).decode("ascii")
            clean_texs.append(ct)
        out["textures"] = clean_texs

        clean_anims = []
        used_names: set[str] = set()
        for anim in bb.get("animations", []):
            ca = {k: v for k, v in anim.items() if k not in ("selected", "scope", "group_name")}
            aname = str(ca.get("name", "anim")).strip()
            if aname.startswith("animation.") and "." in aname[10:]:
                short = aname.rsplit(".", 1)[-1].lower()
                if short and short not in used_names:
                    aname = short
            ca["name"] = aname
            used_names.add(aname)
            if isinstance(ca.get("length"), (int, float)):
                ca["length"] = clean_num(ca["length"])
            clean_anims.append(ca)
        if clean_anims:
            out["animations"] = clean_anims

        out_bytes = json.dumps(out, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
        rel_path = f"modelengine/blueprints/{slug}.bbmodel"
        files_out[rel_path] = out_bytes

        zbuf = io.BytesIO()
        with zipfile.ZipFile(zbuf, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
            for k, v in files_out.items():
                zf.writestr(k, v)

        return {
            "slug": slug,
            "name": nice_title(slug),
            "target": "modelengine",
            "reason": reason,
            "namespace": "modelengine",
            "material": "",
            "command": f"/meg summon {slug}",
            "bones": bone_count,
            "cubes": len(clean_els),
            "animations": [a["name"] for a in clean_anims],
            "source_bytes": len(raw_bytes),
            "optimized_bytes": len(out_bytes),
            "tex_bytes_before": tex_before,
            "tex_bytes_after": tex_after,
            "files": files_out,
            "primary_model_rel": rel_path,
            "zip_bytes": zbuf.getvalue(),
        }

    # ItemsAdder 4.0.18 path
    fmt = bb.get("meta", {}).get("model_format", "java_block")
    cat, material, color_hex = _infer_material(slug)
    if material_override:
        material = material_override.upper()

    used_tex: set[int] = set()
    for el in bb.get("elements", []):
        if not el.get("export", True):
            continue
        for fv in el.get("faces", {}).values():
            if fv.get("texture") is not None:
                used_tex.add(int(fv["texture"]))
    if not used_tex and bb.get("textures"):
        used_tex.add(0)

    all_texs = bb.get("textures", [])
    is_variant_pack = len(used_tex) == 1 and len(all_texs) > 1 and 0 in used_tex
    tex_meta = []
    tex_before, tex_after = 0, 0

    for idx, tex in enumerate(all_texs):
        raw_name = re.sub(r"[^a-z0-9]+", "_", tex.get("name", f"tex_{idx}").lower().replace(".png", "")).strip("_")
        if is_variant_pack:
            if idx == 0:
                stem = slug
            else:
                suf = raw_name
                for tok in ("gun_texture", "texture", slug):
                    suf = suf.replace(tok, "")
                suf = re.sub(r"_+", "_", suf).strip("_") or f"v{idx}"
                stem = f"{slug}_{suf}"
        else:
            stem = slug if (idx == 0 or raw_name == slug) else f"{slug}_{raw_name}"

        raw_png = base64.b64decode(tex["source"].split(",", 1)[1])
        tex_before += len(raw_png)
        opt_png, (pw, ph), mode = optimize_png_bytes(raw_png)
        tex_after += len(opt_png)

        tex_rel = f"itemsadder/{namespace}/textures/item/{stem}.png"
        files_out[tex_rel] = opt_png

        uv_w = tex.get("uv_width") or pw
        uv_h = tex.get("uv_height") or ph
        if ph > uv_h and ph % uv_h == 0:
            ft = max(1, int(round(tex.get("frame_time", 2))))
            mcmeta: dict[str, Any] = {"animation": {"frametime": ft}}
            if tex.get("frame_interpolate", False):
                mcmeta["animation"]["interpolate"] = True
            files_out[tex_rel + ".mcmeta"] = json.dumps(mcmeta, separators=(",", ":")).encode("utf-8")

        tex_meta.append({
            "idx": idx,
            "stem": stem,
            "ref": f"{namespace}:item/{stem}",
            "rel": tex_rel,
            "uv_w": uv_w,
            "uv_h": uv_h,
            "particle": bool(tex.get("particle", False)),
        })

    elements_out = []
    axes = ("x", "y", "z")
    for el in bb.get("elements", []):
        if not el.get("export", True) or el.get("type", "cube") != "cube":
            continue
        fr = [float(c) for c in el["from"]]
        to = [float(c) for c in el["to"]]
        inflate = float(el.get("inflate") or 0.0)
        if abs(inflate) > 1e-6:
            nfr, nto = [], []
            for k in range(3):
                lo, hi = min(fr[k], to[k]) - inflate, max(fr[k], to[k]) + inflate
                if lo > hi:
                    lo = hi = (lo + hi) * 0.5
                nfr.append(lo)
                nto.append(hi)
            fr, to = nfr, nto
        orig = [float(c) for c in el.get("origin", [0, 0, 0])]
        rot = [float(c) for c in (el.get("rotation") or [0, 0, 0])]

        raw_faces = {}
        for fn, fdata in el.get("faces", {}).items():
            ti = fdata.get("texture")
            if ti is None:
                continue
            tm = tex_meta[int(ti)]
            u1, v1, u2, v2 = fdata["uv"]
            if abs(u2 - u1) < 1e-6 or abs(v2 - v1) < 1e-6:
                continue
            sx, sy = tm["uv_w"] / 16.0, tm["uv_h"] / 16.0
            fobj: dict[str, Any] = {
                "uv": [clean_num(u1 / sx), clean_num(v1 / sy), clean_num(u2 / sx), clean_num(v2 / sy)],
                "texture": f"#{int(ti)}",
            }
            if fdata.get("rotation"):
                fobj["rotation"] = int(fdata["rotation"])
            if fdata.get("tintindex") is not None and int(fdata["tintindex"]) != -1:
                fobj["tintindex"] = int(fdata["tintindex"])
            raw_faces[fn] = fobj
        if not raw_faces:
            continue

        nz = [(i, rot[i]) for i in range(3) if abs(rot[i]) > 1e-6]
        if len(nz) > 1 and abs(rot[0]) > 1e-6 and (abs(rot[0] % 90) < 1e-4 or abs((rot[0] % 90) - 90) < 1e-4):
            fr, to, raw_faces = _apply_rx90(fr, to, orig, raw_faces, rot[0])
            rot[0] = 0.0
            nz = [(i, rot[i]) for i in range(3) if abs(rot[i]) > 1e-6]

        item: dict[str, Any] = {"from": fr, "to": to, "faces": raw_faces}
        if el.get("shade") is False:
            item["shade"] = False
        if el.get("light_emission", 0):
            item["light_emission"] = int(el["light_emission"])
        if len(nz) == 1:
            robj: dict[str, Any] = {"angle": clean_num(nz[0][1]), "axis": axes[nz[0][0]], "origin": orig}
            if el.get("rescale", False):
                robj["rescale"] = True
            item["rotation"] = robj
        elif len(nz) > 1:
            raise ValueError(f"Rotacion multi-eje no convertible a Java JSON: {rot}")
        elements_out.append(item)

    if fmt != "java_block" and elements_out:
        xs = [c for e in elements_out for c in (e["from"][0], e["to"][0])]
        ys = [c for e in elements_out for c in (e["from"][1], e["to"][1])]
        zs = [c for e in elements_out for c in (e["from"][2], e["to"][2])]
        if cat in ("axe", "sword") and (max(xs) - min(xs)) > (max(zs) - min(zs)) * 1.4:
            _rotate_y_minus_90(elements_out)
            xs = [c for e in elements_out for c in (e["from"][0], e["to"][0])]
            ys = [c for e in elements_out for c in (e["from"][1], e["to"][1])]
            zs = [c for e in elements_out for c in (e["from"][2], e["to"][2])]
        min_x, max_x = min(xs), max(xs)
        min_y, max_y = min(ys), max(ys)
        min_z, max_z = min(zs), max(zs)
        cx, cy, cz = (min_x + max_x) * 0.5, (min_y + max_y) * 0.5, (min_z + max_z) * 0.5
        max_span = max(max_x - min_x, max_y - min_y, max_z - min_z)
        scale = 32.0 / max_span if max_span > 34.0 else 1.0
        dx = 8.0 - cx * scale
        dz = 8.0 - cz * scale
        if cat in ("axe", "sword"):
            sh = (max_y - min_y) * scale
            t_min_y = -2.0 if (-2.0 + sh) <= 30.0 else (8.0 - sh * 0.5)
            dy = t_min_y - min_y * scale
        else:
            dy = 8.0 - cy * scale
        for e in elements_out:
            e["from"] = [e["from"][0] * scale + dx, e["from"][1] * scale + dy, e["from"][2] * scale + dz]
            e["to"] = [e["to"][0] * scale + dx, e["to"][1] * scale + dy, e["to"][2] * scale + dz]
            if "rotation" in e:
                o = e["rotation"]["origin"]
                e["rotation"]["origin"] = [o[0] * scale + dx, o[1] * scale + dy, o[2] * scale + dz]

    for e in elements_out:
        e["from"] = [clean_num(c) for c in e["from"]]
        e["to"] = [clean_num(c) for c in e["to"]]
        if "rotation" in e:
            e["rotation"]["origin"] = [clean_num(c) for c in e["rotation"]["origin"]]

    base_tex = {}
    if is_variant_pack:
        base_tex["0"] = tex_meta[0]["ref"]
        base_tex["particle"] = tex_meta[0]["ref"]
    else:
        part_ref = None
        for tm in tex_meta:
            if tm["idx"] in used_tex:
                base_tex[str(tm["idx"])] = tm["ref"]
                if tm["particle"]:
                    part_ref = tm["ref"]
        if tex_meta:
            base_tex["particle"] = part_ref or tex_meta[0]["ref"]

    model_json = {
        "format_version": "1.21.6",
        "credit": "ThunderHub BBModel Pipeline",
        "texture_size": [tex_meta[0]["uv_w"], tex_meta[0]["uv_h"]] if tex_meta else [16, 16],
        "textures": base_tex,
        "elements": elements_out,
        "gui_light": "front",
        "display": bb.get("display") or _default_display(cat),
    }

    primary_model_rel = f"itemsadder/{namespace}/models/item/{slug}.json"
    files_out[primary_model_rel] = json.dumps(model_json, separators=(",", ":")).encode("utf-8")

    yml_lines = ["info:", f"  namespace: {namespace}", "items:"]
    item_ids = [slug]
    yml_lines.extend([
        f"  {slug}:",
        f"    display_name: \"{color_hex}&l{nice_title(slug)}\"",
        "    resource:",
        f"      material: {material}",
        "      generate: false",
        f"      model_path: item/{slug}",
    ])

    if is_variant_pack:
        for tm in tex_meta[1:]:
            vid = tm["stem"]
            item_ids.append(vid)
            vjson = {"parent": f"{namespace}:item/{slug}", "textures": {"0": tm["ref"], "particle": tm["ref"]}}
            files_out[f"itemsadder/{namespace}/models/item/{vid}.json"] = json.dumps(vjson, separators=(",", ":")).encode("utf-8")
            yml_lines.extend([
                f"  {vid}:",
                f"    display_name: \"{color_hex}&l{nice_title(vid)}\"",
                "    resource:",
                f"      material: {material}",
                "      generate: false",
                f"      model_path: item/{vid}",
            ])

    files_out[f"itemsadder/{namespace}/configs/{slug}.yml"] = ("\n".join(yml_lines) + "\n").encode("utf-8")

    zbuf = io.BytesIO()
    with zipfile.ZipFile(zbuf, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for k, v in files_out.items():
            zf.writestr(k, v)

    opt_total = sum(len(v) for v in files_out.values())
    return {
        "slug": slug,
        "name": nice_title(slug),
        "target": "itemsadder",
        "reason": reason,
        "namespace": namespace,
        "material": material,
        "command": f"/iaget {namespace}:{slug}",
        "item_ids": item_ids,
        "bones": 1,
        "cubes": len(elements_out),
        "animations": [],
        "source_bytes": len(raw_bytes),
        "optimized_bytes": opt_total,
        "tex_bytes_before": tex_before,
        "tex_bytes_after": tex_after,
        "files": files_out,
        "primary_model_rel": primary_model_rel,
        "textures_rel": [tm["rel"] for tm in tex_meta],
        "zip_bytes": zbuf.getvalue(),
    }

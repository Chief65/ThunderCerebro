"""
Conversor de Resource Pack ItemsAdder (Java 1.21.11) a Bedrock Edition (.mcpack) + Geyser Custom Mappings.
Adaptado al entorno de ThunderMC Pruebas (ItemsAdder 4.0.18 + Geyser-Velocity).
"""

import argparse
import hashlib
import json
import math
import os
import zipfile
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import yaml
from PIL import Image, ImageDraw

EXCLUDED_NAMESPACES = {"_iainternal", "minecraft", "modelengine", "ia"}


def deterministic_uuid(seed: str) -> str:
    h = hashlib.md5(seed.encode("utf-8")).hexdigest()
    return f"{h[:8]}-{h[8:12]}-{h[12:16]}-{h[16:20]}-{h[20:32]}"


def sanitize_id(text: str) -> str:
    return "".join(c if c.isalnum() or c == "_" else "_" for c in text.lower()).strip("_")


class JavaPackReader:
    """Lee modelos, definiciones de ítems y texturas desde el generated.zip de ItemsAdder."""

    def __init__(self, zip_path: Path):
        self.zip = zipfile.ZipFile(zip_path, "r")
        self.namelist = set(self.zip.namelist())
        self._json_cache: Dict[str, Any] = {}
        self._prefixes = self._detect_prefixes()
        self._sprite_map: Dict[str, str] = self._load_sprite_map()

    def _detect_prefixes(self) -> List[str]:
        return ["", "ia_overlay_1_21_4_plus/", "ia_overlay_1_21_2_plus/", "ia_overlay_modern_atlas/", "ia_overlay_modern_atlas/ia_overlay_1_21_4_plus/"]

    def _load_sprite_map(self) -> Dict[str, str]:
        mapping: Dict[str, str] = {}
        atlas_paths = [
            "assets/minecraft/atlases/blocks.json",
            "assets/minecraft/atlases/items.json",
            "ia_overlay_modern_atlas/assets/minecraft/atlases/blocks.json",
            "ia_overlay_modern_atlas/assets/minecraft/atlases/items.json",
            "ia_overlay_26_1_plus/assets/minecraft/atlases/blocks.json",
            "ia_overlay_26_1_plus/assets/minecraft/atlases/items.json",
        ]
        for ap in atlas_paths:
            data = self.read_json(ap)
            if not data:
                continue
            for src in data.get("sources", []):
                if src.get("type") == "single" and "sprite" in src and "resource" in src:
                    mapping[src["sprite"]] = src["resource"]
        return mapping

    def read_json(self, internal_path: str) -> Optional[Dict[str, Any]]:
        if internal_path in self._json_cache:
            return self._json_cache[internal_path]
        if internal_path not in self.namelist:
            return None
        try:
            data = json.loads(self.zip.read(internal_path).decode("utf-8"))
            self._json_cache[internal_path] = data
            return data
        except Exception:
            return None

    def resolve_namespaced_path(self, ref: str, kind: str, ext: str) -> Optional[str]:
        if ":" in ref:
            ns, rel = ref.split(":", 1)
        else:
            ns, rel = "minecraft", ref
        for prefix in self._prefixes:
            candidate = f"{prefix}assets/{ns}/{kind}/{rel}.{ext}"
            if candidate in self.namelist:
                return candidate
        return None

    def read_texture(self, tex_ref: str) -> Optional[Image.Image]:
        resolved_ref = self._sprite_map.get(tex_ref, tex_ref)
        path = self.resolve_namespaced_path(resolved_ref, "textures", "png")
        if not path:
            return None
        try:
            with self.zip.open(path) as f:
                return Image.open(f).convert("RGBA")
        except Exception:
            return None

    def resolve_model(self, model_ref: str, depth: int = 0) -> Optional[Dict[str, Any]]:
        if depth > 10:
            return None
        path = self.resolve_namespaced_path(model_ref, "models", "json")
        if not path:
            return None
        data = self.read_json(path)
        if not data:
            return None

        merged: Dict[str, Any] = {
            "textures": {},
            "display": {},
            "elements": None,
            "parent_chain": [],
        }

        parent_ref = data.get("parent")
        if parent_ref:
            merged["parent_chain"].append(parent_ref)
            if not parent_ref.startswith("minecraft:builtin/"):
                parent_data = self.resolve_model(parent_ref, depth + 1)
                if parent_data:
                    merged["textures"].update(parent_data.get("textures", {}))
                    merged["display"].update(parent_data.get("display", {}))
                    if parent_data.get("elements") is not None:
                        merged["elements"] = parent_data["elements"]
                    merged["parent_chain"].extend(parent_data.get("parent_chain", []))

        if "textures" in data:
            merged["textures"].update(data["textures"])
        if "display" in data:
            for k, v in data["display"].items():
                merged["display"][k] = v
        if "elements" in data:
            merged["elements"] = data["elements"]

        return merged

    def resolve_texture_var(self, tex_val: str, textures_map: Dict[str, str]) -> Optional[str]:
        seen = set()
        cur = tex_val
        while cur and cur.startswith("#"):
            key = cur[1:]
            if key in seen or key not in textures_map:
                return None
            seen.add(key)
            cur = textures_map[key]
        return cur

    def get_material_overrides(self, material: str) -> Dict[int, str]:
        mat_lower = material.lower()
        path = f"assets/minecraft/models/item/{mat_lower}.json"
        data = self.read_json(path)
        result: Dict[int, str] = {}
        if not data:
            return result
        for ov in data.get("overrides", []):
            pred = ov.get("predicate", {})
            if "custom_model_data" in pred and "model" in ov:
                result[int(pred["custom_model_data"])] = ov["model"]
        return result


def build_texture_atlas(
    tex_refs: List[str], reader: JavaPackReader
) -> Tuple[Image.Image, Dict[str, Tuple[int, int, int, int]]]:
    """
    Combina todas las texturas usadas por un modelo en un único atlas PNG.
    Devuelve (imagen_atlas, {tex_ref: (x_offset, y_offset, width, height)}).
    """
    loaded: List[Tuple[str, Image.Image]] = []
    for ref in tex_refs:
        img = reader.read_texture(ref)
        if img is not None:
            loaded.append((ref, img))

    if not loaded:
        placeholder = Image.new("RGBA", (16, 16), (255, 0, 255, 255))
        return placeholder, {}

    if len(loaded) == 1:
        ref, img = loaded[0]
        return img, {ref: (0, 0, img.width, img.height)}

    total_w = sum(img.width for _, img in loaded)
    max_h = max(img.height for _, img in loaded)
    atlas = Image.new("RGBA", (total_w, max_h), (0, 0, 0, 0))
    rects: Dict[str, Tuple[int, int, int, int]] = {}
    cur_x = 0
    for ref, img in loaded:
        atlas.paste(img, (cur_x, 0))
        rects[ref] = (cur_x, 0, img.width, img.height)
        cur_x += img.width

    return atlas, rects


def java_uv_to_bedrock(
    uv: List[float],
    tex_rect: Tuple[int, int, int, int],
    face_name: str,
) -> Dict[str, Any]:
    """Convierte UV de Java [u1, v1, u2, v2] (0..16) a formato por cara de Bedrock."""
    ox, oy, tw, th = tex_rect
    u1, v1, u2, v2 = uv
    px_u1 = ox + (u1 / 16.0) * tw
    px_v1 = oy + (v1 / 16.0) * th
    px_u2 = ox + (u2 / 16.0) * tw
    px_v2 = oy + (v2 / 16.0) * th

    # Bedrock up/down tienen orientación invertida en V respecto a Java en muchos casos,
    # usamos uv + uv_size preservando el signo si está espejado.
    return {
        "uv": [round(px_u1, 4), round(px_v1, 4)],
        "uv_size": [round(px_u2 - px_u1, 4), round(px_v2 - px_v1, 4)],
    }


def convert_model_to_bedrock_geo(
    geo_identifier: str,
    model_data: Dict[str, Any],
    reader: JavaPackReader,
) -> Tuple[Dict[str, Any], Image.Image, Dict[str, Tuple[int, int, int, int]], List[str]]:
    """
    Convierte un modelo Java (con elements) a Bedrock geometry.json (1.12.0).
    Devuelve (geo_json, atlas_img, tex_rects, warnings).
    """
    warnings: List[str] = []
    elements = model_data.get("elements") or []
    textures_map = model_data.get("textures", {})

    # Recolectar texturas realmente usadas
    used_refs: List[str] = []
    for el in elements:
        for face in el.get("faces", {}).values():
            tref = reader.resolve_texture_var(face.get("texture", ""), textures_map)
            if tref and tref not in used_refs:
                used_refs.append(tref)

    atlas_img, tex_rects = build_texture_atlas(used_refs, reader)

    root_cubes: List[Dict[str, Any]] = []
    bones: List[Dict[str, Any]] = []

    min_y, max_y = 0.0, 16.0
    for idx, el in enumerate(elements):
        fx, fy, fz = el["from"]
        tx, ty, tz = el["to"]
        sx = tx - fx
        sy = ty - fy
        sz = tz - fz

        # Evitar cubos de grosor 0 (RenderDragon Z-fighting / caras invisibles)
        thin_eps = 0.02
        adjusted = False
        if abs(sx) < 1e-4:
            fx -= thin_eps / 2.0
            sx = thin_eps
            adjusted = True
        if abs(sy) < 1e-4:
            fy -= thin_eps / 2.0
            sy = thin_eps
            adjusted = True
        if abs(sz) < 1e-4:
            fz -= thin_eps / 2.0
            sz = thin_eps
            adjusted = True
        if adjusted:
            warnings.append(f"Elemento {idx}: cara plana (grosor 0) expandida a {thin_eps} para evitar Z-fighting.")

        min_y = min(min_y, fy)
        max_y = max(max_y, fy + sy)

        # Transformación Java [0..16] -> Bedrock centrado en [0, 0, 0]
        # En Bedrock entity/attachable: X está invertido respecto a Java cuando se mira de frente
        bx = 8.0 - (fx + sx)
        by = fy
        bz = fz - 8.0

        uv_dict: Dict[str, Any] = {}
        for face_name, face_data in el.get("faces", {}).items():
            tref = reader.resolve_texture_var(face_data.get("texture", ""), textures_map)
            rect = tex_rects.get(tref) if tref else None
            if not rect:
                rect = (0, 0, atlas_img.width, atlas_img.height)
            raw_uv = face_data.get("uv", [0, 0, 16, 16])
            # Mapear nombres de caras (north/south/east/west coinciden, pero X invertido intercambia east/west en Bedrock si se invierte X)
            target_face = face_name
            if face_name == "east":
                target_face = "west"
            elif face_name == "west":
                target_face = "east"
            uv_dict[target_face] = java_uv_to_bedrock(raw_uv, rect, face_name)

        cube: Dict[str, Any] = {
            "origin": [round(bx, 4), round(by, 4), round(bz, 4)],
            "size": [round(sx, 4), round(sy, 4), round(sz, 4)],
            "uv": uv_dict,
        }

        rot = el.get("rotation")
        if rot and abs(rot.get("angle", 0)) > 1e-4:
            ox, oy, oz = rot.get("origin", [8, 8, 8])
            axis = rot.get("axis", "y")
            angle = float(rot["angle"])
            pivot = [round(8.0 - ox, 4), round(oy, 4), round(oz - 8.0, 4)]
            rot_vec = [0.0, 0.0, 0.0]
            if axis == "x":
                rot_vec[0] = -angle
            elif axis == "y":
                rot_vec[1] = -angle
            elif axis == "z":
                rot_vec[2] = angle
            bones.append({
                "name": f"rot_{idx}",
                "parent": "item",
                "pivot": pivot,
                "rotation": rot_vec,
                "cubes": [cube],
            })
        else:
            root_cubes.append(cube)

    all_bones = [
        {
            "name": "item",
            "pivot": [0, 0, 0],
            "cubes": root_cubes,
        }
    ] + bones

    bounds_h = max(2.0, math.ceil((max_y - min_y) / 16.0) + 1.0)
    geo_json = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": geo_identifier,
                    "texture_width": atlas_img.width,
                    "texture_height": atlas_img.height,
                    "visible_bounds_width": 3,
                    "visible_bounds_height": bounds_h,
                    "visible_bounds_offset": [0, 0.5, 0],
                },
                "bones": all_bones,
            }
        ],
    }

    return geo_json, atlas_img, tex_rects, warnings


def render_isometric_icon(
    model_data: Dict[str, Any],
    atlas_img: Image.Image,
    tex_rects: Dict[str, Tuple[int, int, int, int]],
    reader: JavaPackReader,
    size: int = 64,
) -> Image.Image:
    """
    Genera un icono 2D isométrico (64x64 RGBA) a partir de los cubos del modelo 3D
    para que los jugadores de Bedrock vean el modelo en inventario/hotbar.
    """
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    elements = model_data.get("elements") or []
    textures_map = model_data.get("textures", {})

    if not elements:
        return img

    # Calcular bounding box para centrar y escalar
    xs, ys, zs = [], [], []
    for el in elements:
        xs.extend([el["from"][0], el["to"][0]])
        ys.extend([el["from"][1], el["to"][1]])
        zs.extend([el["from"][2], el["to"][2]])
    cx = (min(xs) + max(xs)) / 2.0
    cy = (min(ys) + max(ys)) / 2.0
    cz = (min(zs) + max(zs)) / 2.0
    span = max(max(xs) - min(xs), max(ys) - min(ys), max(zs) - min(zs), 8.0)
    scale = (size * 0.55) / span

    def project(x: float, y: float, z: float) -> Tuple[float, float, float]:
        dx, dy, dz = x - cx, y - cy, z - cz
        # Vista isométrica estándar Minecraft GUI (~30° pitch, 45° yaw)
        px = (dx - dz) * 0.866 * scale + size / 2.0
        py = ((dx + dz) * 0.45 - dy * 0.88) * scale + size / 2.0
        depth = dx + dz + dy * 0.1
        return px, py, depth

    def sample_face_color(face_data: Dict[str, Any], shade: float) -> Tuple[int, int, int, int]:
        tref = reader.resolve_texture_var(face_data.get("texture", ""), textures_map)
        rect = tex_rects.get(tref) if tref else None
        if not rect:
            return (int(200 * shade), int(200 * shade), int(200 * shade), 255)
        ox, oy, tw, th = rect
        u1, v1, u2, v2 = face_data.get("uv", [0, 0, 16, 16])
        cu = int(max(ox, min(ox + tw - 1, ox + ((u1 + u2) / 32.0) * tw)))
        cv = int(max(oy, min(oy + th - 1, oy + ((v1 + v2) / 32.0) * th)))
        r, g, b, a = atlas_img.getpixel((cu, cv))
        if a < 20:
            # Buscar píxel opaco cercano dentro de la región
            x0 = int(ox + (min(u1, u2) / 16.0) * tw)
            x1 = int(ox + (max(u1, u2) / 16.0) * tw)
            y0 = int(oy + (min(v1, v2) / 16.0) * th)
            y1 = int(oy + (max(v1, v2) / 16.0) * th)
            for py_i in range(max(oy, y0), min(oy + th, y1 + 1)):
                for px_i in range(max(ox, x0), min(ox + tw, x1 + 1)):
                    pr, pg, pb, pa = atlas_img.getpixel((px_i, py_i))
                    if pa >= 128:
                        r, g, b, a = pr, pg, pb, pa
                        break
                if a >= 128:
                    break
        return (int(r * shade), int(g * shade), int(b * shade), a)

    polys = []
    for el in elements:
        x0, y0, z0 = el["from"]
        x1, y1, z1 = el["to"]
        faces = el.get("faces", {})
        # Caras visibles desde (+X, +Y, +Z)
        face_defs = [
            ("up", [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], 1.0),
            ("south", [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], 0.85),
            ("east", [(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)], 0.72),
        ]
        for fname, pts, shade in face_defs:
            if fname not in faces:
                continue
            color = sample_face_color(faces[fname], shade)
            if color[3] < 20:
                continue
            proj = [project(*p) for p in pts]
            avg_depth = sum(p[2] for p in proj) / 4.0
            polys.append((avg_depth, [(p[0], p[1]) for p in proj], color))

    polys.sort(key=lambda item: item[0])
    for _, pts2d, color in polys:
        draw.polygon(pts2d, fill=color)

    return img


def build_attachable_and_anim(
    short_id: str,
    geo_identifier: str,
    texture_rel_path: str,
    display: Dict[str, Any],
) -> Tuple[Dict[str, Any], Dict[str, Any]]:
    """Genera attachable y animation para posicionar el modelo 3D en mano y cabeza."""
    tp = display.get("thirdperson_righthand", {})
    fp = display.get("firstperson_righthand", {})
    tp_scale = tp.get("scale", [1.0, 1.0, 1.0])
    tp_rot = tp.get("rotation", [0.0, 0.0, 0.0])
    tp_trans = tp.get("translation", [0.0, 0.0, 0.0])

    fp_scale = fp.get("scale", [1.0, 1.0, 1.0])
    fp_rot = fp.get("rotation", [0.0, 0.0, 0.0])
    fp_trans = fp.get("translation", [0.0, 0.0, 0.0])

    anim_name = f"animation.thunder.{short_id}.hold"
    anim_fp_name = f"animation.thunder.{short_id}.first_person"

    animations = {
        "format_version": "1.8.0",
        "animations": {
            anim_name: {
                "loop": True,
                "bones": {
                    "item": {
                        "rotation": [round(-tp_rot[0], 3), round(tp_rot[1], 3), round(tp_rot[2], 3)],
                        "position": [round(tp_trans[0], 3), round(tp_trans[1], 3), round(tp_trans[2], 3)],
                        "scale": [round(tp_scale[0], 3), round(tp_scale[1], 3), round(tp_scale[2], 3)],
                    }
                },
            },
            anim_fp_name: {
                "loop": True,
                "bones": {
                    "item": {
                        "rotation": [round(-fp_rot[0], 3), round(fp_rot[1], 3), round(fp_rot[2], 3)],
                        "position": [round(fp_trans[0], 3), round(fp_trans[1], 3), round(fp_trans[2], 3)],
                        "scale": [round(fp_scale[0], 3), round(fp_scale[1], 3), round(fp_scale[2], 3)],
                    }
                },
            },
        },
    }

    attachable = {
        "format_version": "1.10.0",
        "minecraft:attachable": {
            "description": {
                "identifier": f"thunder:{short_id}",
                "materials": {"default": "entity_alphatest", "enchanted": "entity_alphatest_glint"},
                "textures": {"default": texture_rel_path, "enchanted": "textures/misc/enchanted_item_glint"},
                "geometry": {"default": geo_identifier},
                "animations": {
                    "hold": anim_name,
                    "first_person": anim_fp_name,
                },
                "scripts": {
                    "animate": [
                        {"first_person": "c.is_first_person"},
                        {"hold": "!c.is_first_person"},
                    ]
                },
                "render_controllers": ["controller.render.item_default"],
            }
        },
    }
    return attachable, animations


def convert_itemsadder_to_bedrock(zip_path: Path, cache_path: Path, out_dir: Path) -> Dict[str, Any]:
    reader = JavaPackReader(zip_path)
    cache_data = yaml.safe_load(cache_path.read_text(encoding="utf-8")) or {}

    pack_dir = out_dir / "bedrock_pack"
    mappings_dir = out_dir / "custom_mappings"
    for d in [
        pack_dir / "models" / "entity",
        pack_dir / "textures" / "entity",
        pack_dir / "textures" / "items",
        pack_dir / "attachables",
        pack_dir / "animations",
        mappings_dir,
    ]:
        d.mkdir(parents=True, exist_ok=True)

    item_texture_entries: Dict[str, Any] = {}
    geyser_mappings: Dict[str, List[Dict[str, Any]]] = {}
    report_items: List[Dict[str, Any]] = []
    warnings_all: List[str] = []

    overrides_cache: Dict[str, Dict[int, str]] = {}

    for material, items_map in cache_data.items():
        if not isinstance(items_map, dict):
            continue
        mat_key = f"minecraft:{material.lower()}"
        if material not in overrides_cache:
            overrides_cache[material] = reader.get_material_overrides(material)
        mat_overrides = overrides_cache[material]

        for full_id, cmd in items_map.items():
            if ":" not in full_id or full_id.startswith("__manually_handled"):
                continue
            ns, item_name = full_id.split(":", 1)
            if ns in EXCLUDED_NAMESPACES:
                continue

            short_id = sanitize_id(f"{ns}_{item_name}")
            model_ref = mat_overrides.get(int(cmd))
            if not model_ref:
                # Buscar en items JSON de 1.21.4+ (ia_auto)
                item_def_path = reader.resolve_namespaced_path(f"{ns}:ia_auto/{item_name}", "items", "json")
                if item_def_path:
                    item_def = reader.read_json(item_def_path)
                    if item_def and isinstance(item_def.get("model"), dict):
                        model_ref = item_def["model"].get("model")
            if not model_ref:
                # Fallback a convención ItemsAdder (ia_auto o subcarpeta de armadura)
                candidate = f"{ns}:item/ia_auto/{item_name}"
                if reader.resolve_namespaced_path(candidate, "models", "json"):
                    model_ref = candidate
                else:
                    for slot in ("_helmet", "_chestplate", "_leggings", "_boots"):
                        if item_name.endswith(slot):
                            base_n = item_name[: -len(slot)]
                            model_ref = f"{ns}:item/{base_n}/{slot[1:]}"
                            break
                    if not model_ref:
                        model_ref = candidate

            model_data = reader.resolve_model(model_ref)
            if not model_data:
                warnings_all.append(f"{full_id} (CMD {cmd} en {material}): modelo '{model_ref}' no encontrado en generated.zip.")
                continue

            elements = model_data.get("elements")
            icon_key = f"thunder_{short_id}"
            icon_rel = f"textures/items/{icon_key}"

            if elements:
                # Modelo 3D
                geo_id = f"geometry.thunder.{short_id}"
                geo_json, atlas_img, tex_rects, mod_warns = convert_model_to_bedrock_geo(geo_id, model_data, reader)
                for w in mod_warns:
                    warnings_all.append(f"{full_id}: {w}")

                tex_rel = f"textures/entity/thunder_{short_id}"
                atlas_img.save(pack_dir / f"{tex_rel}.png")
                (pack_dir / "models" / "entity" / f"thunder_{short_id}.geo.json").write_text(
                    json.dumps(geo_json, indent=2), encoding="utf-8"
                )

                attachable, animations = build_attachable_and_anim(
                    short_id, geo_id, tex_rel, model_data.get("display", {})
                )
                (pack_dir / "attachables" / f"thunder_{short_id}.attachable.json").write_text(
                    json.dumps(attachable, indent=2), encoding="utf-8"
                )
                (pack_dir / "animations" / f"thunder_{short_id}.animation.json").write_text(
                    json.dumps(animations, indent=2), encoding="utf-8"
                )

                # Icono 2D isométrico auto-renderizado para el inventario Bedrock
                icon_img = render_isometric_icon(model_data, atlas_img, tex_rects, reader)
                icon_img.save(pack_dir / f"{icon_rel}.png")
                kind = "3D"
            else:
                # Ítem 2D plano (generated / handheld)
                textures_map = model_data.get("textures", {})
                layer0 = reader.resolve_texture_var("#layer0", textures_map) or reader.resolve_texture_var("#0", textures_map)
                if not layer0 and textures_map:
                    first_val = next(iter(textures_map.values()))
                    layer0 = reader.resolve_texture_var(first_val, textures_map) or first_val
                tex_img = reader.read_texture(layer0) if layer0 else None
                if not tex_img:
                    warnings_all.append(f"{full_id}: textura 2D '{layer0}' no encontrada.")
                    continue
                tex_img.save(pack_dir / f"{icon_rel}.png")
                kind = "2D"

            item_texture_entries[icon_key] = {"textures": icon_rel}

            mapping_entry: Dict[str, Any] = {
                "name": f"thunder_{short_id}",
                "allow_offhand": True,
                "icon": icon_key,
                "custom_model_data": int(cmd),
                "display_name": item_name.replace("_", " ").title(),
            }
            if "head" in model_data.get("display", {}):
                mapping_entry["hat"] = True

            geyser_mappings.setdefault(mat_key, []).append(mapping_entry)
            report_items.append({
                "id": full_id,
                "material": mat_key,
                "custom_model_data": int(cmd),
                "type": kind,
                "model_ref": model_ref,
            })

    # manifest.json y item_texture.json
    manifest = {
        "format_version": 2,
        "header": {
            "name": "ThunderMC Pruebas Bedrock Pack",
            "description": "Modelos 3D y texturas convertidos desde ItemsAdder Java 1.21.11",
            "uuid": deterministic_uuid("thundermc-pruebas-bedrock-header-v1"),
            "version": [1, 0, 0],
            "min_engine_version": [1, 20, 0],
        },
        "modules": [
            {
                "type": "resources",
                "uuid": deterministic_uuid("thundermc-pruebas-bedrock-module-v1"),
                "version": [1, 0, 0],
            }
        ],
    }
    (pack_dir / "manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")

    item_texture_json = {
        "resource_pack_name": "thundermc_pruebas",
        "texture_name": "atlas.items",
        "texture_data": item_texture_entries,
    }
    (pack_dir / "textures" / "item_texture.json").write_text(
        json.dumps(item_texture_json, indent=2), encoding="utf-8"
    )

    # Empaquetar .mcpack
    mcpack_path = out_dir / "ThunderPruebas_Bedrock.mcpack"
    with zipfile.ZipFile(mcpack_path, "w", zipfile.ZIP_DEFLATED) as zf:
        for file_path in pack_dir.rglob("*"):
            if file_path.is_file():
                zf.write(file_path, file_path.relative_to(pack_dir))

    # Guardar Geyser custom_mappings
    mappings_doc = {"format_version": 1, "items": geyser_mappings}
    mappings_file = mappings_dir / "thunder_itemsadder.json"
    mappings_file.write_text(json.dumps(mappings_doc, indent=2), encoding="utf-8")

    summary = {
        "total_converted": len(report_items),
        "models_3d": sum(1 for r in report_items if r["type"] == "3D"),
        "items_2d": sum(1 for r in report_items if r["type"] == "2D"),
        "warnings_count": len(warnings_all),
        "mcpack_path": str(mcpack_path),
        "mappings_path": str(mappings_file),
        "items": report_items,
        "warnings": warnings_all[:50],
    }
    (out_dir / "conversion_report.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    return summary


def main() -> None:
    base_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description="Conversor ItemsAdder Java -> Bedrock (.mcpack + Geyser mappings)")
    parser.add_argument("--zip", type=Path, default=base_dir / "input" / "generated.zip")
    parser.add_argument("--cache", type=Path, default=base_dir / "input" / "items_ids_cache.yml")
    parser.add_argument("--out", type=Path, default=Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\bedrock_converter"))
    args = parser.parse_args()

    summary = convert_itemsadder_to_bedrock(args.zip, args.cache, args.out)
    print(f"Convertidos: {summary['total_converted']} (3D: {summary['models_3d']}, 2D: {summary['items_2d']})")
    print(f"Advertencias: {summary['warnings_count']}")
    print(f"MCPack: {summary['mcpack_path']}")
    print(f"Geyser Mappings: {summary['mappings_path']}")


if __name__ == "__main__":
    main()

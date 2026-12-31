"""
Renderizador 3D de estudio en software (numpy + Pillow) para generar thumbnails PNG 512x512
transparentes estilo Blockbench Workshop con z-buffer por pixel, texturas pixel-art UV reales,
iluminacion direccional de 3 puntos y auto-encuadre perfecto.
Soporta Java Block/Item JSON (ItemsAdder) y .bbmodel 4.x/5.0 (ModelEngine R4).
"""
from __future__ import annotations

import base64
import io
import json
import math
from pathlib import Path
from typing import Any

import numpy as np
from PIL import Image, ImageFilter


def _rot_matrix_euler_xyz(rx_deg: float, ry_deg: float, rz_deg: float) -> np.ndarray:
    rx, ry, rz = math.radians(rx_deg), math.radians(ry_deg), math.radians(rz_deg)
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    mx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]], dtype=np.float64)
    my = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]], dtype=np.float64)
    mz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]], dtype=np.float64)
    # Blockbench / Three.js ZYX intrinsic == mz @ my @ mx
    return mz @ my @ mx


def _rot_matrix_axis(axis: str, angle_deg: float) -> np.ndarray:
    a = math.radians(angle_deg)
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        return np.array([[1, 0, 0], [0, c, -s], [0, s, c]], dtype=np.float64)
    if axis == "y":
        return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]], dtype=np.float64)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]], dtype=np.float64)


def _apply_transform(pts: np.ndarray, mat: np.ndarray, origin: np.ndarray) -> np.ndarray:
    return (pts - origin) @ mat.T + origin


def _load_rgba_array(raw_bytes: bytes) -> np.ndarray:
    im = Image.open(io.BytesIO(raw_bytes)).convert("RGBA")
    return np.asarray(im, dtype=np.uint8)


def _collect_bone_transforms(bb: dict[str, Any]) -> dict[str, list[tuple[np.ndarray, np.ndarray]]]:
    """Construye la cadena de transformaciones (R, origin) desde el nodo raiz hasta cada element UUID."""
    groups_by_uuid = {g["uuid"]: g for g in bb.get("groups", []) if isinstance(g, dict) and "uuid" in g}
    chain_by_elem: dict[str, list[tuple[np.ndarray, np.ndarray]]] = {}

    def walk(nodes: list[Any], chain: list[tuple[np.ndarray, np.ndarray]]) -> None:
        for n in nodes:
            if isinstance(n, str):
                chain_by_elem[n] = list(chain)
            elif isinstance(n, dict):
                g = groups_by_uuid.get(n.get("uuid"), n)
                if g.get("visibility") is False or g.get("export") is False:
                    continue
                rot = g.get("rotation") or [0, 0, 0]
                orig = np.array(g.get("origin") or [0, 0, 0], dtype=np.float64)
                next_chain = list(chain)
                if any(abs(float(a)) > 1e-5 for a in rot):
                    next_chain.append((_rot_matrix_euler_xyz(float(rot[0]), float(rot[1]), float(rot[2])), orig))
                walk(n.get("children", []), next_chain)

    walk(bb.get("outliner", []), [])
    return chain_by_elem


def _uv_corners(uv: list[float], rot_deg: int) -> list[tuple[float, float]]:
    u1, v1, u2, v2 = [float(x) for x in uv]
    corners = [(u1, v1), (u2, v1), (u2, v2), (u1, v2)]
    steps = (int(rot_deg) // 90) % 4
    if steps:
        corners = corners[-steps:] + corners[:-steps]
    return corners


def _build_scene_quads(
    model_json: dict[str, Any],
    is_bbmodel: bool,
    textures_bytes: dict[str, bytes] | None = None,
) -> tuple[list[dict[str, Any]], list[tuple[np.ndarray, float, float]]]:
    """Devuelve (quads, textures) donde cada texture es (rgba_array, uv_w, uv_h)."""
    textures: list[tuple[np.ndarray, float, float]] = []
    tex_index_map: dict[str, int] = {}

    if is_bbmodel:
        for idx, t in enumerate(model_json.get("textures", [])):
            src = t.get("source", "")
            if src.startswith("data:image/png;base64,"):
                arr = _load_rgba_array(base64.b64decode(src.split(",", 1)[1]))
                uvw = float(t.get("uv_width") or arr.shape[1])
                uvh = float(t.get("uv_height") or arr.shape[0])
                # Para texturas animadas en strips verticales (height > uv_h), usar frame 0
                if arr.shape[0] > int(uvh) and arr.shape[0] % int(uvh) == 0:
                    arr = arr[: int(uvh), :, :]
                textures.append((arr, uvw, uvh))
                tex_index_map[str(idx)] = len(textures) - 1
    else:
        tex_map = model_json.get("textures", {})
        provided = textures_bytes or {}
        for k, ref in tex_map.items():
            if k == "particle":
                continue
            stem = str(ref).split("/")[-1]
            raw = provided.get(stem) or (next(iter(provided.values())) if provided else None)
            if raw:
                arr = _load_rgba_array(raw)
                # Si es tira animada (h > w y multiplo de w), recortar al primer frame cuadrado
                if arr.shape[0] > arr.shape[1] and arr.shape[0] % arr.shape[1] == 0:
                    arr = arr[: arr.shape[1], :, :]
                textures.append((arr, 16.0, 16.0))
                tex_index_map[str(k)] = len(textures) - 1

    if not textures:
        fallback = np.full((16, 16, 4), [180, 185, 195, 255], dtype=np.uint8)
        textures.append((fallback, 16.0, 16.0))
        tex_index_map["0"] = 0

    bone_chains = _collect_bone_transforms(model_json) if is_bbmodel else {}

    quads: list[dict[str, Any]] = []
    for el in model_json.get("elements", []):
        if is_bbmodel and (el.get("export") is False or el.get("visibility") is False):
            continue
        if "from" not in el or "to" not in el:
            continue
        x0, y0, z0 = [float(c) for c in el["from"]]
        x1, y1, z1 = [float(c) for c in el["to"]]
        infl = float(el.get("inflate") or 0.0)
        if abs(infl) > 1e-6:
            x0, x1 = (min(x0, x1) - infl, max(x0, x1) + infl)
            y0, y1 = (min(y0, y1) - infl, max(y0, y1) + infl)
            z0, z1 = (min(z0, z1) - infl, max(z0, z1) + infl)

        face_verts = {
            "north": np.array([[x1, y1, z0], [x0, y1, z0], [x0, y0, z0], [x1, y0, z0]], dtype=np.float64),
            "south": np.array([[x0, y1, z1], [x1, y1, z1], [x1, y0, z1], [x0, y0, z1]], dtype=np.float64),
            "west":  np.array([[x0, y1, z0], [x0, y1, z1], [x0, y0, z1], [x0, y0, z0]], dtype=np.float64),
            "east":  np.array([[x1, y1, z1], [x1, y1, z0], [x1, y0, z0], [x1, y0, z1]], dtype=np.float64),
            "up":    np.array([[x0, y1, z0], [x1, y1, z0], [x1, y1, z1], [x0, y1, z1]], dtype=np.float64),
            "down":  np.array([[x0, y0, z1], [x1, y0, z1], [x1, y0, z0], [x0, y0, z0]], dtype=np.float64),
        }

        el_rot_mat = None
        el_orig = np.array(el.get("origin") or [0, 0, 0], dtype=np.float64)
        if is_bbmodel:
            rot = el.get("rotation")
            if isinstance(rot, list) and any(abs(float(a)) > 1e-5 for a in rot):
                el_rot_mat = _rot_matrix_euler_xyz(float(rot[0]), float(rot[1]), float(rot[2]))
        else:
            rot = el.get("rotation")
            if isinstance(rot, dict) and abs(float(rot.get("angle") or 0)) > 1e-5:
                el_rot_mat = _rot_matrix_axis(str(rot.get("axis", "y")), float(rot["angle"]))
                el_orig = np.array(rot.get("origin") or [8, 8, 8], dtype=np.float64)

        bchain = bone_chains.get(el.get("uuid", ""), [])
        faces = el.get("faces", {})

        for fn, pts in face_verts.items():
            fdata = faces.get(fn)
            if not fdata:
                continue
            tref = fdata.get("texture")
            if tref is None:
                continue
            if isinstance(tref, str) and tref.startswith("#"):
                tkey = tref[1:]
            else:
                tkey = str(tref)
            ti = tex_index_map.get(tkey, 0)
            uv = fdata.get("uv")
            if not uv or len(uv) < 4:
                continue
            if abs(float(uv[2]) - float(uv[0])) < 1e-6 or abs(float(uv[3]) - float(uv[1])) < 1e-6:
                continue

            v = pts.copy()
            if el_rot_mat is not None:
                v = _apply_transform(v, el_rot_mat, el_orig)
            # Aplicar cadena de huesos desde el hijo hacia la raiz
            for bmat, borig in reversed(bchain):
                v = _apply_transform(v, bmat, borig)

            # Normal de la cara para iluminacion direccional
            e1 = v[1] - v[0]
            e2 = v[3] - v[0]
            norm = np.cross(e1, e2)
            nlen = float(np.linalg.norm(norm))
            if nlen < 1e-8:
                continue
            norm /= nlen

            uvc = _uv_corners(uv, int(fdata.get("rotation") or 0))
            quads.append({
                "pts": v,
                "uv": uvc,
                "ti": ti,
                "norm": norm,
                "emissive": int(el.get("light_emission") or 0) >= 12 or el.get("shade") is False,
            })

    return quads, textures


def _rasterize_triangle(
    color_buf: np.ndarray,
    z_buf: np.ndarray,
    p0: np.ndarray, p1: np.ndarray, p2: np.ndarray,
    uv0: tuple[float, float], uv1: tuple[float, float], uv2: tuple[float, float],
    tex_arr: np.ndarray,
    uv_w: float,
    uv_h: float,
    shade: float,
) -> None:
    H, W = z_buf.shape
    min_x = max(0, int(math.floor(min(p0[0], p1[0], p2[0]))))
    max_x = min(W - 1, int(math.ceil(max(p0[0], p1[0], p2[0]))))
    min_y = max(0, int(math.floor(min(p0[1], p1[1], p2[1]))))
    max_y = min(H - 1, int(math.ceil(max(p0[1], p1[1], p2[1]))))
    if min_x > max_x or min_y > max_y:
        return

    denom = (p1[1] - p2[1]) * (p0[0] - p2[0]) + (p2[0] - p1[0]) * (p0[1] - p2[1])
    if abs(denom) < 1e-6:
        return
    inv_d = 1.0 / denom

    xs = np.arange(min_x, max_x + 1, dtype=np.float64) + 0.5
    ys = np.arange(min_y, max_y + 1, dtype=np.float64) + 0.5
    gx, gy = np.meshgrid(xs, ys)

    w0 = ((p1[1] - p2[1]) * (gx - p2[0]) + (p2[0] - p1[0]) * (gy - p2[1])) * inv_d
    w1 = ((p2[1] - p0[1]) * (gx - p2[0]) + (p0[0] - p2[0]) * (gy - p2[1])) * inv_d
    w2 = 1.0 - w0 - w1

    eps = -1e-4
    mask = (w0 >= eps) & (w1 >= eps) & (w2 >= eps)
    if not np.any(mask):
        return

    z = w0 * p0[2] + w1 * p1[2] + w2 * p2[2]
    z_slice = z_buf[min_y : max_y + 1, min_x : max_x + 1]
    vis = mask & (z > z_slice)
    if not np.any(vis):
        return

    u = (w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]) * (tex_arr.shape[1] / uv_w)
    v = (w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]) * (tex_arr.shape[0] / uv_h)

    tx = np.clip(np.floor(u).astype(np.int32), 0, tex_arr.shape[1] - 1)
    ty = np.clip(np.floor(v).astype(np.int32), 0, tex_arr.shape[0] - 1)

    sampled = tex_arr[ty, tx]  # (bh, bw, 4)
    opaque = vis & (sampled[:, :, 3] > 24)
    if not np.any(opaque):
        return

    z_slice[opaque] = z[opaque]
    c_slice = color_buf[min_y : max_y + 1, min_x : max_x + 1]
    rgb = np.clip(sampled[:, :, :3].astype(np.float32) * shade, 0, 255).astype(np.uint8)
    out_rgba = np.empty_like(sampled)
    out_rgba[:, :, :3] = rgb
    out_rgba[:, :, 3] = sampled[:, :, 3]
    c_slice[opaque] = out_rgba[opaque]


def render_model_thumbnail_png(
    model_json: dict[str, Any],
    is_bbmodel: bool,
    textures_bytes: dict[str, bytes] | None = None,
    size: int = 512,
    yaw_deg: float = 148.0,
    pitch_deg: float = 20.0,
) -> bytes:
    """Renderiza un PNG RGBA transparente de alta nitidez (con sombra suave de estudio) listo para el stage Workshop."""
    quads, textures = _build_scene_quads(model_json, is_bbmodel, textures_bytes)
    if not quads:
        img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        buf = io.BytesIO()
        img.save(buf, "PNG", optimize=True)
        return buf.getvalue()

    all_pts = np.vstack([q["pts"] for q in quads])
    min_b = all_pts.min(axis=0)
    max_b = all_pts.max(axis=0)
    center = (min_b + max_b) * 0.5
    spans = max_b - min_b

    # Elegir angulo optimo segun formato/proporcion:
    # - ModelEngine (.bbmodel): frente suele mirar a -Z -> yaw ~146deg, pitch +20deg (vista 3/4 frontal superior)
    # - Armas ItemsAdder (plano en YZ): yaw ~54deg, pitch +16deg (muestra perfil completo + volumen)
    if is_bbmodel:
        yaw_deg = 146.0
        pitch_deg = 20.0
    elif spans[2] > spans[0] * 2.0:
        yaw_deg = 54.0
        pitch_deg = 16.0
    else:
        yaw_deg = 38.0
        pitch_deg = 20.0

    # Rotacion de camara (yaw en Y, pitch en X)
    cy, sy = math.cos(math.radians(yaw_deg)), math.sin(math.radians(yaw_deg))
    cp, sp = math.cos(math.radians(pitch_deg)), math.sin(math.radians(pitch_deg))
    cam_y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]], dtype=np.float64)
    cam_x = np.array([[1, 0, 0], [0, cp, -sp], [0, sp, cp]], dtype=np.float64)
    cam_mat = cam_x @ cam_y

    # Proyectar vertices para auto-encuadre exacto
    centered = all_pts - center
    cam_pts = centered @ cam_mat.T
    max_extent = float(np.max(np.linalg.norm(centered, axis=1))) or 8.0
    cam_dist = max_extent * 4.2

    persp = cam_dist / np.maximum(0.5, cam_dist - cam_pts[:, 2])
    px_raw = cam_pts[:, 0] * persp
    py_raw = -cam_pts[:, 1] * persp

    min_px, max_px = float(px_raw.min()), float(px_raw.max())
    min_py, max_py = float(py_raw.min()), float(py_raw.max())
    w_span = max(1e-4, max_px - min_px)
    h_span = max(1e-4, max_py - min_py)

    # Renderizamos a size x size (512x512) con 80% de ocupacion limpia
    pad = size * 0.10
    usable = size - 2 * pad
    scale = min(usable / w_span, usable / h_span)
    ox = size * 0.5 - ((min_px + max_px) * 0.5) * scale
    oy = size * 0.48 - ((min_py + max_py) * 0.5) * scale

    color_buf = np.zeros((size, size, 4), dtype=np.uint8)
    z_buf = np.full((size, size), -1e12, dtype=np.float64)

    # Luz principal de estudio (arriba-derecha-frente) + luz de relleno
    light_dir = np.array([0.45, 0.78, 0.44], dtype=np.float64)
    light_dir /= np.linalg.norm(light_dir)

    for q in quads:
        pts_c = (q["pts"] - center) @ cam_mat.T
        n_cam = q["norm"] @ cam_mat.T
        # Iluminacion suave estilo Blockbench (nunca caras negras)
        if q["emissive"]:
            shade = 1.08
        else:
            ndotl = abs(float(np.dot(n_cam, light_dir)))
            up_boost = 0.08 if n_cam[1] > 0.35 else (-0.06 if n_cam[1] < -0.35 else 0.0)
            shade = max(0.62, min(1.08, 0.66 + 0.38 * ndotl + up_boost))

        p_f = cam_dist / np.maximum(0.5, cam_dist - pts_c[:, 2])
        scr = np.empty((4, 3), dtype=np.float64)
        scr[:, 0] = pts_c[:, 0] * p_f * scale + ox
        scr[:, 1] = -pts_c[:, 1] * p_f * scale + oy
        scr[:, 2] = pts_c[:, 2]

        tex_arr, uvw, uvh = textures[q["ti"]]
        u0, u1, u2, u3 = q["uv"]
        _rasterize_triangle(color_buf, z_buf, scr[0], scr[1], scr[2], u0, u1, u2, tex_arr, uvw, uvh, shade)
        _rasterize_triangle(color_buf, z_buf, scr[0], scr[2], scr[3], u0, u2, u3, tex_arr, uvw, uvh, shade)

    fg = Image.fromarray(color_buf, "RGBA")

    # Anadir sombra de contacto suave bajo el modelo (efecto flotante Workshop)
    bbox = fg.getbbox()
    if bbox:
        shadow_layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        bw = max(40, bbox[2] - bbox[0])
        sh_w = int(bw * 0.72)
        sh_h = max(14, int(size * 0.055))
        cx_s = (bbox[0] + bbox[2]) // 2
        cy_s = min(size - sh_h - 6, bbox[3] + 4)
        from PIL import ImageDraw
        sd = ImageDraw.Draw(shadow_layer)
        sd.ellipse([cx_s - sh_w // 2, cy_s - sh_h // 2, cx_s + sh_w // 2, cy_s + sh_h // 2], fill=(0, 0, 0, 115))
        shadow_layer = shadow_layer.filter(ImageFilter.GaussianBlur(radius=14))
        fg = Image.alpha_composite(shadow_layer, fg)

    buf = io.BytesIO()
    fg.save(buf, "PNG", optimize=True)
    return buf.getvalue()


def generate_and_cache_thumb(model_dir: Path, model_file: str, target: str, textures_rel: list[str], models_root: Path) -> Path:
    """Genera y guarda thumb.png en model_dir si no existe (o lo sobrescribe)."""
    model_path = (model_dir / model_file).resolve()
    model_json = json.loads(model_path.read_text(encoding="utf-8", errors="replace"))
    is_bb = model_path.suffix.lower() == ".bbmodel"

    # Resolver herencia parent para variantes ItemsAdder (ej. dwarven_rifle_ruby)
    if not is_bb and "elements" not in model_json and "parent" in model_json:
        parent_stem = str(model_json["parent"]).split("/")[-1]
        for cand in [model_path.parent / f"{parent_stem}.json", *list(models_root.rglob(f"{parent_stem}.json"))]:
            if cand.is_file():
                try:
                    pjson = json.loads(cand.read_text(encoding="utf-8"))
                    if "elements" in pjson:
                        merged = dict(pjson)
                        merged["textures"] = {**pjson.get("textures", {}), **model_json.get("textures", {})}
                        model_json = merged
                        break
                except Exception:
                    pass

    tex_bytes: dict[str, bytes] = {}
    if not is_bb:
        for rel in textures_rel:
            tp = (model_dir / rel).resolve()
            if tp.is_file():
                tex_bytes[tp.stem] = tp.read_bytes()
        # Fallback: buscar PNGs en model_dir si textures_rel estuviera vacio
        if not tex_bytes:
            for tp in model_dir.rglob("*.png"):
                if tp.name != "thumb.png":
                    tex_bytes[tp.stem] = tp.read_bytes()

    png = render_model_thumbnail_png(model_json, is_bbmodel=is_bb, textures_bytes=tex_bytes, size=512)
    out = model_dir / "thumb.png"
    out.write_bytes(png)
    return out

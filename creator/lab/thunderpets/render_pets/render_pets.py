"""
ThunderPets Offline Renderer (config.yml -> Animated Transparent WebP)
Reads ThunderPets config.yml, fetches Minecraft 1.21.4 textures & head skins,
constructs the exact Small ArmorStand geometry (head 0.75x, body/arms 0.5x),
applies leather tint + ArmorTrim palettes, extrudes held items, and simulates
the exact sinusoidal bobbing and particle physics from PetInstance.java.
"""

import argparse
import base64
import io
import json
import math
import os
from pathlib import Path
import random
import requests
import numpy as np
from PIL import Image
import yaml

MC_ASSETS_BASE = "https://raw.githubusercontent.com/InventivetalentDev/minecraft-assets/1.21.4/assets/minecraft/textures"
DEFAULT_PLAYER_SKIN_URL = f"{MC_ASSETS_BASE}/entity/player/wide/steve.png"

SCRIPT_DIR = Path(__file__).resolve().parent
DEFAULT_CONFIG = SCRIPT_DIR.parent / "src" / "main" / "resources" / "config.yml"
DEFAULT_OUT = SCRIPT_DIR.parents[2] / "output" / "renders" / "pets"
CACHE_DIR = SCRIPT_DIR / "cache"


def fetch_image(url: str, cache_name: str) -> Image.Image:
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    cache_path = CACHE_DIR / cache_name
    if cache_path.exists():
        return Image.open(cache_path).convert("RGBA")
    resp = requests.get(url, timeout=15)
    resp.raise_for_status()
    img = Image.open(io.BytesIO(resp.content)).convert("RGBA")
    img.save(cache_path)
    return img


def decode_head_texture_url(head_texture: str) -> str:
    if not head_texture or head_texture == "PLAYER_SKIN":
        return DEFAULT_PLAYER_SKIN_URL
    raw = base64.b64decode(head_texture).decode("utf-8")
    data = json.loads(raw)
    return data["textures"]["SKIN"]["url"]


def hex_to_rgb(hex_str: str) -> tuple[int, int, int]:
    h = hex_str.lstrip("#")
    return tuple(int(h[i:i+2], 16) for i in (0, 2, 4))


def tint_image(img: Image.Image, rgb: tuple[int, int, int]) -> Image.Image:
    arr = np.array(img, dtype=np.float32)
    arr[..., 0] = arr[..., 0] * (rgb[0] / 255.0)
    arr[..., 1] = arr[..., 1] * (rgb[1] / 255.0)
    arr[..., 2] = arr[..., 2] * (rgb[2] / 255.0)
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA")


def build_armor_texture(chest_cfg: dict) -> Image.Image:
    mat = (chest_cfg.get("material") or "LEATHER_CHESTPLATE").upper()
    if mat == "GOLDEN_CHESTPLATE":
        base = fetch_image(f"{MC_ASSETS_BASE}/entity/equipment/humanoid/gold.png", "armor_gold.png")
    elif mat == "IRON_CHESTPLATE":
        base = fetch_image(f"{MC_ASSETS_BASE}/entity/equipment/humanoid/iron.png", "armor_iron.png")
    elif mat == "DIAMOND_CHESTPLATE":
        base = fetch_image(f"{MC_ASSETS_BASE}/entity/equipment/humanoid/diamond.png", "armor_diamond.png")
    elif mat == "NETHERITE_CHESTPLATE":
        base = fetch_image(f"{MC_ASSETS_BASE}/entity/equipment/humanoid/netherite.png", "armor_netherite.png")
    else:
        base = fetch_image(f"{MC_ASSETS_BASE}/entity/equipment/humanoid/leather.png", "armor_leather.png")
        color_hex = chest_cfg.get("color")
        if color_hex:
            base = tint_image(base, hex_to_rgb(color_hex))
        overlay = fetch_image(f"{MC_ASSETS_BASE}/entity/equipment/humanoid/leather_overlay.png", "armor_leather_overlay.png")
        base = Image.alpha_composite(base, overlay)

    trim_pattern = chest_cfg.get("trim-pattern")
    trim_material = chest_cfg.get("trim-material")
    if trim_pattern and trim_material:
        pat_l = trim_pattern.lower()
        mat_l = trim_material.lower()
        trim_mask = fetch_image(f"{MC_ASSETS_BASE}/trims/entity/humanoid/{pat_l}.png", f"trim_{pat_l}.png")
        base_pal = fetch_image(f"{MC_ASSETS_BASE}/trims/color_palettes/trim_palette.png", "trim_palette.png")
        mat_pal = fetch_image(f"{MC_ASSETS_BASE}/trims/color_palettes/{mat_l}.png", f"trim_pal_{mat_l}.png")

        base_colors = np.array(base_pal)[0, :, :3]
        mat_colors = np.array(mat_pal)[0, :, :3]
        trim_arr = np.array(trim_mask)
        out_trim = np.zeros_like(trim_arr)

        for i in range(min(len(base_colors), len(mat_colors))):
            mask = (
                (trim_arr[..., 0] == base_colors[i][0]) &
                (trim_arr[..., 1] == base_colors[i][1]) &
                (trim_arr[..., 2] == base_colors[i][2]) &
                (trim_arr[..., 3] > 0)
            )
            out_trim[mask, 0] = mat_colors[i][0]
            out_trim[mask, 1] = mat_colors[i][1]
            out_trim[mask, 2] = mat_colors[i][2]
            out_trim[mask, 3] = trim_arr[mask, 3]

        base = Image.alpha_composite(base, Image.fromarray(out_trim, "RGBA"))

    return base


# --- 3D Software Rasterizer (Nearest-Neighbor Pixel-Art + Z-Buffer) ---

def rot_x(a: float) -> np.ndarray:
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]], dtype=np.float32)


def rot_y(a: float) -> np.ndarray:
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]], dtype=np.float32)


def rot_z(a: float) -> np.ndarray:
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]], dtype=np.float32)


class Quad3D:
    def __init__(self, p0, p1, p2, p3, tex_arr: np.ndarray, u0, v0, u1, v1, shade=1.0):
        # p0: top-left, p1: top-right, p2: bottom-right, p3: bottom-left
        self.pts = np.array([p0, p1, p2, p3], dtype=np.float32)
        self.tex = tex_arr  # (H, W, 4)
        self.uv_rect = (u0, v0, u1, v1)  # pixel coords in tex_arr
        self.shade = shade


def make_box_quads(size_xyz, center_xyz, tex_arr: np.ndarray, face_uvs: dict,
                   rot_mat: np.ndarray = None, pivot=(0, 0, 0)) -> list[Quad3D]:
    sx, sy, sz = size_xyz[0] / 2.0, size_xyz[1] / 2.0, size_xyz[2] / 2.0
    cx, cy, cz = center_xyz
    # 8 corners in local space
    # Front (+Z), Back (-Z), Right (-X), Left (+X), Top (+Y), Bottom (-Y)
    faces = {
        "front":  ([[-sx,  sy,  sz], [ sx,  sy,  sz], [ sx, -sy,  sz], [-sx, -sy,  sz]], 1.00),
        "back":   ([[ sx,  sy, -sz], [-sx,  sy, -sz], [-sx, -sy, -sz], [ sx, -sy, -sz]], 0.80),
        "left":   ([[ sx,  sy,  sz], [ sx,  sy, -sz], [ sx, -sy, -sz], [ sx, -sy,  sz]], 0.88),
        "right":  ([[-sx,  sy, -sz], [-sx,  sy,  sz], [-sx, -sy,  sz], [-sx, -sy, -sz]], 0.78),
        "top":    ([[-sx,  sy, -sz], [ sx,  sy, -sz], [ sx,  sy,  sz], [-sx,  sy,  sz]], 1.06),
        "bottom": ([[-sx, -sy,  sz], [ sx, -sy,  sz], [ sx, -sy, -sz], [-sx, -sy, -sz]], 0.65),
    }
    quads = []
    px, py, pz = pivot
    for fname, (pts, shade) in faces.items():
        if fname not in face_uvs:
            continue
        u0, v0, u1, v1 = face_uvs[fname]
        arr = np.array(pts, dtype=np.float32)
        arr[:, 0] += cx
        arr[:, 1] += cy
        arr[:, 2] += cz
        if rot_mat is not None:
            arr -= np.array([px, py, pz], dtype=np.float32)
            arr = arr @ rot_mat.T
            arr += np.array([px, py, pz], dtype=np.float32)
        quads.append(Quad3D(arr[0], arr[1], arr[2], arr[3], tex_arr, u0, v0, u1, v1, shade))
    return quads


def make_extruded_item_quads(item_img: Image.Image, scale: float, offset_xyz, rot_mat: np.ndarray) -> list[Quad3D]:
    arr = np.array(item_img, dtype=np.uint8)
    h, w, _ = arr.shape
    quads = []
    ox, oy, oz = offset_xyz
    thickness = 1.0 * scale

    # Front and back full quad + per-pixel side faces for clean voxel silhouette
    half_w = (w * scale) / 2.0
    half_h = (h * scale) / 2.0

    def xform(pts):
        p = np.array(pts, dtype=np.float32)
        p = p @ rot_mat.T
        p[:, 0] += ox
        p[:, 1] += oy
        p[:, 2] += oz
        return p

    # Front (+Z) & Back (-Z)
    f_pts = xform([[-half_w, half_h, thickness/2], [half_w, half_h, thickness/2],
                   [half_w, -half_h, thickness/2], [-half_w, -half_h, thickness/2]])
    quads.append(Quad3D(f_pts[0], f_pts[1], f_pts[2], f_pts[3], arr, 0, 0, w, h, 1.0))

    b_pts = xform([[half_w, half_h, -thickness/2], [-half_w, half_h, -thickness/2],
                   [-half_w, -half_h, -thickness/2], [half_w, -half_h, -thickness/2]])
    quads.append(Quad3D(b_pts[0], b_pts[1], b_pts[2], b_pts[3], arr, w, 0, 0, h, 0.82))

    # Extruded edges
    for py in range(h):
        for px in range(w):
            if arr[py, px, 3] < 128:
                continue
            x0 = -half_w + px * scale
            x1 = x0 + scale
            y1 = half_h - py * scale
            y0 = y1 - scale
            if py == 0 or arr[py - 1, px, 3] < 128:
                pts = xform([[x0, y1, -thickness/2], [x1, y1, -thickness/2], [x1, y1, thickness/2], [x0, y1, thickness/2]])
                quads.append(Quad3D(pts[0], pts[1], pts[2], pts[3], arr, px, py, px+1, py+1, 1.05))
            if py == h - 1 or arr[py + 1, px, 3] < 128:
                pts = xform([[x0, y0, thickness/2], [x1, y0, thickness/2], [x1, y0, -thickness/2], [x0, y0, -thickness/2]])
                quads.append(Quad3D(pts[0], pts[1], pts[2], pts[3], arr, px, py, px+1, py+1, 0.65))
            if px == 0 or arr[py, px - 1, 3] < 128:
                pts = xform([[x0, y1, -thickness/2], [x0, y1, thickness/2], [x0, y0, thickness/2], [x0, y0, -thickness/2]])
                quads.append(Quad3D(pts[0], pts[1], pts[2], pts[3], arr, px, py, px+1, py+1, 0.78))
            if px == w - 1 or arr[py, px + 1, 3] < 128:
                pts = xform([[x1, y1, thickness/2], [x1, y1, -thickness/2], [x1, y0, -thickness/2], [x1, y0, thickness/2]])
                quads.append(Quad3D(pts[0], pts[1], pts[2], pts[3], arr, px, py, px+1, py+1, 0.88))
    return quads


def build_pet_quads(pet_cfg: dict) -> list[Quad3D]:
    quads: list[Quad3D] = []

    # 1. Head (64x64 skin), Small ArmorStand head scale = 0.75 -> 8*0.75 = 6.0 units
    head_url = decode_head_texture_url(pet_cfg.get("head-texture", ""))
    head_img = fetch_image(head_url, f"head_{pet_cfg['id']}.png")
    head_arr = np.array(head_img, dtype=np.uint8)

    head_uvs = {
        "front":  (8, 8, 16, 16),
        "back":   (24, 8, 32, 16),
        "right":  (0, 8, 8, 16),
        "left":   (16, 8, 24, 16),
        "top":    (8, 0, 16, 8),
        "bottom": (16, 0, 24, 8),
    }
    hat_uvs = {
        "front":  (40, 8, 48, 16),
        "back":   (56, 8, 64, 16),
        "right":  (32, 8, 40, 16),
        "left":   (48, 8, 56, 16),
        "top":    (40, 0, 48, 8),
        "bottom": (48, 0, 56, 8),
    }

    # Torso center at y=0, height=6 (from -3 to +3). Head sits on top at y=+3..+9 -> center y=+6
    quads.extend(make_box_quads((6.0, 6.0, 6.0), (0.0, 6.0, 0.0), head_arr, head_uvs))
    quads.extend(make_box_quads((6.5, 6.5, 6.5), (0.0, 6.0, 0.0), head_arr, hat_uvs))

    # 2. Half-body chestplate + arms (ArmorStand Small body scale = 0.5 -> torso 4.5x6.5x2.5)
    if pet_cfg.get("type", "HALF_BODY") == "HALF_BODY":
        chest_cfg = pet_cfg.get("chestplate", {})
        armor_img = build_armor_texture(chest_cfg)
        armor_arr = np.array(armor_img, dtype=np.uint8)

        torso_uvs = {
            "front":  (20, 20, 28, 32),
            "back":   (32, 20, 40, 32),
            "right":  (16, 20, 20, 32),
            "left":   (28, 20, 32, 32),
            "top":    (20, 16, 28, 20),
            "bottom": (28, 16, 36, 20),
        }
        quads.extend(make_box_quads((4.5, 6.5, 2.5), (0.0, 0.0, 0.0), armor_arr, torso_uvs))

        # Right arm (viewer left / -X in MC) slightly angled forward
        r_arm_uvs = {
            "front":  (44, 20, 48, 32),
            "back":   (52, 20, 56, 32),
            "right":  (40, 20, 44, 32),
            "left":   (48, 20, 52, 32),
            "top":    (44, 16, 48, 20),
            "bottom": (48, 16, 52, 20),
        }
        r_arm_rot = rot_x(-0.45) @ rot_z(0.10)
        quads.extend(make_box_quads((2.4, 6.4, 2.4), (-3.45, -0.1, 0.0), armor_arr, r_arm_uvs,
                                    rot_mat=r_arm_rot, pivot=(-3.45, 2.4, 0.0)))

        # Left arm (viewer right / +X)
        l_arm_uvs = {
            "front":  (48, 20, 44, 32),
            "back":   (56, 20, 52, 32),
            "left":   (44, 20, 40, 32),
            "right":  (52, 20, 48, 32),
            "top":    (48, 16, 44, 20),
            "bottom": (52, 16, 48, 20),
        }
        l_arm_rot = rot_x(0.12) @ rot_z(-0.10)
        quads.extend(make_box_quads((2.4, 6.4, 2.4), (3.45, -0.1, 0.0), armor_arr, l_arm_uvs,
                                    rot_mat=l_arm_rot, pivot=(3.45, 2.4, 0.0)))

        # Held item in right hand
        main_hand = pet_cfg.get("main-hand")
        if main_hand:
            item_name = main_hand.lower()
            item_img = fetch_image(f"{MC_ASSETS_BASE}/item/{item_name}.png", f"item_{item_name}.png")
            # Rotate item to point forward/upward from right hand tip
            item_rot = rot_y(math.pi / 2.0) @ rot_z(0.55)
            quads.extend(make_extruded_item_quads(item_img, scale=0.42, offset_xyz=(-3.6, 0.2, 3.5), rot_mat=item_rot))

    return quads


def render_frame(quads: list[Quad3D], particles: list[dict], y_bob_units: float,
                 width=512, height=512, cam_yaw=0.48, cam_pitch=0.18) -> Image.Image:
    # Camera transform: world -> view
    cam_rot = rot_x(cam_pitch) @ rot_y(cam_yaw)
    cam_dist = 44.0
    fov_scale = width * 1.45

    color_buf = np.zeros((height, width, 4), dtype=np.float32)
    z_buf = np.full((height, width), np.inf, dtype=np.float32)

    cx_img = width * 0.5
    cy_img = height * 0.54  # slightly lower center to leave room for head/particles

    # Rasterize all quads
    for q in quads:
        pts = q.pts.copy()
        pts[:, 1] += y_bob_units
        v_pts = pts @ cam_rot.T
        v_pts[:, 2] -= cam_dist  # camera looks toward -Z

        # Backface culling in view space (e2 x e1 points outward)
        e1 = v_pts[1] - v_pts[0]
        e2 = v_pts[3] - v_pts[0]
        normal = np.cross(e2, e1)
        if np.dot(normal, v_pts[0]) >= 0:
            continue

        # Project to screen
        inv_z = -1.0 / v_pts[:, 2]
        sx = cx_img + v_pts[:, 0] * inv_z * fov_scale
        sy = cy_img - v_pts[:, 1] * inv_z * fov_scale

        min_x = max(0, int(math.floor(sx.min())))
        max_x = min(width - 1, int(math.ceil(sx.max())))
        min_y = max(0, int(math.floor(sy.min())))
        max_y = min(height - 1, int(math.ceil(sy.max())))
        if min_x > max_x or min_y > max_y:
            continue

        u0, v0, u1, v1 = q.uv_rect
        tex = q.tex
        th, tw, _ = tex.shape

        # Split quad into 2 triangles: (0,1,2) and (0,2,3)
        tris = [
            (0, 1, 2, (u0, v0), (u1, v0), (u1, v1)),
            (0, 2, 3, (u0, v0), (u1, v1), (u0, v1)),
        ]

        xs = np.arange(min_x, max_x + 1, dtype=np.float32) + 0.5
        ys = np.arange(min_y, max_y + 1, dtype=np.float32) + 0.5
        gx, gy = np.meshgrid(xs, ys)

        for i0, i1, i2, uv0, uv1, uv2 in tris:
            x0, y0 = sx[i0], sy[i0]
            x1, y1 = sx[i1], sy[i1]
            x2, y2 = sx[i2], sy[i2]

            denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
            if abs(denom) < 1e-6:
                continue

            w0 = ((y1 - y2) * (gx - x2) + (x2 - x1) * (gy - y2)) / denom
            w1 = ((y2 - y0) * (gx - x2) + (x0 - x2) * (gy - y2)) / denom
            w2 = 1.0 - w0 - w1

            inside = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
            if not np.any(inside):
                continue

            # Perspective-correct interpolation
            iz0, iz1, iz2 = inv_z[i0], inv_z[i1], inv_z[i2]
            iz = w0 * iz0 + w1 * iz1 + w2 * iz2
            depth = 1.0 / iz

            u_interp = (w0 * uv0[0] * iz0 + w1 * uv1[0] * iz1 + w2 * uv2[0] * iz2) * depth
            v_interp = (w0 * uv0[1] * iz0 + w1 * uv1[1] * iz1 + w2 * uv2[1] * iz2) * depth

            iu = np.clip(np.floor(u_interp).astype(np.int32), 0, tw - 1)
            iv = np.clip(np.floor(v_interp).astype(np.int32), 0, th - 1)

            sampled = tex[iv, iu]  # (H_sub, W_sub, 4)
            alpha_ok = inside & (sampled[..., 3] > 10)
            z_ok = alpha_ok & (depth < z_buf[min_y:max_y+1, min_x:max_x+1])
            if not np.any(z_ok):
                continue

            sub_z = z_buf[min_y:max_y+1, min_x:max_x+1]
            sub_z[z_ok] = depth[z_ok]

            sub_c = color_buf[min_y:max_y+1, min_x:max_x+1]
            shaded = sampled[z_ok].astype(np.float32)
            shaded[:, :3] = np.clip(shaded[:, :3] * q.shade, 0, 255)
            sub_c[z_ok] = shaded

    # Render particles (billboarded squares with depth test + alpha blend)
    for p in particles:
        pt = np.array([p["x"], p["y"], p["z"]], dtype=np.float32) @ cam_rot.T
        pt[2] -= cam_dist
        depth = -pt[2]
        if depth <= 1.0:
            continue
        px = cx_img + (pt[0] / depth) * fov_scale
        py = cy_img - (pt[1] / depth) * fov_scale
        half_sz = max(2, int((p["size"] / depth) * fov_scale))

        x0 = max(0, int(px - half_sz))
        x1 = min(width, int(px + half_sz + 1))
        y0 = max(0, int(py - half_sz))
        y1 = min(height, int(py + half_sz + 1))
        if x0 >= x1 or y0 >= y1:
            continue

        sub_z = z_buf[y0:y1, x0:x1]
        vis = depth < sub_z
        if not np.any(vis):
            continue

        a = p["alpha"]
        pr, pg, pb = p["color"]
        sub_c = color_buf[y0:y1, x0:x1]
        dst_a = sub_c[vis, 3] / 255.0
        out_a = a + dst_a * (1.0 - a)
        safe_a = np.where(out_a > 1e-5, out_a, 1.0)
        sub_c[vis, 0] = (pr * a + sub_c[vis, 0] * dst_a * (1.0 - a)) / safe_a
        sub_c[vis, 1] = (pg * a + sub_c[vis, 1] * dst_a * (1.0 - a)) / safe_a
        sub_c[vis, 2] = (pb * a + sub_c[vis, 2] * dst_a * (1.0 - a)) / safe_a
        sub_c[vis, 3] = out_a * 255.0

    return Image.fromarray(np.clip(color_buf, 0, 255).astype(np.uint8), "RGBA")


def simulate_pet_animation(pet_id: str, pet_cfg: dict, out_dir: Path, size=512, fps=30):
    pet_cfg = dict(pet_cfg)
    pet_cfg["id"] = pet_id
    quads = build_pet_quads(pet_cfg)

    bob = pet_cfg.get("bobbing", {})
    bob_enabled = bob.get("enabled", True)
    amp_blocks = float(bob.get("amplitude", 0.10))
    speed = float(bob.get("speed", 0.07))

    # 1 block = 16 pixel units
    amp_units = amp_blocks * 16.0
    period_ticks = (2.0 * math.pi / speed) if (bob_enabled and speed > 0) else 60.0
    num_frames = max(24, int(round((period_ticks / 20.0) * fps)))
    ticks_per_frame = period_ticks / num_frames

    # Particle setup (exact match to PetInstance.java)
    part_cfg = pet_cfg.get("particles", {})
    part_enabled = part_cfg.get("enabled", False)
    part_type = (part_cfg.get("type") or "DUST").upper()
    part_interval = max(1, int(part_cfg.get("interval-ticks", 4)))
    part_count = int(part_cfg.get("count", 1))
    part_y_off = float(part_cfg.get("y-offset", 0.15)) * 16.0 - 2.0
    part_rgb = hex_to_rgb(part_cfg["color"]) if part_cfg.get("color") else (255, 102, 0)

    rng = random.Random(42)
    lifetime_ticks = 18.0
    spawn_events = []
    if part_enabled:
        t = 0
        while t < period_ticks:
            bob_y = math.sin(t * speed) * amp_units if bob_enabled else 0.0
            for _ in range(part_count):
                spread_y = 0.06 if part_type == "DUST" else 0.08
                col = part_rgb if part_type == "DUST" else (55 + rng.randint(0, 35),) * 3
                spawn_events.append({
                    "t_spawn": float(t),
                    "x": rng.uniform(-0.1, 0.1) * 16.0,
                    "y": bob_y + part_y_off + rng.uniform(-spread_y, spread_y) * 16.0,
                    "z": rng.uniform(-0.1, 0.1) * 16.0,
                    "vx": rng.uniform(-0.01, 0.01) * 16.0,
                    "vy": (0.015 if part_type == "DUST" else 0.045) * 16.0,
                    "vz": rng.uniform(-0.01, 0.01) * 16.0,
                    "color": col,
                    "base_size": 0.48 if part_type == "DUST" else 0.72,
                })
            t += part_interval

    frames = []
    for f_idx in range(num_frames):
        t_cur = f_idx * ticks_per_frame
        bob_y = math.sin(t_cur * speed) * amp_units if bob_enabled else 0.0

        active_parts = []
        for ev in spawn_events:
            # Wrap age modulo period_ticks for seamless loop
            age = (t_cur - ev["t_spawn"]) % period_ticks
            if 0.0 <= age <= lifetime_ticks:
                frac = age / lifetime_ticks
                active_parts.append({
                    "x": ev["x"] + ev["vx"] * age,
                    "y": ev["y"] + ev["vy"] * age,
                    "z": ev["z"] + ev["vz"] * age,
                    "color": ev["color"],
                    "size": ev["base_size"] * (1.0 - 0.55 * frac if part_type == "DUST" else 1.0 + 0.4 * frac),
                    "alpha": (1.0 - frac) * (0.90 if part_type == "DUST" else 0.65),
                })

        img = render_frame(quads, active_parts, bob_y, width=size, height=size)
        frames.append(img)

    out_dir.mkdir(parents=True, exist_ok=True)
    webp_path = out_dir / f"{pet_id}.webp"
    preview_path = out_dir / f"{pet_id}_preview.png"
    frame_ms = int(round(1000.0 / fps))

    frames[0].save(
        webp_path,
        format="WEBP",
        save_all=True,
        append_images=frames[1:],
        duration=frame_ms,
        loop=0,
        lossless=False,
        quality=90,
        method=4,
    )
    frames[0].save(preview_path, format="PNG")
    return webp_path, preview_path, num_frames


def main():
    parser = argparse.ArgumentParser(description="Render ThunderPets config.yml to animated WebP")
    parser.add_argument("--config", type=Path, default=DEFAULT_CONFIG)
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    parser.add_argument("--size", type=int, default=512)
    parser.add_argument("--fps", type=int, default=30)
    args = parser.parse_args()

    with open(args.config, "r", encoding="utf-8") as f:
        cfg = yaml.safe_load(f)

    pets = cfg.get("pets", {})
    for pet_id, pet_cfg in pets.items():
        webp, prev, n_frames = simulate_pet_animation(pet_id, pet_cfg, args.out, size=args.size, fps=args.fps)
        print(f"[OK] {pet_id}: {n_frames} frames -> {webp} ({webp.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()

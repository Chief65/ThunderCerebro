"""
Motor de Assets Oficiales de Minecraft 1.21.11 para previsualizacion fiel en ThunderHub.
Lee (solo lectura) el JAR local del cliente Minecraft 1.21.11 para servir:
- Sprites 2D oficiales de los ~792 items (recortando primer frame si es textura animada).
- Renders 3D isometricos pixel-exact de bloques leyendo sus models/block/*.json oficiales (anvil, spawner,
  emerald_block, enchanting_table, crafting_table, beacon, concretos, etc.).
- Renders 3D de entidades comunes en menus: head-%player_name% (cabeza 3D de Steve), CHEST, ENDER_CHEST, SHIELD.
- Textura oficial del cofre vanilla generic_54.png cortada pixel-exact a 1..6 filas + inventario + hotbar.
- Hotbar HUD oficial y textura de Enchanted Glint.
Con cache persistente en data/tmp/mc_assets_v1/ y fallback seguro si no hubiera cliente local.
"""
from __future__ import annotations

import io
import json
import os
import re
import zipfile
from functools import lru_cache
from pathlib import Path
from typing import Any

from PIL import Image, ImageDraw, ImageEnhance
from starlette.requests import Request
from starlette.responses import Response
from starlette.routing import Route

from . import config

CACHE_DIR = config.TMP_DIR / "mc_assets_v2"
CACHE_DIR.mkdir(parents=True, exist_ok=True)


def _find_minecraft_jar() -> Path | None:
    env_jar = os.environ.get("THUNDERHUB_MC_JAR", "").strip()
    if env_jar and Path(env_jar).is_file():
        return Path(env_jar)

    appdata = Path(os.environ.get("APPDATA", ""))
    candidates = [
        appdata / ".minecraft" / "versions" / "1.21.11" / "1.21.11.jar",
        appdata / ".minecraft" / "versions" / "1.21.10" / "1.21.10.jar",
        appdata / ".minecraft" / "versions" / "1.21.1" / "1.21.1.jar",
        appdata / ".minecraft" / "versions" / "1.20.1" / "1.20.1.jar",
    ]
    for c in candidates:
        if c.is_file():
            return c
    versions_dir = appdata / ".minecraft" / "versions"
    if versions_dir.is_dir():
        for p in sorted(versions_dir.glob("*/*.jar"), reverse=True):
            if p.stat().st_size > 15_000_000:
                return p
    return None


MC_JAR_PATH = _find_minecraft_jar()


@lru_cache(maxsize=1)
def _jar_namelist() -> set[str]:
    if not MC_JAR_PATH:
        return set()
    with zipfile.ZipFile(MC_JAR_PATH) as z:
        return set(z.namelist())


def _read_jar_bytes(path: str) -> bytes | None:
    if not MC_JAR_PATH or path not in _jar_namelist():
        return None
    with zipfile.ZipFile(MC_JAR_PATH) as z:
        return z.read(path)


def _load_jar_image(path: str, first_frame: bool = True) -> Image.Image | None:
    raw = _read_jar_bytes(path)
    if not raw:
        return None
    img = Image.open(io.BytesIO(raw)).convert("RGBA")
    if first_frame and img.height > img.width and img.height % img.width == 0:
        img = img.crop((0, 0, img.width, img.width))
    return img


def _tint_image(img: Image.Image, rgb: tuple[int, int, int]) -> Image.Image:
    r_m, g_m, b_m = rgb[0] / 255.0, rgb[1] / 255.0, rgb[2] / 255.0
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a:
                px[x, y] = (int(r * r_m), int(g * g_m), int(b * b_m), a)
    return out


def _shade_image(img: Image.Image, factor: float) -> Image.Image:
    if factor >= 0.99:
        return img
    rgb = ImageEnhance.Brightness(img.convert("RGB")).enhance(factor)
    alpha = img.getchannel("A")
    return Image.merge("RGBA", (*rgb.split(), alpha))


def _iso_project(x: float, y: float, z: float, size: int = 64, scale: float = 1.92) -> tuple[float, float]:
    cx, cy, cz = x - 8.0, y - 8.0, z - 8.0
    u = (size / 2.0) + (cx - cz) * 0.8660254 * scale
    v = (size / 2.0) - cy * scale + (cx + cz) * 0.5 * scale
    return (u, v)


def _warp_quad_onto(
    canvas: Image.Image,
    face_img: Image.Image,
    p_tl: tuple[float, float],
    p_tr: tuple[float, float],
    p_bl: tuple[float, float],
    shade: float = 1.0,
) -> None:
    """Proyecta un rectangulo de textura sobre un paralelogramo 2D pixel-exact (NEAREST)."""
    src = _shade_image(face_img, shade)
    w, h = src.size
    dx1, dy1 = p_tr[0] - p_tl[0], p_tr[1] - p_tl[1]
    dx2, dy2 = p_bl[0] - p_tl[0], p_bl[1] - p_tl[1]
    det = dx1 * dy2 - dx2 * dy1
    if abs(det) < 1e-6:
        return
    a = (dy2 / det) * w
    b = (-dx2 / det) * w
    c = -(a * p_tl[0] + b * p_tl[1])
    d = (-dy1 / det) * h
    e = (dx1 / det) * h
    f = -(d * p_tl[0] + e * p_tl[1])

    warped = src.transform(canvas.size, Image.Transform.AFFINE, (a, b, c, d, e, f), resample=Image.Resampling.NEAREST)
    # Mascara poligonal exacta para evitar muestreo fuera de [0..w, 0..h] por clamping
    p_br = (p_tr[0] + dx2, p_tr[1] + dy2)
    mask = Image.new("L", canvas.size, 0)
    ImageDraw.Draw(mask).polygon([p_tl, p_tr, p_br, p_bl], fill=255)
    # Combinar alpha de la textura con la mascara del poligono
    w_alpha = warped.getchannel("A")
    combined_alpha = Image.composite(w_alpha, Image.new("L", canvas.size, 0), mask)
    warped.putalpha(combined_alpha)
    canvas.alpha_composite(warped)


def _crop_uv(tex: Image.Image, uv: list[float] | None, rot: int = 0) -> Image.Image:
    if uv and len(uv) == 4:
        sx = tex.width / 16.0
        sy = tex.height / 16.0
        x0, y0, x1, y1 = uv
        flip_x = x0 > x1
        flip_y = y0 > y1
        bx0, bx1 = sorted((x0, x1))
        by0, by1 = sorted((y0, y1))
        crop = tex.crop((
            max(0, int(round(bx0 * sx))),
            max(0, int(round(by0 * sy))),
            min(tex.width, max(1, int(round(bx1 * sx)))),
            min(tex.height, max(1, int(round(by1 * sy)))),
        ))
        if flip_x:
            crop = crop.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        if flip_y:
            crop = crop.transpose(Image.Transpose.FLIP_TOP_BOTTOM)
    else:
        crop = tex
    if rot in (90, 180, 270):
        crop = crop.rotate(-rot, expand=True)
    return crop


def _resolve_block_model(model_name: str, depth: int = 0) -> tuple[dict[str, str], list[dict[str, Any]]]:
    if depth > 8:
        return {}, []
    clean = model_name.removeprefix("minecraft:")
    if not clean.startswith(("block/", "item/")):
        clean = f"block/{clean}"
    raw = _read_jar_bytes(f"assets/minecraft/models/{clean}.json")
    if not raw:
        return {}, []
    data = json.loads(raw.decode("utf-8", errors="replace"))
    parent_tex: dict[str, str] = {}
    parent_elems: list[dict[str, Any]] = []
    if data.get("parent"):
        parent_tex, parent_elems = _resolve_block_model(str(data["parent"]), depth + 1)
    merged_tex = {**parent_tex, **(data.get("textures") or {})}
    elems = data.get("elements") if data.get("elements") else parent_elems
    return merged_tex, elems


def _resolve_tex_var(ref: str, tex_map: dict[str, str], depth: int = 0) -> str | None:
    if depth > 8 or not ref:
        return None
    if ref.startswith("#"):
        nxt = tex_map.get(ref[1:])
        return _resolve_tex_var(nxt, tex_map, depth + 1) if nxt else None
    clean = ref.removeprefix("minecraft:")
    return f"assets/minecraft/textures/{clean}.png"


def _render_box_iso(
    canvas: Image.Image,
    x0: float, y0: float, z0: float,
    x1: float, y1: float, z1: float,
    img_up: Image.Image | None,
    img_south: Image.Image | None,
    img_east: Image.Image | None,
    scale: float = 1.92,
) -> None:
    sz = canvas.width
    if img_south:
        _warp_quad_onto(
            canvas, img_south,
            _iso_project(x0, y1, z1, sz, scale),
            _iso_project(x1, y1, z1, sz, scale),
            _iso_project(x0, y0, z1, sz, scale),
            shade=0.82,
        )
    if img_east:
        _warp_quad_onto(
            canvas, img_east,
            _iso_project(x1, y1, z1, sz, scale),
            _iso_project(x1, y1, z0, sz, scale),
            _iso_project(x1, y0, z1, sz, scale),
            shade=0.62,
        )
    if img_up:
        _warp_quad_onto(
            canvas, img_up,
            _iso_project(x0, y1, z0, sz, scale),
            _iso_project(x1, y1, z0, sz, scale),
            _iso_project(x0, y1, z1, sz, scale),
            shade=1.0,
        )


def _render_block_model_iso(block_name: str, size: int = 64) -> Image.Image | None:
    tex_map, elems = _resolve_block_model(f"block/{block_name}")
    if not elems:
        return None
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    tex_cache: dict[str, Image.Image | None] = {}

    def get_face_img(face_def: dict[str, Any] | None, fallback_def: dict[str, Any] | None = None) -> Image.Image | None:
        fd = face_def or fallback_def
        if not fd:
            return None
        path = _resolve_tex_var(str(fd.get("texture", "")), tex_map)
        if not path:
            return None
        if path not in tex_cache:
            tex_cache[path] = _load_jar_image(path, first_frame=True)
        base = tex_cache[path]
        if not base:
            return None
        crop = _crop_uv(base, fd.get("uv"), int(fd.get("rotation") or 0))
        # Tintado de cesped/hojas si aplica
        if "tintindex" in fd and any(k in block_name for k in ("grass", "leaves", "vine", "fern", "lily")):
            crop = _tint_image(crop, (124, 189, 107))
        return crop

    # Ordenar cajas de atras hacia adelante (Painter's algorithm)
    def elem_depth(el: dict[str, Any]) -> float:
        f = el.get("from") or [0, 0, 0]
        t = el.get("to") or [16, 16, 16]
        return ((f[0] + t[0]) + (f[1] + t[1]) + (f[2] + t[2])) / 2.0

    drawn = False
    for el in sorted(elems, key=elem_depth):
        f = el.get("from") or [0, 0, 0]
        t = el.get("to") or [16, 16, 16]
        faces = el.get("faces") or {}
        img_up = get_face_img(faces.get("up"))
        img_south = get_face_img(faces.get("south"), faces.get("north"))
        img_east = get_face_img(faces.get("east"), faces.get("west"))
        if img_up or img_south or img_east:
            _render_box_iso(canvas, f[0], f[1], f[2], t[0], t[1], t[2], img_up, img_south, img_east)
            drawn = True
    return canvas if drawn else None


def _render_player_head(size: int = 64) -> Image.Image:
    steve = _load_jar_image("assets/minecraft/textures/entity/player/wide/steve.png", first_frame=False)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    if not steve:
        # Fallback cabeza Steve pixelada
        img = Image.new("RGBA", (16, 16), (176, 132, 92, 255))
        return img.resize((size, size), Image.Resampling.NEAREST)
    # UV de piel 64x64 de Minecraft: frente (8,8..16,16), derecha (0,8..8,16), arriba (8,0..16,8)
    face_front = steve.crop((8, 8, 16, 16))
    face_side = steve.crop((0, 8, 8, 16))
    face_top = steve.crop((8, 0, 16, 8))
    # Capa de sombrero/cabello si tiene alpha
    face_front.alpha_composite(steve.crop((40, 8, 48, 16)))
    face_side.alpha_composite(steve.crop((32, 8, 40, 16)))
    face_top.alpha_composite(steve.crop((40, 0, 48, 8)))
    _render_box_iso(canvas, 3, 3, 3, 13, 13, 13, face_top, face_front, face_side, scale=2.35)
    return canvas


def _render_chest(kind: str = "normal", size: int = 64) -> Image.Image:
    path_map = {
        "ender_chest": "assets/minecraft/textures/entity/chest/ender.png",
        "trapped_chest": "assets/minecraft/textures/entity/chest/trapped.png",
        "chest": "assets/minecraft/textures/entity/chest/normal.png",
    }
    tex = _load_jar_image(path_map.get(kind, "assets/minecraft/textures/entity/chest/normal.png"), first_frame=False)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    if not tex:
        top = Image.new("RGBA", (14, 14), (168, 118, 52, 255))
        _render_box_iso(canvas, 1, 1, 1, 15, 15, 15, top, top, top)
        return canvas
    # Textura de cofre 64x64 MC 1.15+: tapa exterior arriba (28,0..42,14)
    top_lid = tex.crop((28, 0, 42, 14))
    front = Image.new("RGBA", (14, 14), (0, 0, 0, 0))
    front.paste(tex.crop((42, 14, 56, 19)).transpose(Image.Transpose.FLIP_TOP_BOTTOM), (0, 0))
    front.paste(tex.crop((42, 33, 56, 43)).transpose(Image.Transpose.FLIP_TOP_BOTTOM), (0, 4))
    side = Image.new("RGBA", (14, 14), (0, 0, 0, 0))
    side.paste(tex.crop((0, 14, 14, 19)).transpose(Image.Transpose.FLIP_TOP_BOTTOM), (0, 0))
    side.paste(tex.crop((0, 33, 14, 43)).transpose(Image.Transpose.FLIP_TOP_BOTTOM), (0, 4))
    _render_box_iso(canvas, 1, 1, 1, 15, 15, 15, top_lid, front, side)
    # Cerradura del cofre sobresaliendo al frente
    lock = tex.crop((1, 1, 3, 5))
    _render_box_iso(canvas, 7, 7, 15, 9, 11, 16, lock, lock, lock)
    return canvas


def _render_shield(size: int = 64) -> Image.Image:
    tex = _load_jar_image("assets/minecraft/textures/entity/shield_base_nopattern.png", first_frame=False) or _load_jar_image("assets/minecraft/textures/entity/shield_base.png", first_frame=False)
    if not tex:
        return _load_jar_image("assets/minecraft/textures/gui/sprites/container/slot/shield.png") or Image.new("RGBA", (size, size), (120, 90, 60, 255))
    front = tex.crop((1, 1, 13, 23))  # 12x22 cara frontal del escudo oficial
    canvas = Image.new("RGBA", (24, 24), (0, 0, 0, 0))
    canvas.paste(front, (6, 1))
    return canvas.resize((size, size), Image.Resampling.NEAREST)


def _render_fallback_token(material: str, size: int = 64) -> Image.Image:
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([8, 8, size - 9, size - 9], fill=(56, 50, 44, 255), outline=(140, 128, 112, 255), width=2)
    return img


SPECIAL_ITEM_MAP: dict[str, str] = {
    "compass": "assets/minecraft/textures/item/compass_16.png",
    "recovery_compass": "assets/minecraft/textures/item/recovery_compass_16.png",
    "clock": "assets/minecraft/textures/item/clock_00.png",
    "tripwire_hook": "assets/minecraft/textures/block/tripwire_hook.png",
    "lever": "assets/minecraft/textures/block/lever.png",
    "torch": "assets/minecraft/textures/block/torch.png",
    "soul_torch": "assets/minecraft/textures/block/soul_torch.png",
    "redstone_torch": "assets/minecraft/textures/block/redstone_torch.png",
    "enchanted_golden_apple": "assets/minecraft/textures/item/golden_apple.png",
    "written_book": "assets/minecraft/textures/item/written_book.png",
    "enchanted_book": "assets/minecraft/textures/item/enchanted_book.png",
    "firework_rocket": "assets/minecraft/textures/item/firework_rocket.png",
    "experience_bottle": "assets/minecraft/textures/item/experience_bottle.png",
    "nether_star": "assets/minecraft/textures/item/nether_star.png",
}


def render_material_icon_png(material: str, size: int = 64) -> bytes:
    raw = str(material or "STONE").strip()
    norm = re.sub(r"[^a-z0-9_\-]", "", raw.lower().replace("minecraft:", ""))
    if raw.lower().startswith("head-") or raw.lower().startswith("basehead-") or norm in ("player_head", "head"):
        norm = "player_head"

    cache_file = CACHE_DIR / f"icon_{norm}_{size}.png"
    if cache_file.is_file():
        return cache_file.read_bytes()

    img: Image.Image | None = None

    if norm == "player_head":
        img = _render_player_head(size)
    elif norm in ("chest", "ender_chest", "trapped_chest"):
        img = _render_chest(norm, size)
    elif norm == "shield":
        img = _render_shield(size)
    elif norm in SPECIAL_ITEM_MAP:
        base = _load_jar_image(SPECIAL_ITEM_MAP[norm], first_frame=True)
        if base:
            img = base.resize((size, size), Image.Resampling.NEAREST)
    elif norm in ("potion", "splash_potion", "lingering_potion"):
        base = _load_jar_image(f"assets/minecraft/textures/item/{norm}.png")
        ov = _load_jar_image("assets/minecraft/textures/item/potion_overlay.png")
        if base:
            comp = base.copy()
            if ov:
                comp.alpha_composite(_tint_image(ov, (112, 162, 255)))
            img = comp.resize((size, size), Image.Resampling.NEAREST)
    elif norm.endswith("_glass_pane") or norm == "glass_pane":
        glass_name = norm.removesuffix("_pane")
        base = _load_jar_image(f"assets/minecraft/textures/block/{glass_name}.png")
        if base:
            img = base.resize((size, size), Image.Resampling.NEAREST)
    else:
        # 1. Textura oficial de item 2D (espadas, libros, puertas, papel, estrellas, etc.)
        item_tex = _load_jar_image(f"assets/minecraft/textures/item/{norm}.png", first_frame=True)
        if item_tex:
            if norm.startswith("leather_"):
                item_tex = _tint_image(item_tex, (160, 101, 64))
                ov = _load_jar_image(f"assets/minecraft/textures/item/{norm}_overlay.png")
                if ov:
                    item_tex.alpha_composite(ov)
            img = item_tex.resize((size, size), Image.Resampling.NEAREST)
        else:
            # 2. Modelo oficial 3D isometrico de bloque (anvil, spawner, emerald_block, etc.)
            img = _render_block_model_iso(norm, size=size)
            if not img:
                # 3. Fallback textura plana de bloque en cubo isometrico
                btex = _load_jar_image(f"assets/minecraft/textures/block/{norm}.png", first_frame=True)
                if btex:
                    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
                    _render_box_iso(canvas, 0, 0, 0, 16, 16, 16, btex, btex, btex)
                    img = canvas

    if not img:
        img = _render_fallback_token(norm, size)

    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    data = buf.getvalue()
    try:
        cache_file.write_bytes(data)
    except OSError:
        pass
    return data


def render_vanilla_chest_png(rows: int = 4) -> bytes:
    """Extrae generic_54.png oficial de Minecraft 1.21.11 y recorta pixel-exact a `rows` filas + inventario + hotbar."""
    rows = max(1, min(6, int(rows)))
    cache_file = CACHE_DIR / f"vanilla_chest_{rows}.png"
    if cache_file.is_file():
        return cache_file.read_bytes()

    src = _load_jar_image("assets/minecraft/textures/gui/container/generic_54.png", first_frame=False)
    top_h = 17 + rows * 18
    bot_h = 97  # y=125..222 en generic_54.png (Inventario + 3x9 + Hotbar)
    total_h = top_h + bot_h

    if src:
        out = Image.new("RGBA", (176, total_h), (0, 0, 0, 0))
        out.paste(src.crop((0, 0, 176, top_h)), (0, 0))
        out.paste(src.crop((0, 125, 176, 222)), (0, top_h))
    else:
        # Fallback cofre clasico gris #C6C6C6 fiel a Vanilla
        out = Image.new("RGBA", (176, total_h), (198, 198, 198, 255))
        d = ImageDraw.Draw(out)
        d.rectangle([0, 0, 175, total_h - 1], outline=(0, 0, 0, 255))
        for r in range(rows):
            for c in range(9):
                sx, sy = 7 + c * 18, 17 + r * 18
                d.rectangle([sx, sy, sx + 17, sy + 17], fill=(139, 139, 139, 255), outline=(55, 55, 55, 255))

    buf = io.BytesIO()
    out.save(buf, format="PNG", optimize=True)
    data = buf.getvalue()
    try:
        cache_file.write_bytes(data)
    except OSError:
        pass
    return data


def get_hotbar_png() -> bytes:
    cache_file = CACHE_DIR / "hud_hotbar.png"
    if cache_file.is_file():
        return cache_file.read_bytes()
    raw = _read_jar_bytes("assets/minecraft/textures/gui/sprites/hud/hotbar.png")
    if not raw:
        img = Image.new("RGBA", (182, 22), (34, 34, 34, 220))
        buf = io.BytesIO()
        img.save(buf, format="PNG")
        raw = buf.getvalue()
    try:
        cache_file.write_bytes(raw)
    except OSError:
        pass
    return raw


# ---- RUTAS HTTP STARLETTE ----

async def route_mc_icon(request: Request) -> Response:
    mat = str(request.path_params.get("material", "stone"))
    png = render_material_icon_png(mat, size=64)
    return Response(png, media_type="image/png", headers={"Cache-Control": "public, max-age=86400"})


async def route_mc_chest(request: Request) -> Response:
    rows = int(request.path_params.get("rows", 4))
    png = render_vanilla_chest_png(rows)
    return Response(png, media_type="image/png", headers={"Cache-Control": "public, max-age=86400"})


async def route_mc_hotbar(request: Request) -> Response:
    png = get_hotbar_png()
    return Response(png, media_type="image/png", headers={"Cache-Control": "public, max-age=86400"})


routes = [
    Route("/api/mc/icon/{material:path}.png", route_mc_icon, methods=["GET"]),
    Route("/api/mc/gui/chest/{rows:int}.png", route_mc_chest, methods=["GET"]),
    Route("/api/mc/gui/hotbar.png", route_mc_hotbar, methods=["GET"]),
]

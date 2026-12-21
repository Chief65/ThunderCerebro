import json
import math
from pathlib import Path
from PIL import Image, ImageDraw

OUT_ROOT = Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\output\thunder_crates")
LAB_ROOT = Path(r"C:\Users\PC\Desktop\ThunderCerebro\creator\lab\thunder_crates")

VALID_ANGLES = {-45.0, -22.5, 0.0, 22.5, 45.0}

# ==============================================================================
#  ATLAS 128x128 (4x2 tiles de 32x32 -> en espacio UV 0..16 son 4x8 unidades)
#  Fila superior (V: 0..8):
#    [0..4, 0..8]   -> BODY_FRONT (tablas/piedra con sombra AO bajo la tapa)
#    [4..8, 0..8]   -> LID_TOP    (bóveda de tapa con luz superior)
#    [8..12, 0..8]  -> STRAP      (cincho/correa metálica con remaches)
#    [12..16, 0..8] -> CORNER     (esquinero metálico biselado + remache)
#  Fila inferior (V: 8..16):
#    [0..4, 8..16]  -> LOCK       (placa de cerradura / escudo metálico)
#    [4..8, 8..16]  -> GAP        (ranura oscura interior entre caja y tapa)
#    [8..12, 8..16] -> ORN1       (ornamento principal: cuerno/ala/hielo/oro)
#    [12..16, 8..16]-> ORN2       (ornamento secundario / contraste)
# ==============================================================================
UV_BODY   = [0.15, 0.15, 3.85, 7.85]
UV_LID    = [4.15, 0.15, 7.85, 7.85]
UV_STRAP  = [8.15, 0.15, 11.85, 7.85]
UV_CORNER = [12.15, 0.15, 15.85, 7.85]
UV_LOCK   = [0.15, 8.15, 3.85, 15.85]
UV_GAP    = [4.15, 8.15, 7.85, 15.85]
UV_ORN1   = [8.15, 8.15, 11.85, 15.85]
UV_ORN2   = [12.15, 8.15, 15.85, 15.85]
UV_ANIM   = [0.5, 0.5, 15.5, 15.5]


def clamp(v, lo=0, hi=255):
    return max(lo, min(hi, int(round(v))))


def lerp_rgb(c1, c2, t):
    t = max(0.0, min(1.0, t))
    return (
        clamp(c1[0] + (c2[0] - c1[0]) * t),
        clamp(c1[1] + (c2[1] - c1[1]) * t),
        clamp(c1[2] + (c2[2] - c1[2]) * t),
    )


def paint_tile(img, tx, ty, w, h, palette, mode):
    """Pinta un tile 32x64 en el atlas 128x128 con pixel art limpio y sombreado AO real."""
    px = img.load()
    dark, mid, light, hi = palette

    for y in range(h):
        ny = y / float(h - 1)
        for x in range(w):
            nx = x / float(w - 1)

            if mode == "body_wood":
                # 4 tablas horizontales bien definidas + sombra AO en el tercio superior (bajo la tapa)
                plank_h = h // 4
                py = y % plank_h
                plank_idx = y // plank_h
                if py == 0:
                    col = dark
                elif py == 1:
                    col = lerp_rgb(mid, light, 0.72)
                elif py == plank_h - 1:
                    col = lerp_rgb(dark, mid, 0.45)
                else:
                    grain = math.sin(x * 0.42 + plank_idx * 2.3) * 0.5 + 0.5
                    col = lerp_rgb(mid, light, 0.20 + 0.45 * grain)
                # Sombra AO bajo la tapa (parte superior) y borde inferior
                if y < 6:
                    col = lerp_rgb(dark, col, 0.35 + (y / 6.0) * 0.65)
                if x <= 1 or x >= w - 2:
                    col = lerp_rgb(dark, col, 0.55)

            elif mode == "body_stone":
                # Sillares/placas talladas con bisel elegante y AO superior
                if x == 0 or x == w - 1 or y == 0 or y == h - 1:
                    col = dark
                elif y == 1 or x == 1:
                    col = light
                elif y == h - 2 or x == w - 2:
                    col = lerp_rgb(dark, mid, 0.45)
                else:
                    # Panel interior biselado con hendidura central horizontal
                    inner = (4 <= x <= w - 5 and 6 <= y <= h - 7)
                    seam = (y == h // 2 and 3 <= x <= w - 4)
                    if seam:
                        col = dark
                    elif y == h // 2 + 1 and 3 <= x <= w - 4:
                        col = hi
                    else:
                        grad = 1.0 - ny
                        t = (0.38 if inner else 0.22) + grad * 0.38
                        col = lerp_rgb(mid, light, t)
                if y < 6:
                    col = lerp_rgb(dark, col, 0.45 + (y / 6.0) * 0.55)

            elif mode == "body_marble":
                # Mármol perlado con vetas sutiles y marco rebajado
                if x == 0 or x == w - 1 or y == 0 or y == h - 1:
                    col = dark
                elif x == 1 or y == 1:
                    col = hi
                else:
                    vein = abs(math.sin(x * 0.25 + y * 0.16 + math.sin(y * 0.1) * 1.2))
                    col = lerp_rgb(mid, hi, 0.35 + (1.0 - ny) * 0.45)
                    if vein < 0.085:
                        col = lerp_rgb(col, dark, 0.35)
                if y < 5:
                    col = lerp_rgb(dark, col, 0.55 + (y / 5.0) * 0.45)

            elif mode == "lid_wood":
                plank_h = h // 4
                py = y % plank_h
                if py == 0:
                    col = dark
                elif py == 1:
                    col = hi
                else:
                    crown = 1.0 - abs(ny - 0.35) * 0.9
                    grain = math.sin(x * 0.38 + (y // plank_h) * 1.7) * 0.5 + 0.5
                    col = lerp_rgb(mid, light, 0.25 + 0.4 * crown + 0.2 * grain)

            elif mode == "lid_stone":
                if x == 0 or x == w - 1 or y == 0 or y == h - 1:
                    col = dark
                elif y <= 2:
                    col = hi
                else:
                    crown = 1.0 - abs(ny - 0.30) * 0.85
                    col = lerp_rgb(mid, light, 0.3 + 0.55 * crown)

            elif mode == "strap":
                # Correa metálica con rebordes oscuros, brillo central y remaches cada 16px
                if x == 0 or x == w - 1:
                    col = dark
                elif x == 1 or x == 2:
                    col = light
                elif x == w - 2:
                    col = lerp_rgb(dark, mid, 0.45)
                else:
                    sheen = math.exp(-((nx - 0.35) ** 2) / 0.04)
                    wave = 0.5 + 0.5 * math.sin(ny * math.pi * 2.0)
                    col = lerp_rgb(mid, light, 0.35 + 0.3 * wave)
                    col = lerp_rgb(col, hi, sheen * 0.75)

            elif mode == "corner":
                # Metal biselado de esquinero/marco
                if x == 0 or y == 0 or x == w - 1 or y == h - 1:
                    col = dark
                elif x <= 2 or y <= 2:
                    col = hi
                elif x >= w - 3 or y >= h - 3:
                    col = lerp_rgb(dark, mid, 0.4)
                else:
                    diag = (nx + ny) * 0.5
                    band = math.exp(-((diag - 0.36) ** 2) / 0.015)
                    col = lerp_rgb(mid, light, 0.4 + (1.0 - ny) * 0.3)
                    col = lerp_rgb(col, hi, band * 0.8)

            elif mode == "lock":
                # Placa de cerradura grabada con profundidad y borde brillante
                if x == 0 or y == 0 or x == w - 1 or y == h - 1:
                    col = dark
                elif x == 1 or y == 1:
                    col = hi
                elif x == 2 or y == 2 or x == w - 2 or y == h - 2:
                    col = light
                elif 5 <= x <= w - 6 and 6 <= y <= h - 7:
                    # Hueco central de la cerradura
                    col = lerp_rgb(dark, mid, 0.35 + (1.0 - ny) * 0.25)
                else:
                    col = lerp_rgb(mid, light, 0.45 + (1.0 - ny) * 0.35)

            elif mode == "gap":
                # Interior oscuro profundo de la junta entre caja y tapa
                col = lerp_rgb(dark, mid, 0.15 + 0.25 * (1.0 - abs(ny - 0.5) * 2.0))

            elif mode == "orn_metal":
                if x == 0 or x == w - 1 or y == 0 or y == h - 1:
                    col = dark
                else:
                    # Gradiente limpio base -> punta brillante (para cuernos/alas/cristales)
                    t = 1.0 - ny
                    base = lerp_rgb(dark, mid, 0.35 + 0.65 * t)
                    if t > 0.55:
                        base = lerp_rgb(base, light, (t - 0.55) / 0.45)
                    if t > 0.82:
                        base = lerp_rgb(base, hi, (t - 0.82) / 0.18)
                    if x <= 2:
                        base = lerp_rgb(base, hi, 0.35)
                    elif x >= w - 3:
                        base = lerp_rgb(base, dark, 0.35)
                    col = base
            else:
                col = mid

            px[tx + x, ty + y] = (*col, 255)

    # Añadir remaches nítidos en la correa metálica
    if mode == "strap":
        for ry in (8, 24, 40, 56):
            for dx in (-2, -1, 0, 1):
                for dy in (-2, -1, 0, 1):
                    rx = w // 2 + dx
                    if 2 < rx < w - 3 and 2 < ry + dy < h - 3:
                        if dx <= 0 and dy <= 0:
                            px[tx + rx, ty + ry + dy] = (*hi, 255)
                        elif dx == 1 or dy == 1:
                            px[tx + rx, ty + ry + dy] = (*dark, 255)
                        else:
                            px[tx + rx, ty + ry + dy] = (*light, 255)

    # Remache en esquineros
    if mode == "corner":
        for rx, ry in [(6, 6), (w - 8, 6), (6, h - 8), (w - 8, h - 8)]:
            px[tx + rx, ty + ry] = (*hi, 255)
            px[tx + rx + 1, ty + ry] = (*light, 255)
            px[tx + rx, ty + ry + 1] = (*light, 255)
            px[tx + rx + 1, ty + ry + 1] = (*dark, 255)


def create_atlas_128(path: Path, body_pal, body_mode, lid_pal, lid_mode, strap_pal, gap_pal, orn1_pal, orn2_pal):
    img = Image.new("RGBA", (128, 128), (0, 0, 0, 255))
    paint_tile(img, 0, 0, 32, 64, body_pal, body_mode)
    paint_tile(img, 32, 0, 32, 64, lid_pal, lid_mode)
    paint_tile(img, 64, 0, 32, 64, strap_pal, "strap")
    paint_tile(img, 96, 0, 32, 64, strap_pal, "corner")

    paint_tile(img, 0, 64, 32, 64, strap_pal, "lock")
    paint_tile(img, 32, 64, 32, 64, gap_pal, "gap")
    paint_tile(img, 64, 64, 32, 64, orn1_pal, "orn_metal")
    paint_tile(img, 96, 64, 32, 64, orn2_pal, "orn_metal")

    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def create_anim_strip(path: Path, dark_c, mid_c, bright_c, core_c, frames=8):
    """Strip 16x(16*frames) animado suave para gemas, juntas luminosas y núcleos."""
    img = Image.new("RGBA", (16, 16 * frames), (0, 0, 0, 255))
    px = img.load()

    for f in range(frames):
        phase = (f / float(frames)) * math.pi * 2.0
        pulse = 0.5 + 0.5 * math.sin(phase)
        sheen_pos = -4.0 + (f / float(frames)) * 36.0

        for y in range(16):
            for x in range(16):
                dx = (x - 7.5) / 7.5
                dy = (y - 7.5) / 7.5
                dist = math.sqrt(dx * dx + dy * dy)

                if x == 0 or y == 0 or x == 15 or y == 15:
                    col = dark_c
                elif dist < 0.42:
                    col = lerp_rgb(bright_c, core_c, 0.45 + 0.55 * pulse)
                elif dist < 0.82:
                    col = lerp_rgb(mid_c, bright_c, 0.35 + 0.50 * pulse)
                else:
                    col = lerp_rgb(dark_c, mid_c, 0.55 + 0.25 * pulse)

                diag_dist = abs((x + y) - sheen_pos)
                if diag_dist < 2.2:
                    s = (1.0 - diag_dist / 2.2) * 0.78
                    col = lerp_rgb(col, core_c, s)

                px[x, f * 16 + y] = (*col, 255)

    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    with open(str(path) + ".mcmeta", "w", encoding="utf-8") as mf:
        json.dump({"animation": {"frametime": 3, "interpolate": True}}, mf, indent=2)


def box(frm, to, uv=UV_BODY, tex="#0", rot=None, shade=True):
    for v in frm + to:
        if v < -16.0 or v > 32.0:
            raise ValueError(f"Coordenada fuera de [-16, 32]: {frm} -> {to}")
    el = {
        "from": [round(float(x), 3) for x in frm],
        "to": [round(float(x), 3) for x in to],
        "faces": {
            "north": {"uv": uv, "texture": tex},
            "east":  {"uv": uv, "texture": tex},
            "south": {"uv": uv, "texture": tex},
            "west":  {"uv": uv, "texture": tex},
            "up":    {"uv": uv, "texture": tex},
            "down":  {"uv": uv, "texture": tex},
        }
    }
    if not shade:
        el["shade"] = False
    if rot is not None:
        angle, axis, origin = rot
        if float(angle) not in VALID_ANGLES:
            raise ValueError(f"Ángulo inválido: {angle}")
        el["rotation"] = {
            "angle": float(angle),
            "axis": axis,
            "origin": [round(float(x), 3) for x in origin],
        }
    return el


def build_classic_chest_chassis(glow_gap=False, open_lid_angle=0.0):
    """
    Chasis profesional de COFRE RECTANGULAR (ancho 13.2 x fondo 9.4):
    - 4 patas biseladas firmes
    - Zócalo inferior ligeramente metido hacia dentro (silueta trapezoidal de cofre real)
    - Caja inferior con 4 esquineros metálicos + 2 asas laterales
    - Junta/línea de apertura marcada (oscura o luminosa #1)
    - Tapa abovedada en 3 niveles curvos + 2 cinchos metálicos continuos + bisagras traseras
    - Si open_lid_angle != 0 (ej. -22.5°), toda la tapa gira sobre las bisagras traseras (z=12.4, y=8.2)
    """
    e = []

    # 1. Cuatro patas metálicas esquinadas (sólidas y elegantes)
    for x in (1.4, 12.6):
        for z in (3.2, 11.0):
            e.append(box([x, 1.0, z], [x + 2.0, 2.2, z + 1.8], UV_CORNER))

    # 2. Zócalo inferior metálico (marco de base)
    e.append(box([1.8, 1.8, 3.5], [14.2, 2.8, 12.5], UV_CORNER))

    # 3. Cuerpo principal del cofre (rectangular 12.0 x 8.4)
    e.append(box([2.0, 2.6, 3.8], [14.0, 7.6, 12.2], UV_BODY))

    # 4. Cuatro esquineros verticales metálicos en la caja
    for x in (1.6, 13.2):
        for z in (3.4, 11.4):
            e.append(box([x, 2.2, z], [x + 1.2, 7.8, z + 1.2], UV_CORNER))

    # 5. Dos cinchos metálicos inferiores abrazando el cuerpo (frente y espalda)
    for x in (3.6, 11.2):
        e.append(box([x, 2.4, 3.55], [x + 1.2, 7.8, 12.45], UV_STRAP))

    # 6. Dos asas/anillas metálicas laterales (detalle clásico de cofre)
    e.append(box([1.1, 4.4, 6.6], [1.9, 6.0, 9.4], UV_CORNER))
    e.append(box([14.1, 4.4, 6.6], [14.9, 6.0, 9.4], UV_CORNER))

    # 7. Junta / línea de apertura entre la caja y la tapa (oscura o resplandor #1)
    if glow_gap:
        e.append(box([2.2, 7.4, 4.0], [13.8, 8.6, 12.0], UV_ANIM, tex="#1", shade=False))
    else:
        e.append(box([2.2, 7.5, 4.0], [13.8, 8.3, 12.0], UV_GAP))

    # 8. Bisagras traseras (en Z=12.2..12.9)
    for x in (3.6, 11.2):
        e.append(box([x - 0.1, 7.2, 12.2], [x + 1.3, 8.8, 12.9], UV_CORNER))

    # 9. TAPA ABOVEDADA EN 3 ESCALONES + CINCHOS CONTINUOS
    lid_rot = (open_lid_angle, "x", [8.0, 8.2, 12.4]) if abs(open_lid_angle) > 0.01 else None

    # Nivel 1 de la tapa (labio/borde inferior ligeramente más ancho que la caja)
    e.append(box([1.5, 8.1, 3.3], [14.5, 9.6, 12.7], UV_CORNER, rot=lid_rot))
    # Nivel 2 de la tapa (cuerpo curvo de la bóveda)
    e.append(box([1.8, 9.5, 3.9], [14.2, 11.0, 12.1], UV_LID, rot=lid_rot))
    # Nivel 3 de la tapa (corona superior de la bóveda)
    e.append(box([2.2, 10.9, 4.9], [13.8, 12.0, 11.1], UV_LID, rot=lid_rot))

    # 2 cinchos metálicos abrazando los 3 niveles de la bóveda
    for x in (3.6, 11.2):
        e.append(box([x, 8.0, 3.15], [x + 1.2, 9.75, 12.85], UV_STRAP, rot=lid_rot))
        e.append(box([x, 9.5, 3.70], [x + 1.2, 11.2, 12.30], UV_STRAP, rot=lid_rot))
        e.append(box([x, 10.9, 4.70], [x + 1.2, 12.25, 11.30], UV_STRAP, rot=lid_rot))

    # Borde metálico frontal de cerradura (solo si la tapa no está muy abierta)
    if abs(open_lid_angle) < 0.01:
        # Escudo/placa metálica del cerrojo cruzando la junta (Y: 5.8..9.5)
        e.append(box([6.4, 5.8, 2.7], [9.6, 9.5, 3.6], UV_LOCK))
        # Pestillo superior sobre el borde de la tapa
        e.append(box([7.0, 8.8, 2.5], [9.0, 9.9, 3.5], UV_CORNER))
    else:
        # En cofre entreabierto: placa inferior en la caja + pestillo levantado en la tapa
        e.append(box([6.4, 5.4, 3.0], [9.6, 7.6, 3.9], UV_LOCK))
        e.append(box([6.8, 7.9, 2.8], [9.2, 9.6, 3.6], UV_LOCK, rot=lid_rot))

    return e, lid_rot


# ==============================================================================
#  1. SUPER — Cofre del Aventurero Esmeralda (~31 cubos)
# ==============================================================================
def build_crate_super():
    e, _ = build_classic_chest_chassis(glow_gap=False, open_lid_angle=0.0)
    # Gran gema esmeralda facetada en el cerrojo frontal (#1)
    e.append(box([7.1, 6.5, 2.3], [8.9, 8.5, 3.0], UV_ANIM, tex="#1", shade=False))
    # 2 cristales de esmeralda compactos engastados en los hombros de la tapa
    e.append(box([1.0, 9.6, 7.1], [2.4, 12.2, 8.9], UV_ANIM, tex="#1", rot=(22.5, "z", [2.0, 10.0, 8.0]), shade=False))
    e.append(box([13.6, 9.6, 7.1], [15.0, 12.2, 8.9], UV_ANIM, tex="#1", rot=(-22.5, "z", [14.0, 10.0, 8.0]), shade=False))
    # Emblema esmeralda en la corona de la tapa
    e.append(box([7.0, 11.9, 7.0], [9.0, 13.0, 9.0], UV_ANIM, tex="#1", rot=(45.0, "y", [8.0, 12.4, 8.0]), shade=False))
    return e


# ==============================================================================
#  2. RARA — Cofre Glacial de Zafiro (~36 cubos)
# ==============================================================================
def build_crate_rara():
    e, _ = build_classic_chest_chassis(glow_gap=True, open_lid_angle=0.0)
    # Cerrojo de rombo de zafiro (45°) sobre la cerradura (#1)
    e.append(box([6.9, 6.5, 2.2], [9.1, 8.7, 3.0], UV_ANIM, tex="#1", rot=(45.0, "z", [8.0, 7.6, 2.6]), shade=False))
    # 4 cristales de hielo elegantes engastados en las esquinas de la bóveda (no sueltos!)
    for cx, cz, ang in [(1.4, 3.5, 22.5), (13.4, 3.5, -22.5), (1.4, 11.3, 22.5), (13.4, 11.3, -22.5)]:
        e.append(box([cx, 9.2, cz], [cx + 1.2, 12.4, cz + 1.2], UV_ANIM, tex="#1",
                     rot=(ang, "z", [cx + 0.6, 9.5, cz + 0.6]), shade=False))
    # Corona de zafiro tallado arriba (base metálica + cristal central + 2 picos)
    e.append(box([6.4, 12.0, 6.8], [9.6, 12.8, 9.2], UV_CORNER))
    e.append(box([7.1, 12.6, 7.1], [8.9, 15.2, 8.9], UV_ANIM, tex="#1", rot=(45.0, "y", [8.0, 13.8, 8.0]), shade=False))
    e.append(box([5.4, 11.9, 7.4], [6.6, 14.0, 8.6], UV_ORN1, rot=(22.5, "z", [6.2, 12.2, 8.0])))
    e.append(box([9.4, 11.9, 7.4], [10.6, 14.0, 8.6], UV_ORN1, rot=(-22.5, "z", [9.8, 12.2, 8.0])))
    return e


# ==============================================================================
#  3. ÉPICA — Cofre Arcano de Amatista (TAPA ENTREABIERTA -22.5° + TESORO BRILLANTE!) (~36 cubos)
# ==============================================================================
def build_crate_epica():
    # Tapa abierta +22.5° hacia arriba sobre las bisagras traseras (regla mano derecha en eje X)
    e, lid_rot = build_classic_chest_chassis(glow_gap=True, open_lid_angle=22.5)
    # Núcleo/resplandor interior de amatista desbordando por la abertura frontal (#1)
    e.append(box([2.6, 7.2, 4.1], [13.4, 9.6, 11.4], UV_ANIM, tex="#1", shade=False))
    # Gema de amatista en la placa frontal
    e.append(box([7.1, 5.8, 2.5], [8.9, 7.4, 3.3], UV_ANIM, tex="#1", rot=(45.0, "z", [8.0, 6.6, 2.9]), shade=False))
    # 3 cristales de amatista tallados coronando la bóveda inclinada (siguen la rotación de la tapa!)
    e.append(box([7.0, 11.8, 7.0], [9.0, 15.4, 9.0], UV_ANIM, tex="#1", rot=lid_rot, shade=False))
    e.append(box([5.0, 11.4, 7.2], [6.6, 14.0, 8.8], UV_ORN1, rot=lid_rot))
    e.append(box([9.4, 11.4, 7.2], [11.0, 14.2, 8.8], UV_ORN1, rot=lid_rot))
    # 2 runas flotantes finas a izquierda y derecha del cofre
    e.append(box([0.1, 5.8, 7.3], [0.9, 9.2, 8.7], UV_ANIM, tex="#1", rot=(22.5, "z", [0.5, 7.5, 8.0]), shade=False))
    e.append(box([15.1, 5.8, 7.3], [15.9, 9.2, 8.7], UV_ANIM, tex="#1", rot=(-22.5, "z", [15.5, 7.5, 8.0]), shade=False))
    return e


# ==============================================================================
#  4. MÍTICA — Cofre Demoníaco de Obsidiana, Magma y Cuernos (~42 cubos)
# ==============================================================================
def build_crate_mitica():
    e, _ = build_classic_chest_chassis(glow_gap=True, open_lid_angle=0.0)
    # Corazón / Ojo Rubí en el cerrojo frontal (#1)
    e.append(box([6.8, 6.4, 2.1], [9.2, 8.8, 3.0], UV_ANIM, tex="#1", rot=(45.0, "z", [8.0, 7.6, 2.5]), shade=False))
    # 4 colmillos afilados mordiendo el borde frontal de la tapa (sobre la junta de magma!)
    for tx in (2.4, 5.0, 10.2, 12.8):
        e.append(box([tx, 7.1, 2.7], [tx + 0.8, 9.1, 3.5], UV_ORN2))
    # Cresta dorsal con vena de magma a lo largo de la bóveda superior
    e.append(box([6.8, 11.8, 4.4], [9.2, 13.0, 11.6], UV_CORNER))
    e.append(box([7.3, 12.6, 5.0], [8.7, 13.5, 11.0], UV_ANIM, tex="#1", shade=False))
    # 2 CUERNOS DEMONÍACOS ESTILIZADOS naciendo desde los costados superiores de la tapa
    # Cuerno izquierdo (3 tramos progresivamente más finos)
    e.append(box([-0.2, 9.2, 7.0], [2.2, 11.0, 9.0], UV_ORN1, rot=(22.5, "z", [2.0, 9.8, 8.0])))
    e.append(box([-2.2, 10.6, 7.2], [0.2, 12.8, 8.8], UV_ORN1, rot=(45.0, "z", [-0.2, 11.2, 8.0])))
    e.append(box([-2.1, 12.6, 7.4], [-0.9, 15.6, 8.6], UV_ORN2, rot=(-22.5, "z", [-1.5, 13.0, 8.0])))
    # Cuerno derecho (espejo)
    e.append(box([13.8, 9.2, 7.0], [16.2, 11.0, 9.0], UV_ORN1, rot=(-22.5, "z", [14.0, 9.8, 8.0])))
    e.append(box([15.8, 10.6, 7.2], [18.2, 12.8, 8.8], UV_ORN1, rot=(-45.0, "z", [16.2, 11.2, 8.0])))
    e.append(box([16.9, 12.6, 7.4], [18.1, 15.6, 8.6], UV_ORN2, rot=(22.5, "z", [17.5, 13.0, 8.0])))
    return e


# ==============================================================================
#  5. DIVINA — Cofre Celestial de Mármol, Oro, Alas y Halo (~45 cubos)
# ==============================================================================
def build_crate_divina():
    e, _ = build_classic_chest_chassis(glow_gap=True, open_lid_angle=0.0)
    # Estrella Solar Divina en el cerrojo (rombo + cruz luminosa #1)
    e.append(box([6.8, 6.4, 2.2], [9.2, 8.8, 2.9], UV_ANIM, tex="#1", rot=(45.0, "z", [8.0, 7.6, 2.5]), shade=False))
    e.append(box([7.2, 6.8, 2.0], [8.8, 8.4, 2.7], UV_ANIM, tex="#1", shade=False))

    # Diadema/cresta dorada en la cima de la bóveda
    e.append(box([5.8, 12.0, 6.4], [10.2, 13.0, 9.6], UV_CORNER))
    e.append(box([7.1, 12.8, 7.1], [8.9, 14.8, 8.9], UV_ANIM, tex="#1", rot=(45.0, "y", [8.0, 13.8, 8.0]), shade=False))

    # ALAS ANGELICALES DORADAS ESTILIZADAS (nacen limpias desde las bisagras laterales Z=8.5..10.5)
    # Ala Izquierda (3 plumas continuas bien proporcionadas sin tapar el frente)
    e.append(box([-1.0, 8.4, 8.6], [2.4, 10.4, 10.0], UV_ORN1, rot=(-22.5, "z", [2.2, 9.0, 9.3])))
    e.append(box([-4.0, 9.4, 8.7], [-0.2, 11.2, 9.9], UV_ORN2, rot=(-22.5, "z", [2.2, 9.0, 9.3])))
    e.append(box([-6.2, 10.6, 8.8], [-2.2, 12.1, 9.8], UV_ANIM, tex="#1", rot=(-22.5, "z", [2.2, 9.0, 9.3]), shade=False))
    e.append(box([-2.8, 6.8, 8.8], [1.4, 8.4, 9.8], UV_ORN2, rot=(22.5, "z", [2.0, 8.0, 9.3])))
    # Ala Derecha (espejo)
    e.append(box([13.6, 8.4, 8.6], [17.0, 10.4, 10.0], UV_ORN1, rot=(22.5, "z", [13.8, 9.0, 9.3])))
    e.append(box([16.2, 9.4, 8.7], [20.0, 11.2, 9.9], UV_ORN2, rot=(22.5, "z", [13.8, 9.0, 9.3])))
    e.append(box([18.2, 10.6, 8.8], [22.2, 12.1, 9.8], UV_ANIM, tex="#1", rot=(22.5, "z", [13.8, 9.0, 9.3]), shade=False))
    e.append(box([14.6, 6.8, 8.8], [18.8, 8.4, 9.8], UV_ORN2, rot=(-22.5, "z", [14.0, 8.0, 9.3])))

    # HALO SOLAR FINO FLOTANDO ENCIMA DE LA CORONA (#1)
    e.append(box([4.8, 15.6, 5.2], [11.2, 16.4, 6.1], UV_ANIM, tex="#1", shade=False))
    e.append(box([4.8, 15.6, 9.9], [11.2, 16.4, 10.8], UV_ANIM, tex="#1", shade=False))
    e.append(box([4.4, 15.6, 5.6], [5.3, 16.4, 10.4], UV_ANIM, tex="#1", shade=False))
    e.append(box([10.7, 15.6, 5.6], [11.6, 16.4, 10.4], UV_ANIM, tex="#1", shade=False))
    return e


def standard_display():
    return {
        "fixed":  {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "gui":    {"rotation": [28, 218, 0], "translation": [0, -0.5, 0], "scale": [0.68, 0.68, 0.68]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2.5, 0], "scale": [0.55, 0.55, 0.55]},
        "head":   {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        "thirdperson_righthand": {"rotation": [60, 45, 0], "translation": [0, 2.0, 0], "scale": [0.42, 0.42, 0.42]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 1.0, 0], "scale": [0.45, 0.45, 0.45]},
    }


def save_model(crate_key: str, elements: list):
    model = {
        "credit": "ThunderStudios — ThunderMC 3D Crates v2",
        "texture_size": [128, 128],
        "textures": {
            "0": f"thunder_crates:item/{crate_key}",
            "1": f"thunder_crates:item/{crate_key}_anim",
            "particle": f"thunder_crates:item/{crate_key}",
        },
        "elements": elements,
        "display": standard_display(),
    }
    out_path = OUT_ROOT / "models" / "item" / f"{crate_key}.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    return model


def rotate_point(pt, angle_deg, axis, origin):
    x, y, z = pt[0] - origin[0], pt[1] - origin[1], pt[2] - origin[2]
    rad = math.radians(angle_deg)
    c, s = math.cos(rad), math.sin(rad)
    if axis == "x":
        ny, nz = y * c - z * s, y * s + z * c
        nx = x
    elif axis == "y":
        nx, nz = x * c + z * s, -x * s + z * c
        ny = y
    else:
        nx, ny = x * c - y * s, x * s + y * c
        nz = z
    return (nx + origin[0], ny + origin[1], nz + origin[2])


def render_model_preview(elements, atlas_img, anim_img, width=340, height=340, title=""):
    canvas = Image.new("RGBA", (width, height), (20, 22, 30, 255))
    draw = ImageDraw.Draw(canvas)

    # Vista 3/4 frontal ligeramente desde arriba (como jugador mirando el cofre en el Spawn)
    yaw = math.radians(-28)
    pitch = math.radians(-20)
    cy, sy = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(pitch), math.sin(pitch)
    scale = 9.4
    cx, cy_scr = width * 0.5, height * 0.62

    def project(p):
        x, y, z = p[0] - 8.0, p[1] - 7.5, p[2] - 8.0
        rx = x * cy - z * sy
        rz = x * sy + z * cy
        ry = y * cp - rz * sp
        rz2 = y * sp + rz * cp
        return (cx + rx * scale, cy_scr - ry * scale, rz2)

    def sample_uv(face_data):
        tex = face_data["texture"]
        uv = face_data["uv"]
        u = (uv[0] + uv[2]) * 0.5
        v = (uv[1] + uv[3]) * 0.5
        if tex == "#1":
            return anim_img.getpixel((clamp(u, 0, 15), clamp(v, 0, 15)))[:3]
        return atlas_img.getpixel((clamp(u * 8.0, 0, 127), clamp(v * 8.0, 0, 127)))[:3]

    polys = []
    face_defs = [
        ("north", (0, 1, 2, 3), 0.94),
        ("south", (5, 4, 7, 6), 0.72),
        ("west",  (4, 0, 3, 7), 0.78),
        ("east",  (1, 5, 6, 2), 0.84),
        ("up",    (3, 2, 6, 7), 1.00),
        ("down",  (4, 5, 1, 0), 0.52),
    ]

    for el in elements:
        x1, y1, z1 = el["from"]
        x2, y2, z2 = el["to"]
        verts = [
            (x1, y1, z1), (x2, y1, z1), (x2, y2, z1), (x1, y2, z1),
            (x1, y1, z2), (x2, y1, z2), (x2, y2, z2), (x1, y2, z2),
        ]
        if "rotation" in el:
            r = el["rotation"]
            verts = [rotate_point(v, r["angle"], r["axis"], r["origin"]) for v in verts]

        proj = [project(v) for v in verts]
        is_emissive = (el.get("shade", True) is False)

        for fname, idxs, shade_mul in face_defs:
            pts = [proj[i] for i in idxs]
            ax, ay = pts[1][0] - pts[0][0], pts[1][1] - pts[0][1]
            bx, by = pts[2][0] - pts[0][0], pts[2][1] - pts[0][1]
            if ax * by - ay * bx > 0:
                continue
            avg_z = sum(p[2] for p in pts) / 4.0
            rgb = sample_uv(el["faces"][fname])
            mul = 1.06 if is_emissive else shade_mul
            col = (clamp(rgb[0] * mul), clamp(rgb[1] * mul), clamp(rgb[2] * mul), 255)
            out = (clamp(col[0] * 0.62), clamp(col[1] * 0.62), clamp(col[2] * 0.62), 255)
            polys.append((avg_z, [(p[0], p[1]) for p in pts], col, out))

    polys.sort(key=lambda item: item[0], reverse=True)
    for _, pts2d, col, out in polys:
        draw.polygon(pts2d, fill=col, outline=out)

    draw.text((14, 12), title, fill=(245, 245, 250, 255))
    return canvas


def write_itemsadder_config():
    yml = """info:
  namespace: thunder_crates
items:
  crate_super:
    display_name: '&#3CDB10&lCaja Super 3D'
    permission: thunder.crates.super
    resource:
      material: PAPER
      generate: false
      model_path: item/crate_super
  crate_rara:
    display_name: '&#1DC8FF&lCaja Rara 3D'
    permission: thunder.crates.rara
    resource:
      material: PAPER
      generate: false
      model_path: item/crate_rara
  crate_epica:
    display_name: '&#732AE2&lCaja Epica 3D'
    permission: thunder.crates.epica
    resource:
      material: PAPER
      generate: false
      model_path: item/crate_epica
  crate_mitica:
    display_name: '&#D02626&lCaja Mitica 3D'
    permission: thunder.crates.mitica
    resource:
      material: PAPER
      generate: false
      model_path: item/crate_mitica
  crate_divina:
    display_name: '&#EFFF00&lCaja Divina 3D'
    permission: thunder.crates.divina
    resource:
      material: PAPER
      generate: false
      model_path: item/crate_divina
"""
    cfg_path = OUT_ROOT / "configs" / "crates_3d.yml"
    cfg_path.parent.mkdir(parents=True, exist_ok=True)
    cfg_path.write_text(yml, encoding="utf-8")


def main():
    specs = [
        (
            "crate_super", "SUPER — Cofre Esmeralda", build_crate_super,
            # Roble noble oscuro cálido + tapa roble verde esmeralda + cinchos hierro forjado
            ((46, 28, 18), (88, 56, 34), (124, 82, 50), (164, 118, 76)), "body_wood",
            ((24, 58, 30), (46, 102, 52), (76, 148, 76), (126, 202, 112)), "lid_wood",
            ((46, 54, 62), (96, 112, 124), (154, 174, 186), (218, 236, 242)),
            ((14, 12, 10), (26, 22, 18), (38, 32, 26), (52, 44, 36)),
            ((22, 86, 34), (48, 162, 58), (88, 224, 84), (176, 255, 168)),
            ((42, 62, 52), (82, 118, 96), (132, 178, 148), (192, 236, 206)),
            ((10, 94, 24), (36, 194, 42), (88, 253, 56), (218, 255, 204)),
        ),
        (
            "crate_rara", "RARA — Cofre Zafiro Glacial", build_crate_rara,
            ((16, 36, 72), (32, 70, 128), (58, 112, 184), (114, 176, 234)), "body_stone",
            ((20, 48, 96), (42, 92, 162), (76, 146, 218), (146, 212, 252)), "lid_stone",
            ((62, 84, 112), (128, 162, 198), (192, 222, 246), (238, 250, 255)),
            ((8, 24, 52), (16, 48, 96), (28, 78, 144), (48, 116, 188)),
            ((24, 102, 168), (54, 164, 234), (118, 220, 255), (218, 248, 255)),
            ((54, 88, 134), (104, 152, 208), (164, 212, 248), (226, 246, 255)),
            ((8, 68, 154), (18, 154, 248), (72, 220, 255), (226, 252, 255)),
        ),
        (
            "crate_epica", "EPICA — Cofre Arcano Abierto", build_crate_epica,
            ((30, 16, 52), (62, 34, 102), (102, 58, 156), (152, 98, 212)), "body_stone",
            ((40, 20, 68), (82, 44, 134), (128, 74, 194), (184, 128, 242)), "lid_stone",
            ((108, 74, 24), (180, 134, 44), (236, 192, 76), (255, 238, 156)),
            ((22, 10, 38), (44, 20, 74), (72, 34, 116), (108, 52, 164)),
            ((78, 30, 138), (138, 62, 212), (192, 114, 252), (242, 204, 255)),
            ((118, 82, 28), (192, 144, 50), (244, 204, 88), (255, 244, 174)),
            ((74, 18, 138), (148, 54, 228), (214, 124, 255), (252, 228, 255)),
        ),
        (
            "crate_mitica", "MITICA — Cofre Demoniaco", build_crate_mitica,
            ((18, 14, 22), (38, 28, 42), (66, 46, 68), (102, 72, 98)), "body_stone",
            ((24, 16, 28), (52, 32, 48), (88, 50, 70), (132, 78, 94)), "lid_stone",
            ((62, 16, 20), (124, 30, 36), (188, 50, 52), (242, 106, 92)),
            ((34, 10, 12), (68, 18, 18), (112, 28, 24), (156, 44, 32)),
            ((78, 16, 16), (146, 32, 28), (210, 68, 46), (252, 154, 86)),
            ((134, 116, 98), (194, 174, 148), (234, 220, 196), (255, 248, 234)),
            ((134, 12, 16), (224, 42, 30), (255, 128, 40), (255, 238, 164)),
        ),
        (
            "crate_divina", "DIVINA — Cofre Celestial", build_crate_divina,
            ((176, 168, 158), (224, 220, 214), (246, 244, 240), (255, 255, 255)), "body_marble",
            ((186, 178, 166), (234, 230, 224), (249, 247, 244), (255, 255, 255)), "lid_stone",
            ((136, 82, 12), (216, 146, 24), (252, 204, 44), (255, 248, 172)),
            ((120, 86, 22), (188, 138, 36), (238, 192, 64), (255, 238, 146)),
            ((156, 98, 16), (236, 168, 28), (255, 222, 68), (255, 252, 196)),
            ((194, 182, 152), (238, 232, 212), (252, 250, 240), (255, 255, 255)),
            ((198, 118, 0), (252, 190, 16), (255, 244, 76), (255, 255, 232)),
        ),
    ]

    write_itemsadder_config()
    previews = []

    for key, label, builder, bpal, bmode, lpal, lmode, spal, gpal, o1pal, o2pal, apal in specs:
        tex_path = OUT_ROOT / "textures" / "item" / f"{key}.png"
        anim_path = OUT_ROOT / "textures" / "item" / f"{key}_anim.png"
        create_atlas_128(tex_path, bpal, bmode, lpal, lmode, spal, gpal, o1pal, o2pal)
        create_anim_strip(anim_path, *apal, frames=8)

        elements = builder()
        save_model(key, elements)
        print(f"[OK] {key}: {len(elements)} cubos validados.")

        atlas_img = Image.open(tex_path)
        anim_img = Image.open(anim_path)
        previews.append(render_model_preview(elements, atlas_img, anim_img, title=f"{label} ({len(elements)} cubos)"))

    sheet = Image.new("RGBA", (340 * 5, 340), (16, 18, 24, 255))
    for i, pv in enumerate(previews):
        sheet.paste(pv, (i * 340, 0))
    LAB_ROOT.mkdir(parents=True, exist_ok=True)
    preview_file = LAB_ROOT / "preview_5_crates_v2.png"
    sheet.save(preview_file)
    print(f"[PREVIEW] Guardado en: {preview_file}")


if __name__ == "__main__":
    main()

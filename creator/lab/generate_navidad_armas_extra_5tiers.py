import json
import os
import urllib.request
import uuid

URL = "https://mc.bloom.host/api/client/servers/274758bd/command"
HEADERS = {
    "Authorization": "Bearer ptlc_Cs76OLeMr9sSxj4ywMFIgICKc6kl3r48Zhpv9esQrJk",
    "Accept": "application/json",
    "Content-Type": "application/json; charset=utf-8",
}

OUT_DIR = os.path.join("creator", "output", "christmas_set")
os.makedirs(OUT_DIR, exist_ok=True)

ROMAN = {1: "I", 2: "II", 3: "III", 4: "IV", 5: "V", 6: "VI", 7: "VII", 8: "VIII"}

RARITIES = {
    1: ([("S", "#4BFD00"), ("U", "#47F504"), ("P", "#44EC08"), ("E", "#40E40C"), ("R", "#3CDB10")], 1),
    2: ([("R", "#008DFF"), ("A", "#0AA1FF"), ("R", "#13B4FF"), ("A", "#1DC8FF")], 2),
    3: ([("E", "#A84EDE"), ("P", "#9B45DF"), ("I", "#8E3CE0"), ("C", "#8033E1"), ("A", "#732AE2")], 3),
    4: ([("M", "#B01111"), ("I", "#B61515"), ("T", "#BD1919"), ("I", "#C31E1E"), ("C", "#CA2222"), ("A", "#D02626")], 4),
    5: ([("D", "#FD9A00"), ("I", "#FAAE00"), ("V", "#F7C200"), ("I", "#F5D700"), ("N", "#F2EB00"), ("A", "#EFFF00")], 5),
}


def attr_id(tier: int, item_key: str, name: str) -> str:
    return f"minecraft:{uuid.uuid5(uuid.NAMESPACE_DNS, f'thundermc.navidad.{item_key}.t{tier}.{name}')}"


def make_name(label: str, tier: int) -> str:
    obj = {
        "text": "",
        "extra": [
            {"text": "🎄 ", "color": "#00E639", "bold": False, "italic": False},
            {"text": "Navi", "color": "#00EB3B", "bold": True, "italic": False},
            {"text": f"{label} ", "color": "#FF1424", "bold": True, "italic": False},
            {"text": str(tier), "color": "#FFD500", "bold": True, "italic": False},
        ],
    }
    return json.dumps(obj, ensure_ascii=False, separators=(",", ":"))


def make_rarity_line(tier: int) -> dict:
    colors, stars_on = RARITIES[tier]
    extra = [
        {"text": "⁂ ", "color": "dark_gray", "italic": False},
        *[{"text": ch, "color": col, "bold": True, "italic": False} for ch, col in colors],
        {"text": " " + "⭐" * stars_on, "color": "yellow", "italic": False},
    ]
    if stars_on < 5:
        extra.append({"text": "⭐" * (5 - stars_on), "color": "gray", "italic": False})
    return {"text": " ", "italic": False, "extra": extra}


def build_cmd(
    tier: int,
    mc_item: str,
    label: str,
    ench_map: dict[str, int],
    ench_lore: list[str],
    attr_lines: list[str],
    attrs: list[dict] | None = None,
    extra_components: list[str] | None = None,
) -> str:
    lore: list[object] = [{"text": "ꜱᴇᴛ ɴᴀᴠɪᴅᴀᴅ 2026", "color": "dark_gray", "italic": False}, ""]
    for eline in ench_lore:
        lore.append({"text": f" {eline}", "color": "gray", "italic": False})

    if attr_lines:
        lore.append("")
        lore.append({"text": " ᴀᴛʀɪʙᴜᴛᴏꜱ", "color": "dark_gray", "italic": False})
        for aline in attr_lines:
            lore.append({"text": f" {aline}", "color": "gray", "italic": False})

    lore.extend(["", make_rarity_line(tier)])

    parts = [
        f"minecraft:custom_name={make_name(label, tier)}",
        f"minecraft:lore={json.dumps(lore, ensure_ascii=False, separators=(',', ':'))}",
    ]
    if ench_map:
        ench_snbt = ",".join(f'"{k}":{v}' for k, v in ench_map.items())
        parts.append(f"minecraft:enchantments={{{ench_snbt}}}")
    if attrs:
        attrs_snbt = ",".join(
            f'{{type:"{a["type"]}",id:"{a["id"]}",amount:{a["amount"]}d,operation:"{a["operation"]}",slot:"{a["slot"]}"}}'
            for a in attrs
        )
        parts.append(f"minecraft:attribute_modifiers=[{attrs_snbt}]")
    if extra_components:
        parts.extend(extra_components)

    parts.append('minecraft:tooltip_style="thundermc:navidad"')
    parts.append('minecraft:tooltip_display={hidden_components:["minecraft:enchantments","minecraft:attribute_modifiers","minecraft:banner_patterns","minecraft:base_color"]}')
    return f"minecraft:give Dragonmil65 {mc_item}[{','.join(parts)}] 1"


def generate_all() -> list[tuple[str, str]]:
    out: list[tuple[str, str]] = []

    # 1. ARCO
    bow_cfg = {
        1: (3, 0, 1, False, 0, 0, 1, False),
        2: (4, 1, 1, True, 0, 0, 2, False),
        3: (5, 1, 1, True, 1, 0, 2, True),
        4: (7, 2, 1, True, 1, 2, 3, True),
        5: (8, 2, 1, True, 2, 4, 3, True),
    }
    for t, (pwr, punch, flame, inf, multi, breach, unb, mend) in bow_cfg.items():
        em = {"minecraft:power": pwr, "minecraft:flame": flame, "minecraft:unbreaking": unb}
        el = [f"Poder {ROMAN[pwr]}", f"Llama {ROMAN[flame]}"]
        if punch:
            em["minecraft:punch"] = punch
            el.append(f"Retroceso {ROMAN[punch]}")
        if inf:
            em["minecraft:infinity"] = 1
            el.append("Infinidad")
        if multi:
            em["minecraft:multishot"] = multi
            el.append(f"Multidisparo {ROMAN[multi]}")
        if breach:
            em["minecraft:breach"] = breach
        el.append(f"Irrompibilidad {ROMAN[unb]}")
        if mend:
            em["minecraft:mending"] = 1
            el.append("Reparacion")
        al = [f"Brecha: {ROMAN[breach]}"] if breach else []
        out.append((f"T{t} Arco", build_cmd(t, "minecraft:bow", "Arco", em, el, al)))

    # 2. BALLESTA
    cb_cfg = {
        1: (2, 2, 0, 0, 0, 1, False),
        2: (3, 3, 1, 0, 0, 2, False),
        3: (4, 3, 1, 1, 0, 2, True),
        4: (5, 4, 1, 1, 1, 3, True),
        5: (5, 4, 2, 1, 2, 3, True),
    }
    for t, (qc, pierce, multi, flame, punch, unb, mend) in cb_cfg.items():
        em = {"minecraft:quick_charge": qc, "minecraft:piercing": pierce, "minecraft:unbreaking": unb}
        el = [f"Carga Rapida {ROMAN[qc]}", f"Perforacion {ROMAN[pierce]}"]
        if multi:
            em["minecraft:multishot"] = multi
            el.append(f"Multidisparo {ROMAN[multi]}")
        if flame:
            em["minecraft:flame"] = flame
            el.append("Llama")
        if punch:
            em["minecraft:punch"] = punch
            el.append(f"Retroceso {ROMAN[punch]}")
        el.append(f"Irrompibilidad {ROMAN[unb]}")
        if mend:
            em["minecraft:mending"] = 1
            el.append("Reparacion")
        out.append((f"T{t} Ballesta", build_cmd(t, "minecraft:crossbow", "Ballesta", em, el, [])))

    # 3. MAZO
    mace_cfg = {
        1: (2, 2, 2, 0, 1, False),
        2: (3, 3, 3, 1, 2, False),
        3: (4, 3, 4, 2, 2, True),
        4: (5, 4, 5, 2, 3, True),
        5: (6, 5, 5, 3, 3, True),
    }
    for t, (dens, breach, smite, wind, unb, mend) in mace_cfg.items():
        em = {"minecraft:density": dens, "minecraft:breach": breach, "minecraft:smite": smite, "minecraft:unbreaking": unb}
        el = [f"Densidad {ROMAN[dens]}", f"Castigo {ROMAN[smite]}"]
        if wind:
            em["minecraft:wind_burst"] = wind
            el.append(f"Rafaga de Viento {ROMAN[wind]}")
        el.append(f"Irrompibilidad {ROMAN[unb]}")
        if mend:
            em["minecraft:mending"] = 1
            el.append("Reparacion")
        al = [f"Brecha: {ROMAN[breach]}"]
        out.append((f"T{t} Mazo", build_cmd(t, "minecraft:mace", "Mazo", em, el, al)))

    # 4. LANZA
    spear_cfg = {
        1: (3, 1, 1, 1, False),
        2: (4, 2, 1, 2, False),
        3: (5, 2, 2, 2, True),
        4: (6, 3, 2, 3, True),
        5: (7, 4, 2, 3, True),
    }
    for t, (sharp, lunge, fire, unb, mend) in spear_cfg.items():
        em = {"minecraft:sharpness": sharp, "minecraft:lunge": lunge, "minecraft:fire_aspect": fire, "minecraft:unbreaking": unb}
        el = [f"Filo {ROMAN[sharp]}", f"Estocada {ROMAN[lunge]}", f"Aspecto Igneo {ROMAN[fire]}", f"Irrompibilidad {ROMAN[unb]}"]
        if mend:
            em["minecraft:mending"] = 1
            el.append("Reparacion")
        al = ["Grado: Netherite"]
        out.append((f"T{t} Lanza", build_cmd(t, "minecraft:netherite_spear", "Lanza", em, el, al)))

    # 5. ESCUDO
    shield_cfg = {
        1: (0.05, 0.0, 0.0, 0.0, False, 1, False),
        2: (0.10, 0.05, 0.0, 0.0, False, 2, False),
        3: (0.15, 0.10, 0.10, 0.0, False, 2, True),
        4: (0.20, 0.15, 0.15, 0.3, False, 3, True),
        5: (0.30, 0.20, 0.20, 0.6, True, 3, True),
    }
    banner_extra = [
        'minecraft:base_color="red"',
        'minecraft:banner_patterns=[{pattern:"minecraft:stripe_bottom",color:"green"},{pattern:"minecraft:stripe_top",color:"green"},{pattern:"minecraft:border",color:"white"},{pattern:"minecraft:rhombus",color:"yellow"}]',
    ]
    for t, (spd, atk_spd, mine_eff, sneak, no_fall, unb, mend) in shield_cfg.items():
        em = {"minecraft:unbreaking": unb}
        el = [f"Irrompibilidad {ROMAN[unb]}"]
        if mend:
            em["minecraft:mending"] = 1
            el.append("Reparacion")
        attrs = [{"type": "minecraft:movement_speed", "id": attr_id(t, "shield", "spd"), "amount": spd, "operation": "add_multiplied_total", "slot": "offhand"}]
        al = [f"Velocidad: +{int(round(spd * 100))}%"]
        if atk_spd:
            attrs.append({"type": "minecraft:attack_speed", "id": attr_id(t, "shield", "aspd"), "amount": atk_spd, "operation": "add_multiplied_total", "slot": "offhand"})
            al.append(f"Vel. Ataque: +{int(round(atk_spd * 100))}%")
        if mine_eff:
            attrs.append({"type": "minecraft:mining_efficiency", "id": attr_id(t, "shield", "meff"), "amount": mine_eff, "operation": "add_multiplied_total", "slot": "offhand"})
            al.append(f"Vel. Minado: +{int(round(mine_eff * 100))}%")
        if sneak:
            attrs.append({"type": "minecraft:sneaking_speed", "id": attr_id(t, "shield", "sneak"), "amount": sneak, "operation": "add_value", "slot": "offhand"})
            al.append(f"Vel. Agachado: +{int(round(sneak * 100))}%")
        if no_fall:
            attrs.append({"type": "minecraft:fall_damage_multiplier", "id": attr_id(t, "shield", "nofall"), "amount": -1.0, "operation": "add_multiplied_base", "slot": "offhand"})
            al.append("Sin Daño de Caida")
        al.append("(En Offhand)")
        out.append((f"T{t} Escudo", build_cmd(t, "minecraft:shield", "Escudo", em, el, al, attrs=attrs, extra_components=banner_extra)))

    return out


def send(cmd: str) -> int:
    data = json.dumps({"command": cmd}, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(URL, data=data, headers=HEADERS, method="POST")
    with urllib.request.urlopen(req, timeout=10) as resp:
        return resp.status


def main() -> None:
    items = generate_all()
    all_cmds = []
    for label, cmd in items:
        all_cmds.append(cmd)
        status = send(cmd)
        print(f"{label} (len={len(cmd)}) -> HTTP {status}")

    out_path = os.path.join(OUT_DIR, "navidad_armas_extra_5tiers_commands.txt")
    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(all_cmds) + "\n")
    print(f"Guardados {len(all_cmds)} comandos en {out_path}")


if __name__ == "__main__":
    main()

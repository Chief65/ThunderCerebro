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

TIERS = {
    1: {
        "rarity_colors": [
            ("S", "#4BFD00"), ("U", "#47F504"), ("P", "#44EC08"), ("E", "#40E40C"), ("R", "#3CDB10")
        ],
        "stars_on": 1,
        "armor": {"head": 3.0, "chest": 8.0, "legs": 6.0, "feet": 3.0},
        "toughness": 3.0,
        "kb_res": 0.10,
        "max_health": 2.0,
        "attack_damage": 0.2,
        "attack_speed": 0.015,
        "burning_time": -0.05,
        "max_damage": {"head": 450, "chest": 650, "legs": 600, "feet": 520},
        "prot": 1,
        "proj_prot": 1,
        "fire_prot": 1,
        "blast_prot": 1,
        "thorns": 0,
        "unb": 1,
        "mending": False,
        "resp": 0,
        "aqua": False,
        "swift_sneak": 0,
        "feather": 1,
        "depth": 0,
        "soul": 0,
    },
    2: {
        "rarity_colors": [
            ("R", "#008DFF"), ("A", "#0AA1FF"), ("R", "#13B4FF"), ("A", "#1DC8FF")
        ],
        "stars_on": 2,
        "armor": {"head": 3.0, "chest": 8.0, "legs": 6.0, "feet": 3.0},
        "toughness": 3.0,
        "kb_res": 0.10,
        "max_health": 4.0,
        "attack_damage": 0.4,
        "attack_speed": 0.030,
        "burning_time": -0.10,
        "max_damage": {"head": 540, "chest": 790, "legs": 725, "feet": 630},
        "prot": 2,
        "proj_prot": 2,
        "fire_prot": 2,
        "blast_prot": 2,
        "thorns": 1,
        "unb": 2,
        "mending": False,
        "resp": 1,
        "aqua": False,
        "swift_sneak": 1,
        "feather": 2,
        "depth": 1,
        "soul": 1,
    },
    3: {
        "rarity_colors": [
            ("E", "#A84EDE"), ("P", "#9B45DF"), ("I", "#8E3CE0"), ("C", "#8033E1"), ("A", "#732AE2")
        ],
        "stars_on": 3,
        "armor": {"head": 3.0, "chest": 8.0, "legs": 6.0, "feet": 3.0},
        "toughness": 3.0,
        "kb_res": 0.10,
        "max_health": 6.0,
        "attack_damage": 0.6,
        "attack_speed": 0.045,
        "burning_time": -0.15,
        "max_damage": {"head": 630, "chest": 930, "legs": 850, "feet": 740},
        "prot": 3,
        "proj_prot": 2,
        "fire_prot": 2,
        "blast_prot": 2,
        "thorns": 1,
        "unb": 2,
        "mending": True,
        "resp": 2,
        "aqua": True,
        "swift_sneak": 2,
        "feather": 2,
        "depth": 2,
        "soul": 2,
    },
    4: {
        "rarity_colors": [
            ("M", "#B01111"), ("I", "#B61515"), ("T", "#BD1919"), ("I", "#C31E1E"), ("C", "#CA2222"), ("A", "#D02626")
        ],
        "stars_on": 4,
        "armor": {"head": 3.0, "chest": 8.0, "legs": 6.0, "feet": 3.0},
        "toughness": 3.0,
        "kb_res": 0.10,
        "max_health": 8.0,
        "attack_damage": 0.8,
        "attack_speed": 0.060,
        "burning_time": -0.20,
        "max_damage": {"head": 720, "chest": 1065, "legs": 975, "feet": 850},
        "prot": 4,
        "proj_prot": 3,
        "fire_prot": 3,
        "blast_prot": 3,
        "thorns": 2,
        "unb": 3,
        "mending": True,
        "resp": 2,
        "aqua": True,
        "swift_sneak": 2,
        "feather": 3,
        "depth": 2,
        "soul": 2,
    },
    5: {
        "rarity_colors": [
            ("D", "#FD9A00"), ("I", "#FAAE00"), ("V", "#F7C200"), ("I", "#F5D700"), ("N", "#F2EB00"), ("A", "#EFFF00")
        ],
        "stars_on": 5,
        "armor": {"head": 3.0, "chest": 8.0, "legs": 6.0, "feet": 3.0},
        "toughness": 3.0,
        "kb_res": 0.10,
        "max_health": 10.0,
        "attack_damage": 1.0,
        "attack_speed": 0.075,
        "burning_time": -0.25,
        "max_damage": {"head": 816, "chest": 1200, "legs": 1100, "feet": 960},
        "prot": 5,
        "proj_prot": 4,
        "fire_prot": 4,
        "blast_prot": 4,
        "thorns": 3,
        "unb": 3,
        "mending": True,
        "resp": 3,
        "aqua": True,
        "swift_sneak": 3,
        "feather": 4,
        "depth": 3,
        "soul": 3,
    },
}

PIECES = [
    ("head", "leather_helmet", "Casco", 12589092, "quartz", "host"),
    ("chest", "leather_chestplate", "Pechera", 12589092, "emerald", "vex"),
    ("legs", "leather_leggings", "Pantalones", 1333810, "gold", "eye"),
    ("feet", "leather_boots", "Botas", 12589092, "emerald", "flow"),
]

ROMAN = {1: "I", 2: "II", 3: "III", 4: "IV", 5: "V"}


def grad_text(text: str, c1: tuple[int, int, int], c2: tuple[int, int, int], bold: bool = True) -> list[dict]:
    n = max(1, len(text) - 1)
    out = []
    for i, ch in enumerate(text):
        t = i / n if len(text) > 1 else 0.0
        r = int(c1[0] + (c2[0] - c1[0]) * t)
        g = int(c1[1] + (c2[1] - c1[1]) * t)
        b = int(c1[2] + (c2[2] - c1[2]) * t)
        out.append({"text": ch, "color": f"#{r:02X}{g:02X}{b:02X}", "bold": bold, "italic": False})
    return out


def attr_id(tier: int, slot: str, attr_name: str) -> str:
    return f"minecraft:{uuid.uuid5(uuid.NAMESPACE_DNS, f'thundermc.navidad.t{tier}.{slot}.{attr_name}')}"


def fmt_num(val: float) -> str:
    return f"{val:g}"


def build_item_command(tier: int, slot: str, mc_item: str, piece_label: str, color_dec: int, trim_mat: str, trim_pat: str) -> str:
    cfg = TIERS[tier]

    custom_name = {
        "text": "",
        "extra": [
            {"text": "🎄 ", "color": "#00E639", "bold": False, "italic": False},
            {"text": "Navi", "color": "#00EB3B", "bold": True, "italic": False},
            {"text": f"{piece_label} ", "color": "#FF1424", "bold": True, "italic": False},
            {"text": str(tier), "color": "#FFD500", "bold": True, "italic": False},
        ],
    }

    # Encantamientos
    ench_map: dict[str, int] = {
        "minecraft:protection": cfg["prot"],
        "minecraft:projectile_protection": cfg["proj_prot"],
        "minecraft:fire_protection": cfg["fire_prot"],
        "minecraft:blast_protection": cfg["blast_prot"],
        "minecraft:unbreaking": cfg["unb"],
    }
    ench_lore = [
        f"Proteccion {ROMAN[cfg['prot']]}",
        f"Prot. Proyectiles {ROMAN[cfg['proj_prot']]}",
        f"Prot. Fuego {ROMAN[cfg['fire_prot']]}",
        f"Prot. Explosiones {ROMAN[cfg['blast_prot']]}",
    ]
    if slot == "head":
        if cfg["resp"] > 0:
            ench_map["minecraft:respiration"] = cfg["resp"]
            ench_lore.append(f"Respiracion {ROMAN[cfg['resp']]}")
        if cfg["aqua"]:
            ench_map["minecraft:aqua_affinity"] = 1
            ench_lore.append("Afinidad Acuatica")
    elif slot == "legs" and cfg["swift_sneak"] > 0:
        ench_map["minecraft:swift_sneak"] = cfg["swift_sneak"]
        ench_lore.append(f"Sigilo Veloz {ROMAN[cfg['swift_sneak']]}")
    elif slot == "feet":
        ench_map["minecraft:feather_falling"] = cfg["feather"]
        ench_lore.append(f"Caida de Pluma {ROMAN[cfg['feather']]}")
        if cfg["depth"] > 0:
            ench_map["minecraft:depth_strider"] = cfg["depth"]
            ench_lore.append(f"Agilidad Acuatica {ROMAN[cfg['depth']]}")
        if cfg["soul"] > 0:
            ench_map["minecraft:soul_speed"] = cfg["soul"]
            ench_lore.append(f"Velocidad de Alma {ROMAN[cfg['soul']]}")
    ench_lore.append(f"Irrompibilidad {ROMAN[cfg['unb']]}")
    if cfg["mending"]:
        ench_map["minecraft:mending"] = 1
        ench_lore.append("Reparacion")

    # Atributos
    attrs = [
        {"type": "minecraft:armor", "id": attr_id(tier, slot, "armor"), "amount": cfg["armor"][slot], "operation": "add_value", "slot": slot},
        {"type": "minecraft:armor_toughness", "id": attr_id(tier, slot, "toughness"), "amount": cfg["toughness"], "operation": "add_value", "slot": slot},
    ]
    if cfg["kb_res"] > 0:
        attrs.append({"type": "minecraft:knockback_resistance", "id": attr_id(tier, slot, "kb"), "amount": cfg["kb_res"], "operation": "add_value", "slot": slot})
    attrs.extend([
        {"type": "minecraft:max_health", "id": attr_id(tier, slot, "hp"), "amount": cfg["max_health"], "operation": "add_value", "slot": slot},
        {"type": "minecraft:attack_damage", "id": attr_id(tier, slot, "atk"), "amount": cfg["attack_damage"], "operation": "add_value", "slot": slot},
        {"type": "minecraft:attack_speed", "id": attr_id(tier, slot, "spd"), "amount": cfg["attack_speed"], "operation": "add_multiplied_base", "slot": slot},
        {"type": "minecraft:burning_time", "id": attr_id(tier, slot, "burn"), "amount": cfg["burning_time"], "operation": "add_multiplied_base", "slot": slot},
    ])

    # Lore
    lore: list[object] = [
        {"text": "ꜱᴇᴛ ɴᴀᴠɪᴅᴀᴅ 2026", "color": "dark_gray", "italic": False},
        "",
    ]
    for eline in ench_lore:
        lore.append({"text": f" {eline}", "color": "gray", "italic": False})

    hp_hearts = fmt_num(cfg["max_health"] / 2.0)
    atk_str = fmt_num(cfg["attack_damage"])
    spd_str = fmt_num(round(cfg["attack_speed"] * 100, 2))
    burn_str = fmt_num(round(abs(cfg["burning_time"]) * 100, 2))

    rarity_extra = [
        {"text": "⁂ ", "color": "dark_gray", "italic": False},
        *[{"text": ch, "color": col, "bold": True, "italic": False} for ch, col in cfg["rarity_colors"]],
        {"text": " " + "⭐" * cfg["stars_on"], "color": "yellow", "italic": False},
    ]
    if cfg["stars_on"] < 5:
        rarity_extra.append({"text": "⭐" * (5 - cfg["stars_on"]), "color": "gray", "italic": False})

    lore.extend([
        "",
        {"text": " ᴀᴛʀɪʙᴜᴛᴏꜱ", "color": "dark_gray", "italic": False},
        {"text": f" Ataque: +{atk_str}", "color": "gray", "italic": False},
        {"text": f" Vida Extra: +{hp_hearts}❤", "color": "gray", "italic": False},
        {"text": f" Vel. Ataque: +{spd_str}%", "color": "gray", "italic": False},
        {"text": f" Quemadura: -{burn_str}%", "color": "gray", "italic": False},
        {"text": " Grado: Netherite", "color": "gray", "italic": False},
        "",
        {"text": " ", "italic": False, "extra": rarity_extra},
    ])

    # Construir SNBT para /minecraft:give
    attrs_snbt = ",".join(
        f'{{type:"{a["type"]}",id:"{a["id"]}",amount:{a["amount"]}d,operation:"{a["operation"]}",slot:"{a["slot"]}"}}'
        for a in attrs
    )
    ench_snbt = ",".join(f'"{k}":{v}' for k, v in ench_map.items())
    cname_json = json.dumps(custom_name, ensure_ascii=False, separators=(",", ":"))
    lore_json = json.dumps(lore, ensure_ascii=False, separators=(",", ":"))
    max_dmg = cfg["max_damage"][slot]

    cmd = (
        f"minecraft:give Dragonmil65 minecraft:{mc_item}["
        f"minecraft:dyed_color={color_dec},"
        f'minecraft:trim={{material:"minecraft:{trim_mat}",pattern:"minecraft:{trim_pat}"}},'
        f"minecraft:custom_name={cname_json},"
        f"minecraft:lore={lore_json},"
        f"minecraft:enchantments={{{ench_snbt}}},"
        f"minecraft:attribute_modifiers=[{attrs_snbt}],"
        f"minecraft:max_damage={max_dmg},"
        f'minecraft:tooltip_style="thundermc:navidad",'
        f'minecraft:damage_resistant={{types:"#minecraft:is_fire"}},'
        f'minecraft:tooltip_display={{hidden_components:["minecraft:dyed_color","minecraft:trim","minecraft:enchantments","minecraft:attribute_modifiers"]}}'
        f"] 1"
    )
    return cmd


def send(cmd: str) -> int:
    data = json.dumps({"command": cmd}, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(URL, data=data, headers=HEADERS, method="POST")
    with urllib.request.urlopen(req, timeout=10) as resp:
        return resp.status


def main() -> None:
    all_cmds = []
    for tier in range(1, 6):
        for slot, mc_item, piece_label, color_dec, trim_mat, trim_pat in PIECES:
            cmd = build_item_command(tier, slot, mc_item, piece_label, color_dec, trim_mat, trim_pat)
            all_cmds.append(cmd)
            status = send(cmd)
            print(f"T{tier} {piece_label} (len={len(cmd)}) -> HTTP {status}")

    out_path = os.path.join(OUT_DIR, "navidad_5tiers_commands.txt")
    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(all_cmds) + "\n")
    print(f"Guardados {len(all_cmds)} comandos en {out_path}")


if __name__ == "__main__":
    main()

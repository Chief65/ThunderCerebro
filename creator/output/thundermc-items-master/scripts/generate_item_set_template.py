"""
Plantilla generadora de sets de armadura de 5 tiers en formato Data Components (/give) 1.21.11
siguiendo el estándar oficial de ThunderMC (basado en el Set Navidad 2026).
"""

import json
import uuid
from item_style_helper import quality_line_component, to_small_caps

# Configuración del evento / set (personalizable)
PLAYER_TARGET = "Dragonmil65"
EVENT_EMOJI = "🎄"
EVENT_EMOJI_COLOR = "#00E639"
PREFIX_TEXT = "Navi"
PREFIX_COLOR = "#00EB3B"
PIECE_COLOR = "#FF1424"
TIER_COLOR = "#FFD500"
SUBTITLE_TEXT = to_small_caps("set navidad 2026")
TOOLTIP_STYLE = "thundermc:navidad"  # Dejar None si no se usa tooltip_style custom

TIERS = {
    1: {"quality": "SUPER", "health": 2.0, "dmg": 0.2, "atk_spd": 0.015, "burn": -0.05, "prot": 1, "unb": 1, "mending": False, "dur": {"head": 450, "chest": 650, "legs": 600, "feet": 520}},
    2: {"quality": "RARA", "health": 4.0, "dmg": 0.4, "atk_spd": 0.030, "burn": -0.10, "prot": 2, "unb": 2, "mending": False, "dur": {"head": 540, "chest": 790, "legs": 725, "feet": 630}},
    3: {"quality": "EPICA", "health": 6.0, "dmg": 0.6, "atk_spd": 0.045, "burn": -0.15, "prot": 3, "unb": 2, "mending": True, "dur": {"head": 630, "chest": 930, "legs": 850, "feet": 740}},
    4: {"quality": "MITICA", "health": 8.0, "dmg": 0.8, "atk_spd": 0.060, "burn": -0.20, "prot": 4, "unb": 3, "mending": True, "dur": {"head": 720, "chest": 1065, "legs": 975, "feet": 850}},
    5: {"quality": "DIVINA", "health": 10.0, "dmg": 1.0, "atk_spd": 0.075, "burn": -0.25, "prot": 5, "unb": 3, "mending": True, "dur": {"head": 810, "chest": 1200, "legs": 1100, "feet": 960}},
}

PIECES = [
    ("head", "minecraft:leather_helmet", "Casco ", 3.0, 12589092, "minecraft:quartz", "minecraft:host"),
    ("chest", "minecraft:leather_chestplate", "Pechera ", 8.0, 12589092, "minecraft:emerald", "minecraft:vex"),
    ("legs", "minecraft:leather_leggings", "Pantalones ", 6.0, 1333810, "minecraft:gold", "minecraft:eye"),
    ("feet", "minecraft:leather_boots", "Botas ", 3.0, 12589092, "minecraft:emerald", "minecraft:flow"),
]

ROMAN = {1: "I", 2: "II", 3: "III", 4: "IV", 5: "V"}


def det_uuid(seed: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"thundermc.{seed}"))


def line(text: str, color: str = "gray") -> dict:
    return {"text": text, "color": color, "italic": False}


def build_command(tier_num: int, slot: str, mat: str, piece_label: str, armor_val: float, dye: int, trim_mat: str, trim_pat: str) -> str:
    t = TIERS[tier_num]
    custom_name = {
        "text": "",
        "extra": [
            {"text": f"{EVENT_EMOJI} ", "color": EVENT_EMOJI_COLOR, "bold": False, "italic": False},
            {"text": PREFIX_TEXT, "color": PREFIX_COLOR, "bold": True, "italic": False},
            {"text": piece_label, "color": PIECE_COLOR, "bold": True, "italic": False},
            {"text": str(tier_num), "color": TIER_COLOR, "bold": True, "italic": False},
        ],
    }

    ench_lore = [
        line(f" Proteccion {ROMAN[t['prot']]}"),
        line(f" Irrompibilidad {ROMAN[t['unb']]}"),
    ]
    if t["mending"]:
        ench_lore.append(line(" Reparacion"))

    hearts = int(t["health"] / 2)
    lore = [
        line(SUBTITLE_TEXT, "dark_gray"),
        "",
        *ench_lore,
        "",
        line(f" {to_small_caps('atributos')}", "dark_gray"),
        line(f" Ataque: +{t['dmg']}"),
        line(f" Vida Extra: +{hearts}❤"),
        line(f" Vel. Ataque: +{t['atk_spd'] * 100:.1f}%".replace(".0%", "%")),
        line(f" Quemadura: {int(t['burn'] * 100)}%"),
        line(" Grado: Netherite"),
        "",
        quality_line_component(t["quality"]),
    ]

    enchs = {"minecraft:protection": t["prot"], "minecraft:unbreaking": t["unb"]}
    if t["mending"]:
        enchs["minecraft:mending"] = 1

    attrs = [
        ("minecraft:armor", armor_val, "add_value"),
        ("minecraft:armor_toughness", 3.0, "add_value"),
        ("minecraft:knockback_resistance", 0.1, "add_value"),
        ("minecraft:max_health", t["health"], "add_value"),
        ("minecraft:attack_damage", t["dmg"], "add_value"),
        ("minecraft:attack_speed", t["atk_spd"], "add_multiplied_base"),
        ("minecraft:burning_time", t["burn"], "add_multiplied_base"),
    ]
    attr_str = ",".join(
        f'{{type:"{a_type}",id:"minecraft:{det_uuid(f"set.{tier_num}.{slot}.{a_type}")}",amount:{val}d,operation:"{op}",slot:"{slot}"}}'
        for a_type, val, op in attrs
    )

    components = [
        f"minecraft:dyed_color={dye}",
        f'minecraft:trim={{material:"{trim_mat}",pattern:"{trim_pat}"}}',
        f"minecraft:custom_name={json.dumps(custom_name, ensure_ascii=False, separators=(',', ':'))}",
        f"minecraft:lore={json.dumps(lore, ensure_ascii=False, separators=(',', ':'))}",
        f"minecraft:enchantments={json.dumps(enchs, separators=(',', ':'))}",
        f"minecraft:attribute_modifiers=[{attr_str}]",
        f"minecraft:max_damage={t['dur'][slot]}",
        'minecraft:damage_resistant={types:"#minecraft:is_fire"}',
        'minecraft:tooltip_display={hidden_components:["minecraft:dyed_color","minecraft:trim","minecraft:enchantments","minecraft:attribute_modifiers"]}',
    ]
    if TOOLTIP_STYLE:
        components.insert(-2, f'minecraft:tooltip_style="{TOOLTIP_STYLE}"')

    return f"minecraft:give {PLAYER_TARGET} {mat}[{','.join(components)}] 1"


if __name__ == "__main__":
    cmds = [build_command(t, *p) for t in TIERS for p in PIECES]
    with open("generated_set_commands.txt", "w", encoding="utf-8") as f:
        f.write("\n".join(cmds))
    print(f"Generados {len(cmds)} comandos en generated_set_commands.txt")

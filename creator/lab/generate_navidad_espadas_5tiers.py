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

ROMAN = {1: "I", 2: "II", 3: "III", 4: "IV", 5: "V", 6: "VI", 7: "VII", 8: "VIII", 9: "IX", 10: "X"}

TIERS = {
    1: {
        "rarity_colors": [("S", "#4BFD00"), ("U", "#47F504"), ("P", "#44EC08"), ("E", "#40E40C"), ("R", "#3CDB10")],
        "stars_on": 1,
        "extra_dmg": 0.5,
        "sharpness": 4,
        "smite": 2,
        "bane": 2,
        "fire_aspect": 1,
        "looting": 1,
        "sweeping": 1,
        "knockback": 1,
        "unbreaking": 1,
        "mending": False,
        "breach": 0,
    },
    2: {
        "rarity_colors": [("R", "#008DFF"), ("A", "#0AA1FF"), ("R", "#13B4FF"), ("A", "#1DC8FF")],
        "stars_on": 2,
        "extra_dmg": 1.0,
        "sharpness": 5,
        "smite": 3,
        "bane": 3,
        "fire_aspect": 1,
        "looting": 2,
        "sweeping": 1,
        "knockback": 1,
        "unbreaking": 2,
        "mending": False,
        "breach": 0,
    },
    3: {
        "rarity_colors": [("E", "#A84EDE"), ("P", "#9B45DF"), ("I", "#8E3CE0"), ("C", "#8033E1"), ("A", "#732AE2")],
        "stars_on": 3,
        "extra_dmg": 1.5,
        "sharpness": 7,
        "smite": 4,
        "bane": 4,
        "fire_aspect": 2,
        "looting": 2,
        "sweeping": 2,
        "knockback": 1,
        "unbreaking": 2,
        "mending": True,
        "breach": 1,
    },
    4: {
        "rarity_colors": [("M", "#B01111"), ("I", "#B61515"), ("T", "#BD1919"), ("I", "#C31E1E"), ("C", "#CA2222"), ("A", "#D02626")],
        "stars_on": 4,
        "extra_dmg": 2.0,
        "sharpness": 8,
        "smite": 5,
        "bane": 5,
        "fire_aspect": 2,
        "looting": 3,
        "sweeping": 2,
        "knockback": 2,
        "unbreaking": 3,
        "mending": True,
        "breach": 1,
    },
    5: {
        "rarity_colors": [("D", "#FD9A00"), ("I", "#FAAE00"), ("V", "#F7C200"), ("I", "#F5D700"), ("N", "#F2EB00"), ("A", "#EFFF00")],
        "stars_on": 5,
        "extra_dmg": 3.0,
        "sharpness": 10,
        "smite": 5,
        "bane": 5,
        "fire_aspect": 2,
        "looting": 3,
        "sweeping": 3,
        "knockback": 2,
        "unbreaking": 3,
        "mending": True,
        "breach": 2,
    },
}


def attr_id(tier: int, name: str) -> str:
    return f"minecraft:{uuid.uuid5(uuid.NAMESPACE_DNS, f'thundermc.navidad.sword.t{tier}.{name}')}"


def fmt_num(val: float) -> str:
    return f"{val:g}"


def build_sword_command(tier: int) -> str:
    cfg = TIERS[tier]

    custom_name = {
        "text": "",
        "extra": [
            {"text": "🎄 ", "color": "#00E639", "bold": False, "italic": False},
            {"text": "Navi", "color": "#00EB3B", "bold": True, "italic": False},
            {"text": "Espada ", "color": "#FF1424", "bold": True, "italic": False},
            {"text": str(tier), "color": "#FFD500", "bold": True, "italic": False},
        ],
    }

    ench_map: dict[str, int] = {
        "minecraft:sharpness": cfg["sharpness"],
        "minecraft:smite": cfg["smite"],
        "minecraft:bane_of_arthropods": cfg["bane"],
        "minecraft:fire_aspect": cfg["fire_aspect"],
        "minecraft:looting": cfg["looting"],
        "minecraft:sweeping_edge": cfg["sweeping"],
        "minecraft:unbreaking": cfg["unbreaking"],
    }
    ench_lore = [
        f"Filo {ROMAN[cfg['sharpness']]}",
        f"Castigo {ROMAN[cfg['smite']]}",
        f"Perd. Artropodos {ROMAN[cfg['bane']]}",
        f"Aspecto Igneo {ROMAN[cfg['fire_aspect']]}",
        f"Saqueo {ROMAN[cfg['looting']]}",
        f"Filo Arrasador {ROMAN[cfg['sweeping']]}",
        f"Irrompibilidad {ROMAN[cfg['unbreaking']]}",
    ]
    if cfg["mending"]:
        ench_map["minecraft:mending"] = 1
        ench_lore.append("Reparacion")
    if cfg["breach"] > 0:
        ench_map["minecraft:breach"] = cfg["breach"]

    attrs = [
        {"type": "minecraft:attack_damage", "id": "minecraft:base_attack_damage", "amount": 7.0, "operation": "add_value", "slot": "mainhand"},
        {"type": "minecraft:attack_speed", "id": "minecraft:base_attack_speed", "amount": -2.4, "operation": "add_value", "slot": "mainhand"},
        {"type": "minecraft:attack_damage", "id": attr_id(tier, "extra_dmg"), "amount": cfg["extra_dmg"], "operation": "add_value", "slot": "mainhand"},
    ]

    lore: list[object] = [
        {"text": "ꜱᴇᴛ ɴᴀᴠɪᴅᴀᴅ 2026", "color": "dark_gray", "italic": False},
        "",
    ]
    for eline in ench_lore:
        lore.append({"text": f" {eline}", "color": "gray", "italic": False})

    lore.extend([
        "",
        {"text": " ᴀᴛʀɪʙᴜᴛᴏꜱ", "color": "dark_gray", "italic": False},
        {"text": f" Daño Extra: +{fmt_num(cfg['extra_dmg'])}", "color": "gray", "italic": False},
    ])
    if cfg["breach"] > 0:
        lore.append({"text": f" Brecha: {ROMAN[cfg['breach']]}", "color": "gray", "italic": False})
    lore.append({"text": " Grado: Netherite", "color": "gray", "italic": False})

    rarity_extra = [
        {"text": "⁂ ", "color": "dark_gray", "italic": False},
        *[{"text": ch, "color": col, "bold": True, "italic": False} for ch, col in cfg["rarity_colors"]],
        {"text": " " + "⭐" * cfg["stars_on"], "color": "yellow", "italic": False},
    ]
    if cfg["stars_on"] < 5:
        rarity_extra.append({"text": "⭐" * (5 - cfg["stars_on"]), "color": "gray", "italic": False})

    lore.extend([
        "",
        {"text": " ", "italic": False, "extra": rarity_extra},
    ])

    attrs_snbt = ",".join(
        f'{{type:"{a["type"]}",id:"{a["id"]}",amount:{a["amount"]}d,operation:"{a["operation"]}",slot:"{a["slot"]}"}}'
        for a in attrs
    )
    ench_snbt = ",".join(f'"{k}":{v}' for k, v in ench_map.items())
    cname_json = json.dumps(custom_name, ensure_ascii=False, separators=(",", ":"))
    lore_json = json.dumps(lore, ensure_ascii=False, separators=(",", ":"))

    cmd = (
        f"minecraft:give Dragonmil65 minecraft:netherite_sword["
        f"minecraft:custom_name={cname_json},"
        f"minecraft:lore={lore_json},"
        f"minecraft:enchantments={{{ench_snbt}}},"
        f"minecraft:attribute_modifiers=[{attrs_snbt}],"
        f'minecraft:tooltip_style="thundermc:navidad",'
        f'minecraft:tooltip_display={{hidden_components:["minecraft:enchantments","minecraft:attribute_modifiers"]}}'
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
        cmd = build_sword_command(tier)
        all_cmds.append(cmd)
        status = send(cmd)
        print(f"T{tier} Espada (len={len(cmd)}) -> HTTP {status}")

    out_path = os.path.join(OUT_DIR, "navidad_espadas_5tiers_commands.txt")
    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(all_cmds) + "\n")
    print(f"Guardados {len(all_cmds)} comandos en {out_path}")


if __name__ == "__main__":
    main()

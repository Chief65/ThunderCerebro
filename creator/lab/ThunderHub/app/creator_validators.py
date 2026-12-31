"""
Validadores deterministas de 0 tokens y Compiladores Compact-DSL -> Entregable Final
para los Creadores Acertados de Fase 1: Menus, Items y Lores.
"""
from __future__ import annotations

import base64
import math
import re
from typing import Any

import yaml

from . import gui_texture_gen

# Escala oficial inmutable de 6 calidades ThunderMC (wiki/concepts/estandar-calidades-items.md)
QUALITY_SPECS: dict[str, dict[str, Any]] = {
    "SUPER": {
        "stars": 1,
        "name_hex": "&#3CDB10",
        "lore_line": " &8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐",
        "max_damage_guide": 8.0,
    },
    "RARA": {
        "stars": 2,
        "name_hex": "&#1DC8FF",
        "lore_line": " &8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐",
        "max_damage_guide": 9.5,
    },
    "EPICA": {
        "stars": 3,
        "name_hex": "&#732AE2",
        "lore_line": " &8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐",
        "max_damage_guide": 11.0,
    },
    "MITICA": {
        "stars": 4,
        "name_hex": "&#D02626",
        "lore_line": " &8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐",
        "max_damage_guide": 12.5,
    },
    "DIVINA": {
        "stars": 5,
        "name_hex": "&#EFFF00",
        "lore_line": " &8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐",
        "max_damage_guide": 14.0,
    },
    "LIMITED": {
        "stars": 5,
        "name_hex": "&#5489FF",
        "lore_line": " &8⁂ &#FF4B4B&l¡&#FF8B2D&lL&#FFD031&lI&#DCFF39&lM&#A5FF3F&lI&#6DFF45&lT&#3BFFC7&lE&#58D0FF&lD&#5489FF&l! &#FD9A00&m⭐&#FAB300&m⭐&#F6CD00&m⭐&#F3E600&m⭐&#EFFF00&m⭐",
        "max_damage_guide": 14.5,
    },
}

LEGACY_DM_FLAGS = ("hide_attributes", "hide_enchantments", "hide_effects", "hide_all_flags", "hide_unbreakable")
AI_CLICHE_PATTERNS = (
    r"albores del tiempo",
    r"poder ancestral inimaginable",
    r"solo los mas valientes",
    r"forjad[oa] por los dioses antiguos",
    r"poder infinito",
)

MC_COLOR_RE = re.compile(r"(?:&|§)#[0-9a-fA-F]{6}|(?:&|§)[0-9a-fk-orA-FK-OR]")


def strip_mc_colors(text: str) -> str:
    return MC_COLOR_RE.sub("", str(text or ""))


def _slug_cmd(raw: str, fallback: str = "thunder_item") -> str:
    s = re.sub(r"[^a-z0-9_]+", "_", str(raw or "").lower()).strip("_")
    return s[:32] or fallback


def _normalize_rarity(raw: str) -> str:
    up = str(raw or "EPICA").upper().strip()
    aliases = {"LIMITADA": "LIMITED", "JACKPOT": "LIMITED", "COMUN": "SUPER", "MÍTICA": "MITICA", "ÉPICA": "EPICA"}
    up = aliases.get(up, up)
    return up if up in QUALITY_SPECS else "EPICA"


# ============================================================================
# 1. COMPILADORES DETERMINISTAS (COMPACT DSL -> YAML + PREVIEW)
# ============================================================================

def compile_menu_dsl(dsl: dict[str, Any], modality: str = "survival") -> tuple[str, dict[str, Any]]:
    """Compila el JSON compacto de un menu a YAML DeluxeMenus 1.21.11 + preview GUI + textura opcional."""
    title = str(dsl.get("title") or "Menu Thunder").strip()
    cmd = _slug_cmd(dsl.get("open_command") or title, "menu_thunder")
    raw_size = int(dsl.get("size") or 36)
    size = 54 if raw_size >= 45 else (36 if raw_size >= 28 else 27)
    rows = size // 9
    textured = bool(dsl.get("textured", False))
    menu_title = str(dsl.get("menu_title") or f"&0&l|&r &0{modality.capitalize()} » &#FFF275{title[:16]}").strip()
    vanilla_menu_title = menu_title

    ia_ns = "thunder_ui"
    if textured and ":offset_" not in menu_title:
        menu_title = f"&f:offset_-8::{ia_ns}_{cmd}_gui:"

    dm_items: dict[str, Any] = {}
    slot_styles: dict[int, str] = {s: "empty" for s in range(size)}
    raw_items = dsl.get("items") or []

    for idx, it in enumerate(raw_items):
        if not isinstance(it, dict):
            continue
        key = re.sub(r"[^A-Za-z0-9_]+", "_", str(it.get("key") or f"Item_{idx+1}")).strip("_") or f"Item_{idx+1}"
        # Garantizar clave unica
        base_key = key
        n = 2
        while key in dm_items:
            key = f"{base_key}_{n}"
            n += 1

        mat = str(it.get("material") or "PAPER").strip()
        if not mat.lower().startswith("head-"):
            mat = mat.upper().replace(" ", "_")

        item_obj: dict[str, Any] = {"material": mat}
        if isinstance(it.get("slots"), list) and it["slots"]:
            clean_slots = [int(s) for s in it["slots"] if isinstance(s, (int, float)) and 0 <= int(s) < size]
            if clean_slots:
                item_obj["slots"] = clean_slots
                for s in clean_slots:
                    slot_styles[s] = "navbar" if s >= size - 9 else "normal"
        else:
            sl = int(it.get("slot", 0))
            item_obj["slot"] = sl
            if 0 <= sl < size:
                slot_styles[sl] = "milestone" if it.get("glow") else ("navbar" if sl >= size - 9 else "normal")

        amt = int(it.get("amount") or 1)
        if amt > 1:
            item_obj["amount"] = min(64, amt)

        item_obj["display_name"] = str(it.get("name") or it.get("display_name") or f"&#FFF275{key}")
        flags = list(it.get("item_flags") or [])
        if not flags and "GLASS_PANE" not in mat:
            flags = ["HIDE_ATTRIBUTES", "HIDE_ENCHANTS", "HIDE_ADDITIONAL_TOOLTIP"]
        if flags:
            item_obj["item_flags"] = flags

        if it.get("glow") and not it.get("enchantments"):
            item_obj["enchantments"] = ["UNBREAKING;1"]
        elif isinstance(it.get("enchantments"), list) and it["enchantments"]:
            item_obj["enchantments"] = [str(e) for e in it["enchantments"]]

        if it.get("trim_material") and it.get("trim_pattern"):
            item_obj["trim_material"] = str(it["trim_material"]).upper()
            item_obj["trim_pattern"] = str(it["trim_pattern"]).upper()

        lore = it.get("lore")
        if isinstance(lore, list) and lore:
            item_obj["lore"] = [str(line) for line in lore]

        cmds = it.get("commands") or it.get("left_click_commands")
        if isinstance(cmds, list) and cmds:
            item_obj["left_click_commands"] = [str(c) for c in cmds]

        dm_items[key] = item_obj

    spec: dict[str, Any] = {
        "menu_title": menu_title,
        "open_command": [cmd],
        "register_command": True,
        "size": size,
        "update_interval": 2,
        "open_requirement": {"requirements": {}},
        "items": dm_items,
    }
    if textured:
        spec["open_requirement"] = {
            "requirements": {
                "solo_java_para_textura": {
                    "type": "string equals ignorecase",
                    "input": "%floodgate_is_bedrock%",
                    "output": "false",
                }
            },
            "deny_commands": [f"[openguimenu] {cmd}_vanilla"],
        }

    yaml_text = (
        f"# DeluxeMenus 1.21.11 — {title} ({modality})\n"
        f"# Compilado por El Creador (ThunderHub)\n"
        + yaml.safe_dump(spec, sort_keys=False, allow_unicode=True, width=140)
    )

    tex_b64 = ""
    tex_info = None
    if textured:
        png_bytes, tex_info = gui_texture_gen.generate_gui_texture_png(
            title=f"{modality.upper()} · {title}"[:28],
            modality=modality if modality in gui_texture_gen.THEMES else "survival",
            rows=rows,
            slot_styles=slot_styles,
            include_player_inv=True,
            show_progress_trim=True,
        )
        tex_b64 = "data:image/png;base64," + base64.b64encode(png_bytes).decode("ascii")

    preview = {
        "kind": "menu",
        "title": title,
        "vanilla_menu_title": vanilla_menu_title,
        "size": size,
        "rows": rows,
        "textured": textured,
        "texture_data_url": tex_b64,
        "texture_info": tex_info,
        "spec": spec,
    }
    return yaml_text, preview


def _calc_combat_math(dsl: dict[str, Any]) -> dict[str, Any]:
    """Calcula DPS, EHP y TTK reales con formulas de Minecraft Java 1.21.11."""
    cat = str(dsl.get("category") or "weapon").lower()
    ench = {str(k).upper(): int(v) for k, v in (dsl.get("enchantments") or {}).items() if isinstance(v, (int, float))}
    sharp = ench.get("SHARPNESS", 0)
    prot = ench.get("PROTECTION", 0)

    if cat in ("weapon", "sword", "axe", "bow", "trident", "mace"):
        base_dmg = float(dsl.get("attack_damage") or 7.0)
        atk_spd = max(0.4, min(4.0, float(dsl.get("attack_speed") or 1.6)))
        sharp_bonus = (0.5 * sharp + 0.5) if sharp > 0 else 0.0
        hit_dmg = round(base_dmg + sharp_bonus, 2)
        raw_dps = round(hit_dmg * atk_spd, 2)

        # Contra jugador referencia Full Diamond Prot IV (A=20, T=8, EPF=16 -> R_prot=64%)
        r_armor_pvp = min(20.0, max(20.0 / 5.0, 20.0 - (4.0 * hit_dmg) / (8.0 + 8.0))) / 25.0
        r_prot_pvp = min(20.0, 16.0) / 25.0
        eff_hit_pvp = hit_dmg * (1.0 - r_armor_pvp) * (1.0 - r_prot_pvp)
        eff_dps_pvp = max(0.1, eff_hit_pvp * atk_spd)
        ttk_pvp = round(20.0 / eff_dps_pvp, 2)

        # Contra mob mazmorra tier medio (80 HP, Armor 8)
        r_armor_mob = min(20.0, max(8.0 / 5.0, 8.0 - (4.0 * hit_dmg) / 8.0)) / 25.0
        eff_dps_mob = max(0.1, hit_dmg * (1.0 - r_armor_mob) * atk_spd)
        ttk_mob = round(80.0 / eff_dps_mob, 2)
        return {
            "category": "weapon",
            "hit_damage": hit_dmg,
            "raw_dps": raw_dps,
            "pvp_eff_dps": round(eff_dps_pvp, 2),
            "ttk_pvp_seconds": ttk_pvp,
            "ttk_mob_80hp_seconds": ttk_mob,
        }

    # Armadura / escudo / accesorio
    armor = float(dsl.get("armor") or 0.0)
    tough = float(dsl.get("toughness") or 0.0)
    max_hp_bonus = float(dsl.get("max_health_bonus") or 0.0)
    total_hp = 20.0 + max_hp_bonus
    # Estimar pieza vs set contra golpe de 12 dmg
    a_eval = min(20.0, armor if armor >= 12 else armor + 14.0)
    r_armor = min(20.0, max(a_eval / 5.0, a_eval - (4.0 * 12.0) / (tough + 8.0))) / 25.0
    r_prot = min(20.0, float(prot) * 4.0) / 25.0
    mitigation = 1.0 - (1.0 - r_armor) * (1.0 - r_prot)
    ehp = round(total_hp / max(0.05, 1.0 - mitigation), 1)
    return {
        "category": cat,
        "armor": armor,
        "toughness": tough,
        "max_health_bonus": max_hp_bonus,
        "mitigation_pct": round(mitigation * 100.0, 1),
        "estimated_ehp": ehp,
    }


def compile_item_dsl(dsl: dict[str, Any], modality: str = "survival") -> tuple[str, dict[str, Any]]:
    """Compila el Compact DSL de un Item RPG a YAML canonico + calidad oficial exacta + matematicas 1.21.11."""
    rarity = _normalize_rarity(dsl.get("rarity"))
    qspec = QUALITY_SPECS[rarity]
    raw_name = strip_mc_colors(str(dsl.get("name") or "Reliquia Thunder")).strip()
    display_name = f"{qspec['name_hex']}&l{raw_name}"
    item_id = _slug_cmd(dsl.get("id") or raw_name, "thunder_item")
    material = str(dsl.get("material") or "DIAMOND_SWORD").upper().replace(" ", "_")
    target_format = str(dsl.get("target_format") or "executableitems").lower()
    enchants = {str(k).upper(): int(v) for k, v in (dsl.get("enchantments") or {}).items() if isinstance(v, (int, float))}
    ability = dsl.get("ability") if isinstance(dsl.get("ability"), dict) else {}

    # Construir lore canonico ensamblado deterministamente (garantiza 100% precision en calidad!)
    lore_lines: list[str] = [qspec["lore_line"], ""]
    stats_lines = dsl.get("lore_stats") or []
    if stats_lines:
        lore_lines.extend(str(x) for x in stats_lines)
    else:
        if dsl.get("attack_damage"):
            lore_lines.append(f" &8| &fDano Base: &#FEEB00{dsl['attack_damage']}")
        if dsl.get("armor"):
            lore_lines.append(f" &8| &fArmadura: &#34B0F3+{dsl['armor']}")
        if dsl.get("max_health_bonus"):
            lore_lines.append(f" &8| &fVida Extra: &#59E91F+{dsl['max_health_bonus']} HP")

    if ability.get("name"):
        lore_lines.append("")
        lore_lines.append(f" &#FEEB00✦ &l{strip_mc_colors(ability['name'])}")
        if ability.get("trigger"):
            lore_lines.append(f" &8» &7{strip_mc_colors(ability['trigger'])}")
        if ability.get("effect"):
            lore_lines.append(f" &f{ability['effect']}")
        if ability.get("cooldown_seconds") is not None:
            lore_lines.append(f" &8• &7Cooldown: &#FEEB00{ability['cooldown_seconds']}s")

    flavor = dsl.get("flavor_lines") or []
    if flavor:
        lore_lines.append("")
        for fl in flavor[:3]:
            s = str(fl).strip()
            lore_lines.append(s if s.startswith("&") else f"&7&o{s}")

    combat_math = _calc_combat_math(dsl)

    if target_format == "itemsadder":
        yaml_doc = {
            "info": {"namespace": "thunder_items"},
            "items": {
                item_id: {
                    "display_name": display_name,
                    "lore": lore_lines,
                    "resource": {"material": material, "generate": False},
                    "enchants": [f"{k}:{v}" for k, v in enchants.items()],
                    "attribute_modifiers": {
                        "mainhand": {
                            **({"attackDamage": float(dsl["attack_damage"])} if dsl.get("attack_damage") else {}),
                            **({"attackSpeed": round(float(dsl["attack_speed"]) - 4.0, 2)} if dsl.get("attack_speed") else {}),
                        }
                    },
                }
            },
        }
    else:
        # Formato limpio ExecutableItems compatible 1.21.11
        yaml_doc = {
            "name": display_name,
            "lore": lore_lines,
            "material": material,
            "glow": rarity in ("MITICA", "DIVINA", "LIMITED"),
            "disableStack": True,
            "keepItemOnDeath": False,
            "hiders": {
                "hideEnchantments": False,
                "hideUnbreakable": True,
                "hideAttributes": True,
                "hidePotionEffects": True,
            },
            "enchantments": {
                f"ench{i}": {"enchantment": k, "level": v} for i, (k, v) in enumerate(enchants.items(), 1)
            },
            "attributes": {
                **({"attr_dmg": {"attribute": "GENERIC_ATTACK_DAMAGE", "operation": "ADD_NUMBER", "amount": float(dsl["attack_damage"]), "slot": "HAND"}} if dsl.get("attack_damage") else {}),
                **({"attr_hp": {"attribute": "GENERIC_MAX_HEALTH", "operation": "ADD_NUMBER", "amount": float(dsl["max_health_bonus"]), "slot": "CHEST"}} if dsl.get("max_health_bonus") else {}),
            },
            "activators": {
                "activator1": {
                    "name": ability.get("name", "Pasiva"),
                    "option": "PLAYER_HIT_ENTITY" if combat_math["category"] == "weapon" else "PLAYER_RIGHT_CLICK",
                    "usageModification": 0,
                    "cancelEvent": False,
                    "cooldownOptions": {"cooldown": int(ability.get("cooldown_seconds") or 8), "isCooldownInTicks": False},
                    "commands": [f"# TODO implementar mecanica: {ability.get('effect', 'Efecto custom')}"],
                }
            } if ability.get("name") else {},
        }

    yaml_text = (
        f"# Item RPG 1.21.11 ({target_format}) — {raw_name} [{rarity}] ({modality})\n"
        f"# Balance verificado: {combat_math}\n"
        + yaml.safe_dump(yaml_doc, sort_keys=False, allow_unicode=True, width=120)
    )

    preview = {
        "kind": "item",
        "id": item_id,
        "name": raw_name,
        "display_name": display_name,
        "material": material,
        "rarity": rarity,
        "stars": qspec["stars"],
        "lore": lore_lines,
        "enchantments": enchants,
        "ability": ability,
        "combat_math": combat_math,
        "tier_target": str(dsl.get("tier_target") or modality),
    }
    return yaml_text, preview


def compile_lore_dsl(dsl: dict[str, Any], modality: str = "survival") -> tuple[str, dict[str, Any]]:
    """Compila el Compact DSL de un Lore o Dialogo NPC ActionBar."""
    mode = str(dsl.get("mode") or "item_lore").lower()
    title = str(dsl.get("title") or "Texto Thunder").strip()
    rarity = _normalize_rarity(dsl.get("rarity")) if dsl.get("rarity") else ""
    lines = [str(x) for x in (dsl.get("lines") or [])]

    if mode == "item_lore" and rarity:
        qspec = QUALITY_SPECS[rarity]
        display_title = f"{qspec['name_hex']}&l{strip_mc_colors(title)}"
        # Asegurar calidad oficial en primera linea si no esta ya
        if not any("⁂" in ln for ln in lines[:2]):
            lines = [qspec["lore_line"], ""] + lines
    else:
        display_title = title if title.startswith("&") else f"&#FEEB00&l{title}"

    if mode == "npc_dialogue":
        npc_name = strip_mc_colors(str(dsl.get("npc_name") or title))
        formatted_turns = []
        for idx, ln in enumerate(lines, 1):
            clean_body = strip_mc_colors(ln).strip()
            formatted_turns.append({
                "turn": idx,
                "actionbar": f"&#FEEB00&l{npc_name} &8» &f{ln if '&' in ln else clean_body}",
                "visible_chars": len(npc_name) + 3 + len(clean_body),
                "duration_sec": round((len(clean_body) / 20.0) + 1.5, 1),
            })
        yaml_doc = {
            "npc": npc_name,
            "modality": modality,
            "format": "ActionBar Typewriter (1 char/tick, cursor &7▌)",
            "turns": [t["actionbar"] for t in formatted_turns],
        }
        yaml_text = yaml.safe_dump(yaml_doc, sort_keys=False, allow_unicode=True, width=140)
        preview = {
            "kind": "npc_dialogue",
            "title": npc_name,
            "display_name": f"&#FEEB00&l{npc_name}",
            "turns": formatted_turns,
            "lore": [t["actionbar"] for t in formatted_turns],
        }
        return yaml_text, preview

    yaml_doc = {
        "display_name": display_title,
        "mode": mode,
        "modality": modality,
        "lore": lines,
    }
    yaml_text = yaml.safe_dump(yaml_doc, sort_keys=False, allow_unicode=True, width=140)
    preview = {
        "kind": "lore",
        "mode": mode,
        "title": strip_mc_colors(title),
        "display_name": display_title,
        "rarity": rarity,
        "lore": lines,
    }
    return yaml_text, preview


def compile_artifact(creator_slug: str, dsl: dict[str, Any], modality: str = "survival") -> tuple[str, dict[str, Any]]:
    if creator_slug == "menus":
        return compile_menu_dsl(dsl, modality)
    if creator_slug == "items":
        return compile_item_dsl(dsl, modality)
    if creator_slug == "lores":
        return compile_lore_dsl(dsl, modality)
    return yaml.safe_dump(dsl, sort_keys=False, allow_unicode=True), {"kind": creator_slug, "raw": dsl}


# ============================================================================
# 2. VALIDADORES DETERMINISTAS DE 0 TOKENS
# ============================================================================

def _check_result(p0: list[str], p1: list[str], checks: list[dict[str, Any]], metrics: dict[str, Any]) -> dict[str, Any]:
    score = max(0, 100 - len(p0) * 28 - len(p1) * 7)
    return {
        "passed": len(p0) == 0,
        "score_100": score,
        "p0_errors": p0,
        "p1_warnings": p1,
        "checks": checks,
        "metrics": metrics,
    }


def validate_menu(dsl: dict[str, Any], compiled_yaml: str, preview: dict[str, Any]) -> dict[str, Any]:
    p0: list[str] = []
    p1: list[str] = []
    checks: list[dict[str, Any]] = []

    # 1. YAML Parse
    try:
        parsed = yaml.safe_load(compiled_yaml)
        checks.append({"name": "YAML valido", "ok": isinstance(parsed, dict)})
    except Exception as exc:
        p0.append(f"YAML invalido: {exc}")
        return _check_result(p0, p1, [{"name": "YAML valido", "ok": False}], {})

    # 2. Bloqueo sintaxis legacy
    low_yaml = compiled_yaml.lower()
    legacy_found = [fl for fl in LEGACY_DM_FLAGS if f"{fl}:" in low_yaml]
    if legacy_found:
        p0.append(f"Sintaxis legacy prohibida detectada: {', '.join(legacy_found)}. Usar lista item_flags.")
    checks.append({"name": "Sin flags legacy DeluxeMenus", "ok": not legacy_found})

    # 3. Tamano y colision de slots
    size = int(parsed.get("size") or 0)
    if size not in (9, 18, 27, 36, 45, 54):
        p0.append(f"Tamano de inventario invalido: {size}.")
    elif size < 36:
        p1.append(f"Menu de {size} slots (<36): recuerda la Leccion 6 (minimo 4 filas para aire visual).")

    items = parsed.get("items") or {}
    used_slots: dict[int, str] = {}
    collisions: list[str] = []
    oob_slots: list[str] = []
    wide_lore_lines = 0
    missing_flags = 0
    trim_broken = []
    has_close_or_back = False
    has_sound = False
    glass_in_content = 0

    for k, it in items.items():
        if not isinstance(it, dict):
            continue
        mat = str(it.get("material", "")).upper()
        slots = []
        if isinstance(it.get("slot"), int):
            slots.append(it["slot"])
        if isinstance(it.get("slots"), list):
            slots.extend(int(s) for s in it["slots"] if isinstance(s, int))
        for sl in slots:
            if sl < 0 or sl >= size:
                oob_slots.append(f"{k}:{sl}")
            elif sl in used_slots:
                collisions.append(f"slot {sl} ({used_slots[sl]} vs {k})")
            else:
                used_slots[sl] = k
            if "GLASS_PANE" in mat and sl < max(0, size - 9):
                glass_in_content += 1

        if "GLASS_PANE" not in mat and not it.get("item_flags"):
            missing_flags += 1
        if ("trim_material" in it) != ("trim_pattern" in it):
            trim_broken.append(k)
        for ln in it.get("lore") or []:
            if len(strip_mc_colors(ln)) > 42:
                wide_lore_lines += 1
        cmds_str = " ".join(str(c) for c in (it.get("left_click_commands") or []))
        if "[close]" in cmds_str or "[openguimenu]" in cmds_str or mat == "DARK_OAK_DOOR":
            has_close_or_back = True
        if "[sound]" in cmds_str:
            has_sound = True

    if oob_slots:
        p0.append(f"Slots fuera de rango (0..{size-1}): {', '.join(oob_slots[:5])}")
    if collisions:
        p0.append(f"Colision de slots duplicados: {', '.join(collisions[:5])}")
    if trim_broken:
        p0.append(f"Armor trim incompleto (faltan trim_material + trim_pattern): {', '.join(trim_broken)}")
    if missing_flags:
        p1.append(f"{missing_flags} items sin item_flags modernos.")
    if glass_in_content:
        p1.append(f"{glass_in_content} cristales decorativos dentro de la zona de contenido (ensucian la interfaz).")
    if wide_lore_lines:
        p1.append(f"{wide_lore_lines} lineas de lore exceden 42 caracteres visibles.")
    if not has_close_or_back:
        p1.append("No se detecto boton Volver / Cerrar en el menu.")
    if not has_sound:
        p1.append("No se detectaron sonidos [sound] en las interacciones.")

    # 4. Longitud titulo + Bedrock fallback si lleva textura
    raw_title = str(parsed.get("menu_title") or "")
    if ":offset_" in raw_title:
        req_str = str(parsed.get("open_requirement") or "")
        has_bedrock = "floodgate" in req_str.lower()
        if not has_bedrock:
            p0.append("Menu con textura (:offset_) sin fallback Bedrock (%floodgate_is_bedrock%).")
        checks.append({"name": "Fallback Bedrock en textura", "ok": has_bedrock})
    else:
        vis_title = strip_mc_colors(raw_title)
        if len(vis_title) > 34:
            p1.append(f"Titulo GUI largo ({len(vis_title)} chars visibles > 34); riesgo de truncado.")

    checks.extend([
        {"name": "Cero colisiones de slots", "ok": not collisions and not oob_slots},
        {"name": "Zona de contenido limpia", "ok": glass_in_content == 0},
        {"name": "Boton Volver/Cerrar + Sonidos", "ok": has_close_or_back and has_sound},
    ])
    return _check_result(p0, p1, checks, {"size": size, "items_count": len(items), "occupied_slots": len(used_slots)})


def validate_item(dsl: dict[str, Any], compiled_yaml: str, preview: dict[str, Any]) -> dict[str, Any]:
    p0: list[str] = []
    p1: list[str] = []
    checks: list[dict[str, Any]] = []

    # 1. YAML + anti-corrupcion
    if "\x8d" in compiled_yaml or "#x008d" in compiled_yaml.lower():
        p0.append("Caracter corrupto #x008d detectado en YAML (bug historico ExecutableItems).")
    try:
        yaml.safe_load(compiled_yaml)
        checks.append({"name": "YAML limpio sin caracteres corruptos", "ok": True})
    except Exception as exc:
        p0.append(f"YAML invalido: {exc}")
        checks.append({"name": "YAML limpio", "ok": False})

    # 2. Topes duros anti-power-creep 1.21.11
    ench = {str(k).upper(): int(v) for k, v in (dsl.get("enchantments") or {}).items() if isinstance(v, (int, float))}
    if ench.get("SHARPNESS", 0) > 6:
        p0.append(f"Power Creep bloqueado: Sharpness {ench['SHARPNESS']} supera el tope duro (<= 6).")
    if ench.get("KNOCKBACK", 0) > 2:
        p0.append(f"Power Creep bloqueado: Knockback {ench['KNOCKBACK']} supera el tope duro (<= 2).")
    if ench.get("PROTECTION", 0) > 5:
        p0.append(f"Power Creep bloqueado: Protection {ench['PROTECTION']} supera el tope duro (<= 5).")
    hp_bonus = float(dsl.get("max_health_bonus") or 0.0)
    if hp_bonus > 10.0:
        p0.append(f"Power Creep bloqueado: +Max Health ({hp_bonus}) supera el tope duro (+10 HP).")

    checks.append({"name": "Topes anti-power-creep (Sharp<=6, KB<=2, Prot<=5)", "ok": len(p0) == 0})

    # 3. Matematicas EHP / TTK
    cm = preview.get("combat_math") or _calc_combat_math(dsl)
    if cm.get("category") == "weapon":
        ttk_pvp = float(cm.get("ttk_pvp_seconds", 5.0))
        if ttk_pvp < 1.5:
            p0.append(f"Riesgo one-shot PvP: TTK calculado {ttk_pvp}s (< 1.5s minimo).")
        elif ttk_pvp < 3.5:
            p1.append(f"TTK PvP agresivo ({ttk_pvp}s; objetivo recomendado 4-10s).")
        checks.append({"name": f"TTK PvP saludable ({ttk_pvp}s)", "ok": ttk_pvp >= 1.5})
    else:
        checks.append({"name": f"EHP estimado ({cm.get('estimated_ehp', 20)} EHP)", "ok": True})

    # 4. Cooldown de habilidad y calidad oficial
    ab = dsl.get("ability") if isinstance(dsl.get("ability"), dict) else {}
    if ab.get("name"):
        cd = float(ab.get("cooldown_seconds") or 0)
        if cd < 3:
            p0.append(f"Habilidad '{ab['name']}' sin cooldown seguro ({cd}s < 3s: riesgo lag/exploit).")
        checks.append({"name": f"Cooldown habilidad seguro ({cd}s)", "ok": cd >= 3})

    lore = preview.get("lore") or []
    has_official_q = bool(lore and lore[0].startswith(" &8⁂ "))
    if not has_official_q:
        p0.append("Falta linea canonica de calidad con sangria de 1 espacio (' &8⁂ ...').")
    checks.append({"name": "Calidad oficial ThunderMC exacta", "ok": has_official_q})

    wide = [len(strip_mc_colors(ln)) for ln in lore[1:] if len(strip_mc_colors(ln)) > 42]
    if wide:
        p1.append(f"{len(wide)} lineas del lore superan 42 caracteres visibles (max {max(wide)}).")

    return _check_result(p0, p1, checks, {"combat_math": cm, "rarity": preview.get("rarity")})


def validate_lore(dsl: dict[str, Any], compiled_yaml: str, preview: dict[str, Any]) -> dict[str, Any]:
    p0: list[str] = []
    p1: list[str] = []
    checks: list[dict[str, Any]] = []

    mode = str(dsl.get("mode") or "item_lore").lower()
    lore = preview.get("lore") or []
    if not lore:
        p0.append("El lore generado esta vacio.")
        return _check_result(p0, p1, [{"name": "Contenido no vacio", "ok": False}], {})

    max_vis = 0
    too_wide_p0 = 0
    too_wide_p1 = 0
    limit_p1 = 72 if mode == "npc_dialogue" else 38
    limit_p0 = 92 if mode == "npc_dialogue" else 48

    consecutive_blanks = 0
    prev_blank = False
    full_plain = []

    for idx, ln in enumerate(lore):
        # Saltar la linea oficial de calidad que lleva estrellas
        if idx == 0 and "⁂" in ln:
            continue
        vis = strip_mc_colors(ln)
        full_plain.append(vis.lower())
        w = len(vis)
        max_vis = max(max_vis, w)
        if w > limit_p0:
            too_wide_p0 += 1
        elif w > limit_p1:
            too_wide_p1 += 1
        is_blank = (vis.strip() == "")
        if is_blank and prev_blank:
            consecutive_blanks += 1
        prev_blank = is_blank

    if too_wide_p0:
        p0.append(f"{too_wide_p0} linea(s) rompen el limite critico de ancho ({max_vis} > {limit_p0} chars visibles).")
    if too_wide_p1:
        p1.append(f"{too_wide_p1} linea(s) superan el ancho optimo ({limit_p1} chars visibles; max {max_vis}).")
    if consecutive_blanks:
        p1.append(f"Se detectaron {consecutive_blanks} saltos de linea vacios duplicados.")

    joined = " ".join(full_plain)
    cliches = [pat for pat in AI_CLICHE_PATTERNS if re.search(pat, joined)]
    if cliches:
        p1.append(f"Detectado cliche generico de IA ({len(cliches)} coincidencia/s). Sustituir por detalle concreto.")

    if mode == "item_lore" and dsl.get("rarity"):
        ok_q = bool(lore and lore[0].startswith(" &8⁂ "))
        if not ok_q:
            p0.append("Falta encabezado oficial de calidad con 1 espacio inicial.")
        checks.append({"name": "Formato calidad oficial", "ok": ok_q})

    checks.extend([
        {"name": f"Ancho horizontal seguro (max {max_vis} chars)", "ok": too_wide_p0 == 0},
        {"name": "Sin cliches genericos de IA", "ok": len(cliches) == 0},
        {"name": "Espaciado limpio", "ok": consecutive_blanks == 0},
    ])
    return _check_result(p0, p1, checks, {"lines_count": len(lore), "max_visible_width": max_vis, "mode": mode})


def validate_artifact(creator_slug: str, dsl: dict[str, Any], compiled_yaml: str, preview: dict[str, Any]) -> dict[str, Any]:
    if creator_slug == "menus":
        return validate_menu(dsl, compiled_yaml, preview)
    if creator_slug == "items":
        return validate_item(dsl, compiled_yaml, preview)
    if creator_slug == "lores":
        return validate_lore(dsl, compiled_yaml, preview)
    return _check_result([], [], [{"name": "Validacion base", "ok": True}], {})

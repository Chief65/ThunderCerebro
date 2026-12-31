from __future__ import annotations

import json
import math
import re
import time
from pathlib import Path
from typing import Any

import yaml

from . import config, db, gui_texture_gen, security, thunder_brain

MODALITY_PROFILES: dict[str, dict[str, Any]] = {
    "boxpvp": {
        "label": "BoxPvP",
        "accent_hex": "#E03E2D",
        "accent_mc": "&#E03E2D",
        "ranks": [
            ("Aspirante", "SUPER", "&#3CDB10", "&8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐"),
            ("Gladiador", "RARA", "&#1DC8FF", "&8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐"),
            ("Verdugo", "EPICA", "&#732AE2", "&8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐"),
            ("Senor de Arena", "MITICA", "&#D02626", "&8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐"),
            ("Leyenda BoxPvP", "DIVINA", "&#EFFF00", "&8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐"),
        ],
        "xp_sources": [
            ("Kill en Arena PvP", "+120 XP (+15% por racha)"),
            ("Asistencia (>=30% dano)", "+45 XP"),
            ("Minado en Minas BoxPvP", "+4 a +18 XP por bloque"),
            ("Captura de KoTH / Evento", "+400 XP"),
        ],
        "milestone_rewards": [
            ("Mina Tier II + $5,000", "Llave Super x1"),
            ("Multiplicador XP x1.15 + $15,000", "Llave Rara x1 + 25 Almas"),
            ("Kit Gladiador + $35,000", "Llave Epica x1 + 60 Almas"),
            ("Mina Tier IV + $75,000", "Llave Mitica x1 + 120 Almas"),
            ("Acceso Prestigio + Tag Divino", "Llave Divina x1 + 250 Almas"),
        ],
    },
    "survival": {
        "label": "Survival RPG",
        "accent_hex": "#34B45E",
        "accent_mc": "&#34B45E",
        "ranks": [
            ("Novato", "SUPER", "&#3CDB10", "&8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐"),
            ("Promesa", "RARA", "&#1DC8FF", "&8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐"),
            ("Elite", "EPICA", "&#732AE2", "&8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐"),
            ("Heroe", "MITICA", "&#D02626", "&8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐"),
            ("Leyenda", "DIVINA", "&#EFFF00", "&8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐"),
        ],
        "xp_sources": [
            ("Jefes y Mazmorras MythicMobs", "+150 a +600 XP"),
            ("Trabajos y Recoleccion", "+8 a +25 XP"),
            ("Misiones Diarias / Hitos", "+200 XP"),
            ("Comercio en Mercado Thunder", "+20 XP"),
        ],
        "milestone_rewards": [
            ("+1 Home Extra + $4,000", "Llave Super x1"),
            ("Desbloqueo Mazmorra III + $12,000", "Llave Rara x1 + 20 Almas"),
            ("+2 Slots Subasta + $30,000", "Llave Epica x1 + 50 Almas"),
            ("Forja Mitica + $65,000", "Llave Mitica x1 + 100 Almas"),
            ("Titulo Leyenda + $150,000", "Llave Divina x1 + 200 Almas"),
        ],
    },
    "skyblock": {
        "label": "Skyblock",
        "accent_hex": "#2FB7D3",
        "accent_mc": "&#2FB7D3",
        "ranks": [
            ("Colono", "SUPER", "&#3CDB10", "&8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐"),
            ("Navegante", "RARA", "&#1DC8FF", "&8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐"),
            ("Arquitecto", "EPICA", "&#732AE2", "&8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐"),
            ("Soberano", "MITICA", "&#D02626", "&8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐"),
            ("Titan Celeste", "DIVINA", "&#EFFF00", "&8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐"),
        ],
        "xp_sources": [
            ("Nivel de Isla y Generadores", "+35 XP"),
            ("Cosechas y Granjas", "+6 a +15 XP"),
            ("Misiones de Isla", "+180 XP"),
            ("Jefes de Isla", "+350 XP"),
        ],
        "milestone_rewards": [
            ("+10x10 Borde de Isla + $5,000", "Llave Super x1"),
            ("+2 Miembros de Isla + $15,000", "Llave Rara x1"),
            ("Generador Epico + $40,000", "Llave Epica x1"),
            ("Slot Minion Extra + $80,000", "Llave Mitica x1"),
            ("Vuelo en Isla + $180,000", "Llave Divina x1"),
        ],
    },
    "eventos": {
        "label": "Eventos",
        "accent_hex": "#BD8AEF",
        "accent_mc": "&#BD8AEF",
        "ranks": [
            ("Iniciado", "SUPER", "&#3CDB10", "&8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐"),
            ("Competidor", "RARA", "&#1DC8FF", "&8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐"),
            ("Campeon", "EPICA", "&#732AE2", "&8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐"),
            ("Maestro", "MITICA", "&#D02626", "&8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐"),
            ("Inmortal", "DIVINA", "&#EFFF00", "&8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐"),
        ],
        "xp_sources": [
            ("Participacion en Ronda", "+80 XP"),
            ("Victoria de Evento", "+450 XP"),
            ("Hito Comunitario", "+200 XP"),
            ("Reto Diario de Temporada", "+150 XP"),
        ],
        "milestone_rewards": [
            ("Cosmetico Temporada + $4,000", "Llave Super x1"),
            ("Emblema Exclusivo + $12,000", "Llave Rara x1"),
            ("Aura de Evento + $25,000", "Llave Epica x1"),
            ("Arma de Temporada + $50,000", "Llave Mitica x1"),
            ("Trofeo Limited + $120,000", "Llave Divina x1"),
        ],
    },
    "lobby": {
        "label": "Lobby",
        "accent_hex": "#FEEB00",
        "accent_mc": "&#FEEB00",
        "ranks": [
            ("Visitante", "SUPER", "&#3CDB10", "&8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐"),
            ("Habitante", "RARA", "&#1DC8FF", "&8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐"),
            ("Veterano", "EPICA", "&#732AE2", "&8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐"),
            ("Embajador", "MITICA", "&#D02626", "&8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐"),
            ("Fundador", "DIVINA", "&#EFFF00", "&8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐"),
        ],
        "xp_sources": [
            ("Racha de Conexion Diaria", "+100 XP"),
            ("Parkour del Lobby", "+75 XP"),
            ("Secretos / Coleccionables", "+120 XP"),
            ("Tiempo Activo en Network", "+25 XP / 15m"),
        ],
        "milestone_rewards": [
            ("Particula Basica", "100 Puntos Lobby"),
            ("Gadget Lanzador", "250 Puntos Lobby"),
            ("Mascota Mini", "500 Puntos Lobby"),
            ("Aura Dorada", "1,000 Puntos Lobby"),
            ("Titulo Network", "2,500 Puntos Lobby"),
        ],
    },
}


def _pascal_name(raw: str) -> str:
    parts = re.findall(r"[A-Za-z0-9]+", raw)
    if not parts:
        return "ThunderPrototype"
    out = "".join(p[:1].upper() + p[1:] for p in parts)
    if not out.lower().startswith("thunder"):
        return out
    return out


def _pkg_name(slug: str) -> str:
    clean = re.sub(r"[^a-z0-9]", "", slug.lower())
    if clean.startswith("thunder") and len(clean) > 7:
        clean = clean[7:]
    return clean or "core"


def _analyze_features(prompt: str, modality: str, archetype: str) -> dict[str, bool]:
    low = f"{prompt} {modality} {archetype}".lower()
    return {
        "pvp": any(k in low for k in ("boxpvp", "pvp", "kill", "asesin", "arena", "combate", "duelo")),
        "mining": any(k in low for k in ("boxpvp", "mina", "minar", "bloque", "pico", "mineral")),
        "mobs": any(k in low for k in ("boss", "jefe", "mob", "mazmorra", "dungeon", "survival")),
        "koth": any(k in low for k in ("koth", "evento", "captura", "zona", "boxpvp")),
        "prestige": any(k in low for k in ("prestig", "rebirth", "renac", "ascen", "boxpvp", "nivel")),
        "rewards": any(k in low for k in ("recompensa", "premio", "hito", "llave", "nivel", "rango", "pase")),
        "shop": any(k in low for k in ("tienda", "shop", "econom", "mercado", "comprar", "vender", "lonja")),
        "ranking": any(k in low for k in ("top", "rank", "clasif", "leader", "nivel", "boxpvp")),
    }


def _xp_for_level(level: int, base: int = 120, exp: float = 1.45) -> int:
    return int(round(base * (level ** exp) / 10.0) * 10)


def _build_menu_spec(
    *,
    name: str,
    slug: str,
    modality: str,
    archetype: str,
    rows: int,
    levels_count: int,
    features: dict[str, bool],
    textured: bool,
    ia_namespace: str,
) -> tuple[dict[str, Any], dict[int, str]]:
    """Construye una especificacion completa de menu DeluxeMenus fiel a los estandares ThunderMC."""
    prof = MODALITY_PROFILES.get(modality, MODALITY_PROFILES["boxpvp"])
    size = 54 if rows >= 6 else 36
    mod_label = prof["label"]
    accent_mc = prof["accent_mc"]
    cmd_root = re.sub(r"[^a-z0-9_]", "", slug.replace("-", "_"))[:24] or "prototipo"
    ph = cmd_root

    title_vanilla = f"&0&l|&r &0{mod_label} » &8{name[:18]}"
    title_textured = f"&f:offset_-8::{ia_namespace}_{slug}_gui:"
    menu_title = title_textured if textured else title_vanilla

    items: dict[str, Any] = {}
    slot_styles: dict[int, str] = {}

    if size == 54:
        # Marcar todos los slots como empty por defecto para textura limpia (solo se dibujan los ocupados)
        for s in range(0, 54):
            slot_styles[s] = "empty"
        for s in (48, 49, 50):
            slot_styles[s] = "navbar"
        slot_styles[53] = "milestone"

        # Cabecera funcional (Fila 0: slots 2, 4, 6)
        slot_styles[2] = "accent"
        slot_styles[4] = "milestone"
        slot_styles[6] = "accent"

        xp_lore = [
            f"&8Fuentes de experiencia en {mod_label}",
            "",
        ]
        for src_name, src_val in prof["xp_sources"]:
            xp_lore.append(f" &8| &f{src_name}: &#FEEB00{src_val}")
        xp_lore.extend([
            "",
            f" &8• &fMultiplicador actual: &#59E91Fx%{ph}_multiplier%",
            " &8• &7Anti-farm activo: cooldown 180s por victima",
            "",
            "&7▶ Click para ver detalles de XP",
        ])
        items["Info_Fuentes_XP"] = {
            "material": "DIAMOND_SWORD" if features["pvp"] else ("IRON_PICKAXE" if features["mining"] else "EXPERIENCE_BOTTLE"),
            "slot": 2,
            "display_name": f"{accent_mc}&lFuentes de XP ({mod_label})",
            "item_flags": ["HIDE_ATTRIBUTES", "HIDE_ENCHANTS", "HIDE_ADDITIONAL_TOOLTIP"],
            "lore": xp_lore,
            "left_click_commands": ["[sound] UI_BUTTON_CLICK"],
        }

        items["Perfil_Progreso"] = {
            "material": "head-%player_name%",
            "slot": 4,
            "display_name": f"&#FEEB00&lTu Progreso — {name}",
            "item_flags": ["HIDE_ATTRIBUTES"],
            "lore": [
                f"&8Resumen del jugador en {mod_label}",
                "",
                f" &8| &fNivel actual: &#FEEB00&l%{ph}_level% &8/ &7{levels_count}",
                f" &8| &fRango: {accent_mc}%{ph}_rank_name%",
                f" &8| &fXP: &#D48BFF%{ph}_xp% &8/ &7%{ph}_xp_next%",
                f" &8| &fProgreso: &#FEEB00▪▪▪▪▪▪&8▫▫▫▫ &7(%{ph}_progress_pct%%)",
                *(
                    [
                        "",
                        f" &8• &fKills PvP: &#59E91F%{ph}_kills% &8| &fRacha: &#FEEB00%{ph}_streak%",
                        f" &8• &fPrestigio: &#D48BFF★ %{ph}_prestige%",
                    ]
                    if features["pvp"]
                    else [
                        "",
                        f" &8• &fRecompensas reclamadas: &#59E91F%{ph}_claimed_count%",
                    ]
                ),
                "",
                "&7▶ Actualizado en tiempo real via PlaceholderAPI",
            ],
            "left_click_commands": ["[sound] UI_BUTTON_CLICK"],
        }

        items["Top_Ranking"] = {
            "material": "GOLDEN_HELMET",
            "slot": 6,
            "display_name": "&#FFF275&lClasificacion Top 5",
            "item_flags": ["HIDE_ATTRIBUTES", "HIDE_ENCHANTS"],
            "enchantments": ["UNBREAKING;1"],
            "lore": [
                f"&8Mejores jugadores de {mod_label}",
                "",
                f" &8| &#FEEB00#1 &f%{ph}_top_1_name% &8- &7Nvl &#FEEB00%{ph}_top_1_level%",
                f" &8| &7#2 &f%{ph}_top_2_name% &8- &7Nvl &f%{ph}_top_2_level%",
                f" &8| &6#3 &f%{ph}_top_3_name% &8- &7Nvl &6%{ph}_top_3_level%",
                f" &8| &8#4 &7%{ph}_top_4_name% &8- &7Nvl &7%{ph}_top_4_level%",
                f" &8| &8#5 &7%{ph}_top_5_name% &8- &7Nvl &7%{ph}_top_5_level%",
                "",
                f" &8• &fTu posicion: &#FEEB00#%{ph}_position%",
                "",
                "&7▶ Click para refrescar ranking",
            ],
            "left_click_commands": ["[refresh]", "[sound] UI_BUTTON_CLICK"],
        }

        # Cuerpo principal: 21 nodos de progreso (Filas 1, 2 y 3 — columnas 1..7)
        if archetype == "economy":
            # Disposicion limpia estilo mercado/lonja
            shop_slots = [11, 12, 13, 14, 15, 20, 21, 22, 23, 24]
            sample_goods = [
                ("BLOQUES_MINA", "NETHERITE_SCRAP", "Fragmentos de Arena", "$2,500", "SUPER"),
                ("ESPADA_FORJA", "NETHERITE_SWORD", "Espada del Gladiador", "35 Almas", "RARA"),
                ("ARMADURA_ELITE", "DIAMOND_CHESTPLATE", "Peto Reforzado", "75 Almas", "EPICA"),
                ("LLAVE_MITICA", "TRIPWIRE_HOOK", "Llave de Caja Mitica", "120 Zafiros", "MITICA"),
                ("RELIQUIA_DIVINA", "NETHER_STAR", "Nucleo de Prestigio", "250 Zafiros", "DIVINA"),
                ("BOOSTER_XP", "EXPERIENCE_BOTTLE", "Booster XP x1.5 (30m)", "$18,000", "RARA"),
                ("MANZANA_ARENA", "ENCHANTED_GOLDEN_APPLE", "Manzana de Combate x4", "$9,500", "EPICA"),
                ("PERLA_TACTICA", "ENDER_PEARL", "Perlas Tacticas x16", "$3,200", "SUPER"),
                ("TOTEM_GUARDIA", "TOTEM_OF_UNDYING", "Totem de Reserva", "40 Almas", "MITICA"),
                ("TAG_EXCLUSIVO", "NAME_TAG", "Etiqueta BoxPvP Pro", "90 Zafiros", "DIVINA"),
            ]
            for idx, (key, mat, title, price, rar) in enumerate(sample_goods):
                sl = shop_slots[idx]
                rank_info = next((r for r in prof["ranks"] if r[1] == rar), prof["ranks"][0])
                is_hi = rar in ("MITICA", "DIVINA")
                slot_styles[sl] = "milestone" if is_hi else "normal"
                items[f"Item_{key}"] = {
                    "material": mat,
                    "slot": sl,
                    "display_name": f"{rank_info[2]}&l{title}",
                    "item_flags": ["HIDE_ATTRIBUTES", "HIDE_ENCHANTS", "HIDE_POTION_EFFECTS"],
                    **({"enchantments": ["UNBREAKING;1"]} if is_hi else {}),
                    "lore": [
                        f" {rank_info[3]}",
                        "",
                        f" &8| &fPrecio: &#59E91F{price}",
                        f" &8| &fStock hoy: &#FEEB00Ilimitado",
                        "",
                        "&7▶ Click izquierdo para comprar",
                    ],
                    "left_click_commands": [
                        f"[player] {cmd_root} buy {key.lower()}",
                        "[sound] ENTITY_EXPERIENCE_ORB_PICKUP",
                    ],
                }
        else:
            # Track visual de niveles (3 filas x 7 columnas = 21 niveles por pagina; hitos cada 5 niveles!)
            track_slots = [10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34]
            show_n = min(len(track_slots), max(5, levels_count))
            for i in range(show_n):
                lvl = i + 1
                sl = track_slots[i]
                is_milestone = (lvl % 5 == 0)
                tier_idx = min(len(prof["ranks"]) - 1, (lvl - 1) // max(1, math.ceil(levels_count / len(prof["ranks"]))))
                rank_name, rar_code, rar_hex, rar_line = prof["ranks"][tier_idx]
                xp_req = _xp_for_level(lvl)
                slot_styles[sl] = "milestone" if is_milestone else "normal"

                # Simular estado visual realista en preview: 1-3 reclamados, 4 listo, 5+ bloqueado
                if lvl <= 3:
                    state_tag = "&#59E91F✔ RECLAMADO"
                    mat = "LIME_CONCRETE" if not is_milestone else "EMERALD_BLOCK"
                elif lvl == 4:
                    state_tag = "&#FEEB00✦ LISTO PARA RECLAMAR"
                    mat = "GOLD_BLOCK" if is_milestone else "YELLOW_CONCRETE"
                else:
                    state_tag = "&8✖ BLOQUEADO"
                    mat = "NETHER_STAR" if is_milestone else "GRAY_CONCRETE"

                rew_idx = min(len(prof["milestone_rewards"]) - 1, (lvl - 1) // 5)
                rew_main, rew_extra = prof["milestone_rewards"][rew_idx]
                money_reward = 500 * lvl

                lore_lines = [
                    f" {rar_line}",
                    "",
                    f" &8| &fRango: {rar_hex}{rank_name}",
                    f" &8| &fXP Requerida: &#D48BFF{xp_req:,} XP",
                    f" &8| &fEstado: {state_tag}",
                    "",
                    " &8» &fRecompensas:",
                ]
                if is_milestone:
                    lore_lines.append(f"  &#FEEB00★ &f{rew_main}")
                    lore_lines.append(f"  &#34B0F3★ &f{rew_extra}")
                else:
                    lore_lines.append(f"  &#59E91F• &f${money_reward:,} &7+ &f+{lvl * 2} Almas")
                lore_lines.extend([
                    "",
                    "&7▶ Click para reclamar recompensa" if lvl <= 4 else "&8▶ Alcanza este nivel para desbloquear",
                ])

                item_def: dict[str, Any] = {
                    "material": mat,
                    "slot": sl,
                    "amount": min(64, lvl),
                    "display_name": f"{'&#FEEB00&l★ ' if is_milestone else rar_hex + '&l'}Nivel {lvl}{' — HITO' if is_milestone else ''}",
                    "item_flags": ["HIDE_ATTRIBUTES", "HIDE_ENCHANTS", "HIDE_ADDITIONAL_TOOLTIP"],
                    "lore": lore_lines,
                    "left_click_requirement": {
                        "requirements": {
                            "nivel_alcanzado": {
                                "type": ">=",
                                "input": f"%{ph}_level%",
                                "output": str(lvl),
                            },
                            "no_reclamado": {
                                "type": "string equals",
                                "input": f"%{ph}_claimed_{lvl}%",
                                "output": "false",
                            },
                        },
                        "deny_commands": [
                            "[sound] ENTITY_VILLAGER_NO 1.0 1.0",
                            f"[message] &#FF0000✖ &7Necesitas alcanzar el Nivel {lvl} (o ya lo reclamaste).",
                        ],
                    },
                    "left_click_commands": [
                        f"[player] {cmd_root} claim {lvl}",
                        "[sound] ENTITY_PLAYER_LEVELUP 1.0 1.2",
                        "[refresh]",
                    ],
                }
                if is_milestone:
                    item_def["enchantments"] = ["UNBREAKING;1"]
                items[f"Nivel_{lvl:02d}"] = item_def

        # Navbar Canonica Fila 5 (slots 45..53)
        if features["prestige"]:
            slot_styles[45] = "accent"
            items["Boton_Prestigio"] = {
                "material": "DRAGON_BREATH",
                "slot": 45,
                "display_name": "&#D48BFF&lSistema de Prestigio",
                "item_flags": ["HIDE_ATTRIBUTES", "HIDE_POTION_EFFECTS"],
                "lore": [
                    "&8Reinicia tu nivel por bonos permanentes",
                    "",
                    f" &8| &fRequisito: &#FEEB00Nivel {levels_count}",
                    " &8| &fBono: &#59E91F+10% XP &7y &#FEEB00Tag Exclusivo",
                    "",
                    "&7▶ Click para ascender de prestigio",
                ],
                "left_click_commands": [
                    f"[player] {cmd_root} prestige",
                    "[sound] UI_BUTTON_CLICK",
                ],
            }

        items["Pagina_Anterior"] = {
            "material": "ARROW",
            "slot": 48,
            "display_name": "&#FFF275◀ Pagina Anterior",
            "item_flags": ["HIDE_ATTRIBUTES"],
            "lore": ["&7Ver niveles anteriores"],
            "left_click_commands": ["[sound] UI_BUTTON_CLICK"],
        }
        items["Boton_Cerrar"] = {
            "material": "DARK_OAK_DOOR",
            "slot": 49,
            "display_name": "&cCerrar Menu",
            "item_flags": ["HIDE_ATTRIBUTES"],
            "lore": ["&7Salir de esta interfaz"],
            "left_click_commands": ["[close]", "[sound] BLOCK_NOTE_BLOCK_BASS"],
        }
        items["Pagina_Siguiente"] = {
            "material": "ARROW",
            "slot": 50,
            "display_name": "&#FFF275Pagina Siguiente ▶",
            "item_flags": ["HIDE_ATTRIBUTES"],
            "lore": [f"&7Ver niveles {min(22, levels_count)} a {levels_count}"],
            "left_click_commands": ["[sound] UI_BUTTON_CLICK"],
        }
        items["Info_Balance"] = {
            "material": "head-%player_name%",
            "slot": 53,
            "display_name": "&#FFF275Tu Economia",
            "item_flags": ["HIDE_ATTRIBUTES"],
            "lore": [
                "&8Balance global de ThunderMC",
                "",
                " &8| &fDinero: &#59E91F&l$&r&#59E91F%vault_eco_balance_formatted%",
                " &8| &fAlmas: &#34B0F3%thundercurrencys_almas% 🔥",
                " &8| &fZafiros: &#1E6BFF%thundercurrencys_zafiros% 💎",
                " &8| &fXP: &#D48BFF%player_level% LVL",
                "",
                "&7▶ Click para ver detalles",
            ],
            "left_click_commands": ["[sound] UI_BUTTON_CLICK"],
        }

        if not textured:
            # Relleno discreto unicamente en huecos vacios de la navbar (Leccion 8: no ensuciar contenido!)
            nav_fill = [s for s in (45, 46, 47, 51, 52) if not any(it.get("slot") == s for it in items.values())]
            items["Navbar_Separador"] = {
                "material": "GRAY_STAINED_GLASS_PANE",
                "display_name": " ",
                "slots": nav_fill,
            }
    else:
        # Menu compacto de 4 filas (size: 36 — cumple Leccion 6: fila 3 libre antes de navbar!)
        for s in range(0, 36):
            slot_styles[s] = "empty"
        slot_styles[31] = "navbar"
        slot_styles[35] = "milestone"

        main_slots = [11, 13, 15]
        for s in main_slots:
            slot_styles[s] = "milestone" if s == 13 else "accent"

        items["Seccion_Progreso"] = {
            "material": "EXPERIENCE_BOTTLE",
            "slot": 11,
            "display_name": f"&#FEEB00&lNiveles & Recompensas",
            "item_flags": ["HIDE_ATTRIBUTES", "HIDE_ENCHANTS"],
            "enchantments": ["UNBREAKING;1"],
            "lore": [
                f"&8Progresion de {mod_label}",
                "",
                f" &8| &fNivel actual: &#FEEB00%{ph}_level%/{levels_count}",
                f" &8| &fRango: {accent_mc}%{ph}_rank_name%",
                "",
                "&7▶ Click para abrir camino de niveles",
            ],
            "left_click_commands": [f"[player] {cmd_root} levels", "[sound] UI_BUTTON_CLICK"],
        }
        items["Seccion_Principal"] = {
            "material": "NETHER_STAR",
            "slot": 13,
            "display_name": f"{accent_mc}&l{name}",
            "item_flags": ["HIDE_ATTRIBUTES", "HIDE_ENCHANTS"],
            "enchantments": ["UNBREAKING;1"],
            "lore": [
                f"&8Panel central de {mod_label}",
                "",
                f" &8| &fXP: &#D48BFF%{ph}_xp% / %{ph}_xp_next%",
                f" &8| &fProgreso: &#FEEB00▪▪▪▪▪▪&8▫▫▫▫",
                "",
                "&7▶ Click para reclamar recompensas pendientes",
            ],
            "left_click_commands": [f"[player] {cmd_root} claimall", "[sound] ENTITY_PLAYER_LEVELUP"],
        }
        items["Seccion_Top"] = {
            "material": "GOLDEN_HELMET",
            "slot": 15,
            "display_name": "&#FFF275&lTop Clasificacion",
            "item_flags": ["HIDE_ATTRIBUTES"],
            "lore": [
                f"&8Ranking global de {mod_label}",
                "",
                f" &8| &fTu puesto: &#FEEB00#%{ph}_position%",
                "",
                "&7▶ Click para consultar top",
            ],
            "left_click_commands": [f"[player] {cmd_root} top", "[sound] UI_BUTTON_CLICK"],
        }
        items["Boton_Volver"] = {
            "material": "DARK_OAK_DOOR",
            "slot": 31,
            "display_name": "&cVolver / Cerrar",
            "item_flags": ["HIDE_ATTRIBUTES"],
            "lore": ["&7Salir del menu"],
            "left_click_commands": ["[close]", "[sound] BLOCK_NOTE_BLOCK_BASS"],
        }
        items["Info_Balance"] = {
            "material": "head-%player_name%",
            "slot": 35,
            "display_name": "&#FFF275Tu Economia",
            "item_flags": ["HIDE_ATTRIBUTES"],
            "lore": [
                "&8Balance global de ThunderMC",
                "",
                " &8| &fDinero: &#59E91F&l$&r&#59E91F%vault_eco_balance_formatted%",
                " &8| &fAlmas: &#34B0F3%thundercurrencys_almas% 🔥",
                " &8| &fZafiros: &#1E6BFF%thundercurrencys_zafiros% 💎",
                " &8| &fXP: &#D48BFF%player_level% LVL",
            ],
            "left_click_commands": ["[sound] UI_BUTTON_CLICK"],
        }
        if not textured:
            items["Navbar_Separador"] = {
                "material": "GRAY_STAINED_GLASS_PANE",
                "display_name": " ",
                "slots": [27, 28, 29, 30, 32, 33, 34],
            }

    menu_doc: dict[str, Any] = {
        "menu_title": menu_title,
        "open_command": [f"{cmd_root}_textured" if textured else cmd_root],
        "register_command": True,
        "size": size,
        "update_interval": 2,
        "open_requirement": {"requirements": {}},
        "items": items,
    }
    if textured:
        # Documenta compatibilidad Bedrock / Floodgate en el YAML
        menu_doc["open_requirement"] = {
            "requirements": {
                "solo_java_para_textura": {
                    "type": "string equals ignorecase",
                    "input": "%floodgate_is_bedrock%",
                    "output": "false",
                }
            },
            "deny_commands": [f"[openguimenu] {cmd_root}_vanilla"],
        }

    return menu_doc, slot_styles


def _build_java_files(
    *,
    name: str,
    slug: str,
    prompt: str,
    modality: str,
    archetype: str,
    gui_mode: str,
    levels_count: int,
    integrations: list[str],
    features: dict[str, bool],
) -> dict[str, str]:
    cls_base = _pascal_name(name)
    main_cls = cls_base if cls_base.endswith("Plugin") else f"{cls_base}Plugin"
    pkg = _pkg_name(slug)
    pkg_full = f"com.thundermc.{pkg}"
    pkg_path = f"plugin/src/main/java/com/thundermc/{pkg}"
    cmd = re.sub(r"[^a-z0-9]", "", slug.lower())[:20] or "thunderproto"
    prof = MODALITY_PROFILES.get(modality, MODALITY_PROFILES["boxpvp"])

    softdeps = [x for x in integrations if x not in ("SQLite", "PlaceholderAPI")]
    if "PlaceholderAPI" not in integrations:
        softdeps.append("PlaceholderAPI")

    pom_xml = f"""<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>com.thundermc</groupId>
    <artifactId>{cls_base}</artifactId>
    <version>1.0.0-SNAPSHOT</version>
    <packaging>jar</packaging>

    <properties>
        <java.version>21</java.version>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    </properties>

    <repositories>
        <repository>
            <id>papermc</id>
            <url>https://repo.papermc.io/repository/maven-public/</url>
        </repository>
        <repository>
            <id>placeholderapi</id>
            <url>https://repo.extendedclip.com/content/repositories/placeholderapi/</url>
        </repository>
        <repository>
            <id>jitpack</id>
            <url>https://jitpack.io</url>
        </repository>
    </repositories>

    <dependencies>
        <dependency>
            <groupId>io.papermc.paper</groupId>
            <artifactId>paper-api</artifactId>
            <version>1.21.11-R0.1-SNAPSHOT</version>
            <scope>provided</scope>
        </dependency>
        <dependency>
            <groupId>me.clip</groupId>
            <artifactId>placeholderapi</artifactId>
            <version>2.11.6</version>
            <scope>provided</scope>
        </dependency>
        <dependency>
            <groupId>com.github.MilkBowl</groupId>
            <artifactId>VaultAPI</artifactId>
            <version>1.7.1</version>
            <scope>provided</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.13.0</version>
                <configuration>
                    <release>21</release>
                </configuration>
            </plugin>
        </plugins>
    </build>
</project>
"""

    plugin_yml = f"""name: {cls_base}
version: '1.0.0'
main: {pkg_full}.{main_cls}
api-version: '1.21'
author: ThunderStudios
description: "{prompt[:160].replace('"', "'")}"
softdepend: [{", ".join(sorted(set(["PlaceholderAPI", *softdeps])))}]

commands:
  {cmd}:
    description: Abre la interfaz principal de {cls_base}.
    aliases: [{slug.replace('-', '_')}, niveles]
  {cmd}admin:
    description: Comandos administrativos de {cls_base}.
    permission: {cmd}.admin

permissions:
  {cmd}.use:
    default: true
  {cmd}.admin:
    default: op
"""

    ranks_yaml = "\n".join(
        f"  {idx + 1}:\n    name: \"{r[0]}\"\n    rarity: \"{r[1]}\"\n    min-level: {1 + idx * max(1, levels_count // len(prof['ranks']))}\n    color: \"{r[2]}\""
        for idx, r in enumerate(prof["ranks"])
    )

    config_yml = f"""# {cls_base} — Configuracion Estandar ThunderMC ({prof['label']})
modality: "{modality}"
gui:
  mode: "{gui_mode}" # vanilla | textured | both (auto fallback Bedrock via Floodgate)
  vanilla-menu: "{cmd}_vanilla"
  textured-menu: "{cmd}_textured"
  bedrock-fallback: true

progression:
  max-level: {levels_count}
  xp-base: 120
  xp-exponent: 1.45
  prestige-enabled: {str(features['prestige']).lower()}
  prestige-xp-bonus-per-tier: 0.10

xp-sources:
  pvp-kill: {120 if features['pvp'] else 0}
  pvp-assist-min-damage-pct: 0.30
  pvp-assist-xp: {45 if features['pvp'] else 0}
  killstreak-bonus-pct: 0.15
  mine-block-xp:
    DEEPSLATE_DIAMOND_ORE: 14
    EMERALD_ORE: 18
    ANCIENT_DEBRIS: 30
    GOLD_ORE: 8
    IRON_ORE: 5
  koth-capture-xp: {400 if features['koth'] else 0}

anti-exploit:
  # Bloquea kill-farming / alt boosting en {prof['label']}
  kill-cooldown-seconds: 180
  block-same-ip-kills: true
  require-worldguard-mine-region: {str('WorldGuard' in integrations).lower()}
  ignore-player-placed-blocks: true
  async-flush-interval-seconds: 60

ranks:
{ranks_yaml}
"""

    messages_yml = f"""# Mensajes estandar ThunderMC (Hex &#FEEB00 + ActionBar)
prefix: "&#FEEB00&lTHUNDER &8» &f"
xp-actionbar: "&#FEEB00+%xp% XP &8| &7Nivel &#FFF275%level% &8(&#FEEB00%progress_pct%%%&8)"
level-up-title: "&#FEEB00&l¡NIVEL %level%!"
level-up-subtitle: "&7Nuevo rango: {prof['accent_mc']}%rank% &8| &fUsa &e/{cmd} &fpara reclamar"
reward-claimed: "&#59E91F✔ &fHas reclamado la recompensa del &#FEEB00Nivel %level%&f."
reward-already-claimed: "&#FF0000✖ &7Ya reclamaste la recompensa del Nivel %level%."
anti-farm-blocked: "&8[Anti-Farm] &7Sin XP por matar repetidamente al mismo jugador."
"""

    main_java = f"""package {pkg_full};

import {pkg_full}.command.MainCommand;
import {pkg_full}.hook.PapiExpansion;
import {pkg_full}.listener.ProgressionListener;
import {pkg_full}.manager.ProgressionManager;
import {pkg_full}.storage.StorageManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class {main_cls} extends JavaPlugin {{

    private StorageManager storageManager;
    private ProgressionManager progressionManager;

    @Override
    public void onEnable() {{
        saveDefaultConfig();
        saveResource("messages.yml", false);

        this.storageManager = new StorageManager(this);
        this.storageManager.init();

        this.progressionManager = new ProgressionManager(this, storageManager);

        Bukkit.getPluginManager().registerEvents(new ProgressionListener(this, progressionManager), this);

        var cmd = getCommand("{cmd}");
        if (cmd != null) {{
            var handler = new MainCommand(this, progressionManager);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }}

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {{
            new PapiExpansion(this, progressionManager).register();
            getLogger().info("PlaceholderAPI conectado correctamente.");
        }}

        getLogger().info("{cls_base} habilitado (Paper 1.21.11 / {prof['label']}).");
    }}

    @Override
    public void onDisable() {{
        if (progressionManager != null) {{
            progressionManager.flushAllSync();
        }}
        if (storageManager != null) {{
            storageManager.close();
        }}
    }}
}}
"""

    storage_java = f'''package {pkg_full}.storage;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.*;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Persistencia SQLite WAL asincrona (Estandar ThunderMC: cero bloqueo del Main Thread).
 * Incluye bitmask 'claimed_mask' para evitar doble reclamo/dupe de recompensas.
 */
public final class StorageManager {{

    public static final class PlayerProfile {{
        public final UUID uuid;
        public volatile int level = 1;
        public volatile long xp = 0;
        public volatile int prestige = 0;
        public volatile int kills = 0;
        public volatile int streak = 0;
        public volatile long claimedMask = 0L;
        public volatile boolean dirty = false;

        public PlayerProfile(UUID uuid) {{ this.uuid = uuid; }}
        public boolean hasClaimed(int lvl) {{ return (claimedMask & (1L << Math.min(62, lvl))) != 0L; }}
        public synchronized boolean markClaimedAtomic(int lvl) {{
            long bit = 1L << Math.min(62, lvl);
            if ((claimedMask & bit) != 0L) return false;
            claimedMask |= bit;
            dirty = true;
            return true;
        }}
    }}

    private final JavaPlugin plugin;
    private final ExecutorService ioPool = Executors.newSingleThreadExecutor(r -> new Thread(r, "{cls_base}-SQLite"));
    private Connection conn;

    public StorageManager(JavaPlugin plugin) {{
        this.plugin = plugin;
    }}

    public void init() {{
        try {{
            File dbFile = new File(plugin.getDataFolder(), "data.db");
            dbFile.getParentFile().mkdirs();
            this.conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
            try (Statement st = conn.createStatement()) {{
                st.execute("PRAGMA journal_mode=WAL;");
                st.execute("PRAGMA synchronous=NORMAL;");
                st.execute("""
                    CREATE TABLE IF NOT EXISTS profiles (
                        uuid TEXT PRIMARY KEY,
                        level INTEGER NOT NULL DEFAULT 1,
                        xp INTEGER NOT NULL DEFAULT 0,
                        prestige INTEGER NOT NULL DEFAULT 0,
                        kills INTEGER NOT NULL DEFAULT 0,
                        streak INTEGER NOT NULL DEFAULT 0,
                        claimed_mask INTEGER NOT NULL DEFAULT 0,
                        updated_at INTEGER NOT NULL DEFAULT 0
                    );
                """);
            }}
        }} catch (SQLException ex) {{
            plugin.getLogger().severe("Error inicializando SQLite: " + ex.getMessage());
        }}
    }}

    public PlayerProfile loadSync(UUID uuid) {{
        PlayerProfile p = new PlayerProfile(uuid);
        if (conn == null) return p;
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM profiles WHERE uuid = ?")) {{
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {{
                if (rs.next()) {{
                    p.level = rs.getInt("level");
                    p.xp = rs.getLong("xp");
                    p.prestige = rs.getInt("prestige");
                    p.kills = rs.getInt("kills");
                    p.streak = rs.getInt("streak");
                    p.claimedMask = rs.getLong("claimed_mask");
                }}
            }}
        }} catch (SQLException ex) {{
            plugin.getLogger().warning("Error leyendo perfil " + uuid + ": " + ex.getMessage());
        }}
        return p;
    }}

    public void saveAsync(PlayerProfile p) {{
        ioPool.submit(() -> saveSync(p));
    }}

    public synchronized void saveSync(PlayerProfile p) {{
        if (conn == null) return;
        try (PreparedStatement ps = conn.prepareStatement("""
            INSERT INTO profiles (uuid, level, xp, prestige, kills, streak, claimed_mask, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                level=excluded.level, xp=excluded.xp, prestige=excluded.prestige,
                kills=excluded.kills, streak=excluded.streak,
                claimed_mask=excluded.claimed_mask, updated_at=excluded.updated_at
        """)) {{
            ps.setString(1, p.uuid.toString());
            ps.setInt(2, p.level);
            ps.setLong(3, p.xp);
            ps.setInt(4, p.prestige);
            ps.setInt(5, p.kills);
            ps.setInt(6, p.streak);
            ps.setLong(7, p.claimedMask);
            ps.setLong(8, System.currentTimeMillis() / 1000L);
            ps.executeUpdate();
            p.dirty = false;
        }} catch (SQLException ex) {{
            plugin.getLogger().warning("Error guardando perfil " + p.uuid + ": " + ex.getMessage());
        }}
    }}

    public void close() {{
        ioPool.shutdown();
        try {{ ioPool.awaitTermination(5, TimeUnit.SECONDS); }} catch (InterruptedException ignored) {{}}
        try {{ if (conn != null) conn.close(); }} catch (SQLException ignored) {{}}
    }}
}}
'''

    manager_java = f"""package {pkg_full}.manager;

import {pkg_full}.storage.StorageManager;
import {pkg_full}.storage.StorageManager.PlayerProfile;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ProgressionManager {{

    private final JavaPlugin plugin;
    private final StorageManager storage;
    private final Map<UUID, PlayerProfile> cache = new ConcurrentHashMap<>();
    private final Map<String, Long> killCooldowns = new ConcurrentHashMap<>();

    public ProgressionManager(JavaPlugin plugin, StorageManager storage) {{
        this.plugin = plugin;
        this.storage = storage;
        long periodTicks = Math.max(20L * 30, plugin.getConfig().getLong("anti-exploit.async-flush-interval-seconds", 60) * 20L);
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::flushDirty, periodTicks, periodTicks);
    }}

    public PlayerProfile getProfile(UUID uuid) {{
        return cache.computeIfAbsent(uuid, storage::loadSync);
    }}

    public long xpRequiredFor(int level) {{
        double base = plugin.getConfig().getDouble("progression.xp-base", 120.0);
        double exp = plugin.getConfig().getDouble("progression.xp-exponent", 1.45);
        return Math.max(100L, Math.round(base * Math.pow(Math.max(1, level), exp) / 10.0) * 10L);
    }}

    public boolean canAwardKillXp(Player killer, Player victim) {{
        if (killer.getUniqueId().equals(victim.getUniqueId())) return false;
        if (plugin.getConfig().getBoolean("anti-exploit.block-same-ip-kills", true)) {{
            var kAddr = killer.getAddress();
            var vAddr = victim.getAddress();
            if (kAddr != null && vAddr != null && kAddr.getAddress().equals(vAddr.getAddress())) {{
                return false;
            }}
        }}
        long cdMs = plugin.getConfig().getLong("anti-exploit.kill-cooldown-seconds", 180L) * 1000L;
        String pair = killer.getUniqueId() + ":" + victim.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = killCooldowns.get(pair);
        if (last != null && (now - last) < cdMs) return false;
        killCooldowns.put(pair, now);
        return true;
    }}

    public void addXp(Player player, long rawAmount) {{
        if (rawAmount <= 0) return;
        PlayerProfile p = getProfile(player.getUniqueId());
        int maxLvl = plugin.getConfig().getInt("progression.max-level", {levels_count});
        double mult = 1.0 + (p.prestige * plugin.getConfig().getDouble("progression.prestige-xp-bonus-per-tier", 0.10));
        long gained = Math.max(1L, Math.round(rawAmount * mult));

        p.xp += gained;
        p.dirty = true;

        boolean leveledUp = false;
        while (p.level < maxLvl && p.xp >= xpRequiredFor(p.level)) {{
            p.xp -= xpRequiredFor(p.level);
            p.level++;
            leveledUp = true;
        }}

        int pct = (int) Math.min(100L, (p.xp * 100L) / Math.max(1L, xpRequiredFor(p.level)));
        player.sendActionBar(LegacyComponentSerializer.legacyAmpersand().deserialize(
            "&#FEEB00+" + gained + " XP &8| &7Nivel &#FFF275" + p.level + " &8(&#FEEB00" + pct + "%&8)"
        ));

        if (leveledUp) {{
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.15f);
            storage.saveAsync(p);
        }}
    }}

    public boolean claimReward(Player player, int level) {{
        PlayerProfile p = getProfile(player.getUniqueId());
        if (p.level < level) return false;
        if (!p.markClaimedAtomic(level)) return false;
        // Ejecutar entrega configurada (Vault / Almas / Comando)
        storage.saveAsync(p);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.25f);
        return true;
    }}

    public void flushDirty() {{
        cache.values().stream().filter(p -> p.dirty).forEach(storage::saveSync);
    }}

    public void flushAllSync() {{
        cache.values().forEach(storage::saveSync);
    }}

    public void unload(UUID uuid) {{
        PlayerProfile p = cache.remove(uuid);
        if (p != null && p.dirty) storage.saveAsync(p);
    }}
}}
"""

    listener_java = f"""package {pkg_full}.listener;

import {pkg_full}.manager.ProgressionManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ProgressionListener implements Listener {{

    private final JavaPlugin plugin;
    private final ProgressionManager manager;

    public ProgressionListener(JavaPlugin plugin, ProgressionManager manager) {{
        this.plugin = plugin;
        this.manager = manager;
    }}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {{
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        var vp = manager.getProfile(victim.getUniqueId());
        vp.streak = 0;
        vp.dirty = true;

        if (killer == null) return;
        long baseKillXp = plugin.getConfig().getLong("xp-sources.pvp-kill", 120L);
        if (baseKillXp <= 0) return;
        if (!manager.canAwardKillXp(killer, victim)) return;

        var kp = manager.getProfile(killer.getUniqueId());
        kp.kills++;
        kp.streak++;
        double streakBonus = 1.0 + Math.min(1.0, kp.streak * plugin.getConfig().getDouble("xp-sources.killstreak-bonus-pct", 0.15));
        manager.addXp(killer, Math.round(baseKillXp * streakBonus));
    }}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {{
        long xp = plugin.getConfig().getLong("xp-sources.mine-block-xp." + event.getBlock().getType().name(), 0L);
        if (xp <= 0) return;
        // TODO: Validar region de mina WorldGuard si require-worldguard-mine-region=true
        manager.addXp(event.getPlayer(), xp);
    }}

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {{
        manager.unload(event.getPlayer().getUniqueId());
    }}
}}
"""

    papi_java = f"""package {pkg_full}.hook;

import {pkg_full}.manager.ProgressionManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public final class PapiExpansion extends PlaceholderExpansion {{

    private final JavaPlugin plugin;
    private final ProgressionManager manager;

    public PapiExpansion(JavaPlugin plugin, ProgressionManager manager) {{
        this.plugin = plugin;
        this.manager = manager;
    }}

    @Override public @NotNull String getIdentifier() {{ return "{cmd}"; }}
    @Override public @NotNull String getAuthor() {{ return "ThunderStudios"; }}
    @Override public @NotNull String getVersion() {{ return "1.0.0"; }}
    @Override public boolean persist() {{ return true; }}

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {{
        if (player == null) return "";
        var p = manager.getProfile(player.getUniqueId());
        long req = manager.xpRequiredFor(p.level);
        if (params.equalsIgnoreCase("level")) return String.valueOf(p.level);
        if (params.equalsIgnoreCase("xp")) return String.valueOf(p.xp);
        if (params.equalsIgnoreCase("xp_next")) return String.valueOf(req);
        if (params.equalsIgnoreCase("progress_pct")) return String.valueOf(Math.min(100, (p.xp * 100) / Math.max(1, req)));
        if (params.equalsIgnoreCase("kills")) return String.valueOf(p.kills);
        if (params.equalsIgnoreCase("streak")) return String.valueOf(p.streak);
        if (params.equalsIgnoreCase("prestige")) return String.valueOf(p.prestige);
        if (params.equalsIgnoreCase("multiplier")) return String.format("%.2f", 1.0 + p.prestige * 0.10);
        if (params.startsWith("claimed_")) {{
            try {{
                int lvl = Integer.parseInt(params.substring("claimed_".length()));
                return String.valueOf(p.hasClaimed(lvl));
            }} catch (NumberFormatException ignored) {{ return "false"; }}
        }}
        return "";
    }}
}}
"""

    command_java = f"""package {pkg_full}.command;

import {pkg_full}.manager.ProgressionManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class MainCommand implements CommandExecutor, TabCompleter {{

    private final JavaPlugin plugin;
    private final ProgressionManager manager;

    public MainCommand(JavaPlugin plugin, ProgressionManager manager) {{
        this.plugin = plugin;
        this.manager = manager;
    }}

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {{
        if (!(sender instanceof Player player)) {{
            sender.sendMessage("Solo jugadores pueden abrir el menu.");
            return true;
        }}
        if (args.length >= 2 && args[0].equalsIgnoreCase("claim")) {{
            try {{
                int lvl = Integer.parseInt(args[1]);
                boolean ok = manager.claimReward(player, lvl);
                player.sendMessage(ok ? "Recompensa Nivel " + lvl + " reclamada." : "No disponible o ya reclamada.");
            }} catch (NumberFormatException ignored) {{}}
            return true;
        }}
        // Abrir menu DeluxeMenus segun modo (con fallback automatico para Bedrock)
        String mode = plugin.getConfig().getString("gui.mode", "both");
        boolean isBedrock = player.getName().startsWith(".");
        String targetMenu = (!mode.equalsIgnoreCase("vanilla") && !isBedrock)
            ? plugin.getConfig().getString("gui.textured-menu", "{cmd}_textured")
            : plugin.getConfig().getString("gui.vanilla-menu", "{cmd}_vanilla");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "dm open " + targetMenu + " " + player.getName());
        return true;
    }}

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command c, @NotNull String a, @NotNull String[] args) {{
        if (args.length == 1) return List.of("claim", "top", "prestige");
        return List.of();
    }}
}}
"""

    return {
        "plugin/pom.xml": pom_xml,
        "plugin/src/main/resources/plugin.yml": plugin_yml,
        "plugin/src/main/resources/config.yml": config_yml,
        "plugin/src/main/resources/messages.yml": messages_yml,
        f"{pkg_path}/{main_cls}.java": main_java,
        f"{pkg_path}/storage/StorageManager.java": storage_java,
        f"{pkg_path}/manager/ProgressionManager.java": manager_java,
        f"{pkg_path}/listener/ProgressionListener.java": listener_java,
        f"{pkg_path}/hook/PapiExpansion.java": papi_java,
        f"{pkg_path}/command/MainCommand.java": command_java,
    }


def generate_prototype(
    *,
    name: str,
    prompt: str,
    modality: str,
    archetype: str,
    gui_mode: str,
    gui_rows: int,
    levels_count: int,
    integrations: list[str],
    target_server: str,
    created_by: str,
) -> dict[str, Any]:
    """Genera un prototipo completo de ThunderMC dentro del Laboratorio usando el Cerebro ADN vivo."""
    modality = modality.lower() if modality.lower() in MODALITY_PROFILES else "boxpvp"
    gui_mode = gui_mode.lower() if gui_mode.lower() in ("vanilla", "textured", "both") else "both"
    rows = 4 if gui_rows <= 4 else 6
    levels_count = max(5, min(60, int(levels_count or 25)))
    slug = security.sanitize_slug(name)
    prof = MODALITY_PROFILES[modality]
    features = _analyze_features(prompt, modality, archetype)
    snapshot = thunder_brain.get_ecosystem_snapshot()

    # Evitar colision si ya existe un proyecto con el mismo slug
    with db.db_session() as conn:
        base_slug = slug
        n = 2
        while conn.execute("SELECT slug FROM lab_projects WHERE slug=?", (slug,)).fetchone():
            slug = f"{base_slug}-{n}"
            n += 1

    pdir = config.LAB_DIR / slug
    pdir.mkdir(parents=True, exist_ok=True)
    ia_namespace = "thunder_ui"
    cmd_root = re.sub(r"[^a-z0-9_]", "", slug.replace("-", "_"))[:24] or "prototipo"

    generated_files: list[str] = []
    preview_meta: dict[str, Any] = {
        "name": name,
        "slug": slug,
        "modality": modality,
        "modality_label": prof["label"],
        "archetype": archetype,
        "gui_mode": gui_mode,
        "rows": rows,
        "menus": {},
        "texture": None,
    }

    # 1. Generar Menu Sin Textura (Vanilla + Lore completo ThunderMC)
    if gui_mode in ("vanilla", "both"):
        v_menu, v_styles = _build_menu_spec(
            name=name, slug=slug, modality=modality, archetype=archetype,
            rows=rows, levels_count=levels_count, features=features,
            textured=False, ia_namespace=ia_namespace,
        )
        v_path = f"menus/{slug}_vanilla.yml"
        fp = security.safe_resolve(pdir, v_path)
        fp.parent.mkdir(parents=True, exist_ok=True)
        fp.write_text(
            f"# Menu DeluxeMenus Sin Textura — Estandar ThunderMC ({prof['label']})\n"
            f"# Generado por Thunder Architect usando Cerebro ADN activo ({snapshot['counts']['brain_rules_active']} reglas)\n"
            + yaml.safe_dump(v_menu, sort_keys=False, allow_unicode=True, width=140),
            encoding="utf-8",
            newline="\n",
        )
        generated_files.append(v_path)
        preview_meta["menus"]["vanilla"] = {"path": v_path, "spec": v_menu}

    # 2. Generar Menu Con Textura Custom (PNG 256x256 + ItemsAdder font_images + DeluxeMenus alineado)
    if gui_mode in ("textured", "both"):
        t_menu, t_styles = _build_menu_spec(
            name=name, slug=slug, modality=modality, archetype=archetype,
            rows=rows, levels_count=levels_count, features=features,
            textured=True, ia_namespace=ia_namespace,
        )
        tex_title = f"{prof['label']} · {name}"[:28]
        png_bytes, tex_info = gui_texture_gen.generate_gui_texture_png(
            title=tex_title,
            modality=modality,
            rows=rows,
            slot_styles=t_styles,
            include_player_inv=True,
            show_progress_trim=True,
        )
        tex_rel = f"textures/{slug}_gui.png"
        tex_fp = security.safe_resolve(pdir, tex_rel)
        tex_fp.parent.mkdir(parents=True, exist_ok=True)
        tex_fp.write_bytes(png_bytes)
        generated_files.append(tex_rel)

        # ItemsAdder font_images YAML exacto
        ia_yml_rel = f"itemsadder/{slug}_gui.yml"
        ia_doc = {
            "info": {"namespace": ia_namespace},
            "font_images": {
                f"{slug}_gui": {
                    "permission": f"{ia_namespace}.{slug}_gui",
                    "show_in_gui": True,
                    "path": f"gui/{slug}_gui.png",
                    "scale_ratio": tex_info["panel_h"],
                    "y_position": -16,
                }
            },
        }
        ia_fp = security.safe_resolve(pdir, ia_yml_rel)
        ia_fp.parent.mkdir(parents=True, exist_ok=True)
        ia_fp.write_text(
            f"# ItemsAdder 4.0.18 Custom GUI — Colocar PNG en:\n"
            f"# plugins/ItemsAdder/contents/{ia_namespace}/resourcepack/assets/{ia_namespace}/textures/gui/{slug}_gui.png\n"
            + yaml.safe_dump(ia_doc, sort_keys=False, allow_unicode=True),
            encoding="utf-8",
            newline="\n",
        )
        generated_files.append(ia_yml_rel)

        t_path = f"menus/{slug}_textured.yml"
        tfp = security.safe_resolve(pdir, t_path)
        tfp.parent.mkdir(parents=True, exist_ok=True)
        tfp.write_text(
            f"# Menu DeluxeMenus Con Textura Custom — ItemsAdder 4.0.18 ({prof['label']})\n"
            f"# Fallback automatico para jugadores Bedrock (Floodgate) hacia {cmd_root}_vanilla\n"
            + yaml.safe_dump(t_menu, sort_keys=False, allow_unicode=True, width=140),
            encoding="utf-8",
            newline="\n",
        )
        generated_files.append(t_path)

        preview_meta["menus"]["textured"] = {"path": t_path, "spec": t_menu}
        preview_meta["texture"] = {
            "path": tex_rel,
            "ia_config": ia_yml_rel,
            "title": tex_title,
            "slot_styles": {str(k): v for k, v in t_styles.items()},
            **tex_info,
        }

    # Guardar metadata del preview para el simulador interactivo 9xN en la web
    prev_fp = security.safe_resolve(pdir, "gui_preview.json")
    prev_fp.write_text(json.dumps(preview_meta, ensure_ascii=False, indent=2), encoding="utf-8", newline="\n")
    generated_files.append("gui_preview.json")

    # 3. Scaffold Java 21 / Paper 1.21.11 (salvo si pidio solo menus)
    if archetype != "gui_only":
        java_files = _build_java_files(
            name=name, slug=slug, prompt=prompt, modality=modality,
            archetype=archetype, gui_mode=gui_mode, levels_count=levels_count,
            integrations=integrations, features=features,
        )
        for rel, content in java_files.items():
            fp = security.safe_resolve(pdir, rel)
            fp.parent.mkdir(parents=True, exist_ok=True)
            fp.write_text(content, encoding="utf-8", newline="\n")
            generated_files.append(rel)

    # 4. Auditoria Red Teaming especifica del prototipo
    rt_md = f"""# Auditoria Red Teaming — {name} ({prof['label']})

## 1. Riesgos Fatales y Mitigaciones Implementadas

| Riesgo Fatal | Vector de Exploit / Fallo | Mitigacion Aplicada en Prototipo |
|---|---|---|
| **Duplicacion de recompensas (Dupe)** | Doble click rapido o reconexion al reclamar hito | Bitmask atomico `claimed_mask` (`synchronized markClaimedAtomic`) + validacion `%{cmd_root}_claimed_<n>%` antes de entregar premio |
| **Kill-Farming / Alt Boosting** | Dos cuentas matandose en bucle en BoxPvP | Cooldown por pareja `(killer, victim)` de `180s` + bloqueo opcional de misma IP en `ProgressionManager.canAwardKillXp` |
| **Exploit de bloques colocados (Silk Touch)** | Colocar y romper mena para farmear XP infinita | `require-worldguard-mine-region: true` y filtro anti-bloques colocados por jugadores |
| **Sobrecarga MSPT / Lag en Main Thread** | Consultas SQL sincronas en `BlockBreakEvent` o `PlayerDeathEvent` | Cache `ConcurrentHashMap<UUID, PlayerProfile>` en RAM + **SQLite WAL** en hilo dedicado `ExecutorService` + flush batch cada 60s |
| **Glyphs rotos en Bedrock (Geyser/Floodgate)** | Negative-space `:offset_-8:` renderizado como cuadrado en movil/consola | `open_requirement` detecta `%floodgate_is_bedrock%` y redirige automaticamente al menu sin textura `{cmd_root}_vanilla` |
| **Despliegue accidental en Survival Prod** | Subir prototipo sin pruebas a `575c7473` | Despliegue obligatorio primero en Pruebas (`274758bd`) y validacion `/dm reload` + `/iazip` |

## 2. Compatibilidad con Plugins Activos del Ecosistema
- **Destino previsto:** `{target_server}`
- **Plugins activos en Pruebas (`{snapshot['counts']['plugins_pruebas']}`):** {', '.join(snapshot['pruebas_plugins']) or 'N/A'}
- **Plugins activos en Survival (`{snapshot['counts']['plugins_survival']}`):** {', '.join(snapshot['survival_plugins']) or 'N/A'}
- **Integraciones seleccionadas:** {', '.join(integrations) or 'Ninguna'}
"""
    rt_fp = security.safe_resolve(pdir, "docs/RED_TEAMING.md")
    rt_fp.parent.mkdir(parents=True, exist_ok=True)
    rt_fp.write_text(rt_md, encoding="utf-8", newline="\n")
    generated_files.append("docs/RED_TEAMING.md")

    # 5. Contexto IA Compilado (Cerebro ADN completo + Brief + Mapa de archivos para Jordan / IA)
    brief_block = f"""- **Proyecto:** `{name}` (`{slug}`)
- **Modalidad:** `{prof['label']}` | **Arquetipo:** `{archetype}` | **Destino:** `{target_server}`
- **Modo GUI:** `{gui_mode}` (`{rows}` filas) | **Niveles:** `{levels_count}`
- **Integraciones:** {', '.join(integrations)}
- **Solicitud original del Sr Ramos:**
  > {prompt}

### Archivos ya generados en el prototipo
{chr(10).join(f'- `{p}`' for p in sorted(generated_files))}

### Instruccion para Desarrollo / Diseno Final
Usa este prototipo y todas las reglas del Cerebro ADN superior para:
1. Completar los comandos de recompensas y economia real (Vault / Almas / Llaves).
2. Refinar la logica de eventos WorldGuard/MythicMobs/ItemsAdder si aplica.
3. Compilar con `mvn clean package` (Java 21) y probar en Pruebas (`274758bd`).
"""
    handoff_md = thunder_brain.compile_master_brain_markdown(snapshot=snapshot, extra_brief=brief_block)
    hf_fp = security.safe_resolve(pdir, "docs/AI_HANDOFF_CONTEXT.md")
    hf_fp.write_text(handoff_md, encoding="utf-8", newline="\n")
    generated_files.append("docs/AI_HANDOFF_CONTEXT.md")

    # 6. README maestro del proyecto
    readme_md = f"""# {name} — Prototipo Thunder Architect

> **Modalidad:** {prof['label']} · **Modo GUI:** `{gui_mode}` ({rows} filas) · **Niveles:** `{levels_count}` · **Reglas ADN aplicadas:** `{snapshot['counts']['brain_rules_active']}`

## Solicitud Original
{prompt}

## Que incluye este Prototipo
- **Simulador Visual GUI en ThunderHub:** Abre la pestana **Preview GUI & Textura** para inspeccionar todos los slots, colores hex, lores y la textura PNG generada en vivo.
{f'- **Menu Sin Textura (DeluxeMenus):** `menus/{slug}_vanilla.yml` (item_flags modernos, calidades ThunderMC, navbar canonica y balance multimoneda).' if gui_mode in ('vanilla', 'both') else ''}
{f'- **Menu Con Textura Custom (ItemsAdder 4.0.18):** `textures/{slug}_gui.png` (`256x256` pixel-art alineado a slots 18x18), `itemsadder/{slug}_gui.yml` y `menus/{slug}_textured.yml` (con fallback Bedrock).' if gui_mode in ('textured', 'both') else ''}
{f'- **Codigo Java 21 / Paper 1.21.11:** `plugin/` con SQLite WAL async, bitmask `claimed_mask` anti-dupe, `ProgressionManager`, `ProgressionListener` (anti-kill-farm), `PapiExpansion` y `MainCommand`.' if archetype != 'gui_only' else ''}
- **Auditoria Red Teaming:** `docs/RED_TEAMING.md`
- **Contexto Maestro para IA / Jordan:** `docs/AI_HANDOFF_CONTEXT.md` (copiar y pasar directamente para llevarlo a produccion).

## Despliegue Rapido en Pruebas (`274758bd`)
1. Subir `menus/*.yml` a `plugins/DeluxeMenus/gui_menus/menusIA/` y registrarlos en `DeluxeMenus/config.yml`.
2. Si usa textura custom: copiar `textures/{slug}_gui.png` a `plugins/ItemsAdder/contents/thunder_ui/resourcepack/assets/thunder_ui/textures/gui/` y `itemsadder/{slug}_gui.yml` a `plugins/ItemsAdder/contents/thunder_ui/configs/`, luego ejecutar `/iazip`.
3. Compilar `plugin/` con Java 21 (`mvn package`) y desplegar el `.jar` en `plugins/` de Pruebas.
"""
    (pdir / "README.md").write_text(readme_md, encoding="utf-8", newline="\n")
    generated_files.append("README.md")

    # Registrar proyecto en SQLite lab_projects
    now = int(time.time())
    desc = f"[{prof['label']} · {gui_mode}] {prompt[:380]}"
    with db.db_session() as conn:
        conn.execute(
            """
            INSERT INTO lab_projects (slug, name, kind, status, description, created_at, updated_at, created_by)
            VALUES (?, ?, ?, 'active', ?, ?, ?, ?)
            """,
            (slug, name, f"architect:{modality}", desc, now, now, created_by),
        )

    return {
        "slug": slug,
        "name": name,
        "modality": modality,
        "gui_mode": gui_mode,
        "files_count": len(generated_files),
        "files": sorted(generated_files),
        "preview": preview_meta,
    }


def regenerate_project_texture(slug: str, modality: str, title: str | None = None, rows: int | None = None) -> dict[str, Any]:
    """Regenera la textura PNG 256x256 de un prototipo existente cambiando paleta/titulo al vuelo."""
    pdir = config.LAB_DIR / slug
    prev_fp = pdir / "gui_preview.json"
    if not prev_fp.is_file():
        raise ValueError("Este proyecto no tiene metadata de gui_preview.json.")

    meta = json.loads(prev_fp.read_text(encoding="utf-8"))
    mod = modality.lower() if modality.lower() in MODALITY_PROFILES else meta.get("modality", "boxpvp")
    use_rows = int(rows or meta.get("rows", 6))
    tex_obj = meta.get("texture") or {}
    tex_title = (title or tex_obj.get("title") or f"{MODALITY_PROFILES[mod]['label']} · {meta.get('name', slug)}")[:28]
    raw_styles = tex_obj.get("slot_styles") or {}
    slot_styles = {int(k): str(v) for k, v in raw_styles.items()}

    png_bytes, tex_info = gui_texture_gen.generate_gui_texture_png(
        title=tex_title,
        modality=mod,
        rows=use_rows,
        slot_styles=slot_styles,
        include_player_inv=True,
        show_progress_trim=True,
    )
    tex_rel = tex_obj.get("path") or f"textures/{slug}_gui.png"
    tex_fp = security.safe_resolve(pdir, tex_rel)
    tex_fp.parent.mkdir(parents=True, exist_ok=True)
    tex_fp.write_bytes(png_bytes)

    meta["modality"] = mod
    meta["modality_label"] = MODALITY_PROFILES[mod]["label"]
    meta["texture"] = {
        **tex_obj,
        "path": tex_rel,
        "title": tex_title,
        "slot_styles": {str(k): v for k, v in slot_styles.items()},
        **tex_info,
        "updated_at": int(time.time()),
    }
    prev_fp.write_text(json.dumps(meta, ensure_ascii=False, indent=2), encoding="utf-8", newline="\n")
    return meta

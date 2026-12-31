"""
Registro de los 6 Creadores Acertados de ThunderHub, semillas v1.0,
Context Knapsack cacheable y calculo real de Maestria.
"""
from __future__ import annotations

import json
import time
from typing import Any

from . import config, db, gemini_client, thunder_brain

REJECT_TAGS: dict[str, list[dict[str, str]]] = {
    "menus": [
        {"id": "layout_saturado", "label": "Layout saturado / poco aire"},
        {"id": "colores_no_thunder", "label": "Colores fuera de paleta Thunder"},
        {"id": "lore_muy_ancho", "label": "Lore demasiado ancho"},
        {"id": "sintaxis_invalida", "label": "Sintaxis DeluxeMenus / flags"},
        {"id": "ux_confusa", "label": "Navegacion / UX confusa"},
        {"id": "poco_original", "label": "Generico / repetitivo"},
    ],
    "items": [
        {"id": "power_creep", "label": "Desbalanceado / Power Creep"},
        {"id": "calidad_incorrecta", "label": "Calidad / estrellas mal aplicadas"},
        {"id": "mecanica_aburrida", "label": "Mecanica poco interesante"},
        {"id": "exploit_riesgo", "label": "Riesgo de exploit / dupe"},
        {"id": "lore_flojo", "label": "Lore debil o muy largo"},
        {"id": "poco_original", "label": "Generico / repetitivo"},
    ],
    "lores": [
        {"id": "muy_largo", "label": "Lineas demasiado anchas / largas"},
        {"id": "tono_generico", "label": "Tono generico / IA obvia"},
        {"id": "fuera_canon", "label": "Fuera de estilo THUNDERVERSE"},
        {"id": "formato_mc", "label": "Formato hex / sangria incorrecta"},
        {"id": "poco_gancho", "label": "Sin gancho emocional / CTA"},
        {"id": "poco_original", "label": "Repetitivo"},
    ],
    "models_3d": [
        {"id": "exceso_huesos", "label": "Exceso de huesos/cubos"},
        {"id": "silueta_debil", "label": "Silueta poco legible"},
        {"id": "z_fighting", "label": "Z-fighting / UV roto"},
    ],
    "sprites": [
        {"id": "mixels", "label": "Mixels / rejilla rota"},
        {"id": "negro_puro", "label": "Contorno negro #000000"},
        {"id": "silueta_debil", "label": "Silueta confusa en slot"},
    ],
    "plugins": [
        {"id": "lag_mspt", "label": "Riesgo MSPT / SQL main thread"},
        {"id": "exploit_dupe", "label": "Exploit / race condition"},
        {"id": "api_incorrecta", "label": "API Paper 1.21.11 incorrecta"},
    ],
}

CREATOR_SPECS: list[dict[str, Any]] = [
    {
        "slug": "menus",
        "name": "Creador Acertado de Menus",
        "tagline": "DeluxeMenus 1.21.11 (sin textura y con textura ItemsAdder 256x256 + fallback Bedrock).",
        "phase": "active",
        "brain_domains": ["identidad_visual", "menus_gui", "texturas_gui", "lecciones"],
        "rubric": {
            "ejes": ["ergonomia_layout", "sintaxis_1_21_11", "identidad_thunder", "legibilidad_lore"],
            "umbral_aprobacion": 8.0,
        },
        "skill_v1": """# Creador Acertado de Menus — ThunderMC (Paper 1.21.11)

## Mision
Disenar menus DeluxeMenus limpios, ergonomicos y 100% compatibles con Minecraft 1.21.11, alineados con el estilo visual consolidado de ThunderMC y sus 4 divisas (Dinero `#59E91F`, Almas `#34B0F3`, Zafiros `#1E6BFF`, XP `#D48BFF`).

## Reglas No Negociables
1. **Tamano minimo y respiracion visual:** Usar `size: 36` (4 filas) para menus principales/intermediarios dejando la fila 3 (slots 18-26) vacia como aire visual antes del navbar. Usar `size: 54` (6 filas) para progresion, mercados tipo lonja, dashboards o catalogos amplios.
2. **Prohibido ensuciar con cristales:** Nunca llenar con `GRAY_STAINED_GLASS_PANE` la zona de contenido. Solo usar separadores discretos en huecos vacios del navbar si es menu sin textura.
3. **Sintaxis moderna obligatoria:** Prohibido `hide_attributes: true`, `hide_enchantments: true`, `hide_effects: true`. Usar siempre `item_flags` (`HIDE_ATTRIBUTES`, `HIDE_ENCHANTS`, `HIDE_ADDITIONAL_TOOLTIP`, `HIDE_POTION_EFFECTS`).
4. **Armor Trims:** Si un item de armadura lleva trim, declarar SIEMPRE `trim_material` y `trim_pattern` juntos.
5. **Navbar canonica:**
   - En `size: 36`: Volver/Cerrar (`DARK_OAK_DOOR`) en slot `31`, Balance multimoneda (`head-%player_name%`) en slot `35`.
   - En `size: 54`: Volver/Cerrar en slot `49`, paginacion en `48`/`50` si aplica, Balance multimoneda (`head-%player_name%`) en slot `53`.
6. **Titulos cortos anti-truncado:** Formato `&0&l|&r &0<Categoria> » &#FFF275<Nombre>` (maximo 32 caracteres visibles para que no se corte con contadores).
7. **Lores concisos y escaneables:** Maximo 36-40 caracteres visibles por linea; iniciar con `&8<subtitulo>`, datos con ` &8| &fCampo: &#FEEB00Valor`, cerrar con `&7▶ Click para <accion>`.
8. **Sonidos obligatorios:** Toda accion interactiva incluye sonido (`UI_BUTTON_CLICK`, `BLOCK_NOTE_BLOCK_BASS` al volver, `ENTITY_VILLAGER_NO` en error, `ENTITY_EXPERIENCE_ORB_PICKUP` en compra/reclamo).
9. **Compatibilidad Bedrock:** Si `textured: true`, declarar siempre fallback automatico a variante sin textura para jugadores Bedrock (`%floodgate_is_bedrock%`).
10. **Aislamiento:** No enlazar comandos ni menus de produccion existentes salvo que el brief lo pida explicitamente.

## Failure Modes a Prevenir
- Colision de slots (dos items en el mismo indice) o slots fuera de rango `0..size-1`.
- Copiar categorias de filtros de otro menu distinto al contexto actual.
- Usar placeholders PAPI en items dummy de ShopGUIPlus (PAPI solo en DeluxeMenus).
- Incluir boton Catalogo (`SPYGLASS`) fuera de `tienda_principal`.""",
        "golden_examples": [
            {
                "title": "Mercado Intermediario de 4 Filas (Aire Visual + 3 Categorias)",
                "tags": ["survival", "economia", "size_36", "sin_textura"],
                "input_brief": "Menu intermediario de Mercado de Almas con 3 categorias centradas y navbar estandar.",
                "output_payload": json.dumps({
                    "title": "Mercado de Almas",
                    "menu_title": "&0&l|&r &0Almas » &#34B0F3Categorias",
                    "open_command": "mercado_almas",
                    "size": 36,
                    "textured": False,
                    "items": [
                        {"key": "Cat_Spawners", "slot": 11, "material": "SPAWNER", "name": "&#FFF275Spawners", "glow": True, "lore": ["&8Generadores de criaturas", "", " &8| &fMoneda: &#34B0F3Almas", "", "&7▶ Click para abrir"], "commands": ["[sound] UI_BUTTON_CLICK"]},
                        {"key": "Cat_Llaves", "slot": 13, "material": "TRIPWIRE_HOOK", "name": "&#FFF275Llaves de Cajas", "glow": True, "lore": ["&8Recompensas por rareza", "", " &8| &fMoneda: &#34B0F3Almas", "", "&7▶ Click para abrir"], "commands": ["[sound] UI_BUTTON_CLICK"]},
                        {"key": "Cat_Protecciones", "slot": 15, "material": "SHIELD", "name": "&#FFF275Protecciones", "glow": True, "lore": ["&8Bloques de terreno", "", " &8| &fMoneda: &#34B0F3Almas", "", "&7▶ Click para abrir"], "commands": ["[sound] UI_BUTTON_CLICK"]},
                        {"key": "Boton_Volver", "slot": 31, "material": "DARK_OAK_DOOR", "name": "&cVolver Atras", "lore": ["&7Regresar al menu anterior"], "commands": ["[close]", "[sound] BLOCK_NOTE_BLOCK_BASS"]},
                        {"key": "Info_Balance", "slot": 35, "material": "head-%player_name%", "name": "&#FFF275Tu Economia", "lore": ["&8Balance global", "", " &8| &fDinero: &#59E91F$%vault_eco_balance_formatted%", " &8| &fAlmas: &#34B0F3%thundercurrencys_almas%", " &8| &fZafiros: &#1E6BFF%thundercurrencys_zafiros%"], "commands": ["[sound] UI_BUTTON_CLICK"]},
                    ],
                }, ensure_ascii=False),
                "reason_note": "Cumple fila 3 vacia como respirador visual, slots 11/13/15 simetricos, cabeza multimoneda en 35 y puerta en 31.",
            }
        ],
        "anti_examples": [
            {
                "title": "Error: Menu de 3 filas saturado con cristales y flags legacy",
                "tags": ["size_27", "legacy_flags", "saturado"],
                "input_brief": "Menu de tienda",
                "output_payload": "size: 27, hide_attributes: true, cristales grises rodeando cada boton en fila 2 y sin boton Volver.",
                "reason_note": "MAL: 3 filas deja navbar pegada al contenido; hide_attributes esta prohibido; los cristales en contenido ensucian la lectura.",
            }
        ],
    },
    {
        "slug": "items",
        "name": "Creador Acertado de Items",
        "tagline": "Items RPG 1.21.11 (ExecutableItems / ItemsAdder / ItemEdit) con matematicas EHP/TTK y calidades canonicas.",
        "phase": "active",
        "brain_domains": ["identidad_visual", "economia_progresion", "red_teaming", "lecciones"],
        "rubric": {
            "ejes": ["balance_matematico_ehp_ttk", "mecanica_y_sinergia", "calidad_y_formato_oficial", "anti_exploit"],
            "umbral_aprobacion": 8.0,
        },
        "skill_v1": """# Creador Acertado de Items — ThunderMC (Minecraft 1.21.11)

## Mision
Disenar armas, armaduras, herramientas, talismanes y consumibles RPG equilibrados matematicamente para Minecraft 1.21.11, con sinergias memorables, sin power creep y 100% conformes a la Escala Oficial de 6 Calidades ThunderMC.

## Topes Duros Anti-Power-Creep (Obligatorios)
1. **Armas:** `Sharpness <= 6`, `Knockback <= 2`, dano base efectivo calibrado para TTK de `4-8s` en mob estandar y `4-10s` en PvP (PROHIBIDO one-shot `<1.5s` ni outliers tipo Sharp 10 / KB 15).
2. **Armaduras:** `Protection <= 5`, bonus acumulado `+Max Health <= +10 HP` por set completo (max `+2.5 HP` por pieza). PROHIBIDO `Resistance IV/V` permanente o invulnerabilidad infinita.
3. **Progresion entre tiers:** Salto vertical maximo `+15%` a `+25%` entre tiers consecutivos. Diferenciar tiers altos (MITICA / DIVINA / LIMITED) por **mecanicas horizontales** (condiciones tacticas, marcas, sinergias, riesgo-recompensa con cooldown real), no por numeros absurdos.
4. **Escala de Calidades Oficial (6 niveles):** `SUPER` (1★), `RARA` (2★), `EPICA` (3★), `MITICA` (4★), `DIVINA` (5★), `LIMITED` (Jackpot). El compilador inyecta automaticamente la linea oficial `&8⁂ ...`, por lo que debes elegir la calidad coherente con el poder del item.
5. **Seguridad y Anti-Exploit:** Toda habilidad activa lleva `cooldown_seconds >= 4`, coste o condicion clara, sin generar bloques/items duplicables y jugable comodamente en **Bedrock movil (24.8% jugadores)** (evitar combos imposibles de teclas).
6. **Lore claro y escaneable:** Bloques cortos (`<= 36` chars visibles): estadisticas clave, habilidad en 2-3 lineas concisas con cooldown explicito, y 1-2 lineas de flavor evocador.

## Failure Modes a Prevenir
- Estadisticas "a ojo" sin relacion con el tier (ej. item SUPER con +14 de dano).
- Pasivas sin cooldown que se disparan en bucle infinito cada tick (lag MSPT / PvP roto).
- Caracteres de control invalidos en YAML o encantamientos inexistentes en 1.21.11.""",
        "golden_examples": [
            {
                "title": "Hoja de Tormenta Reforjada (EPICA — Sinergia de 3er Golpe)",
                "tags": ["arma", "espada", "epica", "pvp", "survival"],
                "input_brief": "Espada epica tematica electrica equilibrada para mazmorras medias y PvP justo.",
                "output_payload": json.dumps({
                    "id": "hoja_tormenta_reforjada",
                    "name": "Hoja de Tormenta",
                    "material": "DIAMOND_SWORD",
                    "rarity": "EPICA",
                    "category": "weapon",
                    "target_format": "executableitems",
                    "tier_target": "Tier 3 (Mazmorras 4-6 / Elite)",
                    "attack_damage": 9.5,
                    "attack_speed": 1.6,
                    "enchantments": {"SHARPNESS": 4, "UNBREAKING": 3, "SWEEPING_EDGE": 2},
                    "ability": {
                        "name": "Descarga Estatica",
                        "trigger": "Cada 3er golpe consecutivo al mismo objetivo",
                        "cooldown_seconds": 8,
                        "effect": "Inflige +3.5 de dano magico y aplica Lentitud I durante 1.5s.",
                        "bedrock_friendly": True,
                    },
                    "lore_stats": [" &8| &fDano Base: &#FEEB009.5", " &8| &fCadencia: &f1.6/s"],
                    "flavor_lines": ["&7&oForjada bajo el rayo de las Cumbres", "&7&oAltas; chisporrotea al tocar acero."],
                }, ensure_ascii=False),
                "reason_note": "Sharpness 4 respetando tope, pasiva tactica con cooldown real de 8s, TTK sano y cero dependencia de teclas PC.",
            }
        ],
        "anti_examples": [
            {
                "title": "Error: Espada Divina Rota (Power Creep Extremo)",
                "tags": ["power_creep", "roto"],
                "input_brief": "Espada fuerte de evento",
                "output_payload": "Sharpness 10, Knockback 15, +40 HP permanente, cura 100% en cada golpe sin cooldown.",
                "reason_note": "MAL: Destruye el PvP y las mazmorras (TTK < 1s), lanza enemigos fuera de arenas y viola todos los topes 1.21.11.",
            }
        ],
    },
    {
        "slug": "lores",
        "name": "Creador Acertado de Lores",
        "tagline": "Lores de items, dialogos NPC ActionBar typewriter, quests y copy THUNDERVERSE sin texto inflado.",
        "phase": "active",
        "brain_domains": ["identidad_visual", "economia_progresion", "dialogos_3d", "lecciones"],
        "rubric": {
            "ejes": ["voz_e_identidad_thunder", "concision_legibilidad", "gancho_emocional", "formato_tecnico_mc"],
            "umbral_aprobacion": 8.0,
        },
        "skill_v1": """# Creador Acertado de Lores — ThunderMC & THUNDERVERSE

## Mision
Escribir textos inmersivos, concisos y con voz propia para Minecraft 1.21.11: lores de items/reliquias, dialogos de NPCs en ActionBar, descripciones de misiones/rangos y copy de tienda/eventos.

## Reglas No Negociables
1. **Ancho horizontal estricto (anti-desborde):**
   - En **Lore de items/menus**: maximo **34 a 38 caracteres visibles por linea** (sin contar codigos `&#RRGGBB` ni `&x`). En movil (Bedrock) y pantallas 1080p, lineas largas rompen el tooltip.
   - En **Dialogos NPC ActionBar**: maximo **70 caracteres visibles por frase** (se renderiza a `1 char/tick` con prefijo `&#FEEB00&l<NPC> &8» &f...`).
2. **Prohibido relleno de IA generica:** Prohibidas frases vacias tipo *"Un objeto legendario imbuido de un poder ancestral inimaginable que solo los mas valientes..."*. Cada linea debe aportar un **dato concreto, imagen sensorial o consecuencia jugable**.
3. **Jerarquia cromatica ThunderMC:**
   - Acento principal: `&#FEEB00` | Titulo secundario: `&#FFF275` | Cuerpo descriptivo: `&f` o `&7` | Subtitulo/metadato: `&8` | Flavor en cursiva: `&7&o`.
   - Si lleva calidad oficial de item, respetar siempre el espacio de sangria inicial (`' &8⁂ ...'`).
4. **Ritmo y estructura de Lore de Item (4 bloques maximos):**
   - Bloque 1: Calidad oficial (si aplica) o categoria breve (`&8Reliquia de Mazmorra`).
   - Bloque 2: Utilidad / dato clave en 1-3 lineas con vineta ` &8| &f...`.
   - Bloque 3: 1-2 lineas de historia/flavor memorables (`&7&o...`) — concretas, nunca parrafos.
   - Bloque 4: CTA o estado (`&7▶ Click derecho para activar`).
5. **Voces de NPCs:** Cada NPC tiene cadencia propia (herrero seco/practico, mercader astuto, guardia tenso). Evitar monologos largos: dividir en 2-4 turnos cortos con pausas.

## Failure Modes a Prevenir
- Lineas de 60+ caracteres en tooltips de Minecraft.
- Dos lineas vacias consecutivas innecesarias.
- Usar texto en ingles o mezclar estilos incompatibles con el tono de ThunderMC.""",
        "golden_examples": [
            {
                "title": "Lore Reliquia de Forja (Conciso, Sensorial, <=36 chars/linea)",
                "tags": ["item_lore", "mitica", "forja", "survival"],
                "input_brief": "Lore para un yunque portatil mitico que repara armaduras usando Almas.",
                "output_payload": json.dumps({
                    "mode": "item_lore",
                    "title": "Yunque de Ceniza Viva",
                    "rarity": "MITICA",
                    "subtitle": "&8Reliquia de Forja",
                    "lines": [
                        " &8| &fUso: &fRepara &e+35% &fdurabilidad",
                        " &8| &fCoste: &#34B0F315 Almas &7(CD: 90s)",
                        "",
                        "&7&oAun conserva el pulso del Rey Forja.",
                        "&7&oQuema las manos, pero salva el acero.",
                        "",
                        "&7▶ Click derecho con el arma en mano",
                    ],
                }, ensure_ascii=False),
                "reason_note": "Todas las lineas <38 chars visibles, datos utiles inmediatos, 2 lineas de flavor con imagen fisica concreta y cero relleno.",
            }
        ],
        "anti_examples": [
            {
                "title": "Error: Lore Parrafada Generica de IA",
                "tags": ["muy_largo", "tono_generico"],
                "input_brief": "Lore de espada mitica",
                "output_payload": "&7Esta poderosa espada ancestral fue forjada en los albores del tiempo por antiguos dioses olvidados para otorgar un poder infinito a su portador elegido.",
                "reason_note": "MAL: 152 caracteres en una sola linea (rompe el tooltip) y 100% cliche generico sin ningun dato util.",
            }
        ],
    },
    {
        "slug": "models_3d",
        "name": "Creador Acertado de Modelos 3D",
        "tagline": "DSL procedural Blockbench (.bbmodel v4.10) + bbmodel_engine + thumb_renderer (ItemsAdder & MEG R4).",
        "phase": "planned",
        "brain_domains": ["dialogos_3d", "identidad_visual"],
        "rubric": {"ejes": ["presupuesto_huesos_cubos", "silueta_3d", "uv_y_textura", "compat_bedrock"], "umbral_aprobacion": 8.0},
        "skill_v1": "# Creador Acertado de Modelos 3D (Fase 2)\n\nPendiente de activacion en Fase 2: generacion procedural de geometria Blockbench (.bbmodel v4.10), compilacion lossless con `bbmodel_engine.py` y render multi-angulo con `thumb_renderer.py`.",
        "golden_examples": [],
        "anti_examples": [],
    },
    {
        "slug": "sprites",
        "name": "Creador Acertado de Sprites",
        "tagline": "Pixel art 16x16 / 32x32 sin #000000, armaduras 128x64 y GUIs 256x256 (Chunky Beveled 2.5D).",
        "phase": "planned",
        "brain_domains": ["identidad_visual", "texturas_gui"],
        "rubric": {"ejes": ["rejilla_sin_mixels", "paleta_hue_shifted", "silueta_slot_8b8b8b", "tecnica_rgba"], "umbral_aprobacion": 8.0},
        "skill_v1": "# Creador Acertado de Sprites (Fase 2)\n\nPendiente de activacion en Fase 2: motor de matriz pixel-art cerrada `16x16`/`32x32` sin `#000000`, evolucion de sets `armor-style-extractor` y preview `x12` sobre slot `#8B8B8B`.",
        "golden_examples": [],
        "anti_examples": [],
    },
    {
        "slug": "plugins",
        "name": "Creador Acertado de Plugins",
        "tagline": "Plugins Java 21 / Paper 1.21.11 con SQLite WAL async, Adventure API, PAPI y verificacion javac.",
        "phase": "planned",
        "brain_domains": ["java_paper", "red_teaming", "modalidades"],
        "rubric": {"ejes": ["compilacion_paper_1_21_11", "seguridad_anti_dupe", "rendimiento_mspt", "arquitectura_limpia"], "umbral_aprobacion": 8.5},
        "skill_v1": "# Creador Acertado de Plugins (Fase 3)\n\nPendiente de activacion en Fase 3: pipeline multi-etapa Java 21 / Paper 1.21.11 con compilacion real `javac` local y auditoria Red Teaming.",
        "golden_examples": [],
        "anti_examples": [],
    },
]


def ensure_creator_seeded() -> int:
    """Siembra los 6 Creadores Acertados, sus v1.0 y sus ejemplos Golden/Anti iniciales."""
    now = int(time.time())
    seeded = 0
    with db.db_session() as conn:
        for spec in CREATOR_SPECS:
            exists = conn.execute("SELECT slug FROM creator_skills WHERE slug=?", (spec["slug"],)).fetchone()
            if exists:
                continue
            tok = gemini_client.estimate_tokens(spec["skill_v1"])
            conn.execute(
                """
                INSERT INTO creator_skills (slug, name, tagline, phase, brain_domains_json, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                (
                    spec["slug"],
                    spec["name"],
                    spec["tagline"],
                    spec["phase"],
                    json.dumps(spec["brain_domains"]),
                    now,
                ),
            )
            cur = conn.execute(
                """
                INSERT INTO creator_skill_versions
                (creator_slug, version_tag, status, system_prompt_md, rubric_json, token_count, eval_score, diff_summary, created_by, created_at)
                VALUES (?, 'v1.0', 'active', ?, ?, ?, 0.0, 'Semilla inicial canonica ThunderMC', 'seed_creator', ?)
                """,
                (spec["slug"], spec["skill_v1"].strip(), json.dumps(spec["rubric"], ensure_ascii=False), tok, now),
            )
            vid = cur.lastrowid
            conn.execute("UPDATE creator_skills SET active_version_id=? WHERE slug=?", (vid, spec["slug"]))

            for ex in spec["golden_examples"]:
                conn.execute(
                    """
                    INSERT INTO creator_examples
                    (creator_slug, kind, title, tags_json, input_brief, output_payload, reason_note, score, created_by, created_at)
                    VALUES (?, 'golden', ?, ?, ?, ?, ?, 10.0, 'seed_creator', ?)
                    """,
                    (
                        spec["slug"],
                        ex["title"],
                        json.dumps(ex["tags"], ensure_ascii=False),
                        ex["input_brief"],
                        ex["output_payload"],
                        ex["reason_note"],
                        now,
                    ),
                )
            for ex in spec["anti_examples"]:
                conn.execute(
                    """
                    INSERT INTO creator_examples
                    (creator_slug, kind, title, tags_json, input_brief, output_payload, reason_note, score, created_by, created_at)
                    VALUES (?, 'anti', ?, ?, ?, ?, ?, 1.0, 'seed_creator', ?)
                    """,
                    (
                        spec["slug"],
                        ex["title"],
                        json.dumps(ex["tags"], ensure_ascii=False),
                        ex["input_brief"],
                        ex["output_payload"],
                        ex["reason_note"],
                        now,
                    ),
                )
            seeded += 1

    # Sincronizar las skills activas al catalogo de Skills
    for spec in CREATOR_SPECS:
        if spec["phase"] == "active":
            sync_creator_skill_to_catalog(spec["slug"], updated_by="seed_creator")
    return seeded


def get_creator_detail(creator_slug: str) -> dict[str, Any] | None:
    with db.db_session() as conn:
        skill = conn.execute("SELECT * FROM creator_skills WHERE slug=?", (creator_slug,)).fetchone()
        if not skill:
            return None
        s = dict(skill)
        s["brain_domains"] = json.loads(s.get("brain_domains_json") or "[]")
        active_v = conn.execute(
            "SELECT * FROM creator_skill_versions WHERE id=?", (s["active_version_id"],)
        ).fetchone()
        versions = [
            dict(r)
            for r in conn.execute(
                "SELECT * FROM creator_skill_versions WHERE creator_slug=? ORDER BY id DESC LIMIT 20",
                (creator_slug,),
            ).fetchall()
        ]
        examples = [
            dict(r)
            for r in conn.execute(
                "SELECT * FROM creator_examples WHERE creator_slug=? ORDER BY kind ASC, score DESC, id DESC LIMIT 40",
                (creator_slug,),
            ).fetchall()
        ]
        for ex in examples:
            ex["tags"] = json.loads(ex.get("tags_json") or "[]")

        pending_fb = conn.execute(
            "SELECT COUNT(*) FROM creator_feedback WHERE creator_slug=? AND consumed_by_version_id IS NULL",
            (creator_slug,),
        ).fetchone()[0]

        # Top tags de rechazo recientes
        tag_counts: dict[str, int] = {}
        for row in conn.execute(
            "SELECT reason_tags_json FROM creator_feedback WHERE creator_slug=? AND verdict='rejected' ORDER BY id DESC LIMIT 60",
            (creator_slug,),
        ).fetchall():
            for t in json.loads(row["reason_tags_json"] or "[]"):
                tag_counts[t] = tag_counts.get(t, 0) + 1
        top_rejects = sorted(tag_counts.items(), key=lambda kv: kv[1], reverse=True)[:5]

        s["active_version"] = dict(active_v) if active_v else None
        s["versions"] = versions
        s["examples"] = examples
        s["golden_count"] = sum(1 for e in examples if e["kind"] == "golden")
        s["anti_count"] = sum(1 for e in examples if e["kind"] == "anti")
        s["pending_feedback_count"] = pending_fb
        s["top_reject_tags"] = [{"tag": k, "count": v} for k, v in top_rejects]
        s["reject_tags_catalog"] = REJECT_TAGS.get(creator_slug, [])
        return s


def list_creators_summary() -> list[dict[str, Any]]:
    with db.db_session() as conn:
        rows = conn.execute(
            "SELECT * FROM creator_skills ORDER BY CASE phase WHEN 'active' THEN 0 ELSE 1 END, slug ASC"
        ).fetchall()
        out = []
        for r in rows:
            s = dict(r)
            s["brain_domains"] = json.loads(s.get("brain_domains_json") or "[]")
            av = conn.execute(
                "SELECT id, version_tag, token_count, eval_score, updated_at FROM (SELECT id, version_tag, token_count, eval_score, created_at AS updated_at FROM creator_skill_versions WHERE id=?)",
                (s["active_version_id"],),
            ).fetchone()
            s["active_version_tag"] = av["version_tag"] if av else "v1.0"
            s["active_token_count"] = av["token_count"] if av else 0
            s["active_eval_score"] = av["eval_score"] if av else 0.0
            s["golden_count"] = conn.execute(
                "SELECT COUNT(*) FROM creator_examples WHERE creator_slug=? AND kind='golden'", (s["slug"],)
            ).fetchone()[0]
            s["anti_count"] = conn.execute(
                "SELECT COUNT(*) FROM creator_examples WHERE creator_slug=? AND kind='anti'", (s["slug"],)
            ).fetchone()[0]
            s["pending_feedback_count"] = conn.execute(
                "SELECT COUNT(*) FROM creator_feedback WHERE creator_slug=? AND consumed_by_version_id IS NULL",
                (s["slug"],),
            ).fetchone()[0]
            s["candidate_count"] = conn.execute(
                "SELECT COUNT(*) FROM creator_skill_versions WHERE creator_slug=? AND status='candidate'",
                (s["slug"],),
            ).fetchone()[0]
            in_t = max(1, int(s["total_input_tokens"] or 0))
            s["cache_hit_pct"] = round((int(s["total_cached_tokens"] or 0) * 100.0) / in_t, 1) if s["total_input_tokens"] else 0.0
            out.append(s)
        return out


def build_static_prefix(
    creator_slug: str,
    *,
    modality: str = "survival",
    extra_seed_examples: list[str] | None = None,
    max_golden: int = 3,
    max_anti: int = 2,
) -> tuple[str, str, int]:
    """
    Ensambla el prefijo ESTRICTAMENTE ESTATICO (Context Knapsack) para maximizar
    Implicit Prefix Caching en Gemini. Prohibido meter timestamps o contadores aqui.
    Devuelve (system_prefix_text, sha256_prefix, skill_version_id).
    """
    detail = get_creator_detail(creator_slug)
    if not detail or not detail["active_version"]:
        raise ValueError(f"Creador '{creator_slug}' no encontrado o sin version activa.")

    av = detail["active_version"]
    domains = set(detail["brain_domains"])
    if modality in ("boxpvp", "survival", "skyblock"):
        domains.add("modalidades")

    # Cargar SOLO las reglas activas del Cerebro ADN que corresponden a este Creador
    with db.db_session() as conn:
        rules = conn.execute(
            "SELECT domain, title, content FROM brain_rules WHERE is_active=1 ORDER BY priority DESC, slug ASC"
        ).fetchall()

    domain_rules_md: list[str] = []
    for r in rules:
        if r["domain"] in domains:
            domain_rules_md.append(f"### {r['title']}\n{r['content'].strip()}")

    # Seleccion determinista de ejemplos (priorizando coincidencia de modalidad para mantener estabilidad de cache)
    goldens = [e for e in detail["examples"] if e["kind"] == "golden"]
    goldens.sort(key=lambda e: (1 if modality in [t.lower() for t in e["tags"]] else 0, e["score"], e["id"]), reverse=True)
    goldens = goldens[:max_golden]

    antis = [e for e in detail["examples"] if e["kind"] == "anti"][:max_anti]

    sections: list[str] = [
        av["system_prompt_md"].strip(),
        "",
        "## Contexto ADN ThunderMC (Solo Dominios Relevantes)",
        "\n\n".join(domain_rules_md) if domain_rules_md else "(Sin reglas adicionales)",
    ]

    if goldens:
        sections.append("")
        sections.append("## Ejemplos Golden Aprobados por Sr Ramos (Referencia de Calidad)")
        for idx, g in enumerate(goldens, 1):
            sections.append(
                f"### Golden #{idx}: {g['title']}\n"
                f"- Brief: {g['input_brief']}\n"
                f"- Por que fue aprobado: {g['reason_note']}\n"
                f"- Salida de referencia:\n{g['output_payload'][:1400]}"
            )

    if antis:
        sections.append("")
        sections.append("## Anti-Ejemplos (PROHIBIDO Repetir Estos Errores)")
        for idx, a in enumerate(antis, 1):
            sections.append(
                f"### Anti #{idx}: {a['title']}\n"
                f"- Error cometido: {a['output_payload'][:500]}\n"
                f"- Regla correctiva: {a['reason_note']}"
            )

    if extra_seed_examples:
        cleaned = [s.strip() for s in extra_seed_examples if s and s.strip()]
        if cleaned:
            sections.append("")
            sections.append("## Ejemplos Semilla Aportados por Sr Ramos para Esta Sesion (Seguir Este Estilo)")
            for idx, ex_txt in enumerate(cleaned[:3], 1):
                sections.append(f"### Semilla #{idx}\n{ex_txt[:1800]}")

    sections.append("")
    sections.append(
        "## Regla Universal de Salida\n"
        "- Responde SIEMPRE exclusivamente en JSON valido segun el esquema pedido, sin explicaciones fuera del JSON.\n"
        "- Idioma: espanol neutro claro para jugadores de Minecraft 1.21.11."
    )

    prefix = "\n".join(sections).strip() + "\n"
    return prefix, gemini_client.hash_prefix(prefix), int(av["id"])


def recompute_mastery_metrics(creator_slug: str) -> dict[str, Any]:
    """Recalcula metricas reales de Maestria a partir de feedback real en SQLite (cero numeros inventados)."""
    with db.db_session() as conn:
        fbs = conn.execute(
            "SELECT verdict, soma_json FROM creator_feedback WHERE creator_slug=? ORDER BY id DESC LIMIT 50",
            (creator_slug,),
        ).fetchall()
        total_runs = conn.execute(
            "SELECT COUNT(*) FROM creator_runs WHERE creator_slug=?", (creator_slug,)
        ).fetchone()[0]
        total_artifacts = conn.execute(
            "SELECT COUNT(*) FROM creator_artifacts WHERE creator_slug=?", (creator_slug,)
        ).fetchone()[0]
        golden_cnt = conn.execute(
            "SELECT COUNT(*) FROM creator_examples WHERE creator_slug=? AND kind='golden'", (creator_slug,)
        ).fetchone()[0]

        if not fbs:
            first_pass = 0.0
            mastery = min(15.0, golden_cnt * 5.0)
        else:
            pos = sum(1 for f in fbs if f["verdict"] in ("golden", "approved"))
            first_pass = round((pos * 100.0) / len(fbs), 1)
            soma_avgs = []
            for f in fbs:
                try:
                    sj = json.loads(f["soma_json"] or "{}")
                    if isinstance(sj, dict):
                        scale = float(sj.get("_scale", 10.0)) or 10.0
                        vals = [float(v) for k, v in sj.items() if k != "_scale" and isinstance(v, (int, float))]
                        if vals:
                            avg_v = sum(vals) / len(vals)
                            norm_10 = max(1.0, min(10.0, avg_v * (10.0 / scale)))
                            soma_avgs.append(norm_10)
                except Exception:
                    pass
            soma_pct = (sum(soma_avgs) / len(soma_avgs)) * 10.0 if soma_avgs else first_pass
            # Factor de madurez de muestra: necesita >= 20 validaciones para acercarse a 100%
            sample_factor = min(1.0, len(fbs) / 20.0)
            mastery = round(((first_pass * 0.55) + (soma_pct * 0.45)) * (0.45 + 0.55 * sample_factor), 1)

        conn.execute(
            """
            UPDATE creator_skills
            SET mastery_score=?, first_pass_rate=?, total_runs=?, total_artifacts=?, updated_at=?
            WHERE slug=?
            """,
            (mastery, first_pass, total_runs, total_artifacts, int(time.time()), creator_slug),
        )
    return {"mastery_score": mastery, "first_pass_rate": first_pass, "total_runs": total_runs, "total_artifacts": total_artifacts}


def record_token_usage(creator_slug: str, in_tok: int, cached_tok: int, out_tok: int) -> None:
    with db.db_session() as conn:
        conn.execute(
            """
            UPDATE creator_skills
            SET total_input_tokens = total_input_tokens + ?,
                total_cached_tokens = total_cached_tokens + ?,
                total_output_tokens = total_output_tokens + ?,
                updated_at = ?
            WHERE slug = ?
            """,
            (int(in_tok), int(cached_tok), int(out_tok), int(time.time()), creator_slug),
        )


def sync_creator_skill_to_catalog(creator_slug: str, updated_by: str = "system") -> None:
    """Sincroniza la version activa del Creador como archivo SKILL.md navegable en la pestana Skills."""
    detail = get_creator_detail(creator_slug)
    if not detail or not detail["active_version"]:
        return
    av = detail["active_version"]
    cat_slug = f"creator-{creator_slug}"
    md = (
        f"---\n"
        f"name: {cat_slug}\n"
        f"description: {detail['tagline']} (Version activa {av['version_tag']})\n"
        f"---\n\n"
        f"{av['system_prompt_md'].strip()}\n\n"
        f"---\n"
        f"*Version activa:* `{av['version_tag']}` · *Tokens aprox.:* `{av['token_count']}` · "
        f"*Maestria:* `{detail['mastery_score']}%` · *Golden Bank:* `{detail['golden_count']}` ejemplos.\n"
    )
    now = int(time.time())
    with db.db_session() as conn:
        exists = conn.execute("SELECT slug FROM skills WHERE slug=?", (cat_slug,)).fetchone()
        if exists:
            conn.execute(
                "UPDATE skills SET name=?, category=?, description=?, updated_at=?, updated_by=? WHERE slug=?",
                (f"{detail['name']} ({av['version_tag']})", "El Creador AI", detail["tagline"], now, updated_by, cat_slug),
            )
        else:
            conn.execute(
                """
                INSERT INTO skills (slug, name, category, description, triggers, has_scripts, updated_at, updated_by)
                VALUES (?, ?, 'El Creador AI', ?, ?, 0, ?, ?)
                """,
                (cat_slug, f"{detail['name']} ({av['version_tag']})", detail["tagline"], f"creador {creator_slug}, {detail['name'].lower()}", now, updated_by),
            )
    sdir = config.SKILLS_DIR / cat_slug
    sdir.mkdir(parents=True, exist_ok=True)
    (sdir / "SKILL.md").write_text(md, encoding="utf-8", newline="\n")

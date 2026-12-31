from __future__ import annotations

import json
import time
from typing import Any

from . import config, db

BRAIN_DOMAINS: dict[str, str] = {
    "identidad_visual": "Identidad Visual & Paletas",
    "menus_gui": "Menus GUI (Sin Textura)",
    "texturas_gui": "Texturas Custom GUI (ItemsAdder)",
    "java_paper": "Ingenieria Java 21 / Paper 1.21.11",
    "modalidades": "Modalidades (BoxPvP / Survival / Skyblock)",
    "economia_progresion": "Economia, Progresion & Calidades",
    "dialogos_3d": "Dialogos NPC, Modelos 3D & UX",
    "red_teaming": "Red Teaming & Seguridad Produccion",
    "lecciones": "Lecciones Aprendidas (Feedback)",
}

DEFAULT_BRAIN_RULES: list[dict[str, Any]] = [
    {
        "slug": "paleta-identidad-thunder",
        "domain": "identidad_visual",
        "title": "Paleta Canonica y Simbolos Oficiales ThunderMC",
        "priority": 100,
        "summary": "Colores hex oficiales de marca (#FEEB00, #FFF275), 4 divisas del servidor y simbolos UI.",
        "content": """## Paleta Oficial de Marca y Divisas
- **Amarillo Thunder (Acento principal):** `&#FEEB00`
- **Titulos secundarios / Secciones:** `&#FFF275`
- **Texto descriptivo:** `&f` (blanco) | **Detalles / Subtitulos:** `&8` (gris oscuro) | **Hints CTA:** `&7▶ Click para ...`
- **Separador de titulos GUI:** `&0&l|&r`
- **Confirmar / Exito:** `&#00FC00` o `&#59E91F` | **Cancelar / Error:** `&#FF0000` o `&#EB1717`

## 4 Divisas Canonicas
| Divisa | Hex | Simbolo | Icono | Placeholder PAPI |
|---|---|---|---|---|
| Dinero | `&#59E91F` | `$` | `EMERALD` | `%vault_eco_balance_formatted%` |
| Almas | `&#34B0F3` | `🔥` | `SOUL_CAMPFIRE` | `%thundercurrencys_almas%` |
| Zafiros | `&#1E6BFF` | `💎` | `DIAMOND` | `%thundercurrencys_zafiros%` |
| Experiencia | `&#D48BFF` | `✦` | `EXPERIENCE_BOTTLE` | `%player_level%` |

## Iconos y Vinetas Permitidas
`»`, `▶`, `•`, `✦`, `⁂`, `⭐`, `⚔`, `⛏`, `💎`, `👑`, `⌚`, `👤`, `▪`, `▫`.""",
    },
    {
        "slug": "calidades-oficiales-items",
        "domain": "economia_progresion",
        "title": "Escala Canonica de 6 Calidades y Lore de Items",
        "priority": 95,
        "summary": "Gradientes hex exactos, prefijo &8⁂, barra de 5 estrellas y regla de color de nombre.",
        "content": """## Escala Oficial (Inmutable)
Siempre agregar 1 espacio al inicio del renglon de calidad (`' &8⁂ ...'`) para mantener sangria uniforme.
El nombre del item debe usar el **ultimo codigo hex** del gradiente de su calidad.

1. **SUPER (1★)** — Nombre `&#3CDB10`:
   ` &8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐`
2. **RARA (2★)** — Nombre `&#1DC8FF`:
   ` &8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐`
3. **EPICA (3★)** — Nombre `&#732AE2`:
   ` &8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐`
4. **MITICA (4★)** — Nombre `&#D02626`:
   ` &8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐`
5. **DIVINA (5★)** — Nombre `&#EFFF00`:
   ` &8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐`
6. **LIMITED (Jackpot)** — Nombre `&#5489FF`:
   ` &8⁂ &#FF4B4B&l¡&#FF8B2D&lL&#FFD031&lI&#DCFF39&lM&#A5FF3F&lI&#6DFF45&lT&#3BFFC7&lE&#58D0FF&lD&#5489FF&l! &#FD9A00&m⭐&#FAB300&m⭐&#F6CD00&m⭐&#F3E600&m⭐&#EFFF00&m⭐`""",
    },
    {
        "slug": "estandares-deluxemenus-sin-textura",
        "domain": "menus_gui",
        "title": "Estandares de Menus GUI Sin Textura (DeluxeMenus 1.21.11)",
        "priority": 100,
        "summary": "Estructura de titulos, item_flags modernos, layouts 36/54, navbar, lore y sonidos.",
        "content": """## Reglas Obligatorias de Sintaxis
- **PROHIBIDO** sintaxis legacy (`hide_attributes: true`, `hide_enchantments: true`, `hide_effects: true`).
- **OBLIGATORIO** usar lista `item_flags`: `HIDE_ATTRIBUTES`, `HIDE_ENCHANTS`, `HIDE_POTION_EFFECTS`, `HIDE_ITEM_SPECIFICS`, `HIDE_ADDITIONAL_TOOLTIP`.
- Para Armor Trims en GUI declarar SIEMPRE ambas claves: `trim_material` + `trim_pattern`.

## Titulo y Anatomia del Lore
- **Patron de titulo:** `&0&l|&r &0<Categoria> » &8<Subtitulo>` (mantener corto para no truncar si lleva contador).
- **Lore canonico:**
  1. `&8<Subtitulo contextual>`
  2. `''`
  3. ` &8| &fCampo: &#FEEB00Valor` (o ` &8• &fCampo: &7Valor`)
  4. `''`
  5. `&7▶ Click para <accion>`

## Layouts y Ergonomia
- **Minimo 4 filas (`size: 36`)** en menus principales/intermediarios para dejar aire visual antes del navbar.
- **6 filas (`size: 54`)** para Dashboards, Niveles, Trabajos y Progresion:
  - Barra inferior (slots 45-53): Info/Filtro en 45, Pagina Anterior 48, Volver/Cerrar (`DARK_OAK_DOOR`) en 49, Pagina Siguiente 50, Economia (`head-%player_name%`) en 53.
  - Evitar sobre-rellenar con paneles de cristal que ensucien la lectura; priorizar claridad visual.
- **Sonidos:** Clic `UI_BUTTON_CLICK`, Volver `BLOCK_NOTE_BLOCK_BASS`, Error `ENTITY_VILLAGER_NO`, Exito `ENTITY_PLAYER_LEVELUP` / `ENTITY_EXPERIENCE_ORB_PICKUP`.""",
    },
    {
        "slug": "estandares-gui-con-textura-itemsadder",
        "domain": "texturas_gui",
        "title": "Arquitectura de Menus GUI Con Textura Custom (ItemsAdder 4.0.18)",
        "priority": 98,
        "summary": "Geometria exacta 256x256, negative space :offset_-8:, slots 18x18 y fallback Bedrock.",
        "content": """## Geometria Exacta Minecraft / ItemsAdder
- **Lienzo PNG:** `256x256` RGBA pixel-art puro (cero antialiasing borroso, escalado entero).
- **Contenedor 6 filas (`size: 54`):** Caja visible `176x222 px` dentro del lienzo `256x256` (o `176x133 px` para zona superior de 6 filas + header).
- **Coordenadas exactas de ranuras (slots 0..53):**
  - Columna `c` (`0..8`): `x = 7 + c * 18` (celda `18x18 px`, icono interior `16x16 px`).
  - Fila `r` (`0..5`): `y = 17 + r * 18`.
- **Anclaje en `menu_title` (ItemsAdder 4.0.18):**
  - Usar `&f:offset_-8::<namespace>_gui:` (o `shift` de `font_images` con `y_position: -16`, `scale_ratio: 222` o `height: 256`, `ascent: 13` calibrado a la fuente del pack).
  - En los slots clicables integrados en la textura, usar icono transparente (`PAPER` con modelo vacio `thunder_ui:blank` / `itemsadder:blank`) con el `display_name` y `lore` canonico ThunderMC.

## Direccion de Arte de Texturas GUI ThunderMC
- **Base:** Carbon / Obsidiana calida (`#14110E` / `#1D1914`), nunca blanco vanilla ni gradientes plasticos.
- **Marco:** Bisel doble pixel art con remaches en **Oro Thunder (`#FEEB00` / `#C49B12`)** y acento de modalidad (BoxPvP `#D93829`, Survival `#34B45E`, Skyblock `#2FB7D3`, Eventos `#BD8AEF`).
- **Compatibilidad Bedrock (Geyser/Floodgate):** Detectar jugadores Bedrock (`%floodgate_is_bedrock%` o prefijo `.`) y servir automaticamente el titulo limpio sin glyph negativo o el menu sin textura equivalente para evitar caracteres rotos.""",
    },
    {
        "slug": "arquitectura-java21-paper-thundermc",
        "domain": "java_paper",
        "title": "Convenciones de Desarrollo Java 21 / Paper 1.21.11",
        "priority": 100,
        "summary": "Estructura de paquetes com.thundermc.*, SQLite WAL async, Adventure API y hooks del ecosistema.",
        "content": """## Stack Obligatorio
- **Runtime:** Java `21` | **API:** Paper `1.21.11-R0.1-SNAPSHOT` (`api-version: '1.21'`).
- **Paquetes:** `com.thundermc.<modulo>` (ej. `com.thundermc.boxlevels.ThunderBoxLevelsPlugin`).
- **Estructura de clases:**
  - `<Nombre>Plugin.java` (ciclo de vida, registro seguro de managers, shutdown ordenado con flush sync).
  - `storage/StorageManager.java` (**SQLite WAL** en hilo dedicado `ExecutorService` single-thread + `ConcurrentHashMap<UUID, Profile>` cache en memoria; **NUNCA** hacer I/O SQL en el Main Thread!).
  - `manager/<Dominio>Manager.java` (logica pura de negocio, formulas configurables, eventos custom).
  - `listener/*.java` (listeners ligeros con early-return en eventos calientes como `BlockBreakEvent` o `EntityDamageByEntityEvent`).
  - `menu/*.java` (menus nativos o sincronizacion con DeluxeMenus/ItemsAdder).
  - `hook/PapiExpansion.java` (placeholders siempre registrados si `PlaceholderAPI` existe).
- **Texto y Colores:** Traducir `&#RRGGBB` + `&` mediante `LegacyComponentSerializer` / Adventure `Component`.
- **Dependencias estandar del ecosistema:** `PlaceholderAPI` (`softdepend`/`depend`), `Vault` (`softdepend`), `ItemsAdder`, `WorldGuard`, `MythicMobs`, `FancyNpcs`, `floodgate`.""",
    },
    {
        "slug": "modalidad-boxpvp-estandar",
        "domain": "modalidades",
        "title": "Estándar de Diseño y Mecánicas para BoxPvP ThunderMC",
        "priority": 92,
        "summary": "Bucle PvP + Minas compactas, progresion de niveles rapida, anti-kill-farm y recompensas por hito.",
        "content": """## Bucle Core de BoxPvP
- **Ritmo alto:** Sesiones intensas de combate en arena cerrada + farmeo rapido en minas de cubos por tier + captura de puntos/KoTH.
- **Fuentes de XP de Niveles en BoxPvP:**
  1. **Kills PvP:** XP principal + bonus por racha (`killstreak`) y bonus por matar a un jugador de nivel superior.
  2. **Minado en Minas BoxPvP:** XP secundaria controlada por tipo de bloque (evitar bloques colocados por jugadores!).
  3. **Eventos / KoTH / Asistencias:** XP por dano porcentual (asistencia >= 30% de vida) para premiar peleas en equipo sin robar kills.
- **Curva de XP:** Polinomica suave (`base * level^exponent`, ej. `120 * n^1.45`) con hitos mayores cada 5 niveles (unlock de mina/kit/tag/multiplicador) y sistema opcional de **Prestigio**.
- **Estetica BoxPvP:** Contraste agresivo Obsidiana `#120F0E` + Oro Thunder `#FEEB00` + Carmesi Forja `#E03E2D`.""",
    },
    {
        "slug": "modalidad-survival-rpg-estandar",
        "domain": "modalidades",
        "title": "Estándar Survival RPG (Camino de Honor, Mazmorras y Economía)",
        "priority": 90,
        "summary": "Alineacion con ThunderLevels, RankUp, MythicMobs 5.11.2, Economy faucets/sinks y 75 plugins activos.",
        "content": """## Ecosistema Survival Producción (`575c7473`) y Pruebas (`274758bd`)
- **Progresión existente:** `ThunderLevels` (Camino de Honor 25 niveles en 5 rangos: Novato, Promesa, Elite, Heroe, Leyenda), `ThunderJobs`, `ThunderHomes`, `ThunderCosmetics`, `ThunderShields`, `ThunderForge`, `ThunderDungeonLoot`, `ThunderAtlas`.
- **Balance RPG:** Toda arma/armadura/boss debe calcular `EHP` y `TTK` reales (Armor/Toughness/EPF 1.21.11) evitando power creep.
- **Economia:** Todo faucet nuevo (recompensas de nivel/misiones) debe tener su sink correspondiente y respetar las 4 divisas (Dinero, Almas, Zafiros, XP).
- **Regla de Oro:** Survival Produccion es SOLO LECTURA hasta validacion completa en Pruebas (`274758bd`).""",
    },
    {
        "slug": "dialogos-npcs-y-3d-ux",
        "domain": "dialogos_3d",
        "title": "Diálogos ActionBar de NPCs y Presupuestos 3D (MEG R4 / ItemsAdder)",
        "priority": 85,
        "summary": "ActionBar typewriter con cabeza ObjectContents.playerHead(), #FEEB00 y budgets 3D.",
        "content": """## Diálogos de NPCs
- Siempre por **ActionBar** (nunca spam en chat), con cabeza del NPC vía `ObjectContents.playerHead()` de FancyNpcs, nombre en `&#FEEB00&l<NPC> &8» &f...`, cursor `&7▌`, `1 char/tick`, sonido `BLOCK_WOODEN_BUTTON_CLICK_ON` + `UI_BUTTON_CLICK` y `Set<UUID>` anti-solapamiento.

## Modelos 3D (Blockbench 4.10 + MEG R4.2.0 + ItemsAdder 4.0.18)
- Purgar `reference_images`, convertir BB 5.0 → 4.10, texturas potencia de 2 (`16x16`/`32x32`), PNG comprimido sin pérdida.
- Budgets: Armas IA `<= 60` cubos; Mobs MEG `<= 25` huesos / `<= 120` cubos; Bosses `<= 45` huesos / `<= 240` cubos.""",
    },
    {
        "slug": "red-teaming-obligatorio-thunder",
        "domain": "red_teaming",
        "title": "Checklist Red Teaming Obligatorio (Anti-Exploit y MSPT)",
        "priority": 99,
        "summary": "Controles obligatorios contra dupes, kill-farming, lag de ticks, race conditions y Bedrock.",
        "content": """## Riesgos Fatales a Bloquear en Todo Prototipo
1. **Doble reclamo de recompensas (Dupe):** Usar bitmask persistente `claimed_mask` o tabla `claimed_rewards(uuid, reward_id PRIMARY KEY)` con validacion atomica en memoria (`Set.add` antes de entregar item/dinero).
2. **Kill-farming / Alt-boosting (PvP/BoxPvP):** Cooldown por pareja `(killerUUID, victimUUID)` (ej. 180s), limite de kills premiadas por misma IP/subnet y deteccion de suicidio/mismo inventario vacio.
3. **Exploit de Bloques Colocados (Minas/Jobs):** Validar region WorldGuard de mina o registrar metadata/PersistentDataContainer para no dar XP por bloques colocados por jugadores (`Silk Touch` loop).
4. **Sobrecarga MSPT (Main Thread):** Cero queries SQL sincronas durante juego; flush batch async cada 60s + save en `PlayerQuitEvent` y `onDisable`.
5. **Seguridad de Inventario GUI:** Cancelar `InventoryClickEvent` y `InventoryDragEvent` por `InventoryHolder` propio (nunca solo por titulo!) y bloquear shift-click / number-key hotbar swap.
6. **Crossplay Bedrock (Floodgate):** Fallback limpio de titulos GUI sin negative-space glyphs rotos.""",
    },
    {
        "slug": "lecciones-aprendidas-sr-ramos",
        "domain": "lecciones",
        "title": "Lecciones Históricas Aprobadas por Sr Ramos",
        "priority": 96,
        "summary": "Reglas consolidadas de feedback real de Sr Ramos en menus, economias y UX.",
        "content": """## Reglas Derivadas de Feedback Real
- **Coherencia de filtros:** Cada menu lista unicamente sus propias categorias; nunca copiar filtros de otro contexto.
- **Limpieza visual en 6 filas:** En mercados/tableros de 54 slots, evitar marcos excesivos de cristal alrededor de items; colocar indicadores directamente debajo del item y usar lores breves horizontalmente.
- **Universalidad de Balance:** Usar `head-%player_name%` con bloque multimoneda en menus de economia.
- **Aislamiento de prototipos:** No enlazar un prototipo nuevo a menus viejos de produccion sin orden directa.
- **Estilo Core en herramientas internas:** Sin glows ni animaciones innecesarias; densidad informativa limpia y directa.""",
    },
]


def ensure_brain_seeded() -> int:
    """Asegura que brain_rules tenga la semilla inicial real de ThunderMC y sincroniza la skill."""
    now = int(time.time())
    inserted = 0
    with db.db_session() as conn:
        existing = conn.execute("SELECT COUNT(*) AS c FROM brain_rules").fetchone()["c"]
        if existing == 0:
            for r in DEFAULT_BRAIN_RULES:
                conn.execute(
                    """
                    INSERT OR IGNORE INTO brain_rules (slug, domain, title, priority, summary, content, is_active, updated_at, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, 1, ?, 'seed_cerebro')
                    """,
                    (r["slug"], r["domain"], r["title"], r["priority"], r["summary"], r["content"], now),
                )
                inserted += 1
    sync_architect_skill(updated_by="seed_cerebro")
    return inserted


def get_ecosystem_snapshot() -> dict[str, Any]:
    """Lee el estado real y vivo de ThunderHub (plugins, servidores, modelos, skills, reglas)."""
    with db.db_session() as conn:
        plugins = [dict(r) for r in conn.execute("SELECT * FROM plugins ORDER BY name COLLATE NOCASE").fetchall()]
        models = [dict(r) for r in conn.execute("SELECT slug, name, target, namespace, cubes, bones, animations_json FROM models ORDER BY name COLLATE NOCASE").fetchall()]
        skills = [dict(r) for r in conn.execute("SELECT slug, name, category, description FROM skills ORDER BY category, name COLLATE NOCASE").fetchall()]
        rules = [dict(r) for r in conn.execute("SELECT * FROM brain_rules ORDER BY priority DESC, domain ASC, title COLLATE NOCASE").fetchall()]

    pruebas_plugins = []
    survival_plugins = []
    unused_plugins = []
    for p in plugins:
        srvs = json.loads(p.get("deployed_servers") or "[]")
        p["deployed_servers_list"] = srvs
        p["dependencies_list"] = json.loads(p.get("dependencies") or "[]")
        if "pruebas" in srvs:
            pruebas_plugins.append(p["name"])
        if "survival" in srvs:
            survival_plugins.append(p["name"])
        if not srvs:
            unused_plugins.append(p["name"])

    active_rules = [r for r in rules if r["is_active"]]
    return {
        "counts": {
            "plugins_total": len(plugins),
            "plugins_pruebas": len(pruebas_plugins),
            "plugins_survival": len(survival_plugins),
            "plugins_unused": len(unused_plugins),
            "models_total": len(models),
            "skills_total": len(skills),
            "brain_rules_total": len(rules),
            "brain_rules_active": len(active_rules),
        },
        "pruebas_plugins": pruebas_plugins,
        "survival_plugins": survival_plugins,
        "plugins": plugins,
        "models": models,
        "skills": skills,
        "rules": rules,
        "active_rules": active_rules,
    }


def compile_master_brain_markdown(snapshot: dict[str, Any] | None = None, extra_brief: str = "") -> str:
    """Compila TODO el Cerebro ADN Thunder + inventario vivo del ecosistema en un contexto maestro."""
    snap = snapshot or get_ecosystem_snapshot()
    c = snap["counts"]

    lines: list[str] = [
        "---",
        "name: thunder-ecosystem-architect",
        "description: Cerebro maestro vivo de arquitectura, desarrollo Java 21 / Paper 1.21.11, diseno de menus GUI (con y sin textura), arte y Red Teaming del ecosistema ThunderMC.",
        "---",
        "",
        "# Thunder Ecosystem Architect — Cerebro Maestro Vivo",
        "",
        "> Este documento se compila automaticamente desde el **Cerebro ADN Thunder** y el estado real de **ThunderHub**.",
        "> Cualquier agente IA, desarrollador o disenador que siga este contexto debe operar exactamente con los estandares de **ThunderStudios / ThunderMC**.",
        "",
        "## 1. Pulso Vivo del Ecosistema ThunderMC",
        f"- **Plugins registrados:** `{c['plugins_total']}` (`{c['plugins_pruebas']}` activos en Pruebas `274758bd`, `{c['plugins_survival']}` activos en Survival `575c7473`, `{c['plugins_unused']}` en catalogo/archivo).",
        f"- **Plugins activos en Survival Produccion:** {', '.join(f'`{x}`' for x in snap['survival_plugins']) or 'Ninguno'}",
        f"- **Plugins activos en Pruebas Sandbox:** {', '.join(f'`{x}`' for x in snap['pruebas_plugins']) or 'Ninguno'}",
        f"- **Modelos 3D en catalogo:** `{c['models_total']}` (ItemsAdder 4.0.18 + ModelEngine R4.2.0).",
        f"- **Skills operativas disponibles:** `{c['skills_total']}`.",
        f"- **Reglas ADN activas:** `{c['brain_rules_active']}` / `{c['brain_rules_total']}`.",
        "",
        "## 2. Reglas Activas del Cerebro ADN Thunder",
        "",
    ]

    by_domain: dict[str, list[dict[str, Any]]] = {}
    for r in snap["active_rules"]:
        by_domain.setdefault(r["domain"], []).append(r)

    for dom_key, dom_label in BRAIN_DOMAINS.items():
        dom_rules = by_domain.get(dom_key, [])
        if not dom_rules:
            continue
        lines.append(f"### [{dom_label}]")
        lines.append("")
        for r in dom_rules:
            lines.append(f"#### {r['title']} (`{r['slug']}` · prioridad {r['priority']})")
            if r.get("summary"):
                lines.append(f"*{r['summary']}*")
            lines.append("")
            lines.append(r["content"].strip())
            lines.append("")

    # Dominios custom que pueda anadir el equipo
    for dom_key, dom_rules in by_domain.items():
        if dom_key in BRAIN_DOMAINS:
            continue
        lines.append(f"### [{dom_key}]")
        lines.append("")
        for r in dom_rules:
            lines.append(f"#### {r['title']} (`{r['slug']}`)")
            lines.append(r["content"].strip())
            lines.append("")

    if extra_brief.strip():
        lines.extend([
            "---",
            "",
            "## 3. Encargo Especifico del Prototipo",
            "",
            extra_brief.strip(),
            "",
        ])

    return "\n".join(lines).strip() + "\n"


def sync_architect_skill(updated_by: str = "system") -> None:
    """Mantiene sincronizada la skill oficial 'thunder-ecosystem-architect' dentro de Skills."""
    slug = "thunder-ecosystem-architect"
    md = compile_master_brain_markdown()
    now = int(time.time())
    desc = "Cerebro vivo y auto-actualizable del ecosistema ThunderMC (Java 21 Paper, Menus GUI sin/con textura, calidades, modalidades y Red Teaming)."
    with db.db_session() as conn:
        exists = conn.execute("SELECT slug FROM skills WHERE slug=?", (slug,)).fetchone()
        if exists:
            conn.execute(
                "UPDATE skills SET name=?, category=?, description=?, updated_at=?, updated_by=? WHERE slug=?",
                ("Thunder Ecosystem Architect (Cerebro Vivo)", "ThunderMC Core", desc, now, updated_by, slug),
            )
        else:
            conn.execute(
                """
                INSERT INTO skills (slug, name, category, description, triggers, has_scripts, updated_at, updated_by)
                VALUES (?, ?, ?, ?, ?, 0, ?, ?)
                """,
                (
                    slug,
                    "Thunder Ecosystem Architect (Cerebro Vivo)",
                    "ThunderMC Core",
                    desc,
                    "prototipo, arquitecto thunder, crea plugin, menu con textura, cerebro thunder",
                    now,
                    updated_by,
                ),
            )
    sdir = config.SKILLS_DIR / slug
    sdir.mkdir(parents=True, exist_ok=True)
    (sdir / "SKILL.md").write_text(md, encoding="utf-8", newline="\n")

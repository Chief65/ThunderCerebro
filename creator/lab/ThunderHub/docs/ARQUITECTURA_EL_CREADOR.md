# Blueprint Técnico: Módulo "El Creador" — ThunderHub AI Production Engine

**Versión:** 1.0 | **Fecha:** 2026-12-31 | **Autor:** Jordan (para Sr Ramos)  
**Estado:** Borrador Arquitectónico para Aprobación  
**Ámbito:** `creator/lab/ThunderHub/` (Python 3.12 · Starlette · Uvicorn · SQLite WAL · Vanilla JS)  
**Objetivo:** Transformar el prototipador determinista actual (`thunder_architect.py`) en una **cadena de producción IA multi-etapa, auto-mejorable y optimizada en tokens** compuesta por **6 Creadores Acertados**, un **Controlador de Progreso/Maestría** y un motor de **Creación en Masa (Batch Forge + Triaje HITL)**.

---

## 0. Honestidad Radical: Lo que Sé (Verificado) vs. Lo que Asumo (Pendiente)

### Verificado en el código actual de ThunderHub (`creator/lab/ThunderHub/`)
- **Stack real en producción/local:** `Starlette`, `Uvicorn`, `SQLite WAL`, `Pillow`, `numpy`, `PyYAML`, frontend modular Vanilla JS (`static/js/views/*`) y RBAC (`ADMIN`, `DEV`, `BUILDER`, `VIEWER`).
- **Cerebro ADN operativo (`app/thunder_brain.py`):** Tabla `brain_rules` con 10 reglas sembradas y compilación automática a `data/storage/skills/thunder-ecosystem-architect/SKILL.md`.
- **Motores reutilizables ya construidos (0 tokens):**
  - `app/bbmodel_engine.py`: optimización lossless `.bbmodel`, downgrade `5.0 → 4.10`, purga `reference_images`, conversión a ItemsAdder 4.0.18 y ModelEngine R4.2.0.
  - `app/thumb_renderer.py`: renderizador 3D software en `numpy + Pillow` (thumbnails PNG `512×512` con z-buffer y UV reales, sin GPU ni navegador headless).
  - `app/gui_texture_gen.py`: generador pixel-art `256×256` alineado a slots `18×18` por modalidad.
  - `static/js/viewer3d.js` y `static/js/gui_preview.js`: visor 3D interactivo y simulador GUI `9×N` en navegador.
- **Brecha actual:** `app/thunder_architect.py` es **100% plantilla estática Python**; no invoca ningún LLM, no ejecuta etapas divergentes/convergentes, no mide tasa de acierto ni modifica prompts/skills con el feedback del Sr Ramos.

### Supuestos y Decisiones Pendientes (`❓`)
- ❓ **Proveedor(es) de API LLM:** Qué APIs se configurarán en `.env` de ThunderHub (Gemini API, Anthropic Claude, OpenAI, OpenRouter, o puente local). *Recomendación técnica en Sección 7.*
- ❓ **Motor visual para Sprites complejos (`32×32`+):** Si el Creador de Sprites arrancará 100% con **matriz pixel-art programática + LLM** (coste casi cero, control exacto de rejilla `16×16`) o integrará también API pixel-native (`Retro Diffusion` / `PixelLab` / `Nano Banana`).
- ❓ **Compilación Java en vivo dentro de ThunderHub:** Si el host (VPS/Docker/Vultam) dispondrá de **JDK 21 (`javac`) + JARs en `creator/lib/`** para validar compilación real en Etapa 3, o si el contenedor correrá solo con Python (validación estática AST/regex).
- ❓ **Presupuesto mensual/diario de tokens:** Tope duro en USD/día para el circuit-breaker de la Creación en Masa.

---

## 1. Arquitectura Macro: Cerebro + 6 Creadores + Controlador + Batch Forge

```mermaid
flowchart TB
    User["Sr Ramos (Operador / Director)"]

    subgraph HUB["ThunderHub Web UI"]
        UI_Create["El Creador (6 Herramientas)"]
        UI_Ctrl["Controlador de Progreso & Maestria"]
        UI_Batch["Boton Creacion en Masa + Sala Triaje HITL"]
    end

    subgraph BRAIN["Capa de Memoria y Skills Versionadas"]
        ADN[("Cerebro ADN\nbrain_rules")]
        SKILLS[("6 Skills Versionadas\nv1.0 -> vN.M")]
        GOLD[("Banco Golden & Anti-Ejemplos\n(Few-Shot por Creador)")]
    end

    subgraph ENGINE["Motor Orquestador Multi-Etapa"]
        Router["Etapa 0: Router + Context Knapsack\n(Prefix Cacheable)"]
        S1["Etapa 1: Sketch Divergente\n(3-4 variantes · Modelo Ligero)"]
        G1{{"Gate HITL #1\nElegir direccion"}}
        S2["Etapa 2: Desarrollo Pro\n(Modelo Frontier + Structured Output)"]
        S3["Etapa 3: Bugs & Seguridad\n(Validadores 0-token + Red-Team Critic)"]
        S4["Etapa 4: Pulido Visual & UX\n(Render local + Vision Judge)"]
        S5["Etapa 5: Optimizacion\n(MSPT / Pack / Bedrock / Lossless)"]
        G2{{"Gate HITL #2\nAprobar / Corregir / Calificar"}}
    end

    subgraph FLYWHEEL["Feedback Flywheel (Auto-Entrenamiento)"]
        FBLog[("Registro Feedback + Diffs")]
        Cause["Clasificador Causa Raiz"]
        Comp["Compilador GEPA/Maestro\n(Candidata vN+1 + Eval Regresion)"]
    end

    subgraph BATCH["Motor Creacion en Masa"]
        Matrix["Matriz Diversidad Ortogonal"]
        CacheAPI["Prefix Cache (-90%) +\nBatch API (-50%)"]
        Expand["Compilador Determinista\n(DSL -> YAML/PNG/Preview)"]
    end

    User --> UI_Create & UI_Ctrl & UI_Batch
    ADN & SKILLS & GOLD --> Router
    UI_Create --> Router --> S1 --> G1 --> S2 --> S3 --> S4 --> S5 --> G2
    S3 -. "Max 2 retries\n(Grounded Reflexion)" .-> S2
    S4 -. "Max 1 ajuste visual" .-> S2
    G2 --> FBLog
    UI_Batch --> Matrix --> CacheAPI --> Expand --> UI_Batch
    UI_Batch -- "Votos Oro / Descarte / Tags" --> FBLog
    FBLog --> Cause --> Comp
    Comp -- "Promocion 1-clic tras Eval" --> SKILLS & GOLD
    ENGINE & BATCH --> UI_Ctrl
```

---

## 2. Anatomía de los 6 "Creadores Acertados"

Principio rector (de `maestro-prompts`): **NO usar un super-prompt monolítico omnisciente.** Cada Creador es un especialista independiente con su propio genoma de prompt (`SKILL.md` versionado), su propio subconjunto de reglas del Cerebro ADN (aislamiento de contexto), sus propios validadores deterministas (0 tokens) y su propia rúbrica SOMA.

### Tabla Comparativa de los 6 Especialistas

| # | Creador Acertado | Artefacto Final | Qué Produce en Etapa 1 (Sketch Barato) | Validadores Deterministas (0 Tokens, Etapa 3/5) | Preview Nativo en ThunderHub | Skill Base Existente a Absorber |
|---|---|---|---|---|---|---|
| **1** | **Modelos 3D** | `.bbmodel` (v4.10) + JSON ItemsAdder + PNG textura + configs MEG/IA | 3–4 **blueprints de silueta** (lista de huesos/cubos clave + proporciones + mini-render wireframe/bloqueo rápido con `thumb_renderer.py`) | Presupuesto huesos/cubos (`modelado-3d-thundermc`), prefijos `h_`/`b_` (`X==Z`), rotaciones Java 1 eje `[-16,32]`, detección Z-fighting, texturas PoT, peso Pack `<15 MB`, `bbmodel_engine.py` | `viewer3d.js` + `thumb_renderer.py` (vistas frente/lado/iso) | `modelado-3d-thundermc`, `bbmodel-pipeline-thundermc` |
| **2** | **Sprites** | PNG `16×16` / `32×32` / `64×64` / Armaduras `128×64` / GUI `256×256` + `.mcmeta` | 4 **thumbnails/matrices de silueta + rampa de 5 tonos** escalados `×12` nearest-neighbor sobre slot `#8B8B8B` | Dimensiones múltiplo de `16`/PoT, **cero `#000000` puro**, tope de colores (`<=16` en 16×16), modo `RGBA` puro (sin `iaPR`), `frametime` entero en `.mcmeta`, contraste de silueta | Canvas pixel-perfect `×12` + mockup slot inventario MC | `pixelart-llaves-thundermc`, `armor-style-extractor-thundermc`, `gui_texture_gen.py` |
| **3** | **Menús** | YAML DeluxeMenus (vanilla + textured) + PNG `256×256` + YAML ItemsAdder | 3–4 **wireframes de rejilla `9×4` / `9×6`** en JSON compacto (distribución de slots, densidad, jerarquía visual) | Parser PyYAML, bloqueo flags legacy (`hide_attributes`), `item_flags` obligatorios, colisión de slots, regla 4 filas mín., longitud de título anti-truncado, `trim_material`+`trim_pattern`, fallback Bedrock | `gui_preview.js` interactivo (con tooltips hover + toggle Vanilla/Textura) | `deluxemenus-builder`, `gui_texture_gen.py` |
| **4** | **Items** | Config YAML (`ExecutableItems` / `ItemsAdder` / `ItemEdit` / `MythicMobs` drops) | 3–4 **fichas de arquetipo mecánico** (rol, tier, stats numéricos, pasiva/activa en 4 líneas) | **Calculadora Python EHP/DPS/TTK 1.21.11**, topes duros anti-power-creep (`Sharp <=6`, `KB <=2`, `Prot <=5`, salto tier `+15%..+25%`), regex exacto de calidad (`&8⁂` + hex + estrellas), anti-corrupción `#x008d` | Simulador de Tooltip Minecraft + gráfico radar de balance vs tier | `combat-rpg-balance-thundermc`, `estandar-calidades-items.md` |
| **5** | **Lores** | Bloques de Lore, Diálogos NPC ActionBar, Quests, Textos Tienda/Discord | 4 **enfoques de voz/tono** (Épico, Técnico/Conciso, Misterioso, Humor/Evento) en borrador corto | Ancho máximo horizontal (`<=36` chars visibles por línea sin códigos hex), sangría `1 espacio` en calidad, detección de clichés prohibidos, longitud ActionBar (`1 char/tick`), chequeo de canon THUNDERVERSE | Simulador Tooltip MC + barra ActionBar animada typewriter | `estandar_dialogos_npcs.md`, `skills/studio/lore-keeper.md`, `dialogue-writer.md` |
| **6** | **Plugins** | Proyecto Java 21 / Paper `1.21.11` (`src/`, `plugin.yml`, `config.yml`, `pom.xml`, docs) | 3 **propuestas de arquitectura** (clases, comandos, tablas SQLite, hooks, trade-offs MSPT) — **sin generar código aún** | Compilación `javac` con Paper 1.21.11 API (si JDK disponible), linter estático anti-SQL en Main Thread, anti-dupe (`claimed_mask`/atómico), `InventoryHolder` check, `onDisable` flush, detección APIs deprecadas | Árbol de código con diff + panel de diagnóstico compilador/Red-Team | `thundermc-ops`, `thunder_architect.py` |

### Detalle Crítico para Modelos 3D y Sprites (Evitar Trampas Comunes de IA)
1. **Modelos 3D Minecraft ≠ Mallas Triangulares Genéricas:** Herramientas tipo Meshy/Tripo generan mallas high-poly triangulares inútiles para Minecraft/ModelEngine/ItemsAdder. El Creador Acertado de Modelos 3D debe operar con un **DSL Procedural de Primitivas Blockbench** (el LLM produce especificaciones estructuradas de piezas, simetrías, rotaciones de 1 eje, jerarquía `h_`/`b_` y rampa de colores; un compilador Python determinista calcula coordenadas exactas sin *Z-fighting*, empaqueta UVs con densidad `1:1`, genera el `.bbmodel` y lo renderiza con `thumb_renderer.py` para inspección visual automática y humana).
2. **Sprites Minecraft ≠ Difusión Difusa Reescalada:** Para `16×16` (llaves, iconos, monedas, gemas) el motor primario es **matriz de píxeles con paleta hue-shifted cerrada** (calidad pixel-art garantizada, coste mínimo de tokens, cero *mixels*). Para `32×32`/`64×64` complejos o conceptos iniciales se admite un conector opcional pixel-native (**Retro Diffusion** o **PixelLab** / **Nano Banana**) siempre rematado por un paso determinista Pillow que cuantiza a la paleta ThunderMC, limpia alfa parcial (`alpha ∈ {0, 255}`) y elimina `#000000`.
3. **Encadenamiento Cross-Creator (Pipeline Compuesto):** Un encargo grande (ej. *"Crea una Espada Mítica del Trueno completa"*) puede ejecutar una **Macro-Cadena** donde el Creador de Items define stats/tier → el de Lores escribe el lore canónico → el de Sprites/3D genera icono + modelo → el de Menús lo inserta en tienda/forja, compartiendo un único `brief_id`.

---

## 3. Cadena de Producción Óptima en 6 Etapas (Multi-Stage Pipeline)

Basada en los patrones probados de ingeniería agéntica (**Anthropic: Prompt Chaining + Routing + Parallelization + Evaluator-Optimizer**, **Sketch-to-Refinement**, **Model Cascading** y **Grounded Reflexion**).

```mermaid
stateDiagram-v2
    [*] --> E0_Brief: Encargo Sr Ramos
    E0_Brief --> E1_Sketches: Contexto cacheable ensamblado
    E1_Sketches --> Gate1_HITL: 3-4 sketches baratos listos
    Gate1_HITL --> E1_Sketches: Pedir mas opciones / cambiar rumbo
    Gate1_HITL --> E2_Build: Variante ganadora seleccionada
    E2_Build --> E3_Security: Artefacto completo generado
    E3_Security --> E2_Build: Fallo critico (Auto-fix max 2 loops)
    E3_Security --> E4_Visual: Linters + Red-Team OK
    E4_Visual --> E2_Build: Ajuste visual puntual (max 1 loop)
    E4_Visual --> E5_Optimize: Visual & UX validados
    E5_Optimize --> Gate2_HITL: Artefacto optimizado + Previews
    Gate2_HITL --> E2_Build: Correccion puntual del Sr Ramos
    Gate2_HITL --> Aprobado: Aprobar + Registrar Feedback Flywheel
    Aprobado --> [*]
```

### Especificación Etapa por Etapa (Entrada → Proceso → Salida)

| Etapa | Modelo / Motor (Model Cascading) | Qué Entra | Qué Pasa | Qué Sale | Regla de Ahorro / Seguridad |
|---|---|---|---|---|---|
| **0. Brief & Context Knapsack** | Determinista (Python, 0 tokens) | Petición + Creador elegido + ejemplos opcionales | Ensambla el prompt en orden estricto de caché: `[1. Skill Core vN] + [2. Reglas ADN del dominio] + [3. Top-3 Golden + 2 Anti-Ejemplos] + [4. Pedido dinámico]`. | Payload estructurado + hash de prefijo cacheable. | Nunca cargar reglas de otros dominios; tope de prefijo por Creador (`<= 3,500` tokens). |
| **1. Sketch Divergente** | **Modelo Ligero** (`Gemini Flash-Lite` / `Claude Haiku` / `GPT-4o-mini`) | Payload Etapa 0 | Genera **3 a 4 propuestas conceptuales distintas** (distintas siluetas, mecánicas o arquitecturas) en JSON estructurado compacto. | Tarjetas comparativas de 3–4 sketches + mini-previews rápidos. | Consume ~5–10% del coste total. **Gate HITL #1:** El Sr Ramos elige (o fusiona) antes de gastar tokens caros. |
| **2. Desarrollo Profesional** | **Modelo Frontier** (`Claude Sonnet/Opus` / `Gemini Pro`) | Sketch ganador + notas de fusión + especificación técnica | Produce el entregable completo (código Java, YAML completo, DSL 3D, matriz/sprite, lore final) usando **Structured Outputs**. | Artefacto completo v1 en `data/storage/lab/<slug>/`. | Se ejecuta solo sobre la dirección ya validada. |
| **3. Bugs, Seguridad & Red Teaming** | **Capa A:** Validadores Python/`javac` (0 tokens)<br>**Capa B:** Critic LLM separado (persona adversarial) | Artefacto v1 + checklist Red Teaming ThunderMC | Ejecuta linters/compilador primero. Si fallan o el Red-Team Critic detecta exploits (dupes, SQL main-thread, power creep, sintaxis legacy), devuelve un **reporte estructurado de defectos** a Etapa 2. | Artefacto verificado + Informe `RED_TEAM_REPORT.json` (Severidad P0/P1/P2). | **Tope duro: máx. 2 auto-correcciones** (*Grounded Reflexion*). Si tras 2 intentos persiste P0, escala al Sr Ramos en vez de quemar tokens. |
| **4. Pulido Visual & UX** | Renderizadores locales (`thumb_renderer.py`, `gui_texture_gen.py`, `gui_preview.js`) + **Vision Judge** (multimodal económico) | Artefacto verificado + paleta oficial `#FEEB00` | Renderiza el resultado real como lo verá el jugador. El Vision Judge evalúa silueta, contraste, legibilidad en móvil (Bedrock) y ausencia de desbordamiento. | Previews HD + Score Visual (0–10) + parche estético si `<8/10`. | Máximo 1 pase de ajuste visual. |
| **5. Optimización & Empaquetado** | Determinista (Python, 0 tokens) + revisión ligera | Artefacto pulido | Ejecuta `bbmodel_engine.py`, compresión PNG lossless, verificación de peso de Resource Pack, generación automática de fallback Bedrock/Floodgate y limpieza de boilerplate. | Paquete deploy-ready (`.zip` / `.jar` / `.yml`) + métricas finales (KB, huesos, MSPT risk, tokens). | **Bloqueo duro:** jamás sube a Survival (`575c7473`); solo ofrece empaquetar o enviar a Pruebas (`274758bd`). |
| **6. Validación HITL & Flywheel** | Sr Ramos (UI ThunderHub) | Paquete final + comparativa + reporte de gates | El Sr Ramos califica (1–5 SOMA), selecciona tags de feedback o edita directamente (guardando el diff). | Artefacto archivado + señal estructurada enviada al Feedback Flywheel. | Cada sesión entrena al Creador correspondiente. |

### Carriles Adaptativos (Anti-Sobreingeniería)
Siguiendo `maestro-prompts`, el workflow **NO** obliga a pasar pasos innecesarios:
- **Carril Express** (Lores sueltos, micro-ajustes de Menú): `E0 → E1 (3 sketches) → E2 → E3 (Linter) → E6`.
- **Carril Estándar** (Items, Sprites, Menús con Textura, Modelos 3D): `E0 → E1 → E2 → E3 → E4 (Render + Vision) → E5 → E6`.
- **Carril Industrial** (Plugins Java, Sistemas Multi-Módulo, Bosses completos): Todas las etapas + compilación `javac` + Red Teaming completo + prueba en Sandbox (`274758bd`).

---

## 4. El Feedback Flywheel: Cómo tu Feedback Mejora las Skills sin Degradarlas

Un error habitual en sistemas "auto-aprendibles" es anexar cada comentario del usuario al final del `SKILL.md`. Tras 30 usos el prompt se vuelve enorme, lento, caro y lleno de contradicciones (*prompt rot*).

La arquitectura correcta combina **DSPy/GEPA (evolución reflexiva con selección Pareto)**, **TextGrad (crítica textual estructurada)** y el ciclo de mejora continua de **`maestro-prompts` (Fase 11)**:

```mermaid
flowchart LR
    FB["Feedback del Sr Ramos\n(Veredicto + Tags + Comentario + Diff)"] --> Triage{"Clasificador\nde Causa Raiz"}
    Triage -- "Ejemplo sobresaliente" --> GoldBank[("Golden Few-Shot Bank\n(Top ejemplos por Creador)")]
    Triage -- "Error tipico a evitar" --> AntiBank[("Anti-Examples Bank\n(Nunca hacer esto)")]
    Triage -- "Patron repetido >=2x\no Regla Explicita" --> Compiler["Skill Compiler\n(Propone vN+1 comprimida)"]
    GoldBank & AntiBank --> Eval["Eval Suite de Regresion\n(Shadow Test: vN vs vN+1)"]
    Compiler --> Eval
    Eval --> DiffUI["Pantalla Comparativa para Sr Ramos\n(Score vN vs vN+1 · Delta Tokens · Diff)"]
    DiffUI -- "Aprobar 1-clic" --> Prod["Promover vN+1 a Activa"]
    DiffUI -- "Rechazar" --> Revert["Mantener vN (Rollback seguro)"]
```

### Reglas Operativas del Motor de Auto-Mejora
1. **Triple Memoria Separada por Creador (nunca mezclada en un bloque caótico):**
   - **Genoma de Reglas (`skill_core_md`):** Instrucciones compactas versionadas (`v1.0`, `v1.1`...). Tope duro: **`<= 2,500` tokens** por Creador. Cuando una mutación añade una regla, el Compilador busca fusionar o podar reglas redundantes.
   - **Banco Golden (`golden_examples`):** Ejemplos reales aprobados por el Sr Ramos con nota `>= 4/5`. En ejecución solo se inyectan los **Top 3 más similares** al encargo actual (por tags/modalidad/embedding ligero), manteniendo el consumo constante aunque tengas 500 ejemplos guardados.
   - **Banco de Anti-Ejemplos (`anti_examples`):** Los 2 fallos más cercanos con su explicación ("Mal: X → Bien: Y"). Enseñar *qué no hacer* reduce errores repetitivos mucho más rápido que añadir párrafos abstractos.
2. **Evaluación SOMA + Judge Calibrado (estilo GEPA):**
   - Cada artefacto se mide en 4 ejes ordinales `1–5`: **Técnica/Sin Bugs**, **Fidelidad Visual/Estilo Thunder**, **Originalidad/Utilidad** y **Optimización/Seguridad**.
   - Cuando el LLM-as-a-Judge discrepa de la nota que dio el Sr Ramos, esa discrepancia también calibra la rúbrica del Judge (evita jueces desconectados de tu gusto real).
3. **Promoción Segura (Zero-Regression Gate):**
   - Ninguna skill se sobreescribe en silencio. El Compilador corre una batería automática de 5–10 casos históricos contra `vN` y `v(N+1)` y presenta el veredicto: *"v1.4 sube de 7.9 a 8.8 en los 8 casos de prueba, -9% tokens, 0 regresiones. ¿Promover?"*.
   - **Rollback en 1 clic** a cualquier versión previa.

---

## 5. Controlador de Progreso y Tablero de Maestría

El Sr Ramos necesita visibilidad total en dos planos dentro de ThunderHub:

### Plano A — Controlador de Producción en Tiempo Real (Pipeline Controller)
Visible durante cada ejecución individual o encargo compuesto:
- **Stepper interactivo de 6 etapas** con estado (`pendiente` · `ejecutando` · `en_espera_hitl` · `auto_corrigiendo` · `ok` · `fallo`).
- **Telemetría por etapa:** modelo usado, tiempo (s), tokens (`input` / `cached_hit %` / `output`), coste exacto en USD y número de reintentos.
- **Control quirúrgico:** botones para **Pausar**, **Re-ejecutar solo Etapa 4 (Visual)** sin volver a pagar Etapa 2, **Inspeccionar el prompt exacto enviado**, o **Ver el diff** entre lo que produjo Etapa 2 y lo que corrigió Etapa 3 (Red-Team).

### Plano B — Tablero de Maestría de los 6 Creadores (Mastery Dashboard)
Una vista ejecutiva que responde: *"¿Qué tan experto se ha vuelto cada Creador?"*:
- **Nivel de Maestría (Nivel 1 a 5 / 0–100%)** calculado con datos reales (nunca inventados):
  - `First-Pass Approval Rate` (% de diseños aprobados sin reescritura mayor).
  - Media SOMA de los últimos 20 artefactos.
  - Tamaño del Golden Dataset (`N` aprobados / `M` anti-ejemplos) y tasa de acuerdo Judge vs Sr Ramos.
- **Gráfica de curva de aprendizaje por versión** (`v1.0 → v1.5`).
- **Panel de Economía de Tokens:** gasto semanal por Creador, porcentaje de ahorro por Prompt Caching + Batch API, y coste medio por artefacto aprobado.
- **Radar de Debilidades Activas:** top 3 etiquetas de rechazo más frecuentes del último mes (ej. en Sprites: `silueta_poco_legible (6x)` → botón directo *"Lanzar Lote de Entrenamiento focalizado en siluetas"*).

---

## 6. Botón / Skill "Creación en Masa" (Batch Forge) — Optimización Extrema de Tokens

Diseñado para el flujo de entrenamiento rápido: **das 1–3 ejemplos + un tema → la máquina fabrica 15 a 60 diseños baratos → validas en 3 minutos → el Creador sube de nivel**.

### Las 5 Palancas de Ahorro de Tokens (Ahorro Combinado Estimado: 75%–92%)

| # | Técnica | Cómo Funciona en ThunderHub | Ahorro |
|---|---|---|---|
| **1** | **Prompt Caching Estricto (Prefix Isolation)** | `[Skill Core] + [Reglas ADN del Creador] + [Ejemplos Semilla del Sr Ramos]` se fijan al inicio con `cache_control` (Anthropic) o Context Caching (Gemini). Cero fechas, UUIDs ni contadores en el prefijo. Solo las últimas 50 líneas varían por diseño. | Hasta **-90%** en tokens de entrada repetidos |
| **2** | **Batch API Asíncrona (Modo Masivo)** | Usa **Gemini Batch API** o **Anthropic Message Batches API** para lotes de 20–100 diseños (procesamiento asíncrono, normalmente `<15–60 min`). Se apila con Prompt Caching. | **-50%** plano en input y output |
| **3** | **Compact DSL + Expansión Determinista** | En Creación en Masa el LLM **NO escribe YAML largo ni Java boilerplate**. Devuelve un JSON compacto (Structured Output) de ~150–300 tokens por diseño (empaquetando 4–8 diseños por llamada). Python en ThunderHub expande determinísticamente ese JSON a YAML completo, textura PNG y preview visual. | **-60% a -75%** en tokens de salida |
| **4** | **Model Cascading por Objetivo** | Los lotes de exploración/entrenamiento corren con modelos económicos (`Flash-Lite` / `Haiku` / `GPT-4o-mini`). Solo los diseños que el Sr Ramos marque como "Promover a Producción" pasan a Etapa 2–5 con modelo Frontier. | **-80%** frente a generar todo en Frontier |
| **5** | **Matriz de Diversidad Ortogonal (Cero Clones)** | Antes de llamar a la API, Python cruza ejes paramétricos (ej. `Temática × Rareza × Silueta × Mecánica`) y asigna una semilla única a cada slot del lote para que no pague tokens por 20 diseños repetidos. | Evita **~40%** de desperdicio por duplicación |

### Dos Modos en el Botón "Creación en Masa"
1. **⚡ Lote Rápido (5–15 diseños · ~30–60 seg):** Síncrono con **Prompt Caching + Modelo Ligero + Compact DSL**. Ideal para brainstorming en vivo con el Sr Ramos.
2. **🏭 Fábrica Masiva / Training Run (20–100 diseños · asíncrono):** Usa **Batch API (-50%) + Prompt Caching + Compact DSL**. Corre en segundo plano, muestra progreso en el Controlador y notifica al terminar.

### Sala de Triaje Rápido HITL ("Entrenamiento en 3 Minutos")
Cuando el lote termina, ThunderHub abre una cuadrícula visual adaptada al Creador (miniaturas 3D, sprites `×12` en slot, mini-menús interactivos, tarjetas de lore/item con stats EHP/TTK):
- **`[A]` Oro (Aprobar para Entrenamiento):** Guarda en `golden_examples` (+1 voto positivo).
- **`[E]` Promover a Producción:** Toma ese diseño ganador y lo lanza directo a Etapa 2 (Desarrollo Pro → Seguridad → Visual → Optimización).
- **`[D]` Descartar + Tag en 1 clic:** (`estilo_no_thunder`, `muy_cargado`, `roto_balance`, `poco_original`, `error_tecnico`) + nota opcional de voz/texto.
- **Botón final `"Compilar Aprendizaje del Lote"`:** Al terminar de revisar el lote, el **Skill Compiler** lee todos los `[A]` vs `[D]` + tags y genera automáticamente la propuesta `v(N+1)` de la Skill lista para evaluar y aprobar.

---

## 7. Stack Recomendado y Herramientas Óptimas (2025–2026)

Evaluado específicamente para encajar en el stack actual de ThunderHub (**Python + Starlette + SQLite WAL**, despliegue Docker/Vultam sin sobrecarga pesada):

| Capa | Herramienta Recomendada | Alternativa | Por qué Encaja en ThunderHub |
|---|---|---|---|
| **Gateway Multi-Modelo & Routing** | **SDKs nativos (`google-genai`, `anthropic`, `openai`)** o **`LiteLLM` (wrapper ligero)** | OpenRouter | Control directo sobre `cache_control`, `Batch API`, `response_schema` y trazabilidad exacta de tokens cacheados. |
| **Structured Outputs & Contratos** | **Pydantic v2** (validación estricta de esquemas JSON por Creador) | `Instructor` | Garantiza 100% parseo limpio entre etapas y en el Compact DSL de Creación en Masa. |
| **Motor de Evolución de Skills** | **Skill Compiler propio en Python** inspirado en **GEPA / `maestro-prompts`** (Fase 11 + Eval Regresión) | `DSPy (dspy.GEPA / MIPROv2)` como job offline | Cero dependencias pesadas en el servidor web; guarda versiones en SQLite + archivos `SKILL.md` legibles y editables por Sr Ramos. |
| **Evaluación y Regresión** | **Runner de Eval Suite integrado en ThunderHub** (YAML/JSON de casos Golden + SOMA Judge) | `Promptfoo` (CLI local en CI) | Se integra directo con el Tablero de Maestría y el botón de Promoción `vN → vN+1`. |
| **Observabilidad de Costes** | **SQLite nativo (`creator_runs`, `creator_run_stages`)** | `Langfuse` (self-hosted si escala el equipo) | Cero RAM extra en Vultam/Docker; latencia cero para el Controlador de Progreso. |
| **Sprites Pixel-Art (Opcional HD)** | **Motor Matriz Pillow local** (`16×16` / GUIs `256×256`) + conector opcional **Retro Diffusion / PixelLab** (`32×32`+) | Nano Banana + post-quantizer Pillow | Preserva rejilla pixel-perfect y paleta ThunderMC sin *mixels*. |
| **Modelos 3D Minecraft** | **DSL Procedural `.bbmodel` (LLM → Python Math Builder)** + `bbmodel_engine.py` + `thumb_renderer.py` | Plugin/MCP Blockbench para retoque final manual | Único enfoque fiable para cubos Minecraft, huesos `h_`/`b_` y UVs `1:1`. |

### Combinación Sugerida de Modelos (Model Cascading)
- **Etapa 1 (Sketches) & Creación en Masa (Lotes):** `Gemini 2.5 Flash-Lite` / `Gemini 2.5 Flash` o `Claude Haiku` (coste mínimo + altísima velocidad + Context Caching + Batch API 50% off).
- **Etapa 2 (Desarrollo Pro — Plugins Java, Menús complejos, DSL 3D):** `Claude Sonnet` o `Gemini Pro` (alta precisión en código, seguimiento estricto de specs y Structured Outputs).
- **Etapa 3 (Red-Team Critic) & Etapa 4 (Vision Judge):** Modelo **distinto** al generador de Etapa 2 (o misma familia con system prompt estrictamente adversarial + evidencia de validadores deterministas) para eliminar el sesgo de auto-complacencia.

---

## 8. Esquema de Datos e Integración Directa en `ThunderHub`

### Nuevas Tablas en `app/db.py` (SQLite WAL)

```mermaid
erDiagram
    CREATOR_SKILLS ||--o{ CREATOR_SKILL_VERSIONS : "tiene versiones"
    CREATOR_SKILLS ||--o{ CREATOR_EXAMPLES : "almacena golden/anti"
    CREATOR_SKILLS ||--o{ CREATOR_RUNS : "ejecuta"
    CREATOR_RUNS ||--o{ CREATOR_RUN_STAGES : "registra etapas"
    CREATOR_RUNS ||--o{ CREATOR_ARTIFACTS : "produce"
    CREATOR_BATCH_JOBS ||--o{ CREATOR_ARTIFACTS : "genera lote"
    CREATOR_ARTIFACTS ||--o{ CREATOR_FEEDBACK : "recibe triaje/feedback"
    CREATOR_SKILL_VERSIONS ||--o{ CREATOR_RUNS : "usada en"
```

1. `creator_skills(slug PK, name, active_version_id, mastery_score, first_pass_rate, total_runs, token_budget_daily, updated_at)` — Los 6 registros fijos (`models_3d`, `sprites`, `menus`, `items`, `lores`, `plugins`).
2. `creator_skill_versions(id PK, creator_slug FK, version_tag, status ['draft'|'eval'|'active'|'archived'], system_prompt_md, rubric_json, token_count, eval_score, diff_summary, created_by, created_at)` — Historial inmutable con rollback en 1 clic.
3. `creator_examples(id PK, creator_slug FK, kind ['golden'|'anti'], title, tags_json, input_brief, output_payload, reason_note, score, created_at)` — Banco Few-Shot y Anti-Ejemplos.
4. `creator_runs(id PK, creator_slug FK, skill_version_id FK, lane ['express'|'standard'|'industrial'], status, current_stage, brief_json, selected_sketch_idx, total_input_tokens, total_cached_tokens, total_output_tokens, est_cost_usd, lab_project_slug, created_by, created_at, updated_at)` — Estado para el Controlador de Progreso.
5. `creator_run_stages(id PK, run_id FK, stage_num, stage_name, model_used, status, attempt_num, input_tokens, cached_tokens, output_tokens, latency_ms, validator_report_json, output_json, created_at)` — Telemetría quirúrgica y re-ejecución parcial.
6. `creator_batch_jobs(id PK, creator_slug FK, skill_version_id FK, mode ['fast_sync'|'mass_async'], provider_batch_id, seed_examples_json, diversity_matrix_json, target_count, completed_count, status, est_cost_usd, saved_pct, created_by, created_at)` — Control de Creación en Masa.
7. `creator_artifacts(id PK, run_id FK NULL, batch_job_id FK NULL, creator_slug FK, variant_label, compact_dsl_json, rendered_files_json, auto_checks_json, triage_state ['pending'|'golden'|'promoted'|'rejected'], created_at)`.
8. `creator_feedback(id PK, artifact_id FK, creator_slug FK, skill_version_id FK, verdict, soma_json, reason_tags_json, comment, human_diff_text, consumed_by_version_id NULL, created_by, created_at)`.

### Nuevos Módulos en `creator/lab/ThunderHub/`
```text
creator/lab/ThunderHub/
├── app/
│   ├── llm_router.py           # Cliente multi-proveedor + Prefix Caching + Batch API + Circuit Breaker de costes
│   ├── creator_registry.py     # Definicion de los 6 Creadores, sus schemas Pydantic y sus reglas ADN asignadas
│   ├── creator_pipeline.py     # Maquina de estados 6 etapas + Model Cascading + Grounded Reflexion (max 2 retries)
│   ├── creator_validators.py   # Validadores 0-token (PyYAML, EHP/TTK, calidades, sprites, bbmodel_engine, javac)
│   ├── batch_forge.py          # Matriz de diversidad + Compact DSL + empaquetado Batch/Cache
│   ├── feedback_compiler.py    # Clasificador causa raiz + Evolucion vN -> vN+1 + Eval Suite Regresion
│   └── routes_creator.py       # API REST + SSE (Server-Sent Events) en vivo para el Controlador de Progreso
└── static/js/views/
    ├── creator.js              # Hub de los 6 Creadores + Stepper en vivo + Gate HITL #1/#2
    ├── creator_triage.js       # Sala de Triaje Rapido (atajos A/D/E) para lotes en masa
    └── creator_mastery.js      # Tablero de Maestria, curvas de acierto, Diff de Skills y Rollback
```

---

## 9. Red Teaming Obligatorio (Riesgos Fatales y Mitigaciones)

| # | Riesgo Fatal | Cómo Fallaría en Producción | Mitigación Obligatoria en el Diseño |
|---|---|---|---|
| **R1** | **Prompt Rot y Regresiones Silenciosas** | Añadir reglas sin poda hace que arreglar un detalle de menús rompa 4 reglas previas y duplique el gasto de tokens. | Límite duro de `2,500` tokens por Skill Core + Eval Suite de regresión obligatoria (`vN` vs `vN+1`) antes de promover + Rollback en 1 clic. |
| **R2** | **Trampa de Coherencia (Auto-Evaluación Ciega)** | El mismo modelo que cometió el bug revisa su propio código y dice "todo perfecto". | Validación determinista de 0 tokens **primero** (`javac`, PyYAML, EHP/TTK, Pillow, `bbmodel_engine`) + Critic separado calibrado con votos del Sr Ramos. |
| **R3** | **Quema Descontrolada de Tokens / Bucles Infinitos** | Un fallo en Etapa 3 dispara 20 reintentos o un lote masivo mal configurado quema el presupuesto mensual en 10 minutos. | Tope duro `MAX_RETRIES = 2` en Etapa 3 y `1` en Etapa 4; **Circuit-Breaker diario/por-lote** en `llm_router.py` con estimación previa obligatoria antes de pulsar "Lanzar Lote". |
| **R4** | **Invalidación Accidental de Prompt Cache** | Inyectar fecha/hora o contador al principio del prompt destruye el ahorro del 90%. | Tests automáticos de prefijo en `llm_router.py`: el bloque estático se hashea (`SHA-256`) y se valida identidad byte a byte antes de enviar lotes. |
| **R5** | **Alucinaciones 3D/Pixel Art No-Minecraft** | Generación de mallas no-cúbicas, *mixels*, negro `#000000` o `frametime` flotante que rompen 1.21.11 / Bedrock. | Enfoque DSL Procedural → Python Compiler + `thumb_renderer.py` + validadores de rejilla/paleta/pack `<15 MB` bloqueantes antes del deploy. |
| **R6** | **OOM en Contenedor Vultam/Docker y Seguridad Prod** | 30 renders 3D o compilaciones `javac` simultáneas tumban un contenedor de 1–2 GB RAM; o un código generado escribe en Survival. | Cola asíncrona con `asyncio.Semaphore(2)`, limpieza estricta en `data/tmp/`, aislamiento absoluto (Survival `575c7473` bloqueado en solo-lectura). |

---

## 10. Plan de Implementación Escalonado (Sin Sobrediseño)

1. **Fase 1 — Infraestructura del Creador + 2 Creadores Piloto (Menús + Items/Lores):**
   - Tablas SQLite + `llm_router.py` (con Prompt Caching y contador real de costes) + máquina de estados de 6 etapas + Controlador de Progreso SSE en vivo + Migración de `thunder_architect.py`.
   - Validación real del ciclo completo con los Creadores más rápidos de verificar visualmente (`Menús` y `Items/Lores`).
2. **Fase 2 — Botón Creación en Masa + Sala de Triaje + Skill Compiler (Auto-Mejora):**
   - `batch_forge.py` (Modo Rápido + Batch API), `creator_triage.js` (atajos `A`/`D`/`E`), `feedback_compiler.py` (Diff `vN` → `vN+1` + Eval Suite + Rollback) y Tablero de Maestría.
3. **Fase 3 — Creadores Avanzados (Sprites, Modelos 3D Procedurales y Plugins Java):**
   - DSL procedural `.bbmodel` conectado a `bbmodel_engine.py` + `thumb_renderer.py` + Vision Judge.
   - Motor de Sprites híbrido (matriz pixel-art local + conector opcional pixel-native).
   - Runner de compilación `javac` + linter de seguridad para el Creador de Plugins + Macro-Cadenas Cross-Creator.

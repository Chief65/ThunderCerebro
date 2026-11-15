# CrateEffects (Addon Desacoplado de Efectos & Apertura Shulker para ExcellentCrates)

**Módulo**: Addons & Cosméticos ThunderMC  
**Target**: Paper 1.21.11 / Geyser & Floodgate (Java Native First)  
**Dependencias**: `ExcellentCrates-6.6.1`, `nightcore-2.14.0`, Paper API 1.21.1, JOML 1.10.8  
**Repositorio / Ubicación**: `creator/lab/CrateEffects/` -> `creator/output/plugins/CrateEffects-1.0.0.jar`

---

## 1. Propósito y Filosofía de Aislamiento
Plugin desacoplado creado para tres propósitos complementarios:
1. **Motor Celebratorio Post-Recompensa**: Fuegos artificiales suaves, sonido envolvente y confeti seguro sin daño de impacto.
2. **Motor de Apertura Shulker Box (CS:GO Roll)**: Animación custom in-world registrada como `OpeningProvider` (`Id: shulker_box`) en ExcellentCrates usando **Display Entities** (`BlockDisplay`, `ItemDisplay`, `TextDisplay`).
3. **Motor de Apertura Calabaza de Halloween (CS:GO Roll)**: Animación temática (`Id: halloween`) con calabaza luminosa (`JACK_O_LANTERN`), dispersión de murciélagos voladores falsos, audio tétrico combinado y objetos emergiendo del interior de la calabaza hacia la tira CS:GO superior.

---

## 2. Animación Halloween Pumpkin CS:GO (`halloween`) & Efectos de Ambiente

```mermaid
sequenceDiagram
    autonumber
    actor Player as Jugador
    participant EC as ExcellentCrates
    participant AEM as AmbientEffectManager
    participant HO as HalloweenOpening
    participant DE as Displays & Bats (World)

    Note over AEM,DE: En Reposo (Idle): Niebla Cozy Smoke a ras de suelo + Llamas Soul Fire en ojos/boca + Witch Orbit
    Note over AEM,DE: Evento Tétrico Periódico (~13s): Bloque oculta temporalmente -> BlockDisplay tiembla oscilatorio en X/Z (18t) + Sonidos Tenebrosos (Warden Heartbeat, Ghast, Witch, Wither) + Murciélago espectral
    Player->>EC: Abre Crate Halloween
    EC->>HO: createOpening() & start()
    HO->>AEM: registerActiveOpening() -> Pausa efectos de reposo en la ubicación
    HO->>DE: Spawnea Calabaza Luminosa (JACK_O_LANTERN BlockDisplay) a Yaw 90, Pitch 0 (Facing WEST)
    HO->>DE: Spawnea 5 Murciélagos reales con dispersión e impulso vertical
    HO->>Player: Audio Tétrico: Ghast, Wither, Warden, Cave Ambient & Bat Takeoff
    HO->>DE: Niebla espesa (Soul Fire, Cozy Smoke, Squid Ink)
    HO->>DE: 3 Ítems CS:GO emergen del interior de la calabaza hacia Y+1.45m
    loop CS:GO Roll (23 giros con desaceleración)
        HO->>DE: Cicla ítems aleatorios con sonido BLOCK_BONE_BLOCK_BREAK + UI_BUTTON_CLICK
    end
    HO->>DE: Aterriza en Premio Ganador (ItemDisplay pop 1.20x + Glow de rareza)
    HO->>DE: Rayo cósmico triunfal + Fuegos artificiales Halloween (Naranja, Morado, Verde, Negro)
    HO->>Player: Sonidos: UI_TOAST_CHALLENGE_COMPLETE + ENTITY_PLAYER_LEVELUP
    Note over HO,DE: Despawn de murciélagos con humo oscuro y limpieza de displays
    HO->>AEM: unregisterActiveOpening() -> Reactiva efectos de ambiente
    HO-->>EC: onStop() -> Entrega recompensa final al jugador
```

### 2.1 Especificaciones de Ambiente (`AmbientEffectManager`)
- **Orientación Fija**: La calabaza física se sincroniza a `BlockFace.WEST` (yaw 90.0, pitch 0.0) de forma automática.
- **Partículas Pasivas (cada 4 ticks)**:
  - Fuego normal (`FLAME`) sutil proyectado desde los ojos y boca tallados hacia el frente oeste (sin partículas azules ni moradas).
  - Niebla de ultratumba a ras de suelo (`CAMPFIRE_COSY_SMOKE` en $Y+0.005$, naciendo directamente en la juntura del suelo).
- **Temblores Periódicos (cada ~13s)**:
  - **Vibración Física Sin Glow**: Mediante `BlockDisplay` temporal sin resplandor (`glowing: false`), oscila en alta frecuencia $X, Z$ ($\sin(\text{tick} \times 3.8) \times 0.035$) durante 18 ticks mientras oculta el bloque real, acompañado de chispas de llama normal y humo en la base.
  - **Sonidos Tenebrosos Aleatorios**: Combina latidos profundos del Warden (`ENTITY_WARDEN_HEARTBEAT`), lamentos de Ghast (`ENTITY_GHAST_WARN`), maldición de Elder Guardian (`ENTITY_ELDER_GUARDIAN_CURSE`), risas de bruja (`ENTITY_WITCH_AMBIENT`) y crujidos.
  - **Aparición de Murciélago**: Un murciélago espectral emerge de la calabaza, vuela erráticamente durante 36 ticks y se desvanece con humo y llamas normales.
  - **Auto-pausa**: Se desactiva automáticamente mientras un jugador ejecuta la animación de apertura en ese bloque.

### 2.2 Secuencia de Apertura Rediseñada (`HalloweenOpening`)
1. **Transformación a Jack o' Lantern**: Spawnea un `BlockDisplay` con material `JACK_O_LANTERN` mirando fijamente a `(yaw 90, pitch 0)` (`BlockFace.WEST`) sin glow.
2. **3 Pulsos de Vibración Pre-Apertura con Expansión**:
   - **Pulso 1** (ticks 0-9): Crujido de calabaza y puerta vieja con temblor leve ($s=1.0 \to 1.045$). Pausa con latido de Warden.
   - **Pulso 2** (ticks 15-24): Crujido de hueso y gemido sordo de Ghast con temblor medio ($s=1.045 \to 1.105$). Pausa con latido sordo.
   - **Pulso 3** (ticks 30-39): Temblor violento ($s=1.105 \to 1.150$) con fuego emergiendo de los ojos.
3. **Erupción Central**:
   - La calabaza se fija en tamaño agrandado ($1.15\times$).
   - Estallan 5 murciélagos voladores con velocidad ascendente.
   - Erupción de 40 partículas de `FLAME` y lava brotando del centro hacia arriba.
   - Nube de humo denso a ras de suelo.
   - Sonidos de chillido de murciélago, gemido de Ghast y disparo de Blaze.
4. **Ascenso del Carrusel CS:GO**:
   - Tras el clímax de la erupción, los 3 ítems brotan desde el interior de la calabaza ($Y+0.35$) elevándose hacia $Y+1.45$.
   - Inicio inmediato del giro CS:GO y proclamación del ganador con rayo y fuegos artificiales temáticos.

---

## 2. Animación Shulker Box CS:GO Roll (`shulker_box`)

```mermaid
sequenceDiagram
    autonumber
    actor Player as Jugador
    participant EC as ExcellentCrates
    participant SO as ShulkerOpening
    participant DE as Display Entities (World)

    Player->>EC: Abre Crate (Bloque / Llave)
    EC->>SO: createOpening() & start()
    SO->>DE: Spawnea Base Inferior + Tapa Superior cerrada
    SO->>DE: Interpolación Tapa: se eleva 1.05m (Sound: BLOCK_SHULKER_BOX_OPEN)
    loop CS:GO Roll (24 giros con desaceleración)
        SO->>DE: Cicla ítems aleatorios en ItemDisplay + TextDisplay
        SO->>Player: Sound: UI_BUTTON_CLICK con pitch creciente (1.0 -> 1.5)
    end
    SO->>DE: Aterriza en Premio Ganador (ItemDisplay pop 1.15x + Glow color de rareza)
    SO->>Player: Sound: BLOCK_AMETHYST_BLOCK_CHIME + BLOCK_NOTE_BLOCK_BELL
    SO->>DE: Dispara fuegos artificiales suaves y sutiles (CrateEffects)
    Note over SO,DE: Pausa de exhibición (35 ticks ~ 1.75s)
    SO->>DE: Interpolación Tapa: desciende cerrando el Shulker (Sound: BLOCK_SHULKER_BOX_CLOSE)
    SO->>DE: Despawn de Display Entities
    SO-->>EC: onStop() -> Entrega recompensa final al jugador
```

### Componentes Display:
- **Base Inferior (`BlockDisplay`)**: Shulker Box sincronizada con el **Crate Item** configurado en ExcellentCrates (`ItemProvider`, ej. `minecraft:red_shulker_box`), con dimensiones $1.0 \times 0.5 \times 1.0$ ancladas al grid exacto.
- **Tapa Superior (`BlockDisplay`)**: Shulker Box con interpolación fluida a 60 FPS cliente. Al abrir se traslada de $y=0.50$ a $y=1.60$ (la parte superior alcanza $y=2.10$), y al terminar regresa a $y=0.50$ sellando la caja.
- **Tira de Ruleta CS:GO de 3 Ítems**:
  - **Ítem Central (`rewardDisplay`)**: Ubicado en el hueco interior flotante ($y=1.05$), escala $0.85$, con `Billboard.CENTER`. Durante la ruleta se muestra limpio sin glow. Al detenerse y aterrizar en el ganador final, escala a $1.18$ y se activa su glow (`setGlowing(true)` con `setGlowColorOverride`) con el color de su rareza para la celebración.
  - **Ítem Izquierdo (`leftDisplay`)**: Objeto que acaba de pasar, desplazado lateralmente $-0.55\,\text{m}$ y $+0.12\,\text{m}$ hacia el fondo, con tamaño sutilmente reducido (escala $0.38$) y luminosidad atenuada (`Brightness(4,4)`).
  - **Ítem Derecho (`rightDisplay`)**: Próximo objeto entrante, desplazado lateralmente $+0.55\,\text{m}$ y $+0.12\,\text{m}$ hacia el fondo, con tamaño sutilmente reducido (escala $0.38$) y luminosidad atenuada (`Brightness(4,4)`).
  - Al proclamar al ganador, los ítems laterales se contraen a escala $0.0$ en 6 ticks.
- **Fuegos Artificiales y Partículas Clímax**:
  - Un único cohete blanco puro (`Color.WHITE`, tipo `BALL`, sin estela ni parpadeo) con daño anulado.
  - Partículas reducidas a un estallido sutil de 6 chispas blancas (`Particle.FIREWORK`), eliminando la saturación visual previa.
- **Textos Flotantes Elevados (con holgura por encima de la tapa superior a $y=2.10$)**:
  - **Línea 1 (`nameDisplay`)**: A $y=2.75$, título ampliado a escala $1.30$, **sin background** (`ARGB 0,0,0,0`), con los colores y degradados nativos del ítem.
  - **Línea 2 (`subtitleDisplay`)**: A $y=2.38$, muestra únicamente la probabilidad calculada (`&7Probabilidad: &e[Prob]%`), a escala $0.85$ y con **background negro traslúcido** (`ARGB 140, 20, 20, 25`).
- **Celebración Única**: `RewardEffectListener` filtra las cajas con animación `shulker_box`, de modo que los fuegos artificiales se disparan una única vez en el clímax de la ruleta (`displayWinner`) y no se duplican al entregar el ítem.

---

## 3. Comandos de Administración y Etiquetas de Holograma (`CrateHologramManager`)
- `/crateeffects test [rareza]`: Prueba la fanfarria de fuegos artificiales sutiles en la posición del jugador.
- `/crateeffects testshulker [crate_id]`: Ejecuta la animación completa de Shulker Box CS:GO sin gastar llaves (ej: `/crateeffects testshulker mitica`).
- `/crateeffects reload`: Recarga caliente de `config.yml`.

### 3.1 Etiquetas Inline en `holograms.crates.<id>.lines`
- **`!preview`** (o `!preview!scale:1.25`): Genera un objeto flotante 3D (`ItemDisplay` con `ItemDisplayTransform.GROUND` y `Billboard.FIXED`) encima del título del holograma que rota 360° de forma continua en el eje Y y muestra el contenido real de la caja (`crate.getRewards()`) pasando uno tras otro estilo carrusel con transición suave de escala y traslación cada `preview_interval_ticks` (`32 ticks`).
- **`!brillo`** (o `!brillo:#RRGGBB`): Activa una animación de onda brillante (shimmer) letra a letra a 10 FPS sobre el nombre de la caja. Cada caja calcula dinámicamente su propio color de destello a partir del matiz HSL de cada letra (`EPICA` lavanda-cristal, `MITICA` rubí-coral, `LIMITED` nacarado multicolor arcoíris, `RARA` cian-hielo, `SUPER` menta-neón, `HALLOWEEN` oro-solar).
- **`!scale:X`**: Define la escala individual de esa línea (ej. `!scale:2`).
- **`!fondo`** (o `!fondo:90`): Activa el recuadro de fondo negro translúcido en esa línea.

---

## 4. Activación en Crates de ExcellentCrates
Para asignar esta animación a cualquier caja (ej. `plugins/ExcellentCrates/crates/mitica.yml`):
```yaml
Animation:
  Enabled: true
  Id: shulker_box
```

---

## 5. Arquitectura de Desvanecimiento de Bloque y Parseo de Textos

### 5.1 Desvanecimiento del Bloque Físico (*Client-Side Swap*)
- **Detección**: Identifica `source.getBlock()`, `player.getTargetBlockExact()` o el bloque más cercano configurado en `Block.Positions`.
- **Desvanecimiento Atómico**: Envía `player.sendBlockChange(loc, Material.AIR.createBlockData())` en tick 0, y refuerza en los ticks 1 y 2 (venciendo el paquete de confirmación post-interacción que envía Paper tras procesar el clic derecho).
- **Mantenimiento**: Durante `STATE_OPENING` y `STATE_SPINNING`, refuerza el bloque como `AIR` en los clientes cada 5 ticks.
- **Restauración Atómica**: Al cerrarse la tapa del Shulker en `onStop()`, envía `sendBlockChange` con el `originalBlockData` exacto (preservando rotación, estado y facing) y restaura el holograma original.

### 5.2 Deserialización de Nombres de Recompensa (Adventure 1.21)
- **Extracción de Contenido Real**: Si el `preview` de la recompensa es una cabeza o bloque genérico sin metadatos, inspecciona los ítems reales en `ItemReward.getItems()` para obtener el `ItemStack` auténtico.
- **Nativo Primero**: Si el ítem posee `displayName()` o `itemName()` nativo de Adventure Component, se utiliza directamente sin conversión a texto.
- **Normalización MiniMessage + Legacy**: Si proviene de string serializado por NightCore, convierte códigos `&`/`§` a tags estándar de MiniMessage y deserializa mediante `MiniMessage.miniMessage().deserialize()`.
- **Fallback Regex Hex**: En caso de tags no estándar, un convertidor por expresiones regulares transforma `<#RRGGBB>` en `§x§R§R§G§G§B§B` y elimina etiquetas residuales de cierre `</...>`, garantizando que jamás aparezcan códigos visibles en pantalla.


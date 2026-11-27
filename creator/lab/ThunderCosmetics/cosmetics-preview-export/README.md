# ThunderCosmetics — Exportación Estática para Previews Tebex

Paquete estático generado directamente desde el código fuente y configuraciones reales de **ThunderCosmetics v2.0.0** (`Minecraft 1.21.11`). No requiere base de datos, credenciales, API privada ni servidor en ejecución.

## Contenido del Paquete

```text
cosmetics-preview-export/
├── README.md                  # Esta documentación técnica
├── cosmetics-preview.json     # Inventario completo + parámetros de simulación + spans Adventure
├── assets/
│   ├── manifest.json          # Procedencia y versión de texturas (MC Java 1.21.11)
│   └── particles/             # Texturas PNG reales (generic_0..7, sculk_soul_0..10, trial_spawner_detection_0..4)
└── reference-code/            # Clases Java exactas responsables de la lógica en servidor
```

---

## 1. AURAS (Prioridad — Guía Exacta para Three.js)

### Archivos y métodos responsables
- `reference-code/AuraParticleManager.java` (`loadAuras()`, `tickAuras()`, `spawnSpiralColumns()`)
- `reference-code/AuraParticleModel.java`
- `reference-code/PlayerConnectionListener.java` (`onPreLogin()`, `onQuit()`)

### Fórmulas de posicionamiento y evolución temporal
El task `auraTask` se ejecuta **cada 1 tick (`0.05 s`, 20 TPS)** incrementando `tickStep++`:

1. **Condición de activación (estado del jugador)**:
   - Se omite si `GameMode == SPECTATOR`, `isInvisible()`, `isGliding()` (elytras) o `isRiptiding()` (tridente).
   - Se compara `prevLocation.distanceSquared(currentLocation) > 0.015` (≈ `0.1225` bloques en 1 tick).
   - **Solo spawnea estando quieto**. Al caminar, correr, saltar o volar por encima de ese umbral, deja de emitir nuevas partículas.

2. **Patrón `triple_spiral_columns` (3 columnas ascendentes en espiral)**:
   - Para `col ∈ {0, 1, 2}`:
     - `phase = ((tickStep + col * 8) % 24) / 24.0`  *(ciclo completo de `24 ticks = 1.2 s`)*
     - `angle = ((tickStep * angularSpeed) % (2π)) + col * (2π / 3)`
     - `x = player.x + cos(angle) * 0.62`
     - `z = player.z + sin(angle) * 0.62`
     - `y = player.y + yMin + phase * yHeight`
   - **Si `particle == DUST`** (10 auras base):
     - Emite **cada 1 tick** (`0.05 s`).
     - `angularSpeed = 0.10 rad/tick` (`2.0 rad/s`).
     - `yMin = 0.05`, `yHeight = 2.00` (sube desde `0.05` hasta `2.05` bloques).
     - `spawnParticle(Particle.DUST, loc, count=1, offsetX=0.01, offsetY=0.0, offsetZ=0.01, extra=0.0, new DustOptions(color, size), force=false)`.
   - **Si `particle != DUST`** (`calaveras` -> `SCULK_SOUL`, `hw_trial` -> `TRIAL_SPAWNER_DETECTION`):
     - Emite **cada 2 ticks** (`tickStep % 2 == 0`, es decir `0.10 s`).
     - `angularSpeed = 0.12 rad/tick` (`2.4 rad/s`).
     - `yMin = 0.08`, `yHeight = 1.95` (sube desde `0.08` hasta `2.03` bloques).
     - `spawnParticle(particle, loc, count=1, offsetX=0.0, offsetY=0.0, offsetZ=0.0, extra=0.0, data=null, force=false)`.

3. **Qué sigue al jugador vs. qué queda en el mundo**:
   - El punto de emisión (`player.x, player.y, player.z`) sigue al jugador en cada tick si estuviera quieto/casi quieto.
   - Una vez emitida, **la partícula queda en coordenadas del mundo** (no se desplaza con el jugador).

4. **Diferencias API vs. cliente Minecraft (clave para Three.js)**:
   - **DUST**: El cliente multiplica la textura `assets/particles/generic_0..7.png` por `dustOptions.colorHex`, aplica tamaño proporcional a `dustOptions.size` y desvanece/encoge la partícula durante su vida aleatoria (~`0.4–1.0 s` en cliente).
   - **SCULK_SOUL / TRIAL_SPAWNER_DETECTION**: El servidor envía `data=null`. El campo `color` de `auras.yml` **solo tiñe la poción del menú GUI**, nunca la partícula del mundo. El cliente reproduce la secuencia de sprites (`sculk_soul_0..10.png` / `trial_spawner_detection_0..4.png`) con su paleta original y ligera deriva/vida propia.
   - **Radio y altura en Three.js**: 1 bloque de Minecraft = `1.0` unidad; el avatar jugador estándar mide `1.8` bloques de alto (`y=0` en los pies).

---

## 2. Resumen del Resto de Cosméticos

### Trails (`12` entradas — `TrailManager.java`)
- Task cada **2 ticks (`0.10 s`)**. Emite solo si `distanceSquared > 0.015`, `isGliding()` o `isRiptiding()`.
- Siempre usa `Particle.DUST` con `extra = 0.0`.
- **En tierra**: `loc = player.pos + (0, 0.14, 0) - 0.28 * horizontalForward`, dispersión `(0.10, 0.04, 0.10)`, `count = isSprinting() ? 2 : 1`, tamaño = `baseSize`.
- **En vuelo (`gliding` / `riptiding`)**: `loc = player.pos + (0, 0.55, 0) - 0.45 * velocityDir`, dispersión `(0.16, 0.12, 0.16)`, `count = 2`, tamaño = `min(1.25, baseSize + 0.2)`.

### Glows (`19` entradas — `GlowManager.java`, `GlowPacketHook.java`)
- Aplica `player.setGlowing(true)` + color de `Scoreboard Team` (`tcg_<color>`). Si `PacketEvents` está activo, `GlowPacketHook` intercepta paquetes `TEAMS` de `TAB` para no romper prefijos.
- **Discrepancia importante**: `potion-color` en `glows.yml` solo tiñe la poción del menú. El contorno real del jugador en el mundo solo admite los **16 `NamedTextColor` vanilla** (ej. `orange` en YAML tiene `#FF7700`, pero `ColorUtil.parseNamedColor("orange")` lo mapea a `NamedTextColor.GOLD` `#FFAA00`; `black` tiene `#111111` en menú y `#000000` en mundo).
- **Animados**: `rainbow` cicla 7 colores (`red, gold, yellow, green, aqua, blue, light_purple`) cada `20 ticks (1.0 s)`; `flashing` alterna `setGlowing(true/false)` cada `10 ticks (0.5 s)`.
- **Visibilidad**: Desactivado en mundos listados en `disabled-worlds` (`Example`, `DisabledGlowWorld`). Es un efecto de post-procesado/shader de silueta en cliente.

### Etiquetas (`67` entradas — `TagManager.java`)
- Sustituye `{COLOR}` por `Default-color` y formatea con `ColorUtil.colorize(...)`.
- Expuesto vía PlaceholderAPI (`%thunder_tag%`, `%alonsotags_tag%`). **ThunderCosmetics no coloca la etiqueta en el chat**: su posición respecto al rango/nick la controla `ZelChat` / `TAB`.
- En `cosmetics-preview.json` se incluyen los `normalizedComponents` resueltos con Adventure.

### Bienvenidas (`5` entradas — `JoinMessageManager.java`)
- Sustituye `{player}` por el nombre del jugador en `PlayerJoinEvent.joinMessage(...)`.
- **Sin efectos adicionales**: no reproduce sonidos, títulos ni partículas. Es **100% representable en una preview de chat**.
- Para sustituir `"Usuario"` por el nick del comprador en la web, reemplaza `{player}` en `rawConfig.format` antes de renderizar o sustituye el texto `"Usuario"` dentro del span correspondiente en `normalizedComponents` conservando su color y decoraciones.

---

## 3. Limitaciones y Datos Faltantes

- **Sin capturas ni vídeos in-game**: Este exportado se ha generado desde entorno local/CLI sin cliente gráfico conectado, por lo que no incluye capturas/vídeos grabados del juego.
- **IDs de Tebex (`tebexPackageId: null`)**: El core no almacena IDs ni precios de la tienda.
- **Plugins externos**: La ubicación exacta de `tags` en chat y el formato completo de línea de chat dependen de `ZelChat` (`plugins/ZelChat/formatting/`) y `LuckPerms`, no incluidos en este core.
- **Fidelidad de partículas en Three.js**: El tiempo de vida exacto y la física aleatoria interna de cada partícula (dispersión, gravedad/flotación y velocidad de frame de sprite) los ejecuta el motor de render del cliente Minecraft, no el servidor.

---

## 4. Cómo Regenerar este Exportado

Tras editar cualquier archivo en `src/main/resources/{auras,trails,glows,etiquetas,mensajes}/`:

```powershell
# 1. Compilar ThunderCosmetics
javac -encoding UTF-8 -cp "<classpath-paper-adventure-snakeyaml>" -d bin <fuentes-java>

# 2. Regenerar cosmetics-preview.json
java -cp "bin;<classpath-paper-adventure-snakeyaml>" `
  com.thunderstudios.cosmetics.export.CosmeticsPreviewExporter `
  src/main/resources `
  cosmetics-preview-export/cosmetics-preview.json
```

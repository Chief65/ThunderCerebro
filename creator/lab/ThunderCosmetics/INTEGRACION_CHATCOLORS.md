# Integración de ChatColors con Visor Interactivo de Tebex

Documento técnico de referencia para el visor de chatcolors en la tienda Tebex de **ThunderMC** (`1.21.11`).

---

## 1. Arquitectura Real de Procesamiento en ThunderCosmetics

1. **Origen de datos**: Los colores y gradientes se registran en [`chatcolors.yml`](src/main/resources/chatcolor/chatcolors.yml) bajo la sección `colors:` y se cargan en orden de declaración mediante `ChatColorManager.loadColors()`.
2. **Persistencia y selección**:
   - Se equipan mediante `/chatcolor <id>`, `/chatcolor <jugador> <id>` (admin) o el menú GUI (`CosmeticsMenuManager`, categoría `CHATCOLOR`).
   - Se persisten asíncronamente en SQLite (`cosmetics.db`) en `PlayerCosmetics` (`activeChatColor`, `activeChatFormats`).
3. **Ruta real del mensaje hasta el jugador**:
   - `ChatListener.onAsyncChat(AsyncChatEvent)` escucha con `EventPriority.HIGHEST, ignoreCancelled = true`.
   - Si el jugador no tiene color ni formato de texto activo, **no modifica `event.message()`**.
   - Si tiene personalización:
     1. Serializa `event.message()` a texto legacy y ejecuta `ChatColor.stripColor(...)` para eliminar colores previos.
     2. Invoca `ChatColorManager.formatMessage(player, rawText)`:
        - Si el código empieza por `<gradient:` o `<rainbow>`, envuelve el mensaje con los tags MiniMessage de los formatos activos (`<b>`, `<i>`, `<u>`, `<st>`, `<obf>`) y lo deserializa con `MiniMessage.miniMessage().deserialize(...)`.
        - En caso contrario (códigos legacy `&f`, `&e`, `&#RRGGBB`), concatena el color + modificadores legacy y lo procesa con `ColorUtil.colorize(...)` + `LegacyComponentSerializer.legacySection().deserialize(...)`.
     3. Reemplaza `event.message(coloredMessage)`.

### Comportamiento importante de los gradientes
- Los gradientes (`<gradient:#hex1:#hex2:...>`) se interpolan en tiempo de ejecución con **Adventure MiniMessage** en espacio **sRGB lineal por codepoint** a lo largo de toda la longitud del mensaje (incluidos espacios).
- **Por ello, el color de cada letra depende de la longitud del texto.** Si el comprador cambia el mensaje o escribe texto personalizado en el visor, el frontend debe recalcular la interpolación usando `effect.gradient.stops` (no basta con copiar los 37 spans de la muestra fija).

---

## 2. Cómo Generar `chatcolors-preview.json`

### Opción A: Comando en el servidor (recomendado tras editar `chatcolors.yml` en vivo)
Requiere permiso `thundercosmetics.admin` (u OP):
- `/cosmeticos exportchatcolors`
- `/chatcolor export`

Escribe de forma atómica (vía `.tmp` + rename) en UTF-8:
`plugins/ThunderCosmetics/chatcolors-preview.json`

### Opción B: Ejecución CLI offline (sin servidor ni jugadores)
Desde el entorno de compilación:
```powershell
java -cp "<bin>;<dependencias-paper-adventure-snakeyaml>" `
  com.thunderstudios.cosmetics.modules.chatcolor.ChatColorExporter `
  src/main/resources/chatcolor/chatcolors.yml `
  chatcolors-preview.json `
  1.21.11
```

---

## 3. Esquema de `chatcolors-preview.json` (`schemaVersion: "1.0.0"`)

| Campo raíz | Tipo | Descripción |
|---|---|---|
| `schemaVersion` | `string` | Versión del esquema (`"1.0.0"`). |
| `generatedAt` | `string` | Fecha/hora UTC en formato ISO-8601. |
| `plugin` | `object` | `{ "name": "ThunderCosmetics", "version": "2.0.0" }`. |
| `minecraftTargetVersion` | `string` | Versión objetivo (`"1.21.11"`). |
| `sampleContext` | `object` | `{ "senderName": "Ejemplo", "sampleMessage": "¡Así se verá tu mensaje en ThunderMC!" }`. |
| `chatFormat` | `object` | Metadatos del formato completo del chat y qué plugins externos lo controlan. |
| `font` | `object` | Fuente aplicada por el core (`"minecraft:default"`) y aviso de resource pack externo. |
| `textFormats` | `array` | Los 5 formatos combinables (`BOLD`, `ITALIC`, `UNDERLINE`, `STRIKETHROUGH`, `OBFUSCATED`). |
| `chatColors` | `array` | Lista ordenada de los 23 chatcolors registrados. |

### Estructura de cada elemento en `chatColors[]`
- `id`: identificador estable (ej. `"f"`, `"blue-rainbow"`).
- `order`: posición ordinal en `chatcolors.yml` (`0..22`).
- `displayName` / `rawDisplayName`: nombre visible limpio y con códigos originales.
- `category`: `"solid"` o `"gradient"`.
- `quality`: `{ "id", "nameColorRaw", "nameColorHex" }`.
- `availability`: `{ "permission", "compatPermissions", "defaultUnlocked" }`.
- `tebexPackageId`: `null` (campo reservado para mapear el ID de paquete Tebex; el core no almacena IDs de tienda).
- `description`: líneas de descripción limpias.
- `effect`:
  - `type`: `"solid_legacy"` o `"minimessage_gradient"`.
  - `rawCode`: definición exacta en `chatcolors.yml`.
  - `dependsOnMessageContent`: `false` en sólidos, `true` en gradientes.
  - `colors`: lista de colores `#RRGGBB`.
  - `decorations`: `{ bold, italic, underlined, strikethrough, obfuscated }`.
  - `font`: `"minecraft:default"`.
  - `gradient`: `{ engine, colorSpace, interpolation, phase, includesSpaces, stops }` (o `null` en sólidos).
  - `animation`: `{ animated: false, type: "none", intervalMs: null, frames: [] }` (el core no implementa animaciones por ticks en chatcolors).
- `preview`:
  - `senderName`: `"Ejemplo"`.
  - `messageText`: `"¡Así se verá tu mensaje en ThunderMC!"`.
  - `normalizedComponents`: array de spans generados por el motor real de Adventure con toda la herencia resuelta (`text`, `color`, `bold`, `italic`, `underlined`, `strikethrough`, `obfuscated`, `font`).

---

## 4. Lo Que NO Controla ThunderCosmetics (Formato Externo y Cliente)

### Controlado por plugins externos (servidor)
`ThunderCosmetics` **únicamente reemplaza `event.message()`**. El resto de la línea de chat lo construyen:
- **ZelChat** (`plugins/ZelChat/formatting/` y `settings.yml` con `listenerPriority: HIGHEST`): prefijo de rango, formato del nick, separador (`:`, `»`, etc.), menciones (`@jugador`) y tags interactivos (`[item]`, `[inv]`).
- **LuckPerms**: prefijos/sufijos de grupo (`%luckperms_prefix%`).
- **PlaceholderAPI**: variables como `%thunder_tag%` / `%alonsotags_tag%` si ZelChat las incluye en su plantilla.

### Controlado por el cliente Minecraft
La tienda web **no puede garantizar una reproducción 100% idéntica** al cliente de cada jugador debido a factores locales:
- **Escala del chat y GUI Scale**, **opacidad del chat** y **fondo del chat** configurados en Opciones de Chat del cliente.
- **Fuente Unicode vs. fuente pixel estándar**, **ancho de línea/wrapping** y **sombras de texto**.
- **Resource Pack del servidor o del cliente**: si existe un resource pack con glifos custom para rangos (Private Use Area `\\uE000+`) o fuentes custom, esos caracteres aparecerán como cuadros vacíos (`□`) en la web si no se exportan las texturas/fuente correspondientes.

---

## 5. Checklist de Archivos Adicionales para el Desarrollador de la Tienda

Para completar el visor de Tebex con el formato real del chat de ThunderMC, el administrador debe facilitar:
1. **Plantilla real de chat de ZelChat**: contenido de `plugins/ZelChat/formatting/` del servidor Survival (formato global, prefijo, separador y color del nick).
2. **Prefijos de rangos en LuckPerms**: prefijos reales (o capturas) de los rangos que se quieran mostrar junto a `Ejemplo` / nick del comprador (ej. Usuario por defecto, VIP, etc.).
3. **Resource Pack (si aplica)**: archivo `.zip` o carpeta `assets/minecraft/font/default.json` + texturas PNG de los glifos de rangos/tags, y fuente web (ej. *Minecraftia* / *Monocraft* o la fuente oficial del pack).
4. **Mapeo de paquetes Tebex**: rellenar `tebexPackageId` en la capa de tienda o en un diccionario externo asociando cada `id` (`"f"`, `"blue-rainbow"`, etc.) con su ID de paquete en Tebex.
5. **Capturas de referencia in-game**: 2–3 capturas del chat real en ThunderMC (con un color sólido y con un gradiente) para validar proporciones, espaciado, sombra y opacidad del fondo.

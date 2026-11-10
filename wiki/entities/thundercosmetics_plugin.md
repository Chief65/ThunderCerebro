# ThunderCosmetics - Core Unificado de Cosméticos

**Tipo**: Entidad / Plugin Custom Bukkit-Paper  
**Versión**: 1.0.0  
**Compatibilidad**: Minecraft Java 1.21.1+ (Paper / Purpur)  
**Ubicación de Código**: [`creator/lab/ThunderCosmetics/`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/lab/ThunderCosmetics/)  
**Binario Compilado**: [`creator/output/plugins/ThunderCosmetics-1.0.0.jar`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/output/plugins/ThunderCosmetics-1.0.0.jar)  
**Despliegue Remoto**: Servidor de Pruebas (`ymykh9qy.274758bd`) en `/plugins/ThunderCosmetics-1.0.0.jar`

---

## 1. Propósito y Alcance

`ThunderCosmetics` consolida en un único plugin de alto rendimiento y código abierto la suite completa de cosméticos de ThunderMC, absorbiendo y reemplazando las siguientes dependencias fragmentadas:
1. **Tags / Títulos**: Reemplaza a `AlonsoTagsPro` (cerrado/ofuscado).
2. **Color de Chat**: Reemplaza a `ChatColor2`.
3. **Resplandor / Glow**: Reemplaza a `FancyGlow`.
4. **Mascotas y Compañeros**: Integra el sistema de entidades ligeras de `ThunderPets`.

---

## 2. Arquitectura de Módulos

```mermaid
flowchart TD
    A[Jugador / Comandos / DeluxeMenus] --> B[ThunderCosmetics Core]
    B --> C[Módulo Tags]
    B --> D[Módulo ChatColor]
    B --> E[Módulo Glow]
    B --> F[Módulo Pets]
    B --> G[(SQLite Async: cosmetics.db)]
    C --> H[PlaceholderAPI: %thunder_tag% & %alonsotags_tag%]
    D --> I[AsyncChatEvent Adventure Format]
    E --> J[Scoreboard Teams Vanilla & Glowing]
    F --> K[Lerp Marker Display Follower]
```

### Características Técnicas:
* **Almacenamiento Asíncrono**: Base de datos SQLite (`cosmetics.db`) con lecturas en `AsyncPlayerPreLoginEvent` y escrituras asíncronas para garantizar 0 ms de impacto en el hilo principal (MSPT).
* **Caché en Memoria**: Perfiles en `ConcurrentHashMap<UUID, PlayerCosmetics>`.
* **Compatibilidad Total (Drop-in Replacement)**:
  * Expone la expansión de PlaceholderAPI `%thunder_*` y alias retrocompatibles como `%alonsotags_tag%` para que ningún menú o configuración de chat/tablist se rompa.
  * Comandos compatibles con las macros de `ExecutableItems`: `/chatcolor <player> <color>`, `/glow set <player> <color>`, `/alonsotags set <player> <tag>`.

---

## 3. Placeholders Expuestos (PlaceholderAPI)

| Placeholder | Descripción | Ejemplo de Salida |
|---|---|---|
| `%thunder_tag%` | Tag equipado con formato | `§8[§6⚡ §e§lTRUENO §6⚡§8]` |
| `%thunder_tag_name%` | Nombre legible del tag | `⚡ TRUENO ⚡` |
| `%thunder_tag_id%` | Identificador del tag | `trueno_legendario` |
| `%alonsotags_tag%` | Alias de compatibilidad retroactiva | `§8[§6⚡ §e§lTRUENO §6⚡§8]` |
| `%thunder_chatcolor%` | Código/gradiente activo de chat | `<gradient:#5da7ee:#3574ff>` |
| `%thunder_glow_color%` | Color activo de resplandor | `yellow` |
| `%thunder_is_glowing%` | Estado de brillo activo | `true` / `false` |
| `%thunder_pet%` | Nombre de la mascota activa | `Bebé Yoda [Fase 1]` |
| `%thunder_has_pet%` | Si tiene mascota invocada | `true` / `false` |

---

## 4. Comandos y Permisos

* `/cosmetics reload`: Recarga todas las configuraciones YAML sin reiniciar el servidor (`thundercosmetics.admin`).
* `/tags [select|clear] <id>` o `/alonsotags set <player> <id>`: Gestión de tags.
* `/chatcolor [color]` o `/chatcolor <player> <color>`: Color de chat y gradientes.
* `/glow [color|off]` o `/glow set <player> <color>`: Glow de Scoreboard nativo sin colisiones con `TAB`.
* `/pets [summon|despawn] <id>`: Invocar o guardar compañeros.


---

## 5. Menús Canónicos de DeluxeMenus (`gui_menus/menusIA/`)

Toda la interacción gráfica está integrada con el motor visual de **DeluxeMenus** siguiendo las directrices canónicas de ThunderMC (`deluxemenus_standards.md`):

1. **`cosmeticos_principal.yml` (Armario General)**:
   * **Acceso**: `/cosmeticos`, `/cosmetics`, `/armario`.
   * **Distribución (36 slots)**: Acceso directo a las 4 categorías centrales (Tags en slot 10, ChatColor en slot 12, Glow en slot 14, Mascotas en slot 16), botón de cerrar en slot 31 y balance multimoneda `head-%player_name%` en slot 35.
2. **`cosmeticos_tags.yml` (Catálogo de Etiquetas)**:
   * **Acceso**: `/tags` o desde el armario.
   * **Distribución (54 slots)**: 18 tags traspasados desde AlonsoTags (canónicos, hex y especiales), botón central para desequipar tag actual (`RED_CONCRETE` en slot 40) y navbar en fila 6.
3. **`cosmeticos_chatcolor.yml` (Colores y Gradientes)**:
   * **Acceso**: `/chatcolor` o desde el armario.
   * **Distribución (54 slots)**: 7 colores clásicos vanilla y 11 gradientes MiniMessage de alta fidelidad (`blue-rainbow`, `sunset`, `ice`, `hot`, `cherry-blossom`, `rose`, etc.), botón para restablecer a gris vanilla en slot 40 y navbar en fila 6.
4. **`cosmeticos_glow.yml` (Auras de Resplandor)**:
   * **Acceso**: `/glow` o desde el armario.
   * **Distribución (54 slots)**: Los 16 colores de resplandor del Scoreboard vainilla con cristales tintados de colores, botón central para apagar glow en slot 40 y navbar en fila 6.
5. **`cosmeticos_mascotas.yml` (Compañeros y Mascotas)**:
   * **Acceso**: `/pets` o desde el armario.
   * **Distribución (36 slots)**: Las 3 fases evolutivas de Bebé Yoda (Fase 1 estática, Fase 2 animada con levitación senoidal y sakura, Fase 3 medio cuerpo Netherite/Silence Trim con Tótem) y botón para guardar en slot 31.

# ThunderHomes (Plugin Custom de Hogares)

Ficha técnica y especificación de arquitectura de **ThunderHomes**, desarrollado para reemplazar los 10 archivos YAML de DeluxeMenus en ThunderMC (Minecraft 1.21.11 Paper).

---

## 1. Motivación Técnica

* **Limitaciones de DeluxeMenus**: La implementación original en DeluxeMenus requería 1 menú maestro (`Homes.yml` con 873 líneas) y 9 menús auxiliares de confirmación de borrado. La dependencia en `%essentials_home_has_X%` generaba desajustes en tiempo real al borrar o renombrar casas debido al ordenamiento alfabético de PlaceholderAPI.
* **Solución de ThunderHomes**: Plugin dedicado en Java 21 para Paper 1.21.11 enlazado contra la API directa de EssentialsX (`user.getHomes()`, `user.getHome()`, `user.delHome()`, `user.setHome()`).
* **Desactivación de DeluxeMenus**: Desactivadas las claves `Casas` y `Home1..9` en `plugins/DeluxeMenus/config.yml` para evitar colisiones de comandos con `/homes`.

---

## 2. Especificación de la Interfaz (GUI)

* **Tamaño:** 54 slots (6 filas de 9 cofre doble).
* **Título Dinámico con Contador:** `&0&l|&r &0Casas &8[&#00FFAA{used}&8/&#FFAA00{unlocked}&8] ▶ &8Menu` (refleja en vivo los hogares en uso vs disponibles según rangos).
* **Fila 0 (Slots 0 al 8): Margen Superior**
  * Paneles de cristal tintado gris (`GRAY_STAINED_GLASS_PANE`).
* **Indicadores de Categoría a la Izquierda (Leather Hats tintados con Hex y HIDE_DYE):**
  * Slot 9: Indicador Progresión (`LEATHER_HELMET`, `#8A8A8A` Gris).
  * Slot 18: Indicador VIP (`LEATHER_HELMET`, `#FFEE00` Amarillo puro).
  * Slot 27: Indicador VIP+ (`LEATHER_HELMET`, `#FF9900` Amarillo anaranjado/Ámbar).
  * Slot 36: Indicador MVP (`LEATHER_HELMET`, `#FFD700` Dorado brillante con brillo encantado).
* **Distribución de 28 Hogares (4 filas de 7 slots centrados):**
  * **Fila 1 (Slots 10 al 16): Progresión Canónica de Rangos**
    * Slot 10: `thunderhomes.home.user` (desbloqueado por defecto).
    * Slot 11: `thunderhomes.home.knight`.
    * Slot 12: `thunderhomes.home.heroe`.
    * Slot 13: `thunderhomes.home.legend`.
    * Slot 14: `thunderhomes.home.mythic`.
    * Slot 15: `thunderhomes.home.titan`.
    * Slot 16: `thunderhomes.home.cosmos`.
  * **Fila 2 (Slots 19 al 25): Fila Completa Rango VIP**
    * 7 hogares desbloqueados en bloque con: `thunderhomes.home.vip`.
  * **Fila 3 (Slots 28 al 34): Fila Completa Rango VIP+**
    * 7 hogares desbloqueados en bloque con: `thunderhomes.home.vipplus`.
  * **Fila 4 (Slots 37 al 43): Fila Completa Rango MVP**
    * 7 hogares desbloqueados en bloque con: `thunderhomes.home.mvp`.
* **Fila 5 (Slots 45 al 53): Margen Inferior y Footer**
  * Slots 45..48 y 50..53: Paneles de cristal gris.
  * Slot 49: Botón de salida (`DARK_OAK_DOOR`, `&cSalir`).

---

## 3. Integración de Permisos con LuckPerms

Cualquier permiso de ThunderHomes opera de forma nativa a través de LuckPerms:
* **Asignación a Grupos de Progresión:**
  * `/lp group knight permission set thunderhomes.home.knight true`
  * `/lp group heroe permission set thunderhomes.home.heroe true`
  * `/lp group legend permission set thunderhomes.home.legend true`
  * `/lp group mythic permission set thunderhomes.home.mythic true`
  * `/lp group titan permission set thunderhomes.home.titan true`
  * `/lp group cosmos permission set thunderhomes.home.cosmos true`
* **Asignación a Grupos VIP (Desbloqueo de Filas Enteras de 7 Homes):**
  * `/lp group vip permission set thunderhomes.home.vip true`
  * `/lp group vipplus permission set thunderhomes.home.vipplus true`
  * `/lp group mvp permission set thunderhomes.home.mvp true`
* **Fallback Automático:** Si el jugador tiene el grupo en LuckPerms (`group.<rankId>`), el plugin lo valida automáticamente incluso si no se ha seteado el nodo específico.

---

## 4. Animación Secuencial Slot a Slot (Item by Item)

* **Renderizado Inmediato del Marco:** Márgenes superior/inferior, bordes laterales, indicadores y botón de salida aparecen de inmediato al abrir.
* **Aparición Secuencial Ítem por Ítem:**
  * Spawnea hogar por hogar (slot 10 $\rightarrow$ 11 $\rightarrow$ ... $\rightarrow$ 16, luego salta a la fila VIP 19 $\rightarrow$ ... $\rightarrow$ 25, luego VIP+ 28 $\rightarrow$ ... $\rightarrow$ 34, luego MVP 37 $\rightarrow$ ... $\rightarrow$ 43).
  * 1 tick por ítem (50 ms) con efecto de sonido dinámico ascendente en pitch (`BLOCK_NOTE_BLOCK_CHIME`) y campana final (`BLOCK_NOTE_BLOCK_BELL`).
* **Protección Red Team (Anti-Dupe):** Cancelación estricta de clics y arrastres mientras dura la animación.

---

## 5. Acciones y Estados de los Hogares (Camas Originales)

* **Establecido (`LIME_BED`):** Clic izquierdo para teletransporte, clic derecho para eliminar vía confirmación.
* **Disponible (`LIGHT_GRAY_BED`):** Clic para establecer vía prompt interactivo de chat.
* **Bloqueado (`IRON_BARS`):** Clic reproduce sonido de aldeano y alerta del rango requerido.

---

## 6. Ubicación y Despliegue

* **Código fuente:** `creator/lab/ThunderHomes/src/com/thundermc/homes/`
* **Binario JAR:** `creator/output/plugins/ThunderHomes-1.0.0.jar`
* **Servidor de Pruebas:** Subido a `/plugins/ThunderHomes-1.0.0.jar` y `plugins/ThunderHomes/config.yml`.

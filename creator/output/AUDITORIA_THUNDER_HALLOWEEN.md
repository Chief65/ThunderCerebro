# ThunderHalloween — revisión de código fuente

Este paquete conserva los **7 proyectos Java** y sus archivos de configuración, con las mismas rutas internas de código y recursos. La normalización de las barras de Windows (`\`) a separadores ZIP (`/`) hace que las carpetas se extraigan correctamente en Linux.

## Correcciones aplicadas

| Proyecto | Cambios |
|---|---|
| ThunderHalloweenCore | Vault: comprobar el resultado real de cobros y abonos; no duplicar cobros si falla Vault. Bloquear falsificaciones de ServerItems que solo coincidían por el nombre. SQLite: cola FIFO de escrituras, instantáneas por jugador y coalescencia, espera al apagar y `busy_timeout`. NightMarket: validación de importes/stock/pesos, persistencia atómica y rechazo de YAML corrupto sin borrarlo. |
| ThunderEventMigrator | Importación `.tevent` con límites de volumen, dimensiones, paleta, bytes y entradas, validación de índices y coordenadas y lectura YAML acotada. Se admiten regiones vacías válidas. Evitar copias masivas del buffer durante la exportación y snapshots innecesarios de estados de bloques. Control de nombres de importación, autocompletado protegido y permiso administrativo declarado. |
| ThunderItemDrop | Escrituras de base de datos, índice y lotes en una cola secuencial, reemplazo atómico de archivos, espera ordenada en recarga/apagado, rechazo de YAML corrupto en lugar de sobrescribirlo. |
| CrateEffects | Las animaciones de calabazas no modifican bloques reales al restaurar falsificaciones visuales. Restaurar el cliente y eliminar displays al detener o recargar el addon. |
| FancyAnimations | Eliminación correcta de estados internos de NPCs con IDs que tienen mayúsculas/minúsculas distintas. |
| ThunderRaidBoss | Validar salud máxima positiva y finita, evitar divisiones por cero; reducir el trabajo repetido de consultas de jugadores en la BossBar. |
| thunderpets | Si no queda espacio al dar huevos o aceleradores, los objetos restantes aparecen junto al jugador en vez de perderse en silencio. |

## Comprobaciones realizadas

- 65 archivos `.java`: análisis de sintaxis con el parser de `javac` 21, sin errores de sintaxis.
- 25 archivos `.yml`: análisis de sintaxis YAML válido.
- Los 7 `plugin.yml` apuntan a clases principales que existen en los proyectos.
- Todos los archivos originales están preservados. Solo se modificó código/metadata necesario para corregir los problemas documentados.
- No se incluyen archivos `.env`, bases de datos SQLite de producción, caches ni JAR compilados.

## Límites de la verificación

**El ZIP contiene código fuente, no plugins `.jar` instalables.** No se han podido compilar los proyectos contra todas sus API externas ni probar en un servidor Paper real (Vault, FancyNpcs, ExcellentCrates, ItemEdit, ThunderCurrencys, MythicMobs, etc.). El análisis sintáctico no equivale a una compilación con dependencias ni garantiza ausencia total de fallos. Antes de usarlo en producción, compila cada proyecto contra las versiones de API utilizadas y prueba los recorridos completos en un servidor de ensayo.

## Instalación y validación recomendadas

1. Haz copia de seguridad del servidor y **no reemplaces** carpetas de datos ya existentes ni bases de datos de los plugins.
2. Compila cada proyecto Java contra la API correcta de Paper y las dependencias de tu servidor. Mantén el nivel de Java compatible con tu versión de Paper (los archivos usan características modernas de Java).
3. Despliega los `.jar` generados en un servidor de ensayo; conserva las configuraciones de producción donde proceda.
4. Verifica en juego: pagos con Vault fallidos/exitosos, ServerItems auténticos y falsificados, compras y rotaciones del NightMarket, guardados bajo carga, importación de `.tevent` válido y malformado, hologramas y animaciones, inicio/fin del RaidBoss y entrega de mascotas con inventario lleno.
5. Comprueba que la consola no muestre errores y prueba detener/reiniciar durante escrituras de prueba antes de abrir el evento.

**No se han alterado textos de GUI, temas, menús ni configuraciones de efectos visuales.** Las nuevas restricciones de seguridad podrían rechazar objetos que antes solo eran reconocidos por su nombre, porque permitirlo era falsificable.

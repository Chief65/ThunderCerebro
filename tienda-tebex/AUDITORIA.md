# Revisión del tema ThunderMC — 9 de diciembre de 2026

Revisión local del código actual, sus plantillas, los controladores de compra y los visores. El diseño y las decisiones anteriores se conservan: catálogo directo, cuatro recompensas visuales, subcategorías desplegadas y botones amarillos con pulsación al pasar el cursor.

## Fallos corregidos

| Área | Hallazgo | Corrección |
|---|---|---|
| Announcement bar | Persistían estilos de dos versiones antiguas de mensajes rotatorios. La versión activa apilaba tres mensajes en la misma celda y podía empezar vacía. | Eliminados los estilos obsoletos. Ahora se muestran las tres palabras clave, con sus iconos, estáticas y centradas. En móvil usan tres columnas. |
| Header | El scroll ejecutaba trabajo en cada evento y el observador de tamaño repetía escrituras aunque la altura no cambiase. | Trabajo de scroll agrupado por frame y escrituras de altura únicamente cuando cambian los valores. Se conserva el espacio completo para evitar saltos. |
| Imágenes ausentes | Diez nombres de assets referenciados no estaban incluidos en el proyecto. | Carrito con SVG local en línea; cabeza plana local de respaldo; iconos de reserva disponibles y CTA con una imagen existente. Las imágenes de categoría configuradas en Tebex siguen teniendo prioridad. |
| Descripciones y fragmentos HTML | Las descripciones se insertaban con `raw` y los fragmentos se copiaban al DOM sin filtrar atributos ejecutables. | La descripción viaja escapada en un atributo y se procesa en un documento inerte. Antes de insertarla se filtran scripts, eventos, SVG/MathML activos, iframes, URLs ejecutables, IDs y atributos de control del catálogo. Se conserva el formato HTML básico y los estilos sin cargas externas. Los fragmentos del modal y carrito también se filtran. |
| Opciones de compra | Solo se eliminaban scripts del formulario. Otros atributos ejecutables o rutas del mismo origen ajenas a la compra no estaban limitados. | Se conserva el formulario nativo y sus campos, pero se eliminan eventos y sobrescrituras del destino. Solo se admiten rutas de añadir paquetes y métodos GET/POST. Lecturas de atributos y validación nativa resistentes a nombres de controles que coincidan con propiedades del formulario. |
| Cambio de cuenta | Una respuesta confirmada podía sustituir el carrito aunque su usuario no coincidiera con el usuario actualmente mostrado. | Se rechaza la sincronización entre dos usuarios distintos y se solicita recargar. No se repite la operación. |
| Fallos de red | La consulta de detalles o la lectura de confirmación podían quedarse esperando sin límite. | Límite de 12 segundos para las lecturas, incluyendo el cuerpo de respuesta. Las mutaciones no se reintentan automáticamente. |
| Carrito de invitado | Una moneda inválida podía lanzar una excepción; la operación pendiente restaurada del almacenamiento no tenía validación suficiente. | Formato de importe con respaldo «A confirmar». Validación de la operación pendiente; si está dañada no se ejecuta una transferencia automática. Los precios enviados al cobro siguen siendo los de Tebex. |
| Skins | Si se cargaba la imagen local de respaldo, se consideraba una skin resuelta durante diez minutos. | El respaldo se trata como fallo recuperable y permite volver a intentarlo después de treinta segundos. El header pide directamente la cabeza plana, evitando la petición inicial al render 3D. |
| Miniaturas | Los visores retirados del catálogo podían conservar listeners de mensajes y observadores; la navegación atrás/adelante podía dejar un visor destruido. | Limpieza de medios desconectados y reinicialización al volver desde la caché de navegación. El visor externo deja de pedir frames mientras la pestaña está oculta y reanuda una sola cadena al volver. |
| Contextos de escape | Había valores de configuración y URLs de assets insertados en JavaScript sin escape específico. | Escape de JavaScript en esos valores y escape explícito de metadatos HTML. |

Los cambios de filtrado son una defensa adicional del frontend, no una prueba de que un comprador pudiera editar descripciones de administración en Tebex. No se ha realizado una explotación del servicio ni se ha auditado su backend.

## Optimización de imágenes

Ocho imágenes de recompensas y rangos pasan a WebP sin pérdida en las referencias del tema:

- Antes: **8.942.625 bytes**.
- Después: **4.710.894 bytes**.
- Reducción de esos ocho archivos: **47,3 %** — aproximadamente 4,04 MiB menos de transferencia si se cargan todos.

Verificados las dimensiones, el canal alfa y cada canal de color de todos los píxeles visibles. WebP puede descartar el RGB de los píxeles completamente transparentes; esto no modifica su apariencia. Los PNG originales se conservan en Assets para seguir editando. El detalle por archivo está en `auditoria/imagenes.json`.

Esta cifra no es una medición de la velocidad total de la web. Los productos e imágenes procedentes de la API de Tebex y la conexión del visitante también influyen.

## Comprobaciones realizadas

| Comprobación local | Resultado |
|---|---|
| Sintaxis de los JavaScript del tema y parseo de CSS | Correcto |
| Existencia de todos los `asset('nombre')` literales de las plantillas y scripts | Correcto; ninguna referencia local ausente |
| Announcement estático, orden encima del nav y spacer estable al bajar/subir | Correcto |
| Descripciones con scripts, eventos, SVG, iframes y URLs `javascript:` | Bloqueadas en los fixtures |
| Tokens, campos y selección de opciones nativas | Conservados |
| Respuesta del carrito con otra cuenta | Rechazada |
| Formulario de opciones dirigido a `/logout` | Rechazado |
| Tiempo de espera de consulta de detalles | Error visible; una sola consulta |
| Añadir al carrito con respuesta directa, opciones o confirmación incompleta | Correcto, sin abrir el carrito, sin repetir la adición |
| Almacenamiento de invitado con operación pendiente corrupta | No ejecuta operaciones automáticas |
| Caché de skins y compras recientes | Correcto, incluidas copias del carrusel y recuperación del respaldo |
| Mensajes del iframe de miniaturas desde un origen incorrecto | Ignorados |
| Retirada de una miniatura del DOM | Listener retirado |
| Pausa/reanudación del bucle de visibilidad del visor externo | Correcto en prueba del controlador extraído; sintaxis de módulos válida |
| Retorno del login y rechazo de destinos externos o caducados | Correcto |
| Caché del catálogo y recarga de datos en preview | Correcto |
| Cuatro niveles de recompensa, importes exactos y reducción del carrito | Correcto |
| Paquetes independientes y separación mensual/permanente de rangos | Correcto |
| Prueba integrada de Twig, catálogo y los visores de cosméticos | Correcto |
| Integridad del ZIP y hashes del inventario | Comprobados al empaquetar |

Las pruebas anteriores son fixtures locales con jsdom, parseo de plantillas/CSS, simulación de red y comprobación de archivos. No equivalen a una revisión visual en navegadores reales ni a una compra real. Las antiguas pruebas que esperaban autoplay por visibilidad o acceso anónimo al catálogo no representan las decisiones actuales; los contratos actuales de hover, mensajes de iframe y sesión se han comprobado por separado.

## Continuar y comprobar fuera de aquí

1. Importa el tema completo de `theme/`, incluidos los nuevos WebP y `guest-head-flat.svg`, conservando los nombres. No basta con copiar solo los scripts.
2. Prueba en la preview de Tebex el announcement a 320/375 px y en escritorio, el scroll en ambos sentidos, el login Java/Bedrock y el carrito de un paquete con y sin opciones.
3. Publica el contenido de `visor-miniaturas/` en el alojamiento del visor si también quieres aplicar sus cambios de ciclo de vida. La URL se configura en `theme/Assets/thunder-pets-config.twig`.
4. Para ejecutar la prueba portable: usa Node.js 18 o superior; desde `auditoria/`, ejecuta `npm install` y `npm test`. Las dependencias son solo de desarrollo y no se suben a Tebex. La prueba no compra ni contacta con el servidor.

El programa de recompensas sigue siendo **visual**. No entrega premios ni crea cupones. Los productos, precios, permisos y autenticación definitiva siguen dependiendo de Tebex. No se incluyen credenciales ni datos de su panel en este proyecto; el identificador público del catálogo permanece público por diseño.

## Referencias técnicas utilizadas

- [MDN: DOMParser y el riesgo de reactivar HTML al insertarlo](https://developer.mozilla.org/en-US/docs/Web/API/DOMParser/parseFromString).
- [MDN: Intl.NumberFormat y valores de configuración inválidos](https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Global_Objects/Intl/NumberFormat/NumberFormat).

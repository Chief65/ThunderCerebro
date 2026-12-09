# ThunderMC — proyecto actual de Tienda Tebex

Copia completa de los archivos locales actuales a 9 de diciembre de 2026, con los últimos cambios de catálogo, recompensas, botones, sidebar y previews.

## Carpetas

- `theme/`: tema completo de Tebex. Las páginas HTML van en Templates y los archivos de `theme/Assets/` en Assets, respetando nombres y subcarpetas.
- `visor-miniaturas/`: fuente estática del visor externo de miniaturas, con modelos, texturas, scripts y dependencias incluidas.
- `MANIFEST-SHA256.json`: inventario y hashes de los archivos incluidos para comprobar integridad.

## Continuar editando

El tema usa plantillas Twig de Tebex; no es una aplicación independiente que pueda abrirse como HTML sin procesar. No requiere compilar con npm para subir sus archivos a Tebex. Conserva una copia de tu tema antes de reemplazarlo.

La página del catálogo corresponde a `theme/cmspage.html` y la ruta `/tienda`. `theme/Assets/app.twig` incluye los controladores JavaScript del tema y elimina cualquier cabecera antigua de Catálogo: el contenido comienza directamente en Gasta y gana.

Los cambios principales de diseño están en `thunder-market.css` y `thunder-chatcolors.css`. El sidebar muestra las subcategorías desplegadas. Comprar, Regalo y los carritos usan relieve amarillo con pulsación al pasar el cursor.

Recompensas: `thunder-rewards-config.js` contiene los niveles Bronce ($9.99), Plata ($19.99), Oro ($34.99) y Diamante ($49.99). La integración de recompensas continúa en modo visual: no entrega premios reales. El contenido de Diamante sigue pendiente de definir. `thunder-rewards.js` controla las tarjetas y su progresión.

Los productos, categorías, subcategorías, precios, permisos y sus IDs pertenecen al panel de Tebex y no se crean al subir estos archivos. El catálogo consulta los datos publicados de Tebex. Algunos cosméticos y rangos conservan ejemplos sin compra hasta que se vinculen a paquetes reales.

El visor de miniaturas se configura en `theme/Assets/thunder-pets-config.twig` y actualmente apunta a `https://cosmeticos.thundermc.es/`. Si lo alojas en otro sitio, publica el contenido de `visor-miniaturas/` y actualiza esa URL. Los demás previews de cosméticos están incluidos en Assets.

Las skins y algunas bibliotecas usan servicios externos; la funcionalidad completa necesita conexión y el entorno de Tebex. Esta copia contiene el proyecto local actual, no una exportación de datos del panel de Tebex ni una comprobación de los archivos que estén guardados allí.

## Revisión y optimización — 9 de diciembre de 2026

Esta copia incorpora la corrección del announcement estático, el filtrado de descripciones y fragmentos HTML, validaciones de carrito/formularios, recuperación de skins, limpieza de visores y ocho imágenes WebP sin pérdida. Se han corregido todas las referencias literales a assets ausentes en el proyecto.

Lee `AUDITORIA.md` para los hallazgos, cambios, límites de la comprobación y verificación en Tebex. `auditoria/` contiene una prueba portable, sus dependencias de desarrollo y el detalle del ahorro de imágenes. Los PNG originales se conservan para editar. Importa también los nuevos WebP y `guest-head-flat.svg`; no copies únicamente los archivos JS.

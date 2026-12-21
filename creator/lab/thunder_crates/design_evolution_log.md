# Registro Iterativo de Diseño 3D — Cajas ThunderMC (`thunder_crates`)

Memoria acumulativa de iteraciones para acercar progresivamente los 5 cofres 3D (`Super`, `Rara`, `Épica`, `Mítica`, `Divina`) al estándar AAA deseado por el Sr Ramos.

---

## Referencias Canónicas Analizadas (`raw/disenos_importados/assets/`)

Ingeniería inversa geométrica realizada sobre 8 cofres de estudio del catálogo del repositorio:

| Referencia | Cubos | Clave visual extraída |
| :--- | :---: | :--- |
| `evergreenset/chest.json` | 54 | Base escalonada, asas en relieve, ornamento frontal en capas, cresta superior integrada. |
| `azureset/chest.json` | 25 | Silueta compacta limpia con arcos metálicos bien contrastados. |
| `arcanistset/chest.json` | 60 | Tapa con detalles inclinados a ±22.5° y accesorios laterales que enmarcan sin tapar el cofre. |
| `demon_edgeset/chest.json` | 59 | Bóveda curva con planos a ±22.5°, cuernos/espinas con planos finos recortados en alpha, alto contraste. |
| `heavenset/chest.json` | 109 | **Bóveda curva real (faldón frontal +22.5° / corona / faldón trasero -22.5°)**, columnas esquinadas con base/capitel, alas/crestas verticales finas en alpha. |
| `plny_aurion_set/chest.json` | 173 | **Alas laterales en planos pixel art transparentes (alpha cutout)** + corona de picos finos + marco frontal limpio y súper legible como cofre. |
| `plny_invictus_set/chest.json` | 137 | Enmarcado ornamental agresivo en planos finos sin perder nunca la lectura de cofre rectangular. |

---

## Historial de Iteraciones

### v1 — Prototipo Inicial (21–27 cubos)
- **Qué se hizo**: Cubos casi cuadrados (`11.6 × 11.6`) con tapa en 2 escalones y adornos gruesos laterales.
- **Feedback del Sr Ramos**: *"El concepto mola, pero no se termina de entender la forma del cofre y se ve poco profesional."*
- **Causa raíz**: Proporción cuadrada en vez de rectangular, falta de línea de apertura clara, adornos tipo bloque grueso que tapaban la silueta.

### v2 — Chasis Rectangular Clásico (32–44 cubos)
- **Qué se hizo**: Cofre rectangular (`13.2 × 9.4`), patas, asas, cinchos metálicos, cerradura frontal, atlas 128×128, tapa abierta `+22.5°` en Épica. Se eliminó la rotación (`spin_speed: 0.0`, solo flotación vertical fija).
- **Feedback del Sr Ramos**: *"Muchísimo más acertado, pero aún queda bastante margen de mejora para que se vea profesional y se entienda perfectamente la forma del cofre."*
- **Qué faltaba aún**:
  1. La tapa seguía siendo escalonada (3 rectángulos a 90° tipo "tarta") en vez de una **bóveda curva real con planos inclinados a ±22.5°** como `heavenset` y `plny_aurion_set`.
  2. Las alas (Divina), cuernos (Mítica) y cristales (Rara/Super) seguían hechos con bloques gruesos rotados en lugar de **planos pixel art con transparencia (alpha cutout)** combinados con relieves finos.
  3. Las columnas y asas necesitaban más escultura (capitel/base en columnas, argolla hueca real en asas, cornisa más marcada).

### v3 — Arquitectura Blockbench AAA (Objetivo actual: 46–62 cubos + Capa `#2` Alpha-Cutout)
- **Mejoras estructurales aplicadas**:
  1. **Bóveda curva auténtica**: Tapa construida con faldón frontal inclinado (`+22.5°` en X), corona superior y faldón trasero (`-22.5°` en X), abrazada por **2 arcos metálicos curvos continuos** con remaches (inspirado en `heavenset` + `plny_aurion_set`).
  2. **Escultura fina de chasis**: Patas de 2 niveles + 4 columnas con base/fuste/capitel + **asas tipo argolla real** (marco hueco lateral) + cornisa saliente + cerradura en 3 capas de profundidad.
  3. **Capa `#2` (`crate_*_deco.png`, 64×64 RGBA con alpha-cutout)**:
     - Alas angelicales emplumadas reales en Divina (plumas pixel art recortadas con degradado oro/marfil, cero bloques toscos).
     - Cuernos demoníacos orgánicos curvos + espinas/llamas en Mítica.
     - Cristales facetados puntiagudos + flamas arcanas saliendo de la tapa entreabierta en Épica.
     - Picos de hielo cristalino y escarcha en Rara.
     - Hojas/filigranas esmeralda y cristales tallados en Super.
  4. **Paletas de alto contraste** (madera/piedra profunda frente a metal bruñido y núcleo emisivo `#1`).
- **Feedback del Sr Ramos tras v3**: *"Los diseños de antes (v2) estaban mejor."*
- **Diagnóstico / Lecciones aprendidas de v3**:
  1. **NO usar planos 2D planos alpha-cutout (`flat_plane`)** en cofres 3D de Minecraft: se perciben planos / de papel frente a bloques volumétricos. Volver a **geometría 100% 3D maciza esculpida en cubos** (como v2).
  2. **Cuidado con texturas 128×128**: demasiada resolución de píxel choca con la estética 16×16/32×32 limpia de Minecraft; reducir ruido y usar píxeles más limpios y consistentes (estilo hand-painted vanilla+).
### v4 — Estilo Phoenix Store (Voxel Limpio 16×16, 5 Colores, Personajes desde Épica)
- **Referencia visual analizada**: `Skeleton Crate` de **Phoenix Store** (`refs/ref2_skeleton.jpg`, vía Sketchfab oEmbed).
- **Directrices cerradas por el Sr Ramos**:
  1. **Texturas limpias 16×16 / 32×32, CERO ruido, CERO realismo**: píxeles grandes y nítidos estilo Minecraft moderno (1px borde claro, relleno plano limpio, 1px sombra, remaches puntuales).
  2. **Riqueza de paleta (4–5 familias de color por cofre)**: igual que `Skeleton Crate` (madera cálida + acero gris-azulado + carbón + terciopelo rojo vino en base + hueso crema en personaje).
  3. **Geometría 100% 3D volumétrica maciza (0 planos 2D alpha-cutout)**: patas con remaches, pedestal con cojín de color de acento, hombreras laterales macizas inclinadas `±22.5°`, cuernos/sombrero/alas esculpidos en vóxeles 3D reales.
  4. **Jerarquía de diseño**:
     - `Super` (`vote`) y `Rara` (`rara`): **Cofres puros** (sin personaje).
     - `Épica` (`consumibles`): **Cofre-Personaje Mago Arcano** (rostro con ojos brillantes + sombrero puntiagudo voxelizado + energía arcana).
     - `Mítica` (`mitica`): **Cofre-Personaje Demonio de la Forja** (rostro demoníaco 3D + ojos incandescentes + colmillos de hueso + cuernos curvos voxelizados estilo `Skeleton Crate`).
     - `Divina` (`limitada`): **Cofre-Personaje Guardián Celestial** (yelmo angelical noble con ojos celestes + cojín azul real + alas 3D macizas en vóxeles + halo solar 3D).
- **Feedback del Sr Ramos tras v4**: *"En cuanto al concepto me gusta, pero el principal problema es el rebordeado que le das porque lo hace sentir todo como una textura voxel más que una textura unida y con sentido; además hay algunas texturas bugueadas."*

### v5 — Texturas Continuas Sin Rebordes, Densidad UV 1:1 (Box-UV Blockbench) y 0 Z-Fighting
- **Causa raíz de los 2 fallos de v4**:
  1. **Rebordeado de cada tile (`x==0/15, y==0/15`)**: encajonaba cada cubito en un marco oscuro separado, rompiendo la continuidad visual de cuernos, alas, sombrero, marcos y caras.
  2. **Texturas bugueadas**: causadas por (a) **Z-fighting** entre cubos con caras coplanares exactas (cojín/marco/patas/rostro) y (b) **UVs estirados** al mapear tiles completos de 16×16 en piezas largas o estrechas.
- **Soluciones estructurales de v5**:
  1. **Materiales continuos sin marco de caja**: madera, piedra, acero, oro, tela, cuerno, sombrero y pluma pintados como materiales continuos limpios con sombreado suave — las piezas adyacentes se funden como una sola escultura.
  2. **UV proporcional real 1:1 (`auto_box_uv`)**: cada cara toma tantos píxeles de textura como unidades reales mide (`dx × dy`), logrando píxeles perfectamente cuadrados y uniformes en todo el cofre.
  3. **Caras de personajes pintadas a mano en tile frontal dedicado** (como la calavera de `Skeleton Crate`), reduciendo sub-cubos innecesarios y evitando Z-fighting.
  4. **Validador automático anti-Z-fighting** antes de exportar cada `.json`: verifica 0 caras coplanares solapadas.
- **Feedback del Sr Ramos tras v5**: *"Ahora sí las texturas han mejorado mucho, pero le falta aún mejorar principalmente el color: ahora mismo es demasiado plano, haría falta crear sombras y degradados de textura combinando colores."*

### v6 — Pintura Hue-Shifted Rica, Sombras de Contacto y Degradados Multicolor (0 Z-Fighting)
- **Qué se conserva intacto de v5**: Geometría 100% 3D maciza (0 Z-fighting), cero rebordes oscuros por cubito, las 5 siluetas aprobadas y sprites frontales pintados a mano.
- **Salto visual de v6 (Color & Shading Hand-Painted)**:
  1. **Paletas Hue-Shifted reales de 5 valores por material** (sombras frías/profundas viradas en matiz → medios saturados → luces cálidas/luminosas), eliminando el aspecto plano.
  2. **Degradados combinando 2 colores** en materiales clave:
     - *Madera*: sombra burdeos/violeta profundo → caoba → miel cálido → luz ámbar.
     - *Acero*: sombra azul marino → acero azulado → plata limpia → destello celeste/blanco.
     - *Oro*: sombra cobre-naranja/rojo tostado → oro rico → amarillo solar → crema brillante.
     - *Mármol/Alas*: sombra lavanda/celeste perlado → marfil cálido → blanco solar → reflejo dorado.
     - *Sombrero Mago*: índigo profundo → púrpura vibrante → magenta/lavanda en la punta.
     - *Cuernos Demonio*: carbón-ciruela → marrón tostado → ámbar → hueso crema en punta.
     - *Tela/Cojines*: pliegues pintados con sombreado de 2 matices (esmeralda→petróleo, zafiro→turquesa, magenta→púrpura oscuro, rojo sangre→vino-violeta, azul real→celeste).
  3. **Sombras de contacto (AO pintado)** en la parte superior del cuerpo (bajo la cornisa), bajo la tapa, alrededor de remaches y **halo de resplandor (bloom pintado 1px)** alrededor de los ojos brillantes en las 3 caras de personaje.

- **Feedback del Sr Ramos tras v6**: *"Sí está ligeramente mejor, pero estás cayendo nuevamente en el problema de las texturas demasiado realistas; vuelve a analizar los diseños que te pasé y mira cómo integran ellos los colores."*

### v7 — Pixel Art Cuantizado Estricto + Integración Cromática 60-30-10 (Estilo Phoenix Store)
- **Análisis forense de `ref1_demon.jpg` (`Demon Crate`) y `ref2_skeleton.jpg` (`Skeleton Crate`)**:
  1. **Causa raíz del aspecto "demasiado realista / plástico" en v6**: El atlas 64×64 de v6 contenía entre **1,406 y 1,831 colores únicos** por cofre debido a `lerp_rgb()`, brillos `math.exp()` y `blendp()` en los ojos. Esa interpolación continua produce degradados suaves estilo aerógrafo/Photoshop en lugar de pixel art auténtico de Minecraft.
  2. **Cómo integran realmente los colores en Phoenix Store**:
     - **Paletas discretas puras (4–5 colores planos por material, CERO interpolación flotante)**: el oro de `Demon Crate` son 4–5 tonos planos escalonados; la piedra son sillares en 4 grises-morados planos; la madera de `Skeleton Crate` son 4 marrones planos con vetas nítidas de 2–4px; el terciopelo es mate en 4 burdeos planos con pliegues diagonales escalonados (sin brillos blancos ni *bloom*).
     - **Regla de integración 60-30-10**: 60% chasis sobrio/terroso/arquitectónico (madera oscura, piedra pizarra, acero mate, alabastro suave) + 30% color temático cohesionado + 10% acentos focales vibrantes (oro escalonado, ojos y gemas facetadas).
- **Cambios estructurales aplicados en v7**:
  1. **Eliminación total** de `lerp_rgb`, `math.exp`, `math.sin` difuso y `blendp`: los colores únicos por atlas bajan de **1,406–1,831** a **39–58 colores discretos exactos**.
  2. **Degradados escalonados limpios en 4 bandas anchas** (sin rayas repetitivas de cebra y sin contornos negros por cubo) para cuernos, sombrero de mago, alas y hombreras.
  3. **Mampostería estilo `Demon Crate`** (`bricks_px`) en Rara, Épica y Divina; **madera estilo `Skeleton Crate`** (`planks_px`) en Super y Mítica; **patas con hueco cuadrado hundido** (`foot_px`) y **terciopelo mate con pliegues diagonales** (`cloth_px`).
  4. **Sprites frontales 16×16 y tiras animadas `_anim.png` en pixel art discreto puro** (`interpolate: false`).
  5. **Auditoría verificada**: `Z-fighting = 0` en los 5 modelos; preview validada en `preview_5_crates_v7.png`.

- **Feedback del Sr Ramos tras v7**: *"Vale, sí tiene buen resultado, pero refina más: ahora mismo parece todo como piezas pegadas y no como un solo componente bien unido entre sí, es decir, una sola pieza."*

### v8 — Escultura Monolítica Unificada ("Una Sola Pieza", 0 Z-Fighting)
- **Causas raíz detectadas en v7**:
  1. **Mismo chasis genérico + adornos sueltos pegados**: hombreras flotando con hueco de aire, `glow_gap` partiendo visualmente la tapa del cuerpo en dos mitades, sombrero de mago apilado encima de una tapa completa redundante, alas de Divina con huecos entre plumas y cuernos de Mítica en escalera plana.
  2. **Cortes de sombra entre segmentos adyacentes**: al aplicar el mismo degradado completo en cada cubito de cuerno/sombrero/ala/bóveda, cada bloque mostraba un corte oscuro horizontal separándolo del vecino.
- **Soluciones estructurales aplicadas en v8**:
  1. **Regiones de color encadenadas (`lid_lo`→`lid_hi` y `sculpt_a`→`sculpt_b`→`sculpt_c`)**: el tono superior de un tramo coincide exactamente con el tono base del siguiente, fundiendo bóveda, sombrero, cuernos y alas en superficies continuas sin cortes.
  2. **Eliminación del corte horizontal (`glow_gap`)**: los dos cinchos verticales metálicos y las cuatro columnas de esquina corren **ininterrumpidos** desde la base hasta la bóveda, cosiendo tapa y cuerpo; las caras y cerraduras quedan encajadas al ras entre ambos cinchos.
  3. **Integración escultórica específica por caja**:
     - `Super`: cierre vertical dorado que puentea cornisa y cuerpo + asas macizas al ras + cresta empotrada.
     - `Rara`: cierre romboidal puenteado + mejillas blindadas al ras + racimos cristalinos enraizados en la bóveda.
     - `Épica` (Mago Arcano): eliminada la doble tapa — **el sombrero de mago ES la tapa monolítica**; rostro encajado entre los cinchos dorados y barba cayendo hasta el zócalo.
     - `Mítica` (Demonio): máscara encajada entre cinchos de acero, ceño metálico unido a la cornisa, mandíbula anclada al zócalo y cuernos de 6 tramos con curvatura 3D abrazando la bóveda hacia atrás (estilo `Skeleton Crate`).
     - `Divina` (Guardián Celestial): yelmo dorado-marfil unido a la bóveda por cresta frontal, **alas emplumadas continuas sin huecos entre plumas** y halo compacto bien enmarcado sobre la corona.
  4. **Auditoría verificada**: `Z-fighting = 0` en los 5 modelos (`39–56` cubos), `32–57` colores discretos exactos, validado en doble ángulo (`preview_5_crates_v8.png`).

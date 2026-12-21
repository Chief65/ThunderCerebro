---
name: pixelart-llaves-thundermc
description: >-
  Genera texturas 2D pixel art 16x16 de llaves y objetos coleccionables para Minecraft 1.21.11
  siguiendo el estilo "Chunky Beveled 2.5D" (inspirado en Redstone Labs). Activar cuando el Sr Ramos
  pida crear llaves de cajas, iconos 16x16 de ítems con contorno tintado, o texturas por rareza
  (Super, Rara, Epica, Mitica, Divina).
---

# 🗝️ Pixel Art Llaves & Ítems 16×16 — Estilo ThunderMC

Skill especializada en producir texturas **16×16 píxeles** nativas de Minecraft (sin *mixels*, sin antialiasing, PNG RGBA con transparencia limpia) siguiendo la estética **Chunky Beveled 2.5D**.

---

## 1. Reglas Estrictas del Estilo Visual

1. **Lienzo y Proporciones (`16×16`)**:
   - Tamaño obligatorio: `16×16 px` (para Minecraft Java/Bedrock).
   - **Anatomía vertical de llave**:
     - **Cabeza (Bow)**: filas `y = 1..8` (ancho entre `6` y `14` px según rareza).
     - **Cuello / Collarín**: filas `y = 8..9` (transición de `3..5` px).
     - **Tallo (Shaft)**: filas `y = 9..14` (`2..3` px de ancho, centrado en `x = 6..8`).
     - **Dientes (Bit)**: filas `y = 11..14`, apuntando **siempre hacia la derecha** (`x = 9..11`), con hueco de `1 px` entre dientes (`y = 12`).
     - Dejar al menos `1 px` transparente arriba (`y = 0`) y/o abajo (`y = 15`) para que respire dentro del slot de inventario.

2. **Contorno Tintado (Colored Outline)**:
   - **PROHIBIDO usar negro puro (`#000000`)**.
   - Todo el perímetro exterior de `1 px` debe usar el color más oscuro de la propia rampa cromática (luminosidad ~12–20%, saturación media-alta).

3. **Iluminación Top-Left + Hue-Shifting + Biselado 2.5D**:
   - **Luz desde arriba-izquierda**:
     - Píxeles `Highlight` (borde superior izquierdo y reflejo de gemas): alta luminosidad, saturación reducida hacia blanco/crema.
     - Píxeles `Base`: color principal vibrante de la rareza.
     - Píxeles `Shadow` (lado derecho e inferior de la cabeza, tallo y dientes): menor luminosidad + desplazamiento de matiz (*hue-shifting*):
       - Verde → Verde azulado oscuro
       - Cian → Azul cobalto / marino
       - Morado → Índigo / Violeta profundo
       - Rojo → Carmesí / Vino oscuro
       - Dorado → Naranja / Ámbar / Marrón cálido

4. **Escalera de Diferenciación por Rareza (ThunderMC)**:
   - **SUPER (Verde `#59E91F`)**: Cabeza compacta octogonal/redonda (`6×6` aprox.), agujero central, tallo liso, 2 dientes simples.
   - **RARA (Cian `#34B0F3`)**: Cabeza facetada tipo diamante/rombo (`8×7`), núcleo brillante, collarín simple.
   - **EPICA (Morado `#A855F7`)**: Cabeza tipo cáliz/corona (`10×7`) con puntas laterales y gema central contrastada, collarín marcado.
   - **MITICA (Rojo Rubí `#FF3B3B` + Oro)**: Silueta ancha con cuernos/crestas (`12×8`), gema central brillante y detalles metálicos dorados en collarín/dientes.
   - **DIVINA (Oro Solar `#FEEB00` + Blanco Radiante)**: Silueta máxima (`14×8`) con alas/corona radiante, gema celeste-blanca central y máximo contraste especular.

---

## 2. Flujo de Trabajo y Verificación

1. Definir la matriz `16×16` mediante caracteres mapeados a una paleta de 5–6 tonos por material (`outline`, `shadow`, `mid`, `base`, `highlight`, `gem_*`).
2. Guardar el archivo nativo `16×16` en `creator/output/textures/<categoria>/<nombre>.png`.
3. Generar siempre una hoja de vista previa escalada (`×12` con `Image.Resampling.NEAREST`) simulando slots de inventario de Minecraft (`#8B8B8B` con bordes `#373737` / `#FFFFFF`) para inspección visual antes de entregar.

# Pixel Art 16×16 & Estándares 3D — ThunderMC

---

## 1. Pixel Art 16×16: Estilo "Chunky Beveled 2.5D"

Aplicable a llaves de cajas, iconos de ítems, monedas y consumibles 2D.

### Reglas Estrictas:
1. **Lienzo nativo `16×16` PNG RGBA**: Cero *mixels*, cero antialiasing, transparencia limpia. Dejar al menos `1 px` transparente en borde superior (`y=0`) o inferior (`y=15`) para que respire en el slot.
2. **Contorno Tintado (Prohibido `#000000`)**: Todo el perímetro de `1 px` usa el tono más oscuro de la propia rampa cromática (luminosidad ~12–20%, saturación media-alta).
3. **Iluminación Top-Left + Biselado 2.5D**:
   - Luz desde arriba-izquierda (`Highlight`: alta luminosidad hacia crema/blanco).
   - `Base`: color vibrante de la rareza.
   - `Shadow` (abajo-derecha): menor luminosidad + **Hue-Shifting**:
     - Verde → Verde azulado oscuro
     - Cian → Azul cobalto / marino
     - Morado → Índigo / Violeta profundo
     - Rojo → Carmesí / Vino oscuro
     - Dorado → Naranja / Ámbar / Marrón cálido
4. **Anatomía de Llaves por Rareza**:
   - **SUPER (`#59E91F`):** Cabeza compacta octogonal/redonda (`6×6`), agujero central, 2 dientes simples a la derecha (`x=9..11`).
   - **RARA (`#34B0F3`):** Cabeza facetada diamante/rombo (`8×7`), núcleo brillante, collarín simple.
   - **EPICA (`#A855F7`):** Cabeza cáliz/corona (`10×7`), puntas laterales, gema central contrastada.
   - **MITICA (`#FF3B3B` + Oro):** Silueta ancha con cuernos/crestas (`12×8`), gema central, detalles dorados.
   - **DIVINA (`#FEEB00` + Blanco):** Silueta máxima (`14×8`) con alas/corona radiante, gema celeste-blanca.
5. **Verificación obligatoria**: Generar hoja de vista previa escalada `×12` con `Image.Resampling.NEAREST` sobre fondo de slot Minecraft (`#8B8B8B` con bordes `#373737` / `#FFFFFF`).

---

## 2. Estándares 3D, Modelos y Resource Pack (1.21.11)

1. **Presupuesto de Geometría (Cubos / `elements`)**:
   - Armas estándar: `12`–`30` cubos.
   - Furniture / Decoración: `8`–`25` cubos.
   - Piezas centrales / Jefes / Sets Ultra-Detalle: `60+` cubos (solo cuando se justifique).
2. **Furniture sin ArmorStands**: Usar siempre `item_display` (`gravity: false`, `solid: false`) con `hitbox` exacta al bounding-box real y `translation.y: 0.5000`.
3. **Separación de Capa Estática + Capa Animada**:
   - `#0`: Textura base estática (`item.png`).
   - `#1`: Solo gemas, runas o filos emisivos (`item_anim.png` + `.mcmeta` con `frametime: 2..4`, `interpolate: true`).
4. **Atlas Compartido por Set**: Agrupar texturas de un mismo set (armas, herramientas, arco, escudo) en un atlas compartido para reducir VRAM y tiempo de carga del Resource Pack.

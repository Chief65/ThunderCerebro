---
name: logos-thundermc
description: >-
  Genera logos ilustrados estilo Minecraft Mascot Emblem preconfigurados con la identidad de
  ThunderMC y dos sub-estilos seleccionables (inked_cel tipo REA CRAFT y lineless_painted tipo
  STEAL FUN). Activar cuando el Sr Ramos pida "crea un logo", "logo de thundermc", "logo para
  modalidad", "haz un emblema", "logo estilo mascot minecraft", "logo de servidor" o "logo para
  evento/tienda".
---

# ⚡ Logos Mascot Minecraft — Identidad ThunderMC

Skill especializada en diseñar y generar **logos emblema ilustrados estilo Minecraft** mediante el subagente `image-generator` (Nano Banana), preconfigurados con la identidad visual de **ThunderMC** y parametrizables por sub-estilo, mascota, temática y texto.

---

## 1. Parámetros Seleccionables (Defaults ThunderMC)

Al recibir un pedido, resolver estos parámetros (usar los valores por defecto de **ThunderMC** cuando el Sr Ramos no especifique otro):

| Parámetro | Opciones / Formato | Default ThunderMC |
| :--- | :--- | :--- |
| **`sub_estilo`** | `inked_cel` *(lineart negro `#080C07`, cel-shading limpio, estilo REA CRAFT)* **o** `lineless_painted` *(sin contorno negro, gradientes suaves + rim light, estilo STEAL FUN)* | `inked_cel` (preguntar o elegir `lineless_painted` si es para icono dark/glow) |
| **`titulo_linea_1`** | Palabra dominante superior (3–8 letras recomendado) | `"THUNDER"` |
| **`titulo_linea_2`** | Palabra secundaria inferior (2–8 letras recomendado) | `"MC"` |
| **`mascota`** | Mob/avatar cúbico de Minecraft + expresión | Guerrero/Rey de Minecraft o Dragón/Fénix eléctrico con ojos cian brillante |
| **`accesorios_poder`** | Corona + arma diagonal trasera + prop secundario | Corona dorada (`#FEEB00`/`#FF9E00`) con gema azul `#34B0F3` + espada de diamante/rayo en diagonal |
| **`tesoro_puente`** | Contenedor/botín entre torso y texto | Barril o cofre abierto con lingotes de oro, gemas cian (`#34B0F3`) y esmeraldas (`#59E91F`) |
| **`marco_organico`** | Vegetación/elementos envolventes en base lateral | Hojas estilizadas verde vibrante (`#5CC028` / `#0B590B`) + acentos temáticos (rayos dorados, flores o cristales) |
| **`fondo`** | `white` (`#FFFFFF` puro, recorte fácil) **o** `dark` (`#121605` bosque muy oscuro) | `white` para `inked_cel` · `dark` para `lineless_painted` |

---

## 2. Invariantes Obligatorios del Estilo (No Negociables)

1. **Arquitectura Piramidal en 4 Capas Z** (proporción compacta `1:1` o `1.2:1`):
   - **Cúspide**: Corona simétrica sobre la cabeza.
   - **Capa Z2 (50% superior)**: Mascota en perspectiva `3/4` ligeramente contrapicada, con un arma cruzando en diagonal (`40°–55°`) por detrás para dar dinamismo.
   - **Capa Z3 (Puente central)**: Botín/tesoro frente al pecho del personaje y justo detrás de la parte superior de `titulo_linea_1`, ocultando el corte del torso.
   - **Capa Z4 (50% inferior, frente)**: Tipografía 3D en 2 líneas apiladas muy juntas, abrazada lateralmente por `marco_organico` formando una isla cerrada recortable.
2. **Anatomía Cúbica (Shape Language)**:
   - Cabeza **estrictamente cúbica** estilo Minecraft con aristas marcadas en perspectiva `3/4` (3 caras visibles con plano tonal diferenciado).
   - Contraste entre **geometría rígida** (cabeza, torso, lingotes, letras 3D, corona) y **curvas orgánicas** (hojas en gancho, plumas/pelo, gemas, rosas/llamas).
3. **Tipografía 3D Extruida**:
   - Fuente display ultra-pesada (*heavy/black sans-serif*, sin serifas, ángulos rectos/biselados).
   - `titulo_linea_1` más grande y dominante; `titulo_linea_2` al `75–85%` centrada debajo con kerning vertical muy compacto.
   - Extrusión 3D profunda hacia abajo-derecha/centro en sombra cromática muy oscura (`#391209`, `#770B0E`, `#220C07` o `#2A3216`), nunca gris sucio.
4. **Colorimetría e Iluminación ThunderMC**:
   - **Luz principal**: Superior-izquierda (`11 en punto`), generando caras iluminadas arriba/frente y sombras densas abajo/derecha.
   - **Paleta ThunderMC Base**:
     - Oro / Rayo (héroe): `#FEEB00` (brillo) → `#FCCE41` → `#FF9E00` (ámbar) → `#A55A26` / `#770B0E` (extrusión/sombra cálida).
     - Acero / Hielo (contraste Línea 2 o espada): `#F5F8F8` → `#B6D4B9` / `#34B0F3` (azul alma/diamante) → `#2A3216` (extrusión).
     - Follaje base: `#6FE07A` / `#5CC028` → `#338C16` → `#0B590B` / `#0A4F2F`.
   - **Regla de Sombras Cromáticas**: Prohibido sombrear cálidos con negro/gris neutro; virar siempre hacia rojo oscuro o marrón cálido.

---

## 3. Plantillas de Prompt para `image-generator`

Antes de invocar a `image-generator`, construir el prompt exacto interpolando los parámetros elegidos:

### Variante A: `sub_estilo = inked_cel` (Estilo REA CRAFT)
> "A professional Minecraft mascot emblem logo in hand-drawn inked cel-shaded comic illustration style, compact pyramidal composition. At the top, a blocky Minecraft-style [MASCOTA] with a strict 3D cube head in 3/4 perspective, sharp 90-degree cube edges, expressive eyes with white specular highlights, wearing a golden faceted crown (#FEEB00 to #FF9E00) with #34B0F3 blue gems. Behind the mascot, a diagonal [ARMA] crossing at 45 degrees. In the middle bridge in front of the chest, [TESORO_PUENTE]. At the bottom foreground, massive stacked two-line 3D extruded bold arcade display typography reading '[TITULO_LINEA_1]' on top in bright gold-amber gradient (#FEEB00 to #FF9E00) with dark bronze 3D extrusion (#A55A26 to #391209), and '[TITULO_LINEA_2]' tightly below at 80% scale in icy white-cyan steel (#F5F8F8 to #34B0F3) with dark slate extrusion. Thick dark ink lineart (#080C07) with variable weight, thicker on outer die-cut silhouette. Symmetrical vibrant green stylized leaves (#5CC028 to #0B590B) and [DETALLES_ORGANICOS] wrapping around the sides of the text. Top-left directional lighting, crisp 2-step cel shading, warm chromatic shadows. Isolated on a pure solid #FFFFFF white background, clean sticker silhouette, no background scenery."

### Variante B: `sub_estilo = lineless_painted` (Estilo STEAL FUN)
> "A professional Minecraft mascot emblem logo in lineless vector-painted semi-3D game art style, compact pyramidal composition. At the top, a stylized blocky Minecraft-inspired [MASCOTA] with a cubic head in 3/4 perspective, subtle beveled cube edges, expressive glowing eyes, wearing a radiant golden crown (#FDEF59 to #FAAC33) with a #34B0F3 blue crystal gem. Behind the mascot, a glowing [ARMA] at a 45-degree diagonal angle. In the middle bridge between torso and text, [TESORO_PUENTE]. At the bottom foreground, massive stacked two-line 3D extruded heavy sans-serif typography reading '[TITULO_LINEA_1]' on top and '[TITULO_LINEA_2]' tightly below, both featuring bright golden-amber gradients (#FEEB00 to #FF9E00) with subtle diagonal glossy light bands and deep dark crimson-brown 3D extrusion (#770B0E to #220C07). Completely lineless art with sharp tonal contrast, ambient occlusion between overlapping layers, and bright rim lighting. Vibrant lush green stylized leaves (#6FE07A to #0A4F2F) framing both sides of the lettering. Top-left lighting, saturated warm shadows. Centered on a solid very dark forest background (#121605), clean emblem silhouette."

---

## 4. Flujo de Trabajo y Verificación (Red Teaming)

1. **Definir parámetros** con el Sr Ramos (o aplicar defaults ThunderMC + preguntar solo si falta título o sub-estilo).
2. **Generar** invocando al subagente `image-generator` con el prompt compilado y pedir salida en `C:\Users\PC\Desktop\ThunderCerebro\creator\output\logos\<nombre_logo>.png`.
3. **Inspección visual obligatoria** (leer la imagen generada con `read_file`):
   - **Ortografía exacta**: Verificar letra por letra que `titulo_linea_1` y `titulo_linea_2` no tengan errores ni letras fusionadas. Si hay fallo tipográfico, regenerar ajustando énfasis en el texto.
   - **Fidelidad cúbica**: Confirmar que la cabeza conserva estructura cúbica Minecraft `3/4` y no degeneró en estilo redondo genérico.
   - **Silueta limpia**: Confirmar que el fondo es sólido sin artefactos y que el follaje enmarca la tipografía sin tapar letras.
4. **Entrega**: Reportar al Sr Ramos la ruta de la carpeta contenedora `C:\Users\PC\Desktop\ThunderCerebro\creator\output\logos\` y el archivo generado.

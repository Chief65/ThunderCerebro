---
name: thundermc-items-master
description: >-
  Skill maestra unificada para diseñar, generar, texturizar y auditar ítems custom
  de Minecraft 1.21.11 siguiendo el estilo oficial de ThunderMC (Sr Ramos):
  eventos (Halloween, Navidad), sets progresivos por tiers, ExecutableItems,
  Data Components (/give), ItemsAdder/Equipment y Pixel Art 16x16 Chunky Beveled 2.5D.
---

# ThunderMC Items Master — Creación de Ítems Custom (1.21.11)

Skill única compilada con el estándar visual, tipográfico, técnico y de seguridad de **ThunderMC (Paper/Purpur 1.21.11)**, basada en los sets reales de **Halloween 2026** y **Navidad 2026**.

---

## 1. Arquitectura de la Skill (Qué incluye)

- `references/estandar-calidades-y-colores.md`: Las 6 calidades oficiales (`SUPER`, `RARA`, `EPICA`, `MITICA`, `DIVINA`, `LIMITED`), gradientes HEX exactos, tabla Small Caps, estructura de lore y catálogo de iconos seguros Java/Bedrock.
- `references/formatos-mc-1-21-11.md`: Plantillas canónicas para:
  1. Comandos `minecraft:give` con **Data Components 1.21.11** (`custom_name`, `lore`, `attribute_modifiers`, `tooltip_display`, `tooltip_style`, `damage_resistant`).
  2. **ExecutableItems (EI) + SCore** (`hiders`, `restrictions`, activadores, comandos SCore, efectos y sonidos).
  3. **ItemsAdder / Equipment 1.21.11** (`equipments`, `layer_1/layer_2`, `attribute_modifiers`).
- `references/pixelart-y-3d-thundermc.md`: Reglas de Pixel Art 16×16 (**Chunky Beveled 2.5D**, contorno tintado, iluminación Top-Left, Hue-Shifting) y estándares 3D/Resource Pack (atlas compartido, capas `#0` estática + `#1` `_anim`, presupuesto de cubos, `item_display`).
- `references/red-teaming-y-balance.md`: Mitigación de fallos fatales en producción (anti-falsificación por PDC, anti-dupes, los 4 fixes obligatorios de `PLAYER_BEFORE_DEATH` y balance PvE vs PvP).
- `scripts/`:
  - `item_style_helper.py`: Conversor a Small Caps, generador de gradientes HEX y constructor de líneas de calidad.
  - `generate_item_set_template.py`: Plantilla Python para generar sets de 5 tiers en formato `/give` 1.21.11.
  - `generate_pixelart_key.py`: Generador de texturas 16×16 + hoja de vista previa `×12` `NEAREST`.
- `examples/`: Ejemplos reales extraídos de **Halloween 2026** y **Navidad 2026**.

---

## 2. Reglas Inmutables del Estilo ThunderMC (Sr Ramos)

1. **Sin cursiva en Lore (`italic: false`)**: En Data Components 1.21.11 todos los componentes de texto del lore y nombre deben llevar `"italic": false` explícito.
2. **Sangría uniforme de 1 espacio (`' '`)**: Todas las líneas del cuerpo del lore, encantamientos, encabezado `ᴀᴛʀɪʙᴜᴛᴏꜱ`, stats y la línea final de calidad llevan **1 espacio inicial** (`' &8⁂ ...'`). La línea 1 de colección/set (`&8ꜱᴇᴛ ɴᴀᴠɪᴅᴀᴅ 2026` / `&8ʜᴀʟʟᴏᴡᴇᴇɴ 2026`) va sin espacio inicial o alineada según el bloque.
3. **Small Caps en etiquetas y secciones**: Usar Small Caps Unicode (`ꜱᴇᴛ ɴᴀᴠɪᴅᴀᴅ 2026`, `ʜᴀʟʟᴏᴡᴇᴇɴ 2026`, `ᴀᴛʀɪʙᴜᴛᴏꜱ`, `ᴛʀᴀᴅᴇᴀʟᴏ`, `ᴘᴇʀᴍᴀɴᴇɴᴛᴇ`, `ᴄʟɪᴄᴋ ᴅᴇʀ - ʀᴇᴄʟᴀᴍᴀʀ`).
4. **Encantamientos y Atributos Ocultos en Tooltip Vanilla**:
   - Ocultar los bloques vanilla (`tooltip_display.hidden_components` o `hiders` en EI) y listarlos manualmente en `&7` (`gray`) dentro del lore en español limpio (`Proteccion IV`, `Filo X`, `Irrompibilidad III`, `Reparacion`).
5. **Calidad Oficial Obligatoria al Final del Lore**:
   - Cerrar el bloque informativo con la línea ` &8⁂ <GRADIENTE_CALIDAD> <ESTRELLAS>` (ver `references/estandar-calidades-y-colores.md`).
   - Si el ítem es interactivo/reclamable (ej. etiqueta o consumible), añadir línea en blanco y call-to-action: `&7▶ ᴄʟɪᴄᴋ ᴅᴇʀ - ʀᴇᴄʟᴀᴍᴀʀ`.
6. **Color de Nombre del Ítem**:
   - En ítems estándar por calidad: usar el **último código HEX** del degradado de su calidad (`&#3CDB10`, `&#1DC8FF`, `&#732AE2`, `&#D02626`, `&#EFFF00`, `&#5489FF`).
   - En ítems de evento temático: usar emoji temático + paleta/gradiente del evento (ej. `🎃` + naranja `&#FF6A00 -> &#FF8C00` en Halloween; `🎄` + verde `#00EB3B` + rojo `#FF1424` + número dorado `#FFD500` en Navidad).

---

## 3. Flujo de Trabajo Recomendado

1. **Definir Tipo y Rareza**: Elegir formato (`Data Component /give`, `ExecutableItems`, o `ItemsAdder`) y calidad (`SUPER` a `LIMITED`).
2. **Construir Nombre y Lore**: Usar `scripts/item_style_helper.py` para generar Small Caps, gradientes HEX y la línea de calidad exacta.
3. **Configurar Mecánica / Seguridad**:
   - Si es `ExecutableItems`: aplicar `hiders`, `restrictions` (`cancel-item-place`, `cancel-item-craft`, `cancel-anvil`) y revisar `references/red-teaming-y-balance.md`.
   - Si es equipamiento de combate: verificar atributos con UUIDs determinísticos (`uuid.uuid5`) y `damage_resistant` si es grado Netherite.
4. **Textura / Recurso (si aplica)**: Seguir `references/pixelart-y-3d-thundermc.md` y generar vista previa `×12` `NEAREST` antes de empaquetar.
5. **Validar en Sandbox**: Probar el comando o YAML en servidor de pruebas verificando tooltip, ocultar flags vanilla, consumo de usos y ausencia de dupes.

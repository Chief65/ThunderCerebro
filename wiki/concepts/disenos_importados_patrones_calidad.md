---
title: "Patrones de Diseño, Optimización y Calidad 3D (Catálogo Importado)"
type: concept
created: 2026-12-05
updated: 2026-12-05
tags:
  - concepto
  - modelos-3d
  - texturas
  - animaciones
  - furniture
  - armas
  - armaduras
  - itemsadder
sources:
  - "raw/disenos_importados/catalogo.yml"
  - "raw/disenos_importados/assets/ (65 namespaces)"
  - "scratch/disenos_report.json"
---

# Patrones de Diseño, Optimización y Calidad 3D (Catálogo Importado)

Síntesis técnica extraída del análisis exhaustivo de los **65 namespaces** (**~2,050 definiciones** en `catalogo.yml`, **>6,300 archivos**) importados en `raw/disenos_importados/` para elevar la calidad, limpieza y rendimiento de los diseños propios de **ThunderMC** (1.21.11).

---

## 1. Arquitectura de Furniture (Cero ArmorStands)

Todos los muebles y decoraciones modernos del catálogo (`elitecreatures`, `ero_medival_furniture`, `champpy_harbor`, `lzfurniture`, `realms_village_1/2`, `saloon_furniture`, `summer_furnitures`) siguen este estándar en ItemsAdder:

1. **Entidad `item_display` (`gravity: false`, `solid: false`):** Evita la sobrecarga de ticks/entidades de los `ArmorStand` clásicos.
2. **Hitbox exacta calculada al bounding-box real:** Cada mueble define `hitbox: {width, height, length}` ajustada a su geometría en bloques (ej. `width: 1.125, height: 0.975, length: 1.3373`).
3. **Transformación uniforme:** `display_transformation: { transform: NONE, translation: { y: 0.5000 } }`.
4. **Presupuesto de geometría optimizado para FPS:**
   - **Furniture ligero (`lzfurniture`, `realms_village_1/2`):** `6.5`–`10.8` cubos (`elements`) de media.
   - **Furniture detallado (`elitecreatures`, `champpy_harbor`, `summer_furnitures`, `saloon_furniture`):** `14.8`–`23.2` cubos de media.
   - **Cuadros / pinturas (`autumn_paintings2024`, `painting_decoration_v1`, `spring_paintings`, `summer_paintings2024`):** `1.0` cubo exacto por modelo.

---

## 2. Optimización de Texturas y Atlas Compartidos

### Patrón A: Atlas Único de Set (`plny_*`)
Los paquetes `plny_christmas_2026_set`, `plny_aurion_set`, `plny_invictus_set`, `plny_beach_summer_set` y `plny_pinata_party_set` logran **36 modelos** usando únicamente **8–9 archivos PNG** en total:
- Todas las armas, herramientas, arcos (`bow_0..2`), ballestas (`crossbow_0..2`), escudo y cofre comparten **un único atlas de textura**.
- **Beneficio:** Reduce drásticamente el consumo de VRAM del cliente y el tiempo de carga del Resource Pack (`iazip`), manteniendo **coherencia cromática absoluta** entre todas las piezas del set.

### Patrón B: Separación de Capa Estática + Capa Animada (`nazgul_weaponry_vol_3..7`)
En lugar de animar una textura gigante de `64x64` con 10 frames, los modelos como `nazgul_weaponry_vol_7/amethyst_axe.json` dividen sus texturas en:
- `#0` (`amethyst_axe.png`): Cuerpo metálico/empuñadura **estático**.
- `#1` (`amethyst_axe_anim.png` + `.mcmeta`): **Solo** las gemas, runas o filos emisivos animados en tiras pequeñas.
- `#2` (`amethyst_axe_anim1.png` + `.mcmeta`): Segunda fase o velocidad de pulso independiente.

---

## 3. Presupuestos Geométricos por Categoría (Métricas Reales)

| Categoría | Referencias Analizadas | Media de Cubos (`elements`) | Máximo Observado | Texturas / Animaciones |
| :--- | :--- | :---: | :---: | :--- |
| **Armas ligeras / optimizadas** | `tugkandeman_weaponry_vol2..4`, `emberedweaponry1` | `6.4` – `18.3` | `9` – `49` | `32x32` / `64x64`, animaciones selectivas (`8`–`11`) |
| **Armas alta gama / animadas** | `mates_weaponry_vol1`, `nazgul_weaponry_vol_3..7` | `19.7` – `56.8` | `29` – `114` | `32x32` + capas `_anim` (`10`–`20` `.mcmeta`) |
| **Sets RPG (Casco/Armas/Tools)** | `evergreenset`, `azureset`, `merry_christmasset`, `heavenset`, `arcanistset` | `36.2` – `58.1` | `55` – `109` | `equipment/*.json` (`humanoid` + `humanoid_leggings`) |
| **Sets RPG Ultra-Detalle** | `necros_set`, `plny_christmas_2026_set`, `plny_invictus_set`, `plny_aurion_set` | `76.5` – `112.1` | `102` – `173` | `plny_*`: atlas único (8–9 PNGs para 36 modelos) |
| **Furniture / Decoración** | `lzfurniture`, `realms_village_1/2`, `ero_medival_furniture`, `elitecreatures` | `6.5` – `23.2` | `21` – `176` | Cero ArmorStands (`item_display` + hitbox exacta) |
| **Consumibles / Comida** | `food`, `food2` | `6.3` – `8.1` | `37` – `46` | Modelos simples 2D/3D de bajo coste |

---

## 4. Armaduras en 1.21.11 (`equipment/*.json`)

Todos los sets RPG del catálogo (`arcanistset`, `azureset`, `darkwitherset`, `demon_edgeset`, `discordnitroset`, `ender_dragonset`, `evergreenset`, `heavenset`, `infernoset`, `littledragonset`, `merry_christmasset`, `mysticcyanset`, `necros_set`, `plny_*`, `thunderboltset`, `valentineset`) implementan:
- `assets/<ns>/equipment/<armor_id>.json` con capas `humanoid` y `humanoid_leggings`.
- Modelos `item` completos en `display` (`thirdperson_righthand`, `thirdperson_lefthand`, `firstperson_righthand`, `firstperson_lefthand`, `ground`, `gui`, `fixed`) para cada pieza/herramienta acompañante.

---

## 5. Checklist de Diseño Propio ThunderMC (Reglas Aplicables)

1. **No sobre-geometrizar:** Armas entre `12`–`30` cubos; furniture estándar entre `8`–`25` cubos; reservar `60+` cubos únicamente para piezas centrales o jefes.
2. **Animar por capas separadas:** Nunca animar un atlas completo si solo brilla una gema o runa; usar `#0` estático + `#1` animado (`.mcmeta` con `frametime: 2..4` e `interpolate: true`).
3. **Atlas compartido por set:** Cuando se diseña una familia (ej. set Navidad + herramientas + llaves), agrupar texturas en un atlas único para minimizar VRAM y colisiones.
4. **Paleta Hue-Shifted y limpia:** Evitar contornos negros/oscuros duros y patrones de ajedrez (`(x+y)%2`); usar 3–4 valores armónicos con desplazamiento cálido en luces y frío/cálido rico en sombras.
5. **Furniture siempre con `item_display`:** Nunca `armor_stand`; definir `hitbox` exacta y `translation.y: 0.5000`.

## Enlaces Relacionados
- **[[wiki/concepts/estandar-calidades-items|Estándar Oficial de Calidades]]**
- **[[wiki/entities/thundermc/ecosistema-plugins|Ecosistema Plugins ThunderMC]]**
- **[[creator/output/NaviFinal/|Set Navideño Principal (NaviFinal)]]**

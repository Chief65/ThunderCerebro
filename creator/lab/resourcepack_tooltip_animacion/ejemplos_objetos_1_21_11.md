# Prototipo: Tooltip de Navidad + Animación de Calidades (Minecraft 1.21.11)

Carpeta contenedora: `creator/lab/resourcepack_tooltip_animacion/`
Resource Pack listo para probar en cliente: `ThunderMC_Tooltip_Navidad_Proto.zip`

---

## Tabla de Colores Marcadores (Core Shader `rendertype_text`)

El shader intercepta exclusivamente estos 6 colores RGB exactos (y su sombra automática al 25%) sin afectar al resto del texto del juego:

| Calidad | Color Marcador | Efecto Animado en Cliente Java |
| :--- | :--- | :--- |
| **SUPER** | `#FE0001` | Onda verde esmeralda (`#4BFD00` ↔ `#3CDB10`) + brillo |
| **RARA** | `#FE0002` | Onda azul hielo (`#008DFF` ↔ `#1DC8FF`) + destello glaciar |
| **EPICA** | `#FE0003` | Pulso púrpura arcano (`#A84EDE` ↔ `#732AE2`) |
| **MITICA** | `#FE0004` | Carmesí intenso (`#B01111`) con latido de brasa |
| **DIVINA** | `#FE0005` | Oro solar (`#FD9A00` ↔ `#EFFF00`) + shimmer blanco dorado |
| **LIMITED** | `#FE0006` | Espectro prismático fluido + destello estelar |

> **Nota sobre Bedrock (Geyser):** Bedrock no ejecuta Core Shaders ni `tooltip_style`. En Bedrock, `#FE0001`–`#FE0006` se verán en rojo/magenta sólido. Para producción crossplay se recomienda que un plugin envíe el color estándar estático a Bedrock y el marcador animado a Java.

---

## Objetos de Ejemplo para Probar en Juego (Minecraft 1.21.11)

### 1. Espada Navideña **LIMITED** (con Tooltip Navidad + Lore animado `#FE0006`)
```mcfunction
/give @p diamond_sword[minecraft:tooltip_style="thundermc:navidad",minecraft:custom_name={text:"Filo de Escarcha Invernal",color:"#5489FF",bold:true,italic:false},minecraft:lore=[[{text:" ",italic:false},{text:"⁂ ",color:"dark_gray",italic:false},{text:"¡LIMITED! ",color:"#FE0006",bold:true,italic:false},{text:"⭐⭐⭐⭐⭐",color:"#FFD031",strikethrough:true,italic:false}],{text:""},{text:" Hoja forjada en el Solsticio de ThunderMC.",color:"gray",italic:false},{text:" +12 Daño de Ataque",color:"#3CDB10",italic:false}]]
```

### 2. Arco Navideño **DIVINA** (con Tooltip Navidad + Lore animado `#FE0005`)
```mcfunction
/give @p bow[minecraft:tooltip_style="thundermc:navidad",minecraft:custom_name={text:"Arco del Trineo Astral",color:"#EFFF00",bold:true,italic:false},minecraft:lore=[[{text:" ",italic:false},{text:"⁂ ",color:"dark_gray",italic:false},{text:"DIVINA ",color:"#FE0005",bold:true,italic:false},{text:"⭐⭐⭐⭐⭐",color:"yellow",italic:false}],{text:""},{text:" Dispara flechas envueltas en polvo estelar.",color:"gray",italic:false},{text:" Edición Evento Navidad",color:"#1DC8FF",italic:false}]]
```

### 3. Pico Navideño **MITICA** (con Tooltip Navidad + Lore animado `#FE0004`)
```mcfunction
/give @p netherite_pickaxe[minecraft:tooltip_style="thundermc:navidad",minecraft:custom_name={text:"Pico Rompe-Hielo",color:"#D02626",bold:true,italic:false},minecraft:lore=[[{text:" ",italic:false},{text:"⁂ ",color:"dark_gray",italic:false},{text:"MITICA ",color:"#FE0004",bold:true,italic:false},{text:"⭐⭐⭐⭐",color:"yellow",italic:false},{text:"⭐",color:"gray",italic:false}],{text:""},{text:" Rompe bloques congelados al instante.",color:"gray",italic:false}]]
```

### 4. Llave de Cofre **SUPER** (con Tooltip Navidad + Lore animado `#FE0001`)
```mcfunction
/give @p tripwire_hook[minecraft:tooltip_style="thundermc:navidad",minecraft:custom_name={text:"Llave Regalo de Navidad",color:"#3CDB10",bold:true,italic:false},minecraft:lore=[[{text:" ",italic:false},{text:"⁂ ",color:"dark_gray",italic:false},{text:"SUPER ",color:"#FE0001",bold:true,italic:false},{text:"⭐",color:"yellow",italic:false},{text:"⭐⭐⭐⭐",color:"gray",italic:false}],{text:""},{text:" Úsala en /warp cajas para abrir el cofre festivo.",color:"gray",italic:false}]]
```

---

## Formato MiniMessage / ItemEdit (Para uso manual en plugins)
En plugins compatibles con Adventure / MiniMessage (Paper 1.21.11), basta con usar el color marcador en la etiqueta de calidad:
```text
 <!i><dark_gray>⁂ <bold><#FE0005>DIVINA</bold> <yellow>⭐⭐⭐⭐⭐
```
*(Y en `ItemEdit` / `ExecutableItems`, aplicar el componente `tooltip_style: thundermc:navidad` al ítem).*

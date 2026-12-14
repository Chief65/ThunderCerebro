# Estándar Oficial de Calidades, Colores, Small Caps e Iconos — ThunderMC

---

## 1. Escala Oficial de Calidades (Inmutable)

Cada calidad usa el símbolo `&8⁂`, nombre en gradiente hexadecimal en negrita y barra de 5 estrellas (`&e⭐` activas, `&7⭐` inactivas). **Siempre lleva 1 espacio inicial en el lore (`' &8⁂ ...'`).**

### 1. SUPER (1 Estrella) — Último HEX: `&#3CDB10`
- **Formato `&`/`&#` (ExecutableItems / Legacy-Hex):**
  ```text
   &8⁂ &#4BFD00&lS&#47F504&lU&#44EC08&lP&#40E40C&lE&#3CDB10&lR &e⭐&7⭐⭐⭐⭐
  ```
- **Hex por letra:** `S:#4BFD00`, `U:#47F504`, `P:#44EC08`, `E:#40E40C`, `R:#3CDB10`

### 2. RARA (2 Estrellas) — Último HEX: `&#1DC8FF`
- **Formato `&`/`&#`:**
  ```text
   &8⁂ &#008DFF&lR&#0AA1FF&lA&#13B4FF&lR&#1DC8FF&lA &e⭐⭐&7⭐⭐⭐
  ```
- **Hex por letra:** `R:#008DFF`, `A:#0AA1FF`, `R:#13B4FF`, `A:#1DC8FF`

### 3. EPICA (3 Estrellas) — Último HEX: `&#732AE2`
- **Formato `&`/`&#`:**
  ```text
   &8⁂ &#A84EDE&lE&#9B45DF&lP&#8E3CE0&lI&#8033E1&lC&#732AE2&lA &e⭐⭐⭐&7⭐⭐
  ```
- **Hex por letra:** `E:#A84EDE`, `P:#9B45DF`, `I:#8E3CE0`, `C:#8033E1`, `A:#732AE2`

### 4. MITICA (4 Estrellas) — Último HEX: `&#D02626`
- **Formato `&`/`&#`:**
  ```text
   &8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐
  ```
- **Hex por letra:** `M:#B01111`, `I:#B61515`, `T:#BD1919`, `I:#C31E1E`, `C:#CA2222`, `A:#D02626`

### 5. DIVINA (5 Estrellas) — Último HEX: `&#EFFF00`
- **Formato `&`/`&#`:**
  ```text
   &8⁂ &#FD9A00&lD&#FAAE00&lI&#F7C200&lV&#F5D700&lI&#F2EB00&lN&#EFFF00&lA &e⭐⭐⭐⭐⭐
  ```
- **Hex por letra:** `D:#FD9A00`, `I:#FAAE00`, `V:#F7C200`, `I:#F5D700`, `N:#F2EB00`, `A:#EFFF00`

### 6. LIMITED (Edición Especial / Jackpot) — Último HEX: `&#5489FF`
- **Formato `&`/`&#`:**
  ```text
   &8⁂ &#FF4B4B&l¡&#FF8B2D&lL&#FFD031&lI&#DCFF39&lM&#A5FF3F&lI&#6DFF45&lT&#3BFFC7&lE&#58D0FF&lD&#5489FF&l! &#FD9A00&m⭐&#FAB300&m⭐&#F6CD00&m⭐&#F3E600&m⭐&#EFFF00&m⭐
  ```
- **Hex por letra:** `¡:#FF4B4B`, `L:#FF8B2D`, `I:#FFD031`, `M:#DCFF39`, `I:#A5FF3F`, `T:#6DFF45`, `E:#3BFFC7`, `D:#58D0FF`, `!:#5489FF`
- **Estrellas tachadas (`strikethrough`):** `#FD9A00`, `#FAB300`, `#F6CD00`, `#F3E600`, `#EFFF00`

---

## 2. Paletas Temáticas de Eventos Reales

### Halloween 2026
- **Emoji:** `🎃`
- **Título / Gradiente:** Naranja calabaza `&#FF6A00` → `&#FF7600` → `&#FF8200` → `&#FF8C00` (ej. `&#FF6A00🎃 &#FF6A00&lE...`)
- **Subtítulo de colección (línea 1):** `&8ʜᴀʟʟᴏᴡᴇᴇɴ 2026` o `&8ꜱᴇᴛ ʜᴀʟʟᴏᴡᴇᴇɴ 2026`
- **Acentos:** `&6` (dorado), `&e` (amarillo para comandos `/halloweenmarket`), `&a` (verde para sufijos como `&aꜰʀᴀɢ`)

### Navidad 2026
- **Emoji:** `🎄`
- **Título bicolor + tier:**
  - `🎄 ` en `#00E639` (`italic: false`)
  - Prefijo `Navi` en `#00EB3B` (`bold: true`)
  - Pieza (`Casco `, `Pechera `, `Espada `, etc.) en `#FF1424` (`bold: true`)
  - Número de tier (`1`..`5`) en `#FFD500` (`bold: true`)
- **Subtítulo de colección (línea 1):** `ꜱᴇᴛ ɴᴀᴠɪᴅᴀᴅ 2026` (`dark_gray`, `italic: false`)
- **Tooltip Style (Resource Pack):** `minecraft:tooltip_style="thundermc:navidad"`

### Paleta General UI ThunderMC
- **Amarillo Thunder:** `&#FEEB00`
- **Verde Dinero/Esmeralda:** `&#59E91F`
- **Azul Almas/Zafiro:** `&#34B0F3`
- **Rojo Alerta/Cancelar:** `&#FF0000` / `&#EB1717`
- **Verde Confirmar:** `&#00FC00`

---

## 3. Estructura Canónica del Lore

### A. Equipamiento / Armas / Herramientas (Estilo Navidad 2026)
```text
ꜱᴇᴛ <EVENTO> <AÑO>           (dark_gray)

 <Encantamiento 1>           (gray, sangría 1 espacio)
 <Encantamiento 2>           (gray, sangría 1 espacio)

 ᴀᴛʀɪʙᴜᴛᴏꜱ                   (dark_gray, sangría 1 espacio)
 Ataque: +0.2                (gray, sangría 1 espacio)
 Vida Extra: +1❤             (gray, sangría 1 espacio)
 Vel. Ataque: +1.5%          (gray, sangría 1 espacio)
 Quemadura: -5%              (gray, sangría 1 espacio)
 Grado: Netherite            (gray, sangría 1 espacio)

 ⁂ <CALIDAD> <ESTRELLAS>     (sangría 1 espacio)
```

### B. Consumibles / Monedas / Tags (Estilo Halloween 2026)
```text
&8ʜᴀʟʟᴏᴡᴇᴇɴ 2026

 &7Descripción breve línea 1
 &7descripción breve línea 2.

 &8● &fCampo: &6ᴠᴀʟᴏʀ         (o: &7ᴛʀᴀᴅᴇᴀʟᴏ / &e/comando)
 &7(ᴘᴇʀᴍᴀɴᴇɴᴛᴇ)

 &8⁂ <CALIDAD> <ESTRELLAS>

&7▶ ᴄʟɪᴄᴋ ᴅᴇʀ - ʀᴇᴄʟᴀᴍᴀʀ     (solo si tiene acción al clic)
```

---

## 4. Tabla de Conversión Small Caps

```text
a->ᴀ  b->ʙ  c->ᴄ  d->ᴅ  e->ᴇ  f->ꜰ  g->ɢ  h->ʜ  i->ɪ
j->ᴊ  k->ᴋ  l->ʟ  m->ᴍ  n->ɴ  o->ᴏ  p->ᴘ  q->ǫ  r->ʀ
s->ꜱ  t->ᴛ  u->ᴜ  v->ᴠ  w->ᴡ  x->x  y->ʏ  z->ᴢ
```

---

## 5. Iconos Seguros Java & Bedrock (GeyserMC)

- **Navegación / CTA:** `▶` (U+25B6), `»` (U+00BB), `«` (U+00AB), `•` (U+2022), `●` (U+25CF)
- **Prestigio / Calidad:** `⁂` (U+2042), `✦` (U+2726), `★` (U+2605), `⭐`
- **Combate / Estado:** `⚔`, `🛡`, `⚓`, `☠`, `✔`, `✘`, `⚠`, `❤`
- **Eventos / Objetos:** `🎃`, `🎄`, `👑`, `💎`, `⚡`, `⏳`, `📦`

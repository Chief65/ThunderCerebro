# Guía de Integración en Tebex — Visor 3D Interactivo (`ThunderPets`)

Documento técnico para integrar el visor WebGL 3D de mascotas de **ThunderMC** dentro de la tienda **Tebex** (y fallback en WebP animado).

---

## 1. Arquitectura de Archivos (Estáticos)

El visor es 100% estático (HTML + JS + JSON + PNG). No requiere backend ni conexión con el servidor de Minecraft.

```text
viewer_3d/
├── index.html                    # Visor Three.js (ES Modules, OrbitControls, 60 FPS)
├── pets.json                     # Manifiesto generado desde config.yml del plugin
└── assets/
    ├── particles/
    │   └── generic_0..7.png      # Sprites vanilla exactos de Mojang (1.21.4)
    ├── calabaza_flotante_head.png / _armor.png / _item.png
    ├── mini_guerrero_head.png / _armor.png / _item.png
    ├── ghostface_head.png / _armor.png / _item.png
    └── michael_myers_head.png / _armor.png / _item.png
```

**Requisito de hosting:** Subir el contenido de `viewer_3d/` a cualquier hosting estático con **HTTPS** (GitHub Pages, Cloudflare Pages, Vercel o subdominio propio, ej. `https://pets.thundermc.es/`). No usar `http://` ni `file://` para evitar bloqueos de *Mixed Content* y CORS dentro de Tebex.

---

## 2. IDs de Mascotas y Parámetros URL

| ID (`?pet=`) | Nombre en Tienda | Notas |
| :--- | :--- | :--- |
| `calabaza_flotante` | Jack | Calabaza flotante + `NETHERITE_HOE` + partículas `DUST` `#FF6600` |
| `mini_guerrero` | Mini Guerrero | Soporta `?skin=NickMC` dinámico (por defecto usa skin Steve) |
| `ghostface` | Ghostface | Túnica negra + `IRON_SWORD` + partículas `SMOKE` |
| `michael_myers` | Michael Myers | Mono azul `#1B263B` + `IRON_SWORD` + partículas `DUST` `#7A99AC` |

### Parámetros Query Soportados por `index.html`:
* `pet=<id>`: Mascota a cargar (obligatorio en `<iframe>`).
* `embed=1`: Activa modo embebido para Tebex (fondo 100% transparente, oculta pestañas selectoras y desactiva zoom por rueda para no secuestrar el scroll de la página).
* `hud=0`: *(Opcional)* Oculta el botón `⟳ 360°` y el texto inferior para un lienzo totalmente limpio.
* `autorotate=0`: *(Opcional)* Desactiva la rotación automática inicial.
* `zoom=1`: *(Opcional)* Reactiva el zoom con rueda del ratón en modo `embed=1`.
* `skin=<NickMC>`: *(Solo `mini_guerrero`)* Carga la skin del jugador vía `mc-heads.net/skin/<NickMC>`.

---

## 3. Integración en Tebex

### Opción A: En el Template Editor (Twig) de Tebex — **Recomendada**
El editor WYSIWYG de descripciones de paquetes en Tebex suele sanitizar (eliminar) etiquetas `<iframe>` o `<script>` según el plan/tema. Si tienes acceso al **Template Editor** (`package.html` o equivalente), inserta el `<iframe>` directamente en la plantilla mapeando el ID del paquete o un atributo:

```html
{# Ejemplo en Twig (package.html) #}
{% set pet_map = {
  'ID_PAQUETE_JACK': 'calabaza_flotante',
  'ID_PAQUETE_GUERRERO': 'mini_guerrero',
  'ID_PAQUETE_GHOSTFACE': 'ghostface',
  'ID_PAQUETE_MYERS': 'michael_myers'
} %}

{% if pet_map[package.id] is defined %}
  <div class="thunderpet-3d-wrapper" style="width:100%; height:360px; position:relative;">
    <iframe
      src="https://TU-DOMINIO-HTTPS/?pet={{ pet_map[package.id] }}&embed=1"
      title="Vista 3D de Mascota"
      width="100%"
      height="360"
      frameborder="0"
      allowtransparency="true"
      loading="lazy"
      style="background: transparent; border: 0; display: block;">
    </iframe>
  </div>
{% endif %}
```

### Opción B: En la descripción HTML del paquete (si el tema no sanitiza `<iframe>`)
```html
<iframe src="https://TU-DOMINIO-HTTPS/?pet=calabaza_flotante&embed=1"
        width="100%" height="360" frameborder="0"
        allowtransparency="true" style="background: transparent; border: 0;"></iframe>
```

### Fallback (Imagen principal de tarjeta de producto)
En la **imagen principal del paquete** (tarjetas de categoría/listado donde no cabe un `<iframe>`), usar los **WebP animados transparentes** generados en `creator/output/renders/pets/<pet_id>.webp` (`512×512`, bucle continuo).

---

## 4. Regeneración ante Nuevas Mascotas

Si se añaden o editan mascotas en `creator/lab/thunderpets/src/main/resources/config.yml`, ejecutar:

```powershell
# Actualizar visor 3D (pets.json + assets/)
python creator/lab/thunderpets/viewer_3d/export_viewer.py

# Actualizar WebP animados de fallback
python creator/lab/thunderpets/render_pets/render_pets.py --size 512 --fps 24
```

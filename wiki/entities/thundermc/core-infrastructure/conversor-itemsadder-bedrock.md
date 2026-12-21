# Conversor ItemsAdder (Java 1.21.11) → Bedrock Edition (.mcpack + Geyser)

## 1. Contexto y Diagnóstico del Entorno (2026-12-04)
Al inspeccionar el servidor **Pruebas (`274758bd`)** y el **Proxy Velocity (`5db0bd79`)** vía SFTP:
- **Pruebas (`274758bd`)**:
  - Opera con **ItemsAdder `4.0.18`** (`plugins/ItemsAdder/output/generated.zip`, `storage/items_ids_cache.yml`) y **ModelEngine `R4.2.0`** (`plugins/ModelEngine/blueprints/`).
  - `real_blocks_*_ids_cache.yml` están en `0` bytes (sin bloques custom reales); el contenido activo son ítems 2D/3D, herramientas, cosméticos/sombreros, muebles como ítems y armaduras (`christmas_set`, `christmas_progression`, `cubees`).
  - ItemsAdder `4.0.18` ofusca rutas de texturas mediante alias `ia:XX` mapeados en `assets/minecraft/atlases/blocks.json` y `ia_overlay_modern_atlas/assets/minecraft/atlases/items.json`.
- **Proxy Velocity (`5db0bd79`)**:
  - **Geyser-Velocity** tiene `plugins/Geyser-Velocity/packs/` vacío y `custom_mappings/` solo con `migrated-custom-skulls.json`.
  - Tiene instalada la extensión **`UnisonGeyser-0.13.41-release.jar`** (`extensions/unison/`), pero `custom-items-report.txt` reporta `18 items, 0 blocks, 0 item models` porque no hay plugin backend de Unison en Pruebas y `server-pack.sources` está comentado.

---

## 2. Solución Implementada
Conversor autónomo en Python que toma `generated.zip` + `items_ids_cache.yml` y genera un `.mcpack` de Bedrock y los `custom_mappings` de Geyser.

- **Carpeta del conversor**: [`creator/lab/bedrock_converter/`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/lab/bedrock_converter)
  - Script principal: [`ia_to_bedrock.py`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/lab/bedrock_converter/ia_to_bedrock.py)
- **Carpeta de entregables**: [`creator/output/bedrock_converter/`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/output/bedrock_converter)
  - Pack Bedrock: [`ThunderPruebas_Bedrock.mcpack`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/output/bedrock_converter/ThunderPruebas_Bedrock.mcpack)
  - Mapeos Geyser: [`custom_mappings/thunder_itemsadder.json`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/output/bedrock_converter/custom_mappings/thunder_itemsadder.json)
  - Auditoría: [`conversion_report.json`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/output/bedrock_converter/conversion_report.json)

### Capacidades Técnicas
1. Resolución de herencia `parent` y traducción automática de alias `ia:XX` desde `atlases/*.json` y `ia_overlay_1_21_4_plus/assets/*/items/ia_auto/*.json`.
2. Conversión de geometría Java (`elements` `[0..16]`) a Bedrock `geometry.json` (`1.12.0`), con traslación centrada, conversión de rotaciones por cubo a *bones* con `pivot` recalculado y expansión de caras planas (`0` → `0.02`) para evitar *z-fighting* en RenderDragon.
3. Consolidación de múltiples texturas por modelo en un **atlas PNG** con remapeo de UVs.
4. Generación de `attachables` y `animations` desde `display` (`thirdperson_righthand`, `firstperson_righthand`) y marcado `hat: true` cuando existe `display.head`.
5. Renderizado automático de **iconos 2D isométricos (`64x64`)** para que los modelos 3D tengan icono visible en inventario/hotbar de Bedrock.

---

## 3. Resultados Verificados (Pruebas)
- **Ítems convertidos**: **89** (**50 modelos 3D** + **39 ítems 2D**).
- **Pendiente de decisión antes de desplegar**: No se ha subido al Proxy Velocity (`5db0bd79`) porque es compartido con **Survival** y ya corre `UnisonGeyser`; requiere confirmación explícita del Sr Ramos para evitar colisiones de `custom_model_data` o conflicto con `UnisonGeyser`.
- **Limitaciones conocidas**: Modelos de `ModelEngine` (entidades animadas) están excluidos; 2 ítems (`navicasco5`, `christmas_nivel_1_helmet`) sin textura resuelta; armaduras equipadas en cuerpo requieren mapeo específico de armadura o `UnisonGeyser` `shader-armor`.

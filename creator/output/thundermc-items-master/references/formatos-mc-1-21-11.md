# Formatos Técnicos de Implementación — Minecraft 1.21.11

---

## 1. Data Components 1.21.11 (`minecraft:give`)

Usado en sets de armadura, armas y herramientas progresivas (ej. Navidad 2026).

### Componentes clave:
- `minecraft:custom_name={"text":"","extra":[...]}` — Cada segmento con `"italic":false`.
- `minecraft:lore=[...]` — Cada línea con `"italic":false`. Líneas vacías como `""`.
- `minecraft:enchantments={"minecraft:protection":4,...}`
- `minecraft:attribute_modifiers=[{type:"minecraft:armor",id:"minecraft:<uuid5>",amount:3.0d,operation:"add_value",slot:"head"}, ...]`
  - Usar UUIDs determinísticos (`uuid.uuid5(uuid.NAMESPACE_DNS, f"thundermc.{item_id}.{attr}.{slot}")`) para evitar colisiones entre piezas.
  - En armas (`mainhand`), incluir los modificadores base de la herramienta (`base_attack_damage`, `base_attack_speed`) más el bonus custom para no sobrescribir el daño base vanilla.
- `minecraft:max_damage=<int>` — Durabilidad custom por tier.
- `minecraft:dyed_color=<int>` — Color decimal RGB para armaduras de cuero teñidas (`(R << 16) + (G << 8) + B`).
- `minecraft:trim={material:"minecraft:quartz",pattern:"minecraft:host"}` — Armor Trim visual.
- `minecraft:damage_resistant={types:"#minecraft:is_fire"}` — Resistencia al fuego/lava (Grado Netherite).
- `minecraft:tooltip_style="thundermc:navidad"` — Estilo de borde de tooltip del Resource Pack (opcional).
- `minecraft:tooltip_display={hidden_components:["minecraft:dyed_color","minecraft:trim","minecraft:enchantments","minecraft:attribute_modifiers"]}` — Oculta los bloques vanilla para mostrar únicamente el lore custom.

---

## 2. ExecutableItems (EI v7.26+ / SCore v5.26+)

Usado para ítems con activadores, consumibles, tags, monedas de evento, tótems y escudos especiales.

### Plantilla Base Segura (1.21.11):
```yaml
name: '&#FF6A00🎃 &#FF6A00&lN&#FF7600&lo&#FF8200&lm&#FF8C00&lb&#FF8200&lr&#FF7600&le'
lore:
- '&8ʜᴀʟʟᴏᴡᴇᴇɴ 2026'
- ''
- ' &7Descripción del ítem.'
- ''
- ' &8⁂ &#B01111&lM&#B61515&lI&#BD1919&lT&#C31E1E&lI&#CA2222&lC&#D02626&lA &e⭐⭐⭐⭐&7⭐'
- ''
- '&7▶ ᴄʟɪᴄᴋ ᴅᴇʀ - ᴜꜱᴀʀ'
material: NAME_TAG
glow: true
disableStack: false
keepItemOnDeath: false
canBeUsedOnlyByTheOwner: false
storeItemInfo: false
unbreakable: false
usage: 1               # 1 consumible, 0 informativo sin gasto, -1 infinito
usageLimit: -1
hiders:
  hideEnchantments: true
  hideUnbreakable: true
  hideAttributes: true
  hidePotionEffects: true
  hideAdditionalTooltip: true
  hideTooltip: false
  hideUsage: true
restrictions:
  cancel-item-place: true
  cancel-item-craft: true
  cancel-anvil: true
  cancel-brewing: true
  locked-in-inventory: false
activators:
  activator1:
    name: '&6Activar'
    option: PLAYER_RIGHT_CLICK
    typeTarget: NO_TYPE_TARGET
    usageModification: -1
    cancelEvent: true
    noActivatorRunIfTheEventIsCancelled: true
    cooldownFeatures:
      cooldown: 3
      displayCooldownMessage: true
      cancelEventIfInCooldown: true
    detailedSlots:
    - -1
    - 40
    playerCommands:
    - 'execute at %player% run playsound minecraft:block.note_block.pling master %player% ~ ~ ~ 0.9 1.6'
    - 'SEND_MESSAGE &a¡Activado!'
```

### Comandos Nativos SCore útiles:
- `DELAY_TICK <n>`: Espera `n` ticks (20 ticks = 1 segundo) antes de la siguiente línea.
- `SET_HEALTH <n>`: Fija vida (1 corazón = 2).
- `TOTEM_ANIMATION`: Dispara animación de tótem vanilla.
- `PARTICLE <TIPO> <cantidad> <dx> <dy>`: Ej. `PARTICLE FIREWORK 40 0.5 0.5`.
- `SEND_MESSAGE <texto>`: Envía mensaje directo al jugador.
- `RANDOM RUN: <n> ... RANDOM END`: Ejecución aleatoria ponderada.

---

## 3. ItemsAdder / Equipment 1.21.11

Para armaduras con textura 3D/2D propia en `equipment`:
```yaml
info:
  namespace: christmas_progression
equipments:
  christmas_nivel_1:
    type: armor
    layer_1: armor/christmas_nivel_1/layer_1
    layer_2: armor/christmas_nivel_1/layer_2
items:
  christmas_nivel_1_helmet:
    name: Casco Christmas 1
    permission: christmas_nivel_1
    material: IRON_HELMET
    graphics:
      model: item/christmas_nivel_1/helmet
    durability:
      max_durability: 275
    equipment:
      id: christmas_progression:christmas_nivel_1
```
Nota: En 1.21.11 los sets RPG también implementan `assets/<ns>/equipment/<armor_id>.json` con capas `humanoid` y `humanoid_leggings`.

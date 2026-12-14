# Red Teaming, Seguridad y Balance de Ítems — ThunderMC

Checklist obligatorio antes de pasar cualquier ítem custom a producción (Survival).

---

## 1. Anti-Falsificación y Anti-Dupes

1. **Prohibido validar por `display_name` o Lore**: Un jugador puede renombrar ítems en yunques o copiar textos. Toda validación de ítems especiales (runas, monedas, llaves, server items) debe hacerse por **PDC / NBT persistente** (ej. `executableitems:ei-id` o `CustomModelData` + clave PDC propia).
2. **Restricciones obligatorias en ítems de evento/consumibles**:
   ```yaml
   restrictions:
     cancel-item-place: true
     cancel-item-craft: true
     cancel-anvil: true
     cancel-brewing: true
   ```
   Evita que una cabeza custom se coloque en el suelo (perdiendo su NBT/PDC), se use en crafteos vanilla o se renombre/repare en yunque.
3. **Transacciones atómicas en consumibles**: Consumir el ítem (`usageModification: -1`) antes o atómicamente con la entrega de la recompensa; nunca depender de GUIs no atómicas.

---

## 2. Los 4 Fixes Obligatorios de Escudos / Tótems (`PLAYER_BEFORE_DEATH`)

Si diseñas un escudo o tótem salvavidas en ExecutableItems:
1. **Muerte instantánea post-rescate**: No dejar al jugador a 1 corazón. Aplicar:
   ```yaml
   - TOTEM_ANIMATION
   - SET_HEALTH 6
   - "minecraft:effect give %player% minecraft:resistance 5 4"
   - "minecraft:effect give %player% minecraft:regeneration 45 1"
   - "minecraft:effect give %player% minecraft:absorption 5 1"
   - "minecraft:effect give %player% minecraft:fire_resistance 80 0"
   ```
2. **Consumo en Safezones / WorldGuard**: Activar `noActivatorRunIfTheEventIsCancelled: true` para que no se gaste si otro plugin ya canceló el daño.
3. **Activación en Offhand**: Incluir `detailedSlots: [-1, 40]` para que funcione tanto en mano principal como secundaria.
4. **Conflicto de bloqueo vanilla (en `SHIELD`)**: Configurar `blockAttacksFeatures.enable: false` si interfiere con el rescate.

---

## 3. Balance Económico y PvP (Dual-Stat Balancing)

1. **Cap PvP vs PvE**: Evitar armaduras donadoras o de evento que vuelvan al jugador inmortal en PvP vanilla. Mantener stats base equivalentes a Netherite Protección IV en PvP y escalar el poder mediante bonificaciones orientadas a PvE/Bosses o incrementos controlados (ej. +0.2 a +1.0 daño por pieza, +1 a +5❤).
2. **Llaves y Monedas de Temporada**: Evaluar si deben ser *soulbound* o no transferibles para evitar granjas con multicuentas.
3. **Rendimiento (MSPT)**: Evitar activadores `WALK` o `LOOP` de alta frecuencia en ítems masivos; preferir eventos discretos (`PLAYER_RIGHT_CLICK`, `PLAYER_HIT_PLAYER`, `PLAYER_BEFORE_DEATH`).

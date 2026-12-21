package com.thundermc.shields;

import com.thundermc.shields.hooks.WorldGuardHook;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class ThunderShields extends JavaPlugin implements Listener, TabExecutor {
    private static final NamespacedKey EI_ID = new NamespacedKey("executableitems", "ei-id");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer LEGACY_SECTION = LegacyComponentSerializer.legacySection();

    private NamespacedKey ownedId;
    private NamespacedKey totemDisabledKey;
    private final Map<EntityResurrectEvent, Candidate> pending = new IdentityHashMap<>();
    private final Set<String> allowed = Set.of("escudoigneo", "escudoviviente", "escudoreyvital", "totemturco");

    record Candidate(EquipmentSlot slot, String family, ItemStack snapshot) {}

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ownedId = new NamespacedKey(this, "shield-family");
        totemDisabledKey = new NamespacedKey(this, "totem-disabled");
        getServer().getPluginManager().registerEvents(this, this);
        var cmd = Objects.requireNonNull(getCommand("thundershields"));
        cmd.setExecutor(this);
        cmd.setTabCompleter(this);
        getLogger().info("ThunderShields v" + getDescription().getVersion() + " habilitado (toggle Shift+Click activo).");
    }

    @Override
    public void onDisable() {
        pending.clear();
    }

    private String getFamily(ItemStack item) {
        if (item == null || item.getType() != Material.SHIELD || !item.hasItemMeta()) return null;
        PersistentDataContainer data = item.getItemMeta().getPersistentDataContainer();
        String id = data.get(ownedId, PersistentDataType.STRING);
        if (id != null && allowed.contains(id)) return id;
        if (getConfig().getBoolean("legacy-resurrection.enabled", true)) {
            String legacy = getRawEIId(item);
            if (legacy != null && allowed.contains(legacy)) return legacy;
        }
        return null;
    }

    private String getRawEIId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(EI_ID, PersistentDataType.STRING);
        return id == null ? null : id.toLowerCase(Locale.ROOT);
    }

    private boolean isTotemDisabled(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        Byte flag = item.getItemMeta().getPersistentDataContainer().get(totemDisabledKey, PersistentDataType.BYTE);
        return flag != null && flag == (byte) 1;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onToggleInteract(PlayerInteractEvent event) {
        if (!getConfig().getBoolean("toggle.enabled", true)) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() == null) return;
        Player player = event.getPlayer();
        if (getConfig().getBoolean("toggle.require-sneak", true) && !player.isSneaking()) return;

        ItemStack item = player.getInventory().getItem(event.getHand());
        String family = getFamily(item);
        if (family == null) return;

        event.setCancelled(true);

        boolean currentlyDisabled = isTotemDisabled(item);
        boolean nextDisabled = !currentlyDisabled;

        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();
        if (nextDisabled) {
            data.set(totemDisabledKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            data.remove(totemDisabledKey);
        }
        updateToggleLore(meta, nextDisabled);
        item.setItemMeta(meta);
        player.getInventory().setItem(event.getHand(), item);

        String msgKey = nextDisabled ? "toggle.message-disabled" : "toggle.message-enabled";
        String msg = getConfig().getString(msgKey, nextDisabled ? "&c🛡 Modo Tótem: &lDESACTIVADO" : "&a🛡 Modo Tótem: &lACTIVADO");
        player.sendActionBar(LEGACY.deserialize(msg));
        player.playSound(player.getLocation(),
            nextDisabled ? Sound.BLOCK_IRON_TRAPDOOR_CLOSE : Sound.BLOCK_IRON_TRAPDOOR_OPEN, 0.8f, nextDisabled ? 0.9f : 1.2f);
    }

    private void updateToggleLore(ItemMeta meta, boolean disabled) {
        String newLine = c(getConfig().getString(disabled ? "toggle.lore-disabled" : "toggle.lore-enabled",
            disabled ? "&8● &fModo Tótem: &c✖ DESACTIVADO" : "&8● &fModo Tótem: &a✔ ACTIVADO"));
        List<String> lore = meta.hasLore() ? new ArrayList<>(Objects.requireNonNull(meta.getLore())) : new ArrayList<>();
        int idx = -1;
        for (int i = 0; i < lore.size(); i++) {
            String plain = ChatColor.stripColor(lore.get(i));
            if (plain != null && plain.toLowerCase(Locale.ROOT).contains("modo tótem")
                || (plain != null && plain.toLowerCase(Locale.ROOT).contains("modo totem"))) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) {
            lore.set(idx, newLine);
        } else {
            if (!lore.isEmpty()) lore.add("");
            lore.add(newLine);
            String hint = getConfig().getString("toggle.lore-hint", "&7Shift + Click Der. para activar/desactivar");
            if (hint != null && !hint.isEmpty()) lore.add(c(hint));
        }
        meta.setLore(lore);
    }

    private boolean eligible(Player player) {
        if (!getConfig().getBoolean("resurrection.enabled", true)) return false;
        World world = player.getWorld();
        List<String> blocked = getConfig().getStringList("resurrection.blocked-worlds");
        if (blocked.contains(world.getName())) return false;
        if (getConfig().getBoolean("resurrection.disable-on-keep-inventory-gamerule", true)) {
            Boolean keep = world.getGameRuleValue(GameRule.KEEP_INVENTORY);
            if (Boolean.TRUE.equals(keep)) return false;
        }
        return WorldGuardHook.isPvPOrResurrectAllowed(player);
    }

    private Candidate select(Player player) {
        PlayerInventory inv = player.getInventory();
        ItemStack off = inv.getItemInOffHand();
        String offFamily = getFamily(off);
        if (offFamily != null && off.getAmount() == 1 && !isTotemDisabled(off)) {
            return new Candidate(EquipmentSlot.OFF_HAND, offFamily, off.clone());
        }
        ItemStack main = inv.getItemInMainHand();
        String mainFamily = getFamily(main);
        if (mainFamily != null && main.getAmount() == 1 && !isTotemDisabled(main)) {
            return new Candidate(EquipmentSlot.HAND, mainFamily, main.clone());
        }
        return null;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPrepareResurrection(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!event.isCancelled()) return;
        if (!eligible(player)) return;
        Candidate candidate = select(player);
        if (candidate == null) return;
        pending.put(event, candidate);
        event.setCancelled(false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onFinalizeResurrection(EntityResurrectEvent event) {
        Candidate candidate = pending.remove(event);
        if (candidate == null || event.isCancelled()) return;
        if (!(event.getEntity() instanceof Player player)) return;

        PlayerInventory inv = player.getInventory();
        ItemStack current = candidate.slot() == EquipmentSlot.OFF_HAND ? inv.getItemInOffHand() : inv.getItemInMainHand();
        if (current == null || !current.isSimilar(candidate.snapshot())) {
            return;
        }
        if (candidate.slot() == EquipmentSlot.OFF_HAND) {
            inv.setItemInOffHand(null);
        } else {
            inv.setItemInMainHand(null);
        }
        if (getConfig().getBoolean("diagnostics.log-resurrections", false)) {
            getLogger().info("Resurreccion con escudo " + candidate.family() + " para " + player.getName());
        }
        UUID uuid = player.getUniqueId();
        getServer().getScheduler().runTask(this, () -> {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline() && !p.isDead()) {
                applyFamilyEffects(p, candidate.family());
            }
        });
    }

    private void applyFamilyEffects(Player player, String family) {
        switch (family) {
            case "escudoigneo" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 1600, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 900, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 900, 1));
            }
            case "escudoreyvital" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 900, 4));
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 900, 10));
                player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 1600, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 1800, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 1800, 1));
            }
            case "escudoviviente" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 1800, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 200, 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 800, 0));
            }
            case "totemturco" -> player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 100, 1));
            default -> { }
        }
    }

    public ItemStack createShield(String family) {
        String key = family.toLowerCase(Locale.ROOT);
        if (!allowed.contains(key)) throw new IllegalArgumentException("Escudo desconocido: " + family);
        ItemStack shield = new ItemStack(Material.SHIELD, 1);
        ItemMeta meta = shield.getItemMeta();
        String path = "shields." + key;
        String name = getConfig().getString(path + ".name", "&9" + key);
        meta.setDisplayName(c(name));
        List<String> rawLore = getConfig().getStringList(path + ".lore");
        if (!rawLore.isEmpty()) {
            meta.setLore(rawLore.stream().map(ThunderShields::c).toList());
        }
        meta.getPersistentDataContainer().set(ownedId, PersistentDataType.STRING, key);
        shield.setItemMeta(meta);
        return shield;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("thundershields.admin")) {
            sender.sendMessage(c("&cNo tienes permiso."));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(c("&eUso: /tshields <give|reload|status|inspect>"));
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                reloadConfig();
                sender.sendMessage(c("&aThunderShields recargado."));
            }
            case "status" -> sendPluginStatus(sender);
            case "inspect" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(c("&cSolo jugadores."));
                    return true;
                }
                inspectShield(p);
            }
            case "give" -> {
                if (args.length < 3) {
                    sender.sendMessage(c("&eUso: /tshields give <jugador> <escudo> [cantidad]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(c("&cJugador no conectado: " + args[1]));
                    return true;
                }
                int amount = args.length >= 4 ? Math.max(1, Integer.parseInt(args[3])) : 1;
                ItemStack base = createShield(args[2]);
                for (int i = 0; i < amount; i++) {
                    target.getInventory().addItem(base.clone()).values()
                        .forEach(drop -> target.getWorld().dropItemNaturally(target.getLocation(), drop));
                }
                sender.sendMessage(c("&aEntregado " + amount + "x &e" + args[2] + " &aa &f" + target.getName()));
            }
            default -> sender.sendMessage(c("&eUso: /tshields <give|reload|status|inspect>"));
        }
        return true;
    }

    private void sendPluginStatus(CommandSender sender) {
        sender.sendMessage(c("&6ThunderShields v" + getDescription().getVersion()
            + " &7| resurrection=" + getConfig().getBoolean("resurrection.enabled", true)
            + " | legacy=" + getConfig().getBoolean("legacy-resurrection.enabled", true)
            + " | toggle=" + getConfig().getBoolean("toggle.enabled", true)));
    }

    private void inspectShield(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        String family = getFamily(item);
        if (family == null) {
            player.sendMessage(c("&cNo es un escudo de ThunderShields."));
            return;
        }
        player.sendMessage(c("&aEscudo: &f" + family + " &7| Modo Tótem: "
            + (isTotemDisabled(item) ? "&cDESACTIVADO" : "&aACTIVADO")
            + " &7| EI-ID: &f" + getRawEIId(item)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("thundershields.admin")) return List.of();
        if (args.length == 1) return List.of("give", "reload", "status", "inspect");
        if (args.length == 2 && args[0].equalsIgnoreCase("give")) return null;
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            return List.of("escudoigneo", "escudoviviente", "escudoreyvital");
        }
        return List.of();
    }

    private static String c(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}

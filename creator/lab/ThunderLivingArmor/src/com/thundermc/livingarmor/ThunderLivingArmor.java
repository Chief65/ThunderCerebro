package com.thundermc.livingarmor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ThunderLivingArmor extends JavaPlugin implements Listener, CommandExecutor {

    // Ciclo suave de 40 pasos (a 2 ticks por paso = 4 segundos por respiración completa)
    private static final int CYCLE_STEPS = 40;
    private static final int R_START = 235, G_START = 75, B_START = 0;     // #EB4B00 naranja brasa
    private static final int R_END = 255, G_END = 165, B_END = 35;        // #FFA523 naranja ámbar cálido

    private NamespacedKey livingKey;
    private TrimMaterial trimMaterial;
    private final Map<UUID, Integer> playerSteps = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        this.livingKey = new NamespacedKey(this, "living_chestplate");
        TrimMaterial resin = Registry.TRIM_MATERIAL.get(NamespacedKey.minecraft("resin"));
        this.trimMaterial = (resin != null) ? resin : TrimMaterial.COPPER;

        Bukkit.getPluginManager().registerEvents(this, this);
        if (getCommand("livingarmor") != null) {
            getCommand("livingarmor").setExecutor(this);
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            scheduleForPlayer(player);
        }

        getLogger().info("ThunderLivingArmor v2.0 habilitado (Folia-ready, visual packet smooth RGB).");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        scheduleForPlayer(event.getPlayer());
    }

    private void scheduleForPlayer(Player player) {
        playerSteps.putIfAbsent(player.getUniqueId(), 0);
        player.getScheduler().runAtFixedRate(this, task -> {
            if (!player.isOnline()) {
                task.cancel();
                playerSteps.remove(player.getUniqueId());
                return;
            }
            tickPlayer(player);
        }, () -> playerSteps.remove(player.getUniqueId()), 2L, 2L);
    }

    private void tickPlayer(Player player) {
        ItemStack chest = player.getInventory().getChestplate();
        if (!isLivingChestplate(chest)) {
            return;
        }

        int step = playerSteps.compute(player.getUniqueId(), (k, v) -> (v == null ? 0 : (v + 1) % CYCLE_STEPS));
        double angle = (2.0 * Math.PI * step) / CYCLE_STEPS;
        double t = 0.5 - 0.5 * Math.cos(angle);

        int r = (int) Math.round(R_START + (R_END - R_START) * t);
        int g = (int) Math.round(G_START + (G_END - G_START) * t);
        int b = (int) Math.round(B_START + (B_END - B_START) * t);

        ItemStack visual = chest.clone();
        ItemMeta meta = visual.getItemMeta();
        if (meta instanceof LeatherArmorMeta leatherMeta) {
            leatherMeta.setColor(Color.fromRGB(r, g, b));
            visual.setItemMeta(leatherMeta);
        }

        // Solo paquete visual de equipo a otros jugadores: enviar sendEquipmentChange al propio
        // jugador cada 2 ticks sobrescribe su LocalPlayer armor slot e impide quitarse la pechera.
        for (Player viewer : player.getTrackedBy()) {
            viewer.sendEquipmentChange(player, EquipmentSlot.CHEST, visual);
        }
    }

    private boolean isLivingChestplate(ItemStack item) {
        if (item == null || item.getType() != Material.LEATHER_CHESTPLATE || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(livingKey, PersistentDataType.BYTE);
    }

    public ItemStack createLivingChestplate() {
        ItemStack item = new ItemStack(Material.LEATHER_CHESTPLATE);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(
                Component.text("🎃 ", TextColor.color(0xFF6A00))
                        .append(Component.text("Pechera Viva de Magma", TextColor.color(0xFF8C00), TextDecoration.BOLD))
                        .decoration(TextDecoration.ITALIC, false)
        );

        List<Component> lore = List.of(
                Component.text("ᴇᴅɪᴄɪᴏɴ ʜᴀʟʟᴏᴡᴇᴇɴ 2026", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                Component.text(" Armadura forjada con", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text(" núcleo naranja pulsante.", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                Component.text(" ⁂ ", NamedTextColor.DARK_GRAY)
                        .append(Component.text("DIVINA ", TextColor.color(0xFD9A00), TextDecoration.BOLD))
                        .append(Component.text("⭐⭐⭐⭐⭐", NamedTextColor.YELLOW))
                        .decoration(TextDecoration.ITALIC, false)
        );
        meta.lore(lore);

        if (meta instanceof LeatherArmorMeta leatherMeta) {
            leatherMeta.setColor(Color.fromRGB(R_START, G_START, B_START));
        }
        if (meta instanceof ArmorMeta armorMeta) {
            armorMeta.setTrim(new ArmorTrim(trimMaterial, TrimPattern.FLOW));
        }

        meta.addItemFlags(ItemFlag.HIDE_ARMOR_TRIM, ItemFlag.HIDE_DYE);
        meta.getPersistentDataContainer().set(livingKey, PersistentDataType.BYTE, (byte) 1);

        item.setItemMeta(meta);
        return item;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Player target = null;
        if (args.length >= 2 && args[0].equalsIgnoreCase("give")) {
            target = Bukkit.getPlayerExact(args[1]);
        } else if (args.length == 1 && !args[0].equalsIgnoreCase("give")) {
            target = Bukkit.getPlayerExact(args[0]);
        } else if (sender instanceof Player p) {
            target = p;
        }

        if (target == null) {
            sender.sendMessage(Component.text("Uso: /livingarmor [jugador]", NamedTextColor.RED));
            return true;
        }

        final Player finalTarget = target;
        finalTarget.getScheduler().run(this, task -> {
            finalTarget.getInventory().addItem(createLivingChestplate());
            finalTarget.sendMessage(
                    Component.text("🎃 ", TextColor.color(0xFF8C00))
                            .append(Component.text("Has recibido la ", NamedTextColor.WHITE))
                            .append(Component.text("Pechera Viva de Magma", TextColor.color(0xFF6A00)))
                            .append(Component.text(".", NamedTextColor.WHITE))
            );
        }, null);

        if (!sender.equals(finalTarget)) {
            sender.sendMessage(Component.text("Entregada Pechera Viva a " + finalTarget.getName() + ".", NamedTextColor.GREEN));
        }
        return true;
    }
}

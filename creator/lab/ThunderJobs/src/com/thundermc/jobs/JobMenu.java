package com.thundermc.jobs;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class JobMenu implements Listener {

    private final JobManager jobManager;

    public JobMenu(JobManager jobManager) {
        this.jobManager = jobManager;
    }

    public void open(Player player) {
        JobMenuHolder holder = new JobMenuHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, JobManager.color(jobManager.getGuiTitle()));
        holder.setInventory(inv);

        ItemStack filler = createItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }

        PlayerJobData data = jobManager.getData(player.getUniqueId());

        inv.setItem(11, buildJobItem(JobType.MINERO, data));
        inv.setItem(13, buildJobItem(JobType.CAZADOR, data));
        inv.setItem(15, buildJobItem(JobType.ARTESANO, data));

        // Botón info / progreso diario (slot 22)
        double earned = data.getDailyEarned();
        double limit = jobManager.getDailyLimit();
        double remaining = Math.max(0.0, limit - earned);
        double bonusPct = (jobManager.getStreakMultiplier(data) - 1.0) * 100.0;

        List<String> infoLore = List.of(
                "&7Trabajo actual: &e" + (data.getActiveJob() != null ? jobManager.getJobDisplayName(data.getActiveJob()) : "Ninguno"),
                "&7Ganado hoy: &a$" + jobManager.formatMoney(earned) + " &8/ &e$" + jobManager.formatMoney(limit),
                "&7Restante hoy: &f$" + jobManager.formatMoney(remaining),
                "&7Racha diaria: &6" + data.getStreak() + " día(s) &8(&a+" + Math.round(bonusPct) + "% velocidad&8)"
        );
        inv.setItem(22, createItem(Material.GOLD_INGOT, "&6&lTu Jornada Diaria", infoLore));

        // Botón toggle BossBar (slot 20)
        String barState = data.isBossBarEnabled() ? "&aActivada" : "&cOculta";
        inv.setItem(20, createItem(Material.BEACON, "&e&lBossBar de Progreso", List.of(
                "&7Estado: " + barState,
                "",
                "&7▶ Click para mostrar/ocultar"
        )));

        // Botón salir del trabajo (slot 24)
        inv.setItem(24, createItem(Material.BARRIER, "&c&lSalir del Trabajo", List.of(
                "&7Deja tu trabajo actual sin perder",
                "&7tu progreso ni tu racha diaria.",
                "",
                "&c▶ Click para salir"
        )));

        player.openInventory(inv);
    }

    private ItemStack buildJobItem(JobType job, PlayerJobData data) {
        boolean isCurrent = data.getActiveJob() == job;
        String name = (isCurrent ? "&a✔ " : "&e") + "&l" + jobManager.getJobDisplayName(job);
        List<String> lore = new ArrayList<>();
        lore.add("&8ᴛʀᴀʙᴀᴊᴏ");
        lore.add("");
        lore.addAll(jobManager.getJobDescription(job));
        lore.add("");
        lore.add(isCurrent ? "&a▶ Actualmente trabajando aquí" : "&7▶ Click para elegir este trabajo");

        return createItem(jobManager.getJobIcon(job), name, lore);
    }

    private ItemStack createItem(Material mat, String title, List<String> loreLines) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(JobManager.color(title));
            if (!loreLines.isEmpty()) {
                List<String> lore = new ArrayList<>(loreLines.size());
                for (String line : loreLines) {
                    lore.add(JobManager.color(line));
                }
                meta.setLore(lore);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof JobMenuHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;

        int slot = event.getRawSlot();
        switch (slot) {
            case 11 -> {
                jobManager.setJob(player, JobType.MINERO);
                open(player);
            }
            case 13 -> {
                jobManager.setJob(player, JobType.CAZADOR);
                open(player);
            }
            case 15 -> {
                jobManager.setJob(player, JobType.ARTESANO);
                open(player);
            }
            case 20 -> {
                boolean enabled = jobManager.toggleBossBar(player);
                player.sendMessage(JobManager.color("&6&lTRABAJOS &8| &7BossBar " + (enabled ? "&aactivada" : "&coculta") + "&7."));
                open(player);
            }
            case 24 -> {
                jobManager.setJob(player, null);
                open(player);
            }
            default -> {
            }
        }
    }

    private static final class JobMenuHolder implements InventoryHolder {
        private Inventory inventory;

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}

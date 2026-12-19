package com.thundermc.jobs;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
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
        PlayerJobData data = jobManager.getData(player.getUniqueId());
        JobType previewJob = data.getActiveJob() != null ? data.getActiveJob() : JobType.MINERO;
        open(player, previewJob);
    }

    public void open(Player player, JobType previewJob) {
        PlayerJobData data = jobManager.getData(player.getUniqueId());
        JobType effectivePreview = previewJob != null ? previewJob
                : (data.getActiveJob() != null ? data.getActiveJob() : JobType.MINERO);

        String bgGlyph = switch (effectivePreview) {
            case CAZADOR -> "\uEF02";
            case ARTESANO -> "\uEF03";
            default -> "\uEF01";
        };
        // Desplazamiento -8px (\uED23) + textura 176x176 (1:1) + retorno -112px a centro (\uED26\uED25\uED24) + título "Trabajos" centrado
        Component title = Component.text("\uED23" + bgGlyph + "\uED26\uED25\uED24", NamedTextColor.WHITE)
                .append(Component.text("Trabajos", NamedTextColor.DARK_GRAY));

        JobMenuHolder holder = new JobMenuHolder(effectivePreview);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        // Fila 4 (slots 38, 40, 42): Selector horizontal de los 3 trabajos (con Row 5 debajo como margen azul)
        inv.setItem(38, buildJobItem(JobType.MINERO, data));
        inv.setItem(40, buildJobItem(JobType.CAZADOR, data));
        inv.setItem(42, buildJobItem(JobType.ARTESANO, data));

        player.openInventory(inv);
    }

    private ItemStack buildJobItem(JobType job, PlayerJobData data) {
        boolean isCurrent = data.getActiveJob() == job;
        int level = data.getMasteryLevel(job);
        double xp = data.getMasteryXp(job);
        double req = PlayerJobData.getXpRequiredForLevel(level);
        double remainingXp = Math.max(0.0, req - xp);
        int workers = jobManager.getWorkersCount(job);

        String titleColor = switch (job) {
            case MINERO -> "&6&lMINERO";
            case CAZADOR -> "&2&lCAZADOR";
            case ARTESANO -> "&5&lARTESANO";
        };

        List<String> lore = new ArrayList<>();
        switch (job) {
            case MINERO -> {
                lore.add("&b• Gana dinero minando");
                lore.add("&b  minerales y piedras");
            }
            case CAZADOR -> {
                lore.add("&b• Gana dinero cazando");
                lore.add("&b  monstruos y criaturas");
            }
            case ARTESANO -> {
                lore.add("&b• Gana dinero preparando");
                lore.add("&b  pociones, equipo y cultivos");
            }
        }
        lore.add("");
        lore.add("&8• &7Rango: &f" + PlayerJobData.formatRankAndRoman(level));
        lore.add("&8• &7Trabajadores: &f" + workers);
        lore.add("&8• &7Nivel: &f" + Math.min(level, 50) + "/50");
        lore.add("&8• &7PO: &f" + Math.round(xp) + "/" + Math.round(req) + " &a(+" + Math.round(remainingXp) + ")");
        lore.add("");
        lore.add("&8• &7Progreso:");
        lore.add(buildPillProgressBar(xp / Math.max(1.0, req), 10));
        lore.add("");
        lore.add(isCurrent ? "&eCLICK IZQ. PARA SALIR DEL TRABAJO" : "&eCLICK IZQ. PARA UNIRTE AL TRABAJO");
        lore.add("&bClick derecho para ver Maestría");

        ItemStack baseIcon = createJobIconStack(job);
        ItemMeta meta = baseIcon.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(JobManager.color(titleColor));
            List<String> colored = new ArrayList<>(lore.size());
            for (String line : lore) {
                colored.add(JobManager.color(line));
            }
            meta.setLore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (isCurrent) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            }
            baseIcon.setItemMeta(meta);
        }
        return baseIcon;
    }

    private ItemStack createJobIconStack(JobType job) {
        if (job == JobType.ARTESANO) {
            try {
                Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
                Object stack = cs.getMethod("getInstance", String.class).invoke(null, "thunder_jobs:iconic_potion_purple");
                if (stack != null) {
                    ItemStack iaItem = (ItemStack) cs.getMethod("getItemStack").invoke(stack);
                    if (iaItem != null && !iaItem.getType().isAir()) {
                        return iaItem.clone();
                    }
                }
            } catch (Exception ignored) {
            }
            return new ItemStack(Material.POTION);
        }

        String modelId = job == JobType.MINERO
                ? "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_pickaxe"
                : "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_sword";
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            NamespacedKey key = NamespacedKey.fromString(modelId);
            if (key != null) {
                try {
                    ItemMeta.class.getMethod("setItemModel", NamespacedKey.class).invoke(meta, key);
                    item.setItemMeta(meta);
                    return item;
                } catch (Exception ignored) {
                }
            }
        }
        return new ItemStack(jobManager.getJobIcon(job));
    }

    private String buildPillProgressBar(double ratio, int segments) {
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * segments);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segments; i++) {
            sb.append(i < filled ? "&a■" : "&7■");
        }
        return sb.toString();
    }

    private static final int[] MASTERY_NODE_LEVELS = {1, 5, 10, 11, 15, 20, 21, 25, 30, 31, 40, 41, 50, 51};
    private static final int[] MASTERY_NODE_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    public void openMastery(Player player, JobType job) {
        MasteryMenuHolder holder = new MasteryMenuHolder(job);
        Inventory inv = Bukkit.createInventory(holder, 54, JobManager.color("&0&l|&r &0Maestría » &8" + jobManager.getJobDisplayName(job)));
        holder.setInventory(inv);

        ItemStack filler = createItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, filler);
        }

        PlayerJobData data = jobManager.getData(player.getUniqueId());

        // Tabs de trabajos (slots 2, 4, 6)
        JobType[] jobs = JobType.values();
        int[] tabSlots = {2, 4, 6};
        for (int i = 0; i < jobs.length; i++) {
            JobType t = jobs[i];
            boolean selected = t == job;
            int lvl = data.getMasteryLevel(t);
            ItemStack tab = createItem(jobManager.getJobIcon(t),
                    (selected ? "&a✔ " : "&e") + "&l" + jobManager.getJobDisplayName(t)
                            + " &8[&f" + PlayerJobData.getRankSymbol(lvl) + " &" + PlayerJobData.getRankColorStart(lvl) + PlayerJobData.formatRankAndRoman(lvl) + "&8]",
                    List.of(
                            "&7Nivel actual: &f" + PlayerJobData.getRankSymbol(lvl) + " &" + PlayerJobData.getRankColorStart(lvl) + PlayerJobData.formatRankAndRoman(lvl) + " &8(" + Math.min(lvl, 50) + "/50)",
                            "",
                            selected ? "&a▶ Viendo esta maestría" : "&7▶ Click para ver"
                    ));
            if (selected) {
                addGlint(tab);
            }
            inv.setItem(tabSlots[i], tab);
        }

        // Resumen del progreso (slot 13)
        int curLvl = data.getMasteryLevel(job);
        double curXp = data.getMasteryXp(job);
        double reqXp = PlayerJobData.getXpRequiredForLevel(curLvl);
        String xpBar = buildXpBar(curXp / Math.max(1.0, reqXp), 12);
        String rankRoman = PlayerJobData.formatRankAndRoman(curLvl);
        String sym = PlayerJobData.getRankSymbol(curLvl);
        String cStart = PlayerJobData.getRankColorStart(curLvl);
        inv.setItem(13, createItem(Material.EXPERIENCE_BOTTLE,
                "&b&lMaestría de " + jobManager.getJobDisplayName(job),
                List.of(
                        "&7Rango de Oficio: &f" + sym + " &" + cStart + rankRoman + " &8(" + Math.min(curLvl, 50) + "/50)",
                        "&7Puntos de Oficio: &b" + Math.round(curXp) + " &8/ &f" + Math.round(reqXp) + " PO &8[" + xpBar + "&8]",
                        "&7Ventaja activa: &a" + formatPerkDescription(job, curLvl),
                        "",
                        "&8Al completar los 50 niveles: &f" + PlayerJobData.getRankSymbol(51) + " &#9B5DE5Amatista &8(&a+$25,000 &7+ &b1,000 XP&8)"
                )));

        // Pista de niveles y recompensas (14 nodos)
        boolean nextHighlighted = false;
        for (int i = 0; i < MASTERY_NODE_LEVELS.length; i++) {
            int nodeLvl = MASTERY_NODE_LEVELS[i];
            int slot = MASTERY_NODE_SLOTS[i];
            boolean unlocked = curLvl >= nodeLvl;
            boolean isNext = !unlocked && !nextHighlighted;
            if (isNext) nextHighlighted = true;

            Material mat = unlocked ? Material.LIME_STAINED_GLASS_PANE
                    : (isNext ? Material.GOLD_BLOCK : Material.GRAY_STAINED_GLASS_PANE);
            String prefix = unlocked ? "&a✔ " : (isNext ? "&6▶ " : "&7✖ ");
            String status = unlocked ? "&aDesbloqueado" : (isNext ? "&eSiguiente objetivo" : "&8Bloqueado");

            List<String> nodeLore = new ArrayList<>();
            nodeLore.add("&7Estado: " + status);
            nodeLore.add("&7Recompensa: &f" + formatPerkDescription(job, nodeLvl));
            if (nodeLvl == 51) {
                nodeLore.add("&d✦ Maestría Final: &a+$25,000 &7+ &b+1,000 XP &7+ Anuncio global");
            }
            String displayNum = nodeLvl == 51 ? "Final" : String.valueOf(nodeLvl);
            ItemStack node = createItem(mat,
                    prefix + "&f" + PlayerJobData.getRankSymbol(nodeLvl) + " &" + PlayerJobData.getRankColorStart(nodeLvl) + "&l" + PlayerJobData.formatRankAndRoman(nodeLvl) + " &8(" + displayNum + ")",
                    nodeLore);
            if (unlocked && nodeLvl >= 10) {
                addGlint(node);
            }
            inv.setItem(slot, node);
        }

        // Volver (slot 49)
        inv.setItem(49, createItem(Material.ARROW, "&e← Volver a Trabajos", List.of("&7Regresa al menú principal")));
        player.openInventory(inv);
    }

    private String formatPerkDescription(JobType job, int level) {
        return switch (job) {
            case MINERO -> Math.round(jobManager.getAutoSmeltChance(level) * 100.0) + "% Auto-Fundición de menas";
            case CAZADOR -> Math.round(jobManager.getBonusOrbChance(level) * 100.0) + "% Orbes de XP extra (+3 XP)";
            case ARTESANO -> Math.round(jobManager.getDoubleCraftChance(level) * 100.0) + "% Craft Doble (+1 ítem)";
        };
    }

    private String buildXpBar(double ratio, int length) {
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * length);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(i < filled ? "&b|" : "&7|");
        }
        return sb.toString();
    }

    private void addGlint(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
    }

    private ItemStack createModelItem(String modelId, Material fallback, String title, List<String> loreLines) {
        ItemStack base = new ItemStack(Material.PAPER);
        ItemMeta meta = base.getItemMeta();
        boolean applied = false;
        if (meta != null) {
            NamespacedKey key = NamespacedKey.fromString(modelId);
            if (key != null) {
                try {
                    ItemMeta.class.getMethod("setItemModel", NamespacedKey.class).invoke(meta, key);
                    applied = true;
                } catch (Exception ignored) {
                }
            }
        }
        if (!applied) {
            return createItem(fallback, title, loreLines);
        }
        meta.setDisplayName(JobManager.color(title));
        if (!loreLines.isEmpty()) {
            List<String> lore = new ArrayList<>(loreLines.size());
            for (String line : loreLines) {
                lore.add(JobManager.color(line));
            }
            meta.setLore(lore);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        base.setItemMeta(meta);
        return base;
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
        if (event.getInventory().getHolder() instanceof MasteryMenuHolder masteryHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            switch (event.getRawSlot()) {
                case 2 -> openMastery(player, JobType.MINERO);
                case 4 -> openMastery(player, JobType.CAZADOR);
                case 6 -> openMastery(player, JobType.ARTESANO);
                case 49 -> open(player);
                default -> {
                }
            }
            return;
        }

        if (!(event.getInventory().getHolder() instanceof JobMenuHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;

        int slot = event.getRawSlot();
        boolean rightClick = event.isRightClick();
        PlayerJobData data = jobManager.getData(player.getUniqueId());

        switch (slot) {
            case 38 -> handleJobSlotClick(player, data, JobType.MINERO, rightClick);
            case 40 -> handleJobSlotClick(player, data, JobType.CAZADOR, rightClick);
            case 42 -> handleJobSlotClick(player, data, JobType.ARTESANO, rightClick);
            default -> {
            }
        }
    }

    private void handleJobSlotClick(Player player, PlayerJobData data, JobType job, boolean rightClick) {
        if (rightClick) {
            openMastery(player, job);
            return;
        }
        if (data.getActiveJob() == job) {
            jobManager.setJob(player, null);
            open(player, job);
        } else {
            jobManager.setJob(player, job);
            open(player, job);
        }
    }

    private static final class MasteryMenuHolder implements InventoryHolder {
        private final JobType job;
        private Inventory inventory;

        private MasteryMenuHolder(JobType job) {
            this.job = job;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }

    private static final class JobMenuHolder implements InventoryHolder {
        private final JobType previewJob;
        private Inventory inventory;

        private JobMenuHolder(JobType previewJob) {
            this.previewJob = previewJob;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }
}

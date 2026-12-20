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
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class JobMenu implements Listener {

    private static final int MASTERY_MAX_LEVEL = 9;

    private final JobManager jobManager;

    // Cached reflection handles & IA template stacks (zero per-open reflection overhead)
    private volatile boolean iaChecked = false;
    private volatile Method iaGetInstance;
    private volatile Method iaGetItemStack;
    private volatile boolean itemModelChecked = false;
    private volatile Method setItemModelMethod;
    private volatile boolean floodgateChecked = false;
    private volatile Method floodgateGetInstance;
    private volatile Method floodgateIsPlayer;
    private final Map<String, Optional<ItemStack>> iaTemplateCache = new ConcurrentHashMap<>();

    public JobMenu(JobManager jobManager) {
        this.jobManager = jobManager;
    }

    public void clearCache() {
        iaTemplateCache.clear();
        iaChecked = false;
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
        Component title = isBedrockPlayer(player)
                ? Component.text("Trabajos - " + jobManager.getJobDisplayName(effectivePreview), NamedTextColor.DARK_GRAY)
                : centerGuiTitle(bgGlyph, "Trabajos");

        JobMenuHolder holder = new JobMenuHolder(effectivePreview);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        // Slot 19: Icono de la maestría actual del trabajo mostrado en pantalla (sin stack)
        inv.setItem(19, buildPreviewMasteryItem(effectivePreview, data));

        // Fila 4 (slots 38, 40, 42): Selector horizontal de los 3 trabajos
        inv.setItem(38, buildJobItem(JobType.MINERO, data, effectivePreview));
        inv.setItem(40, buildJobItem(JobType.CAZADOR, data, effectivePreview));
        inv.setItem(42, buildJobItem(JobType.ARTESANO, data, effectivePreview));

        player.openInventory(inv);
    }

    private ItemStack buildPreviewMasteryItem(JobType job, PlayerJobData data) {
        int lvl = data.getMasteryLevel(job);
        String medalId = lvl >= 10 ? "thunder_ranks:medal_amatista_11" : getMedalIdForLevel(lvl);
        String sym = PlayerJobData.getRankSymbol(lvl);
        String cStart = PlayerJobData.getRankColorStart(lvl);
        String rankRoman = PlayerJobData.formatRankAndRoman(lvl);
        String lvlText = lvl >= 10
                ? "&dAmatista &8(Objetivo " + (data.getAmethystStep(job) + 1) + "/3)"
                : "&f" + lvl + "/9";

        return createIaStackItem(
                medalId,
                Material.NETHER_STAR,
                "&f" + sym + " &" + cStart + "&lMaestría: " + rankRoman,
                List.of(
                        "&7Trabajo: &f" + jobManager.getJobDisplayName(job),
                        "&7Nivel: " + lvlText,
                        "&7Ventaja activa: &a" + formatPerkDescription(job, lvl),
                        "",
                        "&e▶ Click para ver Maestrías"
                ),
                1,
                true
        );
    }

    private ItemStack buildJobItem(JobType job, PlayerJobData data, JobType previewed) {
        boolean isCurrent = data.getActiveJob() == job;
        int level = data.getMasteryLevel(job);
        double xp = data.getMasteryXp(job);
        double req = data.getXpRequiredForMastery(job);
        double remainingXp = Math.max(0.0, req - xp);
        int workers = jobManager.getWorkersCount(job);

        double earnedToday = data.getDailyEarned(job);
        double dailyLimit = jobManager.getDailyLimit();
        double streakMult = jobManager.getStreakMultiplier(data);

        String titleColor = switch (job) {
            case MINERO -> "&6&lMINERO";
            case CAZADOR -> "&c&lCAZADOR";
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
        lore.add("&8• &7Tope diario: &a$" + jobManager.formatMoney(earnedToday) + "&8/&e$" + jobManager.formatMoney(dailyLimit)
                + (streakMult > 1.001 ? " &6(Racha +" + Math.round((streakMult - 1.0) * 100.0) + "%)" : ""));
        lore.add("&8• &7PO: &f" + Math.round(xp) + "/" + Math.round(req) + " &7(Faltan &b" + Math.round(remainingXp) + "&7)");
        lore.add("");
        lore.add("&8• &7Progreso:");
        lore.add(buildPillProgressBar(xp / Math.max(1.0, req), 10));
        lore.add("");
        lore.add(isCurrent ? "&eCLICK IZQ: &cSalir del trabajo" : "&eCLICK IZQ: &aUnirte al trabajo");
        if (previewed != job) {
            lore.add("&7CLICK DER: &fPrevisualizar maestría");
        } else {
            lore.add("&7CLICK DER: &dAbrir maestrías");
        }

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
            ItemStack ia = resolveIaTemplate("thunder_jobs:iconic_potion_purple");
            return ia != null ? ia : new ItemStack(Material.POTION);
        }

        String modelId = job == JobType.MINERO
                ? "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_pickaxe"
                : "ommited_diseno_20261205:cuboide/item/ia_auto/iconic_sword";
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null && applyItemModel(meta, modelId)) {
            item.setItemMeta(meta);
            return item;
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

    public void openMastery(Player player, JobType job) {
        openMastery(player, job, 0);
    }

    public void openMastery(Player player, JobType job, int page) {
        PlayerJobData data = jobManager.getData(player.getUniqueId());
        int curLvl = data.getMasteryLevel(job);
        int clampedPage = Math.max(0, Math.min(3, page));

        String bgGlyph = switch (clampedPage) {
            case 0 -> "\uEF10";
            case 1 -> "\uEF11";
            case 2 -> "\uEF12";
            default -> "\uEF13";
        };
        String titleSuffix = switch (clampedPage) {
            case 0 -> jobManager.getJobDisplayName(job) + " - Bronce (1/4)";
            case 1 -> jobManager.getJobDisplayName(job) + " - Hierro (2/4)";
            case 2 -> jobManager.getJobDisplayName(job) + " - Oro (3/4)";
            default -> jobManager.getJobDisplayName(job) + " - Amatista (4/4)";
        };
        Component title = isBedrockPlayer(player)
                ? Component.text(titleSuffix, NamedTextColor.DARK_GRAY)
                : centerGuiTitle(bgGlyph, titleSuffix);

        MasteryMenuHolder holder = new MasteryMenuHolder(job, clampedPage);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        double curXp = data.getMasteryXp(job);
        int amethystStep = data.getAmethystStep(job);
        int amethystClears = data.getAmethystClears(job);

        if (clampedPage < 3) {
            int[] rewardSlots = {37, 40, 43};
            for (int subIdx = 0; subIdx < 3; subIdx++) {
                int lvl = clampedPage * 3 + subIdx + 1;
                double req = PlayerJobData.getXpRequiredForLevel(lvl);
                boolean completed = lvl < curLvl || curLvl > MASTERY_MAX_LEVEL;
                boolean claimed = completed && data.isLevelRewardClaimed(job, lvl);
                boolean readyToClaim = completed && !claimed;
                boolean current = (lvl == curLvl);

                String status;
                String titleColor;
                if (readyToClaim) {
                    status = "&6✦ ¡Disponible! Click para reclamar";
                    titleColor = "&e";
                } else if (claimed) {
                    status = "&a✔ Reclamado";
                    titleColor = "&a";
                } else if (current) {
                    status = "&e▶ En progreso &8(" + Math.round(curXp) + "/" + Math.round(req) + " PO)";
                    titleColor = "&e";
                } else {
                    status = "&7✖ Bloqueado &8(" + Math.round(req) + " PO)";
                    titleColor = "&7";
                }

                String sym = PlayerJobData.getRankSymbol(lvl);
                String cStart = PlayerJobData.getRankColorStart(lvl);
                String rankRoman = PlayerJobData.formatRankAndRoman(lvl);
                String itemName = "&f" + sym + " &" + cStart + "&l" + rankRoman + " " + titleColor + "(" + lvl + ")";

                double moneyReward = PlayerJobData.LEVEL_REWARD_MONEY[lvl - 1];
                int xpReward = PlayerJobData.LEVEL_REWARD_XP[lvl - 1];
                List<String> nodeLore = new ArrayList<>();
                nodeLore.add(status);
                nodeLore.add("&7Ventaja: &f" + formatPerkDescription(job, lvl));
                nodeLore.add("&7Recompensa: &a+$" + jobManager.formatMoney(moneyReward) + " &7+ &b+" + xpReward + " XP");
                if (lvl == MASTERY_MAX_LEVEL) {
                    nodeLore.add("&d✦ Extra: &fDesbloquea Camino Amatista");
                }

                int centerSlot = 9 + subIdx * 3 + 1;
                String bigChestId = readyToClaim ? "thunder_jobs:big_chest_open"
                        : (claimed ? "thunder_jobs:big_chest_claimed" : "thunder_jobs:big_chest_locked");
                Material chestFallback = readyToClaim ? Material.ENDER_CHEST
                        : (claimed ? Material.CHEST_MINECART : Material.CHEST);
                ItemStack bigChestItem = createIaStackItem(bigChestId, chestFallback, itemName, nodeLore, 1, readyToClaim);
                ItemStack hoverItem = createIaStackItem(
                        "thunder_jobs:transparent_slot",
                        Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        itemName,
                        nodeLore,
                        1,
                        false
                );
                for (int r = 0; r < 3; r++) {
                    for (int c = 0; c < 3; c++) {
                        int gridSlot = r * 9 + (subIdx * 3 + c);
                        inv.setItem(gridSlot, gridSlot == centerSlot ? bigChestItem : hoverItem);
                    }
                }

                // Fila 3 (slots 27..35): Barra de progreso naranja uniforme
                double ratio = completed ? 1.0 : (current ? Math.max(0.0, Math.min(1.0, curXp / Math.max(1.0, req))) : 0.0);
                double pct = ratio * 100.0;
                for (int k = 0; k < 3; k++) {
                    int barSlot = 27 + subIdx * 3 + k;
                    String pos = (barSlot == 27) ? "left" : (barSlot == 35 ? "right" : "mid");
                    String segState;
                    if (completed) {
                        segState = "full";
                    } else if (current) {
                        if (ratio >= (k + 1) / 3.0 - 0.001) {
                            segState = "cur_full";
                        } else if (ratio >= (k + 0.5) / 3.0 - 0.001 || k == 0) {
                            segState = "cur_half";
                        } else {
                            segState = "empty";
                        }
                    } else {
                        segState = "empty";
                    }
                    Material barFallback = (completed || current) ? Material.ORANGE_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE;
                    inv.setItem(barSlot, createIaStackItem(
                            "thunder_jobs:bar_" + pos + "_" + segState,
                            barFallback,
                            "&f" + sym + " &" + cStart + rankRoman + " &8(" + String.format(Locale.US, "%.0f%%", pct) + ")",
                            List.of(status),
                            1,
                            false
                    ));
                }

                // Fila 4 (slots 37, 40, 43): Emblemas pequeños (también clicables para reclamar)
                Material fallback = claimed ? Material.LIME_STAINED_GLASS_PANE
                        : (readyToClaim ? Material.YELLOW_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE);
                inv.setItem(rewardSlots[subIdx], createIaStackItem(
                        getMedalIdForLevel(lvl),
                        fallback,
                        itemName,
                        nodeLore,
                        1,
                        readyToClaim
                ));
            }

            if (clampedPage == 0) {
                inv.setItem(45, createIaItem(
                        "thunder_levels:arrow_back",
                        Material.ARROW,
                        "&e← Volver a Trabajos",
                        List.of("&7Regresar al menú de trabajos")));
            } else {
                String prevName = clampedPage == 1 ? "&e← Bronce (1/4)" : "&e← Hierro (2/4)";
                inv.setItem(45, createIaItem(
                        "thunder_levels:arrow_back",
                        Material.ARROW,
                        prevName,
                        List.of("&7Ir a la página " + clampedPage)));
            }

            String nextName = switch (clampedPage) {
                case 0 -> "&eHierro (2/4) →";
                case 1 -> "&eOro (3/4) →";
                default -> "&dCamino Amatista (4/4) →";
            };
            inv.setItem(53, createIaItem(
                    "thunder_levels:arrow_next",
                    Material.ARROW,
                    nextName,
                    List.of("&7Ir a la página " + (clampedPage + 2))));
        } else {
            boolean unlockedAmethyst = curLvl >= 10;

            int[] rewardSlots = {37, 40, 43};
            for (int step = 0; step < 3; step++) {
                double stepReq = PlayerJobData.getAmethystStepXpRequired(step);
                double moneyReward = PlayerJobData.AMETHYST_STEP_MONEY[step];
                int xpReward = PlayerJobData.AMETHYST_STEP_VANILLA_XP[step];

                boolean readyToClaim = unlockedAmethyst && data.isAmethystStepReady(job, step);
                boolean claimed = unlockedAmethyst && !readyToClaim && data.isAmethystStepClaimed(job, step);
                boolean current = unlockedAmethyst && !readyToClaim && !claimed && step == amethystStep;

                String status;
                String titleColor;
                if (!unlockedAmethyst) {
                    status = "&7✖ Bloqueado &8(Completa Oro III primero)";
                    titleColor = "&7";
                } else if (readyToClaim) {
                    status = "&6✦ ¡Disponible! Click para reclamar";
                    titleColor = "&e";
                } else if (claimed) {
                    status = "&a✔ Reclamado &8(Se reinicia al reclamar los 3)";
                    titleColor = "&a";
                } else if (current) {
                    double sPct = Math.min(100.0, (curXp * 100.0) / stepReq);
                    status = "&d▶ En progreso &8(" + Math.round(curXp) + "/" + Math.round(stepReq) + " PO - " + String.format(Locale.US, "%.1f%%", sPct) + ")";
                    titleColor = "&d";
                } else {
                    status = "&7✖ Bloqueado &8(" + Math.round(stepReq) + " PO)";
                    titleColor = "&7";
                }

                List<String> stepLore = new ArrayList<>();
                stepLore.add(status);
                stepLore.add("&7Recompensa: &a+$" + jobManager.formatMoney(moneyReward) + " &7+ &b+" + xpReward + " XP");
                if (step == 2) {
                    stepLore.add("&d✦ Al reclamar los 3: &fEl camino se reinicia");
                }
                if (amethystClears > 0) {
                    stepLore.add("&8Caminos completados: &d" + amethystClears);
                }

                String itemName = "&f" + PlayerJobData.getRankSymbol(10) + " &#9B5DE5&lAmatista " + titleColor + "Objetivo " + (step + 1) + "/3";

                int centerSlot = 9 + step * 3 + 1;
                // Fix prioridad visual: readyToClaim SIEMPRE antes de claimed
                String bigChestId = readyToClaim ? "thunder_jobs:big_chest_open"
                        : (claimed ? "thunder_jobs:big_chest_claimed" : "thunder_jobs:big_chest_locked");
                Material chestFallback = readyToClaim ? Material.ENDER_CHEST
                        : (claimed ? Material.CHEST_MINECART : Material.CHEST);
                ItemStack bigChestItem = createIaStackItem(bigChestId, chestFallback, itemName, stepLore, 1, readyToClaim);
                ItemStack hoverItem = createIaStackItem(
                        "thunder_jobs:transparent_slot",
                        Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        itemName,
                        stepLore,
                        1,
                        false
                );
                for (int r = 0; r < 3; r++) {
                    for (int c = 0; c < 3; c++) {
                        int gridSlot = r * 9 + (step * 3 + c);
                        inv.setItem(gridSlot, gridSlot == centerSlot ? bigChestItem : hoverItem);
                    }
                }

                boolean completedBar = claimed || readyToClaim;
                double ratio = completedBar ? 1.0 : (current ? Math.max(0.0, Math.min(1.0, curXp / Math.max(1.0, stepReq))) : 0.0);
                double pct = ratio * 100.0;
                for (int k = 0; k < 3; k++) {
                    int barSlot = 27 + step * 3 + k;
                    String pos = (barSlot == 27) ? "left" : (barSlot == 35 ? "right" : "mid");
                    String segState;
                    if (completedBar) {
                        segState = "full";
                    } else if (current) {
                        if (ratio >= (k + 1) / 3.0 - 0.001) {
                            segState = "cur_full";
                        } else if (ratio >= (k + 0.5) / 3.0 - 0.001 || k == 0) {
                            segState = "cur_half";
                        } else {
                            segState = "empty";
                        }
                    } else {
                        segState = "empty";
                    }
                    Material barFallback = (completedBar || current) ? Material.ORANGE_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE;
                    inv.setItem(barSlot, createIaStackItem(
                            "thunder_jobs:bar_" + pos + "_" + segState,
                            barFallback,
                            "&f" + PlayerJobData.getRankSymbol(10) + " &#9B5DE5Objetivo " + (step + 1) + "/3 &8(" + String.format(Locale.US, "%.0f%%", pct) + ")",
                            List.of(status),
                            1,
                            false
                    ));
                }

                Material fallback = claimed ? Material.LIME_STAINED_GLASS_PANE
                        : (readyToClaim ? Material.YELLOW_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE);
                inv.setItem(rewardSlots[step], createIaStackItem("thunder_ranks:medal_amatista_06", fallback, itemName, stepLore, 1, readyToClaim));
            }

            inv.setItem(45, createIaItem(
                    "thunder_levels:arrow_back",
                    Material.ARROW,
                    "&e← Oro (3/4)",
                    List.of("&7Volver a la página 3")));
        }

        double curReq = data.getXpRequiredForMastery(job);
        double pct = curReq <= 0 ? 100.0 : Math.min(100.0, (curXp * 100.0) / curReq);
        String lvlProgressText = curLvl >= 10
                ? "&dAmatista &8(Objetivo " + (amethystStep + 1) + "/3)"
                : "&8(" + curLvl + "/" + MASTERY_MAX_LEVEL + ")";

        inv.setItem(49, createItem(Material.EXPERIENCE_BOTTLE,
                "&f" + PlayerJobData.getRankSymbol(curLvl) + " &fTu Progreso &8(" + jobManager.getJobDisplayName(job) + ")",
                List.of(
                        "&7Rango actual: &f" + PlayerJobData.getRankSymbol(curLvl) + " &" + PlayerJobData.getRankColorStart(curLvl) + PlayerJobData.formatRankAndRoman(curLvl) + " " + lvlProgressText,
                        "&7PO: &8" + Math.round(curXp) + "/" + Math.round(curReq) + " &8(" + String.format(Locale.US, "%.1f%%", pct) + ")",
                        "&7Progreso: " + buildNivelProgressBar(pct / 100.0, 14),
                        "&7Ventaja activa: &a" + formatPerkDescription(job, curLvl),
                        "",
                        "&e▶ Click para volver a Trabajos"
                )));

        player.openInventory(inv);
    }

    private Component centerGuiTitle(String bgGlyph, String text) {
        int textWidth = estimateMcTextWidth(text);
        int targetStartX = Math.max(8, 88 - (textWidth / 2));
        int backShift = Math.max(0, 177 - targetStartX);
        return Component.text("\uED23" + bgGlyph + negSpace(backShift), NamedTextColor.WHITE)
                .append(Component.text(text, NamedTextColor.DARK_GRAY));
    }

    private String negSpace(int pixels) {
        StringBuilder sb = new StringBuilder();
        int[] vals = {64, 32, 16, 8, 4, 2, 1};
        char[] glyphs = {'\uED26', '\uED25', '\uED24', '\uED23', '\uED22', '\uED21', '\uED20'};
        int rem = pixels;
        for (int i = 0; i < vals.length; i++) {
            while (rem >= vals[i]) {
                sb.append(glyphs[i]);
                rem -= vals[i];
            }
        }
        return sb.toString();
    }

    private int estimateMcTextWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            w += switch (ch) {
                case 'i', 'í', 'l', '!', '|', '.', ',', ':', ';', '\'' -> 2;
                case 't', 'I', ' ', '[', ']' -> 4;
                case 'f', 'k', '(', ')', '{', '}' -> 5;
                default -> 6;
            };
        }
        return w;
    }

    private boolean isBedrockPlayer(Player player) {
        if (player == null) return false;
        if (!floodgateChecked) {
            floodgateChecked = true;
            try {
                Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                floodgateGetInstance = apiClass.getMethod("getInstance");
                floodgateIsPlayer = apiClass.getMethod("isFloodgatePlayer", UUID.class);
            } catch (Throwable ignored) {
                floodgateGetInstance = null;
                floodgateIsPlayer = null;
            }
        }
        if (floodgateGetInstance != null && floodgateIsPlayer != null) {
            try {
                Object api = floodgateGetInstance.invoke(null);
                if (api != null) {
                    Object res = floodgateIsPlayer.invoke(api, player.getUniqueId());
                    if (res instanceof Boolean b && b) return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return player.getName().startsWith(".");
    }

    private String getMedalIdForLevel(int level) {
        int clamped = Math.max(1, Math.min(9, level));
        int tier = (clamped - 1) / 3;
        int sub = ((clamped - 1) % 3) + 2; // 02..04
        String tierName = switch (tier) {
            case 0 -> "bronce";
            case 1 -> "plata";
            default -> "oro";
        };
        return String.format("thunder_ranks:medal_%s_%02d", tierName, sub);
    }

    private boolean applyItemModel(ItemMeta meta, String modelId) {
        NamespacedKey key = NamespacedKey.fromString(modelId);
        if (key == null) return false;
        if (!itemModelChecked) {
            itemModelChecked = true;
            try {
                setItemModelMethod = ItemMeta.class.getMethod("setItemModel", NamespacedKey.class);
            } catch (Throwable ignored) {
                setItemModelMethod = null;
            }
        }
        if (setItemModelMethod == null) return false;
        try {
            setItemModelMethod.invoke(meta, key);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private ItemStack resolveIaTemplate(String iaId) {
        Optional<ItemStack> cached = iaTemplateCache.get(iaId);
        if (cached != null) {
            return cached.map(ItemStack::clone).orElse(null);
        }
        if (!iaChecked) {
            iaChecked = true;
            try {
                Class<?> cs = Class.forName("dev.lone.itemsadder.api.CustomStack");
                iaGetInstance = cs.getMethod("getInstance", String.class);
                iaGetItemStack = cs.getMethod("getItemStack");
            } catch (Throwable ignored) {
                iaGetInstance = null;
                iaGetItemStack = null;
            }
        }
        if (iaGetInstance == null || iaGetItemStack == null) {
            return null;
        }
        try {
            Object custom = iaGetInstance.invoke(null, iaId);
            if (custom != null) {
                Object raw = iaGetItemStack.invoke(custom);
                if (raw instanceof ItemStack stack && !stack.getType().isAir()) {
                    ItemStack copy = stack.clone();
                    iaTemplateCache.put(iaId, Optional.of(copy));
                    return copy.clone();
                }
            }
        } catch (Throwable ignored) {
        }
        iaTemplateCache.put(iaId, Optional.empty());
        return null;
    }

    private ItemStack createIaStackItem(String iaId, Material fallback, String name, List<String> loreLines, int stackSize, boolean glow) {
        ItemStack item = resolveIaTemplate(iaId);
        if (item == null) {
            item = new ItemStack(fallback);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(JobManager.color(name));
            if (!loreLines.isEmpty()) {
                List<String> lore = new ArrayList<>(loreLines.size());
                for (String line : loreLines) {
                    lore.add(JobManager.color(line));
                }
                meta.setLore(lore);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
            int clampedAmt = Math.max(1, Math.min(99, stackSize));
            if (clampedAmt > 1) {
                meta.setMaxStackSize(99);
            }
            item.setItemMeta(meta);
            item.setAmount(clampedAmt);
        }
        return item;
    }

    private ItemStack createIaItem(String iaId, Material fallback, String name, List<String> loreLines) {
        return createIaStackItem(iaId, fallback, name, loreLines, 1, false);
    }

    private String buildNivelProgressBar(double ratio, int length) {
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        int filled = (int) Math.round(ratio * length);
        StringBuilder sb = new StringBuilder("&a");
        for (int i = 0; i < length; i++) {
            if (i == filled) sb.append("&8");
            sb.append("|");
        }
        return sb.toString();
    }

    private String formatPerkDescription(JobType job, int level) {
        return switch (job) {
            case MINERO -> Math.round(jobManager.getAutoSmeltChance(level) * 100.0) + "% Auto-Fundición de menas";
            case CAZADOR -> Math.round(jobManager.getBonusOrbChance(level) * 100.0) + "% Orbes de XP extra (+3 XP)";
            case ARTESANO -> Math.round(jobManager.getDoubleCraftChance(level) * 100.0) + "% Craft Doble (+1 ítem)";
        };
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

    private void tryClaimMasterySlot(Player player, JobType job, int page, int subIdx) {
        PlayerJobData data = jobManager.getData(player.getUniqueId());
        if (page < 3) {
            int lvl = page * 3 + subIdx + 1;
            boolean completed = lvl < data.getMasteryLevel(job) || data.getMasteryLevel(job) > MASTERY_MAX_LEVEL;
            if (completed && !data.isLevelRewardClaimed(job, lvl)) {
                double money = PlayerJobData.LEVEL_REWARD_MONEY[lvl - 1];
                int xp = PlayerJobData.LEVEL_REWARD_XP[lvl - 1];
                if (!jobManager.grantMasteryReward(player, money, xp)) {
                    player.sendMessage(JobManager.color("&cError al entregar la recompensa. Inténtalo de nuevo."));
                    return;
                }
                data.markLevelRewardClaimed(job, lvl);
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
                player.sendMessage(JobManager.color("&a&l✔ RECOMPENSA RECLAMADA &8| &a+$" + jobManager.formatMoney(money)
                        + " &7+ &b+" + xp + " XP &8(" + PlayerJobData.formatRankAndRoman(lvl) + ")"));
                openMastery(player, job, page);
            }
        } else {
            if (data.getMasteryLevel(job) >= 10 && data.isAmethystStepReady(job, subIdx)) {
                double money = PlayerJobData.AMETHYST_STEP_MONEY[subIdx];
                int xp = PlayerJobData.AMETHYST_STEP_VANILLA_XP[subIdx];
                if (!jobManager.grantMasteryReward(player, money, xp)) {
                    player.sendMessage(JobManager.color("&cError al entregar la recompensa. Inténtalo de nuevo."));
                    return;
                }
                data.markAmethystStepClaimed(job, subIdx);
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
                player.sendMessage(JobManager.color("&d&l✔ OBJETIVO AMATISTA RECLAMADO &8| &a+$" + jobManager.formatMoney(money)
                        + " &7+ &b+" + xp + " XP &8(" + (subIdx + 1) + "/3)"));
                openMastery(player, job, page);
            }
        }
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof MasteryMenuHolder || holder instanceof JobMenuHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof MasteryMenuHolder masteryHolder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            int slot = event.getRawSlot();
            int page = masteryHolder.getPage();
            JobType job = masteryHolder.getJob();

            if (slot >= 0 && slot < 27) {
                tryClaimMasterySlot(player, job, page, (slot % 9) / 3);
                return;
            }
            if (slot == 37 || slot == 40 || slot == 43) {
                int subIdx = (slot == 37) ? 0 : (slot == 40 ? 1 : 2);
                tryClaimMasterySlot(player, job, page, subIdx);
                return;
            }

            if (slot == 45) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                if (page == 0) {
                    open(player, job);
                } else {
                    openMastery(player, job, page - 1);
                }
            } else if (slot == 49) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                open(player, job);
            } else if (slot == 53 && page < 3) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                openMastery(player, job, page + 1);
            }
            return;
        }

        if (!(event.getInventory().getHolder() instanceof JobMenuHolder jobHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;

        int slot = event.getRawSlot();
        PlayerJobData data = jobManager.getData(player.getUniqueId());
        boolean rightClick = event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT;

        switch (slot) {
            case 19 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
                openMastery(player, jobHolder.getPreviewJob());
            }
            case 38 -> handleJobSlotClick(player, data, JobType.MINERO, jobHolder.getPreviewJob(), rightClick);
            case 40 -> handleJobSlotClick(player, data, JobType.CAZADOR, jobHolder.getPreviewJob(), rightClick);
            case 42 -> handleJobSlotClick(player, data, JobType.ARTESANO, jobHolder.getPreviewJob(), rightClick);
            default -> {
            }
        }
    }

    private void handleJobSlotClick(Player player, PlayerJobData data, JobType job, JobType currentPreview, boolean rightClick) {
        if (rightClick) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
            if (currentPreview == job) {
                openMastery(player, job);
            } else {
                open(player, job);
            }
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
        private final int page;
        private Inventory inventory;

        private MasteryMenuHolder(JobType job, int page) {
            this.job = job;
            this.page = page;
        }

        public JobType getJob() { return job; }
        public int getPage() { return page; }

        @Override
        public Inventory getInventory() { return inventory; }
        public void setInventory(Inventory inventory) { this.inventory = inventory; }
    }

    private static final class JobMenuHolder implements InventoryHolder {
        private final JobType previewJob;
        private Inventory inventory;

        private JobMenuHolder(JobType previewJob) {
            this.previewJob = previewJob;
        }

        public JobType getPreviewJob() { return previewJob; }

        @Override
        public Inventory getInventory() { return inventory; }
        public void setInventory(Inventory inventory) { this.inventory = inventory; }
    }
}

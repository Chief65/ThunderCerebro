package com.thunderstudios.tutorial.crypt;

import com.thunderstudios.tutorial.ThunderTutorialPlugin;
import com.thunderstudios.tutorial.dialogue.ValyrDialogueManager.DialogueLine;
import com.thunderstudios.tutorial.dialogue.ValyrDialogueManager.PigMood;
import com.thunderstudios.tutorial.dialogue.ValyrDialogueManager.ValyrExpression;
import com.thunderstudios.tutorial.storage.PlayerProgressStore.Stage;
import com.thunderstudios.tutorial.util.ColorUtil;
import org.bukkit.*;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Escena In-Game en la Cripta:
 * - Valyr visita tu tumba llorando, te despiertas y pega un respingo de susto.
 * - Diálogo cómico con Oinks modificados de Valyr traducidos por el jugador.
 * - Combate contra esqueletos de la cripta y huida hacia el Refugio Thunder.
 */
public class CryptTutorialManager {

    public static final String STARTER_TAG_KEY = "starter_item";

    private final ThunderTutorialPlugin plugin;
    private final NamespacedKey starterKey;
    private final Map<UUID, Integer> cryptKills = new ConcurrentHashMap<>();
    private final Set<UUID> lowHealthWarned = ConcurrentHashMap.newKeySet();

    public CryptTutorialManager(ThunderTutorialPlugin plugin) {
        this.plugin = plugin;
        this.starterKey = new NamespacedKey(plugin, STARTER_TAG_KEY);
    }

    public boolean isStarterItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(starterKey, PersistentDataType.BYTE);
    }

    public void enterCrypt(Player player) {
        enterCrypt(player, player.getLocation());
    }

    public void enterCrypt(Player player, Location fallbackLoc) {
        if (player == null || !player.isOnline()) return;

        plugin.getProgressStore().setStage(player.getUniqueId(), Stage.CRYPT_INTRO);
        cryptKills.put(player.getUniqueId(), 0);
        lowHealthWarned.remove(player.getUniqueId());

        Location cryptSpawn = plugin.loadLocation("locations.crypt.spawn", null);
        // Si no se ha fijado una cripta real (o cae en agua), vuelve a la posición segura donde empezó
        if (cryptSpawn == null || cryptSpawn.getBlock().isLiquid()
                || (cryptSpawn.getBlockX() == 60 && cryptSpawn.getBlockY() == 72 && cryptSpawn.getBlockZ() == 6)) {
            cryptSpawn = (fallbackLoc != null) ? fallbackLoc.clone() : player.getLocation();
        }
        player.teleport(cryptSpawn);
        player.setGameMode(GameMode.SURVIVAL);
        player.setHealth(Math.min(20.0, player.getMaxHealth()));
        player.setFoodLevel(20);

        // Valyr temporal junto a ti llorando -> pega un salto cuando despiertas
        Location valyrLoc = cryptSpawn.clone().add(cryptSpawn.getDirection().multiply(2.2));
        valyrLoc.setY(cryptSpawn.getY());
        Pig valyrProp = (Pig) cryptSpawn.getWorld().spawnEntity(valyrLoc, EntityType.PIG);
        valyrProp.setVisibleByDefault(false);
        valyrProp.setBaby();
        valyrProp.setSilent(true);
        valyrProp.setInvulnerable(true);
        valyrProp.customName(ColorUtil.component("&#FEEB00&lValyr"));
        valyrProp.setCustomNameVisible(true);
        player.showEntity(plugin, valyrProp);

        // Sollozo inicial y susto al segundo
        plugin.getDialogueManager().playPigMood(player, PigMood.SAD_CRY);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (valyrProp.isValid()) {
                valyrProp.setVelocity(new Vector(0, 0.45, 0));
            }
        }, 12L);

        List<DialogueLine> cryptDialogue = List.of(
                DialogueLine.valyr("¡OINK! ¡¿Oink-oink?!", ValyrExpression.SCARED, PigMood.SCARED_JUMP, 24),
                DialogueLine.player("Tranquilo Valyr, soy yo... ¿dónde estoy?", 38),
                DialogueLine.valyr("¡Oink, oink! ¡Oink!", ValyrExpression.NORMAL, PigMood.HAPPY, 22),
                DialogueLine.player("Sí, yo también me alegro de verte... ¿pero por qué hay lápidas?", 42),
                DialogueLine.valyr("Oink...", ValyrExpression.SCARED, PigMood.SAD_CRY, 24),
                DialogueLine.player("¿Cómo dices? ¿Que estoy muerto...?", 36),
                DialogueLine.valyr("Oink, oink, ¡oink!", ValyrExpression.SARCASTIC, PigMood.PROUD_CHAT, 24),
                DialogueLine.player("¿En serio hiciste eso por mí? Gracias, gran amigo.", 40),
                DialogueLine.valyr("¡OINK! ¡Oink, oink, OINK!", ValyrExpression.EPIC, PigMood.ANGRY_SCOLD, 26),
                DialogueLine.player("Estaba cansado y aproveché... ¡ni yo sé cómo duermo tanto!", 44),
                DialogueLine.valyr("¡Oink-oink! ¡OINK!", ValyrExpression.SCARED, PigMood.PANIC_ALERT, 24),
                DialogueLine.player("¿El cementerio reclama mi alma? ¡Dame esa espada y salgamos!", 42)
        );

        plugin.getDialogueManager().playSequence(player, cryptDialogue, () -> {
            if (valyrProp.isValid()) valyrProp.remove();
            if (!player.isOnline()) return;
            giveStarterKit(player);
            plugin.getProgressStore().setStage(player.getUniqueId(), Stage.CRYPT_COMBAT);
            spawnTutorialSkeletons(player);
        });
    }

    public void giveStarterKit(Player player) {
        ItemStack sword = tagStarter(Material.STONE_SWORD, "&#FEEB00Espada del Despiste", List.of(
                "&7Recuerdo de tu gloriosa siesta.",
                "&8Objeto de tutorial (no soltable)"
        ));
        ItemStack helmet = tagStarter(Material.LEATHER_HELMET, "&7Yelmo Abollado", List.of("&8Equipo básico de Valyr"));
        ItemStack chest = tagStarter(Material.LEATHER_CHESTPLATE, "&7Peto Roñoso", List.of("&8Equipo básico de Valyr"));
        ItemStack bread = new ItemStack(Material.BREAD, 8);

        player.getInventory().addItem(sword, bread);
        if (player.getInventory().getHelmet() == null) player.getInventory().setHelmet(helmet);
        if (player.getInventory().getChestplate() == null) player.getInventory().setChestplate(chest);
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1.0f, 1.0f);
    }

    public void handleSkeletonKill(Player player) {
        Stage stage = plugin.getProgressStore().getStage(player.getUniqueId());
        if (stage != Stage.CRYPT_COMBAT) return;

        int kills = cryptKills.merge(player.getUniqueId(), 1, Integer::sum);
        int required = plugin.getConfig().getInt("crypt.required-kills", 3);

        if (kills == 1) {
            plugin.getDialogueManager().playValyrAndPlayer(
                    player,
                    "¡Oink-oink!", ValyrExpression.SARCASTIC, PigMood.HAPPY,
                    "Claro que recuerdo cómo usar una espada, Valyr..."
            );
        }

        if (kills >= required) {
            completeCryptAndTravel(player);
        }
    }

    public void handleLowHealth(Player player) {
        if (plugin.getProgressStore().getStage(player.getUniqueId()) != Stage.CRYPT_COMBAT) return;
        if (lowHealthWarned.add(player.getUniqueId())) {
            plugin.getDialogueManager().playValyrAndPlayer(
                    player,
                    "¡OINK! ¡Oink!", ValyrExpression.SCARED, PigMood.PANIC_ALERT,
                    "¡Ya sé, ya sé! No pienso morir otra vez..."
            );
        }
    }

    public void completeCryptAndTravel(Player player) {
        cryptKills.remove(player.getUniqueId());
        plugin.getDialogueManager().playValyrAndPlayer(
                player,
                "¡Oink, oink!", ValyrExpression.EPIC, PigMood.HAPPY,
                "¡Libres al fin! Vamos al Refugio Thunder."
        );
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                plugin.getRefugeGuide().arriveAtRefuge(player);
            }
        }, 90L);
    }

    private void spawnTutorialSkeletons(Player player) {
        Location base = plugin.loadLocation("locations.crypt.mob-spawn", player.getLocation().clone().add(4, 0, 4));
        World w = base.getWorld();
        if (w == null) return;
        int count = plugin.getConfig().getInt("crypt.spawn-count", 3);
        for (int i = 0; i < count; i++) {
            Location loc = base.clone().add((i - 1) * 1.8, 0, (i % 2) * 1.5);
            Skeleton skel = (Skeleton) w.spawnEntity(loc, EntityType.SKELETON);
            skel.customName(ColorUtil.component("&7Guardia de la Cripta"));
            skel.setCustomNameVisible(true);
            skel.setShouldBurnInDay(false);
        }
    }

    private ItemStack tagStarter(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(ColorUtil.component(name));
            List<net.kyori.adventure.text.Component> loreComp = new ArrayList<>();
            for (String l : lore) loreComp.add(ColorUtil.component(l));
            meta.lore(loreComp);
            meta.setUnbreakable(true);
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
            meta.getPersistentDataContainer().set(starterKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }
}

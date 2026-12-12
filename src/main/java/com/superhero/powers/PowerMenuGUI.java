package com.superhero.powers;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.*;

/**
 * Menu with two modes:
 *  - Choose mode: a player with no power picks ONE power (can't change later, others can steal it).
 *  - My Powers mode: shows owned powers with an ON/OFF button under each.
 */
public class PowerMenuGUI implements InventoryHolder {

    private static final int[] CHOOSE_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21};

    private final SuperheroPowersPlugin plugin;
    private final PowerManager powerManager;
    private Inventory inventory;
    private boolean chooseMode;

    public PowerMenuGUI(SuperheroPowersPlugin plugin, PowerManager powerManager) {
        this.plugin = plugin;
        this.powerManager = powerManager;
    }

    public void open(Player player) {
        chooseMode = !powerManager.hasChosen(player) && powerManager.getPowers(player).isEmpty();
        inventory = Bukkit.createInventory(this, 54,
                ChatColor.AQUA + (chooseMode ? "Choose Your Power" : "My Superhero Powers"));

        ItemStack bg = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta bgMeta = bg.getItemMeta();
        if (bgMeta != null) {
            bgMeta.setDisplayName(" ");
            bg.setItemMeta(bgMeta);
        }
        for (int i = 0; i < 54; i++) inventory.setItem(i, bg);

        if (chooseMode) {
            int i = 0;
            for (SuperPower power : SuperPower.values()) {
                if (i >= CHOOSE_SLOTS.length) break;
                inventory.setItem(CHOOSE_SLOTS[i++], powerIcon(power, true, false));
            }
            inventory.setItem(49, infoItem(ChatColor.GREEN + "Choose ONE power",
                    ChatColor.GRAY + "You can pick only one power, and",
                    ChatColor.GRAY + "you can't change it later.",
                    ChatColor.RED + "Other players can steal it!"));
        } else {
            List<SuperPower> owned = new ArrayList<>();
            for (SuperPower p : SuperPower.values()) {
                if (powerManager.hasPower(player, p)) owned.add(p);
            }
            for (int i = 0; i < owned.size() && i < 14; i++) {
                int row = i / 7;
                int col = i % 7;
                int iconSlot = 10 + col + row * 18;
                SuperPower power = owned.get(i);
                boolean on = powerManager.isPowerActive(player, power);
                inventory.setItem(iconSlot, powerIcon(power, false, on));
                inventory.setItem(iconSlot + 9, switchItem(power, on));
            }
            if (owned.isEmpty()) {
                inventory.setItem(22, infoItem(ChatColor.RED + "You have no power",
                        ChatColor.GRAY + "Someone stole it, or an admin removed it."));
            }
            inventory.setItem(49, infoItem(ChatColor.GREEN + "Your powers",
                    ChatColor.GRAY + "Click a power or its ON/OFF button",
                    ChatColor.GRAY + "to switch it on or off."));
        }

        player.openInventory(inventory);
    }

    private ItemStack powerIcon(SuperPower power, boolean choose, boolean on) {
        ItemStack item = new ItemStack(power.getIcon());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.setDisplayName(ChatColor.GREEN + power.getName());
        List<String> lore = new ArrayList<>();
        lore.add(power.getDescription());
        lore.add("");
        lore.addAll(powerManager.getUsageLines(power));
        lore.add("");
        if (choose) {
            lore.add(ChatColor.GOLD + "Click to CHOOSE this power");
        } else {
            lore.add(on ? ChatColor.GREEN + "Status: ON" : ChatColor.RED + "Status: OFF");
        }
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(powerManager.getKey(power), PersistentDataType.STRING, "true");
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack switchItem(SuperPower power, boolean on) {
        ItemStack item = new ItemStack(on ? Material.LIME_CONCRETE : Material.RED_CONCRETE);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.setDisplayName(on ? ChatColor.GREEN + "" + ChatColor.BOLD + "ON" : ChatColor.RED + "" + ChatColor.BOLD + "OFF");
        meta.setLore(Arrays.asList(
                ChatColor.GRAY + power.getName(),
                on ? ChatColor.YELLOW + "Click to turn OFF" : ChatColor.YELLOW + "Click to turn ON"));
        meta.getPersistentDataContainer().set(powerManager.getKey(power), PersistentDataType.STRING, "true");
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack infoItem(String name, String... lines) {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lines));
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void handleClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (event.getClickedInventory() != inventory) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        SuperPower power = powerManager.getPowerFromItem(clicked);
        if (power == null) return;

        if (chooseMode) {
            if (powerManager.choosePower(player, power)) {
                player.sendMessage(ChatColor.GREEN + "You chose " + power.getName()
                        + "! The item is in your inventory.");
            } else {
                player.sendMessage(ChatColor.RED + "You already chose a power.");
            }
            Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
        } else {
            plugin.getEffects().toggle(player, power);
            Bukkit.getScheduler().runTask(plugin, () -> open(player));
        }
    }
}

package com.superhero.powers;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public class PowerClickHandler implements Listener {

    private final SuperheroPowersPlugin plugin;
    private final PowerManager powerManager;

    public PowerClickHandler(SuperheroPowersPlugin plugin, PowerManager powerManager) {
        this.plugin = plugin;
        this.powerManager = powerManager;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof PowerMenuGUI gui)) return;
        event.setCancelled(true);
        gui.handleClick(event);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof PowerMenuGUI) {
            event.setCancelled(true);
        }
    }
}

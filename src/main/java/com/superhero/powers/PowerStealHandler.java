package com.superhero.powers;

import org.bukkit.ChatColor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public class PowerStealHandler implements Listener {

    private final SuperheroPowersPlugin plugin;
    private final PowerManager powerManager;

    public PowerStealHandler(SuperheroPowersPlugin plugin, PowerManager powerManager) {
        this.plugin = plugin;
        this.powerManager = powerManager;
    }

    /** Left-click (in the air) while holding the Power Steal item, aiming at a player. */
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (powerManager.getPowerFromItem(event.getItem()) != SuperPower.POWER_STEAL) return;

        event.setCancelled(true);

        Action action = event.getAction();
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        Entity looked = player.getTargetEntity(50);
        if (!(looked instanceof Player target)) {
            player.sendMessage(ChatColor.RED + "No player in sight!");
            return;
        }
        powerManager.attemptSteal(player, target);
    }

    /** Hitting a player directly while holding the Power Steal item. */
    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (powerManager.getPowerFromItem(player.getInventory().getItemInMainHand()) != SuperPower.POWER_STEAL) return;

        event.setCancelled(true);
        if (event.getEntity() instanceof Player target) {
            powerManager.attemptSteal(player, target);
        }
    }
}

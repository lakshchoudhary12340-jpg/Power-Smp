package com.superhero.powers;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;

public class PowerListener implements Listener {

    private final SuperheroPowersPlugin plugin;
    private final PowerManager powerManager;
    private final PowerEffects effects;

    public PowerListener(SuperheroPowersPlugin plugin, PowerManager powerManager, PowerEffects effects) {
        this.plugin = plugin;
        this.powerManager = powerManager;
        this.effects = effects;
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    // ===== Join / quit / death =====

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        powerManager.loadPlayerData(event.getPlayer());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        powerManager.deactivateAllPowers(event.getPlayer());
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        powerManager.deactivateAllPowers(player);

        // Power items never drop
        event.getDrops().removeIf(item -> powerManager.getPowerFromItem(item) != null);

        if (!cfg().getBoolean("settings.keep-powers-on-death", true)) {
            powerManager.clearPowers(player);
        }
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            powerManager.giveMissingItems(player);
            powerManager.enableActionPowers(player);
        }, 1L);
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (powerManager.getPowerFromItem(event.getItemDrop().getItemStack()) != null) {
            event.setCancelled(true);
        }
    }

    // ===== Using power items =====
    //  Right-click            : ON/OFF for normal powers
    //  Shift + Right-click    : ON/OFF for every power
    //  Left-click             : action for Gravity / Fire Blast / Teleportation

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Action action = event.getAction();
        boolean left = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        boolean right = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        if (!left && !right) return;

        SuperPower power = powerManager.getPowerFromItem(event.getItem());
        if (power == null) return;

        // Stops placing blocks / throwing ender pearls with power items
        event.setCancelled(true);

        Player player = event.getPlayer();
        if (!powerManager.hasPower(player, power)) {
            player.sendMessage(ChatColor.RED + "You don't have this power!");
            return;
        }

        if (right && player.isSneaking()) {
            effects.toggle(player, power);
            return;
        }

        // Power Steal left-click is handled in PowerStealHandler
        if (power == SuperPower.POWER_STEAL) return;

        if (power.isAction()) {
            if (!powerManager.isPowerActive(player, power)) {
                player.sendMessage(ChatColor.RED + power.getName()
                        + " is OFF. Shift + Right-click the item (or use /powers) to turn it ON.");
                return;
            }
            if (left) {
                effects.leftAction(player, power);
            } else {
                effects.rightAction(player, power);
            }
        } else if (right) {
            effects.toggle(player, power);
        }
    }

    // ===== Fire blast impact =====

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Fireball fireball)) return;
        if (!(fireball.getShooter() instanceof Player player)) return;
        if (!powerManager.hasPower(player, SuperPower.FIRE_BLAST)) return;

        Location loc = fireball.getLocation();
        World world = loc.getWorld();
        if (world == null) return;

        float yield = (float) cfg().getDouble("settings.fire-blast-yield", 2.0);
        boolean breakBlocks = cfg().getBoolean("settings.fire-blast-break-blocks", false);
        world.createExplosion(loc, yield, false, breakBlocks, player);
        world.spawnParticle(Particle.LAVA, loc, 20, 1, 1, 1, 0.01);
        fireball.remove();
    }

    // ===== Damage =====

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;

        // Hitting something with an action-power item uses the power instead of damage
        SuperPower inHand = powerManager.getPowerFromItem(player.getInventory().getItemInMainHand());
        if (inHand != null && inHand != SuperPower.POWER_STEAL && inHand.isAction()
                && powerManager.hasPower(player, inHand)) {
            event.setCancelled(true);
            if (powerManager.isPowerActive(player, inHand)) {
                effects.leftAction(player, inHand);
            } else {
                player.sendMessage(ChatColor.RED + inHand.getName() + " is OFF.");
            }
            return;
        }

        if (powerManager.isPowerActive(player, SuperPower.SUPER_STRENGTH)) {
            double mult = cfg().getDouble("settings.strength-damage-multiplier", 2.0);
            event.setDamage(event.getDamage() * mult);
        }
    }

    @EventHandler
    public void onDamageTaken(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (powerManager.isPowerActive(player, SuperPower.INVISIBILITY)) {
            event.setDamage(event.getDamage() * 0.75);
        }
    }
}

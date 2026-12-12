package com.superhero.powers;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

/** All the actual power behaviour lives here. */
public class PowerEffects {

    private static class Held {
        Entity entity;
        boolean block;
        double distance;
        boolean grantedFlight;
        boolean hadGravity = true;
    }

    private final SuperheroPowersPlugin plugin;
    private final PowerManager pm;
    private final Map<UUID, Held> held = new HashMap<>();
    private final Map<UUID, Map<Block, BlockState>> iceBlocks = new HashMap<>();
    private final Map<UUID, Set<LivingEntity>> frozen = new HashMap<>();
    private final Map<UUID, Long> lastBlast = new HashMap<>();
    private final Map<UUID, Long> lastBlink = new HashMap<>();
    private int tickCounter = 0;

    public PowerEffects(SuperheroPowersPlugin plugin, PowerManager pm) {
        this.plugin = plugin;
        this.pm = pm;
        pm.setOffHook(this::onPowerOff);
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    // ===== ON / OFF =====

    public void toggle(Player player, SuperPower power) {
        if (!pm.hasPower(player, power)) {
            player.sendMessage(ChatColor.RED + "You don't have this power!");
            return;
        }
        if (pm.isPowerActive(player, power)) {
            pm.deactivatePower(player, power);
            player.sendMessage(ChatColor.RED + power.getName() + " is now OFF.");
        } else {
            turnOn(player, power);
        }
    }

    private void turnOn(Player player, SuperPower power) {
        if (!pm.activatePower(player, power)) return;

        switch (power) {
            case FLIGHT:
                player.setAllowFlight(true);
                player.setFlying(true);
                player.setFlySpeed((float) Math.min(1.0, cfg().getDouble("settings.flight-fly-speed", 0.15)));
                player.sendMessage(ChatColor.GREEN + "Flight is now ON. Sprint while flying to dash forward!");
                return;
            case SUPER_SPEED:
                float speed = (float) Math.min(1.0, cfg().getDouble("settings.speed-multiplier", 0.6));
                player.setWalkSpeed(speed);
                player.setFlySpeed(Math.min(1.0f, speed / 2f));
                break;
            case SUPER_STRENGTH:
                int level = Math.max(1, Math.min(5, cfg().getInt("settings.strength-block-break-power", 3)));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE,
                        PotionEffect.INFINITE_DURATION, level - 1, false, false));
                break;
            case INVISIBILITY:
                player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,
                        PotionEffect.INFINITE_DURATION, 0, false, false));
                break;
            case ICE_POWER:
                player.getWorld().playSound(player.getLocation(), Sound.BLOCK_GLASS_BREAK, 1.0f, 0.8f);
                break;
            case TIME_STOP:
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.5f);
                break;
            default:
                break;
        }
        player.sendMessage(ChatColor.GREEN + power.getName() + " is now ON.");
    }

    private void onPowerOff(Player player, SuperPower power) {
        switch (power) {
            case ICE_POWER:
                restoreIce(player);
                break;
            case TIME_STOP:
                unfreeze(player);
                break;
            case GRAVITY_CONTROL:
                release(player);
                break;
            default:
                break;
        }
    }

    // ===== Item actions =====

    public void leftAction(Player player, SuperPower power) {
        switch (power) {
            case GRAVITY_CONTROL:
                if (held.containsKey(player.getUniqueId())) {
                    gravityThrow(player);
                } else {
                    gravityGrab(player);
                }
                break;
            case FIRE_BLAST:
                fireBlast(player);
                break;
            case TELEPORTATION:
                blink(player);
                break;
            default:
                break;
        }
    }

    public void rightAction(Player player, SuperPower power) {
        switch (power) {
            case GRAVITY_CONTROL:
                if (held.containsKey(player.getUniqueId())) {
                    release(player);
                    player.sendMessage(ChatColor.DARK_PURPLE + "Released.");
                }
                break;
            case TELEPORTATION:
                teleportToTarget(player);
                break;
            default:
                break;
        }
    }

    // ===== Main tick (every tick) =====

    private void tick() {
        tickCounter++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (pm.isPowerActive(p, SuperPower.FLIGHT)) tickFlight(p);
            if (pm.isPowerActive(p, SuperPower.SUPER_SPEED) && tickCounter % 2 == 0) {
                p.getWorld().spawnParticle(Particle.SOUL, p.getLocation(), 2, 0.3, 0.3, 0.3, 0.02);
            }
            if (pm.isPowerActive(p, SuperPower.ICE_POWER)) tickIce(p);
            if (pm.isPowerActive(p, SuperPower.TIME_STOP) && tickCounter % 10 == 0) tickTimeStop(p);
            if (held.containsKey(p.getUniqueId())) tickHeld(p);
        }
    }

    // ===== Flight =====

    private void tickFlight(Player p) {
        if (!p.getAllowFlight()) p.setAllowFlight(true);

        if (p.isFlying() && p.isSprinting()) {
            double speed = cfg().getDouble("settings.flight-speed", 1.0);
            Vector dir = p.getEyeLocation().getDirection().normalize().multiply(speed);
            p.setVelocity(dir);
            p.setFallDistance(0f);
            if (!p.isSwimming()) p.setSwimming(true);
            p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 3, 0.2, 0.2, 0.2, 0.02);
        } else {
            if (p.isSwimming() && !p.isInWater()) p.setSwimming(false);
            if (p.isFlying() && tickCounter % 3 == 0) {
                p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.3, 0), 2, 0.2, 0.1, 0.2, 0.01);
            }
        }
    }

    // ===== Ice =====

    private void tickIce(Player p) {
        World world = p.getWorld();
        Location loc = p.getLocation();

        if (tickCounter % 5 == 0) {
            int radius = Math.max(1, cfg().getInt("settings.ice-radius", 3));
            Map<Block, BlockState> map = iceBlocks.computeIfAbsent(p.getUniqueId(), k -> new LinkedHashMap<>());
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    Block block = loc.clone().add(x, -1, z).getBlock();
                    Material t = block.getType();
                    if ((t == Material.AIR || t == Material.WATER) && !map.containsKey(block)) {
                        map.put(block, block.getState());
                        block.setType(Material.PACKED_ICE);
                    }
                }
            }
        }

        if (tickCounter % 20 == 0) {
            double r = cfg().getInt("settings.ice-radius", 3) + 4;
            for (Entity entity : p.getNearbyEntities(r, r, r)) {
                if (entity instanceof LivingEntity living) {
                    living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                    living.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 1));
                    world.spawnParticle(Particle.SNOWFLAKE, living.getLocation(), 8, 0.5, 0.5, 0.5, 0.1);
                }
            }
            world.spawnParticle(Particle.SNOWFLAKE, loc, 30, 2, 1, 2, 0.05);
        }
    }

    private void restoreIce(Player p) {
        Map<Block, BlockState> map = iceBlocks.remove(p.getUniqueId());
        if (map == null) return;
        for (Map.Entry<Block, BlockState> e : map.entrySet()) {
            if (e.getKey().getType() == Material.PACKED_ICE) {
                e.getValue().update(true, false);
            }
        }
    }

    // ===== Time stop =====

    private void tickTimeStop(Player p) {
        double range = cfg().getDouble("settings.time-stop-range", 15.0);
        Set<LivingEntity> set = frozen.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());
        for (Entity entity : p.getNearbyEntities(range, range, range)) {
            if (!(entity instanceof LivingEntity living) || entity instanceof ArmorStand) continue;
            if (living instanceof Player other) {
                if (other.getGameMode() == GameMode.SPECTATOR) continue;
                other.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 255, false, false));
                other.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 30, 128, false, false));
            } else if (living.hasAI()) {
                living.setAI(false);
                set.add(living);
            }
            p.getWorld().spawnParticle(Particle.END_ROD, living.getLocation().add(0, 1, 0), 2, 0.3, 0.3, 0.3, 0.01);
        }
    }

    private void unfreeze(Player p) {
        Set<LivingEntity> set = frozen.remove(p.getUniqueId());
        if (set == null) return;
        for (LivingEntity le : set) {
            if (le.isValid()) le.setAI(true);
        }
    }

    // ===== Fire blast =====

    private void fireBlast(Player player) {
        long now = System.currentTimeMillis();
        if (now - lastBlast.getOrDefault(player.getUniqueId(), 0L) < 1000L) return;
        lastBlast.put(player.getUniqueId(), now);

        Fireball fireball = player.launchProjectile(Fireball.class);
        fireball.setDirection(player.getEyeLocation().getDirection());
        fireball.setYield(0f);
        fireball.setIsIncendiary(false);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1.0f, 1.0f);
    }

    // ===== Teleportation =====

    private void blink(Player player) {
        long now = System.currentTimeMillis();
        if (now - lastBlink.getOrDefault(player.getUniqueId(), 0L) < 300L) return;
        lastBlink.put(player.getUniqueId(), now);

        double range = cfg().getDouble("settings.blink-range", 8.0);
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        World world = player.getWorld();

        Location dest;
        RayTraceResult hit = world.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        if (hit != null) {
            dest = hit.getHitPosition().toLocation(world).subtract(dir.clone().multiply(0.6));
        } else {
            dest = eye.clone().add(dir.clone().multiply(range));
        }
        dest.subtract(0, player.getEyeHeight(), 0);
        for (int i = 0; i < 3 && dest.getBlock().getType().isSolid(); i++) {
            dest.add(0, 1, 0);
        }
        dest.setYaw(eye.getYaw());
        dest.setPitch(eye.getPitch());

        world.spawnParticle(Particle.PORTAL, player.getLocation(), 20, 0.5, 0.5, 0.5, 0.1);
        player.teleport(dest);
        world.spawnParticle(Particle.PORTAL, dest, 20, 0.5, 0.5, 0.5, 0.1);
        world.playSound(dest, Sound.ITEM_CHORUS_FRUIT_TELEPORT, 0.7f, 1.0f);
    }

    private void teleportToTarget(Player player) {
        double range = cfg().getDouble("settings.player-teleport-range", 50.0);
        Entity target = player.getTargetEntity((int) range);
        if (!(target instanceof Player other)) {
            player.sendMessage(ChatColor.RED + "Look at a player to teleport to them.");
            return;
        }
        player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation(), 30, 0.5, 0.5, 0.5, 0.1);
        player.teleport(other.getLocation());
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_CHORUS_FRUIT_TELEPORT, 0.7f, 1.0f);
        player.sendMessage(ChatColor.LIGHT_PURPLE + "Teleported to " + other.getName() + ".");
    }

    // ===== Gravity control =====

    private void gravityGrab(Player player) {
        double range = cfg().getDouble("settings.gravity-range", 25.0);
        double maxHold = cfg().getDouble("settings.gravity-max-hold-distance", 12.0);

        Entity target = player.getTargetEntity((int) range);
        if (target != null && target != player) {
            if (target instanceof Player tp && tp.getGameMode() == GameMode.SPECTATOR) return;
            Held h = new Held();
            h.entity = target;
            h.block = false;
            h.distance = clamp(player.getEyeLocation().distance(target.getLocation()), 3.0, maxHold);
            if (target instanceof Player victim) {
                h.grantedFlight = !victim.getAllowFlight();
                if (h.grantedFlight) victim.setAllowFlight(true);
                victim.sendMessage(ChatColor.DARK_PURPLE + player.getName() + " is lifting you with gravity control!");
            } else {
                h.hadGravity = target.hasGravity();
                target.setGravity(false);
            }
            held.put(player.getUniqueId(), h);
            player.sendMessage(ChatColor.DARK_PURPLE + "Grabbed! Left-click to throw, right-click to drop.");
            return;
        }

        Block block = player.getTargetBlockExact((int) range);
        if (block == null) {
            player.sendMessage(ChatColor.RED + "Nothing to grab.");
            return;
        }
        Material type = block.getType();
        if (type.isAir() || type.getHardness() < 0 || block.getState() instanceof TileState) {
            player.sendMessage(ChatColor.RED + "You can't grab that block.");
            return;
        }

        BlockData data = block.getBlockData();
        FallingBlock fb;
        try {
            fb = block.getWorld().spawnFallingBlock(block.getLocation().add(0.5, 0, 0.5), data);
        } catch (IllegalArgumentException ex) {
            player.sendMessage(ChatColor.RED + "You can't grab that block.");
            return;
        }
        configureHeldBlock(fb);
        block.setType(Material.AIR);

        Held h = new Held();
        h.entity = fb;
        h.block = true;
        h.distance = clamp(player.getEyeLocation().distance(block.getLocation().add(0.5, 0.5, 0.5)), 3.0, maxHold);
        held.put(player.getUniqueId(), h);
        player.sendMessage(ChatColor.DARK_PURPLE + "Grabbed! Left-click to throw, right-click to drop.");
    }

    private void configureHeldBlock(FallingBlock fb) {
        fb.setGravity(false);
        fb.setDropItem(true);
        fb.setHurtEntities(false);
    }

    private void tickHeld(Player p) {
        Held h = held.get(p.getUniqueId());
        if (h == null) return;
        Entity e = h.entity;

        if (!e.isValid() || e.getWorld() != p.getWorld()) {
            held.remove(p.getUniqueId());
            return;
        }

        // Falling blocks vanish after 30s, so swap in a fresh one before that
        if (h.block && e instanceof FallingBlock old && old.getTicksLived() > 500) {
            FallingBlock fresh = old.getWorld().spawnFallingBlock(old.getLocation(), old.getBlockData());
            configureHeldBlock(fresh);
            old.remove();
            h.entity = fresh;
            e = fresh;
        }

        Location eye = p.getEyeLocation();
        Location target = eye.clone().add(eye.getDirection().multiply(h.distance));
        target.subtract(0, e.getHeight() / 2.0, 0);

        Vector v = target.toVector().subtract(e.getLocation().toVector()).multiply(0.6);
        if (v.length() > 2.5) v = v.normalize().multiply(2.5);
        e.setVelocity(v);
        e.setFallDistance(0f);

        if (e instanceof Player victim && h.grantedFlight) {
            victim.setFlying(false);
        }
    }

    private void gravityThrow(Player player) {
        Held h = held.remove(player.getUniqueId());
        if (h == null) return;
        releaseHeld(h, true);
        double power = cfg().getDouble("settings.gravity-throw-power", 2.0);
        h.entity.setVelocity(player.getEyeLocation().getDirection().multiply(power));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1.0f, 1.2f);
    }

    /** Drops whatever the player is holding. */
    private void release(Player player) {
        Held h = held.remove(player.getUniqueId());
        if (h == null) return;
        releaseHeld(h, false);
        if (h.entity.isValid()) h.entity.setVelocity(new Vector(0, 0, 0));
    }

    private void releaseHeld(Held h, boolean thrown) {
        Entity e = h.entity;
        if (!e.isValid()) return;
        if (h.block && e instanceof FallingBlock fb) {
            fb.setGravity(true);
            if (thrown) {
                fb.setHurtEntities(true);
                fb.setDamagePerBlock(2.0f);
                fb.setMaxDamage(40);
            }
        } else {
            e.setGravity(h.hadGravity);
        }
        if (e instanceof Player victim && h.grantedFlight) {
            victim.setFlying(false);
            victim.setAllowFlight(false);
        }
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}

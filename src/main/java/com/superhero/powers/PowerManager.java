package com.superhero.powers;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

public class PowerManager {

    private final JavaPlugin plugin;
    private final Map<UUID, Set<SuperPower>> playerPowers = new ConcurrentHashMap<>();
    private final Map<UUID, Map<SuperPower, Long>> activePowers = new ConcurrentHashMap<>();
    private final Map<UUID, Long> stealCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastStealAttempt = new ConcurrentHashMap<>();
    private final File dataFile;
    private final YamlConfiguration data;
    private BiConsumer<Player, SuperPower> offHook;

    public PowerManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        this.data = YamlConfiguration.loadConfiguration(dataFile);
    }

    /** Called whenever a power is switched off (for cleanup such as ice, frozen mobs, held objects). */
    public void setOffHook(BiConsumer<Player, SuperPower> hook) {
        this.offHook = hook;
    }

    // ===== Item helpers =====

    public NamespacedKey getKey(SuperPower power) {
        String n = power == SuperPower.POWER_STEAL ? "steal" : power.name().toLowerCase();
        return new NamespacedKey(plugin, "superpower_" + n);
    }

    /** Returns which power an item represents, or null if it is not a power item. */
    public SuperPower getPowerFromItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        for (SuperPower p : SuperPower.values()) {
            if (meta.getPersistentDataContainer().has(getKey(p), PersistentDataType.STRING)) return p;
        }
        return null;
    }

    private boolean hasPowerItem(Player player, SuperPower power) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (getPowerFromItem(inv.getItem(i)) == power) return true;
        }
        return false;
    }

    private void removePowerItem(Player player, SuperPower power) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (getPowerFromItem(inv.getItem(i)) == power) inv.setItem(i, null);
        }
    }

    public List<String> getUsageLines(SuperPower power) {
        List<String> l = new ArrayList<>();
        switch (power) {
            case GRAVITY_CONTROL:
                l.add(ChatColor.YELLOW + "Left-click: grab a block/player/mob, again to THROW");
                l.add(ChatColor.YELLOW + "Right-click: drop what you hold");
                break;
            case FIRE_BLAST:
                l.add(ChatColor.YELLOW + "Left-click: shoot a fireball");
                break;
            case TELEPORTATION:
                l.add(ChatColor.YELLOW + "Left-click: blink forward");
                l.add(ChatColor.YELLOW + "Right-click: teleport to the player you look at");
                break;
            case POWER_STEAL:
                l.add(ChatColor.YELLOW + "Left-click a player: steal their power");
                break;
            case FLIGHT:
                l.add(ChatColor.YELLOW + "Right-click: ON/OFF");
                l.add(ChatColor.YELLOW + "Sprint while flying: Superman dash");
                break;
            default:
                l.add(ChatColor.YELLOW + "Right-click: ON/OFF");
                break;
        }
        if (power.isAction()) {
            l.add(ChatColor.AQUA + "Shift + Right-click: ON/OFF");
        }
        return l;
    }

    private void givePowerItem(Player player, SuperPower power) {
        ItemStack item = new ItemStack(power.getIcon());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.setDisplayName(ChatColor.GREEN + power.getName());
        List<String> lore = new ArrayList<>();
        lore.add(power.getDescription());
        lore.add("");
        lore.addAll(getUsageLines(power));
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(getKey(power), PersistentDataType.STRING, "true");
        item.setItemMeta(meta);

        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack rest : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rest);
        }
    }

    public void giveMissingItems(Player player) {
        for (SuperPower p : getPowers(player)) {
            if (!hasPowerItem(player, p)) givePowerItem(player, p);
        }
    }

    // ===== One-power rule =====

    public boolean hasChosen(Player player) {
        return data.getBoolean("chosen." + player.getUniqueId(), false);
    }

    public void markChosen(Player player) {
        data.set("chosen." + player.getUniqueId(), true);
        saveAll();
    }

    /** Lets a player pick their first power. Returns false if they already picked. */
    public boolean choosePower(Player player, SuperPower power) {
        if (hasChosen(player)) return false;
        markChosen(player);
        givePower(player, power);
        return true;
    }

    /** Admin reset: removes all powers and lets the player choose again. */
    public void resetPlayer(Player player) {
        clearPowers(player);
        data.set("chosen." + player.getUniqueId(), null);
        saveAll();
    }

    // ===== Power ownership =====

    public void givePower(Player player, SuperPower power) {
        Set<SuperPower> set = playerPowers.computeIfAbsent(player.getUniqueId(), k -> new HashSet<>());
        if (!set.add(power)) return;
        savePlayerData(player);
        if (!hasPowerItem(player, power)) givePowerItem(player, power);
        if (power.isAction()) activatePower(player, power);
    }

    public void removePower(Player player, SuperPower power) {
        Set<SuperPower> powers = playerPowers.get(player.getUniqueId());
        if (powers == null || !powers.remove(power)) return;
        deactivatePower(player, power);
        removePowerItem(player, power);
        savePlayerData(player);
    }

    public void clearPowers(Player player) {
        for (SuperPower p : new ArrayList<>(getPowers(player))) removePower(player, p);
    }

    public boolean hasPower(Player player, SuperPower power) {
        Set<SuperPower> powers = playerPowers.get(player.getUniqueId());
        return powers != null && powers.contains(power);
    }

    public Set<SuperPower> getPowers(Player player) {
        return playerPowers.getOrDefault(player.getUniqueId(), new HashSet<>());
    }

    /** Action powers (fire blast, teleport, gravity, steal) start switched ON. */
    public void enableActionPowers(Player player) {
        for (SuperPower p : getPowers(player)) {
            if (p.isAction() && !isPowerActive(player, p)) activatePower(player, p);
        }
    }

    // ===== ON / OFF state (no time limits) =====

    /** @return true if the power was switched on */
    public boolean activatePower(Player player, SuperPower power) {
        if (!hasPower(player, power)) return false;
        if (isPowerActive(player, power)) return false;
        activePowers.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>())
                .put(power, Long.MAX_VALUE);
        return true;
    }

    public void deactivatePower(Player player, SuperPower power) {
        Map<SuperPower, Long> active = activePowers.get(player.getUniqueId());
        if (active != null) active.remove(power);
        applyPowerOff(player, power);
    }

    public void deactivateAllPowers(Player player) {
        Map<SuperPower, Long> active = activePowers.remove(player.getUniqueId());
        if (active != null) {
            for (SuperPower power : new ArrayList<>(active.keySet())) {
                applyPowerOff(player, power);
            }
        }
    }

    public boolean isPowerActive(Player player, SuperPower power) {
        Map<SuperPower, Long> active = activePowers.get(player.getUniqueId());
        return active != null && active.containsKey(power);
    }

    private void applyPowerOff(Player player, SuperPower power) {
        switch (power) {
            case FLIGHT:
                player.setSwimming(false);
                if (player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR) {
                    player.setAllowFlight(false);
                    player.setFlying(false);
                }
                break;
            case SUPER_SPEED:
                player.setWalkSpeed(0.2f);
                player.setFlySpeed(0.1f);
                break;
            case SUPER_STRENGTH:
                player.removePotionEffect(PotionEffectType.HASTE);
                break;
            case INVISIBILITY:
                player.removePotionEffect(PotionEffectType.INVISIBILITY);
                break;
            default:
                break;
        }
        if (offHook != null) offHook.accept(player, power);
    }

    // ===== Power Steal =====

    public boolean canSteal(Player player) {
        Long expiry = stealCooldowns.get(player.getUniqueId());
        return expiry == null || System.currentTimeMillis() >= expiry;
    }

    public void attemptSteal(Player thief, Player target) {
        // Ignore the duplicate event a single click can produce
        long now = System.currentTimeMillis();
        Long last = lastStealAttempt.get(thief.getUniqueId());
        if (last != null && now - last < 300) return;
        lastStealAttempt.put(thief.getUniqueId(), now);

        if (!hasPower(thief, SuperPower.POWER_STEAL)) {
            thief.sendMessage(ChatColor.RED + "You don't have the Power Steal ability!");
            return;
        }
        if (!isPowerActive(thief, SuperPower.POWER_STEAL)) {
            thief.sendMessage(ChatColor.RED + "Power Steal is OFF. Shift + Right-click the item to turn it ON.");
            return;
        }
        if (!canSteal(thief)) {
            long secs = (stealCooldowns.get(thief.getUniqueId()) - now) / 1000;
            thief.sendMessage(ChatColor.RED + "Power Steal is on cooldown for " + secs + "s.");
            return;
        }

        Set<SuperPower> candidates = new HashSet<>(getPowers(target));
        candidates.remove(SuperPower.POWER_STEAL);
        if (candidates.isEmpty()) {
            thief.sendMessage(ChatColor.RED + target.getName() + " has no power to steal!");
            return;
        }

        // Steal the power the victim is holding, otherwise their first power (no randomness)
        SuperPower stolen = null;
        SuperPower inHand = getPowerFromItem(target.getInventory().getItemInMainHand());
        if (inHand != null && candidates.contains(inHand)) {
            stolen = inHand;
        } else {
            for (SuperPower p : SuperPower.values()) {
                if (candidates.contains(p)) {
                    stolen = p;
                    break;
                }
            }
        }
        if (stolen == null) return;

        removePower(target, stolen);
        givePower(thief, stolen);

        long cdTicks = plugin.getConfig().getLong("settings.steal-cooldown", 0L);
        if (cdTicks > 0) stealCooldowns.put(thief.getUniqueId(), now + cdTicks * 50L);

        thief.getWorld().spawnParticle(Particle.LARGE_SMOKE, thief.getLocation(), 20, 0.5, 0.5, 0.5, 0.1);
        thief.getWorld().spawnParticle(Particle.EXPLOSION, thief.getLocation(), 3, 0.3, 0.3, 0.3, 0.01);
        thief.playSound(thief.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.0f, 0.5f);

        thief.sendMessage(ChatColor.DARK_RED + "You stole " + ChatColor.RED + stolen.getName()
                + ChatColor.DARK_RED + " from " + ChatColor.RED + target.getName() + "!");
        target.sendMessage(ChatColor.RED + thief.getName() + ChatColor.DARK_RED
                + " stole your " + ChatColor.RED + stolen.getName() + ChatColor.DARK_RED + "!");
    }

    // ===== Saving / loading =====

    public void savePlayerData(Player player) {
        List<String> names = new ArrayList<>();
        for (SuperPower p : getPowers(player)) names.add(p.name());
        data.set("players." + player.getUniqueId(), names);
        saveAll();
    }

    public void saveAll() {
        try {
            plugin.getDataFolder().mkdirs();
            data.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save data.yml: " + e.getMessage());
        }
    }

    public void loadPlayerData(Player player) {
        UUID uuid = player.getUniqueId();
        if (!playerPowers.containsKey(uuid)) {
            Set<SuperPower> powers = new HashSet<>();
            for (String name : data.getStringList("players." + uuid)) {
                try {
                    powers.add(SuperPower.valueOf(name));
                } catch (IllegalArgumentException ignored) {
                }
            }
            playerPowers.put(uuid, powers);
        }
        giveMissingItems(player);
        enableActionPowers(player);
    }
}

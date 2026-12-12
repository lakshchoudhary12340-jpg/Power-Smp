package com.superhero.powers;

import org.bukkit.Material;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.*;

public enum SuperPower {

    FLIGHT(
        "Flight",
        ChatColor.AQUA + "Fly like Superman, sprint to rocket forward",
        Material.FEATHER,
        PowerCategory.MOVEMENT,
        0, 0, true, true
    ),
    SUPER_SPEED(
        "Super Speed",
        ChatColor.YELLOW + "Blaze across the world at incredible speed",
        Material.SUGAR,
        PowerCategory.MOVEMENT,
        0, 0, true, true
    ),
    SUPER_STRENGTH(
        "Super Strength",
        ChatColor.RED + "Crush blocks and deal devastating blows",
        Material.IRON_SWORD,
        PowerCategory.COMBAT,
        0, 0, true, true
    ),
    GRAVITY_CONTROL(
        "Gravity Control",
        ChatColor.DARK_PURPLE + "Lift blocks and players with your mind",
        Material.ENDER_PEARL,
        PowerCategory.MOVEMENT,
        0, 0, true, true
    ),
    FIRE_BLAST(
        "Fire Blast",
        ChatColor.RED + "Hurl fireballs and unleash devastating blasts",
        Material.BLAZE_ROD,
        PowerCategory.COMBAT,
        0, 0, true, true
    ),
    ICE_POWER(
        "Ice Power",
        ChatColor.AQUA + "Freeze enemies and create ice paths",
        Material.PACKED_ICE,
        PowerCategory.COMBAT,
        0, 0, true, true
    ),
    TELEPORTATION(
        "Teleportation",
        ChatColor.LIGHT_PURPLE + "Blink short distances or teleport to players",
        Material.ENDER_EYE,
        PowerCategory.MOVEMENT,
        0, 0, true, true
    ),
    INVISIBILITY(
        "Invisibility",
        ChatColor.GRAY + "Vanish from sight and move unseen",
        Material.COMMAND_BLOCK,
        PowerCategory.UTILITY,
        0, 0, true, true
    ),
    TIME_STOP(
        "Time Stop",
        ChatColor.GOLD + "Freeze time around you for a brief moment",
        Material.CLOCK,
        PowerCategory.UTILITY,
        0, 0, true, false
    ),
    POWER_STEAL(
        "Power Steal",
        ChatColor.DARK_RED + "Steal the powers of another player",
        Material.WITHER_SKELETON_SKULL,
        PowerCategory.UTILITY,
        0, 0, false, false
    );

    private final String name;
    private final String description;
    private final Material icon;
    private final PowerCategory category;
    private final int cooldownTicks;
    private final int maxDurationTicks;
    private final boolean toggleable;
    private final boolean availableToAll;

    SuperPower(String name, String description, Material icon, PowerCategory category,
               int cooldownTicks, int maxDurationTicks, boolean toggleable, boolean availableToAll) {
        this.name = name;
        this.description = description;
        this.icon = icon;
        this.category = category;
        this.cooldownTicks = cooldownTicks;
        this.maxDurationTicks = maxDurationTicks;
        this.toggleable = toggleable;
        this.availableToAll = availableToAll;
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public Material getIcon() { return icon; }
    public PowerCategory getCategory() { return category; }
    public int getCooldownTicks() { return cooldownTicks; }
    public int getMaxDurationTicks() { return maxDurationTicks; }
    public boolean isToggleable() { return toggleable; }
    public boolean isAvailableToAll() { return availableToAll; }

    public enum PowerCategory {
        MOVEMENT("Movement"),
        COMBAT("Combat"),
        UTILITY("Utility");

        private final String displayName;
        PowerCategory(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    /** Action powers are used by clicking the item; they only work while switched ON. */
    public boolean isAction() {
        return this == GRAVITY_CONTROL || this == FIRE_BLAST || this == TELEPORTATION || this == POWER_STEAL;
    }

    public static List<SuperPower> getPowersByCategory(PowerCategory category) {
        List<SuperPower> result = new ArrayList<>();
        for (SuperPower p : values()) {
            if (p.category == category && p != POWER_STEAL) result.add(p);
        }
        return result;
    }

    public static SuperPower fromName(String name) {
        for (SuperPower p : values()) {
            if (p.name.equalsIgnoreCase(name) || p.name().equalsIgnoreCase(name)) return p;
        }
        return null;
    }
}
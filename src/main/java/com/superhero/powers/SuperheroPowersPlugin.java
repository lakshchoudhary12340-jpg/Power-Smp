package com.superhero.powers;

import org.bukkit.plugin.java.JavaPlugin;

public class SuperheroPowersPlugin extends JavaPlugin {

    private static SuperheroPowersPlugin instance;
    private PowerManager powerManager;
    private PowerEffects effects;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        powerManager = new PowerManager(this);
        effects = new PowerEffects(this, powerManager);

        new PowerCommand(this, powerManager);

        getServer().getPluginManager().registerEvents(new PowerListener(this, powerManager, effects), this);
        getServer().getPluginManager().registerEvents(new PowerClickHandler(this, powerManager), this);
        getServer().getPluginManager().registerEvents(new PowerStealHandler(this, powerManager), this);

        // Players already online (e.g. after /reload)
        getServer().getOnlinePlayers().forEach(powerManager::loadPlayerData);

        getLogger().info("SuperheroPowers enabled!");
    }

    @Override
    public void onDisable() {
        if (powerManager != null) {
            getServer().getOnlinePlayers().forEach(powerManager::deactivateAllPowers);
            powerManager.saveAll();
        }
        getLogger().info("SuperheroPowers disabled.");
    }

    public PowerEffects getEffects() {
        return effects;
    }

    public static SuperheroPowersPlugin getInstance() {
        return instance;
    }
}

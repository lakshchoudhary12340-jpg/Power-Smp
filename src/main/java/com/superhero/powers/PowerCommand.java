package com.superhero.powers;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.*;

public class PowerCommand implements CommandExecutor {

    private final SuperheroPowersPlugin plugin;
    private final PowerManager powerManager;

    public PowerCommand(SuperheroPowersPlugin plugin, PowerManager powerManager) {
        this.plugin = plugin;
        this.powerManager = powerManager;
        plugin.getCommand("powers").setExecutor(this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatColor.RED + "This command can only be used by players.");
                return true;
            }
            new PowerMenuGUI(plugin, powerManager).open(player);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "list":
                if (!(sender instanceof Player listPlayer)) {
                    sender.sendMessage(ChatColor.RED + "This command can only be used by players.");
                    return true;
                }
                showPowers(listPlayer);
                break;
            case "give":
            case "take": {
                if (!sender.hasPermission("superhero.powers.all")) {
                    sender.sendMessage(ChatColor.RED + "You don't have permission.");
                    return true;
                }
                if (args.length < 3) {
                    sender.sendMessage(ChatColor.YELLOW + "Usage: /powers " + sub + " <player> <power>");
                    return true;
                }
                Player target = Bukkit.getPlayer(args[1]);
                if (target == null) {
                    sender.sendMessage(ChatColor.RED + "Player not found.");
                    return true;
                }
                SuperPower power = SuperPower.fromName(args[2]);
                if (power == null) {
                    sender.sendMessage(ChatColor.RED + "Unknown power. Available: " + String.join(", ", getAllPowerNames()));
                    return true;
                }
                if (sub.equals("give")) {
                    powerManager.markChosen(target);
                    powerManager.givePower(target, power);
                    sender.sendMessage(ChatColor.GREEN + "Gave " + power.getName() + " to " + target.getName());
                } else {
                    powerManager.removePower(target, power);
                    sender.sendMessage(ChatColor.GREEN + "Removed " + power.getName() + " from " + target.getName());
                }
                break;
            }
            case "reset": {
                if (!sender.hasPermission("superhero.powers.all")) {
                    sender.sendMessage(ChatColor.RED + "You don't have permission.");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.YELLOW + "Usage: /powers reset <player>");
                    return true;
                }
                Player target = Bukkit.getPlayer(args[1]);
                if (target == null) {
                    sender.sendMessage(ChatColor.RED + "Player not found.");
                    return true;
                }
                powerManager.resetPlayer(target);
                sender.sendMessage(ChatColor.GREEN + target.getName() + " can choose a new power again.");
                break;
            }
            case "reload":
                if (!sender.hasPermission("superhero.powers.all")) {
                    sender.sendMessage(ChatColor.RED + "You don't have permission.");
                    return true;
                }
                plugin.reloadConfig();
                sender.sendMessage(ChatColor.GREEN + "Superhero powers config reloaded.");
                break;
            default:
                sender.sendMessage(ChatColor.YELLOW + "Usage: /powers [list|give <player> <power>|take <player> <power>|reset <player>|reload]");
                break;
        }
        return true;
    }

    private void showPowers(Player player) {
        Set<SuperPower> powers = powerManager.getPowers(player);
        player.sendMessage(ChatColor.AQUA + "=== Your Superhero Powers ===");
        if (powers.isEmpty()) {
            player.sendMessage(ChatColor.GRAY + "No powers yet. Use /powers to open the menu.");
            return;
        }
        for (SuperPower p : powers) {
            boolean active = powerManager.isPowerActive(player, p);
            String status = active ? ChatColor.GREEN + "[ON]" : ChatColor.RED + "[OFF]";
            player.sendMessage(ChatColor.GREEN + "- " + p.getName() + " " + status);
        }
    }

    private List<String> getAllPowerNames() {
        List<String> names = new ArrayList<>();
        for (SuperPower p : SuperPower.values()) names.add(p.name());
        return names;
    }
}

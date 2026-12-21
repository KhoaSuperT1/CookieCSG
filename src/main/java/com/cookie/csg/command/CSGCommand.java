package com.cookie.csg.command;

import com.cookie.csg.CookieCSGPlugin;
import com.cookie.csg.model.WeaponDefinition;
import com.cookie.csg.model.WeaponMode;
import com.cookie.csg.model.WeaponType;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class CSGCommand implements CommandExecutor, TabCompleter {

    private final CookieCSGPlugin plugin;

    public CSGCommand(CookieCSGPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player) {
                plugin.getGuiManager().openMainMenu(player);
                return true;
            }
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "gui", "editor" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(ChatColor.RED + "Only players can open GUI Editor.");
                    return true;
                }
                plugin.getGuiManager().openMainMenu(player);
                return true;
            }
            case "create" -> {
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.RED + "Usage: /csg create <weapon_id> [type] [default|model]");
                    return true;
                }
                String cleanId = args[1].toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
                if (cleanId.isBlank()) {
                    sender.sendMessage(ChatColor.RED + "Invalid weapon id.");
                    return true;
                }
                if (plugin.getWeaponManager().getWeapons().containsKey(cleanId)) {
                    sender.sendMessage(ChatColor.RED + "Weapon already exists: " + cleanId);
                    return true;
                }
                WeaponType type = WeaponType.RIFLE;
                if (args.length >= 3) {
                    try {
                        type = WeaponType.valueOf(args[2].toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException ex) {
                        sender.sendMessage(ChatColor.RED + "Unknown weapon type: " + args[2]);
                        return true;
                    }
                }
                WeaponMode mode = args.length >= 4
                    ? WeaponMode.fromString(args[3], WeaponMode.DEFAULT)
                    : WeaponMode.DEFAULT;
                WeaponDefinition created = plugin.getWeaponManager().createWeapon(cleanId, type, mode);
                sender.sendMessage(ChatColor.GREEN + "Created weapon " + cleanId + " (" + type.name() + ", mode: " + mode.getConfigValue() + ").");
                if (sender instanceof Player player && created != null) {
                    plugin.getGuiManager().openWeaponEditor(player, created);
                }
                return true;
            }
            case "edit" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(ChatColor.RED + "Only players can edit weapons.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(ChatColor.RED + "Usage: /csg edit <weapon_id>");
                    return true;
                }
                WeaponDefinition weapon = plugin.getWeaponManager().getWeapon(args[1]);
                if (weapon == null) {
                    player.sendMessage(ChatColor.RED + "Weapon not found: " + args[1]);
                    return true;
                }
                plugin.getGuiManager().openWeaponEditor(player, weapon);
                return true;
            }
            case "give" -> {
                if (args.length < 3) {
                    sender.sendMessage(ChatColor.RED + "Usage: /csg give <player> <weapon_id>");
                    return true;
                }
                Player target = Bukkit.getPlayer(args[1]);
                if (target == null) {
                    sender.sendMessage(ChatColor.RED + "Player offline: " + args[1]);
                    return true;
                }
                WeaponDefinition weapon = plugin.getWeaponManager().getWeapon(args[2]);
                if (weapon == null) {
                    sender.sendMessage(ChatColor.RED + "Weapon not found: " + args[2]);
                    return true;
                }
                ItemStack item = plugin.getWeaponManager().buildItemStack(weapon);
                target.getInventory().addItem(item);
                if (plugin.getAnimationEngine() != null) {
                    plugin.getAnimationEngine().syncHeldWeaponState(target);
                }
                String coloredName = ChatColor.translateAlternateColorCodes('&', weapon.getDisplayName());
                target.sendMessage(ChatColor.GREEN + "Received weapon: " + coloredName);
                sender.sendMessage(ChatColor.GREEN + "Gave " + coloredName + ChatColor.GREEN + " to " + target.getName());
                return true;
            }
            case "list" -> {
                sender.sendMessage(ChatColor.GOLD + "=== Registered CSG Weapons (" + plugin.getWeaponManager().getWeapons().size() + ") ===");
                for (WeaponDefinition w : plugin.getWeaponManager().getWeapons().values()) {
                    sender.sendMessage(ChatColor.YELLOW + "- " + w.getId() + " (" + w.getType().name() + "): " + ChatColor.RESET + ChatColor.translateAlternateColorCodes('&', w.getDisplayName()));
                }
                return true;
            }
            case "reload" -> {
                plugin.reloadPluginConfig();
                plugin.getWeaponManager().loadWeapons();
                sender.sendMessage(ChatColor.GREEN + "CookieCSG configurations and weapons reloaded.");
                return true;
            }
            case "shader" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(ChatColor.RED + "Only players can toggle weapon shader visuals.");
                    return true;
                }
                if (!player.hasPermission("cookiecsg.use")) {
                    player.sendMessage(ChatColor.RED + "You do not have permission to use this command.");
                    return true;
                }
                if (args.length < 2 || args[1].equalsIgnoreCase("status")) {
                    sendShaderStatus(player);
                    return true;
                }
                String mode = args[1].toLowerCase(Locale.ROOT);
                if (mode.equals("on")) {
                    plugin.setShaderEnabledFor(player.getUniqueId(), true);
                    if (plugin.getAnimationEngine() != null) {
                        plugin.getAnimationEngine().refreshShaderVisual(player);
                    }
                    if (!plugin.isShaderSupportedOnServer()) {
                        player.sendMessage(ChatColor.YELLOW + "Your shader preference is " + ChatColor.GREEN + "ON" + ChatColor.YELLOW + ", but shaders are " + ChatColor.RED + "AUTO-DISABLED on MC " + resolveServerVersionLabel() + ChatColor.YELLOW + " (vanilla passthrough active).");
                    } else if (!plugin.isShaderEnabled()) {
                        player.sendMessage(ChatColor.YELLOW + "Your shader preference is " + ChatColor.GREEN + "ON" + ChatColor.YELLOW + ", but shaders are " + ChatColor.RED + "DISABLED globally" + ChatColor.YELLOW + " by the server.");
                    } else {
                        player.sendMessage(ChatColor.GREEN + "Weapon shaders enabled." + ChatColor.GRAY + " (Use /csg shader off for Iris/OptiFine fallback)");
                    }
                    return true;
                }
                if (mode.equals("off")) {
                    plugin.setShaderEnabledFor(player.getUniqueId(), false);
                    if (plugin.getAnimationEngine() != null) {
                        plugin.getAnimationEngine().refreshShaderVisual(player);
                    }
                    player.sendMessage(ChatColor.YELLOW + "Weapon shaders disabled." + ChatColor.GRAY + " Pure vanilla textures active.");
                    return true;
                }
                player.sendMessage(ChatColor.RED + "Usage: /csg shader <on|off|status>");
                return true;
            }
            default -> {
                sendHelp(sender);
                return true;
            }
        }
    }

    private void sendShaderStatus(Player player) {
        if (!plugin.isShaderSupportedOnServer()) {
            player.sendMessage(ChatColor.YELLOW + "Weapon shaders: " + ChatColor.RED + "AUTO-DISABLED on MC " + resolveServerVersionLabel() + ChatColor.GRAY + " (vanilla passthrough active)");
            return;
        }
        if (!plugin.isShaderEnabled()) {
            player.sendMessage(ChatColor.YELLOW + "Weapon shaders: " + ChatColor.RED + "DISABLED globally" + ChatColor.GRAY + " (fallback active)");
            return;
        }
        Boolean override = plugin.getPlayerShaderOverride(player.getUniqueId());
        boolean effective = plugin.isShaderEnabledFor(player);
        if (effective) {
            player.sendMessage(ChatColor.YELLOW + "Weapon shaders: " + ChatColor.GREEN + "ON" + (override == null ? ChatColor.GRAY + " (default)" : ""));
        } else {
            player.sendMessage(ChatColor.YELLOW + "Weapon shaders: " + ChatColor.RED + "OFF" + ChatColor.GRAY + (override == null ? " (fallback active, default)" : " (fallback active)"));
        }
    }

    private String resolveServerVersionLabel() {
        try {
            String ver = Bukkit.getMinecraftVersion();
            return (ver != null && !ver.isBlank()) ? ver : "this version";
        } catch (Throwable ignored) {
            return "this version";
        }
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "=== CookieCSG Weapon System ===");
        sender.sendMessage(ChatColor.YELLOW + "/csg editor" + ChatColor.GRAY + " - Open In-Game GUI Editor");
        sender.sendMessage(ChatColor.YELLOW + "/csg create <id> [type] [default|model]" + ChatColor.GRAY + " - Create new weapon");
        sender.sendMessage(ChatColor.YELLOW + "/csg edit <id>" + ChatColor.GRAY + " - Edit weapon directly in GUI");
        sender.sendMessage(ChatColor.YELLOW + "/csg give <player> <id>" + ChatColor.GRAY + " - Give weapon item");
        sender.sendMessage(ChatColor.YELLOW + "/csg list" + ChatColor.GRAY + " - List all weapons");
        sender.sendMessage(ChatColor.YELLOW + "/csg shader <on|off|status>" + ChatColor.GRAY + " - Toggle core shader visuals");
        sender.sendMessage(ChatColor.YELLOW + "/csg reload" + ChatColor.GRAY + " - Hot-reload weapons from YAML");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> list = Arrays.asList("editor", "gui", "create", "edit", "give", "list", "reload", "shader");
            List<String> filtered = new ArrayList<>();
            for (String s : list) {
                if (s.startsWith(args[0].toLowerCase())) {
                    filtered.add(s);
                }
            }
            return filtered;
        }
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("shader")) {
                String pfx = args[1].toLowerCase(Locale.ROOT);
                List<String> options = new ArrayList<>();
                for (String opt : List.of("on", "off", "status")) {
                    if (opt.startsWith(pfx)) {
                        options.add(opt);
                    }
                }
                return options;
            }
            if (args[0].equalsIgnoreCase("edit")) {
                return filterWeaponCompletions(args[1]);
            }
            if (args[0].equalsIgnoreCase("give")) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) {
                        names.add(p.getName());
                    }
                }
                return names;
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            return filterWeaponCompletions(args[2]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("create")) {
            String pfx = args[2].toUpperCase(Locale.ROOT);
            List<String> types = new ArrayList<>();
            for (WeaponType t : WeaponType.values()) {
                if (t.name().startsWith(pfx)) {
                    types.add(t.name());
                }
            }
            return types;
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("create")) {
            String pfx = args[3].toLowerCase(Locale.ROOT);
            List<String> modes = new ArrayList<>();
            for (String m : List.of("default", "model")) {
                if (m.startsWith(pfx)) {
                    modes.add(m);
                }
            }
            return modes;
        }
        return Collections.emptyList();
    }

    private List<String> filterWeaponCompletions(String prefix) {
        String lowerPrefix = prefix.toLowerCase();
        List<String> candidates = new ArrayList<>(plugin.getWeaponManager().getWeapons().keySet());
        addAliasCompletion(candidates, "csgo_m249", "m249");
        addAliasCompletion(candidates, "csgo_m4a1", "m4a1");
        addAliasCompletion(candidates, "csgo_dark_star", "dark_star");
        addAliasCompletion(candidates, "kar98", "kar98k");
        addAliasCompletion(candidates, "karambit_obsidian", "karambit");
        addAliasCompletion(candidates, "cobra_vanguard", "cobra");
        addAliasCompletion(candidates, "p1911", "m1911");
        List<String> filtered = new ArrayList<>();
        for (String s : candidates) {
            if (s.toLowerCase().startsWith(lowerPrefix)) {
                filtered.add(s);
            }
        }
        return filtered;
    }

    private void addAliasCompletion(List<String> candidates, String canonicalId, String alias) {
        if (plugin.getWeaponManager().getWeapons().containsKey(canonicalId) && !candidates.contains(alias)) {
            candidates.add(alias);
        }
    }
}

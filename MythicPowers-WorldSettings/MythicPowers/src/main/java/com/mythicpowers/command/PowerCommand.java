package com.mythicpowers.command;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.combat.Trust;
import com.mythicpowers.config.ConfigCheck;
import com.mythicpowers.fx.Orbit;
import com.mythicpowers.gui.Reveal;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class PowerCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN = "mythicpowers.admin";
    private static final List<String> PLAYER_SUBS = List.of("help", "info", "list", "cast", "choose", "keybinds", "trust", "untrust",
            "trusted", "hud", "roll", "recipe");
    private static final List<String> ADMIN_SUBS = List.of("reroll", "set", "reset", "resetcd", "resetpicks", "kills", "reload",
            "settings", "givecard", "config", "plugin");
    private static final List<String> PLUGIN_ACTIONS = List.of("on", "off", "toggle", "status");
    private static final String PLUGIN_OFF = "MythicPowers is turned off on this server right now.";
    private static final List<String> SETTINGS_ACTIONS = List.of("enable", "disable", "toggle", "list");
    private static final String NO_USE = "You don't have permission to use powers.";

    private final MythicPowers plugin;

    public PowerCommand(MythicPowers plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // MythicPowers is turned off (/power plugin off): only admins can still use /power, to turn it back on
        if (!plugin.pluginOn() && !sender.hasPermission(ADMIN)) {
            sender.sendMessage(Text.msg(PLUGIN_OFF, NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) {
            if (!(sender instanceof Player p)) {
                help(sender);
                return true;
            }
            if (!plugin.powers().canUse(p) && plugin.pluginOn()) {
                sender.sendMessage(Text.msg(NO_USE, NamedTextColor.RED));
                return true;
            }
            if (plugin.rolls().isRolling(p)) return true;
            if (!plugin.powers().worldEnabled(p.getWorld())) {
                sender.sendMessage(Text.msg(plugin.powers().offReason(p.getWorld()), NamedTextColor.RED));
                // admins still get their settings menu here (that's where powers are turned back on)
                if (p.hasPermission(ADMIN)) {
                    if (!plugin.pluginOn()) pluginStatus(p);
                    plugin.configGui().open(p, "", 0);
                }
                return true;
            }
            if (!plugin.powers().has(p)) plugin.rolls().start(p);
            else plugin.gui().openMain(p);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        // every player command except help needs mythicpowers.use (admin commands check mythicpowers.admin)
        if (sender instanceof Player user && PLAYER_SUBS.contains(sub) && !sub.equals("help")
                && !plugin.powers().canUse(user)) {
            sender.sendMessage(Text.msg(NO_USE, NamedTextColor.RED));
            return true;
        }
        switch (sub) {
            case "help" -> help(sender);
            case "info" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                Power power = plugin.powers().get(p);
                if (power == null) sender.sendMessage(Text.msg("You don't have a power yet. Use /power roll", NamedTextColor.RED));
                else Reveal.card(p, power).forEach(sender::sendMessage);
            }
            case "list" -> list(sender);
            case "recipe" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                plugin.rerollCard().openRecipe(p);
            }
            case "cast" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                Power own = plugin.powers().get(p);
                String usage = "Usage: /power cast <1-" + (own != null ? own.abilityCount() : 3) + ">";
                if (args.length < 2) {
                    sender.sendMessage(Text.msg(usage, NamedTextColor.RED));
                    return true;
                }
                try {
                    plugin.powers().cast(p, Integer.parseInt(args[1]));
                } catch (NumberFormatException ex) {
                    sender.sendMessage(Text.msg(usage, NamedTextColor.RED));
                }
            }
            case "choose" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                // 1.29.0: the "Choose an ability" menu for the first slot they can fill (1 of 3 offered)
                if (!plugin.rolls().isRolling(p)) plugin.choices().open(p);
            }
            case "plugin" -> {
                if (!admin(sender)) return true;
                // /power plugin on|off|toggle|status: the whole plugin, for everyone, without removing it from the server
                String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "status";
                Boolean want = switch (action) {
                    case "on", "enable" -> Boolean.TRUE;
                    case "off", "disable" -> Boolean.FALSE;
                    case "toggle" -> !plugin.pluginOn();
                    default -> null;
                };
                if (want == null) {
                    pluginStatus(sender);
                    return true;
                }
                if (want == plugin.pluginOn()) {
                    sender.sendMessage(Text.msg("MythicPowers is already " + (want ? "ON." : "OFF."), NamedTextColor.GRAY));
                    return true;
                }
                plugin.setPluginOn(want);
                sender.sendMessage(Text.msg(Component.text("MythicPowers is now ", NamedTextColor.GRAY)
                        .append(want ? Component.text("ON", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                                : Component.text("OFF", NamedTextColor.RED).decoration(TextDecoration.BOLD, true))
                        .append(Component.text(want
                                ? ". Everyone's powers, passives and keys work again."
                                : ". Nobody can use powers until you turn it back on with /power plugin on. "
                                + "Players keep their power, kills and picks.", NamedTextColor.GRAY))));
                plugin.warnIfUnsaved(sender);
            }
            case "resetpicks" -> {
                if (!admin(sender)) return true;
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
                if (target == null) {
                    sender.sendMessage(Text.msg("Usage: /power resetpicks <player>", NamedTextColor.RED));
                    return true;
                }
                if (!plugin.powers().has(target)) {
                    sender.sendMessage(Text.msg(target.getName() + " has no power, so there are no abilities to reset.", NamedTextColor.RED));
                    return true;
                }
                plugin.powers().clearChoices(target);
                sender.sendMessage(Text.msg("Reset " + target.getName() + "'s ability picks. They choose again.", NamedTextColor.GREEN));
                if (!target.equals(sender)) {
                    target.sendMessage(Text.msg("Your ability picks were reset, so you can choose your abilities again.", NamedTextColor.YELLOW));
                }
                plugin.choices().prompt(target, 20L);
            }
            case "keybinds", "keys" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                // "keys" is a short way to type it, so it isn't in PLAYER_SUBS: check the permission here
                if (!plugin.powers().canUse(p)) {
                    sender.sendMessage(Text.msg(NO_USE, NamedTextColor.RED));
                    return true;
                }
                keybinds(p);
            }
            case "trust" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                if (!plugin.trust().enabled()) {
                    sender.sendMessage(Text.msg("Trusting players is turned off on this server.", NamedTextColor.RED));
                    return true;
                }
                if (args.length < 2) {
                    // no name: the Trusted Players menu (the spin wheel is an open menu, so not while rolling)
                    if (!plugin.rolls().isRolling(p)) plugin.gui().openTrust(p, 0);
                    return true;
                }
                OfflinePlayer target = Trust.find(args[1]);
                if (target == null) {
                    sender.sendMessage(Text.msg("Nobody called " + args[1] + " has played on this server.", NamedTextColor.RED));
                    return true;
                }
                plugin.trust().trust(p, target);
            }
            case "untrust" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                if (args.length < 2) {
                    sender.sendMessage(Text.msg("Usage: /power untrust <player>  (see who you trust: /power trusted)", NamedTextColor.RED));
                    return true;
                }
                // a name on their own list first, so it also works for someone the server no longer knows by name
                UUID id = null;
                for (UUID trusted : plugin.trust().trusted(p)) {
                    if (Trust.name(trusted).equalsIgnoreCase(args[1])) {
                        id = trusted;
                        break;
                    }
                }
                if (id == null) {
                    OfflinePlayer target = Trust.find(args[1]);
                    if (target != null) id = target.getUniqueId();
                }
                if (id == null) {
                    sender.sendMessage(Text.msg("You don't trust anyone called " + args[1] + ". See who you trust: /power trusted",
                            NamedTextColor.RED));
                    return true;
                }
                plugin.trust().untrust(p, id);
            }
            case "trusted" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                trusted(p);
            }
            case "hud" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                boolean on = !plugin.powers().hudEnabled(p);
                plugin.powers().setHud(p, on);
                sender.sendMessage(Text.msg("Cooldown HUD " + (on ? "enabled" : "disabled") + ".", on ? NamedTextColor.GREEN : NamedTextColor.GRAY));
            }
            case "roll" -> {
                Player p = requirePlayer(sender);
                if (p == null) return true;
                if (plugin.powers().has(p)) {
                    sender.sendMessage(Text.msg("You already have a power! Use a Reverse Card (or ask an admin) to reroll.", NamedTextColor.RED));
                } else {
                    plugin.rolls().start(p);
                }
            }
            case "reroll" -> {
                if (!admin(sender)) return true;
                // /power reroll set <player> <power>: the wheel spins as usual, but lands on the power you pick
                boolean rigged = args.length >= 2 && args[1].equalsIgnoreCase("set");
                Power forced = null;
                Player target;
                if (rigged) {
                    if (args.length < 4) {
                        sender.sendMessage(Text.msg("Usage: /power reroll set <player> <power>", NamedTextColor.RED));
                        return true;
                    }
                    target = Bukkit.getPlayerExact(args[2]);
                    forced = Power.fromId(args[3]);
                    if (target == null || forced == null) {
                        sender.sendMessage(Text.msg("Unknown player or power. Usage: /power reroll set <player> <power>", NamedTextColor.RED));
                        return true;
                    }
                } else {
                    target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player p ? p : null);
                    if (target == null) {
                        sender.sendMessage(Text.msg("Player not found. Usage: /power reroll [player]", NamedTextColor.RED));
                        return true;
                    }
                }
                if (plugin.rolls().isRolling(target)) {
                    sender.sendMessage(Text.msg(target.getName() + " is already rolling.", NamedTextColor.RED));
                    return true;
                }
                if (!plugin.powers().worldEnabled(target.getWorld())) {
                    sender.sendMessage(Text.msg(plugin.pluginOn() ? target.getName() + " is in " + target.getWorld().getName()
                            + ", where powers are disabled. They can't roll there."
                            : "MythicPowers is turned off, so nobody can roll. Turn it on with /power plugin on.", NamedTextColor.RED));
                    return true;
                }
                if (plugin.rolls().start(target, forced)) {
                    if (forced == null) {
                        sender.sendMessage(Text.msg("Rerolling " + target.getName() + "'s power...", NamedTextColor.GREEN));
                    } else {
                        sender.sendMessage(Text.msg(Component.text("Rerolling " + target.getName()
                                + "'s power. The roll will end on ", NamedTextColor.GREEN).append(forced.title())));
                    }
                }
            }
            case "set" -> {
                if (!admin(sender)) return true;
                if (args.length < 3) {
                    sender.sendMessage(Text.msg("Usage: /power set <player> <power>", NamedTextColor.RED));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                Power power = Power.fromId(args[2]);
                if (target == null || power == null) {
                    sender.sendMessage(Text.msg("Unknown player or power.", NamedTextColor.RED));
                    return true;
                }
                if (plugin.rolls().isRolling(target)) {
                    sender.sendMessage(Text.msg(target.getName() + " is rolling right now, try again in a moment.", NamedTextColor.RED));
                    return true;
                }
                plugin.powers().set(target, power);
                if (plugin.powers().worldEnabled(target.getWorld())) {
                    Reveal.play(plugin, target, power, false);
                } else {
                    target.sendMessage(Text.msg(Component.text("Your power is now ", NamedTextColor.GRAY).append(power.title())
                            .append(Component.text(plugin.pluginOn() ? ". It works in worlds where powers are enabled."
                                    : ". It works once MythicPowers is turned back on.", NamedTextColor.GRAY))));
                }
                sender.sendMessage(Text.msg(Component.text("Set " + target.getName() + "'s power to ", NamedTextColor.GREEN).append(power.title())));
            }
            case "reset" -> {
                if (!admin(sender)) return true;
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
                if (target == null) {
                    sender.sendMessage(Text.msg("Usage: /power reset <player>", NamedTextColor.RED));
                    return true;
                }
                if (plugin.rolls().isRolling(target)) {
                    // the spin already saved its result; removing it now would show them a power they don't have
                    sender.sendMessage(Text.msg(target.getName() + " is rolling right now, try again in a moment.", NamedTextColor.RED));
                    return true;
                }
                plugin.powers().set(target, null);
                sender.sendMessage(Text.msg("Removed " + target.getName() + "'s power. They can /power roll again.", NamedTextColor.GREEN));
                target.sendMessage(Text.msg("Your power was removed. Type /power roll to spin again!", NamedTextColor.YELLOW));
            }
            case "resetcd" -> {
                if (!admin(sender)) return true;
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(Text.msg("Player not found.", NamedTextColor.RED));
                    return true;
                }
                plugin.powers().resetCooldowns(target);
                sender.sendMessage(Text.msg("Reset cooldowns for " + target.getName() + ".", NamedTextColor.GREEN));
            }
            case "kills" -> {
                if (!admin(sender)) return true;
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(Text.msg("Usage: /power kills <player> [amount]", NamedTextColor.RED));
                    return true;
                }
                if (args.length >= 3) {
                    try {
                        plugin.powers().setKills(target, Integer.parseInt(args[2]));
                    } catch (NumberFormatException ex) {
                        sender.sendMessage(Text.msg("Amount must be a number.", NamedTextColor.RED));
                        return true;
                    }
                }
                sender.sendMessage(Text.msg(target.getName() + " has " + plugin.powers().kills(target) + " player kills.", NamedTextColor.GREEN));
            }
            case "reload" -> {
                if (!admin(sender)) return true;
                if (plugin.reloadAll()) {
                    sender.sendMessage(Text.msg("Config reloaded.", NamedTextColor.GREEN));
                    // typos, wrong values and settings that don't exist (each one uses its default until it's fixed)
                    ConfigCheck.report(sender, plugin.configProblems());
                } else {
                    sender.sendMessage(Text.msg("config.yml has a mistake and can't be read (the console says where). "
                            + "Nothing was reloaded and the file was not changed.", NamedTextColor.RED));
                }
            }
            case "settings" -> {
                if (!admin(sender)) return true;
                settings(sender, args);
            }
            case "config" -> {
                if (!admin(sender)) return true;
                Player p = requirePlayer(sender);
                if (p == null) return true;
                // /power config [section], e.g. /power config damage  or  /power config powers.void
                // /power config search <words>, /power config changes, /power config problems
                String path = args.length >= 2 ? args[1] : "";
                if (path.equalsIgnoreCase("power") && args.length >= 3) path = "powers." + args[2].toLowerCase(Locale.ROOT);
                else if (path.equalsIgnoreCase("search")) {
                    if (args.length < 3) {
                        sender.sendMessage(Text.msg("Usage: /power config search <words>, like /power config search void cooldown",
                                NamedTextColor.RED));
                        return true;
                    }
                    path = "?search:" + String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
                } else if (path.equalsIgnoreCase("changes")) path = "?changes";
                else if (path.equalsIgnoreCase("problems")) path = "?problems";
                plugin.configGui().open(p, path, 0);
            }
            case "givecard" -> {
                if (!admin(sender)) return true;
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(Text.msg("Usage: /power givecard [player] [amount]", NamedTextColor.RED));
                    return true;
                }
                int amount = 1;
                if (args.length >= 3) {
                    try {
                        amount = Math.max(1, Math.min(64, Integer.parseInt(args[2])));
                    } catch (NumberFormatException ex) {
                        sender.sendMessage(Text.msg("Amount must be a number.", NamedTextColor.RED));
                        return true;
                    }
                }
                target.getInventory().addItem(plugin.rerollCard().create(amount))
                        .values().forEach(left -> target.getWorld().dropItemNaturally(target.getLocation(), left));
                sender.sendMessage(Text.msg("Gave " + target.getName() + " " + amount + " Reverse Card" + (amount == 1 ? "" : "s") + ".", NamedTextColor.GREEN));
            }
            default -> help(sender);
        }
        return true;
    }

    // ------------------------------------------------------------------ /power plugin

    /** "MythicPowers is ON [Turn off]" in chat, with a button that switches it. */
    private void pluginStatus(CommandSender to) {
        boolean on = plugin.pluginOn();
        String cmd = "/power plugin " + (on ? "off" : "on");
        to.sendMessage(Text.msg(Component.text("MythicPowers is ", NamedTextColor.GRAY)
                .append(on ? Component.text("ON", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                        : Component.text("OFF", NamedTextColor.RED).decoration(TextDecoration.BOLD, true))
                .append(Component.text(on ? " for everyone.  " : ": nobody can use powers.  ", NamedTextColor.GRAY))
                .append(Component.text(on ? "[Turn off]" : "[Turn on]", on ? NamedTextColor.RED : NamedTextColor.GREEN)
                        .decoration(TextDecoration.BOLD, true)
                        .clickEvent(ClickEvent.runCommand(cmd))
                        .hoverEvent(HoverEvent.showText(Component.text(cmd, NamedTextColor.YELLOW))))));
    }

    // ------------------------------------------------------------------ /power keybinds

    /** Opens the player's keybinds: every ability of their power with its key, and a click to change it. */
    private void keybinds(Player p) {
        // the spin wheel is an open menu; opening another one would break it
        if (plugin.rolls().isRolling(p)) return;
        Power power = plugin.powers().get(p);
        if (power == null) {
            p.sendMessage(Text.msg("You don't have a power yet! Use /power roll to spin, then pick your keys with /power keybinds.",
                    NamedTextColor.RED));
            return;
        }
        if (!plugin.getConfig().getBoolean("controls.swap-hands", true)) {
            p.sendMessage(Text.msg("Keys don't cast abilities on this server. Use /power cast <1-" + power.abilityCount()
                    + "> (you can bind it to a key with a macro mod).", NamedTextColor.RED));
            return;
        }
        plugin.gui().openKeys(p);
    }

    // ------------------------------------------------------------------ /power trusted

    /** Everyone this player trusts, in chat, each with an [Untrust] button. */
    private void trusted(Player p) {
        List<UUID> list = plugin.trust().trusted(p);
        if (!plugin.trust().enabled()) {
            p.sendMessage(Text.msg("Trusting players is turned off on this server, so your abilities can hurt everyone.",
                    NamedTextColor.GOLD));
        }
        if (list.isEmpty()) {
            p.sendMessage(Text.msg(Component.text("You don't trust anyone yet. ", NamedTextColor.GRAY)
                    .append(Component.text("/power trust <name>", NamedTextColor.YELLOW))
                    .append(Component.text(" keeps your abilities off a player.", NamedTextColor.GRAY))));
            return;
        }
        int max = plugin.trust().max();
        p.sendMessage(Text.msg(Component.text("You trust " + list.size() + (max > 0 ? " of " + max : "")
                + (list.size() == 1 ? " player" : " players") + ". Your abilities won't hurt them:", NamedTextColor.GRAY)));
        for (UUID id : list) {
            String name = Trust.name(id);
            boolean online = Bukkit.getPlayer(id) != null;
            p.sendMessage(Component.text("  ● ", online ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY)
                    .append(Component.text(name, NamedTextColor.WHITE))
                    .append(Component.text(online ? "  online  " : "  offline  ", NamedTextColor.DARK_GRAY))
                    .append(Component.text("[Untrust]", NamedTextColor.RED)
                            .clickEvent(ClickEvent.runCommand("/power untrust " + name))
                            .hoverEvent(HoverEvent.showText(Component.text("Click: your abilities can hurt " + name + " again",
                                    NamedTextColor.RED)))));
        }
    }

    // ------------------------------------------------------------------ /power settings (per-world on/off)

    /**
     * /power settings                          -> the Worlds menu (from the console: every world in chat)
     * /power settings list                     -> every world in chat with an ON/OFF button
     * /power settings enable  [world]          -> turn powers on (default: the world you are in)
     * /power settings disable [world]          -> turn powers off
     * /power settings toggle  [world]          -> flip it
     * Works with any world name, including Multiverse-Core worlds (loaded or not).
     */
    private void settings(CommandSender sender, String[] args) {
        if (args.length < 2 && sender instanceof Player p) {
            plugin.adminGui().openWorlds(p, 0);
            return;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            showWorlds(sender);
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        Boolean enable = switch (action) {
            case "enable", "on" -> Boolean.TRUE;
            case "disable", "off" -> Boolean.FALSE;
            case "toggle" -> null;
            default -> {
                sender.sendMessage(Text.msg("Usage: /power settings <enable|disable|toggle> [world]", NamedTextColor.RED));
                yield null;
            }
        };
        if (enable == null && !action.equals("toggle")) return;

        String worldName;
        if (args.length >= 3) {
            worldName = args[2];
        } else if (sender instanceof Player p) {
            worldName = p.getWorld().getName();
        } else {
            sender.sendMessage(Text.msg("From the console, name the world: /power settings " + action + " <world>", NamedTextColor.RED));
            return;
        }
        World loaded = Bukkit.getWorld(worldName);
        if (loaded == null) {
            // match a loaded world regardless of capital letters
            for (World w : Bukkit.getWorlds()) {
                if (w.getName().equalsIgnoreCase(worldName)) {
                    loaded = w;
                    break;
                }
            }
        }
        if (loaded != null) worldName = loaded.getName();

        boolean target = enable != null ? enable : !plugin.powers().worldEnabled(worldName);
        // saves it and applies it right away to everyone standing in that world
        plugin.powers().changeWorld(worldName, target);

        sender.sendMessage(Text.msg(Component.text("Powers are now ", NamedTextColor.GRAY)
                .append(target ? Component.text("ENABLED", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                        : Component.text("DISABLED", NamedTextColor.RED).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" in ", NamedTextColor.GRAY))
                .append(Component.text(worldName, NamedTextColor.WHITE))
                .append(Component.text(".", NamedTextColor.GRAY))));
        plugin.warnIfUnsaved(sender);
        if (loaded == null) {
            sender.sendMessage(Text.msg("Note: no world called \"" + worldName + "\" is loaded right now. "
                    + "The setting is saved and applies when it loads (e.g. a Multiverse world).", NamedTextColor.YELLOW));
        }
    }

    private void showWorlds(CommandSender sender) {
        // every loaded world (vanilla + Multiverse), plus disabled worlds that aren't loaded right now
        Map<String, World> worlds = new LinkedHashMap<>();
        for (World w : Bukkit.getWorlds()) worlds.put(w.getName(), w);
        for (String name : plugin.powers().disabledWorlds()) {
            boolean known = worlds.keySet().stream().anyMatch(n -> n.equalsIgnoreCase(name));
            if (!known) worlds.put(name, null);
        }
        String here = sender instanceof Player p ? p.getWorld().getName() : null;

        Component bar = Component.text("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━", TextColor.color(0x7A2CFF));
        sender.sendMessage(bar);
        sender.sendMessage(Component.text("  ✦ Power Settings: Worlds ✦", TextColor.color(0xC9A2FF)).decoration(TextDecoration.BOLD, true)
                .append(Component.text("   (click to switch)", NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false)));
        sender.sendMessage(Component.text("  Disabled worlds: no rolls, abilities, passives, HUD or orbs.", NamedTextColor.GRAY));
        if (!plugin.pluginOn()) {
            sender.sendMessage(Component.text("  ⚠ MythicPowers itself is OFF, so powers work nowhere right now. ", NamedTextColor.RED)
                    .append(Component.text("[Turn it on]", NamedTextColor.GREEN)
                            .clickEvent(ClickEvent.runCommand("/power plugin on"))
                            .hoverEvent(HoverEvent.showText(Component.text("/power plugin on", NamedTextColor.YELLOW)))));
        }
        sender.sendMessage(Component.empty());
        for (Map.Entry<String, World> en : worlds.entrySet()) {
            String name = en.getKey();
            World w = en.getValue();
            boolean on = plugin.powers().worldEnabled(name);
            TextComponent.Builder line = Component.text();
            line.append(Component.text("  ● ", on ? NamedTextColor.GREEN : NamedTextColor.RED));
            line.append(Component.text(name, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true));
            if (w != null) {
                line.append(Component.text("  " + envLabel(w) + " · " + w.getPlayers().size() + " online", NamedTextColor.DARK_GRAY));
            } else {
                line.append(Component.text("  not loaded", NamedTextColor.DARK_GRAY));
            }
            line.append(Component.text("  "));
            line.append(on ? Component.text("ON", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                    : Component.text("OFF", NamedTextColor.RED).decoration(TextDecoration.BOLD, true));
            line.append(Component.text("  "));
            String cmd = "/power settings " + (on ? "disable " : "enable ") + name;
            line.append(Component.text(on ? "[Turn off]" : "[Turn on]", on ? NamedTextColor.RED : NamedTextColor.GREEN)
                    .clickEvent(ClickEvent.runCommand(cmd))
                    .hoverEvent(HoverEvent.showText(Component.text(cmd, NamedTextColor.YELLOW))));
            if (name.equals(here)) line.append(Component.text("  ← you are here", NamedTextColor.GOLD));
            sender.sendMessage(line.build());
        }
        sender.sendMessage(Component.empty());
        sender.sendMessage(Component.text("  /power settings <enable|disable|toggle> [world]", NamedTextColor.YELLOW)
                .append(Component.text("  (no world = the one you're in)", NamedTextColor.DARK_GRAY)));
        sender.sendMessage(bar);
    }

    private static String envLabel(World w) {
        return switch (w.getEnvironment()) {
            case NETHER -> "Nether";
            case THE_END -> "End";
            case NORMAL -> "Overworld";
            default -> "Custom";
        };
    }

    // ------------------------------------------------------------------ /power list

    /** Private chat list of every power. Hover a power for its full details. */
    private void list(CommandSender sender) {
        Player viewer = sender instanceof Player p ? p : null;
        Power own = viewer != null ? plugin.powers().get(viewer) : null;
        Component bar = Component.text("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━", TextColor.color(0x7A2CFF));
        sender.sendMessage(bar);
        sender.sendMessage(Component.text("  ✦ All " + Power.values().length + " Powers ✦", TextColor.color(0xC9A2FF))
                .decoration(TextDecoration.BOLD, true)
                .append(Component.text("   (hover a power for details)", NamedTextColor.DARK_GRAY)
                        .decoration(TextDecoration.BOLD, false)));
        for (int r = Rarity.values().length - 1; r >= 0; r--) {
            Rarity rarity = Rarity.values()[r];
            sender.sendMessage(Component.empty());
            sender.sendMessage(Component.text(" ").append(rarity.display()));
            for (Power power : Power.values()) {
                if (power.rarity() != rarity) continue;
                TextComponent.Builder line = Component.text();
                line.append(Component.text("   "));
                Component details = details(viewer, power);
                line.append(Heads.icon(power).hoverEvent(HoverEvent.showText(details)));
                line.append(Component.text(" "));
                line.append(power.title().hoverEvent(HoverEvent.showText(details)));
                line.append(Component.text("  ", NamedTextColor.DARK_GRAY));
                // its abilities and ultimate (every one in its list while players choose them), hover one for what it does
                List<Integer> numbers = new ArrayList<>(plugin.powers().inPlay(power, false));
                numbers.addAll(plugin.powers().inPlay(power, true));
                for (int k = 0; k < numbers.size(); k++) {
                    AbilitySpec a = plugin.powers().spec(power, numbers.get(k));
                    if (k > 0) line.append(Component.text(" · ", NamedTextColor.DARK_GRAY));
                    line.append(Component.text((a.ultimate() ? "✦ " : "") + a.name(), a.ultimate() ? NamedTextColor.WHITE : NamedTextColor.GRAY)
                            .hoverEvent(HoverEvent.showText(Component.text(a.type().label() + (a.ultimate() ? " · Ultimate" : ""),
                                            NamedTextColor.DARK_GRAY)
                                    .append(Component.newline())
                                    .append(Component.text(a.description(), NamedTextColor.GRAY)))));
                }
                if (power == own) line.append(Component.text("  ← YOU", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true));
                sender.sendMessage(line.build());
            }
        }
        sender.sendMessage(bar);
    }

    /** A power's full details for a hover, with the viewer's own keys (null = the server's keys). */
    private Component details(Player viewer, Power power) {
        TextComponent.Builder b = Component.text();
        b.append(Heads.icon(power)).append(Component.text(" "))
                .append(power.title()).append(Component.text("  ")).append(power.rarity().display());
        b.append(Component.newline());
        for (String l : Text.wrap(power.lore(), 40)) {
            b.append(Component.newline()).append(Component.text(l, NamedTextColor.GRAY));
        }
        b.append(Component.newline());
        // its abilities and ultimate, one line each (while players choose: every one it has to choose from)
        boolean mine = viewer != null && plugin.powers().get(viewer) == power;
        boolean choosing = plugin.powers().choosing();
        for (boolean ult : new boolean[]{false, true}) {
            List<Integer> numbers = plugin.powers().inPlay(power, ult);
            String head = choosing ? (ult ? "Ultimates (pick 1 of " + numbers.size() + "):" : "Abilities (pick 2 of " + numbers.size() + "):")
                    : (ult ? "Ultimate:" : "Abilities:");
            b.append(Component.newline()).append(Component.text(head, NamedTextColor.WHITE));
            for (int n : numbers) {
                AbilitySpec a = plugin.powers().spec(power, n);
                // (only while players choose: then their own picks get a ✔)
                boolean chosen = false;
                for (int slot = 1; mine && choosing && slot <= Power.SLOTS; slot++) {
                    if (plugin.powers().chosen(viewer, slot) == n) chosen = true;
                }
                b.append(Component.newline())
                        .append(Component.text((chosen ? " ✔ " : ult ? " ✦ " : " • ") + a.name(),
                                chosen ? NamedTextColor.GREEN : power.theme().text()).decoration(TextDecoration.BOLD, ult))
                        .append(Component.text(" (" + a.type().label() + ")  " + Text.hearts(a.damage())
                                + (a.type().hasFinale() ? " (final blast " + Text.hearts(a.finaleDamage()) + ")" : "") + " · "
                                + Text.num(Math.round(plugin.powers().cooldownSeconds(power, n) * 10) / 10.0) + "s",
                                NamedTextColor.DARK_GRAY));
            }
        }
        double perCast = plugin.powers().maxPerCast();
        if (perCast > 0) {
            b.append(Component.newline()).append(Component.text("✋ One cast never takes more than "
                    + Text.hearts(perCast * 2) + " from a player", NamedTextColor.DARK_GRAY));
        }
        // (a passive that does nothing here, like one that only gave potion effects, isn't shown)
        if (plugin.powers().hasPassive(power)) {
            b.append(Component.newline()).append(Component.newline())
                    .append(Component.text("Passive: ", NamedTextColor.WHITE))
                    .append(Component.text(power.passive().name(), power.theme().text()))
                    .append(Component.newline())
                    .append(Component.text("  " + plugin.powers().passiveDescription(power), NamedTextColor.GRAY));
        }
        // 1.37.0: how its orbs fly around you (fx.Orbit)
        if (plugin.getConfig().getBoolean("vfx.aura-shards", true)) {
            Orbit orbit = Orbit.of(power);
            b.append(Component.newline()).append(Component.newline())
                    .append(Component.text("Orbs: ", NamedTextColor.WHITE))
                    .append(Component.text(orbit.label(), power.theme().text()));
            for (String l : Text.wrap(orbit.sentence(), 40)) {
                b.append(Component.newline()).append(Component.text("  " + l, NamedTextColor.GRAY));
            }
        }
        return b.build();
    }

    private Player requirePlayer(CommandSender sender) {
        if (sender instanceof Player p) return p;
        sender.sendMessage(Text.msg("Only players can do that.", NamedTextColor.RED));
        return null;
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission(ADMIN)) return true;
        sender.sendMessage(Text.msg("You don't have permission.", NamedTextColor.RED));
        return false;
    }

    private void help(CommandSender s) {
        s.sendMessage(Text.msg("Commands:", NamedTextColor.WHITE));
        line(s, "/power", "Open your power menu (or spin if you have none)");
        line(s, "/power list", "See every power (only you see it)");
        line(s, "/power info", "Show your power in chat");
        line(s, "/power cast <slot>", "Cast an ability (1, 2 or 3 = the ultimate)");
        if (plugin.powers().choosing()) line(s, "/power choose", "Choose your next ability (pick 1 of 3)");
        line(s, "/power keybinds", "See the key for each ability and change it");
        if (plugin.trust().enabled()) {
            line(s, "/power trust <player>", "Your abilities won't hurt that player (no name: a menu)");
            line(s, "/power untrust <player>", "Your abilities can hurt them again");
            line(s, "/power trusted", "See who you trust");
        }
        line(s, "/power hud", "Toggle the cooldown bar");
        line(s, "/power roll", "Spin if you don't have a power");
        line(s, "/power recipe", "See how to craft the Reverse Card (reroll)");
        if (s.hasPermission(ADMIN)) {
            line(s, "/power plugin <on|off>", "Turn all of MythicPowers on or off (it stays installed; now "
                    + (plugin.pluginOn() ? "ON" : "OFF") + ")");
            line(s, "/power reroll [player]", "Spin a new power");
            line(s, "/power reroll set <player> <power>", "Spin, but you choose what it lands on");
            line(s, "/power set <player> <power>", "Give a specific power");
            line(s, "/power reset <player>", "Remove a power");
            line(s, "/power resetcd [player]", "Reset cooldowns");
            if (plugin.powers().choosing()) line(s, "/power resetpicks <player>", "Forget their ability picks: they choose again");
            line(s, "/power kills <player> [amount]", "See or set player kills");
            line(s, "/power reload", "Reload config.yml (and list any mistakes in it)");
            line(s, "/power settings", "Menu to turn powers on/off per world (Multiverse too)");
            line(s, "/power givecard [player] [amount]", "Give Reverse Cards (rerolls)");
            line(s, "/power config", "The settings menu: every setting, worlds and players");
            line(s, "/power config search <words>", "Find a setting, like /power config search void cooldown");
            line(s, "/power config changes | problems", "Everything you changed, or the mistakes in config.yml");
            s.sendMessage(Component.text("  Tip: the ⚙ button in the /power menu opens the settings menu too.", NamedTextColor.GOLD));
        }
        s.sendMessage(Component.text("  Reverse Card: ", TextColor.color(0xE8202A))
                .append(Component.text("craft 8 netherite ingots around a nether star, right-click to reroll.", NamedTextColor.GRAY)));
        Player viewer = s instanceof Player pl ? pl : null;
        Power own = viewer != null ? plugin.powers().get(viewer) : null;
        if (own != null) {
            // the player's own keys for their power
            Combo[] keys = plugin.powers().combos(viewer, own);
            TextComponent.Builder line = Component.text().append(Component.text("  Your keys: ", NamedTextColor.GRAY));
            for (int slot = 1; slot <= own.abilityCount(); slot++) {
                line.append(Keys.combo(keys[slot - 1], NamedTextColor.YELLOW))
                        .append(Component.text(Power.isUltimateSlot(slot) ? " ultimate" : " ability " + slot + "  ", NamedTextColor.GRAY));
            }
            s.sendMessage(line.build());
            if (Combo.slotOf(keys, Combo.F) == 0) {
                s.sendMessage(Component.text("  ", NamedTextColor.GRAY)
                        .append(Keys.combo(Combo.F, NamedTextColor.YELLOW))
                        .append(Component.text(" on its own swaps items between your hands like normal.", NamedTextColor.GRAY)));
            }
            if (plugin.powers().customKeys() && plugin.getConfig().getBoolean("controls.swap-hands", true)) {
                // hover: every key they can choose
                s.sendMessage(Component.text("  Change your keys with ", NamedTextColor.GRAY)
                        .append(Component.text("/power keybinds", NamedTextColor.YELLOW)
                                .clickEvent(ClickEvent.runCommand("/power keybinds"))
                                .hoverEvent(HoverEvent.showText(Keys.choicesHover())))
                        .append(Component.text(" (hover to see every key you can choose).", NamedTextColor.GRAY)));
            }
        } else {
            Combo[] normal = Power.defaultCombos(3);
            s.sendMessage(Component.text("  Controls: ", NamedTextColor.GRAY)
                    .append(Keys.combo(normal[0], NamedTextColor.YELLOW)).append(Component.text(" ability 1  ", NamedTextColor.GRAY))
                    .append(Keys.combo(normal[1], NamedTextColor.YELLOW)).append(Component.text(" ability 2  ", NamedTextColor.GRAY))
                    .append(Keys.combo(normal[2], NamedTextColor.YELLOW)).append(Component.text(" ultimate", NamedTextColor.GRAY)));
        }
        if (own != null) {
            // the player's own numbers (powers.<name>.unlock-kills can have their own)
            s.sendMessage(Component.text("  " + own.displayName() + " unlocks ability 2 at " + plugin.powers().requiredKills(own, 2)
                    + " and the ultimate at " + plugin.powers().requiredKills(own, 3) + " player kills.", NamedTextColor.GRAY));
        } else {
            s.sendMessage(Component.text("  Ability 2 unlocks at " + plugin.getConfig().getInt("unlock.ability-2-kills", 5)
                    + " player kills, the ultimate at " + plugin.getConfig().getInt("unlock.ultimate-kills", 20) + ".",
                    NamedTextColor.GRAY));
        }
        if (plugin.powers().choosing()) {
            s.sendMessage(Component.text("  Every power has 5 abilities and 3 ultimates (" + Power.EREBUS.displayName()
                    + ": 7 and 3). You choose: 1 of 3 for ability 1 after your roll, 1 of 3 for ability 2 and for the "
                    + "ultimate when they unlock.", NamedTextColor.GRAY));
        }
    }

    private void line(CommandSender s, String cmd, String desc) {
        s.sendMessage(Component.text("  " + cmd, NamedTextColor.YELLOW).append(Component.text(" - " + desc, NamedTextColor.GRAY)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        boolean admin = sender.hasPermission(ADMIN);
        // while MythicPowers is off only admins can use /power
        if (!admin && !plugin.pluginOn()) return out;
        if (args.length == 1) {
            boolean use = !(sender instanceof Player p) || plugin.powers().canUse(p);
            // choose and resetpicks only mean something while players choose their abilities (choices.enabled)
            boolean choosing = plugin.powers().choosing();
            if (use) {
                for (String s : PLAYER_SUBS) {
                    if (choosing || !s.equals("choose")) out.add(s);
                }
            } else {
                out.add("help");
            }
            if (admin) {
                for (String s : ADMIN_SUBS) {
                    if (choosing || !s.equals("resetpicks")) out.add(s);
                }
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("cast")) out.addAll(List.of("1", "2", "3"));
            else if (sub.equals("trust") && sender instanceof Player self) {
                // everyone online they can see and don't trust yet
                List<UUID> trusted = plugin.trust().trusted(self);
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (o.equals(self) || !self.canSee(o) || trusted.contains(o.getUniqueId())) continue;
                    out.add(o.getName());
                }
            }
            else if (sub.equals("untrust") && sender instanceof Player self) {
                for (UUID id : plugin.trust().trusted(self)) out.add(Trust.name(id));
            }
            else if (admin && sub.equals("settings")) out.addAll(SETTINGS_ACTIONS);
            else if (admin && sub.equals("plugin")) out.addAll(PLUGIN_ACTIONS);
            else if (admin && sub.equals("config")) {
                out.addAll(plugin.getConfig().getKeys(false));
                out.remove("config-version");
                out.addAll(List.of("power", "search", "changes", "problems"));
            }
            else if (admin && List.of("reroll", "set", "reset", "resetcd", "resetpicks", "kills", "givecard").contains(sub)) {
                for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
                if (sub.equals("reroll")) out.add("set");
            }
        } else if (args.length == 3 && admin && args[0].equalsIgnoreCase("reroll") && args[1].equalsIgnoreCase("set")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (args.length == 4 && admin && args[0].equalsIgnoreCase("reroll") && args[1].equalsIgnoreCase("set")) {
            for (Power p : Power.values()) out.add(p.id());
        } else if (args.length == 3 && admin && args[0].equalsIgnoreCase("set")) {
            for (Power p : Power.values()) out.add(p.id());
        } else if (args.length == 3 && admin && args[0].equalsIgnoreCase("config") && args[1].equalsIgnoreCase("power")) {
            for (Power p : Power.values()) out.add(p.id());
        } else if (args.length == 3 && admin && args[0].equalsIgnoreCase("settings")
                && List.of("enable", "disable", "toggle", "on", "off").contains(args[1].toLowerCase(Locale.ROOT))) {
            for (World w : Bukkit.getWorlds()) out.add(w.getName());
            for (String name : plugin.powers().disabledWorlds()) if (!out.contains(name)) out.add(name);
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}

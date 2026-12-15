package com.mythicpowers;

import com.mythicpowers.ability.AbilityEngine;
import com.mythicpowers.combat.Combat;
import com.mythicpowers.combat.Trust;
import com.mythicpowers.command.PowerCommand;
import com.mythicpowers.config.ConfigCheck;
import com.mythicpowers.config.ConfigDocs;
import com.mythicpowers.fx.Aura;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.gui.AdminGui;
import com.mythicpowers.gui.ChoiceGui;
import com.mythicpowers.gui.ConfigGui;
import com.mythicpowers.gui.GuiListener;
import com.mythicpowers.gui.PowersGui;
import com.mythicpowers.gui.RollManager;
import com.mythicpowers.hud.HudTask;
import com.mythicpowers.item.RerollCard;
import com.mythicpowers.listener.KeyCapture;
import com.mythicpowers.listener.PlayerListener;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Archetype;
import com.mythicpowers.power.Passive;
import com.mythicpowers.power.Power;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.format.NamedTextColor;
import com.mythicpowers.power.Rarity;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.mythicpowers.power.PowerManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class MythicPowers extends JavaPlugin {

    private Displays displays;
    private Combat combat;
    private PowerManager powers;
    private AbilityEngine engine;
    private RollManager rolls;
    private PowersGui gui;
    private HudTask hud;
    private Aura aura;
    private RerollCard rerollCard;
    private ConfigGui configGui;
    private AdminGui adminGui;
    /** "Choose an ability" (1.29.0): players pick their 3 abilities, 1 of 3 at a time. */
    private ChoiceGui choices;
    /** "Press a key" in /power keybinds. */
    private KeyCapture keyCapture;
    /** /power trust: whom each player's abilities leave alone. */
    private Trust trust;
    /**
     * True while config.yml has a mistake that YAML can't read. The plugin then keeps the settings it has
     * (the defaults, if it happened at startup) and never saves over the file, so a typo can't wipe it.
     */
    private boolean configBroken;
    /** Mistakes found in config.yml at the last load (ConfigCheck): shown in the console, on reload and in /power config. */
    private List<ConfigCheck.Problem> configProblems = List.of();
    /** Whether MythicPowers was on (plugin.enabled) at the last load, so a switch is noticed however it was made. */
    private boolean pluginWasOn = true;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        configBroken = !configReadable();
        if (configBroken) {
            getLogger().severe("MythicPowers runs on its DEFAULT settings until config.yml is fixed. Your file was not changed.");
        }
        applyDefaults();

        displays = new Displays(this);
        Fx.init(displays);
        aura = new Aura(this);
        trust = new Trust(this);
        combat = new Combat(this);
        powers = new PowerManager(this);
        engine = new AbilityEngine(this);
        rolls = new RollManager(this);
        gui = new PowersGui(this);
        rerollCard = new RerollCard(this);
        configGui = new ConfigGui(this);
        adminGui = new AdminGui(this);
        choices = new ChoiceGui(this);
        keyCapture = new KeyCapture(this);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(combat, this);
        pm.registerEvents(rerollCard, this);
        pm.registerEvents(configGui, this);
        pm.registerEvents(adminGui, this);
        pm.registerEvents(choices, this);
        rerollCard.registerRecipe();
        pm.registerEvents(new PlayerListener(this), this);
        pm.registerEvents(new GuiListener(this), this);

        PowerCommand cmd = new PowerCommand(this);
        PluginCommand pc = getCommand("power");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        hud = new HudTask(this);
        hud.runTaskTimer(this, 20L, 2L);

        for (Player p : Bukkit.getOnlinePlayers()) powers.applyWorld(p);
        if (pm.getPlugin("Multiverse-Core") != null) {
            getLogger().info("Multiverse-Core found: use /power settings to turn powers on or off per world.");
        }
        getLogger().info("MythicPowers enabled with " + Power.values().length + " powers.");
        pluginWasOn = powers.pluginOn();
        if (!pluginWasOn) {
            getLogger().warning("MythicPowers is turned OFF (plugin.enabled: false in config.yml): nobody can use powers. "
                    + "Turn it on with /power plugin on.");
        }
    }

    // ------------------------------------------------------------------ turning the whole plugin on and off

    /**
     * Turns MythicPowers on or off for the whole server (/power plugin on|off, or the switch at the top of /power config)
     * and saves it to config.yml (plugin.enabled), so it stays that way after a restart. The plugin stays loaded, so
     * nothing has to be deleted from the plugins folder. See pluginSwitched for what happens.
     */
    public void setPluginOn(boolean on) {
        getConfig().set("plugin.enabled", on);
        saveConfig();
        reloadAll();
    }

    /** True while MythicPowers is on (plugin.enabled). */
    public boolean pluginOn() {
        return powers == null || powers.pluginOn();
    }

    /**
     * What happens the moment MythicPowers is turned off or on, however that happened (the command, the settings menu,
     * Undo, or config.yml changed by hand and /power reload). Players keep their power, kills, picks, keys and trusted
     * players either way.
     * Off: rolls that are playing stop (the power they rolled stays theirs), the orbs and passive effects go away,
     * the power menus close for everyone but admins, and every key does its normal Minecraft job again. Abilities that
     * were already cast fade out by themselves and can't hurt anyone anymore.
     * On: passives and orbs come back, players without a power get their roll, and anyone with an ability to choose gets
     * the choice menu.
     */
    private void pluginSwitched(boolean on) {
        getLogger().info("MythicPowers was turned " + (on ? "ON." : "OFF (it stays loaded; /power plugin on turns it back on)."));
        if (!on) {
            rolls.shutdown();
            aura.removeAll();
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            powers.applyWorld(p);
            if (on) {
                p.sendActionBar(net.kyori.adventure.text.Component.text("✦ MythicPowers is on again", NamedTextColor.GREEN));
                rolls.autoRollIfNeeded(p, 20L);
                choices.prompt(p, 60L);
                continue;
            }
            keyCapture.cancel(p);
            powers.clearFlash(p);
            if (!p.hasPermission("mythicpowers.admin")) {
                Object top = p.getOpenInventory().getTopInventory().getHolder(false);
                if (top instanceof PowersGui.Holder || top instanceof ChoiceGui.Holder) p.closeInventory();
            }
            p.sendActionBar(net.kyori.adventure.text.Component.text("✖ MythicPowers was turned off", NamedTextColor.GRAY));
        }
    }

    @Override
    public void onDisable() {
        if (hud != null) {
            try {
                hud.cancel();
            } catch (IllegalStateException ignored) {
            }
        }
        if (rolls != null) rolls.shutdown();
        if (rerollCard != null) rerollCard.unregisterRecipe();
        if (aura != null) aura.removeAll();
        if (displays != null) displays.cleanup();
    }

    public Aura aura() { return aura; }

    /**
     * Reloads config.yml from disk and re-applies everything.
     * @return false if config.yml has a mistake: then the settings already loaded are kept and the file is not touched
     */
    public boolean reloadAll() {
        boolean readable = configReadable();
        configBroken = !readable;
        if (readable) reloadConfig();
        applyDefaults(); // saves only if the file could be read
        if (powers != null) {
            // disabled-worlds may have been edited by hand
            for (Player p : Bukkit.getOnlinePlayers()) powers.applyWorld(p);
            // so may plugin.enabled (or it was switched in /power config, or by /power plugin on|off)
            boolean on = powers.pluginOn();
            if (on != pluginWasOn) {
                pluginWasOn = on;
                pluginSwitched(on);
            }
        }
        if (rerollCard != null) rerollCard.registerRecipe();
        return readable;
    }

    /** True while config.yml can't be read: changes work, but are not saved. */
    public boolean configBroken() { return configBroken; }

    /** Tells an admin that a change works for now but could not be saved, because config.yml has a mistake. */
    public void warnIfUnsaved(CommandSender to) {
        if (!configBroken) return;
        to.sendMessage(Text.msg("This works for now but was NOT saved: config.yml has a mistake (see the console). "
                + "Fix the file, then run /power reload.", NamedTextColor.YELLOW));
    }

    /** Never writes over a config.yml that only failed to load because of a mistake in it. */
    @Override
    public void saveConfig() {
        if (configBroken) return;
        super.saveConfig();
    }

    /** False (with the reason in the console) if config.yml has a mistake that YAML can't read. */
    private boolean configReadable() {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.isFile()) return true;
        try {
            new YamlConfiguration().load(file);
            return true;
        } catch (IOException | InvalidConfigurationException ex) {
            getLogger().severe("config.yml has a mistake and can't be read, so it was not loaded or changed: " + ex.getMessage());
            getLogger().severe("Fix it (often a missing space after ':' or a wrong indent), then run /power reload.");
            return false;
        }
    }

    public RerollCard rerollCard() { return rerollCard; }
    public ConfigGui configGui() { return configGui; }
    public AdminGui adminGui() { return adminGui; }
    public ChoiceGui choices() { return choices; }
    public KeyCapture keyCapture() { return keyCapture; }
    public Trust trust() { return trust; }

    /**
     * Writes a settings section for every power (and every ability) into config.yml,
     * plus any new options, without touching values the owner already changed.
     */
    public void applyDefaults() {
        FileConfiguration cfg = getConfig();
        // Every step below up to 1.25 works on the folders powers had before 1.26.0 renamed them all (powers.void,
        // powers.eclipse...): the 1.26.0 step at the end moves them to the new names (Power.oldId -> Power.id).
        int version = cfg.getInt("config-version", 1);
        // 1.34.0: Erebus is called Void again. Its folder and the two settings named after it move back first
        // (powers.erebus -> powers.void...), so every step below finds them where Power.id() says (see voidAgain).
        if (version < 33) voidAgain(cfg);
        // 1.40.0: Umbra is called Eclipse again (and is VoidBorn again). Like Void's, its folder and roll setting move back
        // first (powers.umbra -> powers.eclipse...), so every step below finds them where Power.id() says (eclipseAgain).
        if (version < 39) eclipseAgain(cfg);
        // 1.2.0 rebuilt Eclipse (now Umbra) as a 5-ability power. The 3-ability Eclipse settings in an older
        // config.yml would override the new abilities, so they are replaced once (they have no ability 4).
        if (version < 24 && !cfg.contains("powers.eclipse.abilities.4", true)) cfg.set("powers.eclipse", null);
        // 1.3.0 made the top rarity's effects much stronger and 1.4.0 raised StrikeDown's again. A config.yml
        // from before still holds the old effect strengths; they are raised once, only if the owner never changed them.
        if (version < 2) {
            replaceOldDefault(cfg, "powers.void.vfx-intensity", 2.0, 3.0);
            replaceOldDefault(cfg, "powers.eclipse.vfx-intensity", 2.25, 3.0);
            replaceOldDefault(cfg, "powers.strikedown.vfx-intensity", 2.5, 6.0);
        }
        if (version < 3) {
            replaceOldDefault(cfg, "powers.strikedown.vfx-intensity", 4.5, 6.0);
            cfg.set("config-version", 3);
        }
        // 1.6.0 gave every power of a rarity its own ability types. The abilities that changed have new names and
        // numbers, so their old settings are cleared once and come back below with the new defaults.
        if (version < 4) {
            for (String changed : CHANGED_IN_1_6) cfg.set("powers." + changed, null);
            cfg.set("config-version", 4);
        }
        // 1.6.1 shrank StrikeDown's meteor reach from 1000 to 100 blocks (only if the owner never changed it).
        if (version < 5) {
            replaceOldDefault(cfg, "powers.strikedown.abilities.5.range", 1000.0, 100.0);
            cfg.set("config-version", 5);
        }
        // 1.7.0 gave every power more visual effects and made abilities hit harder (with matching damage caps).
        if (version < 6) {
            replaceOldDefault(cfg, "vfx.intensity", 1.5, 2.0);
            replaceOldDefault(cfg, "damage.multiplier", 1.0, 1.5);
            replaceOldDefault(cfg, "damage.protection.max-per-hit", 8.0, 10.0);
            replaceOldDefault(cfg, "damage.protection.burst-cap", 14.0, 18.0);
            cfg.set("config-version", 6);
        }
        // 1.10.0: rarer powers hit much harder (and their max damage per hit grows with their rarity), and the burst
        // cap no longer shrinks hits to 0.1 hearts. Only settings still at their old defaults are changed.
        if (version < 7) {
            String rm = "damage.rarity-multipliers.";
            replaceOldDefault(cfg, rm + "COMMON", 0.9, 1.0);
            replaceOldDefault(cfg, rm + "RARE", 1.0, 1.2);
            replaceOldDefault(cfg, rm + "EPIC", 1.1, 1.4);
            replaceOldDefault(cfg, rm + "LEGENDARY", 1.2, 1.6);
            replaceOldDefault(cfg, rm + "MYTHIC", 1.35, 1.8);
            replaceOldDefault(cfg, rm + "VOIDBORN", 1.5, 2.0);
            String pr = "damage.protection.";
            replaceOldDefault(cfg, pr + "max-per-hit", 10.0, 8.0);
            replaceOldDefault(cfg, pr + "burst-cap", 18.0, 20.0);
            replaceOldDefault(cfg, pr + "burst-reduction", 0.7, 0.5);
            // the old comments in config.yml describe the old rules, so they are swapped for the new ones
            setComment(cfg, "damage.rarity-multipliers",
                    "Rarer powers hit harder: Common is the weakest, Voidborn the strongest. Every ability's damage is",
                    "multiplied by its power's rarity, and so is the max damage one hit can do (protection.max-per-hit).");
            setComment(cfg, pr + "max-per-hit",
                    "Max damage of one ability hit for a power with rarity multiplier 1.0 (8 = 4 hearts).",
                    "Rarer powers get this times their rarity multiplier: Common 4, Rare 4.8, Epic 5.6,",
                    "Legendary 6.4, Mythic 7.2 and Voidborn 8 hearts per hit. 0 = no limit.");
            setComment(cfg, pr + "burst-cap",
                    "After taking burst-cap ability damage within burst-window-seconds,",
                    "any more ability damage in that window is reduced by burst-reduction (0.5 = 50% less).");
            // (min-per-hit itself comes from the plugin's own config.yml: in hearts since 1.13.0)
            cfg.set("config-version", 7);
        }
        // 1.11.0 made Void the strongest power there is: harder, faster abilities, a real passive, a higher damage cap
        // and by far the most visual effects. Only Void settings still at their old defaults are changed.
        if (version < 8) {
            String v = "powers.void.";
            replaceOldDefault(cfg, v + "vfx-intensity", 3.0, defaultVfx(Power.EREBUS));
            // (since 1.13.0 this multiplier is part of each ability's damage, see convertDamage)
            replaceOldDefault(cfg, v + "damage-multiplier", 1.0, 1.25);
            String fx = v + "passive.effects";
            if (cfg.contains(fx, true) && cfg.isList(fx) && cfg.getStringList(fx).isEmpty()) {
                List<String> effects = new ArrayList<>();
                for (Passive.Buff buff : Power.EREBUS.passive().buffs()) effects.add(Passive.format(buff));
                cfg.set(fx, effects);
            }
            // Void's old numbers per ability: damage, cooldown, radius, range, duration
            double[][] old = {{6, 6, 1.5, 32, 0}, {6, 8, 4, 20, 0}, {3.5, 10, 3, 34, 5}, {8, 14, 0, 24, 30}, {1.5, 100, 10, 0, 120}};
            for (int slot = 1; slot <= old.length; slot++) {
                AbilitySpec now = Power.EREBUS.ability(slot);
                String ab = v + "abilities." + slot + ".";
                double[] o = old[slot - 1];
                replaceOldDefault(cfg, ab + "damage", o[0], now.damage());
                replaceOldDefault(cfg, ab + "cooldown", o[1], now.cooldown());
                replaceOldDefault(cfg, ab + "radius", o[2], now.radius());
                replaceOldDefault(cfg, ab + "range", o[3], now.range());
                replaceOldDefault(cfg, ab + "duration", (int) o[4], now.duration());
            }
            setComment(cfg, "vfx.intensity",
                    "How much of every visual effect there is: 1.0 = normal, 2.0 = double (default).",
                    "From 1.8 up every power also gets extra layers (twin beams, double implosions, a halo on every cast).",
                    "Each power multiplies this by its own vfx-intensity (Eclipse 3.0, StrikeDown 6.0, Void 10.0).",
                    "The total is capped at 10, except Void, which goes up to 20. Lower it if a big fight makes players lag.");
            setComment(cfg, "damage.protection.max-per-hit",
                    "Max damage of one ability hit for a power with rarity multiplier 1.0 (8 = 4 hearts).",
                    "Rarer powers get this times their rarity multiplier: Common 4, Rare 4.8, Epic 5.6,",
                    "Legendary 6.4, Mythic 7.2 and Voidborn 8 hearts per hit. A power whose own damage-multiplier",
                    "is above 1 gets that much more too (Void: 1.25, so 10 hearts). 0 = no limit.");
            cfg.set("config-version", 8);
        }
        // Void's passive briefly also had Resistance I and Regeneration I; they were taken out again. A config.yml that
        // still has exactly that old list gets the new one (a list the owner changed is left alone).
        if (version < 9) {
            String fx = "powers.void.passive.effects";
            List<String> old = List.of("SPEED 2", "STRENGTH 3", "RESISTANCE 1", "REGENERATION 1", "FIRE_RESISTANCE 1");
            if (cfg.contains(fx, true) && cfg.getStringList(fx).equals(old)) {
                List<String> effects = new ArrayList<>();
                for (Passive.Buff buff : Power.EREBUS.passive().buffs()) effects.add(Passive.format(buff));
                cfg.set(fx, effects);
            }
            cfg.set("config-version", 9);
        }
        // 1.12.0: the effects made big fights lag. The per-tick limits are much lower and a new limit caps how many
        // effects can be on screen at once. Only limits still at their old defaults are lowered.
        if (version < 10) {
            replaceOldDefault(cfg, "vfx.max-sparks-per-tick", 500, 150);
            replaceOldDefault(cfg, "vfx.void-extra-sparks-per-tick", 1000, 100);
            replaceOldDefault(cfg, "vfx.custom-particles-per-tick", 250, 100);
            if (!cfg.contains("vfx.max-live-effects", true)) cfg.set("vfx.max-live-effects", 2000);
            setComment(cfg, "vfx.custom-particles-per-tick",
                    "Max custom light motes created per tick for the whole server (keeps huge fights smooth).");
            setComment(cfg, "vfx.max-sparks-per-tick",
                    "Max sparks of light made per tick for the whole server (the flying sparks in bursts, shockwaves and trails).",
                    "Every spark is a small entity sent to every player nearby, so extra ones are skipped to stop lag.",
                    "Lower it if big fights lag, raise it for even more effects. 0 = no limit.");
            setComment(cfg, "vfx.void-extra-sparks-per-tick",
                    "Void is the strongest power and has by far the most effects: once max-sparks-per-tick is used up,",
                    "Void's bursts and shockwaves may still make this many more per tick. 0 = no extra.");
            setComment(cfg, "vfx.max-live-effects",
                    "Max small effects (sparks, motes, glows) on screen at once in the whole server. When there are this many,",
                    "new ones are skipped until some fade. This is what stops huge fights from lagging. 0 = no limit.");
            setComment(cfg, "vfx.intensity",
                    "How much of every visual effect there is: 1.0 = normal, 2.0 = double (default).",
                    "From 1.8 up every power also gets extra layers (twin beams, double implosions, a halo on every cast).",
                    "Each power multiplies this by its own vfx-intensity (Eclipse 3.0, StrikeDown 6.0, Void 10.0).",
                    "The total is capped at 10, except Void, which goes up to 20. Above 2.0 the effects grow more slowly",
                    "(Void's 20 makes about 6x the sparks of 1.0, not 20x). Lower it if a big fight makes players lag.");
            cfg.set("config-version", 10);
        }
        // 1.13.0: damage and cooldowns are simply what config.yml says (see convertDamage)
        if (version < 11) {
            convertDamage(cfg);
            cfg.set("config-version", 11);
        }
        // 1.15.0: nothing makes a hit bigger or smaller than its number anymore (see exactDamage)
        if (version < 12) {
            exactDamage(cfg);
            cfg.set("config-version", 12);
        }
        // 1.16.0: vfx.max-live-effects now also covers beams, pillars, flashes, floor glows and Void's black holes
        if (version < 13) {
            setComment(cfg, "vfx.max-live-effects",
                    "Max effects on screen at once in the whole server: sparks, motes and glows, and also beams, pillars, flashes,",
                    "floor glows and Void's black holes. When there are this many, new ones are skipped until some fade (only how",
                    "an ability looks, never what it does). This is what stops huge fights from lagging. 0 = no limit.");
            cfg.set("config-version", 13);
        }
        // 1.17.0: a new balance. Hits are smaller (no single hit can kill a player from full health) and cooldowns are
        // about twice as long. Only numbers still at their old defaults change; anything the owner set stays.
        if (version < 14) {
            rebalance(cfg);
            cfg.set("config-version", 14);
        }
        // 1.17.1: F swaps items between your hands like normal again, and abilities are cast by holding Shift and tapping
        // F (controls.layout: shift). The old controls, where F alone casts, are still there as controls.layout: classic.
        if (version < 15) {
            if (!cfg.contains("controls.layout", true)) cfg.set("controls.layout", "shift");
            setComment(cfg, "controls.swap-hands",
                    "true = abilities are cast with the Swap Item With Offhand key (F), in the layout below.",
                    "false = F never casts and always swaps hands; players use /power cast <slot> instead.");
            setComment(cfg, "controls.layout", CONTROLS_LAYOUT_COMMENT);
            cfg.set("config-version", 15);
        }
        // 1.18.0: every player can pick their own key for each ability with /power keybinds (controls.custom-keybinds),
        // and a double-tap of Shift, Shift + Jump and Shift + Sprint can cast too
        if (version < 16) {
            if (!cfg.contains("controls.custom-keybinds", true)) cfg.set("controls.custom-keybinds", true);
            setComment(cfg, "controls.swap-hands",
                    "true = keys cast abilities (the layout below, or each player's own keys).",
                    "false = no key casts and F always swaps hands; players use /power cast <slot> instead.");
            setComment(cfg, "controls.double-tap-ticks",
                    "How fast double/triple taps must be, in ticks (6 = 0.3 seconds). Also used for a double-tap of Shift.");
            setComment(cfg, "controls.layout", CONTROLS_LAYOUT_COMMENT);
            setComment(cfg, "controls.custom-keybinds", CUSTOM_KEYBINDS_COMMENT);
            cfg.set("config-version", 16);
        }
        // 1.19.0: /power trust. A player's abilities never hurt the players they trust (trust.enabled, trust.max-trusted)
        if (version < 17) {
            if (!cfg.contains("trust.enabled", true)) cfg.set("trust.enabled", true);
            if (!cfg.contains("trust.max-trusted", true)) cfg.set("trust.max-trusted", 0);
            setComment(cfg, "trust.enabled",
                    "true = players can trust other players with /power trust <name> (or /power -> Trusted Players).",
                    "Their abilities then never hurt the players they trust: no damage, effects, pulls or knockback,",
                    "and their pets are safe too. It works one way: the other player has to trust them back.",
                    "false = abilities hurt everyone again (the lists are kept for when you turn it back on).");
            setComment(cfg, "trust.max-trusted", "The most players one player can trust. 0 = no limit.");
            cfg.set("config-version", 17);
        }
        // 1.20.0: nothing one-shots and weaker powers hit harder. One cast never takes more than damage.max-per-cast
        // from a player, Common to Mythic hit harder (Common 3 instead of 2, Voidborn stays 4.5), Void and StrikeDown
        // have Strength I instead of III and II, and far fewer effects by default plus vfx.auto-reduce against lag.
        // Like every update, only numbers the owner never changed move to the new ones.
        if (version < 18) {
            rebalance120(cfg);
            replaceListIfOld(cfg, "powers.void.passive.effects",
                    List.of("SPEED 2", "STRENGTH 3", "FIRE_RESISTANCE 1"), passiveList(Power.EREBUS));
            replaceListIfOld(cfg, "powers.strikedown.passive.effects",
                    List.of("SPEED 2", "FIRE_RESISTANCE 1", "STRENGTH 2"), passiveList(Power.STARFALL));
            replaceOldDefault(cfg, "vfx.intensity", 2.0, 1.0);
            replaceOldDefault(cfg, "vfx.custom-particles-per-tick", 100, 40);
            replaceOldDefault(cfg, "vfx.custom-particle-spacing", 2, 3);
            replaceOldDefault(cfg, "vfx.max-sparks-per-tick", 150, 50);
            replaceOldDefault(cfg, "vfx.void-extra-sparks-per-tick", 100, 25);
            replaceOldDefault(cfg, "vfx.max-live-effects", 2000, 800);
            replaceOldDefault(cfg, "vfx.aura-orbs", 6, 3);
            if (!cfg.contains("damage.max-per-cast", true)) cfg.set("damage.max-per-cast", 7.0);
            if (!cfg.contains("vfx.auto-reduce", true)) cfg.set("vfx.auto-reduce", true);
            setComment(cfg, "damage.max-per-cast",
                    "The most one ability cast can take from one player, in hearts (a player has 10). Every hit of the cast counts",
                    "together (pulses, bolts, the final blast...), so no ability can kill a player from full health, but two can.",
                    "Mobs aren't limited. 0 = no limit.");
            setComment(cfg, "vfx.auto-reduce",
                    "true = when the server can't keep up, effects are cut down by themselves until it recovers: while a tick takes",
                    "40 ms or more on average every limit above is halved, from 50 ms (the server is behind) it is quartered and the",
                    "light that always floats around players pauses. Only how things look changes, never what abilities do.");
            setComment(cfg, "vfx.intensity",
                    "How much of every visual effect there is: 1.0 = normal (default), 2.0 = double.",
                    "From 1.8 up every power also gets extra layers (twin beams, double implosions, a halo on every cast).",
                    "Each power multiplies this by its own vfx-intensity (Eclipse 3.0, StrikeDown 6.0, Void 10.0).",
                    "The total is capped at 10, except Void, which goes up to 20. Above 2.0 the effects grow more slowly",
                    "(Void's 10 makes about 4.5x the sparks of a normal power). Lower it if a big fight makes players lag.");
            setComment(cfg, "vfx.aura-orbs",
                    "How many orbs circle each player (1-12). Void gets twice as many. Every orb is an entity that follows its",
                    "player and is sent to everyone nearby, so fewer orbs = less lag where many players stand together.");
            cfg.set("config-version", 18);
        }
        // 1.21.0: twenty powers were taken out. Their settings are cleared once, so config.yml and /power config don't
        // keep folders for powers that no longer exist. Players who had one of them get a new spin (RollManager).
        if (version < 19) {
            for (String removed : REMOVED_IN_1_21) cfg.set("powers." + removed, null);
            setComment(cfg, "passives.heal-on-kill-hearts", "Blood: hearts healed per kill.");
            // with half as many powers, a Voidborn weight of 0.2 would make each one twice as likely; 0.1 keeps them
            // about 1 in 3,500 like before (only if the owner never changed it)
            replaceOldDefault(cfg, "rarity-weights.VOIDBORN", 0.2, 0.1);
            setComment(cfg, "rarity-weights.VOIDBORN",
                    "The VOIDBORN powers: Void, Eclipse and StrikeDown. Like every rarity, this weight is per power:",
                    "0.1 = each of the three is about 1 in 3,500 rolls (0.03%) - almost impossible, but possible.");
            cfg.set("config-version", 19);
        }
        // 1.22.0: config.yml was rewritten to be easy to edit by hand: a header with the units and a table of contents,
        // numbered sections, and every setting says what it does and its default. A copy of the old file is kept
        // (config-before-1.22.yml), then the new explanations replace the old comments once. No value changes.
        if (version < 20) {
            backupConfig("config-before-1.22.yml");
            ConfigDocs.refreshComments(cfg);
            cfg.set("config-version", 20);
        }
        // 1.23.0: the roll became the Awakening (roll.style, roll.skippable, roll.dramatic-sky, roll.eclipse-intro).
        // The roll section's explanations (and the header's table of contents) are refreshed once; the new settings
        // get theirs from fillMissingComments below. No value changes.
        if (version < 21) {
            ConfigDocs.refreshComments(cfg, "roll", "rarity-weights", "reroll-card");
            cfg.set("config-version", 21);
        }
        // 1.24.0: 13 more keys players can pick for their abilities (/power keybinds). The controls section's
        // explanations list them, so they are refreshed once. No value changes.
        if (version < 22) {
            ConfigDocs.refreshComments(cfg, "controls");
            cfg.set("config-version", 22);
        }
        // 1.25.0: 18 more keys (the sprint key as a second modifier, double clicks, holding Shift): the controls
        // section's explanations list them, so they are refreshed once more. No value changes.
        if (version < 23) {
            ConfigDocs.refreshComments(cfg, "controls");
            cfg.set("config-version", 23);
        }
        // 1.26.0: every power has a new name (Void is Erebus, StrikeDown Starfall, Eclipse Umbra...). The top rarity is
        // called ??? and holds only Erebus, with a straight 1% chance (rarity-weights.SECRET), and Umbra and Starfall
        // are Mythic now. Every power's folder moves to its new name with all its numbers; see renamePowers.
        if (version < 24) {
            backupConfig("config-before-1.26.yml");
            renamePowers(cfg);
            cfg.set("config-version", 24);
        }
        // 1.27.0: every ability and passive has a new name too. An ability whose name in config.yml is still the 1.26
        // one gets its new name (a name the owner changed stays), and passives.spellweaver-cooldown-reduction is now
        // passives.cooldown-reduction (the Spellweaver passive is Quickcast now). See renameAbilities.
        if (version < 25) {
            renameAbilities(cfg);
            cfg.set("config-version", 25);
        }
        // 1.28.0: Umbra and Starfall have 3 abilities like every Mythic power (they had 5). The abilities they kept move
        // to their new slots with every setting the owner changed (see shrinkToThree). Also new: dying can reset a
        // player's kills (unlock.reset-kills-on-death, off by default; its explanation comes from fillMissingComments).
        if (version < 26) {
            shrinkToThree(cfg);
            ConfigDocs.refreshComments(cfg, "unlock");
            cfg.set("config-version", 26);
        }
        // 1.29.0: players choose their abilities (the new choices: section) out of 100 new ones, and Erebus has 3 slots
        // like every power (it had 5). Every ability keeps its number, so nothing in powers: moves; the new abilities get
        // their own folders below. Erebus's old 5-number unlock-kills list is cut to 3 (see threeSlots), and the
        // explanations that still talked about 5 abilities are rewritten (comments only).
        if (version < 27) {
            threeSlots(cfg);
            ConfigDocs.refreshComments(cfg, "unlock", "ultimates", "controls", "effects", "choices");
            cfg.set("config-version", 27);
        }
        // 1.30.0: plugin.enabled turns all of MythicPowers on or off (/power plugin on|off) without removing it. The
        // header's table of contents gets its line; the setting itself and its explanation come from the defaults.
        if (version < 28) {
            ConfigDocs.refreshComments(cfg, "plugin");
            cfg.set("config-version", 28);
        }
        // 1.30.0 too: Bukkit adds a new section at the very end of an existing file, so plugin: (and 1.29.0's choices:)
        // ended up at the bottom, under every power. Once, every section moves to where a new config.yml has it (plugin:
        // at the top). It runs below, after the new settings are in the file: see ConfigDocs.sortSections.
        // (1.39.0 brings a new section too, abilities:, so it runs once more for every file older than that.)
        boolean sortSections = version < 38;
        if (version < 29) cfg.set("config-version", 29);
        // 1.31.0: damage made for an SMP where everyone wears netherite. Every power hits hard (Common 4 ... Mythic 4.8 and
        // Erebus 5 hearts, an ultimate 1 more, every hit at least 1 heart), straight through armor, Protection, potions and
        // beacons. Like every update, only numbers still at their old default change (see strongerDamage).
        if (version < 30) {
            strongerDamage(cfg, false);
            cfg.set("config-version", 30);
        }
        // The first build of 1.31.0 had soft numbers instead (Common 2.8 hearts, at most 5 per cast, Wither and Poison
        // level I, every Resistance protecting). A config.yml it already updated (version 30) gets the real ones.
        if (version == 30) strongerDamage(cfg, true);
        if (version < 31) cfg.set("config-version", 31);
        // 1.32.0: ten new powers (Bramble, Torrent, Miasma, Volt, Echo, Alchemist, Drakon, Reaper, Fenrir, Djinn). Their
        // folders and every ability's numbers come from the defaults below; the explanations that list powers by name
        // (rarity-weights, and the passives Reaper and Djinn now share) are refreshed once (comments only).
        if (version < 32) {
            ConfigDocs.refreshComments(cfg, "rarity-weights", "passives.heal-on-kill-hearts", "passives.cooldown-reduction");
            cfg.set("config-version", 32);
        }
        // 1.34.0: players don't choose their abilities anymore: every power has its 3 again (its first two abilities and
        // its first ultimate), so choices.enabled is turned off once. No passive gives a potion effect anymore (the new
        // passives.potion-effects, off). The ??? rarity is called VoidBorn and Erebus Void (moved at the top). The
        // explanations that talk about them are rewritten once (comments only).
        if (version < 33) {
            cfg.set("choices.enabled", false);
            ConfigDocs.refreshComments(cfg, "plugin", "roll", "rarity-weights", "choices", "damage", "passives", "vfx");
            cfg.set("config-version", 33);
        }
        // 1.35.0: abilities give no potion effects anymore either (the new effects.potion-effects, off): not to the
        // players they hit and not to their caster. The effects section's explanations say which effects that turns
        // off and what Barriers and Frenzies do without them, so they are rewritten once (comments only).
        if (version < 34) {
            ConfigDocs.refreshComments(cfg, "effects");
            cfg.set("config-version", 34);
        }
        // 1.36.0: a new roll, the Reel of Fate (roll.style: reel), is the default. A server that still has the old
        // default (awakening) gets the reel once; one that picked the wheel keeps it, and awakening can be picked again.
        // The roll section's explanations are rewritten once (they describe the reel now).
        if (version < 35) {
            if ("awakening".equalsIgnoreCase(cfg.getString("roll.style", "awakening").trim())) cfg.set("roll.style", "reel");
            ConfigDocs.refreshComments(cfg, "roll");
            cfg.set("config-version", 35);
        }
        // 1.37.0: the orbs came alive (fx.Aura, fx.Orbit): every power flies them in its own pattern, each orb shows one
        // of the player's abilities (vfx.aura-orb-cooldowns) with a chime when it is ready (vfx.aura-orb-chime), casts
        // flare them out. The explanations of the orb settings are rewritten once (comments only; the two new settings
        // get theirs from fillMissingComments).
        if (version < 36) {
            ConfigDocs.refreshComments(cfg, "vfx.aura-shards", "vfx.aura-orbs", "vfx.aura-orb-distance");
            cfg.set("config-version", 36);
        }
        // 1.38.0: a new bar above the hotbar (hud.PowerBar): every ability's icon and a charge meter with lights,
        // flashes and a shining READY for the ultimate. compact and full are the new bar, and hud.style: classic is
        // the old text bar. The hud section's explanation of the styles is rewritten once (comments only).
        if (version < 37) {
            ConfigDocs.refreshComments(cfg, "hud");
            cfg.set("config-version", 37);
        }
        // 1.39.0: an ability aimed at someone that misses (nobody where you aimed) still goes on cooldown, in the new
        // abilities: section (abilities.cooldown-on-miss, on). The section is moved above powers: by sortSections below and
        // gets its explanation from fillMissingComments; this refreshes the list of sections at the top of the file.
        if (version < 38) {
            ConfigDocs.refreshComments(cfg, "abilities");
            cfg.set("config-version", 38);
        }
        // 1.40.0: Eclipse (Umbra from 1.26.0 to 1.39.0, moved back at the top) is VoidBorn again, next to Void: they share
        // VoidBorn's 1% chance. Twenty new powers came, five each for Legendary, Epic, Rare and Common; their folders come
        // from the defaults below. Eclipse's numbers still at the Mythic defaults become the VoidBorn ones
        // (eclipseVoidBorn), and the explanations that name powers by rarity, or Umbra, are rewritten once (comments only).
        if (version < 39) {
            eclipseVoidBorn(cfg);
            ConfigDocs.refreshComments(cfg, "roll", "rarity-weights", "passives", "vfx.intensity");
            cfg.set("config-version", 39);
        }
        // Reverse Card (craftable reroll) - added for servers that already have a config.yml
        cfg.addDefault("reroll-card.enabled", true);
        cfg.addDefault("reroll-card.craftable", true);
        cfg.addDefault("reroll-card.material", "PAPER");
        cfg.addDefault("reroll-card.custom-model-data", 0);
        // Void's own roll intro and its extra share of sparks (1.11.0; named after Erebus from 1.26.0 to 1.33.0)
        cfg.addDefault("roll.void-intro", true);
        cfg.addDefault("vfx.void-extra-sparks-per-tick", 25);
        // the most small effects on screen at once (1.12.0)
        cfg.addDefault("vfx.max-live-effects", 800);
        // which keys cast abilities (1.17.1): shift = F swaps hands like normal, Shift + F taps cast
        cfg.addDefault("controls.layout", "shift");
        // every player picks their own keys with /power keybinds (1.18.0)
        cfg.addDefault("controls.custom-keybinds", true);
        // /power trust (1.19.0)
        cfg.addDefault("trust.enabled", true);
        cfg.addDefault("trust.max-trusted", 0);
        // dying resets your kills, when the server wants that (1.28.0)
        cfg.addDefault("unlock.reset-kills-on-death", false);
        // all of MythicPowers on or off, without removing it (1.30.0, /power plugin on|off)
        cfg.addDefault("plugin.enabled", true);
        // players choose their abilities, 1 of 3 at a time (1.29.0; off since 1.34.0)
        cfg.addDefault("choices.enabled", false);
        // passives give no potion effects (1.34.0), and abilities none either (1.35.0)
        cfg.addDefault("passives.potion-effects", false);
        cfg.addDefault("effects.potion-effects", false);
        cfg.addDefault("choices.open-automatically", true);
        // what a Barrier and a Frenzy give their caster while they last (1.29.0)
        cfg.addDefault("effects.barrier-resistance-level", 2);
        cfg.addDefault("effects.frenzy-speed-level", 3);
        cfg.addDefault("effects.frenzy-strength-level", 1);
        cfg.addDefault("effects.frenzy-resistance-level", 1);
        // no one-shots, and effects that back off when the server lags (1.20.0)
        cfg.addDefault("damage.max-per-cast", 7.0);
        cfg.addDefault("vfx.auto-reduce", true);
        // each orb shows one of the player's abilities, with a chime when it is ready again (1.37.0)
        cfg.addDefault("vfx.aura-orb-cooldowns", true);
        cfg.addDefault("vfx.aura-orb-chime", true);
        // a missed aimed ability still uses its cooldown (1.39.0)
        cfg.addDefault("abilities.cooldown-on-miss", true);
        for (Power p : Power.values()) {
            String b = "powers." + p.id();
            cfg.addDefault(b + ".enabled", true);
            cfg.addDefault(b + ".roll-weight", -1.0);
            // Umbra and Starfall get three and six times the effects of a normal power (on top of vfx.intensity),
            // and Erebus ten times
            cfg.addDefault(b + ".vfx-intensity", defaultVfx(p));
            // kills needed for ability 2 and the ultimate: default = the unlock: section (every power has 3 slots)
            cfg.addDefault(b + ".unlock-kills", "default");
            // the passive: on/off and its permanent potion effects, like "SPEED 2"
            cfg.addDefault(b + ".passive.enabled", true);
            List<String> effects = new ArrayList<>();
            for (Passive.Buff buff : p.passive().buffs()) effects.add(Passive.format(buff));
            cfg.addDefault(b + ".passive.effects", effects);
            // every ability and ultimate players can choose from (1.29.0: 8 per power, Erebus 10)
            for (int slot = 1; slot <= p.poolSize(); slot++) {
                AbilitySpec a = p.ability(slot);
                String ab = b + ".abilities." + slot;
                cfg.addDefault(ab + ".enabled", true);
                cfg.addDefault(ab + ".name", a.name());
                // in hearts: exactly what one hit does
                cfg.addDefault(ab + ".damage", PowerManager.defaultDamage(p, slot));
                // abilities that end in a big final blast: exactly what that blast does, in hearts
                if (a.type().hasFinale()) cfg.addDefault(ab + ".finale-damage", PowerManager.defaultFinale(p, slot));
                // in seconds, counted from the cast
                cfg.addDefault(ab + ".cooldown", PowerManager.defaultCooldown(p, slot));
                cfg.addDefault(ab + ".radius", a.radius());
                cfg.addDefault(ab + ".range", a.range());
                cfg.addDefault(ab + ".duration", a.duration());
                // what it does to whoever it hits: NONE, SLOW, ROOT, BLIND, BURN...
                cfg.addDefault(ab + ".effect", a.status().name());
            }
        }
        cfg.options().copyDefaults(true);
        // every setting is written into the file, with an explanation above and beside every power and ability
        ConfigDocs.materialize(cfg);
        if (sortSections) ConfigDocs.sortSections(cfg);
        ConfigDocs.fillMissingComments(cfg);
        ConfigDocs.comment(cfg);
        saveConfig();
        checkConfig();
        Fx.configure(!"vanilla".equalsIgnoreCase(cfg.getString("vfx.style", "custom")),
                cfg.getInt("vfx.custom-particles-per-tick", 40),
                cfg.getInt("vfx.custom-particle-spacing", 3));
        Power.useShiftLayout(!"classic".equalsIgnoreCase(cfg.getString("controls.layout", "shift").trim()));
        if (powers != null) powers.reloadSettings();
    }

    /**
     * Looks for mistakes in config.yml (ConfigCheck) and writes them to the console, but only when they changed since the
     * last check, so changes made in /power config don't repeat the same warnings.
     */
    private void checkConfig() {
        List<ConfigCheck.Problem> found = configBroken ? List.of() : ConfigCheck.run(getConfig());
        if (found.equals(configProblems)) return;
        configProblems = List.copyOf(found);
        if (found.isEmpty()) return;
        getLogger().warning(found.size() + " problem" + (found.size() == 1 ? "" : "s")
                + " in config.yml (the default is used for each until it is fixed; /power config -> Problems shows them too):");
        for (ConfigCheck.Problem pr : found) getLogger().warning("  " + pr.path() + ": " + pr.message());
    }

    /** The mistakes found in config.yml the last time it was loaded (empty if there are none). */
    public List<ConfigCheck.Problem> configProblems() { return configProblems; }

    /** Keeps a copy of config.yml as it is on disk right now (before an update changes it). */
    private void backupConfig(String name) {
        File file = new File(getDataFolder(), "config.yml");
        if (configBroken || !file.isFile()) return;
        try {
            Files.copy(file.toPath(), new File(getDataFolder(), name).toPath(), StandardCopyOption.REPLACE_EXISTING);
            getLogger().info("Saved a copy of your old config.yml as " + name + ".");
        } catch (IOException ex) {
            getLogger().warning("Couldn't save a copy of config.yml (" + ex.getMessage() + ").");
        }
    }

    /** The comment above controls.layout (the same text as in the plugin's own config.yml). */
    private static final String[] CONTROLS_LAYOUT_COMMENT = {
            "The keys every player starts with. Players can change their own with /power keybinds.",
            "shift (default): F swaps hands like normal. Hold Shift and tap F once for ability 1,",
            "twice for ability 2, three times for the ultimate (Voidborn powers: 1 to 5 taps).",
            "classic: F alone casts too and can't swap hands. F = ability 1, Shift+F = ability 2,",
            "Shift+F F = ultimate (Voidborn: F, Shift+F, Shift+F F F, Shift+F F, and F F)."};

    /** The comment above controls.custom-keybinds (the same text as in the plugin's own config.yml). */
    private static final String[] CUSTOM_KEYBINDS_COMMENT = {
            "true = every player can pick their own key for each ability with /power keybinds (or /power -> Controls):",
            "\"Press a key\" saves whatever they press, or they pick from the list: Shift + F taps, F taps, Shift + 1-9,",
            "Shift + Q, Shift + left click, a double-tap of Shift, Shift + Jump, Shift + Sprint, or no key.",
            "Any other key (like R) works once they put a Minecraft control on it (Options -> Controls -> Key Binds).",
            "Their keys are saved and stay when they log out.",
            "false = everybody uses the layout above; /power keybinds only shows the keys."};

    /** Every ability that got a new type (and a new name) in 1.6.0, as powers.<this>. */
    private static final String[] CHANGED_IN_1_6 = {
            "strikedown.abilities.2", "strikedown.abilities.3", "strikedown.abilities.4",
            "eclipse.abilities.1", "eclipse.abilities.2", "eclipse.abilities.5",
            "light.abilities.2",
            "dark.abilities.1", "dark.abilities.2", "dark.abilities.3",
            "shadow.abilities.1",
            "inferno.abilities.2",
            "verdant.abilities.1", "verdant.abilities.2",
            "tidal.abilities.1",
            "terra.abilities.1", "terra.abilities.2", "terra.abilities.3",
            "gale.abilities.2",
            "gravity.abilities.1", "gravity.abilities.2",
            "soul.abilities.2", "soul.abilities.3",
            "crystal.abilities.2",
            "venom.abilities.1", "venom.abilities.2", "venom.abilities.3",
            "nebula.abilities.2",
            "phoenix.abilities.2",
            "abyss.abilities.2",
            "quantum.abilities.2", "quantum.abilities.3",
            "nightmare.abilities.1",
            "prism.abilities.2", "prism.abilities.3"
    };

    /** The powers taken out in 1.21.0, as their folder names under powers: in config.yml. */
    private static final String[] REMOVED_IN_1_21 = {
            "astral", "tempest", "verdant", "tidal", "fate", "gorgon", "soul", "venom", "nebula", "abyss",
            "quantum", "nightmare", "prism", "anansi", "hydra", "quetzalcoatl", "anubis", "ouroboros", "banshee", "kitsune"
    };

    /** Visual-effect intensity each power starts with: Erebus by far the most, then Starfall, Umbra, everyone else. */
    private static double defaultVfx(Power p) {
        return switch (p) {
            case EREBUS -> 10.0;
            case STARFALL -> 6.0;
            case UMBRA -> 3.0;
            default -> 1.0;
        };
    }

    /**
     * 1.26.0 (see applyDefaults): moves every power's folder (powers.void -> powers.erebus...) and the settings named
     * after a power to the new names, keeping every number. ??? gets its 1% chance in place of the old Voidborn weight.
     * Umbra's and Starfall's damage still at the old top-rarity default follows the Mythic one (like every update, a
     * number the owner changed stays), and Starfall's first three abilities, which have new types, start over.
     */
    private static void renamePowers(FileConfiguration cfg) {
        for (Power p : Power.values()) {
            String from = "powers." + p.oldId();
            String to = "powers." + p.id();
            if (from.equals(to) || !cfg.isConfigurationSection(from)) continue;
            ConfigurationSection old = cfg.getConfigurationSection(from);
            if (old != null && !cfg.contains(to, true)) {
                for (String key : old.getKeys(true)) {
                    if (old.isConfigurationSection(key)) continue;
                    Object value = old.get(key);
                    cfg.set(to + "." + key, value instanceof List<?> list ? new ArrayList<>(list) : value);
                }
            }
            cfg.set(from, null);
        }
        // (Void's roll.void-intro and vfx.void-extra-sparks-per-tick keep their names: since 1.34.0 it is called Void again.
        // So does roll.eclipse-intro: since 1.40.0 Umbra is called Eclipse again, see eclipseAgain.)
        moveSetting(cfg, "roll.strikedown-intro", "roll.starfall-intro");
        // ??? (the old VOIDBORN) has a straight chance in percent instead of a weight per power: 1 roll in 100
        cfg.set("rarity-weights.VOIDBORN", null);
        cfg.set("rarity-weights." + Rarity.SECRET.name(), Rarity.SECRET.defaultWeight());
        if (cfg.isList("roll.announce-rarities")) {
            List<String> names = new ArrayList<>();
            for (String s : cfg.getStringList("roll.announce-rarities")) {
                Rarity r = Rarity.fromName(s);
                String name = r != null ? r.name() : s;
                if (!names.contains(name)) names.add(name);
            }
            cfg.set("roll.announce-rarities", names);
        }
        // (Umbra's and Starfall's damage still at the old top-rarity default moves to the Mythic one in shrinkToThree,
        // 1.28.0, once their abilities are in the slots they have now.)
        // Starfall's first three abilities have new types (and names), so their old settings start over
        for (int slot = 1; slot <= 3; slot++) cfg.set("powers." + Power.STARFALL.id() + ".abilities." + slot, null);
        // the explanations that name powers or the old rarity are rewritten once (comments only, no value changes)
        ConfigDocs.refreshComments(cfg, "roll", "rarity-weights", "unlock", "ultimates", "passives", "controls", "vfx");
    }

    /**
     * 1.34.0 (see applyDefaults): from 1.26.0 to 1.33.0 Void was called Erebus. Its folder and the settings named after
     * it move back to the Void names, keeping every number: powers.erebus -> powers.void, roll.erebus-intro ->
     * roll.void-intro, vfx.erebus-extra-sparks-per-tick -> vfx.void-extra-sparks-per-tick. (A config.yml from before
     * 1.26.0 already has the Void names, so nothing moves there.)
     */
    private static void voidAgain(FileConfiguration cfg) {
        String from = "powers.erebus";
        String to = "powers." + Power.EREBUS.id();
        if (!from.equals(to) && cfg.isConfigurationSection(from)) {
            ConfigurationSection old = cfg.getConfigurationSection(from);
            if (old != null && !cfg.contains(to, true)) {
                for (String key : old.getKeys(true)) {
                    if (old.isConfigurationSection(key)) continue;
                    Object value = old.get(key);
                    cfg.set(to + "." + key, value instanceof List<?> list ? new ArrayList<>(list) : value);
                }
            }
            cfg.set(from, null);
        }
        moveSetting(cfg, "roll.erebus-intro", "roll.void-intro");
        moveSetting(cfg, "vfx.erebus-extra-sparks-per-tick", "vfx.void-extra-sparks-per-tick");
    }

    /**
     * 1.40.0 (see applyDefaults): from 1.26.0 to 1.39.0 Eclipse was called Umbra (and was Mythic). Its folder and its roll
     * setting move back to the Eclipse names, keeping every number: powers.umbra -> powers.eclipse, roll.umbra-intro ->
     * roll.eclipse-intro. (A config.yml from before 1.26.0 already has the Eclipse names, so nothing moves there.)
     */
    private static void eclipseAgain(FileConfiguration cfg) {
        String from = "powers.umbra";
        String to = "powers." + Power.UMBRA.id();
        if (!from.equals(to) && cfg.isConfigurationSection(from)) {
            ConfigurationSection old = cfg.getConfigurationSection(from);
            if (old != null && !cfg.contains(to, true)) {
                for (String key : old.getKeys(true)) {
                    if (old.isConfigurationSection(key)) continue;
                    Object value = old.get(key);
                    cfg.set(to + "." + key, value instanceof List<?> list ? new ArrayList<>(list) : value);
                }
            }
            cfg.set(from, null);
        }
        moveSetting(cfg, "roll.umbra-intro", "roll.eclipse-intro");
    }

    /**
     * 1.40.0 (see applyDefaults): Eclipse is VoidBorn again, so its damage and final blasts still at the Mythic defaults
     * of 1.31.0 to 1.39.0 move to the VoidBorn ones (5 hearts a hit, an ultimate 6). Numbers the owner changed stay.
     */
    private static void eclipseVoidBorn(FileConfiguration cfg) {
        Power p = Power.UMBRA;
        for (int n = 1; n <= p.poolSize(); n++) {
            String ab = "powers." + p.id() + ".abilities." + n + ".";
            replaceIfOld(cfg, ab + "damage", PowerManager.damage139(p, n), PowerManager.defaultDamage(p, n));
            if (p.ability(n).type().hasFinale()) {
                replaceIfOld(cfg, ab + "finale-damage", PowerManager.finale139(p, n), PowerManager.defaultFinale(p, n));
            }
        }
    }

    /** Gives a setting a new name and keeps its value (unless the new name is in the file already). */
    private static void moveSetting(FileConfiguration cfg, String from, String to) {
        if (!cfg.contains(from, true)) return;
        if (!cfg.contains(to, true)) cfg.set(to, cfg.get(from));
        cfg.set(from, null);
    }

    /**
     * 1.27.0 (see applyDefaults): every ability name in config.yml that is still its 1.26 default gets the new name,
     * and the passives setting that was named after Spellweaver moves to passives.cooldown-reduction.
     */
    private static void renameAbilities(FileConfiguration cfg) {
        for (Power p : Power.values()) {
            String[] old = abilityNames126(p);
            String[] now = abilityNames127(p);
            for (int slot = 1; slot <= Math.min(old.length, now.length); slot++) {
                String path = "powers." + p.id() + ".abilities." + slot + ".name";
                if (cfg.isString(path) && old[slot - 1].equals(cfg.getString(path, "").trim())) {
                    cfg.set(path, now[slot - 1]);
                }
            }
        }
        moveSetting(cfg, "passives.spellweaver-cooldown-reduction", "passives.cooldown-reduction");
        // the explanations that named an old ability or passive are rewritten once (comments only, no value changes)
        ConfigDocs.refreshComments(cfg, "damage.death-messages", "passives");
    }

    /** Every power's ability names in 1.26.0, slot 1 first: the old defaults renameAbilities looks for. */
    static String[] abilityNames126(Power p) {
        return switch (p) {
            case EREBUS -> new String[]{"Rift Lance", "Null Gate", "Oblivion Swarm", "Unmaking", "Event Horizon"};
            case STARFALL -> new String[]{"Lightning Brand", "Thunder Charge", "Heaven's Mace", "Thunderhead", "Wrath of Heaven"};
            case CIPHER -> new String[]{"Zero Point", "Static Erasure", "Absolute Null"};
            case SERAPH -> new String[]{"Sunlance", "Aegis of Light", "Judgement"};
            case NIGHTFALL -> new String[]{"Blood Crescent", "Shackles of Night", "Blood Moon"};
            case WRAITH -> new String[]{"Shade Double", "Silhouette Strike", "Thousand Shades"};
            case UMBRA -> new String[]{"Coronal Ray", "Moonshadow", "Corona Ring", "Totality", "Black Sun"};
            case PANDORA -> new String[]{"Entropy Bolt", "Paradox Wave", "Pandemonium"};
            case EMBER -> new String[]{"Flame Lance", "Flamethrower", "Hellstorm"};
            case GLACIER -> new String[]{"Glacial Shard", "Frost Nova", "Absolute Zero"};
            case VAMPIRE -> new String[]{"Hemorrhage", "Crimson Brand", "Sanguine Maelstrom"};
            case TREMOR -> new String[]{"Earthen Wall", "Earthshaker", "Monolith"};
            case ZEPHYR -> new String[]{"Cyclone Dash", "Wind Blade", "Eye of the Storm"};
            case AEON -> new String[]{"Second Hand", "Rewind", "Stopped World"};
            case GRAVITON -> new String[]{"Graviton Slam", "Gravity Well", "Singularity"};
            case GEODE -> new String[]{"Prism Spike", "Crystal Rampart", "Crystal Cage"};
            case GRIMOIRE -> new String[]{"Arcane Missiles", "Runic Seal", "Grand Ritual"};
            case ASHBORN -> new String[]{"Firewing Dash", "Firebird Dive", "Sunfire Ascension"};
            case ODINSON -> new String[]{"Mjölnir", "Thunderfall", "Hammerfall"};
            case TENGU -> new String[]{"Storm Cleaver", "Storm Cyclone", "Thunder Shrine"};
            default -> new String[0];
        };
    }

    /**
     * Every power's ability names in 1.27.0, slot by slot like abilityNames126. Umbra and Starfall still had five
     * abilities then (1.28.0 cut them to three), so theirs are written out; every other power's are the names of the
     * abilities it had before 1.29.0 (the first ones in its list).
     */
    static String[] abilityNames127(Power p) {
        return switch (p) {
            case UMBRA -> new String[]{"Burning Gaze", "Penumbra", "Ring of Fire", "Moon's Maw", "Dying Star"};
            case STARFALL -> new String[]{"Skybrand", "Bolt Rush", "Meteor Mace", "Cloudburst", "Heavenfall"};
            default -> {
                String[] out = new String[p.originalCount()];
                for (int i = 0; i < out.length; i++) out[i] = p.ability(i + 1).name();
                yield out;
            }
        };
    }

    /**
     * 1.28.0 (see applyDefaults): Umbra and Starfall have 3 abilities instead of 5. The abilities they kept move to
     * their new slot with every setting in them (Umbra: Moon's Maw 4 -> 2, Dying Star 5 -> 3; Starfall: Meteor Mace
     * 3 -> 2, Heavenfall 5 -> 3) and the two each lost are removed. A 5-number unlock-kills list keeps the numbers of
     * the abilities that are left ("default" if it was the old default). Damage still at the old top-rarity default
     * (a config.yml that skipped 1.26) moves to the Mythic one.
     */
    private static void shrinkToThree(FileConfiguration cfg) {
        shrink(cfg, Power.UMBRA, new int[]{1, 4, 5});
        shrink(cfg, Power.STARFALL, new int[]{1, 3, 5});
    }

    /** Keeps the abilities in these old slots (they become slots 1, 2 and 3, in this order) and removes the others. */
    private static void shrink(FileConfiguration cfg, Power p, int[] keep) {
        String base = "powers." + p.id() + ".";
        if (!cfg.isConfigurationSection(base + "abilities")) return;
        // copy what the kept abilities hold first, then rebuild the folder in the new order
        List<Map<String, Object>> kept = new ArrayList<>();
        for (int old : keep) kept.add(leaves(cfg, base + "abilities." + old));
        for (int slot = 1; slot <= 5; slot++) cfg.set(base + "abilities." + slot, null);
        for (int i = 0; i < kept.size(); i++) {
            for (Map.Entry<String, Object> e : kept.get(i).entrySet()) {
                cfg.set(base + "abilities." + (i + 1) + "." + e.getKey(), e.getValue());
            }
        }
        String unlock = base + "unlock-kills";
        if (cfg.isList(unlock)) {
            List<Integer> list = cfg.getIntegerList(unlock);
            if (list.equals(List.of(0, 5, 10, 15, 25))) {
                cfg.set(unlock, "default");
            } else if (list.size() >= 5) {
                cfg.set(unlock, List.of(list.get(keep[0] - 1), list.get(keep[1] - 1), list.get(keep[2] - 1)));
            }
        }
        for (int slot = 1; slot <= p.originalCount(); slot++) {
            String ab = base + "abilities." + slot + ".";
            replaceIfOld(cfg, ab + "damage", PowerManager.damage125(p, slot), PowerManager.defaultDamage(p, slot));
            if (p.ability(slot).type().hasFinale()) {
                replaceIfOld(cfg, ab + "finale-damage", PowerManager.finale125(p, slot), PowerManager.defaultFinale(p, slot));
            }
        }
    }

    /**
     * 1.29.0 (see applyDefaults): every power has 3 slots (Erebus had 5). A 5-number unlock-kills list (Erebus's) becomes
     * "default" when it is still the old default [0, 5, 10, 15, 25]; otherwise it keeps the numbers of ability 1,
     * ability 2 and the ultimate (its first, second and last number). A longer list on any other power is cut the same way.
     */
    private static void threeSlots(FileConfiguration cfg) {
        for (Power p : Power.values()) {
            String unlock = "powers." + p.id() + ".unlock-kills";
            if (!cfg.isList(unlock)) continue;
            List<Integer> list = cfg.getIntegerList(unlock);
            if (list.equals(List.of(0, 5, 10, 15, 25))) {
                cfg.set(unlock, "default");
            } else if (list.size() > Power.SLOTS) {
                cfg.set(unlock, List.of(list.get(0), list.get(1), list.get(list.size() - 1)));
            }
        }
    }

    /**
     * 1.31.0 (see applyDefaults): stronger damage for an SMP where everyone wears netherite. Every ability's damage and
     * final blast still at its old default (the 100 abilities of 1.29.0 too) moves to the new one (PowerManager.
     * defaultDamage / defaultFinale). A number the owner changed stays as it is.
     * @param early the old defaults are those of the first build of 1.31.0 (config-version 30), which also made
     *              damage.max-per-cast 5, Wither and Poison level I and let every Resistance protect: those go back
     *              (7, level II, only a Barrier or Frenzy protects), again only if nobody changed them
     */
    private static void strongerDamage(FileConfiguration cfg, boolean early) {
        for (Power p : Power.values()) {
            for (int n = 1; n <= p.poolSize(); n++) {
                String ab = "powers." + p.id() + ".abilities." + n + ".";
                replaceIfOld(cfg, ab + "damage", early ? PowerManager.damage131early(p, n) : PowerManager.damage130(p, n),
                        PowerManager.defaultDamage(p, n));
                if (p.ability(n).type().hasFinale()) {
                    replaceIfOld(cfg, ab + "finale-damage", early ? PowerManager.finale131early(p, n)
                            : PowerManager.finale130(p, n), PowerManager.defaultFinale(p, n));
                }
            }
        }
        if (!early) return;
        replaceOldDefault(cfg, "damage.max-per-cast", 5.0, 7.0);
        replaceOldDefault(cfg, "effects.wither-level", 1, 2);
        replaceOldDefault(cfg, "effects.poison-level", 1, 2);
        replaceOldDefault(cfg, "damage.resistance-protects", true, false);
        // the explanations the first build wrote go back to the real ones (comments only)
        ConfigDocs.refreshComments(cfg, "damage.max-per-cast", "damage.resistance-protects", "effects.wither-seconds",
                "effects.poison-seconds");
    }

    /** Every value inside a folder, by its path inside that folder (lists copied). Empty if the folder isn't there. */
    private static Map<String, Object> leaves(FileConfiguration cfg, String path) {
        Map<String, Object> out = new LinkedHashMap<>();
        ConfigurationSection sec = cfg.getConfigurationSection(path);
        if (sec == null) return out;
        for (String key : sec.getKeys(true)) {
            if (sec.isConfigurationSection(key)) continue;
            Object value = sec.get(key);
            out.put(key, value instanceof List<?> list ? new ArrayList<>(list) : value);
        }
        return out;
    }

    /**
     * Up to 1.12 an ability's damage was a base number in HP that every hit multiplied by damage.multiplier (1.5),
     * by its power's rarity (damage.rarity-multipliers) and by the power's damage-multiplier, and then cut down to
     * damage.protection.max-per-hit times the rarity. Cooldowns were multiplied by cooldowns.multiplier and the power's
     * cooldown-multiplier. Now an ability's damage is the hearts one hit really does, its cooldown is the real number
     * of seconds, and each power has its own max-damage-per-hit. This works the real numbers out once from the old
     * settings (the server's own changes included), so every ability hits players and recharges exactly as before.
     */
    private static void convertDamage(FileConfiguration cfg) {
        double global = Math.max(0, cfg.getDouble("damage.multiplier", 1.5));
        double perHit = cfg.getDouble("damage.protection.max-per-hit", 8.0);
        boolean protect = cfg.getBoolean("damage.protection.enabled", true);
        double cdGlobal = Math.max(0, cfg.getDouble("cooldowns.multiplier", 1.0));
        for (Power p : Power.values()) {
            // a power that isn't in config.yml yet (added in a later update) simply starts at its defaults
            if (!cfg.contains("powers." + p.oldId(), true)) continue;
            String b = "powers." + p.oldId() + ".";
            double rarity = Math.max(0, cfg.getDouble("damage.rarity-multipliers." + p.rarityBefore126().legacyName(),
                    PowerManager.rarityScale(p.rarityBefore126())));
            double own = Math.max(0, cfg.getDouble(b + "damage-multiplier", p == Power.EREBUS ? 1.25 : 1.0));
            double cdMul = cdGlobal * Math.max(0, cfg.getDouble(b + "cooldown-multiplier", 1.0));
            // the most one hit of this power could do to a player, in HP (0 = no limit)
            double cap = perHit > 0 ? perHit * rarity * Math.max(1.0, own) : 0;
            cfg.set(b + "max-damage-per-hit", PowerManager.hearts(cap / 2.0));
            for (int slot = 1; slot <= p.originalCount(); slot++) {
                String ab = b + "abilities." + slot + ".";
                double hp = Math.max(0, cfg.getDouble(ab + "damage", p.ability(slot).damage())) * global * rarity * own;
                // players never took more than the max per hit anyway, so that is what the ability does now
                if (protect && cap > 0) hp = Math.min(hp, cap);
                cfg.set(ab + "damage", PowerManager.hearts(hp / 2.0));
                if (cdMul != 1.0) {
                    double cd = Math.max(0, cfg.getDouble(ab + "cooldown", p.ability(slot).cooldown())) * cdMul;
                    cfg.set(ab + "cooldown", Math.round(cd * 10) / 10.0);
                }
            }
            cfg.set(b + "damage-multiplier", null);
            cfg.set(b + "cooldown-multiplier", null);
        }
        cfg.set("damage.multiplier", null);
        cfg.set("damage.rarity-multipliers", null);
        cfg.set("damage.protection.max-per-hit", null);
        cfg.set("cooldowns", null);
        // the rest of the protection is in hearts now too
        for (String key : new String[]{"min-per-hit", "burst-cap", "leave-health"}) {
            String path = "damage.protection." + key;
            if (cfg.contains(path, true)) cfg.set(path, Math.round(cfg.getDouble(path) / 2.0 * 100) / 100.0);
        }
        setComment(cfg, "damage",
                "Every ability's damage is set in its power's folder (powers.<name>.abilities.<slot>.damage), in hearts:",
                "exactly what one hit does, nothing is multiplied on top. Cooldowns there are the real seconds.");
        setComment(cfg, "damage.protection",
                "Abilities hurt (players will need to heal), but nobody gets instantly deleted:",
                "you always get a chance to run, heal or fight back. Everything here is in hearts.",
                "(How much one hit of a power can do is that power's own max-damage-per-hit.)");
        setComment(cfg, "damage.protection.burst-cap",
                "After taking this many hearts of ability damage within burst-window-seconds,",
                "any more ability damage in that window is reduced by burst-reduction (0.5 = 50% less).");
        setComment(cfg, "damage.protection.min-per-hit",
                "The burst cap never makes a hit smaller than this many hearts, so abilities",
                "always take a real chunk of health instead of 0.1 hearts. 0 = off.");
        setComment(cfg, "damage.protection.leave-health",
                "The hearts a player is left with instead of dying to one hit.");
        // the explanation of the powers section at the bottom of config.yml
        try {
            if (cfg.getDefaults() instanceof FileConfiguration defaults && !defaults.options().getFooter().isEmpty()) {
                cfg.options().setFooter(defaults.options().getFooter());
            }
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /**
     * Up to 1.14 a hit could still end up bigger or smaller than its number: each power's max-damage-per-hit cut big hits
     * down on players, the protection (burst cap, no one-shots) shrank hits in a fight, blocking with a shield halved the
     * part armor took off, and the big final blasts of some abilities secretly did 1.5x to 6x the ability's damage.
     * Now every hit does exactly its number: those final blasts get their own finale-damage (worked out here from the
     * old settings, so they hit players exactly as hard as before), max-damage-per-hit is gone, and the protection is
     * off (unless the owner had changed it; it can be turned back on in /power config).
     */
    private static void exactDamage(FileConfiguration cfg) {
        boolean protect = cfg.getBoolean("damage.protection.enabled", true);
        for (Power p : Power.values()) {
            // a power that isn't in config.yml yet simply starts at its defaults
            if (!cfg.contains("powers." + p.oldId(), true)) continue;
            String b = "powers." + p.oldId() + ".";
            // the most one hit of this power could do to a player, in hearts (0 = no limit)
            double cap = protect ? Math.max(0, cfg.getDouble(b + "max-damage-per-hit", PowerManager.oldMaxHit(p))) : 0;
            for (int slot = 1; slot <= p.originalCount(); slot++) {
                Archetype type = p.ability(slot).type();
                String ab = b + "abilities." + slot + ".";
                if (!type.hasFinale() || cfg.contains(ab + "finale-damage", true)) continue;
                double finale = Math.max(0, cfg.getDouble(ab + "damage", PowerManager.legacyDamage(p, slot))) * type.oldFinaleMultiplier();
                if (cap > 0) finale = Math.min(finale, cap);
                cfg.set(ab + "finale-damage", PowerManager.hearts(finale));
            }
            cfg.set(b + "max-damage-per-hit", null);
        }
        replaceOldDefault(cfg, "damage.protection.enabled", true, false);
        setComment(cfg, "damage",
                "Every ability's damage is set in its power's folder (powers.<name>.abilities.<slot>.damage), in hearts:",
                "exactly what one hit does, to players and mobs alike. Abilities that end in a big final blast also have",
                "finale-damage: exactly what that blast does. Cooldowns there are the real seconds.");
        setComment(cfg, "damage.protection",
                "Optional protection against fast kills. It is OFF by default, because it makes some hits smaller than",
                "their damage number. Everything here is in hearts.");
        setComment(cfg, "damage.protection.enabled",
                "false = every hit does exactly its damage (default).",
                "true  = after burst-cap hearts in burst-window-seconds further hits are reduced, and a player above",
                "        no-one-shot-above-percent health can't die to one hit.");
        // the explanation of the powers section at the bottom of config.yml
        try {
            if (cfg.getDefaults() instanceof FileConfiguration defaults && !defaults.options().getFooter().isEmpty()) {
                cfg.options().setFooter(defaults.options().getFooter());
            }
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /**
     * 1.17.0: every ability's damage, final blast and cooldown that is still at its 1.16 default moves to the new balance
     * (PowerManager.defaultDamage, defaultFinale and defaultCooldown). Numbers the owner changed are kept.
     */
    private static void rebalance(FileConfiguration cfg) {
        for (Power p : Power.values()) {
            // a power that isn't in config.yml yet simply starts with the new numbers
            if (!cfg.contains("powers." + p.oldId(), true)) continue;
            for (int slot = 1; slot <= p.originalCount(); slot++) {
                String ab = "powers." + p.oldId() + ".abilities." + slot + ".";
                replaceIfOld(cfg, ab + "damage", PowerManager.legacyDamage(p, slot), PowerManager.defaultDamage(p, slot));
                Archetype type = p.ability(slot).type();
                if (type.hasFinale()) {
                    double finale = PowerManager.defaultFinale(p, slot);
                    replaceIfOld(cfg, ab + "finale-damage", PowerManager.legacyFinale(p, slot), finale);
                    // a server that had the protection off when 1.15 worked out the final blasts got them without the old cap
                    replaceIfOld(cfg, ab + "finale-damage",
                            PowerManager.hearts(PowerManager.legacyDamage(p, slot) * type.oldFinaleMultiplier()), finale);
                }
                replaceIfOld(cfg, ab + "cooldown", PowerManager.legacyCooldown(p, slot), PowerManager.defaultCooldown(p, slot));
            }
        }
    }

    /**
     * 1.20.0: the weaker rarities hit harder (Common 3 hearts instead of 2 ... Mythic 4.2 instead of 4). Every damage and
     * final blast still at its 1.17 default moves to the new one; Voidborn's numbers stay as they were.
     */
    private static void rebalance120(FileConfiguration cfg) {
        for (Power p : Power.values()) {
            // a power that isn't in config.yml yet simply starts with the new numbers
            if (!cfg.contains("powers." + p.oldId(), true)) continue;
            for (int slot = 1; slot <= p.originalCount(); slot++) {
                String ab = "powers." + p.oldId() + ".abilities." + slot + ".";
                replaceIfOld(cfg, ab + "damage", PowerManager.damage117(p, slot), PowerManager.defaultDamage(p, slot));
                if (p.ability(slot).type().hasFinale()) {
                    replaceIfOld(cfg, ab + "finale-damage", PowerManager.finale117(p, slot), PowerManager.defaultFinale(p, slot));
                }
            }
        }
    }

    /** A power's passive effects the way config.yml lists them, like "SPEED 2". */
    private static List<String> passiveList(Power p) {
        List<String> out = new ArrayList<>();
        for (Passive.Buff buff : p.passive().buffs()) out.add(Passive.format(buff));
        return out;
    }

    /** Sets a list to its new default if it still holds the old one exactly (any letter case). */
    private static void replaceListIfOld(FileConfiguration cfg, String path, List<String> oldValue, List<String> newValue) {
        if (!cfg.isList(path)) return;
        List<String> have = new ArrayList<>();
        for (String s : cfg.getStringList(path)) have.add(s.trim().toUpperCase(java.util.Locale.ROOT));
        List<String> old = new ArrayList<>();
        for (String s : oldValue) old.add(s.toUpperCase(java.util.Locale.ROOT));
        if (have.equals(old)) cfg.set(path, newValue);
    }

    /** Sets a number to its new default if it still holds the old one (whole or decimal, like 7 or 7.0). */
    private static void replaceIfOld(FileConfiguration cfg, String path, double oldValue, double newValue) {
        if (!cfg.contains(path, true)) return;
        if (cfg.get(path) instanceof Number n && Math.abs(n.doubleValue() - oldValue) < 1e-6) cfg.set(path, newValue);
    }

    /** Replaces the comment above a setting in config.yml (only if the setting is in the file). */
    private static void setComment(FileConfiguration cfg, String path, String... lines) {
        if (!cfg.contains(path, true)) return;
        try {
            cfg.setComments(path, List.of(lines));
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /** Changes a setting to its new default, but only if it still has the old default (the owner never touched it). */
    private static void replaceOldDefault(FileConfiguration cfg, String path, double oldValue, double newValue) {
        if (cfg.contains(path, true) && cfg.getDouble(path) == oldValue) cfg.set(path, newValue);
    }

    /** The same for whole numbers (durations and counts), so they stay whole numbers in config.yml. */
    private static void replaceOldDefault(FileConfiguration cfg, String path, int oldValue, int newValue) {
        if (cfg.contains(path, true) && cfg.getDouble(path) == oldValue) cfg.set(path, newValue);
    }

    /** The same for on/off settings. */
    private static void replaceOldDefault(FileConfiguration cfg, String path, boolean oldValue, boolean newValue) {
        if (cfg.contains(path, true) && cfg.isBoolean(path) && cfg.getBoolean(path) == oldValue) cfg.set(path, newValue);
    }

    public Displays displays() { return displays; }
    public Combat combat() { return combat; }
    public PowerManager powers() { return powers; }
    public AbilityEngine engine() { return engine; }
    public RollManager rolls() { return rolls; }
    public PowersGui gui() { return gui; }
}

package com.mythicpowers.config;

import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Archetype;
import com.mythicpowers.power.Passive;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Status;
import com.mythicpowers.util.Text;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;

/**
 * What every per-power setting means. config.yml gets these as comments above every power and ability (and at the end
 * of every ability line), rebuilt each time the file loads so they always match the numbers in it; /power config shows
 * the same explanations. Only comments are written here: no number is ever changed.
 */
public final class ConfigDocs {

    private ConfigDocs() {}

    /** Comment lines are wrapped to about this many characters. */
    private static final int WIDTH = 100;

    private static final String RULE = "=".repeat(98);

    // =====================================================================================
    //                       WHAT RADIUS, RANGE AND DURATION MEAN PER TYPE
    // =====================================================================================

    public static String radiusHelp(Archetype type) {
        return switch (type) {
            case CHAIN -> "How far the bolt can jump from one enemy to the next, in blocks.";
            case WALL -> "Half the wall's width in blocks (4 = an 8-block wall).";
            case BEAM, RAY -> "How wide the beam is: enemies this close to it get hit.";
            case DASH -> "How close enemies must be to your path to get hit.";
            case BOOMERANG -> "How close enemies must be to the blade to get hit.";
            case TOTEM -> "How far it reaches to shoot enemies, in blocks.";
            case TRAP -> "How close an enemy must step to spring it, and how far the blast reaches.";
            case TETHER -> "How far the snap at the end reaches around the target.";
            case PRISON -> "0 = it holds the one enemy you aim at. 2.5 or more = it traps everyone in an area this big.";
            case ERUPTION -> "How wide each pillar is.";
            case WAVE -> "How wide the wave is.";
            case ORB -> "How big each explosion is.";
            case MARK -> "Not used by this ability.";
            case CONE -> "How wide the cone is at its far end: blocks from its middle to its edge.";
            case TORNADO -> "How wide the tornado is: enemies this close to it get hit every half second.";
            case METEOR -> "How far the impact reaches: everyone this close to where it lands is hit.";
            case FIELD -> "How big the zone on the ground is: everyone standing this close to its middle gets hit.";
            case BARRIER -> "How big the barrier around you is: enemies this close are thrown back and hit.";
            case HOOK -> "How wide the throw is when aiming: bigger = easier to hook someone you don't aim at exactly.";
            case SWAP -> "Everyone this close to the spot you land on is hit too (0 = only the one you swap with).";
            case VOLLEY -> "How big each bolt is: an enemy this close to a bolt gets hit.";
            case HEX -> "The curse also hits everyone this close to its target every second (0 = only the target).";
            case FRENZY -> "How far the burst reaches when it starts.";
            default -> "How far the effect reaches, in blocks.";
        };
    }

    public static String rangeHelp(Archetype type) {
        return switch (type) {
            case BEAM, RAY -> "How long the beam is, in blocks.";
            case ORB -> "How far the missiles fly.";
            case DASH -> "How far you dash.";
            case BLINK -> "How far you can teleport.";
            case LEAP -> "How far you can leap.";
            case CHAIN -> "How far away the first enemy can be.";
            case MARK -> "How far away enemies can be to get marked.";
            case ERUPTION -> "How far the pillars run along the ground.";
            case WAVE -> "How far the wave rolls.";
            case BOOMERANG -> "How far it flies before it comes back.";
            case WALL -> "How far in front of you the wall rises.";
            case TETHER -> "How far away you can grab an enemy. If they run farther, it drags them back.";
            case DECOY -> "How far your double walks (0 = it stays where you were).";
            case JUDGEMENT -> "How far the meteors reach: every enemy player this close gets meteors.";
            case NOVA, AURA, CATACLYSM, OBLIVION, CORONA ->
                    "0 = it happens around you. Higher = you cast it on the spot you look at, up to this many blocks away.";
            case REWIND, BARRIER, FRENZY -> "Not used by this ability.";
            case CONE -> "How far the cone reaches in front of you, in blocks.";
            case TORNADO -> "How far the tornado travels over its duration, in blocks (0 = it stays where it starts).";
            case METEOR -> "How far away the spot it lands on can be, in blocks.";
            case FIELD -> "0 = the zone is around you and follows you. Higher = it lies on the spot you look at, up to this many blocks away.";
            case HOOK, SWAP -> "How far away the enemy you look at can be, in blocks.";
            case VOLLEY -> "How far the bolts fly, in blocks.";
            case HEX -> "How far away the enemy you curse can be, in blocks.";
            default -> "How far away you can place it, in blocks.";
        };
    }

    public static String durationHelp(Archetype type) {
        if (type == Archetype.TRAP) return "How long it waits for an enemy, in ticks (20 = 1 second). Then it springs by itself.";
        if (type == Archetype.DECOY) return "Ticks until the double explodes (20 = 1 second). You stay invisible that long.";
        if (type == Archetype.METEOR) return "Ticks before it lands (20 = 1 second): the warning circle shows that long.";
        if (type == Archetype.VOLLEY) return "How many bolts it fires at once, in a fan.";
        if (type == Archetype.HEX) return "How long the curse lasts, in ticks (20 = 1 second). It hits once every second.";
        if (type == Archetype.FRENZY) return "How long you stay faster, stronger and tougher, in ticks (20 = 1 second).";
        if (type == Archetype.BARRIER) return "How long the barrier holds, in ticks (20 = 1 second).";
        return switch (type.extra()) {
            case TIME -> "How long it lasts, in ticks (20 = 1 second).";
            case MISSILES -> "How many missiles it fires.";
            case TARGETS -> "How many enemies it can hit.";
            case LINES -> "How many lines of pillars (1 = one straight line).";
            case WAVES -> "How many waves it sends.";
            case DELAY -> "Ticks before it explodes (20 = 1 second).";
            case LOOKBACK -> "How far back in time it takes you, in ticks (20 = 1 second).";
            case NONE -> "Not used by this ability.";
        };
    }

    /** True if an ability's duration is a time in ticks (not a count, and not unused). */
    public static boolean durationIsTime(Archetype type) {
        Archetype.Extra x = type.extra();
        return x == Archetype.Extra.TIME || x == Archetype.Extra.DELAY || x == Archetype.Extra.LOOKBACK;
    }

    /** An ability's duration the short way, like "3.5 s", "8 missiles" or "" when the type doesn't use it. */
    public static String durationShort(Archetype type, int duration) {
        if (durationIsTime(type)) return Text.num(duration / 20.0) + " s";
        if (type == Archetype.VOLLEY) return duration + (duration == 1 ? " bolt" : " bolts");
        return switch (type.extra()) {
            case MISSILES -> duration + (duration == 1 ? " missile" : " missiles");
            case TARGETS -> duration + (duration == 1 ? " target" : " targets");
            case LINES -> duration + (duration == 1 ? " line" : " lines");
            case WAVES -> duration + (duration == 1 ? " wave" : " waves");
            default -> "";
        };
    }

    // =====================================================================================
    //                                    ROLL CHANCES
    // =====================================================================================

    /** A power's roll weight straight from the config (the same rule as PowerManager.weight). */
    public static double weight(Configuration cfg, Power power) {
        return PowerManager.weight(cfg, power);
    }

    /** "1.0% (about 1 in 100)", or "never (it can't be rolled)". The same odds as PowerManager.chance. */
    public static String chance(Configuration cfg, Power power) {
        double c = PowerManager.chance(cfg, power);
        if (c <= 0) return "never (it can't be rolled)";
        double pct = c * 100.0;
        return String.format(Locale.US, pct < 0.1 ? "%.3f%%" : "%.1f%%", pct)
                + " (about 1 in " + String.format(Locale.US, "%,d", Math.max(1, Math.round(1 / c))) + ")";
    }

    // =====================================================================================
    //                              COMMENTS IN config.yml
    // =====================================================================================

    /**
     * Copies every default value that isn't in the file yet into it. Bukkit only keeps comments for settings that are
     * really in the file, so this makes the comments below stick on the very first start too.
     */
    public static void materialize(FileConfiguration cfg) {
        Configuration defaults = cfg.getDefaults();
        if (defaults == null) return;
        for (String path : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(path) || cfg.contains(path, true)) continue;
            Object value = defaults.get(path);
            cfg.set(path, value instanceof List<?> list ? new ArrayList<>(list) : value);
        }
    }

    /**
     * Puts the sections of config.yml in the order of the plugin's own config.yml: plugin: first, then roll:,
     * rarity-weights:, unlock:, choices: and so on, with powers: last. Bukkit writes a section that an update brings
     * (plugin: in 1.30.0, choices: in 1.29.0) at the very end of an existing file, under every power; this moves each one
     * to where a new config.yml has it, so the list at the top of the file matches. Every value and every comment stays
     * as it is, and sections the plugin doesn't know keep their place at the end. Used once (1.30.0, see applyDefaults).
     */
    public static void sortSections(FileConfiguration cfg) {
        Configuration def = cfg.getDefaults();
        if (def == null) return;
        // with copyDefaults on, getKeys lists the defaults' order: it is off for a moment to see the file's own order
        boolean copy = cfg.options().copyDefaults();
        cfg.options().copyDefaults(false);
        try {
            List<String> now = new ArrayList<>(cfg.getKeys(false));
            List<String> order = new ArrayList<>();
            for (String key : def.getKeys(false)) {
                if (now.contains(key)) order.add(key);
            }
            for (String key : now) {
                if (!order.contains(key)) order.add(key);
            }
            if (order.equals(now)) return;
            // everything is read first and only then moved, so nothing can get lost halfway
            List<Object> values = new ArrayList<>();
            List<List<String>> above = new ArrayList<>();
            List<List<String>> beside = new ArrayList<>();
            for (String key : order) {
                values.add(cfg.get(key));
                above.add(new ArrayList<>(cfg.getComments(key)));
                beside.add(new ArrayList<>(cfg.getInlineComments(key)));
            }
            for (String key : order) cfg.set(key, null);
            for (int i = 0; i < order.size(); i++) {
                String key = order.get(i);
                cfg.set(key, values.get(i));
                List<String> comments = above.get(i);
                // a blank line above every section but the first, so the sections stay apart after the move
                if (i > 0 && !comments.isEmpty() && comments.get(0) != null) comments.add(0, null);
                cfg.setComments(key, comments);
                cfg.setInlineComments(key, beside.get(i));
            }
        } finally {
            cfg.options().copyDefaults(copy);
        }
    }

    /** Writes the explanation above powers: and above and beside every power and ability setting. */
    public static void comment(FileConfiguration cfg) {
        try {
            if (cfg.contains("powers", true)) cfg.setComments("powers", powersHeader());
            for (Power power : Power.values()) commentPower(cfg, power);
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /*
     * Bukkit writes every comment line as "# " + the line, so the lines here don't start with a space of their own
     * (null = an empty line, "" = a line with only #).
     */
    private static List<String> powersHeader() {
        List<String> c = new ArrayList<>();
        c.add(null);
        c.add(RULE);
        c.add("15. POWERS - every power and every ability (filled in by the plugin)");
        c.add(RULE);
        c.add("Change any number below, save, then /power reload (or change it in game: /power config -> Powers).");
        c.add("The comments in this section are written by the plugin each time it loads, so they always match");
        c.add("the numbers. Your numbers are never changed; only these comments are rewritten.");
        c.add("");
        c.add("Every power:");
        c.add("  enabled: false            nobody can roll it anymore");
        c.add("  roll-weight: -1           -1 = use rarity-weights, 0 = never, higher = more common");
        c.add("  vfx-intensity: 1.0        how many visual effects it makes (times vfx.intensity, max 10, "
                + Power.EREBUS.displayName() + " 20)");
        c.add("  unlock-kills: default     player kills needed for ability 1, ability 2 and the ultimate, like [0, 5, 20];");
        c.add("                            default = the unlock: section");
        c.add("  passive.enabled: false    no passive at all (no potion effects and no special bonus)");
        c.add("  passive.effects           permanent potion effects, like [SPEED 2, STRENGTH 1] (2 = level II); [] = none.");
        c.add("                            Only used while passives.potion-effects is true (it is false since 1.34.0)");
        c.add("");
        c.add("Every ability. Every power has 2 abilities and an ultimate: its abilities 1 and 2 and its first ultimate (3, for");
        c.add(Power.EREBUS.displayName() + " 5). The others in its list (1.29.0 gave every power 5 abilities and 3 ultimates, "
                + Power.EREBUS.displayName() + " 7 and 3) are only");
        c.add("used while choices.enabled is true: then players pick 1 of 3 for each of their 3 slots (the twenty powers of 1.40.0");
        c.add("have only their three). The comment above each one says if it is an ultimate and if it is used:");
        c.add("  enabled: false   nobody can use it (and while players choose, it is never offered)");
        c.add("  name             shown in menus, on the HUD and in death messages");
        c.add("  damage           hearts: exactly what one hit does, to players and mobs, straight through any armor");
        c.add("  finale-damage    hearts of the big final blast (only abilities that end in one)");
        c.add("  cooldown         seconds, counted from the moment it is cast");
        c.add("  radius, range    blocks (what they mean depends on the ability: see the note at the end of the line)");
        c.add("  duration         ticks (20 = 1 second) for timed abilities, or a count (missiles, waves, lines, targets)");
        c.add("  effect           what it does to whoever it hits (how long and how strong: the effects: section):");
        StringBuilder names = new StringBuilder();
        List<String> lines = new ArrayList<>();
        for (Status s : Status.values()) {
            String next = names.length() == 0 ? s.name() : names + ", " + s.name();
            if (next.length() > 80) {
                lines.add(names + ",");
                names = new StringBuilder(s.name());
            } else {
                names = new StringBuilder(next);
            }
        }
        if (names.length() > 0) lines.add(names.toString());
        for (String l : lines) c.add("                   " + l);
        return c;
    }

    private static void commentPower(FileConfiguration cfg, Power power) {
        String base = "powers." + power.id();
        if (!cfg.contains(base, true)) return;
        Rarity r = power.rarity();

        List<String> head = new ArrayList<>();
        head.add(null);
        head.add(RULE);
        String abilities = cfg.getBoolean("choices.enabled", false)
                ? power.choices(false).size() + " abilities and " + power.choices(true).size() + " ultimates to choose from"
                : "2 abilities and an ultimate";
        head.add(power.glyph() + " " + power.displayName().toUpperCase(Locale.ROOT) + "  -  " + r.label() + " ("
                + "★".repeat(r.stars()) + ")  -  " + abilities + "  -  roll chance " + chance(cfg, power));
        head.add(RULE);
        head.addAll(Text.wrap(power.lore(), WIDTH));
        cfg.setComments(base, head);

        inline(cfg, base + ".enabled", "false = nobody can roll this power");
        inline(cfg, base + ".roll-weight", r == Rarity.SECRET
                ? "-1 = the " + r.label() + " chance in rarity-weights.SECRET; 0 = never (shares that chance with any other "
                        + r.label() + " power)"
                : "-1 = the " + r.label() + " weight in rarity-weights; 0 = never; higher = more common");
        inline(cfg, base + ".vfx-intensity", "visual effects (x vfx.intensity), max " + (power == Power.EREBUS ? "20" : "10"));
        inline(cfg, base + ".unlock-kills", "kills for ability 1, ability 2 and the ultimate, like [0, 5, 20]; default = the unlock: section");

        Passive pa = power.passive();
        boolean effects = cfg.getBoolean("passives.potion-effects", false);
        if (cfg.contains(base + ".passive", true)) {
            String note = !effects && !pa.buffs().isEmpty()
                    ? " (Its potion effects are off: passives.potion-effects is false.)" : "";
            cfg.setComments(base + ".passive", Text.wrap("Passive: " + pa.name() + " - " + pa.description() + note, WIDTH));
        }
        List<String> defaults = new ArrayList<>();
        for (Passive.Buff b : pa.buffs()) defaults.add(Passive.format(b));
        inline(cfg, base + ".passive.effects", "like SPEED 2 (2 = level II); default " + (defaults.isEmpty() ? "[]" : defaults.toString())
                + (effects ? "" : "; only used while passives.potion-effects is true"));

        for (int slot = 1; slot <= power.poolSize(); slot++) commentAbility(cfg, power, slot);
    }

    private static void commentAbility(FileConfiguration cfg, Power power, int slot) {
        String path = "powers." + power.id() + ".abilities." + slot;
        if (!cfg.contains(path, true)) return;
        AbilitySpec a = power.ability(slot);
        Archetype type = a.type();
        String name = cfg.getString(path + ".name", a.name());

        List<String> head = new ArrayList<>();
        head.add(null);
        // while players don't choose (choices.enabled off, the default since 1.34.0) a power uses only its abilities 1 and
        // 2 and its first ultimate: the others say so
        boolean choosing = cfg.getBoolean("choices.enabled", false);
        boolean used = choosing || slot == power.defaultAbility(1) || slot == power.defaultAbility(2)
                || slot == power.defaultAbility(Power.SLOTS);
        String which = (a.ultimate() ? "Ultimate" : "Ability")
                + (!used ? " (not used: only while choices.enabled is true)" : choosing && power.isNew(slot) ? " (new in 1.29)" : "");
        String title = "--- " + slot + ". " + which + ": " + name + "  (" + type.label() + ") ";
        head.add(title + "-".repeat(Math.max(3, 98 - title.length())));
        head.addAll(Text.wrap(a.description(), WIDTH));
        boolean potions = cfg.getBoolean("effects.potion-effects", false);
        if (type == Archetype.BARRIER) {
            head.add(potions ? "While it holds you get Resistance: its level is effects.barrier-resistance-level."
                    : "While it holds you take less damage (20% a level of effects.barrier-resistance-level).");
        }
        if (type == Archetype.FRENZY) {
            head.add(potions ? "While it lasts you get Speed, Strength and Resistance: their levels are effects.frenzy-*-level."
                    : "While it lasts you take less damage and your melee hits are stronger (effects.frenzy-*-level).");
        }
        cfg.setComments(path, head);

        inline(cfg, path + ".damage", "hearts " + type.damageLabel());
        if (type.hasFinale()) inline(cfg, path + ".finale-damage", "hearts " + type.finaleLabel());
        inline(cfg, path + ".cooldown", "seconds");
        inline(cfg, path + ".radius", radiusHelp(type));
        inline(cfg, path + ".range", rangeHelp(type));
        String dur = durationHelp(type);
        if (durationIsTime(type)) dur += " Now " + Text.num(cfg.getInt(path + ".duration", a.duration()) / 20.0) + " s.";
        inline(cfg, path + ".duration", dur);
        Status st = status(cfg.getString(path + ".effect"), a.status());
        String effect = st == Status.NONE ? "no extra effect"
                : !potions && st.potionOnly() ? st.label() + ": a potion effect, off (effects.potion-effects is false)"
                : !potions && st == Status.LEVITATE ? "lifts whoever it hits into the air"
                : st.label() + " on whoever it hits";
        inline(cfg, path + ".effect", effect);
    }

    private static void inline(FileConfiguration cfg, String path, String text) {
        if (cfg.contains(path, true)) cfg.setInlineComments(path, List.of(text));
    }

    private static Status status(String name, Status fallback) {
        if (name == null) return fallback;
        for (Status s : Status.values()) {
            if (s.name().equalsIgnoreCase(name.trim())) return s;
        }
        return fallback;
    }

    // =====================================================================================
    //                       THE GENERAL COMMENTS (from the jar's config.yml)
    // =====================================================================================

    /**
     * Gives every setting that has no comment in the server's file the plugin's own explanation (from the config.yml
     * inside the jar). A setting added by an update is written into an older file without one, so this is how it gets
     * explained. Comments the owner wrote are never touched. Runs on every load.
     */
    public static void fillMissingComments(FileConfiguration cfg) {
        if (!(cfg.getDefaults() instanceof FileConfiguration def)) return;
        try {
            for (String path : def.getKeys(true)) {
                if (path.startsWith("powers") || !cfg.contains(path, true)) continue;
                List<String> theirs = def.getComments(path);
                if (theirs.isEmpty() || !blank(cfg.getComments(path))) continue;
                cfg.setComments(path, theirs);
            }
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    private static boolean blank(List<String> lines) {
        for (String s : lines) {
            if (s != null && !s.isBlank()) return false;
        }
        return true;
    }

    /**
     * Copies the plugin's own explanations (the comments in the config.yml inside the jar) onto the server's file, for
     * every setting both have, plus the header at the top. Used once when the explanations were rewritten.
     * @param only the sections to refresh (like "roll"); none = every setting, and the footer too
     */
    public static void refreshComments(FileConfiguration cfg, String... only) {
        if (!(cfg.getDefaults() instanceof FileConfiguration def)) return;
        try {
            Map<String, List<String>> block = new LinkedHashMap<>();
            for (String path : def.getKeys(true)) {
                if (path.startsWith("powers") || !inside(path, only)) continue;
                block.put(path, def.getComments(path));
            }
            for (Map.Entry<String, List<String>> e : block.entrySet()) {
                if (!cfg.contains(e.getKey(), true)) continue;
                cfg.setComments(e.getKey(), e.getValue());
                cfg.setInlineComments(e.getKey(), def.getInlineComments(e.getKey()));
            }
            cfg.options().setHeader(def.options().getHeader());
            if (only.length == 0) cfg.options().setFooter(def.options().getFooter());
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /** True if the path is one of the sections or inside one (no sections = everything). */
    private static boolean inside(String path, String... sections) {
        if (sections.length == 0) return true;
        for (String s : sections) {
            if (path.equals(s) || path.startsWith(s + ".")) return true;
        }
        return false;
    }
}

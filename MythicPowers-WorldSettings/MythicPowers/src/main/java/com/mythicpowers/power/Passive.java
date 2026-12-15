package com.mythicpowers.power;

import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A power's always-on bonus: permanent potion effects (one or several) and/or a special ability.
 * potion/amplifier hold the first effect (null if there is none); extra holds any more.
 * The effects can be changed per power in config.yml (powers.<id>.passive.effects, like "SPEED 2").
 */
public record Passive(String name, String description, PotionEffectType potion, int amplifier, Special special,
                      List<Buff> extra) {

    public enum Special { NONE, NO_FALL, HEAL_ON_KILL, PHOTOSYNTHESIS, POISON_IMMUNE, COOLDOWN_REDUCTION, REBIRTH }

    /** One permanent potion effect. amplifier 0 = level I, 1 = level II. */
    public record Buff(PotionEffectType type, int amplifier) {}

    /** The potion effects a passive can give, by the name config.yml uses for them. */
    private static final Map<String, PotionEffectType> EFFECTS = new LinkedHashMap<>();
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    static {
        EFFECTS.put("SPEED", PotionEffectType.SPEED);
        EFFECTS.put("HASTE", PotionEffectType.HASTE);
        EFFECTS.put("STRENGTH", PotionEffectType.STRENGTH);
        EFFECTS.put("RESISTANCE", PotionEffectType.RESISTANCE);
        EFFECTS.put("REGENERATION", PotionEffectType.REGENERATION);
        EFFECTS.put("FIRE_RESISTANCE", PotionEffectType.FIRE_RESISTANCE);
        EFFECTS.put("NIGHT_VISION", PotionEffectType.NIGHT_VISION);
        EFFECTS.put("JUMP_BOOST", PotionEffectType.JUMP_BOOST);
        EFFECTS.put("WATER_BREATHING", PotionEffectType.WATER_BREATHING);
        EFFECTS.put("DOLPHINS_GRACE", PotionEffectType.DOLPHINS_GRACE);
        EFFECTS.put("CONDUIT_POWER", PotionEffectType.CONDUIT_POWER);
        EFFECTS.put("SLOW_FALLING", PotionEffectType.SLOW_FALLING);
        EFFECTS.put("INVISIBILITY", PotionEffectType.INVISIBILITY);
        EFFECTS.put("SATURATION", PotionEffectType.SATURATION);
        EFFECTS.put("LUCK", PotionEffectType.LUCK);
        EFFECTS.put("HERO_OF_THE_VILLAGE", PotionEffectType.HERO_OF_THE_VILLAGE);
        EFFECTS.put("GLOWING", PotionEffectType.GLOWING);
    }

    public static Passive effect(String name, String description, PotionEffectType type, int amplifier) {
        return new Passive(name, description, type, amplifier, Special.NONE, List.of());
    }

    public static Passive special(String name, String description, Special special) {
        return new Passive(name, description, null, 0, special, List.of());
    }

    /** Several permanent effects at once, plus a special ability (Special.NONE for none). */
    public static Passive effects(String name, String description, Special special, Buff... buffs) {
        return new Passive(name, description, null, 0, special, List.of(buffs));
    }

    /** Every permanent potion effect this passive gives (as written in the code, before config changes). */
    public List<Buff> buffs() {
        List<Buff> all = new ArrayList<>();
        if (potion != null) all.add(new Buff(potion, amplifier));
        all.addAll(extra);
        return all;
    }

    // ------------------------------------------------------------------ config.yml names, like "SPEED 2"

    /** "SPEED 2" (or "speed:2", or just "SPEED" for level 1) -> Speed II. Null if the effect or level is not valid. */
    public static Buff parse(String text) {
        if (text == null) return null;
        String[] parts = text.trim().split("[\\s:]+");
        if (parts.length == 0 || parts[0].isEmpty()) return null;
        PotionEffectType type = EFFECTS.get(parts[0].toUpperCase(Locale.ROOT));
        if (type == null) return null;
        int level = 1;
        if (parts.length > 1) {
            try {
                level = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (level < 1 || level > 10) return null;
        return new Buff(type, level - 1);
    }

    /** Speed II -> "SPEED 2", the way config.yml writes it. */
    public static String format(Buff b) {
        return name(b.type()) + " " + (b.amplifier() + 1);
    }

    /** Speed II -> "Speed II", for menus. */
    public static String pretty(Buff b) {
        StringBuilder out = new StringBuilder();
        for (String word : name(b.type()).toLowerCase(Locale.ROOT).split("_")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        int amp = Math.max(0, b.amplifier());
        return out + " " + (amp < ROMAN.length ? ROMAN[amp] : String.valueOf(amp + 1));
    }

    /** The config.yml name of an effect, like SPEED. */
    public static String name(PotionEffectType type) {
        for (Map.Entry<String, PotionEffectType> e : EFFECTS.entrySet()) {
            if (e.getValue().equals(type)) return e.getKey();
        }
        return String.valueOf(type);
    }

    /** True for every effect a passive can give (so leftovers of an old or changed passive can be cleared). */
    public static boolean isPassiveEffect(PotionEffectType type) {
        return EFFECTS.containsValue(type);
    }

    /** Every effect name config.yml accepts. */
    public static Set<String> effectNames() {
        return EFFECTS.keySet();
    }
}

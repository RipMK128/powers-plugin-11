package com.mythicpowers.power;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;

public enum Rarity {
    COMMON("Common", 0xB8B8B8, 1, 40, Material.GRAY_STAINED_GLASS_PANE),
    RARE("Rare", 0x4FA3FF, 2, 28, Material.LIGHT_BLUE_STAINED_GLASS_PANE),
    EPIC("Epic", 0xB45CFF, 3, 18, Material.PURPLE_STAINED_GLASS_PANE),
    LEGENDARY("Legendary", 0xFFB020, 4, 9, Material.ORANGE_STAINED_GLASS_PANE),
    MYTHIC("Mythic", 0xFF2E5B, 5, 4, Material.RED_STAINED_GLASS_PANE),
    /**
     * VoidBorn, rarer than Mythic: Void and (since 1.40.0, again) Eclipse. Before 1.26.0 it was called Voidborn and held
     * Void, Eclipse and Starfall; from 1.26.0 to 1.39.0 it held only Void (called "???" until 1.33.0) while Eclipse (as
     * Umbra) and Starfall were Mythic. Its constant and its key in config.yml stay SECRET. Unlike the others its number
     * in rarity-weights is not a weight but a straight chance in percent: a roll lands on VoidBorn 1 time in 100, whatever
     * the other weights are, and its powers share that chance (see PowerManager.randomPower).
     */
    SECRET("VoidBorn", 0xB026FF, 6, 1.0, Material.BLACK_STAINED_GLASS_PANE);

    private final String label;
    private final TextColor color;
    private final int stars;
    private final double defaultWeight;
    private final Material pane;

    Rarity(String label, int rgb, int stars, double defaultWeight, Material pane) {
        this.label = label;
        this.color = TextColor.color(rgb);
        this.stars = stars;
        this.defaultWeight = defaultWeight;
        this.pane = pane;
    }

    public String label() { return label; }
    public TextColor color() { return color; }
    public int stars() { return stars; }
    /** The default in rarity-weights: a weight per power, except SECRET, where it is a chance in percent. */
    public double defaultWeight() { return defaultWeight; }
    public Material pane() { return pane; }

    /** The name this rarity had in config.yml before 1.26.0 (SECRET was VOIDBORN). */
    public String legacyName() {
        return this == SECRET ? "VOIDBORN" : name();
    }

    /** A rarity from its name in config.yml or a command: SECRET, VOIDBORN and ??? (1.26.0 to 1.33.0) all mean SECRET. */
    public static Rarity fromName(String name) {
        if (name == null) return null;
        String s = name.trim();
        if (s.equals("???")) return SECRET;
        for (Rarity r : values()) {
            if (r.name().equalsIgnoreCase(s) || r.label.equalsIgnoreCase(s) || r.legacyName().equalsIgnoreCase(s)) return r;
        }
        return null;
    }

    public String starString() {
        return "★".repeat(stars) + "☆".repeat(Math.max(0, 5 - stars));
    }

    public Component display() {
        return Component.text(starString() + " " + label.toUpperCase(), color)
                .decoration(TextDecoration.ITALIC, false)
                .decoration(TextDecoration.BOLD, true);
    }
}

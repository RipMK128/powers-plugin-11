package com.mythicpowers.power;

import org.bukkit.Material;

/**
 * The mechanical "shape" of an ability. Every power combines these with its own
 * colours, materials, runes and sounds, so each one looks completely different.
 */
public enum Archetype {
    BEAM("Beam", Material.END_ROD, "on hit", Extra.NONE),
    ORB("Projectile", Material.SNOWBALL, "on explosion", Extra.MISSILES),
    NOVA("Shockwave", Material.FIREWORK_STAR, "on hit", Extra.NONE),
    DASH("Dash", Material.FEATHER, "on contact", Extra.NONE),
    BLINK("Teleport", Material.ENDER_PEARL, "on arrival", Extra.NONE),
    SINGULARITY("Vortex", Material.ENDER_EYE, "per pulse", Extra.TIME, "when it collapses", 2.5),
    RAIN("Barrage", Material.FIRE_CHARGE, "per impact", Extra.TIME),
    CHAIN("Chain", Material.LIGHTNING_ROD, "per target", Extra.TARGETS),
    PRISON("Prison", Material.IRON_BARS, "per pulse", Extra.TIME),
    ERUPTION("Eruption", Material.POINTED_DRIPSTONE, "on hit", Extra.LINES),
    AURA("Aura", Material.AMETHYST_SHARD, "per pulse", Extra.TIME),
    MARK("Mark", Material.TARGET, "on detonation", Extra.DELAY),
    CATACLYSM("Cataclysm", Material.NETHER_STAR, "per strike", Extra.TIME, "in the final blast", 1.5),
    WAVE("Wave", Material.PHANTOM_MEMBRANE, "on hit", Extra.WAVES),
    REWIND("Time Warp", Material.CLOCK, "on departure", Extra.LOOKBACK),
    OBLIVION("Oblivion", Material.DRAGON_EGG, "per pulse and per lightning bolt", Extra.TIME,
            "in each of the two final blasts", 6),
    JUDGEMENT("Judgement", Material.TRIDENT, "per strike, verdict and meteor", Extra.TIME, "in the final blast", 5),
    // 1.6.0: new types, so no two powers of the same rarity share an ability type
    BOOMERANG("Boomerang", Material.BOW, "per pass", Extra.NONE),
    TRAP("Trap", Material.TRIPWIRE_HOOK, "when it springs", Extra.TIME),
    WALL("Wall", Material.STONE_BRICK_WALL, "on contact", Extra.TIME),
    TETHER("Tether", Material.LEAD, "per pulse", Extra.TIME, "when it snaps", 1.5),
    TOTEM("Totem", Material.TOTEM_OF_UNDYING, "per bolt", Extra.TIME),
    LEAP("Leap", Material.RABBIT_FOOT, "on landing", Extra.NONE),
    RAY("Ray", Material.BEACON, "per pulse", Extra.TIME),
    DECOY("Decoy", Material.ARMOR_STAND, "on explosion", Extra.DELAY),
    CORONA("Corona", Material.SUNFLOWER, "per flare and per pulse", Extra.TIME, "in the supernova", 6),
    // 1.16.0: two more types, so the nine new powers don't share a type with another power of their rarity
    CONE("Cone", Material.SPECTRAL_ARROW, "to everyone in the cone", Extra.NONE),
    TORNADO("Tornado", Material.ELYTRA, "per pulse", Extra.TIME),
    // 1.29.0: eight more types for the 100 new abilities players choose from
    /** A warning circle on the spot you look at, then one huge impact (duration = ticks before it lands). */
    METEOR("Meteor", Material.MAGMA_CREAM, "on impact", Extra.DELAY),
    /** A zone on the ground that hurts everyone standing in it every half second (they can walk out). */
    FIELD("Field", Material.GLOW_LICHEN, "per pulse", Extra.TIME),
    /** A shell of light around you: you take less damage and enemies who touch it are thrown back. */
    BARRIER("Barrier", Material.SHIELD, "per touch", Extra.TIME),
    /** A hook thrown at the enemy you look at, which yanks them to you. */
    HOOK("Hook", Material.FISHING_ROD, "on hit", Extra.NONE),
    /** You and the enemy you look at trade places. */
    SWAP("Swap", Material.CHORUS_FRUIT, "on swap", Extra.NONE),
    /** A fan of bolts that each hit the first enemy they reach (duration = how many bolts). */
    VOLLEY("Volley", Material.ARROW, "per bolt", Extra.MISSILES),
    /** A curse that hurts its target (and whoever stands next to them) every second. */
    HEX("Hex", Material.FERMENTED_SPIDER_EYE, "per second", Extra.TIME),
    /** A burst around you, then you are faster, stronger and tougher for a while (effects.frenzy-*). */
    FRENZY("Frenzy", Material.BLAZE_POWDER, "in the burst when it starts", Extra.TIME);

    /** What the "duration" number of an ability means for this archetype. */
    public enum Extra { NONE, TIME, MISSILES, TARGETS, LINES, WAVES, DELAY, LOOKBACK }

    private final String label;
    private final Material icon;
    private final String damageLabel;
    private final Extra extra;
    private final String finaleLabel;
    private final double oldFinaleMultiplier;

    Archetype(String label, Material icon, String damageLabel, Extra extra) {
        this(label, icon, damageLabel, extra, null, 0);
    }

    Archetype(String label, Material icon, String damageLabel, Extra extra, String finaleLabel, double oldFinaleMultiplier) {
        this.label = label;
        this.icon = icon;
        this.damageLabel = damageLabel;
        this.extra = extra;
        this.finaleLabel = finaleLabel;
        this.oldFinaleMultiplier = oldFinaleMultiplier;
    }

    public String label() { return label; }
    public Material icon() { return icon; }
    public String damageLabel() { return damageLabel; }
    public Extra extra() { return extra; }

    /** True if this type ends in a big final blast with its own damage number (finale-damage in config.yml). */
    public boolean hasFinale() { return finaleLabel != null; }

    /** When the finale-damage hits, like "when it snaps" (null if this type has no final blast). */
    public String finaleLabel() { return finaleLabel; }

    /**
     * Up to 1.14 the final blast secretly did the ability's damage times this. Now it has its own number in config.yml;
     * this is only used to work that number out once, so every final blast starts exactly as hard as it was.
     */
    public double oldFinaleMultiplier() { return oldFinaleMultiplier; }
}

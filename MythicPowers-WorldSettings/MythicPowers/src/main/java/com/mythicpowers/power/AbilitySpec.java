package com.mythicpowers.power;

/**
 * @param cooldown     seconds
 * @param damage       raw HP (2 = one heart) of every hit. Dealt as armor-piercing damage.
 * @param radius       blocks (meaning depends on archetype; 0 = single target for PRISON)
 * @param range        blocks
 * @param duration     ticks for timed archetypes, or a count (missiles, waves, lines, targets)
 * @param finaleDamage raw HP of the big final blast, for types that have one (Archetype.hasFinale), else 0.
 *                     In Power.java it is always 0: the real number comes from config.yml (PowerManager.spec).
 * @param ultimate     true for an ultimate: it goes in a power's third slot (1.29.0: every power has several
 *                     abilities and several ultimates to choose from, see Power)
 */
public record AbilitySpec(String name, String description, Archetype type, double cooldown,
                          double damage, double radius, double range, int duration, Status status,
                          double finaleDamage, boolean ultimate) {

    /** An ordinary ability (it can go in slot 1 or 2). */
    public static AbilitySpec ab(String name, String description, Archetype type, double cooldown,
                                 double damage, double radius, double range, int duration, Status status) {
        return new AbilitySpec(name, description, type, cooldown, damage, radius, range, duration, status, 0, false);
    }

    /** An ultimate (it can only go in slot 3). */
    public static AbilitySpec ult(String name, String description, Archetype type, double cooldown,
                                  double damage, double radius, double range, int duration, Status status) {
        return new AbilitySpec(name, description, type, cooldown, damage, radius, range, duration, status, 0, true);
    }
}

package com.mythicpowers.combat;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.ability.Cast;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Status;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AnimalTamer;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Damage system. Every hit does exactly the damage set in config.yml. Abilities go through the normal damage event
 * (so region/claim plugins can still block it), then any damage that armor / Protection / Resistance removed is
 * re-applied directly to health according to "damage.armor-bypass". That is why abilities hurt even full Prot IV
 * netherite with a beacon. The only things that can make a hit smaller are a Barrier or a Frenzy that is up (the
 * Resistance they give, 20% a level, since 1.31.0) and settings the owner turns on themselves:
 * damage.resistance-protects (every Resistance), damage.player-multiplier, armor-bypass below 1.0 and
 * damage.protection (off by default).
 */
public final class Combat implements Listener {

    private static final class Pending {
        final LivingEntity target;
        boolean seen;
        boolean cancelled;
        double finalDamage;

        Pending(LivingEntity target) { this.target = target; }
    }

    public record LastHit(UUID caster, String casterName, String ability, Power power, long time) {}

    private final MythicPowers plugin;
    private final Map<UUID, LastHit> lastHits = new HashMap<>();
    private Pending pending;

    public Combat(MythicPowers plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ targeting

    public boolean canHit(Player caster, Entity e) {
        if (!(e instanceof LivingEntity le)) return false;
        if (e.equals(caster) || le.isDead() || !le.isValid() || le.isInvulnerable()) return false;
        if (e instanceof ArmorStand) return false;
        // the caster logged out: traps, totems and storms they left behind stop hurting anyone
        // (an old caster object is no longer valid once they left, even if they have logged back in since)
        Player online = Bukkit.getPlayer(caster.getUniqueId());
        if (online == null || (online != caster && !caster.isValid() && !caster.isDead())) return false;
        // powers do nothing in worlds where they are turned off (/power settings)
        if (!plugin.powers().worldEnabled(e.getWorld())) return false;
        FileConfiguration cfg = plugin.getConfig();
        if (e instanceof Player tp) {
            if (!cfg.getBoolean("damage.affect-players", true)) return false;
            if (tp.getGameMode() == GameMode.CREATIVE || tp.getGameMode() == GameMode.SPECTATOR) return false;
            if (cfg.getBoolean("damage.respect-world-pvp", true) && !tp.getWorld().getPVP()) return false;
            if (plugin.powers().isRolling(tp)) return false;
            // the caster trusts this player (/power trust): no damage, effects, pulls or knockback from their abilities
            if (plugin.trust().trusts(online, tp.getUniqueId())) return false;
        } else {
            if (!cfg.getBoolean("damage.affect-mobs", true)) return false;
            if (e instanceof Tameable t && t.isTamed()) {
                AnimalTamer owner = t.getOwner();
                // the caster's own pets, and the pets of players they trust
                if (owner != null && (owner.getUniqueId().equals(caster.getUniqueId())
                        || plugin.trust().trusts(online, owner.getUniqueId()))) return false;
            }
        }
        return true;
    }

    public List<LivingEntity> enemies(Player caster, Location center, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        if (center.getWorld() == null) return out;
        for (LivingEntity le : center.getWorld().getNearbyLivingEntities(center, radius + 2)) {
            if (!canHit(caster, le)) continue;
            double reach = radius + le.getWidth() / 2.0;
            if (center(le).distanceSquared(center) <= reach * reach) out.add(le);
        }
        return out;
    }

    public static Location center(Entity e) {
        return e.getLocation().add(0, e.getHeight() / 2.0, 0);
    }

    // ------------------------------------------------------------------ hitting

    public boolean hit(Cast c, LivingEntity target, double damage, boolean applyStatus) {
        if (!canHit(c.player(), target)) return false;
        // damage.max-per-cast: one cast never takes more than this from one player (every pulse, bolt and final blast
        // of it together), so no ability kills a player from full health. Once it has, the cast leaves them alone.
        double limit = 0;
        if (target instanceof Player) {
            double cap = plugin.powers().maxPerCast() * 2;
            if (cap > 0) {
                limit = cap - c.dealt().getOrDefault(target.getUniqueId(), 0.0);
                if (limit < 0.05) return false;
            }
        }
        double dealt = trueDamage(c.player(), target, damage, c.power(), c.spec().name(), limit);
        if (dealt < 0) return false;
        if (target instanceof Player) c.dealt().merge(target.getUniqueId(), dealt, Double::sum);
        if (applyStatus && target.isValid() && !target.isDead()) applyStatus(c, target, c.spec().status(), dealt);
        Location ctr = center(target);
        Fx.fade(ctr, c.theme().primary(), c.theme().secondary(), 1.3f, 10, 0.3);
        plugin.displays().hitStar(ctr, c.theme());
        if (dealt >= 0.05 && plugin.getConfig().getBoolean("damage.damage-numbers", true)) {
            plugin.displays().damageNumber(target.getEyeLocation().add(0, 0.5, 0), dealt, c.theme().text());
        }
        return true;
    }

    /**
     * @param limit the most this hit may do (HP): what is left of the cast's damage.max-per-cast. 0 = no limit.
     * @return the damage dealt, or -1 if the hit was blocked/cancelled.
     */
    public double trueDamage(Player caster, LivingEntity target, double base, Power power, String abilityName, double limit) {
        FileConfiguration cfg = plugin.getConfig();
        // the ability's own damage from config.yml, nothing multiplied on top (except the optional PvP setting)
        double amount = base;
        if (target instanceof Player) amount *= cfg.getDouble("damage.player-multiplier", 1.0);
        if (amount <= 0 || target.isDead()) return -1;
        double bypass = Math.max(0, Math.min(1, cfg.getDouble("damage.armor-bypass", 1.0)));

        // off by default: then every hit does exactly its damage
        boolean protect = cfg.getBoolean("damage.protection.enabled", false)
                && (target instanceof Player || cfg.getBoolean("damage.protection.protect-mobs", false));
        if (protect) amount = protect(target, amount);
        // the rest of what this cast may still take from them (damage.max-per-cast)
        if (limit > 0 && amount > limit) amount = limit;
        if (amount < 0.05) return -1;

        // set before the hit, so a death message for a kill by this very hit names the ability
        LastHit earlierHit = null;
        if (target instanceof Player) {
            earlierHit = lastHits.put(target.getUniqueId(),
                    new LastHit(caster.getUniqueId(), caster.getName(), abilityName, power, System.currentTimeMillis()));
        }

        DamageSource source = DamageSource.builder(DamageType.MAGIC)
                .withCausingEntity(caster)
                .withDirectEntity(caster)
                .build();

        Pending pd = new Pending(target);
        Pending previous = pending;
        pending = pd;
        double healthBefore = target.getHealth();
        double absorptionBefore = target.getAbsorptionAmount();
        target.setNoDamageTicks(0);
        try {
            target.damage(amount, source);
        } finally {
            pending = previous;
        }
        if (!pd.seen || pd.cancelled) {
            // blocked (by a region plugin, Rebirth...): it didn't count as a hit
            if (target instanceof Player) {
                if (earlierHit != null) lastHits.put(target.getUniqueId(), earlierHit);
                else lastHits.remove(target.getUniqueId());
            }
            return -1;
        }
        // only hits that went through count toward the burst cap
        if (protect) recordBurst(target, amount);
        if (target.isDead() || !target.isValid()) return amount;

        // What armor, Protection and Resistance took off, to put back, so the hit goes through full netherite, potions and
        // beacons. The event's final damage leaves out what absorption hearts (golden apples) soaked up, but that damage
        // WAS taken, so it isn't added a second time. Only a Barrier or a Frenzy that is up keeps its Resistance share off
        // (1.31.0: they say "you take less damage"), or every Resistance with damage.resistance-protects. A deadly hit that
        // something survived (a Totem of Undying) gets nothing added on top.
        double absorbed = Math.max(0, absorptionBefore - target.getAbsorptionAmount());
        double resisted = amount * resistanceShare(target, cfg.getBoolean("damage.resistance-protects", false));
        double missing = pd.finalDamage >= healthBefore ? 0
                : Math.max(0, amount - resisted - pd.finalDamage - absorbed) * bypass;
        // what they really lost (for damage.max-per-cast, lifesteal and the damage number): the hit, the absorption
        // hearts it took and what is put back below
        double taken = Math.min(amount, pd.finalDamage + absorbed + missing);
        if (missing > 0.01) {
            double absorption = target.getAbsorptionAmount();
            if (absorption > 0) {
                double take = Math.min(absorption, missing);
                target.setAbsorptionAmount(absorption - take);
                missing -= take;
            }
            if (missing > 0.01) {
                double hp = target.getHealth();
                if (hp - missing <= 0.01) {
                    // Lethal: kill through the damage system so totems, death messages and kill credit work.
                    target.setNoDamageTicks(0);
                    target.damage(Math.max(1000.0, hp * 100.0), source);
                } else {
                    target.setHealth(hp - missing);
                }
            }
        }
        if (target instanceof Player tp && tp.isValid() && !tp.isDead()) lowHealthCheck(tp);
        return taken;
    }

    // ------------------------------------------------------------------ Barrier and Frenzy shields (1.31.0)

    /** A Barrier or a Frenzy that is up: until when (ms) and how much of ability damage it takes off (0.2 per level). */
    private record Shield(long until, double share) {}

    private final Map<UUID, Shield> shields = new HashMap<>();

    /**
     * A Barrier or a Frenzy went up: for this many ticks, ability damage to this player is lowered by its Resistance level
     * (20% a level, like the Resistance it gives them against everything else). Any other Resistance (potions, beacons,
     * golden apples, passives) does nothing against abilities unless damage.resistance-protects is on.
     */
    public void shield(Player p, int level, int ticks) {
        int lvl = Math.max(0, Math.min(5, level));
        if (lvl == 0 || ticks <= 0) return;
        long now = System.currentTimeMillis();
        long until = now + ticks * 50L;
        double share = 0.2 * lvl;
        Shield old = shields.get(p.getUniqueId());
        if (old != null && old.until() > now) {
            until = Math.max(until, old.until());
            share = Math.max(share, old.share());
        }
        shields.put(p.getUniqueId(), new Shield(until, share));
    }

    /**
     * How much of an ability's hit the Resistance effect takes off this target: 20% a level, like in vanilla. Only a
     * Barrier's or a Frenzy's counts (they gave the Resistance and are still up), unless everyResistance
     * (damage.resistance-protects). Drinking milk, dying or the shield running out ends it.
     */
    private double resistanceShare(LivingEntity target, boolean everyResistance) {
        double shield = shieldShare(target);
        PotionEffect r = target.getPotionEffect(PotionEffectType.RESISTANCE);
        double level = r == null ? 0 : Math.min(1.0, 0.2 * (r.getAmplifier() + 1));
        // 1.35.0: without potion effects (effects.potion-effects, off by default) a Barrier or a Frenzy gives no
        // Resistance: its shield takes its share off by itself (see onShieldedDamage)
        if (!plugin.powers().abilityPotionsOn()) return everyResistance ? Math.max(level, shield) : shield;
        if (everyResistance) return level;
        return Math.min(level, shield);
    }

    /** The share of every hit a Barrier or a Frenzy that is up takes off this target (0 if none is up). */
    private double shieldShare(LivingEntity target) {
        Shield s = shields.get(target.getUniqueId());
        return s == null || s.until() <= System.currentTimeMillis() ? 0 : s.share();
    }

    /**
     * 1.35.0: while abilities give no potion effects (effects.potion-effects, off by default) a Barrier or a Frenzy gives
     * no Resistance, so its shield takes its share off every hit itself, like the Resistance did: abilities, weapons,
     * arrows, explosions... (not the void or /kill, which Resistance doesn't lower either).
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShieldedDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || plugin.powers().abilityPotionsOn()) return;
        EntityDamageEvent.DamageCause cause = e.getCause();
        if (cause == EntityDamageEvent.DamageCause.VOID || cause == EntityDamageEvent.DamageCause.KILL) return;
        double share = shieldShare(p);
        if (share > 0) e.setDamage(e.getDamage() * (1 - Math.min(1.0, share)));
    }

    // ------------------------------------------------------------------ a Frenzy's strength (1.35.0)

    /** A Frenzy that is up while abilities give no potion effects: until when (ms) and its Strength level. */
    private record Fury(long until, int level) {}

    private final Map<UUID, Fury> furies = new HashMap<>();

    /**
     * A Frenzy went up while abilities give no potion effects: for this many ticks the player's own melee hits do what
     * Strength would add (3 HP = 1.5 hearts a level), without the effect.
     */
    public void fury(Player p, int level, int ticks) {
        int lvl = Math.max(0, Math.min(5, level));
        if (lvl == 0 || ticks <= 0) return;
        furies.put(p.getUniqueId(), new Fury(System.currentTimeMillis() + ticks * 50L, lvl));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFuriousHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        EntityDamageEvent.DamageCause cause = e.getCause();
        if (cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK && cause != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        Fury f = furies.get(p.getUniqueId());
        if (f == null) return;
        if (f.until() <= System.currentTimeMillis()) {
            furies.remove(p.getUniqueId());
            return;
        }
        e.setDamage(e.getDamage() + 3.0 * f.level());
    }

    // ------------------------------------------------------------------ anti-instakill protection

    private final Map<UUID, Deque<double[]>> recent = new HashMap<>();
    private final Map<UUID, Long> adrenalineReady = new HashMap<>();

    /**
     * Optional (damage.protection.enabled, off by default), because it makes some hits smaller than their number:
     *  1. after burst-cap damage inside burst-window-seconds, extra ability damage is reduced,
     *     but never below min-per-hit, so a hit always takes a real chunk of health
     *  2. a player above no-one-shot-above-percent health can't die from one hit
     * The numbers in config.yml are hearts; in here everything is HP (2 = 1 heart).
     */
    private double protect(LivingEntity target, double amount) {
        FileConfiguration cfg = plugin.getConfig();
        String p = "damage.protection.";
        double original = amount;

        long now = System.currentTimeMillis();
        long window = (long) (cfg.getDouble(p + "burst-window-seconds", 4) * 1000);
        Deque<double[]> list = recent.computeIfAbsent(target.getUniqueId(), k -> new ArrayDeque<>());
        while (!list.isEmpty() && now - list.peekFirst()[0] > window) list.pollFirst();
        double taken = 0;
        for (double[] e : list) taken += e[1];
        double cap = cfg.getDouble(p + "burst-cap", 10.0) * 2;
        double keep = 1.0 - Math.max(0, Math.min(1, cfg.getDouble(p + "burst-reduction", 0.5)));
        if (cap > 0) {
            if (taken >= cap) {
                amount *= keep;
            } else if (taken + amount > cap) {
                double over = taken + amount - cap;
                amount = (cap - taken) + over * keep;
            }
        }

        // the burst cap never shrinks a hit to a tickle: at least min-per-hit (but never more than the hit itself was)
        double floor = Math.min(original, Math.max(0, cfg.getDouble(p + "min-per-hit", 0.5) * 2));
        if (amount < floor) amount = floor;

        if (cfg.getBoolean(p + "no-one-shot", true)) {
            double max = maxHealth(target);
            double pool = target.getHealth() + target.getAbsorptionAmount();
            double above = cfg.getDouble(p + "no-one-shot-above-percent", 50) / 100.0;
            if (target.getHealth() >= max * above && amount >= pool) {
                amount = Math.max(0, pool - cfg.getDouble(p + "leave-health", 1.0) * 2);
            }
        }

        return amount;
    }

    /** Remembers ability damage that landed, for the burst cap. */
    private void recordBurst(LivingEntity target, double amount) {
        recent.computeIfAbsent(target.getUniqueId(), k -> new ArrayDeque<>())
                .addLast(new double[]{System.currentTimeMillis(), amount});
    }

    /** At low health: a warning, a heartbeat and a short burst of adrenaline (speed) to escape. */
    private void lowHealthCheck(Player p) {
        FileConfiguration cfg = plugin.getConfig();
        double ratio = p.getHealth() / maxHealth(p);
        if (ratio > cfg.getDouble("damage.protection.low-health-percent", 30) / 100.0) return;
        long now = System.currentTimeMillis();
        Long ready = adrenalineReady.get(p.getUniqueId());
        if (ready != null && ready > now) return;
        adrenalineReady.put(p.getUniqueId(), now + (long) (cfg.getDouble("damage.protection.adrenaline-cooldown-seconds", 20) * 1000));

        p.sendActionBar(Component.text("⚠ LOW HEALTH - run, heal or fight! ⚠", NamedTextColor.RED));
        p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1.2f);
        // the burst of Speed is a potion effect: only while abilities give them (effects.potion-effects)
        if (cfg.getBoolean("damage.protection.adrenaline", true) && plugin.powers().abilityPotionsOn()) {
            int ticks = (int) (cfg.getDouble("damage.protection.adrenaline-seconds", 3) * 20);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, ticks, 1, false, false, true));
            Location at = p.getLocation().add(0, 1, 0);
            plugin.displays().flash(at, org.bukkit.Color.fromRGB(0xFF3B3B), 1.6f, 6);
            plugin.displays().shockwave(at, plugin.powers().get(p) != null ? plugin.powers().get(p).theme()
                    : com.mythicpowers.power.Power.VAMPIRE.theme(), 0.3, 1.6, 10, 6, 0.16f);
        }
    }

    public void forget(UUID id) {
        recent.remove(id);
        adrenalineReady.remove(id);
        lastHits.remove(id);
        shields.remove(id);
        furies.remove(id);
    }

    /** Mobs that die are forgotten too (only matters with damage.protection.protect-mobs). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onMobDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof Player)) recent.remove(e.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamageMonitor(EntityDamageEvent e) {
        Pending pd = pending;
        if (pd == null || e.getEntity() != pd.target) return;
        pd.seen = true;
        pd.cancelled = e.isCancelled();
        pd.finalDamage = e.getFinalDamage();
    }

    // ------------------------------------------------------------------ status effects

    private static final Status[] CURSES = {
            Status.SLOW, Status.BLIND, Status.WITHER, Status.POISON, Status.BURN, Status.FREEZE,
            Status.LEVITATE, Status.WEAKNESS, Status.NAUSEA, Status.DARKNESS, Status.KNOCKUP
    };

    /** The random curses while abilities give no potion effects (effects.potion-effects off). */
    private static final Status[] PLAIN_CURSES = {Status.BURN, Status.FREEZE, Status.LEVITATE, Status.KNOCKUP};

    public void applyStatus(Cast c, LivingEntity t, Status status, double damage) {
        // how long and how strong each effect is: effects.<name>-seconds / -level / -strength in config.yml.
        // 1.35.0: while abilities give no potion effects (effects.potion-effects, off by default) the effects that are
        // only a potion effect do nothing, Levitation lifts them up instead, Frostbite is the frost alone and a silence
        // doesn't weaken them as well.
        boolean potions = plugin.powers().abilityPotionsOn();
        switch (status) {
            case NONE -> { }
            case SLOW -> pot(potions, t, PotionEffectType.SLOWNESS, ticks("slow", 3), amp("slow", 2));
            case ROOT -> pot(potions, t, PotionEffectType.SLOWNESS, ticks("root", 2), 4);
            case BLIND -> pot(potions, t, PotionEffectType.BLINDNESS, ticks("blind", 2.5), 0);
            case DARKNESS -> pot(potions, t, PotionEffectType.DARKNESS, ticks("darkness", 4), 0);
            case WITHER -> pot(potions, t, PotionEffectType.WITHER, ticks("wither", 4), amp("wither", 2));
            case POISON -> pot(potions, t, PotionEffectType.POISON, ticks("poison", 4), amp("poison", 2));
            case BURN -> t.setFireTicks(Math.max(t.getFireTicks(), ticks("burn", 4)));
            case FREEZE -> {
                t.setFreezeTicks(Math.max(t.getFreezeTicks(), ticks("freeze", 8)));
                pot(potions, t, PotionEffectType.SLOWNESS, 60, 2);
            }
            case LEVITATE -> {
                if (potions) {
                    pot(true, t, PotionEffectType.LEVITATION, ticks("levitate", 1.25), amp("levitate", 2));
                } else {
                    // no Levitation effect: a lift up into the air instead (a higher level lifts higher)
                    Vector v = t.getVelocity();
                    double lift = Math.min(1.5, 0.45 + 0.15 * Math.max(1, plugin.getConfig().getInt("effects.levitate-level", 2)));
                    t.setVelocity(new Vector(v.getX(), Math.max(v.getY(), lift), v.getZ()));
                }
            }
            case WEAKNESS -> pot(potions, t, PotionEffectType.WEAKNESS, ticks("weakness", 4), amp("weakness", 2));
            case NAUSEA -> pot(potions, t, PotionEffectType.NAUSEA, ticks("nausea", 6), 0);
            case KNOCKUP -> {
                Vector v = t.getVelocity();
                double up = Math.max(0, plugin.getConfig().getDouble("effects.knockup-strength", 0.85));
                t.setVelocity(new Vector(v.getX(), Math.max(v.getY(), up), v.getZ()));
            }
            case PULL -> {
                Vector v = c.player().getLocation().toVector().subtract(t.getLocation().toVector());
                v.setY(0);
                double pull = Math.max(0, plugin.getConfig().getDouble("effects.pull-strength", 0.9));
                if (v.lengthSquared() > 0.04) t.setVelocity(v.normalize().multiply(pull).setY(0.3));
            }
            case LIFESTEAL -> heal(c.player(), damage * plugin.getConfig().getDouble("effects.lifesteal-percent", 40) / 100.0);
            case GLOW -> pot(potions, t, PotionEffectType.GLOWING, ticks("glow", 5), 0);
            case SILENCE -> {
                if (t instanceof Player tp) {
                    plugin.powers().silence(tp, (int) (plugin.getConfig().getDouble("effects.silence-seconds", 3) * 20));
                    tp.sendActionBar(Component.text("⛔ You have been SILENCED", NamedTextColor.RED));
                }
                pot(potions, t, PotionEffectType.WEAKNESS, 60, 0);
            }
            case RANDOM -> {
                Status[] pool = potions ? CURSES : PLAIN_CURSES;
                applyStatus(c, t, pool[ThreadLocalRandom.current().nextInt(pool.length)], damage);
            }
        }
    }

    /** Gives a potion effect, only if abilities give potion effects (on = effects.potion-effects). */
    private static void pot(boolean on, LivingEntity t, PotionEffectType type, int ticks, int amp) {
        if (!on || ticks <= 0) return;
        t.addPotionEffect(new PotionEffect(type, ticks, amp, false, false, true));
    }

    /** effects.<name>-seconds from config.yml, in ticks. */
    private int ticks(String name, double defaultSeconds) {
        double seconds = plugin.getConfig().getDouble("effects." + name + "-seconds", defaultSeconds);
        return (int) Math.round(Math.max(0, Math.min(600, seconds)) * 20);
    }

    /** effects.<name>-level from config.yml (1 = level I) as a potion amplifier (0 = level I). */
    private int amp(String name, int defaultLevel) {
        return Math.max(0, Math.min(9, plugin.getConfig().getInt("effects." + name + "-level", defaultLevel) - 1));
    }

    public static double maxHealth(LivingEntity e) {
        AttributeInstance a = e.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20.0 : a.getValue();
    }

    public static void heal(LivingEntity e, double amount) {
        if (e.isDead() || amount <= 0) return;
        e.setHealth(Math.min(maxHealth(e), e.getHealth() + amount));
    }

    // ------------------------------------------------------------------ death messages

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        LastHit hit = lastHits.remove(victim.getUniqueId());
        if (!plugin.getConfig().getBoolean("damage.death-messages", true)) return;
        if (hit == null || System.currentTimeMillis() - hit.time() > 4000) return;
        e.deathMessage(Component.text(victim.getName(), NamedTextColor.WHITE)
                .append(Component.text(" was " + hit.power().verb() + " by ", NamedTextColor.GRAY))
                .append(Component.text(hit.casterName(), NamedTextColor.WHITE))
                .append(Component.text("'s ", NamedTextColor.GRAY))
                .append(Component.text(hit.power().glyph() + " " + hit.ability(), hit.power().theme().text())));
    }
}

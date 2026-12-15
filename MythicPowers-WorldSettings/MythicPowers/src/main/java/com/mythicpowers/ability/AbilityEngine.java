package com.mythicpowers.ability;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.combat.Combat;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Status;
import com.mythicpowers.power.Theme;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Runs every ability. Each archetype is a full mechanic + custom light effects
 * (no Minecraft blocks or items): light beams, light pillars, spark rings, ghost silhouettes
 * and the power's own custom orb.
 */
public final class AbilityEngine {

    private static final double TAU = Math.PI * 2;
    private static final float DIAMOND = 0.7854f;

    private final MythicPowers plugin;

    public AbilityEngine(MythicPowers plugin) {
        this.plugin = plugin;
    }

    private Displays d() { return plugin.displays(); }

    private static ThreadLocalRandom rnd() { return ThreadLocalRandom.current(); }

    public boolean cast(Player p, Power power, AbilitySpec spec, int slot, double fx) {
        Cast c = new Cast(plugin, p, power, spec, slot, fx);
        return switch (spec.type()) {
            case OBLIVION -> oblivion(c);
            case BEAM -> beam(c);
            case ORB -> orb(c);
            case NOVA -> nova(c);
            case DASH -> dash(c);
            case BLINK -> blink(c);
            case SINGULARITY -> singularity(c);
            case RAIN -> rain(c);
            case CHAIN -> chain(c);
            case PRISON -> prison(c);
            case ERUPTION -> eruption(c);
            case AURA -> aura(c);
            case MARK -> mark(c);
            case CATACLYSM -> cataclysm(c);
            case WAVE -> wave(c);
            case REWIND -> rewind(c);
            case JUDGEMENT -> judgement(c);
            case BOOMERANG -> boomerang(c);
            case TRAP -> trap(c);
            case WALL -> wall(c);
            case TETHER -> tether(c);
            case TOTEM -> totem(c);
            case LEAP -> leap(c);
            case RAY -> ray(c);
            case DECOY -> decoy(c);
            case CORONA -> corona(c);
            case CONE -> cone(c);
            case TORNADO -> tornado(c);
            // 1.29.0
            case METEOR -> meteorStrike(c);
            case FIELD -> field(c);
            case BARRIER -> barrier(c);
            case HOOK -> hook(c);
            case SWAP -> swap(c);
            case VOLLEY -> volley(c);
            case HEX -> hex(c);
            case FRENZY -> frenzy(c);
        };
    }

    // =====================================================================================
    //                                       BEAM
    // =====================================================================================

    private boolean beam(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();

        RayTraceResult rt = p.getWorld().rayTraceBlocks(eye, dir, s.range(), FluidCollisionMode.NEVER, true);
        double len = rt == null ? s.range() : rt.getHitPosition().distance(eye.toVector());
        Location start = eye.clone().add(dir.clone().multiply(0.7)).add(0, -0.3, 0);
        Location end = eye.clone().add(dir.clone().multiply(len));
        double beamLen = Math.max(0.5, start.distance(end));
        Vector bdir = end.toVector().subtract(start.toVector());
        if (bdir.lengthSquared() < 1e-6) bdir = dir.clone();
        bdir.normalize();

        c.sound(eye, t.cast(), 1.3f, 1.2f);
        c.sound(eye, Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 1.8f);

        // wide soft glow + coloured mid layer + blazing core
        d().beam(start, bdir, beamLen, t.primary(), 95, 0.8f, 10);
        d().beam(start, bdir, beamLen, t.secondary(), 160, 0.38f, 11);
        d().beam(start, bdir, beamLen, t.accent(), 245, 0.16f, 12);
        d().flash(start, t.accent(), 1.4f, 5);
        Fx.helix(start, bdir, beamLen, 0.5, beamLen / 2.2, 0, t.secondary(), 1.0f);
        Fx.helix(start, bdir, beamLen, 0.5, beamLen / 2.2, Math.PI, t.accent(), 1.0f);
        for (int i = 0; i < c.n(10); i++) {
            Location pt = start.clone().add(bdir.clone().multiply(rnd().nextDouble() * beamLen));
            Location to = pt.clone().add(rnd().nextDouble(-0.9, 0.9), rnd().nextDouble(-0.6, 0.9), rnd().nextDouble(-0.9, 0.9));
            d().spark(pt, to, i % 2 == 0 ? t.secondary() : t.primary(), 230, 0.14f, 8);
        }
        // pulses of light racing down the beam
        for (int i = 0; i < c.n(3); i++) {
            final int delay = i * 2;
            Bukkit.getScheduler().runTaskLater(plugin, () -> d().spark(start, end, t.accent(), 240, 0.45f, 6), delay + 1L);
        }
        if (c.fx() >= 1.8 || c.power().topTier()) {
            // a second, twisting lance and a wound in reality left hanging in the air
            Vector side = bdir.getCrossProduct(Fx.up());
            if (side.lengthSquared() < 1e-4) side = new Vector(1, 0, 0);
            side.normalize().multiply(0.45);
            d().beam(start.clone().add(side), bdir, beamLen, t.primary(), 140, 0.22f, 13);
            d().beam(start.clone().subtract(side), bdir, beamLen, t.primary(), 140, 0.22f, 13);
            for (int i = 0; i < c.n(8); i++) {
                Location pt = start.clone().add(bdir.clone().multiply(rnd().nextDouble() * beamLen));
                d().sprite(pt, i % 2 == 0 ? t.secondary() : t.primary(), 200, 0.35f + rnd().nextFloat() * 0.3f, 30 + rnd().nextInt(20));
            }
        }
        if (c.power() == Power.EREBUS) {
            // Void: a black lance of nothing down the middle, a wide rift that hangs in the air for a moment,
            // and small black holes torn open all along the path
            d().beam(start, bdir, beamLen, Displays.VOID_BLACK, 255, 0.5f, 26);
            d().beam(start, bdir, beamLen, t.primary(), 110, 1.2f, 18);
            Fx.helix(start, bdir, beamLen, 0.9, beamLen / 1.6, Math.PI / 2, t.primary(), 1.2f);
            int holes = Math.max(2, Math.min(8, (int) (beamLen / 5)));
            for (int i = 1; i <= holes; i++) {
                Location at = start.clone().add(bdir.clone().multiply(beamLen * i / (holes + 1)));
                Bukkit.getScheduler().runTaskLater(plugin, () -> d().voidHole(at, t, 0.7f, 14), i);
            }
        }
        impact(c, end, 1.2);

        Location mid = start.clone().add(bdir.clone().multiply(beamLen / 2));
        Vector a = start.toVector(), b = end.toVector();
        for (LivingEntity e : c.enemies(mid, beamLen / 2 + 2)) {
            double dist = distToSegment(Combat.center(e).toVector(), a, b);
            if (dist > s.radius() + e.getWidth() / 2) continue;
            if (c.hit(e, s.damage()) && s.status() != Status.PULL) {
                Vector v = e.getVelocity().add(bdir.clone().multiply(0.35));
                v.setY(Math.max(v.getY(), 0.25));
                e.setVelocity(v);
            }
        }
        return true;
    }

    // =====================================================================================
    //                                    ORB (projectile)
    // =====================================================================================

    private boolean orb(Cast c) {
        int count = Math.max(1, c.spec().duration());
        c.sound(c.player().getEyeLocation(), c.theme().cast(), 1f, 1.3f);
        for (int i = 0; i < count; i++) {
            double off = count == 1 ? 0 : (i - (count - 1) / 2.0) * 0.18;
            int delay = i * 4;
            if (delay == 0) launchOrb(c, off);
            else Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (c.player().isOnline() && !c.player().isDead()) launchOrb(c, off);
            }, delay);
        }
        return true;
    }

    private void launchOrb(Cast c, double yawOffset) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize().rotateAroundY(yawOffset);
        Location pos = eye.clone().add(dir.clone().multiply(1.0)).add(0, -0.2, 0);
        pos.setYaw(0f);
        pos.setPitch(0f);

        float coreS = s.duration() > 1 ? 0.45f : 0.7f;
        ItemDisplay core = d().orb(pos, c.power(), coreS, 0);
        TextDisplay halo = d().quad(pos, t.primary(), 85,
                Displays.quadTf(new Quaternionf().rotationZ(DIAMOND), coreS * 1.6f, coreS * 1.6f, new Vector3f()),
                Display.Billboard.CENTER, 0);
        core.setTeleportDuration(1);
        halo.setTeleportDuration(1);

        double speed = 0.9;
        int maxTicks = (int) (s.range() / speed);
        c.sound(pos, t.cast(), 0.8f, 1.6f);

        new BukkitRunnable() {
            int tick = 0;
            Vector vel = dir.clone().multiply(speed);

            @Override
            public void run() {
                tick++;
                LivingEntity seek = nearestInFront(c, pos, vel, 7);
                if (seek != null) {
                    Vector to = Combat.center(seek).toVector().subtract(pos.toVector());
                    if (to.lengthSquared() > 1e-4) {
                        to.normalize();
                        vel = vel.clone().normalize().multiply(0.8).add(to.multiply(0.2)).normalize().multiply(speed);
                    }
                }
                Location prev = pos.clone();
                pos.add(vel);
                if (core.isValid()) core.teleport(pos);
                if (halo.isValid()) halo.teleport(pos);
                if (tick % 2 == 0) d().spin(core, new Quaternionf().rotateXYZ(tick * 0.3f, tick * 0.45f, 0f), coreS, 2);
                // comet tail of light + sparks spiralling around the orb
                d().sprite(prev, tick % 2 == 0 ? t.primary() : t.secondary(), 210, coreS * 0.55f, 7);
                Fx.ring(pos, vel, 0.5, 8, tick * 0.6, t.accent(), 0.8f);
                Vector[] basis = Fx.basis(vel);
                int sats = Math.min(12, c.n(2));
                // Void's fragments drag a trail of tiny black holes behind them
                if (c.power() == Power.EREBUS && tick % 3 == 0) d().voidHole(prev, t, 0.3f, 7);
                for (int k = 0; k < sats; k++) {
                    double a = tick * 0.7 + k * TAU / sats;
                    d().sprite(Fx.around(pos, basis, a, 0.6), k % 2 == 0 ? t.accent() : t.primary(), 225, 0.16f, 6);
                }

                boolean blocked = !pos.getBlock().isPassable();
                LivingEntity contact = null;
                for (LivingEntity e : c.enemies(pos, 1.6)) {
                    if (e.getBoundingBox().expand(0.35).contains(pos.toVector())) {
                        contact = e;
                        break;
                    }
                }
                if (blocked || contact != null || tick >= maxTicks) {
                    cancel();
                    d().remove(core);
                    d().remove(halo);
                    explodeOrb(c, pos.clone());
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void explodeOrb(Cast c, Location at) {
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        impact(c, at, s.radius() / 2.0);
        d().shockwave(at, t, 0.3, s.radius(), 16, 8, 0.3f);
        for (LivingEntity e : c.enemies(at, s.radius())) {
            if (c.hit(e, s.damage())) e.setVelocity(outward(at, e).multiply(0.5).setY(0.3));
        }
    }

    private LivingEntity nearestInFront(Cast c, Location pos, Vector vel, double r) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : c.enemies(pos, r)) {
            Vector to = Combat.center(e).toVector().subtract(pos.toVector());
            if (to.dot(vel) <= 0) continue;
            double dd = to.lengthSquared();
            if (dd < bestD) {
                bestD = dd;
                best = e;
            }
        }
        return best;
    }

    // =====================================================================================
    //                                    NOVA (shockwave)
    // =====================================================================================

    /**
     * Where an ability that normally happens around you is centred: on you when its range is 0 (the default),
     * otherwise on the spot you look at, up to range blocks away.
     */
    private Location centre(Cast c, Location aroundYou) {
        double range = c.spec().range();
        return range > 0 ? ground(targetPoint(c.player(), range), 12) : aroundYou;
    }

    private boolean nova(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = s.radius();
        Location base = centre(c, p.getLocation()).add(0, 0.15, 0);
        Location mid = base.clone().add(0, 1.0, 0);
        boolean pull = s.status() == Status.PULL;
        int sparks = (int) (r * 5) + 10;

        c.sound(base, t.cast(), 1.4f, pull ? 0.6f : 1.0f);
        c.sound(base, t.impact(), 1.2f, 0.7f);

        if (pull) {
            d().shockwave(mid, t, r, 0.4, sparks, 9, 0.32f);
            d().shockwave(base.clone().add(0, 0.2, 0), t, r * 0.8, 0.3, sparks / 2, 11, 0.24f);
        } else {
            d().shockwave(mid, t, 0.6, r, sparks, 9, 0.32f);
            d().shockwave(base.clone().add(0, 0.2, 0), t, 0.4, r * 0.85, sparks / 2, 11, 0.24f);
            d().shockwave(mid.clone().add(0, 0.7, 0), t, 0.3, r * 0.6, sparks / 3, 8, 0.2f);
        }
        d().flash(mid, t.accent(), (float) (2.0 + r * 0.25), 7);
        d().floor(base.clone().add(0, 0.02, 0), t.secondary(), 70, (float) (r * 1.4), 14);
        d().pillar(base, t.primary(), 150, 1.4f, 3.2f, 2, 10);
        // pillars of light bursting up around the edge of the blast
        int ring = c.n(6);
        for (int i = 0; i < ring; i++) {
            double a = i * TAU / ring;
            Location edge = ground(base.clone().add(Math.cos(a) * r * 0.85, 1.5, Math.sin(a) * r * 0.85), 4);
            final Location at = edge;
            Bukkit.getScheduler().runTaskLater(plugin, () -> d().pillar(at, i2c(t, a), 200, 0.35f, 2.6f, 2, 9), 4L);
        }
        Fx.expandingRing(plugin, base, r, 9, t.primary(), t.secondary());
        Fx.sphere(mid, 1.3, 50, t.accent(), 1.4f);

        if (c.ultimate()) {
            // Supernova: a rune circle, a towering pillar, and a second detonation
            d().runeCircle(base.clone().add(0, 0.3, 0), t, r * 0.6, 8, 30, 2.0f, 0);
            d().pillar(base, t.accent(), 235, 0.9f, 24f, 3, 16);
            d().pillar(base, t.primary(), 110, 3.5f, 24f, 4, 18);
            d().flash(mid, Color.WHITE, 6f, 9);
            Fx.sphere(mid, 2.6, 120, t.primary(), 1.8f);
            c.sound(base, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.6f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                d().shockwave(mid, t, 0.5, r * 1.15, sparks, 12, 0.4f);
                d().burst(mid, t, 24, r * 0.5, 12);
                Fx.expandingRing(plugin, base, r * 1.1, 12, t.accent(), t.primary());
            }, 5L);
        }

        for (LivingEntity e : c.enemies(mid, r)) {
            if (!c.hit(e, s.damage())) continue;
            Vector out = outward(mid, e);
            if (pull) e.setVelocity(out.multiply(-0.9).setY(0.35));
            else e.setVelocity(out.multiply(c.ultimate() ? 1.6 : 1.1).setY(0.45));
        }
        return true;
    }

    // =====================================================================================
    //                                       DASH
    // =====================================================================================

    private boolean dash(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        Vector dir = p.getLocation().getDirection();
        dir.setY(Math.max(-0.15, Math.min(0.35, dir.getY())));
        dir.normalize();
        double power = 0.8 + s.range() * 0.13;
        Vector vel = dir.clone().multiply(power);
        vel.setY(dir.getY() * power + 0.15);
        p.setVelocity(vel);
        p.setFallDistance(0);

        c.sound(p.getLocation(), t.cast(), 1.2f, 1.4f);
        c.sound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 0.7f);
        Fx.ring(p.getLocation().add(0, 1, 0), dir, 1.0, 20, 0, t.primary(), 1.4f);
        d().shockwave(p.getLocation().add(0, 0.2, 0), t, 0.3, 2.0, 12, 6, 0.2f);
        d().flash(p.getLocation().add(0, 1, 0), t.accent(), 1.6f, 5);

        Set<UUID> hit = new HashSet<>();
        new BukkitRunnable() {
            int tick = 0;
            Location last = null;

            @Override
            public void run() {
                tick++;
                if (!p.isOnline() || p.isDead() || tick > 12) {
                    cancel();
                    if (p.isOnline()) {
                        Fx.ring(p.getLocation().add(0, 0.1, 0), Fx.up(), 1.2, 18, 0, t.secondary(), 1.2f);
                        d().shockwave(p.getLocation().add(0, 0.2, 0), t, 0.2, 1.6, 10, 6, 0.18f);
                    }
                    return;
                }
                p.setFallDistance(0);
                Location l = p.getLocation();
                if (tick % 2 == 0) d().ghost(l, t.primary(), 10);
                // a streak of light drawn along the dash
                if (last != null && last.getWorld() == l.getWorld()) {
                    Vector span = l.toVector().subtract(last.toVector());
                    if (span.lengthSquared() > 0.04) {
                        d().beam(last.clone().add(0, 1, 0), span, span.length(), t.accent(), 210, 0.14f, 9);
                        if (c.fx() >= 1.4) d().beam(last.clone().add(0, 0.4, 0), span, span.length(), t.primary(), 150, 0.3f, 8);
                    }
                }
                last = l;
                d().sprite(l.clone().add(rnd().nextDouble(-0.4, 0.4), rnd().nextDouble(0.2, 1.8), rnd().nextDouble(-0.4, 0.4)),
                        tick % 2 == 0 ? t.secondary() : t.accent(), 220, 0.22f, 8);
                Fx.fade(l.clone().add(0, 1, 0), t.primary(), t.secondary(), 1.4f, 6, 0.35);
                for (LivingEntity e : c.enemies(l.clone().add(0, 1, 0), s.radius())) {
                    if (!hit.add(e.getUniqueId())) continue;
                    if (c.hit(e, s.damage())) d().burst(Combat.center(e), t, 6, 1.1, 7);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                                    BLINK (teleport)
    // =====================================================================================

    private boolean blink(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();

        RayTraceResult rt = p.getWorld().rayTraceBlocks(eye, dir, s.range(), FluidCollisionMode.NEVER, true);
        double dist = rt == null ? s.range() : Math.max(0, rt.getHitPosition().distance(eye.toVector()) - 0.8);
        Location dest = null;
        for (double dd = dist; dd >= 1.0; dd -= 0.5) {
            Location feet = eye.clone().add(dir.clone().multiply(dd)).subtract(0, 1.5, 0);
            Location safe = safeSpot(feet);
            if (safe != null) {
                dest = safe;
                break;
            }
        }
        if (dest == null) return c.fail("No space to teleport there!");

        Location from = p.getLocation();
        dest.setYaw(from.getYaw());
        dest.setPitch(from.getPitch());

        // Departure: implosion + ghost + a stream of light to the destination
        Location fromMid = from.clone().add(0, 1, 0);
        Location destMid = dest.clone().add(0, 1, 0);
        d().shockwave(fromMid, t, 2.4, 0.2, c.n(14), 6, 0.26f);
        d().ghost(from, t.primary(), 16);
        d().pillar(from, t.secondary(), 170, 0.9f, 4f, 2, 10);
        d().floor(from.clone().add(0, 0.04, 0), t.primary(), 110, 2.4f, 14);
        if (c.fx() >= 1.8 || c.power().topTier()) {
            // space folds: a second implosion and a tear left where you stood
            d().shockwave(fromMid.clone().add(0, 0.8, 0), t, 3.2, 0.1, c.n(10), 8, 0.2f);
            d().flash(fromMid, t.secondary(), 2.6f, 8);
        }
        Fx.sphere(fromMid, 1.0, 40, t.secondary(), 1.3f);
        for (int i = 0; i < 8; i++) {
            Location a = fromMid.clone().add(rnd().nextDouble(-0.5, 0.5), rnd().nextDouble(-0.7, 0.7), rnd().nextDouble(-0.5, 0.5));
            Location b = destMid.clone().add(rnd().nextDouble(-0.5, 0.5), rnd().nextDouble(-0.7, 0.7), rnd().nextDouble(-0.5, 0.5));
            d().spark(a, b, i % 2 == 0 ? t.accent() : t.primary(), 235, 0.22f, 5);
        }
        c.sound(from, t.cast(), 1.2f, 1.5f);

        p.teleport(dest);
        p.setFallDistance(0);

        if (c.power() == Power.EREBUS) {
            // Void: a black hole swallows the spot you left, a tunnel of nothing joins it to where you arrive,
            // and a second black hole bursts open around you
            Vector span = destMid.toVector().subtract(fromMid.toVector());
            if (span.lengthSquared() > 0.01) {
                d().beam(fromMid, span, span.length(), Displays.VOID_BLACK, 255, 0.35f, 12);
                d().beam(fromMid, span, span.length(), t.primary(), 120, 0.9f, 10);
            }
            d().voidHole(fromMid, t, 1.8f, 18);
            d().voidHole(destMid, t, 2.2f, 12);
            Fx.bolt(fromMid, destMid, t.accent(), 1.1f, 0.6);
        }

        // Arrival: explosion of light
        impact(c, destMid, 1.4);
        d().shockwave(destMid, t, 0.4, s.radius(), 18, 7, 0.28f);
        d().pillar(dest, t.primary(), 160, 1.0f, 4f, 2, 10);
        c.sound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.3f);
        for (LivingEntity e : c.enemies(destMid, s.radius())) {
            if (c.hit(e, s.damage())) e.setVelocity(outward(destMid, e).multiply(0.6).setY(0.3));
        }
        return true;
    }

    private Location safeSpot(Location feet) {
        for (int up = 0; up <= 1; up++) {
            Location test = feet.clone().add(0, up, 0);
            if (test.getBlock().isPassable() && test.clone().add(0, 1, 0).getBlock().isPassable()) return test;
        }
        return null;
    }

    // =====================================================================================
    //                                SINGULARITY (vortex)
    // =====================================================================================

    private boolean singularity(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = s.radius();
        int dur = Math.max(1, s.duration());

        Vector dir = p.getEyeLocation().getDirection().normalize();
        Location center = targetPoint(p, s.range()).subtract(dir.clone().multiply(1.2));
        Location g = ground(center, 4);
        if (center.getY() - g.getY() < 1.8) center.setY(g.getY() + 1.8);
        center.setYaw(0f);
        center.setPitch(0f);

        c.sound(center, t.cast(), 1.5f, 0.6f);
        c.sound(center, Sound.BLOCK_BEACON_ACTIVATE, 1.2f, 0.5f);

        float coreMax = (float) (1.0 + r * 0.15);
        Quaternionf diamond = new Quaternionf().rotationZ(DIAMOND);
        ItemDisplay core = d().orb(center, c.power(), 0.05f, 0);
        TextDisplay halo = d().quad(center, t.secondary(), 175,
                Displays.quadTf(diamond, 0.05f, 0.05f, new Vector3f()), Display.Billboard.CENTER, 0);
        TextDisplay rim = d().quad(center, t.primary(), 70,
                Displays.quadTf(diamond, 0.05f, 0.05f, new Vector3f()), Display.Billboard.CENTER, 0);
        d().animate(core, Displays.orbTf(new Quaternionf(), coreMax), 14, 2);
        d().animate(halo, Displays.quadTf(diamond, coreMax * 2.2f, coreMax * 2.2f, new Vector3f()), 14, 2);
        d().animate(rim, Displays.quadTf(diamond, coreMax * 3.6f, coreMax * 3.6f, new Vector3f()), 16, 2);
        d().runeCircle(center.clone().add(0, -1.2, 0), t, r * 0.85, 8, dur, 1.4f, 0);
        d().floor(g.clone().add(0, 0.05, 0), t.secondary(), 60, (float) (r * 1.6), dur + 6);

        // motes of light caught in orbit
        List<TextDisplay> motes = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            TextDisplay m = d().quad(center, i % 2 == 0 ? t.primary() : t.accent(), 230,
                    Displays.quadTf(diamond, 0.22f, 0.22f, new Vector3f()), Display.Billboard.CENTER, 0);
            m.setTeleportDuration(2);
            motes.add(m);
        }

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > dur) {
                    cancel();
                    collapse();
                    return;
                }
                if (tick > 16 && tick % 3 == 0) {
                    d().spin(core, new Quaternionf().rotateXYZ(tick * 0.15f, tick * 0.22f, 0f), coreMax, 3);
                }
                if (tick % 2 == 0) {
                    for (int i = 0; i < motes.size(); i++) {
                        double a = tick * 0.2 + i * TAU / motes.size();
                        double rr = r * (0.35 + 0.25 * Math.sin(tick * 0.1 + i));
                        Location ml = center.clone().add(Math.cos(a) * rr, Math.sin(a * 2 + i) * 0.5, Math.sin(a) * rr);
                        if (motes.get(i).isValid()) motes.get(i).teleport(ml);
                    }
                }
                // three-armed accretion spiral
                for (int arm = 0; arm < 3; arm++) {
                    for (int k = 1; k <= 10; k++) {
                        double rr = r * k / 10.0;
                        double a = arm * TAU / 3 + k * 0.45 - tick * 0.28;
                        Location pt = center.clone().add(Math.cos(a) * rr, Math.sin(k + tick * 0.2) * 0.08, Math.sin(a) * rr);
                        Fx.dust(pt, k % 2 == 0 ? t.primary() : t.secondary(), (float) (0.7 + 0.08 * k));
                    }
                }

                for (LivingEntity e : c.enemies(center, r * 1.6)) {
                    Vector to = center.toVector().subtract(Combat.center(e).toVector());
                    double dist = to.length();
                    if (dist < 0.3) continue;
                    double str = 0.1 + 0.16 * (1 - Math.min(1, dist / (r * 1.6)));
                    e.setVelocity(e.getVelocity().multiply(0.7).add(to.multiply(str / dist)));
                }
                if (tick % 10 == 0) {
                    d().shockwave(center, t, r, 0.4, 14, 8, 0.22f);
                    for (LivingEntity e : c.enemies(center, r)) c.hit(e, s.damage(), tick % 20 == 0);
                    c.sound(center, t.impact(), 0.7f, 0.5f);
                }
                if (tick % 20 == 0) c.sound(center, t.cast(), 0.9f, 0.5f + tick / (float) dur);
            }

            void collapse() {
                d().animate(core, Displays.orbTf(new Quaternionf(), 0.01f), 5, 1);
                d().animate(halo, Displays.quadTf(diamond, 0.01f, 0.01f, new Vector3f()), 5, 1);
                d().animate(rim, Displays.quadTf(diamond, 0.01f, 0.01f, new Vector3f()), 5, 1);
                for (TextDisplay m : motes) d().glide(m, center, 5, 1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    d().remove(core);
                    d().remove(halo);
                    d().remove(rim);
                    motes.forEach(m -> d().remove(m));
                    impact(c, center, r / 2.0);
                    d().flash(center, Color.WHITE, (float) (r * 1.2), 9);
                    d().shockwave(center, t, 0.5, r * 1.3, 32, 9, 0.4f);
                    d().burst(center, t, 20, r * 0.7, 12);
                    Fx.expandingRing(plugin, center, r * 1.3, 8, t.accent(), t.primary());
                    c.sound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.3f, 0.7f);
                    for (LivingEntity e : c.enemies(center, r * 1.2)) {
                        if (c.hit(e, s.finaleDamage())) e.setVelocity(outward(center, e).multiply(1.2).setY(0.55));
                    }
                }, 6L);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                                   RAIN (barrage)
    // =====================================================================================

    private boolean rain(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = s.radius();
        int dur = Math.max(1, s.duration());
        Location center = ground(targetPoint(p, s.range()), 12);
        center.setYaw(0f);
        center.setPitch(0f);

        c.sound(center, t.cast(), 1.5f, 0.7f);
        c.sound(p.getLocation(), t.cast(), 1f, 0.7f);
        d().runeCircle(center.clone().add(0, 0.3, 0), t, r + 0.3, 10, dur + 20, 1.8f, 0);
        d().floor(center.clone().add(0, 0.05, 0), t.primary(), 55, (float) (r * 2.0), dur + 18);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > dur + 12) {
                    cancel();
                    return;
                }
                if (tick % 4 == 0) {
                    Location gc = center.clone().add(0, 0.1, 0);
                    Fx.ring(gc, Fx.up(), r, (int) (r * 10), tick * 0.05, t.primary(), 1.2f);
                    Fx.ring(gc, Fx.up(), r * 0.65, (int) (r * 7), -tick * 0.07, t.secondary(), 1.0f);
                    Fx.star(gc, Fx.up(), r * 0.65, 7, tick * 0.03, t.accent(), 0.9f);
                }
                if (tick <= dur && tick % 3 == 0) meteor();
            }

            void meteor() {
                ThreadLocalRandom rand = rnd();
                Location target;
                List<LivingEntity> inside = c.enemies(center, r);
                if (rand.nextInt(3) == 0 && !inside.isEmpty()) {
                    target = inside.get(rand.nextInt(inside.size())).getLocation();
                } else {
                    double a = rand.nextDouble(TAU), rr = r * Math.sqrt(rand.nextDouble());
                    target = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                }
                Location impactAt = ground(target.clone().add(0, 3, 0), 10);
                impactAt.setYaw(0f);
                impactAt.setPitch(0f);
                Location sky = impactAt.clone().add(rand.nextDouble(-4, 4), 16, rand.nextDouble(-4, 4));

                float size = (float) (0.7 + rand.nextDouble() * 0.45);
                ItemDisplay m = d().orb(sky, c.power(), size, 14);
                TextDisplay glow = d().quad(sky, t.primary(), 110,
                        Displays.quadTf(new Quaternionf().rotationZ(DIAMOND), size * 1.7f, size * 1.7f, new Vector3f()),
                        Display.Billboard.CENTER, 14);
                d().spin(m, Displays.randomRot(), size, 9);
                d().glide(m, impactAt.clone().add(0, 0.4, 0), 7, 2);
                d().glide(glow, impactAt.clone().add(0, 0.4, 0), 7, 2);
                d().spark(sky, impactAt, t.secondary(), 200, 0.3f, 8);
                Fx.line(sky, impactAt, 0.8, t.secondary(), 0.7f);
                Fx.ring(impactAt.clone().add(0, 0.1, 0), Fx.up(), 2.2, 16, 0, t.accent(), 1.0f);

                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    d().remove(m);
                    d().remove(glow);
                    Location hitAt = impactAt.clone().add(0, 0.5, 0);
                    impact(c, hitAt, 0.9);
                    d().pillar(impactAt, t.accent(), 210, 0.45f, 3.2f, 1, 8);
                    for (LivingEntity e : c.enemies(hitAt, 2.6)) c.hit(e, s.damage());
                }, 9L);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                                       CHAIN
    // =====================================================================================

    private boolean chain(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        LivingEntity first = aimed(p, s.range(), 1.2);
        if (first == null) return c.miss("no target in sight");

        int jumps = Math.max(1, s.duration());
        List<LivingEntity> links = new ArrayList<>();
        links.add(first);
        LivingEntity cur = first;
        while (links.size() < jumps) {
            LivingEntity next = null;
            double best = Double.MAX_VALUE;
            for (LivingEntity e : c.enemies(Combat.center(cur), s.radius())) {
                if (links.contains(e)) continue;
                double dd = e.getLocation().distanceSquared(cur.getLocation());
                if (dd < best) {
                    best = dd;
                    next = e;
                }
            }
            if (next == null) break;
            links.add(next);
            cur = next;
        }

        c.sound(p.getEyeLocation(), t.cast(), 1.3f, 1.2f);
        for (int i = 0; i < links.size(); i++) {
            final int idx = i;
            final LivingEntity target = links.get(i);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!target.isValid() || target.isDead()) return;
                Location from;
                if (idx == 0) {
                    Location eye = p.getEyeLocation();
                    from = eye.clone().add(eye.getDirection().multiply(0.6)).subtract(0, 0.3, 0);
                } else {
                    from = Combat.center(links.get(idx - 1));
                }
                Location to = Combat.center(target);
                Vector span = to.toVector().subtract(from.toVector());
                double len = span.length();
                if (len > 0.1) {
                    d().beam(from, span, len, t.primary(), 110, 0.35f, 6);
                    d().beam(from, span, len, t.accent(), 245, 0.08f, 7);
                }
                Fx.bolt(from, to, t.primary(), 1.2f, 0.55);
                Fx.bolt(from, to, t.accent(), 0.6f, 0.35);
                d().flash(to, t.accent(), 1.6f, 5);
                d().burst(to, t, 6, 1.1, 7);
                c.sound(to, t.impact(), 1f, 1.0f + idx * 0.12f);
                c.hit(target, s.damage());
            }, 1L + i * 3L);
        }
        return true;
    }

    // =====================================================================================
    //                                      PRISON
    // =====================================================================================

    private boolean prison(Cast c) {
        if (c.spec().radius() >= 2.5) return prisonZone(c);
        LivingEntity target = aimed(c.player(), c.spec().range(), 1.0);
        if (target == null) return c.miss("no target in sight");
        cage(c, target);
        return true;
    }

    private void cage(Cast c, LivingEntity target) {
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        int dur = Math.max(1, s.duration());
        Location anchor = target.getLocation();
        anchor.setYaw(0f);
        anchor.setPitch(0f);
        float h = (float) Math.max(2.4, target.getHeight() + 0.6);
        double rr = Math.max(0.8, target.getWidth() * 0.9 + 0.3);

        List<TextDisplay> bars = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            Location at = anchor.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
            TextDisplay b = d().quad(at, i % 2 == 0 ? t.primary() : t.accent(), 215, Displays.barTf(0.12f, 0.02f),
                    Display.Billboard.VERTICAL, dur + 12);
            d().animate(b, Displays.barTf(0.12f, h), 5, 1 + i);
            bars.add(b);
        }
        d().floor(anchor.clone().add(0, 0.04, 0), t.secondary(), 90, (float) (rr * 2.4), dur + 6);
        TextDisplay glyph = d().text(anchor.clone().add(0, h + 0.5, 0),
                Component.text(t.rune(0), t.text()).decoration(TextDecoration.BOLD, true), 2.0f,
                Display.Billboard.CENTER, dur + 5);

        c.sound(anchor, t.cast(), 1.2f, 0.8f);
        c.sound(anchor, Sound.BLOCK_IRON_DOOR_CLOSE, 1f, 0.6f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                boolean gone = !target.isValid() || target.isDead();
                if (tick > dur || gone) {
                    cancel();
                    shatter();
                    return;
                }
                hold(target, anchor);
                // (held in place either way; the Slowness only while abilities give potion effects)
                if (tick % 20 == 1 && plugin.powers().abilityPotionsOn()) {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, 3, false, false, true));
                }
                Fx.ring(anchor.clone().add(0, 0.1, 0), Fx.up(), rr, 16, tick * 0.15, t.primary(), 1.0f);
                Fx.ring(anchor.clone().add(0, h, 0), Fx.up(), rr, 16, -tick * 0.15, t.secondary(), 1.0f);
                if (tick % 2 == 0) Fx.helix(anchor, Fx.up(), h, rr * 0.7, 1.5, tick * 0.2, t.accent(), 0.7f);
                if (tick % 10 == 0) c.hit(target, s.damage(), tick == 10 || tick % 30 == 0);
            }

            void shatter() {
                for (TextDisplay b : bars) d().animate(b, Displays.barTf(0.005f, h), 4, 1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    for (TextDisplay b : bars) d().remove(b);
                    d().remove(glyph);
                }, 6L);
                impact(c, anchor.clone().add(0, 1, 0), 1.0);
                d().burst(anchor.clone().add(0, 1, 0), t, 14, 1.8, 10);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** Keeps an entity pinned near an anchor point. */
    private void hold(LivingEntity e, Location anchor) {
        Vector off = anchor.toVector().subtract(e.getLocation().toVector());
        off.setY(0);
        Vector v = e.getVelocity();
        if (off.lengthSquared() > 0.36) {
            Vector pull = off.multiply(0.35);
            pull.setY(Math.min(0.1, v.getY()));
            e.setVelocity(pull);
        } else {
            e.setVelocity(new Vector(0, Math.min(0, v.getY()), 0));
        }
    }

    private boolean prisonZone(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = s.radius();
        int dur = Math.max(1, s.duration());
        Location center = ground(targetPoint(p, s.range()), 10);
        center.setYaw(0f);
        center.setPitch(0f);

        // a ring of light pillars around the edge
        List<TextDisplay> pillars = new ArrayList<>();
        int n = Math.max(12, (int) (r * 2.5));
        for (int i = 0; i < n; i++) {
            double a = i * TAU / n;
            Location at = center.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            float h = (float) (2.8 + rnd().nextDouble() * 1.8);
            TextDisplay b = d().quad(at, i % 2 == 0 ? t.primary() : t.accent(), i % 2 == 0 ? 190 : 235,
                    Displays.barTf(i % 2 == 0 ? 0.32f : 0.14f, 0.02f), Display.Billboard.VERTICAL, dur + 12);
            d().animate(b, Displays.barTf(i % 2 == 0 ? 0.32f : 0.14f, h), 6, 2 + i % 5);
            pillars.add(b);
        }
        d().floor(center.clone().add(0, 0.05, 0), t.secondary(), 65, (float) (r * 2.0), dur + 6);
        d().runeCircle(center.clone().add(0, 0.4, 0), t, r * 0.6, 8, dur, 1.8f, 0);
        c.sound(center, t.cast(), 1.6f, 0.6f);
        c.sound(center, Sound.BLOCK_BEACON_ACTIVATE, 1.2f, 0.7f);
        Fx.expandingRing(plugin, center.clone().add(0, 0.1, 0), r, 8, t.primary(), t.secondary());

        Map<UUID, Location> anchors = new HashMap<>();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > dur) {
                    cancel();
                    end();
                    return;
                }
                if (tick % 3 == 0) {
                    for (int k = 0; k < 4; k++) {
                        double y = r * 0.8 * k / 4.0;
                        double rad = Math.sqrt(Math.max(0, r * r - y * y));
                        Fx.ring(center.clone().add(0, y + 0.1, 0), Fx.up(), rad, (int) (rad * 5) + 6,
                                tick * 0.05 * (k % 2 == 0 ? 1 : -1), k % 2 == 0 ? t.primary() : t.secondary(), 1.0f);
                    }
                }
                if (tick % 6 == 0) Fx.star(center.clone().add(0, 0.12, 0), Fx.up(), r * 0.85, 5, tick * 0.02, t.accent(), 1.0f);

                for (LivingEntity e : c.enemies(center.clone().add(0, 1, 0), r)) {
                    Location anchor = anchors.computeIfAbsent(e.getUniqueId(), k -> {
                        Location l = e.getLocation();
                        d().burst(Combat.center(e), t, 6, 0.9, 7);
                        d().flash(Combat.center(e), t.accent(), 1.5f, 5);
                        return l;
                    });
                    hold(e, anchor);
                    // (held in place either way; the Slowness only while abilities give potion effects)
                    if (tick % 20 == 1 && plugin.powers().abilityPotionsOn()) {
                        e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, 4, false, false, true));
                    }
                    if (tick % 4 == 0) Fx.ring(Combat.center(e), Fx.up(), 0.8, 10, tick * 0.3, t.accent(), 0.8f);
                }
                if (tick % 10 == 0) {
                    for (LivingEntity e : c.enemies(center.clone().add(0, 1, 0), r)) {
                        c.hit(e, s.damage(), tick == 10 || tick % 30 == 0);
                    }
                    c.sound(center, t.impact(), 0.6f, 0.6f);
                }
            }

            void end() {
                for (TextDisplay b : pillars) d().animate(b, Displays.barTf(0.005f, 3f), 5, 1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> pillars.forEach(x -> d().remove(x)), 7L);
                d().shockwave(center.clone().add(0, 1, 0), t, 0.5, r, 24, 8, 0.28f);
                c.sound(center, Sound.BLOCK_GLASS_BREAK, 1.2f, 0.6f);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                                     ERUPTION
    // =====================================================================================

    private boolean eruption(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        int lines = Math.max(1, s.duration());
        Location origin = p.getLocation();
        Vector look = flatDir(origin);
        Set<UUID> hit = new HashSet<>();
        double spread = lines == 1 ? 0 : Math.toRadians(70);
        int steps = (int) Math.ceil(s.range() / 1.4);

        c.sound(origin, t.cast(), 1.3f, 0.7f);
        c.sound(origin, Sound.ENTITY_IRON_GOLEM_ATTACK, 0.8f, 0.6f);
        if (c.ultimate()) d().runeCircle(origin.clone().add(0, 0.3, 0), t, 1.6, 6, 30, 1.6f, 0);

        for (int li = 0; li < lines; li++) {
            double ang = lines == 1 ? 0 : -spread / 2 + spread * li / (lines - 1);
            Vector dir = look.clone().rotateAroundY(ang);
            new BukkitRunnable() {
                int step = 0;

                @Override
                public void run() {
                    step++;
                    if (step > steps) {
                        cancel();
                        return;
                    }
                    Location at = origin.clone().add(dir.clone().multiply(step * 1.4));
                    Location g = ground(at.clone().add(0, 2, 0), 6);
                    pillar(c, g, s.radius(), hit, step);
                }
            }.runTaskTimer(plugin, 0L, 2L);
        }
        return true;
    }

    private void pillar(Cast c, Location g, double w, Set<UUID> hit, int step) {
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        ThreadLocalRandom rand = rnd();
        g.setYaw(0f);
        g.setPitch(0f);

        float fw = (float) (w * 0.8);
        float hgt = (float) (2.2 + rand.nextDouble() * 1.2 + (c.ultimate() ? 1.2 : 0));
        d().pillar(g, t.primary(), 170, fw, hgt, 3, 18);
        d().pillar(g, t.accent(), 245, fw * 0.32f, hgt * 1.15f, 2, 16);
        d().floor(g.clone().add(0, 0.03, 0), t.secondary(), 110, fw * 1.6f, 14);
        for (int k = 0; k < 3; k++) {
            Location a = g.clone().add(rand.nextDouble(-w, w) * 0.5, 0.2, rand.nextDouble(-w, w) * 0.5);
            d().spark(a, a.clone().add(rand.nextDouble(-0.4, 0.4), hgt * (0.7 + rand.nextDouble() * 0.5), rand.nextDouble(-0.4, 0.4)),
                    k == 0 ? t.accent() : t.secondary(), 230, 0.22f, 8);
        }
        Fx.fade(g.clone().add(0, 0.3, 0), t.primary(), t.secondary(), 1.6f, 10, w * 0.4);
        c.sound(g, t.impact(), 0.8f, 0.7f + step * 0.04f);

        Location mid = g.clone().add(0, 1, 0);
        for (LivingEntity e : c.enemies(mid, w + 0.4)) {
            if (!hit.add(e.getUniqueId())) continue;
            if (c.hit(e, s.damage())) {
                Vector v = e.getVelocity();
                e.setVelocity(new Vector(v.getX(), Math.max(0.7, v.getY()), v.getZ()));
            }
        }
    }

    // =====================================================================================
    //                                AURA (orbiting orbs)
    // =====================================================================================

    private boolean aura(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = s.radius();
        int dur = Math.max(1, s.duration());
        int n = c.ultimate() ? 6 : 4;
        // range 0 = the blades circle you and follow you; otherwise they circle the spot you look at
        Location anchor = s.range() > 0 ? centre(c, p.getLocation()) : null;
        Location start = anchor != null ? anchor.clone() : p.getLocation();

        List<ItemDisplay> orbs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ItemDisplay o = d().orb(start.clone().add(0, 1, 0), c.power(), 0.5f, dur + 10);
            o.setTeleportDuration(2);
            orbs.add(o);
        }
        c.sound(start, t.cast(), 1.4f, 0.9f);
        c.sound(start, Sound.ITEM_TRIDENT_RIPTIDE_1, 1f, 1.2f);
        Fx.expandingRing(plugin, start.clone().add(0, 0.1, 0), r, 8, t.primary(), t.secondary());
        d().shockwave(start.clone().add(0, 1, 0), t, 0.4, r, 18, 8, 0.26f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > dur || !p.isOnline() || p.isDead()) {
                    cancel();
                    end();
                    return;
                }
                Location base = anchor != null ? anchor.clone() : p.getLocation();
                double spin = tick * 0.22;
                for (int i = 0; i < n; i++) {
                    double a = spin + i * TAU / n;
                    double rr = r * 0.65;
                    Location bl = base.clone().add(Math.cos(a) * rr, 1.0 + Math.sin(tick * 0.12 + i) * 0.35, Math.sin(a) * rr);
                    ItemDisplay o = orbs.get(i);
                    if (tick % 2 == 0 && o.isValid()) {
                        o.teleport(bl);
                        d().spin(o, new Quaternionf().rotateY(tick * 0.4f), 0.5f, 2);
                        d().sprite(bl, i % 2 == 0 ? t.primary() : t.accent(), 200, 0.3f, 6);
                    }
                }
                if (tick % 4 == 0) Fx.ring(base.clone().add(0, 0.15, 0), Fx.up(), r, (int) (r * 8), -spin, t.secondary(), 0.9f);
                if (tick % 10 == 0) {
                    d().floor(base.clone().add(0, 0.05, 0), t.primary(), 80, (float) (r * 1.6), 12);
                    d().shockwave(base.clone().add(0, 1, 0), t, 0.5, r, c.n(10), 8, 0.2f);
                }
                if (tick % 10 == 0) {
                    for (LivingEntity e : c.enemies(base.clone().add(0, 1, 0), r)) {
                        if (c.hit(e, s.damage(), tick == 10 || tick % 30 == 0)) {
                            e.setVelocity(outward(base, e).multiply(0.45).setY(0.2));
                        }
                    }
                    c.sound(base, t.impact(), 0.6f, 1.4f);
                }
            }

            void end() {
                for (ItemDisplay o : orbs) d().animate(o, Displays.orbTf(new Quaternionf(), 0.01f), 4, 1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> orbs.forEach(x -> d().remove(x)), 6L);
                if (anchor != null) d().shockwave(anchor.clone().add(0, 1, 0), t, 0.5, r, 16, 7, 0.22f);
                else if (p.isOnline()) d().shockwave(p.getLocation().add(0, 1, 0), t, 0.5, r, 16, 7, 0.22f);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                                   MARK (delayed detonation)
    // =====================================================================================

    private boolean mark(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        // Void, the strongest power, brands up to eight enemies; everyone else five
        List<LivingEntity> targets = coneTargets(p, s.range(), 0.86, c.power() == Power.EREBUS ? 8 : 5);
        if (targets.isEmpty()) return c.miss("no enemies in front of you");
        int delay = Math.max(1, s.duration());
        Location eye = p.getEyeLocation();
        c.sound(eye, t.cast(), 1.2f, 1.3f);

        for (LivingEntity target : targets) {
            TextDisplay glyph = d().text(target.getEyeLocation().add(0, 0.9, 0),
                    Component.text(t.rune(rnd().nextInt(16)), t.text()).decoration(TextDecoration.BOLD, true),
                    2.6f, Display.Billboard.CENTER, delay + 4);
            glyph.setTeleportDuration(1);
            Fx.bolt(eye, Combat.center(target), t.secondary(), 0.7f, 0.25);
            d().spark(eye.clone().add(eye.getDirection()), Combat.center(target), t.accent(), 230, 0.25f, 5);

            new BukkitRunnable() {
                int tick = 0;

                @Override
                public void run() {
                    tick++;
                    if (!target.isValid() || target.isDead()) {
                        cancel();
                        d().remove(glyph);
                        return;
                    }
                    Location ctr = Combat.center(target);
                    if (glyph.isValid()) glyph.teleport(target.getEyeLocation().add(0, 0.9, 0));
                    double prog = tick / (double) delay;
                    Fx.ring(ctr, Fx.up(), 1.6 * (1 - prog) + 0.3, 14, tick * 0.4, t.primary(), 1.1f);
                    Fx.ring(ctr, new Vector(1, 0.3, 0), 1.2 * (1 - prog) + 0.3, 10, -tick * 0.4, t.accent(), 0.8f);
                    if (tick % 8 == 0) c.sound(ctr, t.cast(), 0.5f, (float) (0.8 + prog));
                    if (tick >= delay) {
                        cancel();
                        d().remove(glyph);
                        d().strike(target.getLocation(), t.primary(), t.accent(), 0.5f, 12, 8);
                        d().floor(target.getLocation().add(0, 0.04, 0), t.secondary(), 120, 2.5f, 12);
                        if (c.power() == Power.EREBUS) {
                            // Void: a black hole opens around them and a bolt of nothing tears them out of the world
                            d().voidHole(ctr, t, 2.4f, 16);
                            d().strike(target.getLocation(), Displays.VOID_BLACK, t.primary(), 1.0f, 26, 10);
                            d().pillar(target.getLocation(), t.primary(), 140, 1.8f, 26f, 2, 14);
                        }
                        impact(c, ctr, 1.6);
                        c.hit(target, s.damage());
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }
        return true;
    }

    // =====================================================================================
    //                                    CATACLYSM
    // =====================================================================================

    private boolean cataclysm(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = s.radius();
        int dur = Math.max(1, s.duration());
        int charge = 30;
        Location center = centre(c, ground(p.getLocation(), 6));
        center.setYaw(0f);
        center.setPitch(0f);

        p.setVelocity(new Vector(0, 1.0, 0));
        floatDown(p, charge + dur + 40);
        c.sound(center, t.cast(), 2f, 0.5f);
        c.sound(center, Sound.BLOCK_BEACON_ACTIVATE, 2f, 0.6f);
        d().runeCircle(center.clone().add(0, 0.5, 0), t, r * 0.92, 12, charge + dur + 10, 2.2f, 0);
        d().floor(center.clone().add(0, 0.05, 0), t.primary(), 55, (float) (r * 2.1), charge + dur + 8);
        d().floor(center.clone().add(0, 0.07, 0), t.secondary(), 90, (float) (r * 0.9), charge + dur + 8);
        d().pillar(center, t.accent(), 200, 0.35f, 6f, 10, charge);

        new BukkitRunnable() {
            int tick = 0;
            int strikes = 0;
            @Override
            public void run() {
                tick++;
                if (tick % 3 == 0) {
                    Location gc = center.clone().add(0, 0.12, 0);
                    Fx.ring(gc, Fx.up(), r, (int) (r * 9), tick * 0.02, t.primary(), 1.4f);
                    Fx.ring(gc, Fx.up(), r * 0.72, (int) (r * 7), -tick * 0.03, t.secondary(), 1.1f);
                    Fx.star(gc, Fx.up(), r * 0.72, 7, tick * 0.02, t.accent(), 1.0f);
                    Fx.ring(gc, Fx.up(), r * 0.3, 20, tick * 0.05, t.primary(), 1.0f);
                }
                if (tick <= charge) {
                    if (tick % 5 == 0) c.sound(center, t.cast(), 1.2f, 0.5f + tick / (float) charge);
                    if (tick % 3 == 0) {
                        double a = rnd().nextDouble(TAU);
                        Location edge = center.clone().add(Math.cos(a) * r, 0.3, Math.sin(a) * r);
                        d().spark(edge, center.clone().add(0, 3, 0), t.accent(), 230, 0.3f, 8);
                    }
                    return;
                }
                int t2 = tick - charge;
                if (t2 <= dur) {
                    if (t2 % 4 == 0) strike();
                    return;
                }
                if (t2 >= dur + 6) {
                    cancel();
                    finale();
                }
            }

            void strike() {
                strikes++;
                ThreadLocalRandom rand = rnd();
                Location target;
                List<LivingEntity> inside = c.enemies(center.clone().add(0, 1, 0), r);
                if (strikes % 2 == 0 && !inside.isEmpty()) {
                    target = inside.get(rand.nextInt(inside.size())).getLocation();
                } else {
                    double a = rand.nextDouble(TAU), rr = r * Math.sqrt(rand.nextDouble());
                    target = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                }
                Location g = ground(target.clone().add(0, 3, 0), 8);
                d().strike(g, t.primary(), t.accent(), 0.7f, 18, 7);
                Fx.bolt(g.clone().add(0, 14, 0), g, t.accent(), 1.2f, 0.7);
                Location hitAt = g.clone().add(0, 0.6, 0);
                impact(c, hitAt, 1.0);
                for (LivingEntity e : c.enemies(hitAt, 2.8)) c.hit(e, s.damage());
            }

            void finale() {
                Location mid = center.clone().add(0, 1, 0);
                d().shockwave(mid, t, 0.8, r * 1.1, 40, 11, 0.42f);
                d().shockwave(center.clone().add(0, 0.3, 0), t, 0.5, r * 0.9, 24, 13, 0.3f);
                d().burst(mid, t, 30, r * 0.6, 14);
                d().pillar(center, t.primary(), 120, (float) (r * 0.6), 30f, 3, 18);
                d().pillar(center, t.accent(), 245, 1.2f, 32f, 2, 16);
                d().flash(mid, Color.WHITE, (float) (r * 1.3), 10);
                Fx.expandingRing(plugin, center, r * 1.1, 10, t.accent(), t.primary());
                Fx.sphere(mid, 2.5, 120, t.primary(), 1.8f);
                impact(c, mid, 3.0);
                c.sound(center, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.6f);
                for (LivingEntity e : c.enemies(mid, r)) {
                    if (c.hit(e, s.finaleDamage())) e.setVelocity(outward(center, e).multiply(1.3).setY(0.6));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                                       WAVE
    // =====================================================================================

    private boolean wave(Cast c) {
        int waves = Math.max(1, c.spec().duration());
        for (int w = 0; w < waves; w++) {
            int delay = w * 8;
            if (delay == 0) launchWave(c);
            else Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (c.player().isOnline() && !c.player().isDead()) launchWave(c);
            }, delay);
        }
        return true;
    }

    private void launchWave(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double w = s.radius();
        Location pos = p.getLocation().add(0, 0.9, 0);
        final Vector dir = flatDir(p.getLocation());
        final Vector right = dir.getCrossProduct(Fx.up()).normalize();
        double speed = 1.1;
        int steps = (int) (s.range() / speed);
        Set<UUID> hit = new HashSet<>();
        c.sound(pos, t.cast(), 1.3f, 1.1f);
        c.sound(pos, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.6f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > steps) {
                    cancel();
                    return;
                }
                pos.add(dir.clone().multiply(speed));
                if (!pos.getBlock().isPassable()) {
                    if (pos.clone().add(0, 1, 0).getBlock().isPassable()) pos.add(0, 1, 0);
                    else {
                        cancel();
                        impact(c, pos.clone().subtract(dir), 1.0);
                        return;
                    }
                }
                int n = Math.max(4, (int) (w * 5));
                for (int k = -n; k <= n; k++) {
                    double o = k / (double) n;
                    Location pt = pos.clone().add(right.clone().multiply(o * w)).add(dir.clone().multiply(-(o * o) * w * 0.5));
                    Fx.dust(pt, (k & 1) == 0 ? t.primary() : t.secondary(), 1.3f);
                    if (k % 2 == 0) Fx.dust(pt.clone().add(0, 0.7 - Math.abs(o) * 0.5, 0), t.accent(), 0.9f);
                }
                if (tick % 2 == 1) {
                    // the crescent's edge is made of light
                    int m = Math.max(3, (int) (w * 1.6));
                    for (int k = -m; k <= m; k++) {
                        double o = k / (double) m;
                        Location sl = pos.clone().add(right.clone().multiply(o * w)).add(dir.clone().multiply(-(o * o) * w * 0.5));
                        float size = (float) (0.5 - Math.abs(o) * 0.25);
                        d().sprite(sl, k == 0 ? t.accent() : (k % 2 == 0 ? t.primary() : t.secondary()), 225, size, 7);
                        d().sprite(sl.clone().add(0, 0.6 - Math.abs(o) * 0.4, 0), t.secondary(), 180, size * 0.6f, 6);
                    }
                }
                for (LivingEntity e : c.enemies(pos, w + 1.0)) {
                    if (Math.abs(e.getLocation().getY() - pos.getY()) > 2.5) continue;
                    if (!hit.add(e.getUniqueId())) continue;
                    if (c.hit(e, s.damage())) {
                        Vector v = e.getVelocity().add(dir.clone().multiply(0.8));
                        v.setY(Math.max(0.35, v.getY()));
                        e.setVelocity(v);
                    }
                }
                if (tick % 3 == 0) {
                    c.sound(pos, t.impact(), 0.4f, 1.6f);
                    d().floor(ground(pos.clone(), 3).add(0, 0.04, 0), t.secondary(), 90, (float) (w * 1.3), 10);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // =====================================================================================
    //                                  REWIND (Chrono)
    // =====================================================================================

    private boolean rewind(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        // exactly the duration in config.yml (the timeline is kept at least that long, see PowerManager.recordHistory)
        long ms = Math.max(50L, s.duration() * 50L);
        List<PowerManager.Snapshot> path = plugin.powers().history(p, ms);
        if (path.isEmpty()) return c.fail("No timeline to rewind yet!");
        PowerManager.Snapshot snap = path.get(0);
        if (snap.loc().getWorld() == null || !snap.loc().getWorld().equals(p.getWorld())) {
            return c.fail("Your timeline is in another world!");
        }

        Location from = p.getLocation();
        Location fm = from.clone().add(0, 1, 0);
        impact(c, fm, 1.4);
        d().runeCircle(from.clone().add(0, 0.2, 0), t, 1.8, 12, 25, 1.4f, 0);
        d().floor(from.clone().add(0, 0.04, 0), t.primary(), 90, 3.5f, 20);
        for (LivingEntity e : c.enemies(fm, s.radius())) c.hit(e, s.damage());

        // glowing ghosts along the path you travel back through, and light flowing backwards
        for (int i = 0; i < path.size(); i += 2) d().ghost(path.get(i).loc(), t.primary(), 12 + i);
        Location prev = fm;
        for (int i = path.size() - 1; i >= 0; i--) {
            Location l = path.get(i).loc().clone().add(0, 1, 0);
            Fx.line(prev, l, 0.5, t.secondary(), 0.8f);
            if (i % 2 == 0) d().spark(prev, l, t.accent(), 220, 0.2f, 6);
            prev = l;
        }

        Location dest = snap.loc().clone();
        dest.setYaw(from.getYaw());
        dest.setPitch(from.getPitch());
        p.teleport(dest);
        p.setFallDistance(0);
        p.setFireTicks(0);
        if (snap.health() > p.getHealth()) {
            p.setHealth(Math.min(Combat.maxHealth(p), snap.health()));
        }

        Location dm = dest.clone().add(0, 1, 0);
        Fx.sphere(dm, 1.2, 50, t.primary(), 1.3f);
        d().shockwave(dm, t, 0.3, 2.5, 14, 6, 0.22f);
        d().flash(dm, t.accent(), 2.2f, 6);
        d().pillar(dest, t.primary(), 160, 0.9f, 4f, 2, 12);
        c.sound(dest, t.cast(), 1.4f, 0.6f);
        c.sound(dest, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 0.5f);
        return true;
    }

    // =====================================================================================
    //                          BOOMERANG (flies out and comes back)
    // =====================================================================================

    private boolean boomerang(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Location pos = eye.clone().add(dir.clone().multiply(1.0)).add(0, -0.3, 0);
        pos.setYaw(0f);
        pos.setPitch(0f);
        double range = Math.max(4, s.range());
        double hitR = Math.max(1.0, s.radius());
        double speed = 1.1;
        boolean vb = c.power().topTier();
        float size = (float) (0.45 + hitR * 0.1);

        // the blade: the power's own orb spinning flat inside a ring of light
        ItemDisplay blade = d().orb(pos, c.power(), size, 0);
        TextDisplay rim = d().roundRing(pos, t.accent(), (float) (hitR * 6), 235, 0);
        TextDisplay glow = d().roundOrb(pos, t.primary(), (float) (hitR * 3), 110, 0);
        List<Display> parts = List.of(blade, rim, glow);
        for (Display part : parts) part.setTeleportDuration(1);
        c.sound(eye, t.cast(), 1.2f, 1.4f);
        c.sound(eye, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1.3f);
        Set<UUID> hitOut = new HashSet<>();
        Set<UUID> hitBack = new HashSet<>();

        new BukkitRunnable() {
            int tick = 0;
            int turnedAt = -1;
            double travelled = 0;

            @Override
            public void run() {
                tick++;
                Location prev = pos.clone();
                if (turnedAt < 0) {
                    Location next = pos.clone().add(dir.clone().multiply(speed));
                    if (travelled >= range || !next.getBlock().isPassable()) {
                        turn();
                    } else {
                        pos.add(dir.clone().multiply(speed));
                        travelled += speed;
                    }
                }
                if (turnedAt >= 0) {
                    // on the way back it homes in on you, faster and faster
                    if (!p.isOnline() || p.isDead() || !p.getWorld().equals(pos.getWorld()) || tick - turnedAt > 80) {
                        cancel();
                        finish(false);
                        return;
                    }
                    Vector home = p.getLocation().add(0, 1.1, 0).toVector().subtract(pos.toVector());
                    double dist = home.length();
                    if (dist < 1.4) {
                        cancel();
                        finish(true);
                        return;
                    }
                    double step = Math.min(dist, speed * (1.0 + Math.min(0.8, (tick - turnedAt) * 0.05)));
                    pos.add(home.multiply(step / dist));
                }
                for (Display part : parts) {
                    if (part.isValid()) part.teleport(pos);
                }
                d().spin(blade, new Quaternionf().rotateY(tick * 0.9f), size, 1);

                // a trail of light, three blades of light whirling around it and sparks thrown off the edge
                double spin = tick * 0.9;
                d().sprite(prev, tick % 2 == 0 ? t.primary() : t.secondary(), 210, size * 0.9f, 7);
                for (int k = 0; k < 3; k++) {
                    double a = spin + k * TAU / 3;
                    Location tip = pos.clone().add(Math.cos(a) * hitR * 0.6, 0, Math.sin(a) * hitR * 0.6);
                    d().sprite(tip, k == 0 ? t.accent() : t.primary(), 230, 0.22f, 4);
                }
                Fx.ring(pos, Fx.up(), hitR * 0.6, 10, spin, t.secondary(), 0.8f);
                if (tick % 3 == 0) {
                    double a = rnd().nextDouble(TAU);
                    d().spark(pos, pos.clone().add(Math.cos(a) * 1.5, rnd().nextDouble(-0.3, 0.6), Math.sin(a) * 1.5),
                            t.accent(), 230, 0.16f, 6);
                }
                if (vb && tick % 4 == 0) {
                    // Voidborn blades drag lightning out of the sky behind them
                    Fx.bolt(pos.clone().add(rnd().nextDouble(-2, 2), 9, rnd().nextDouble(-2, 2)), pos, t.accent(), 0.9f, 0.5);
                }
                if (tick % 4 == 0) c.sound(pos, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.5f, turnedAt >= 0 ? 1.8f : 1.5f);

                // everything it passes through is hit once on the way out and once on the way back
                Vector travel = pos.toVector().subtract(prev.toVector());
                if (travel.lengthSquared() > 1e-4) travel.normalize();
                Set<UUID> hit = turnedAt >= 0 ? hitBack : hitOut;
                for (LivingEntity e : c.enemies(pos, hitR)) {
                    if (!hit.add(e.getUniqueId())) continue;
                    if (!c.hit(e, s.damage())) continue;
                    d().burst(Combat.center(e), t, 6, 1.1, 7);
                    Vector v = e.getVelocity().add(travel.clone().multiply(0.45));
                    v.setY(Math.max(v.getY(), 0.25));
                    e.setVelocity(v);
                }
            }

            void turn() {
                turnedAt = tick;
                d().flash(pos, t.accent(), 1.6f, 5);
                d().burst(pos, t, c.n(8), 1.4, 7);
                c.sound(pos, Sound.ITEM_TRIDENT_RETURN, 1f, 1.3f);
            }

            void finish(boolean caught) {
                for (Display part : parts) d().remove(part);
                if (!caught) {
                    d().burst(pos, t, 8, 1.2, 8);
                    return;
                }
                Location hand = p.getLocation().add(0, 1.1, 0);
                d().flash(hand, t.accent(), 1.4f, 5);
                Fx.ring(hand, Fx.up(), 0.9, 14, 0, t.primary(), 1.0f);
                c.sound(hand, Sound.ITEM_TRIDENT_RETURN, 1f, 1.7f);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                         TRAP (hides, then springs on an enemy)
    // =====================================================================================

    private boolean trap(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(1.5, s.radius());
        int life = Math.max(1, s.duration());
        int arm = 12;
        Location at = ground(targetPoint(p, s.range()), 12);
        at.setYaw(0f);
        at.setPitch(0f);
        Location mid = at.clone().add(0, 0.6, 0);
        Location hand = p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(0.8)).subtract(0, 0.4, 0);

        // a seed of light flies from your hand to the spot and sinks into the ground
        d().spark(hand, mid, t.accent(), 240, 0.4f, 6);
        Fx.line(hand, mid, 0.6, t.secondary(), 0.8f);
        c.sound(p.getEyeLocation(), t.cast(), 1.1f, 1.2f);
        c.sound(at, Sound.BLOCK_TRIPWIRE_ATTACH, 1.2f, 0.7f);
        d().floor(at.clone().add(0, 0.04, 0), t.secondary(), 120, (float) (r * 1.4), arm + 8);
        d().runeCircle(at.clone().add(0, 0.25, 0), t, r * 0.7, 6, arm + 4, 1.0f, 0);
        Fx.expandingRing(plugin, at.clone().add(0, 0.08, 0), r, arm, t.primary(), t.secondary());
        TextDisplay rune = d().text(at.clone().add(0, 0.3, 0),
                Component.text(t.rune(rnd().nextInt(16)), t.text()).decoration(TextDecoration.BOLD, true),
                1.5f, Display.Billboard.CENTER, arm + life + 4);
        rune.setTeleportDuration(4);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick <= arm) {
                    // arming: rings of light spiral down into the trap
                    if (tick % 2 == 0) {
                        double k = 1 - tick / (double) arm;
                        Fx.ring(at.clone().add(0, 0.1 + 0.6 * k, 0), Fx.up(), r * k + 0.3, 14, tick * 0.4, t.accent(), 0.9f);
                    }
                    if (tick == arm) {
                        d().flash(mid, t.accent(), 1.4f, 5);
                        c.sound(at, Sound.BLOCK_TRIPWIRE_CLICK_ON, 1.2f, 0.8f);
                    }
                    return;
                }
                int t2 = tick - arm;
                // armed: only a faint ring breathes, so it is hard to spot
                if (t2 % 10 == 0) {
                    Fx.ring(at.clone().add(0, 0.06, 0), Fx.up(), r * 0.8, Math.max(8, (int) (r * 5)), t2 * 0.05, t.primary(), 0.6f);
                }
                if (t2 % 4 == 0 && rune.isValid()) rune.teleport(at.clone().add(0, 0.3 + Math.sin(t2 * 0.12) * 0.08, 0));
                boolean sprung = !c.enemies(mid, r * 0.8).isEmpty();
                if (sprung || t2 >= life) {
                    cancel();
                    spring();
                }
            }

            void spring() {
                d().remove(rune);
                // the jaws snap shut: spikes of light burst up in a ring and everyone close is dragged into the middle
                int spikes = c.n(8);
                for (int i = 0; i < spikes; i++) {
                    double a = i * TAU / spikes;
                    Location sp = ground(at.clone().add(Math.cos(a) * r * 0.85, 1.5, Math.sin(a) * r * 0.85), 4);
                    d().pillar(sp, i % 2 == 0 ? t.primary() : t.accent(), 220, 0.3f, (float) (2.2 + rnd().nextDouble()), 2, 10);
                    d().spark(sp.clone().add(0, 0.3, 0), mid.clone().add(0, 0.5, 0), t.accent(), 230, 0.22f, 5);
                }
                d().pillar(at, t.accent(), 235, 0.7f, 5f, 2, 12);
                d().shockwave(mid, t, r * 1.2, 0.2, c.n(18), 6, 0.28f);
                impact(c, mid, 1.6);
                Fx.sphere(mid, r * 0.6, 50, t.secondary(), 1.3f);
                c.sound(at, Sound.BLOCK_TRIPWIRE_CLICK_OFF, 1.4f, 0.6f);
                c.sound(at, t.impact(), 1.4f, 0.7f);
                for (LivingEntity e : c.enemies(mid, r)) {
                    if (!c.hit(e, s.damage(), s.status() != Status.PULL)) continue;
                    Vector in = at.toVector().subtract(e.getLocation().toVector());
                    in.setY(0);
                    double dist = in.length();
                    if (dist > 0.6) e.setVelocity(in.multiply(Math.min(1.1, 0.3 * dist) / dist).setY(0.3));
                    else e.setVelocity(new Vector(0, 0.45, 0));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                           WALL (a barrier of light in front of you)
    // =====================================================================================

    private boolean wall(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double half = Math.max(1.5, s.radius());
        int dur = Math.max(1, s.duration());
        float h = c.ultimate() ? 6f : 4f;
        Vector fwd = flatDir(p.getLocation());
        Vector side = new Vector(-fwd.getZ(), 0, fwd.getX());
        Location center = ground(p.getLocation().add(fwd.clone().multiply(Math.max(1.5, s.range()))).add(0, 1.5, 0), 6);
        center.setYaw(0f);
        center.setPitch(0f);
        Location wallMid = center.clone().add(0, h / 2, 0);

        // posts of light side by side, each standing on the ground below it, rising from the middle outward
        List<TextDisplay> posts = new ArrayList<>();
        List<Location> tops = new ArrayList<>();
        int n = Math.max(4, (int) Math.round(half * 2 / 0.5));
        double gap = half * 2 / n;
        for (int i = 0; i <= n; i++) {
            double off = -half + i * gap;
            Location base = ground(center.clone().add(side.clone().multiply(off)).add(0, 1.5, 0), 5);
            float hh = (float) (h * (0.82 + 0.18 * Math.cos(off / half * 1.3)));
            int delay = 1 + (int) (Math.abs(off) * 2);
            TextDisplay post = d().quad(base, i % 2 == 0 ? t.primary() : t.secondary(), i % 2 == 0 ? 165 : 135,
                    Displays.barTf(0.4f, 0.02f), Display.Billboard.VERTICAL, dur + 16);
            d().animate(post, Displays.barTf(0.4f, hh), 6, delay);
            posts.add(post);
            tops.add(base.clone().add(0, hh, 0));
            if (i < n && i % 2 == 0) {
                // bright seams of light in the gaps
                Location seamAt = ground(center.clone().add(side.clone().multiply(off + gap / 2)).add(0, 1.5, 0), 5);
                TextDisplay seam = d().quad(seamAt, t.accent(), 235, Displays.barTf(0.07f, 0.02f), Display.Billboard.VERTICAL, dur + 16);
                d().animate(seam, Displays.barTf(0.07f, hh * 1.04f), 6, delay);
                posts.add(seam);
            }
        }
        for (int i = 0; i <= 4; i++) {
            Location g = ground(center.clone().add(side.clone().multiply(-half + i * half / 2)).add(0, 1.5, 0), 5);
            d().floor(g.clone().add(0, 0.04, 0), t.secondary(), 100, 1.8f, dur + 10);
        }
        Location low = center.clone().add(0, 0.3, 0);
        d().spark(low, low.clone().add(side.clone().multiply(-half)), t.accent(), 240, 0.35f, 6);
        d().spark(low, low.clone().add(side.clone().multiply(half)), t.accent(), 240, 0.35f, 6);
        d().shockwave(low, t, 0.4, half, c.n(16), 7, 0.24f);
        c.sound(center, t.cast(), 1.4f, 0.7f);
        c.sound(center, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.4f);

        Map<UUID, Integer> lastHit = new HashMap<>();
        Set<UUID> bounced = new HashSet<>();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > dur) {
                    cancel();
                    crumble();
                    return;
                }
                if (tick % 4 == 0) {
                    // the top edge glows and sparks run up the wall
                    for (int i = 0; i + 1 < tops.size(); i++) Fx.line(tops.get(i), tops.get(i + 1), 0.4, t.accent(), 0.8f);
                    Location top = tops.get(rnd().nextInt(tops.size()));
                    d().spark(top.clone().subtract(0, h * 0.9, 0), top, tick % 8 == 0 ? t.accent() : t.primary(), 230, 0.2f, 8);
                }

                // enemies who touch the wall are hurt and thrown back off it
                for (LivingEntity e : c.enemies(wallMid, half + h)) {
                    Vector rel = e.getLocation().toVector().subtract(center.toVector());
                    double along = rel.dot(side);
                    double depth = rel.dot(fwd);
                    double up = rel.getY();
                    if (Math.abs(along) > half + 0.3 || Math.abs(depth) > 0.9 + e.getWidth() / 2 || up < -2 || up > h + 0.5) continue;
                    Vector push = fwd.clone().multiply(depth >= 0 ? 0.95 : -0.95);
                    push.setY(0.35);
                    e.setVelocity(push);
                    Integer last = lastHit.get(e.getUniqueId());
                    if (last != null && tick - last < 10) continue;
                    lastHit.put(e.getUniqueId(), tick);
                    Location ctr = Combat.center(e);
                    if (c.hit(e, s.damage())) {
                        d().flash(ctr, t.accent(), 1.6f, 5);
                        d().burst(ctr, t, 8, 1.2, 7);
                        c.sound(ctr, t.impact(), 1f, 1.2f);
                    }
                }

                // arrows and other projectiles bounce off it (yours fly through)
                if (center.getWorld() == null) return;
                for (Entity en : center.getWorld().getNearbyEntities(wallMid, half + 1.5, h / 2 + 1.5, half + 1.5)) {
                    if (!(en instanceof Projectile proj) || bounced.contains(en.getUniqueId())) continue;
                    if (proj.getShooter() instanceof Player shooter && shooter.equals(p)) continue;
                    Vector rel = en.getLocation().toVector().subtract(center.toVector());
                    if (Math.abs(rel.dot(side)) > half + 0.3 || Math.abs(rel.dot(fwd)) > 1.2 || rel.getY() < -0.5 || rel.getY() > h + 0.5) continue;
                    Vector v = proj.getVelocity();
                    if (v.lengthSquared() < 0.04) continue;
                    bounced.add(en.getUniqueId());
                    double into = v.dot(fwd);
                    proj.setVelocity(v.subtract(fwd.clone().multiply(2 * into)).multiply(0.8));
                    d().flash(en.getLocation(), t.accent(), 1.2f, 4);
                    c.sound(en.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1.2f);
                }
            }

            void crumble() {
                for (TextDisplay post : posts) d().animate(post, Displays.barTf(0.005f, h), 5, 1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> posts.forEach(x -> d().remove(x)), 7L);
                for (int i = 0; i < tops.size(); i += 3) d().burst(tops.get(i).clone().subtract(0, h / 2, 0), t, 3, 1.0, 7);
                c.sound(center, Sound.BLOCK_BEACON_DEACTIVATE, 1.2f, 1.2f);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                        TETHER (a link that drains and won't let go)
    // =====================================================================================

    private boolean tether(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        LivingEntity target = aimed(p, s.range(), 1.2);
        if (target == null) return c.miss("no target in sight");
        int dur = Math.max(1, s.duration());
        double leash = Math.max(4, s.range());
        boolean vb = c.power().topTier();

        TextDisplay glyph = d().text(target.getEyeLocation().add(0, 0.9, 0),
                Component.text(t.rune(rnd().nextInt(16)), t.text()).decoration(TextDecoration.BOLD, true),
                2.2f, Display.Billboard.CENTER, dur + 4);
        glyph.setTeleportDuration(1);
        Location eye = p.getEyeLocation();
        d().spark(eye.clone().add(eye.getDirection()), Combat.center(target), t.accent(), 240, 0.35f, 4);
        d().flash(Combat.center(target), t.accent(), 1.8f, 6);
        c.sound(eye, t.cast(), 1.2f, 1.0f);
        c.sound(target.getLocation(), Sound.ENTITY_FISHING_BOBBER_THROW, 1.4f, 0.6f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                boolean broken = !target.isValid() || target.isDead() || !p.isOnline() || p.isDead()
                        || !target.getWorld().equals(p.getWorld());
                if (broken || tick > dur) {
                    cancel();
                    d().remove(glyph);
                    if (!broken) snap();
                    return;
                }
                Location from = p.getLocation().add(0, 1.1, 0);
                Location to = Combat.center(target);
                Vector span = to.toVector().subtract(from.toVector());
                double len = span.length();
                // the leash: run too far and it drags you back
                if (len > leash) {
                    Vector back = span.clone().multiply(-1.0 / len).multiply(Math.min(1.1, 0.3 + (len - leash) * 0.25));
                    back.setY(Math.max(0.12, back.getY()));
                    target.setVelocity(back);
                }
                if (glyph.isValid()) glyph.teleport(target.getEyeLocation().add(0, 0.9, 0));
                if (len > 0.4) {
                    if (tick % 2 == 0) {
                        d().beam(from, span, len, t.primary(), 110, 0.22f, 3);
                        d().beam(from, span, len, t.accent(), 240, 0.07f, 3);
                    }
                    if (tick % 4 == 0) Fx.bolt(from, to, t.secondary(), 0.7f, 0.22);
                    // what it drains flows back along the link
                    if (tick % 3 == 0) d().spark(to, from, tick % 6 == 0 ? t.accent() : t.primary(), 230, 0.22f, 7);
                }
                Fx.ring(to, Fx.up(), 0.9, 12, tick * 0.35, t.primary(), 0.9f);
                if (tick % 2 == 0) Fx.ring(from.clone().subtract(0, 0.3, 0), Fx.up(), 0.7, 10, -tick * 0.35, t.accent(), 0.7f);
                if (vb && tick % 5 == 0) Fx.bolt(to.clone().add(0, 7, 0), to, t.accent(), 0.9f, 0.4);
                if (tick % 10 == 0) {
                    boolean status = s.status() == Status.LIFESTEAL || tick == 10 || tick % 30 == 0;
                    if (c.hit(target, s.damage(), status)) {
                        d().flash(to, t.accent(), 1.3f, 4);
                        d().burst(to, t, 5, 0.9, 6);
                    }
                    c.sound(to, t.impact(), 0.7f, 1.3f);
                }
            }

            /** When the time is up the link snaps and lashes everyone around the target. */
            void snap() {
                Location at = Combat.center(target);
                double r = Math.max(1.0, s.radius());
                impact(c, at, 1.3);
                d().shockwave(at, t, 0.3, r, c.n(14), 7, 0.24f);
                c.sound(at, Sound.ENTITY_ITEM_BREAK, 1.4f, 0.8f);
                for (LivingEntity e : c.enemies(at, r)) {
                    if (c.hit(e, s.finaleDamage(), false)) e.setVelocity(outward(at, e).multiply(0.5).setY(0.3));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                       TOTEM (a summoned object that zaps enemies)
    // =====================================================================================

    private boolean totem(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(3, s.radius());
        int dur = Math.max(1, s.duration());
        boolean vb = c.power().topTier();
        boolean big = c.ultimate() || vb;
        int perZap = c.ultimate() ? 3 : (vb ? 2 : 1);
        Location g = ground(targetPoint(p, s.range()), 12);
        g.setYaw(0f);
        g.setPitch(0f);
        double height = big ? 3.4 : 2.6;
        Location core = g.clone().add(0, height, 0);
        float coreS = big ? 1.5f : 1.0f;
        Quaternionf diamond = new Quaternionf().rotationZ(DIAMOND);

        // the totem: the power's own orb hovering on a stem of light, inside a halo
        ItemDisplay orb = d().orb(core, c.power(), 0.05f, 0);
        d().animate(orb, Displays.orbTf(new Quaternionf(), coreS), 8, 1);
        TextDisplay halo = d().roundRing(core, t.accent(), 0.2f, 230, 0);
        d().animate(halo, Displays.roundTf(coreS * 9f), 8, 1);
        TextDisplay aura = d().quad(core, t.primary(), 70, Displays.quadTf(diamond, 0.05f, 0.05f, new Vector3f()), Display.Billboard.CENTER, 0);
        d().animate(aura, Displays.quadTf(diamond, coreS * 2.4f, coreS * 2.4f, new Vector3f()), 8, 1);
        d().pillar(g, t.primary(), 140, 0.45f, (float) height, 6, dur + 8);
        d().pillar(g, t.accent(), 235, 0.12f, (float) height, 6, dur + 8);
        d().runeCircle(g.clone().add(0, 0.35, 0), t, 1.6, 6, dur + 8, 1.2f, 0);
        d().floor(g.clone().add(0, 0.05, 0), t.secondary(), 80, 3.2f, dur + 8);
        Fx.expandingRing(plugin, g.clone().add(0, 0.1, 0), r, 10, t.primary(), t.secondary());
        impact(c, core, 1.0);
        c.sound(g, t.cast(), 1.4f, 0.7f);
        c.sound(g, Sound.BLOCK_BEACON_ACTIVATE, 1.2f, 1.1f);

        // motes of light orbiting the orb
        List<TextDisplay> motes = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            TextDisplay m = d().quad(core, i % 2 == 0 ? t.accent() : t.secondary(), 230,
                    Displays.quadTf(diamond, 0.2f, 0.2f, new Vector3f()), Display.Billboard.CENTER, 0);
            m.setTeleportDuration(2);
            motes.add(m);
        }

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > dur || !orb.isValid()) {
                    cancel();
                    fade();
                    return;
                }
                if (tick > 8 && tick % 3 == 0) d().spin(orb, new Quaternionf().rotateXYZ(tick * 0.1f, tick * 0.25f, 0f), coreS, 3);
                if (tick % 2 == 0) {
                    for (int i = 0; i < motes.size(); i++) {
                        double a = tick * 0.25 + i * TAU / motes.size();
                        Location ml = core.clone().add(Math.cos(a) * coreS * 1.3, Math.sin(tick * 0.2 + i) * 0.4, Math.sin(a) * coreS * 1.3);
                        if (motes.get(i).isValid()) motes.get(i).teleport(ml);
                    }
                }
                if (tick % 5 == 0) {
                    // its reach: a slowly turning ring on the ground, and light spiralling up the stem
                    Fx.ring(g.clone().add(0, 0.12, 0), Fx.up(), r, Math.max(16, (int) (r * 5)), tick * 0.02, t.primary(), 0.8f);
                    Fx.column(g, height, 0.5, tick * 0.3, t.primary(), t.accent(), 0.7f);
                }
                if (tick % 10 == 0) zap();
            }

            /** Lightning from the totem into the closest enemies within reach. */
            void zap() {
                List<LivingEntity> in = c.enemies(g.clone().add(0, 1, 0), r);
                if (in.isEmpty()) {
                    // nothing in reach: it just crackles
                    double a = rnd().nextDouble(TAU);
                    Fx.bolt(core, core.clone().add(Math.cos(a) * 1.6, -0.8, Math.sin(a) * 1.6), t.accent(), 0.7f, 0.3);
                    return;
                }
                in.sort(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(g)));
                d().flash(core, t.accent(), coreS * 2.2f, 4);
                c.sound(core, t.impact(), 1.1f, 1.3f);
                for (int i = 0; i < Math.min(perZap, in.size()); i++) {
                    LivingEntity e = in.get(i);
                    Location to = Combat.center(e);
                    Vector span = to.toVector().subtract(core.toVector());
                    double len = span.length();
                    if (len > 0.2) {
                        d().beam(core, span, len, t.primary(), 120, 0.3f, 5);
                        d().beam(core, span, len, t.accent(), 245, 0.09f, 6);
                    }
                    Fx.bolt(core, to, t.accent(), 1.0f, 0.4);
                    impact(c, to, 0.7);
                    c.hit(e, s.damage());
                }
            }

            void fade() {
                d().animate(orb, Displays.orbTf(new Quaternionf(), 0.01f), 6, 1);
                d().animate(halo, Displays.roundTf(0.1f), 6, 1);
                d().animate(aura, Displays.quadTf(diamond, 0.01f, 0.01f, new Vector3f()), 6, 1);
                for (TextDisplay m : motes) d().glide(m, core, 6, 1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    d().remove(orb);
                    d().remove(halo);
                    d().remove(aura);
                    motes.forEach(m -> d().remove(m));
                    d().flash(core, Color.WHITE, coreS * 3f, 7);
                    d().burst(core, t, c.n(16), 2.2, 10);
                    d().shockwave(g.clone().add(0, 0.5, 0), t, 0.4, r * 0.6, c.n(18), 8, 0.26f);
                    c.sound(core, Sound.BLOCK_BEACON_DEACTIVATE, 1.2f, 1.0f);
                }, 7L);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                             LEAP (jump up, slam down)
    // =====================================================================================

    private boolean leap(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double range = Math.max(3, s.range());
        double r = Math.max(1.5, s.radius());
        boolean vb = c.power().topTier();
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        // where you land: the spot you look at, or straight ahead if you look at the sky
        RayTraceResult rt = p.getWorld().rayTraceBlocks(eye, look, range, FluidCollisionMode.NEVER, true);
        Location aim = rt != null ? rt.getHitPosition().toLocation(p.getWorld())
                : p.getLocation().add(flatDir(p.getLocation()).multiply(range));
        Location target = ground(aim.clone().add(0, 1.2, 0), 30);
        Location from = p.getLocation();
        Vector flat = target.toVector().subtract(from.toVector());
        flat.setY(0);
        double dist = flat.length();
        Vector hdir = dist > 0.1 ? flat.multiply(1.0 / dist) : flatDir(from);

        // launch: the ground cracks with light where you leave
        p.setVelocity(hdir.clone().multiply(Math.min(1.8, dist / 11.0 + 0.1)).setY(1.05));
        p.setFallDistance(0);
        d().shockwave(from.clone().add(0, 0.2, 0), t, 0.3, 2.4, c.n(16), 7, 0.24f);
        d().floor(from.clone().add(0, 0.04, 0), t.secondary(), 120, 2.4f, 12);
        d().pillar(from, t.primary(), 170, 0.8f, 4f, 2, 9);
        d().ghost(from, t.primary(), 12);
        d().flash(from.clone().add(0, 1, 0), t.accent(), 1.8f, 5);
        c.sound(from, t.cast(), 1.3f, 0.8f);
        c.sound(from, Sound.ENTITY_ENDER_DRAGON_FLAP, 1f, 1.2f);
        // where you will land glows on the ground
        d().floor(target.clone().add(0, 0.05, 0), t.accent(), 120, (float) (r * 1.2), 22);
        Fx.ring(target.clone().add(0, 0.1, 0), Fx.up(), r, Math.max(16, (int) (r * 6)), 0, t.primary(), 1.0f);

        new BukkitRunnable() {
            int tick = 0;
            boolean diving = false;
            Location last = from.clone();

            @Override
            public void run() {
                tick++;
                if (!p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }
                p.setFallDistance(0);
                Location l = p.getLocation();
                // a streak of light and afterimages behind you
                if (l.getWorld() == last.getWorld()) {
                    Vector span = l.toVector().subtract(last.toVector());
                    if (span.lengthSquared() > 0.04) {
                        d().beam(last.clone().add(0, 1, 0), span, span.length(), t.accent(), 210, 0.16f, 8);
                        d().beam(last.clone().add(0, 1, 0), span, span.length(), t.primary(), 140, 0.4f, 7);
                    }
                }
                if (tick % 3 == 0) d().ghost(l, t.primary(), 9);
                d().sprite(l.clone().add(rnd().nextDouble(-0.5, 0.5), rnd().nextDouble(0.2, 1.8), rnd().nextDouble(-0.5, 0.5)),
                        tick % 2 == 0 ? t.secondary() : t.accent(), 220, 0.24f, 8);
                if (vb && tick % 3 == 0) {
                    Fx.bolt(l.clone().add(rnd().nextDouble(-2, 2), 8, rnd().nextDouble(-2, 2)), l.clone().add(0, 1, 0), t.accent(), 0.9f, 0.4);
                }
                last = l;

                // after the jump: dive straight down onto the spot
                if (!diving && tick >= 9) {
                    diving = true;
                    c.sound(l, Sound.ENTITY_PHANTOM_SWOOP, 1.2f, 0.8f);
                }
                if (!diving) return;
                Vector to = target.toVector().add(new Vector(0, 0.1, 0)).subtract(l.toVector());
                double d2 = to.length();
                if (d2 < 1.2 || (tick > 11 && p.isOnGround()) || tick > 45) {
                    cancel();
                    land(p.getLocation());
                    return;
                }
                p.setVelocity(to.multiply(Math.min(1.9, Math.max(0.9, d2 * 0.6)) / d2));
            }

            void land(Location at) {
                Location g = ground(at.clone().add(0, 0.5, 0), 4);
                g.setYaw(0f);
                g.setPitch(0f);
                Location mid = g.clone().add(0, 1, 0);
                p.setFallDistance(0);
                impact(c, mid, 1.8);
                d().shockwave(g.clone().add(0, 0.3, 0), t, 0.4, r, c.n(26), 9, 0.36f);
                d().shockwave(mid, t, 0.3, r * 0.7, c.n(14), 7, 0.26f);
                Fx.expandingRing(plugin, g.clone().add(0, 0.1, 0), r, 8, t.primary(), t.secondary());
                d().floor(g.clone().add(0, 0.04, 0), t.secondary(), 130, (float) (r * 1.7), 18);
                d().pillar(g, t.accent(), 225, 0.7f, 8f, 2, 10);
                // a crater ring of light pillars bursts up a moment later
                int ring = c.n(8);
                for (int i = 0; i < ring; i++) {
                    double a = i * TAU / ring;
                    Location edge = ground(g.clone().add(Math.cos(a) * r * 0.8, 1.5, Math.sin(a) * r * 0.8), 4);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> d().pillar(edge, i2c(t, a), 210, 0.4f, 2.8f, 2, 9), 2L);
                }
                if (vb) {
                    TextDisplay shock = d().roundRing(mid, t.primary(), 1f, 230, 12);
                    d().animate(shock, Displays.roundTf((float) (r * 9)), 8, 1);
                }
                c.sound(g, Sound.ENTITY_GENERIC_EXPLODE, 1.3f, 0.8f);
                c.sound(g, Sound.BLOCK_ANVIL_LAND, 0.8f, 0.6f);
                for (LivingEntity e : c.enemies(mid, r)) {
                    // the status already pulls them in for Gravity; everyone else is thrown out and up
                    if (!c.hit(e, s.damage()) || s.status() == Status.PULL) continue;
                    e.setVelocity(outward(g, e).multiply(0.9).setY(0.55));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                       RAY (a channelled beam that follows your aim)
    // =====================================================================================

    private boolean ray(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        int dur = Math.max(1, s.duration());
        double width = Math.max(0.5, s.radius());
        boolean big = c.ultimate() || c.power().topTier();
        Location eye0 = p.getEyeLocation();

        // the ray is built once (a soft glow, a coloured body, a blazing core) and re-aimed every tick
        List<TextDisplay> glow = rayPanels(eye0, t.primary(), 90, dur + 8);
        List<TextDisplay> body = rayPanels(eye0, t.secondary(), 160, dur + 8);
        List<TextDisplay> core = rayPanels(eye0, t.accent(), 245, dur + 8);
        List<TextDisplay> all = new ArrayList<>(glow);
        all.addAll(body);
        all.addAll(core);
        c.sound(eye0, t.cast(), 1.4f, 0.8f);
        c.sound(eye0, Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.5f);

        new BukkitRunnable() {
            int tick = 0;
            int pulses = 0;
            Location lastStart = null;
            Vector lastDir = null;
            double lastLen = 1;

            @Override
            public void run() {
                tick++;
                if (tick > dur || !p.isOnline() || p.isDead()) {
                    cancel();
                    // the ray thins away along its last line
                    if (lastStart != null) {
                        aimPanels(all, lastStart, lastDir, lastLen, 0.005f, 3);
                        d().flash(lastStart, t.accent(), 1.2f, 4);
                    }
                    Bukkit.getScheduler().runTaskLater(plugin, () -> all.forEach(q -> d().remove(q)), 4L);
                    return;
                }
                Location eye = p.getEyeLocation();
                Vector dir = eye.getDirection().normalize();
                RayTraceResult rt = p.getWorld().rayTraceBlocks(eye, dir, s.range(), FluidCollisionMode.NEVER, true);
                double len = rt == null ? s.range() : rt.getHitPosition().distance(eye.toVector());
                Location start = eye.clone().add(dir.clone().multiply(0.6)).add(0, -0.3, 0);
                Location end = eye.clone().add(dir.clone().multiply(Math.max(0.8, len)));
                Vector bdir = end.toVector().subtract(start.toVector());
                double blen = bdir.length();
                if (blen < 0.2) return;
                bdir.multiply(1.0 / blen);
                float flicker = (float) (1.0 + Math.sin(tick * 0.9) * 0.12);
                aimPanels(glow, start, bdir, blen, (float) width * flicker, 1);
                aimPanels(body, start, bdir, blen, (float) (width * 0.5) * flicker, 1);
                aimPanels(core, start, bdir, blen, (float) (width * 0.2), 1);
                lastStart = start;
                lastDir = bdir;
                lastLen = blen;

                // where it lands: a burning spot that throws off sparks
                if (tick % 2 == 0) {
                    d().flash(end, t.accent(), (float) (1.2 + width), 3);
                    for (int i = 0; i < c.n(2); i++) {
                        Location to = end.clone().add(rnd().nextDouble(-1.2, 1.2), rnd().nextDouble(-0.3, 1.4), rnd().nextDouble(-1.2, 1.2));
                        d().spark(end, to, i % 2 == 0 ? t.accent() : t.primary(), 230, 0.18f, 6);
                    }
                }
                if (rt != null && tick % 4 == 0) d().floor(ground(end.clone(), 2).add(0, 0.04, 0), t.secondary(), 120, (float) (1.5 + width), 10);
                if (tick % 3 == 0) {
                    Location pt = start.clone().add(bdir.clone().multiply(rnd().nextDouble() * blen));
                    d().sprite(pt, tick % 2 == 0 ? t.primary() : t.secondary(), 200, (float) (0.25 + width * 0.2), 8);
                    Fx.ring(start, bdir, 0.45, 10, tick * 0.5, t.accent(), 0.8f);
                }
                if (big && tick % 3 == 0) {
                    // ultimates and Voidborn rays twist a helix of light around themselves
                    double hl = Math.min(blen, 14);
                    Fx.helix(start, bdir, hl, width * 0.7, hl / 3.0, tick * 0.4, t.accent(), 0.8f);
                }
                if (tick % 6 == 0) c.sound(end, t.impact(), 0.7f, 1.2f);
                if (tick % 8 == 1) c.sound(eye, t.cast(), 0.6f, 1.2f + (tick / (float) dur) * 0.6f);

                // every quarter second, everything in the ray is hit
                if (tick % 5 == 0) {
                    pulses++;
                    Vector a = start.toVector(), b = end.toVector();
                    Location mid = start.clone().add(bdir.clone().multiply(blen / 2));
                    for (LivingEntity e : c.enemies(mid, blen / 2 + width + 1)) {
                        if (distToSegment(Combat.center(e).toVector(), a, b) > width + e.getWidth() / 2) continue;
                        if (c.hit(e, s.damage(), pulses % 2 == 1)) d().burst(Combat.center(e), t, 4, 0.8, 6);
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    /** Four light panels around one axis (made once) for a beam that is re-aimed with aimPanels. */
    private List<TextDisplay> rayPanels(Location at, Color color, int alpha, int life) {
        List<TextDisplay> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            TextDisplay q = d().quad(at, color, alpha, Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f()),
                    Display.Billboard.FIXED, life);
            q.setTeleportDuration(1);
            out.add(q);
        }
        return out;
    }

    /** Points beam panels from `from` along `dir`, `length` long and `width` wide, moving smoothly over `ticks`. */
    private static void aimPanels(List<TextDisplay> panels, Location from, Vector dir, double length, float width, int ticks) {
        Vector3f d = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (d.lengthSquared() < 1e-6f) return;
        d.normalize();
        float len = (float) Math.max(0.1, length);
        Quaternionf base = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d);
        Vector3f mid = new Vector3f(d).mul(len / 2f);
        Location at = from.clone();
        at.setYaw(0f);
        at.setPitch(0f);
        for (int i = 0; i < panels.size(); i++) {
            TextDisplay q = panels.get(i);
            if (!q.isValid()) continue;
            Quaternionf rot = new Quaternionf(base).rotateY((i % 4) * 1.5708f);
            q.teleport(at);
            q.setInterpolationDelay(0);
            q.setInterpolationDuration(Math.max(1, ticks));
            q.setTransformation(Displays.quadTf(rot, width, len, mid));
        }
    }

    // =====================================================================================
    //                         DECOY (vanish and leave a double that explodes)
    // =====================================================================================

    private boolean decoy(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        int delay = Math.max(1, s.duration());
        double r = Math.max(1.5, s.radius());
        double walk = Math.max(0, s.range());
        boolean vb = c.power().topTier();
        Location start = p.getLocation();
        Vector dir = flatDir(start);
        Location chest = start.clone().add(0, 1.0, 0);

        // you vanish in a burst of light (your orbs and motes hide while you are invisible)... Invisibility and Speed
        // are potion effects: only while abilities give them (effects.potion-effects)
        if (plugin.powers().abilityPotionsOn()) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, delay + 10, 0, false, false, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, delay + 10, 1, false, false, true));
        }
        d().burst(chest, t, c.n(14), 1.8, 9);
        d().shockwave(chest, t, 1.8, 0.2, c.n(14), 6, 0.24f);
        d().flash(chest, t.accent(), 2.2f, 6);
        Fx.sphere(chest, 1.0, 40, t.secondary(), 1.3f);
        c.sound(start, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.2f, 1.0f);
        c.sound(start, t.cast(), 1f, 1.3f);

        // ...and a glowing double of you takes your place, the power's orb beating in its chest
        Location feet = start.clone();
        feet.setYaw(0f);
        feet.setPitch(0f);
        TextDisplay body = d().quad(feet, t.primary(), 150, Displays.barTf(0.62f, 1.4f), Display.Billboard.VERTICAL, delay + 20);
        TextDisplay head = d().quad(feet.clone().add(0, 1.45, 0), t.primary(), 175, Displays.barTf(0.46f, 0.46f), Display.Billboard.VERTICAL, delay + 20);
        ItemDisplay heart = d().orb(feet.clone().add(0, 1.0, 0), c.power(), 0.35f, delay + 20);
        List<Display> parts = List.of(body, head, heart);
        for (Display part : parts) part.setTeleportDuration(1);

        new BukkitRunnable() {
            int tick = 0;
            double moved = 0;
            Location at = feet.clone();

            @Override
            public void run() {
                tick++;
                // it walks on the way you were facing (a husk with no range stays where you were)
                if (moved < walk) {
                    Location g = ground(at.clone().add(dir.clone().multiply(0.24)).add(0, 0.6, 0), 3);
                    boolean footing = !g.clone().add(0, -0.05, 0).getBlock().isPassable();
                    if (footing && Math.abs(g.getY() - at.getY()) < 1.1 && g.getBlock().isPassable()
                            && g.clone().add(0, 1, 0).getBlock().isPassable()) {
                        at = g;
                        moved += 0.24;
                    } else {
                        moved = walk;
                    }
                }
                double bob = Math.sin(tick * 0.5) * 0.04;
                if (body.isValid()) body.teleport(at.clone().add(0, bob, 0));
                if (head.isValid()) head.teleport(at.clone().add(0, 1.45 + bob, 0));
                if (heart.isValid()) heart.teleport(at.clone().add(0, 1.0 + bob, 0));
                if (tick % 2 == 0) d().spin(heart, new Quaternionf().rotateY(tick * 0.3f), 0.35f, 2);
                Location mid = at.clone().add(0, 1.0, 0);
                if (tick % 2 == 0) {
                    d().sprite(mid.clone().add(rnd().nextDouble(-0.4, 0.4), rnd().nextDouble(-0.9, 0.8), rnd().nextDouble(-0.4, 0.4)),
                            tick % 4 == 0 ? t.accent() : t.secondary(), 210, 0.18f, 7);
                }
                if (tick % 4 == 0) {
                    // the ring under it grows and it ticks faster as it is about to burst
                    double prog = Math.min(1.0, tick / (double) delay);
                    Fx.ring(at.clone().add(0, 0.1, 0), Fx.up(), 0.8 + prog * (r - 0.8), 14, tick * 0.2, t.primary(), 0.8f);
                    if (moved < walk) d().ghost(at, t.secondary(), 6);
                    c.sound(mid, Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, (float) (0.8 + prog));
                }
                boolean touched = tick > 6 && !c.enemies(mid, 1.6).isEmpty();
                if (tick >= delay || touched) {
                    cancel();
                    burst(mid);
                }
            }

            void burst(Location mid) {
                for (Display part : parts) d().remove(part);
                impact(c, mid, 2.0);
                d().shockwave(mid, t, 0.4, r, c.n(24), 9, 0.34f);
                d().shockwave(at.clone().add(0, 0.2, 0), t, 0.3, r * 0.8, c.n(14), 8, 0.26f);
                d().burst(mid, t, c.n(18), r * 0.6, 11);
                Fx.sphere(mid, r * 0.5, 60, t.secondary(), 1.4f);
                Fx.expandingRing(plugin, at.clone().add(0, 0.1, 0), r, 8, t.accent(), t.primary());
                d().floor(at.clone().add(0, 0.04, 0), t.secondary(), 130, (float) (r * 1.6), 16);
                d().pillar(at, t.accent(), 220, 0.6f, 6f, 2, 10);
                if (vb) {
                    TextDisplay ring = d().roundRing(mid, t.primary(), 1f, 230, 12);
                    d().animate(ring, Displays.roundTf((float) (r * 9)), 8, 1);
                }
                c.sound(mid, Sound.ENTITY_GENERIC_EXPLODE, 1.1f, 1.2f);
                c.sound(mid, t.impact(), 1.3f, 0.8f);
                for (LivingEntity e : c.enemies(mid, r)) {
                    if (c.hit(e, s.damage())) e.setVelocity(outward(mid, e).multiply(0.8).setY(0.4));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                       CORONA (Eclipse's ultimate: Black Sun)
    // =====================================================================================

    private boolean corona(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(4, s.radius());
        int dur = Math.max(1, s.duration());
        int charge = 30;
        int total = charge + dur + 20;
        Location center = centre(c, ground(p.getLocation(), 6));
        center.setYaw(0f);
        center.setPitch(0f);
        Location sun = center.clone().add(0, 10, 0);
        Location mid = center.clone().add(0, 1, 0);
        Location spokeBase = center.clone().add(0, 0.25, 0);

        // rise into the sky
        p.setVelocity(new Vector(0, 1.15, 0));
        floatDown(p, total + 40);
        c.sound(center, t.cast(), 2f, 0.5f);
        c.sound(center, Sound.BLOCK_BEACON_ACTIVATE, 1.6f, 0.5f);
        c.sound(center, Sound.ENTITY_BLAZE_SHOOT, 1.6f, 0.4f);

        // the ground: three glowing sigils and a ring of runes, and a crown of runes around the sun
        d().floor(center.clone().add(0, 0.05, 0), t.secondary(), 80, (float) (r * 2.3), total);
        d().floor(center.clone().add(0, 0.07, 0), t.primary(), 60, (float) (r * 1.5), total);
        d().floor(center.clone().add(0, 0.09, 0), t.accent(), 90, (float) (r * 0.5), total);
        d().runeCircle(center.clone().add(0, 0.6, 0), t, r * 0.95, 16, total, 2.4f, 0);
        d().runeCircle(sun.clone(), t, 4.5, 8, total, 2.0f, 0);
        d().pillar(center, t.accent(), 230, 0.4f, 10f, charge, total);

        // the black sun: a black disc inside a burning corona
        TextDisplay disc = d().roundOrb(sun, Color.fromRGB(0x050505), 0.1f, 255, 0);
        TextDisplay rim = d().roundRing(sun, t.primary(), 0.1f, 255, 0);
        TextDisplay flare = d().roundRing(sun, t.accent(), 0.1f, 200, 0);
        TextDisplay halo = d().roundRing(sun, Color.WHITE, 0.1f, 120, 0);
        List<TextDisplay> bodies = List.of(disc, rim, flare, halo);
        d().animate(disc, Displays.roundTf(36f), charge, 2);
        d().animate(rim, Displays.roundTf(27f), charge, 2);
        d().animate(flare, Displays.roundTf(31f), charge + 4, 2);
        d().animate(halo, Displays.roundTf(36f), charge + 8, 2);

        // the corona's flares: beams from the sun down to the ground, each sweeping a spoke of fire around the circle
        int spokes = 3;
        List<List<TextDisplay>> skyBeams = new ArrayList<>();
        List<List<TextDisplay>> groundBeams = new ArrayList<>();
        for (int k = 0; k < spokes; k++) {
            skyBeams.add(rayPanels(sun, t.accent(), 220, total));
            groundBeams.add(rayPanels(spokeBase, t.primary(), 170, total));
        }
        Map<UUID, Integer> scorched = new HashMap<>();

        new BukkitRunnable() {
            int tick = 0;
            int flares = 0;

            @Override
            public void run() {
                tick++;
                if (tick % 3 == 0) {
                    Location gc = center.clone().add(0, 0.15, 0);
                    Fx.ring(gc, Fx.up(), r, (int) (r * 9), tick * 0.02, t.primary(), 1.4f);
                    Fx.star(gc, Fx.up(), r * 0.7, 7, -tick * 0.02, t.accent(), 1.1f);
                    Fx.ring(sun, Fx.up(), 5.5, 30, -tick * 0.05, t.accent(), 1.3f);
                }
                if (tick <= charge) {
                    // light streams up from the edge into the forming sun
                    for (int i = 0; i < c.n(2); i++) {
                        double a = rnd().nextDouble(TAU);
                        Location edge = center.clone().add(Math.cos(a) * r, 0.4, Math.sin(a) * r);
                        d().spark(edge, sun, i % 2 == 0 ? t.accent() : t.primary(), 235, 0.32f, 10);
                    }
                    if (tick % 5 == 0) c.sound(center, t.cast(), 1.4f, 0.4f + tick / (float) charge);
                    return;
                }
                int t2 = tick - charge;
                if (t2 <= dur) {
                    if (t2 % 2 == 1) sweep(t2);
                    if (t2 % 20 == 0) pulse(t2 % 40 == 0);
                    if (t2 % 6 == 0) flareUp();
                    if (t2 % 30 == 0) c.sound(sun, Sound.BLOCK_BEACON_POWER_SELECT, 2f, 0.5f + t2 / (float) dur);
                    return;
                }
                if (t2 == dur + 1) {
                    // the flares die and the sun swells before it bursts
                    d().animate(disc, Displays.roundTf(44f), 8, 1);
                    d().animate(rim, Displays.roundTf(33f), 8, 1);
                    for (List<TextDisplay> b : skyBeams) b.forEach(x -> d().remove(x));
                    for (List<TextDisplay> b : groundBeams) b.forEach(x -> d().remove(x));
                    c.sound(sun, Sound.BLOCK_BEACON_DEACTIVATE, 2f, 0.5f);
                }
                if (t2 >= dur + 10) {
                    cancel();
                    supernova();
                }
            }

            /** The flares turn like the hands of a clock, and everything on a spoke of fire burns. */
            void sweep(int t2) {
                double turn = t2 * 0.07;
                for (int k = 0; k < spokes; k++) {
                    double a = turn + k * TAU / spokes;
                    Vector arm = new Vector(Math.cos(a), 0, Math.sin(a));
                    Location tip = ground(center.clone().add(arm.clone().multiply(r * 0.9)).add(0, 3, 0), 8);
                    Vector down = tip.toVector().subtract(sun.toVector());
                    aimPanels(skyBeams.get(k), sun, down, down.length(), 0.55f, 2);
                    aimPanels(groundBeams.get(k), spokeBase, arm, r, 1.3f, 2);
                    d().flash(tip.clone().add(0, 0.5, 0), t.accent(), 1.8f, 3);
                    d().spark(tip.clone().add(0, 0.3, 0), tip.clone().add(rnd().nextDouble(-1, 1), 1.6, rnd().nextDouble(-1, 1)),
                            t.primary(), 230, 0.25f, 6);
                }
                for (LivingEntity e : c.enemies(mid, r * 1.1)) {
                    Vector rel = e.getLocation().toVector().subtract(center.toVector());
                    rel.setY(0);
                    boolean onSpoke = false;
                    for (int k = 0; k < spokes && !onSpoke; k++) {
                        double a = turn + k * TAU / spokes;
                        Vector arm = new Vector(Math.cos(a), 0, Math.sin(a));
                        double along = rel.dot(arm);
                        if (along < 0 || along > r * 1.05) continue;
                        double off = rel.clone().subtract(arm.multiply(along)).length();
                        onSpoke = off <= 1.4 + e.getWidth() / 2;
                    }
                    if (!onSpoke) continue;
                    Integer last = scorched.get(e.getUniqueId());
                    if (last != null && t2 - last < 8) continue;
                    scorched.put(e.getUniqueId(), t2);
                    if (c.hit(e, s.damage())) d().burst(Combat.center(e), t, 6, 1.0, 7);
                }
            }

            /** Every second the sun pulses: a ring of fire bursts outward and throws everyone back. */
            void pulse(boolean withStatus) {
                d().shockwave(mid, t, 1.0, r * 1.2, c.n(30), 10, 0.4f);
                Fx.expandingRing(plugin, spokeBase, r * 1.2, 10, t.accent(), t.primary());
                TextDisplay wave = d().roundRing(sun, t.accent(), 20f, 230, 9);
                d().animate(wave, Displays.roundTf(70f), 8, 1);
                c.sound(center, Sound.ENTITY_BLAZE_SHOOT, 1.6f, 0.6f);
                c.sound(sun, t.impact(), 1.6f, 0.6f);
                for (LivingEntity e : c.enemies(mid, r)) {
                    if (c.hit(e, s.damage(), withStatus)) e.setVelocity(outward(center, e).multiply(0.85).setY(0.4));
                }
            }

            /** Corona flares tear up out of the ground: every other one hunts an enemy inside. */
            void flareUp() {
                flares++;
                ThreadLocalRandom rand = rnd();
                Location target;
                List<LivingEntity> inside = c.enemies(mid, r);
                if (flares % 2 == 0 && !inside.isEmpty()) {
                    target = inside.get(rand.nextInt(inside.size())).getLocation();
                } else {
                    double a = rand.nextDouble(TAU), rr = r * Math.sqrt(rand.nextDouble());
                    target = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                }
                Location g = ground(target.clone().add(0, 3, 0), 8);
                g.setYaw(0f);
                g.setPitch(0f);
                d().pillar(g, t.primary(), 160, 1.1f, 7f, 2, 10);
                d().pillar(g, t.accent(), 240, 0.4f, 8f, 2, 9);
                Vector down = g.toVector().subtract(sun.toVector());
                d().beam(sun, down, down.length(), t.primary(), 120, 0.4f, 6);
                Location hitAt = g.clone().add(0, 0.6, 0);
                impact(c, hitAt, 1.0);
                for (LivingEntity e : c.enemies(hitAt, 2.6)) c.hit(e, s.damage(), false);
            }

            /** The black sun dies: it explodes like a dying star and throws everything out of the circle. */
            void supernova() {
                for (TextDisplay b : bodies) d().remove(b);
                TextDisplay nova = d().roundOrb(sun, Color.WHITE, 30f, 255, 10);
                d().animate(nova, Displays.roundTf(90f), 6, 1);
                TextDisplay shell = d().roundRing(sun, t.accent(), 30f, 255, 12);
                d().animate(shell, Displays.roundTf(140f), 9, 1);
                d().flash(sun, Color.WHITE, (float) (r * 2.0), 14);
                d().flash(mid, t.accent(), (float) (r * 1.4), 10);
                d().pillar(center, t.primary(), 130, (float) (r * 0.7), 60f, 3, 24);
                d().pillar(center, Color.WHITE, 245, 1.6f, 64f, 2, 20);
                for (int wave = 0; wave < 3; wave++) {
                    final int w = wave;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        d().shockwave(mid.clone().add(0, w * 1.2, 0), t, 0.5, r * (1.2 + w * 0.3), c.n(36), 12 + w * 2, 0.45f);
                        Fx.expandingRing(plugin, center.clone().add(0, 0.2 + w, 0), r * (1.2 + w * 0.3), 12, t.accent(), t.primary());
                    }, wave * 3L);
                }
                int ring = c.n(12);
                for (int i = 0; i < ring; i++) {
                    double a = i * TAU / ring;
                    Location at = ground(center.clone().add(Math.cos(a) * r * 0.85, 2, Math.sin(a) * r * 0.85), 6);
                    d().pillar(at, i % 2 == 0 ? t.accent() : t.primary(), 220, 0.7f, 14f, 2, 16);
                }
                d().burst(sun, t, c.n(40), r * 0.8, 16);
                d().burst(mid, t, c.n(30), r * 0.6, 14);
                Fx.sphere(sun, 4.5, 200, t.accent(), 2.0f);
                impact(c, mid, 3.0);
                c.sound(center, Sound.ENTITY_GENERIC_EXPLODE, 2.5f, 0.5f);
                c.sound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.5f, 0.7f);
                c.sound(center, Sound.ENTITY_BLAZE_SHOOT, 2f, 0.5f);
                for (LivingEntity e : c.enemies(mid, r * 1.2)) {
                    // (no extra fire on top: burning comes only from the ability's own effect, so damage stays exact)
                    if (c.hit(e, s.finaleDamage())) e.setVelocity(outward(center, e).multiply(1.9).setY(0.9));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                                      HELPERS
    // =====================================================================================

    /** The standard hit explosion: flash, sparks, ring of light and sound. */
    private void impact(Cast c, Location l, double scale) {
        Theme t = c.theme();
        Fx.sphere(l, 0.4 + 0.5 * scale, (int) (20 + 14 * scale), t.primary(), 1.4f);
        Fx.fade(l, t.accent(), t.secondary(), 1.6f, (int) (10 * scale) + 4, 0.3 * scale);
        d().flash(l, t.accent(), (float) (1.2 + scale), 6);
        d().burst(l, t, c.n((int) (6 + 4 * scale)), 0.9 + 0.9 * scale, 9);
        d().shockwave(l, t, 0.2, 1.0 + 1.2 * scale, c.n((int) (10 + 4 * scale)), 7, 0.18f);
        // a second, higher ring and a glow on the ground below
        d().shockwave(l.clone().add(0, 0.6, 0), t, 0.1, 0.7 + 0.8 * scale, c.n((int) (6 + 2 * scale)), 9, 0.14f);
        Location g = ground(l.clone(), 3);
        if (l.getY() - g.getY() < 2.5) {
            d().floor(g.clone().add(0, 0.04, 0), t.secondary(), 110, (float) (1.2 + scale * 1.2), 12);
        }
        if (scale >= 1.0) d().pillar(g, t.primary(), 160, (float) (0.25 + 0.2 * scale), (float) (1.5 + scale * 1.5), 2, 8);
        if (c.fx() >= 1.8) {
            // double effects: an implosion right before the blast
            d().shockwave(l, t, 1.6 + scale, 0.1, c.n(8), 4, 0.16f);
            d().flash(l, t.secondary(), (float) (0.8 + scale), 9);
        }
        // every impact: a round ring of light bursts out of it, bigger for the Voidborn powers (vfx.hit-rings)
        if (plugin.getConfig().getBoolean("vfx.hit-rings", true)) {
            boolean voidborn = c.power().topTier();
            TextDisplay ring = d().roundRing(l, t.accent(), 0.5f, 220, 9);
            d().animate(ring, Displays.roundTf((float) (voidborn ? 8 + scale * 10 : 5 + scale * 6)), 6, 1);
            if (!voidborn) {
                // and a second, coloured ring right behind it
                TextDisplay inner = d().roundRing(l, t.primary(), 0.3f, 180, 8);
                d().animate(inner, Displays.roundTf((float) (3 + scale * 4)), 5, 2);
            }
        }
        if (c.power() == Power.STARFALL) {
            // StrikeDown: lightning also slams down onto every hit
            d().strike(g, t.primary(), t.accent(), 0.35f, 14, 5);
        }
        if (c.power() == Power.EREBUS) voidImpact(c, l, g, scale);
        c.sound(l, t.impact(), 1.0f, (float) (0.8 + rnd().nextDouble() * 0.4));
    }

    /**
     * Void, the strongest power: every hit also tears a small black hole open in reality, void lightning lashes out
     * of it, a bolt of nothing slams down from the sky and cracks of nothingness split the ground.
     */
    private void voidImpact(Cast c, Location l, Location g, double scale) {
        Theme t = c.theme();
        d().voidHole(l, t, (float) (0.6 + 0.35 * scale), 10 + (int) (scale * 4));
        d().strike(g, Displays.VOID_BLACK, t.primary(), (float) (0.3 + 0.12 * scale), 16, 6);
        double reach = 1.5 + scale * 1.2;
        for (int i = 0; i < 3; i++) {
            double a = rnd().nextDouble(TAU);
            Fx.bolt(l, g.clone().add(Math.cos(a) * reach, 0.2, Math.sin(a) * reach), i % 2 == 0 ? t.accent() : t.primary(), 0.9f, 0.4);
        }
        if (l.getY() - g.getY() < 2.5) {
            for (int i = 0; i < 4; i++) {
                double a = rnd().nextDouble(TAU);
                d().beam(g.clone().add(0, 0.06, 0), new Vector(Math.cos(a), 0, Math.sin(a)), reach, t.secondary(), 235, 0.12f, 14);
            }
        }
        d().burst(l, t, c.n(6), 1.6 + scale, 12);
        TextDisplay ring = d().roundRing(l, t.primary(), 0.5f, 230, 11);
        d().animate(ring, Displays.roundTf((float) (12 + scale * 14)), 8, 2);
    }

    private static Color i2c(Theme t, double a) {
        return Math.sin(a * 3) > 0 ? t.accent() : t.primary();
    }

    // =====================================================================================
    //                      OBLIVION (Void's Event Horizon)
    // =====================================================================================

    private boolean oblivion(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(4, s.radius());
        // the black hole and everything around it grow with the radius (Event Horizon's default 15 = 1.5x)
        double grow = Math.max(1.0, r / 10.0);
        int dur = Math.max(1, s.duration());
        int charge = 30;
        int total = charge + dur + 20;
        Location center = centre(c, ground(p.getLocation(), 6));
        center.setYaw(0f);
        center.setPitch(0f);
        Location core = center.clone().add(0, 6 + 1.5 * grow, 0);
        Quaternionf diamond = new Quaternionf().rotationZ(DIAMOND);
        float holeSize = (float) (4.2 * grow);
        float fg = (float) grow;

        // rise up into the sky
        p.setVelocity(new Vector(0, 1.15, 0));
        floatDown(p, total + 40);
        c.sound(center, t.cast(), 2f, 0.4f);
        c.sound(center, Sound.BLOCK_END_PORTAL_SPAWN, 1.2f, 0.5f);
        c.sound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.5f, 0.5f);
        c.sound(center, Sound.ENTITY_WITHER_SPAWN, 0.9f, 0.5f);

        // the ground: three glowing sigils around a rift of pure black, and two rings of runes
        d().floor(center.clone().add(0, 0.05, 0), t.secondary(), 70, (float) (r * 2.3), total);
        d().floor(center.clone().add(0, 0.07, 0), t.primary(), 70, (float) (r * 1.5), total);
        d().floor(center.clone().add(0, 0.09, 0), t.accent(), 90, (float) (r * 0.6), total);
        d().floor(center.clone().add(0, 0.11, 0), Displays.VOID_BLACK, 230, (float) (r * 0.35), total);
        d().runeCircle(center.clone().add(0, 0.6, 0), t, r * 0.95, 16, total, 2.4f, 0);
        d().runeCircle(center.clone().add(0, 1.4, 0), t, r * 0.55, 10, total, 2.0f, 0);
        d().runeCircle(core.clone(), t, 3.2 * grow, 6, total, 1.8f, 0);

        // a fence of light pillars around the edge
        List<TextDisplay> fence = new ArrayList<>();
        int posts = Math.min(40, c.n(14));
        for (int i = 0; i < posts; i++) {
            double a = i * TAU / posts;
            Location at = ground(center.clone().add(Math.cos(a) * r, 2, Math.sin(a) * r), 6);
            TextDisplay b = d().quad(at, i % 2 == 0 ? t.primary() : t.accent(), i % 2 == 0 ? 170 : 235,
                    Displays.barTf(i % 2 == 0 ? 0.4f : 0.15f, 0.02f), Display.Billboard.VERTICAL, total + 5);
            d().animate(b, Displays.barTf(i % 2 == 0 ? 0.4f : 0.15f, (float) (8 + rnd().nextDouble() * 6)), 8, 2 + i % 6);
            fence.add(b);
        }

        // the black hole: the power's own orb blown up huge, a dark halo, two glowing rims and two rings of light
        ItemDisplay hole = d().orb(core, c.power(), 0.05f, 0);
        TextDisplay halo = d().quad(core, t.secondary(), 215, Displays.quadTf(diamond, 0.05f, 0.05f, new Vector3f()), Display.Billboard.CENTER, 0);
        TextDisplay rim = d().quad(core, t.primary(), 85, Displays.quadTf(diamond, 0.05f, 0.05f, new Vector3f()), Display.Billboard.CENTER, 0);
        TextDisplay rim2 = d().quad(core, t.accent(), 45, Displays.quadTf(new Quaternionf().rotationZ(0.3f), 0.05f, 0.05f, new Vector3f()), Display.Billboard.CENTER, 0);
        TextDisplay ring1 = d().roundRing(core, t.primary(), 0.1f, 255, 0);
        TextDisplay ring2 = d().roundRing(core, t.accent(), 0.1f, 160, 0);
        d().animate(hole, Displays.orbTf(new Quaternionf(), holeSize), charge, 2);
        d().animate(halo, Displays.quadTf(diamond, 8.5f * fg, 8.5f * fg, new Vector3f()), charge, 2);
        d().animate(rim, Displays.quadTf(diamond, 12.5f * fg, 12.5f * fg, new Vector3f()), charge + 6, 2);
        d().animate(rim2, Displays.quadTf(new Quaternionf().rotationZ(0.3f), 16f * fg, 16f * fg, new Vector3f()), charge + 10, 2);
        d().animate(ring1, Displays.roundTf(60f * fg), charge, 2);
        d().animate(ring2, Displays.roundTf(75f * fg), charge + 8, 2);
        float stem = (float) (core.getY() - center.getY());
        d().pillar(center, t.accent(), 230, 0.35f, stem, charge, total);
        d().pillar(center, Displays.VOID_BLACK, 230, 1.1f, stem, charge, total);

        // three smaller black holes circle the big one, each throwing its own void lightning
        List<TextDisplay[]> sats = new ArrayList<>();
        float[] satSize = {12f, 9.5f, 11.5f};
        for (int i = 0; i < 3; i++) {
            TextDisplay[] sat = {
                    d().roundOrb(core, Displays.VOID_BLACK, 0.1f, 255, 0),
                    d().roundRing(core, t.primary(), 0.1f, 255, 0),
                    d().roundRing(core, t.accent(), 0.1f, 150, 0)};
            for (int j = 0; j < sat.length; j++) {
                sat[j].setTeleportDuration(2);
                d().animate(sat[j], Displays.roundTf(satSize[j]), charge, 2);
            }
            sats.add(sat);
        }

        // an accretion disk of light orbiting the hole
        List<TextDisplay> disk = new ArrayList<>();
        int motes = Math.min(48, c.n(16));
        for (int i = 0; i < motes; i++) {
            TextDisplay m = d().quad(core, i % 3 == 0 ? t.accent() : (i % 3 == 1 ? t.primary() : Color.WHITE), 235,
                    Displays.quadTf(diamond, 0.32f, 0.32f, new Vector3f()), Display.Billboard.CENTER, 0);
            m.setTeleportDuration(2);
            disk.add(m);
        }

        // (Darkness is a potion effect: only while abilities give them, effects.potion-effects)
        if (plugin.powers().abilityPotionsOn()) {
            for (LivingEntity e : c.enemies(center.clone().add(0, 1, 0), r * 1.5)) {
                e.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, total, 0, false, false, true));
            }
        }

        new BukkitRunnable() {
            int tick = 0;
            int strikes = 0;

            @Override
            public void run() {
                tick++;
                // orbiting disk, the three small black holes + spirals
                if (tick % 2 == 0) {
                    for (int i = 0; i < disk.size(); i++) {
                        double a = tick * 0.16 + i * TAU / disk.size();
                        double rr = 5.0 * grow + Math.sin(tick * 0.05 + i) * 1.2;
                        Location ml = core.clone().add(Math.cos(a) * rr, Math.sin(a + i) * 0.7, Math.sin(a) * rr);
                        if (disk.get(i).isValid()) disk.get(i).teleport(ml);
                    }
                    if (tick < charge + dur) moveSatellites();
                }
                if (tick % 3 == 0) {
                    Fx.ring(center.clone().add(0, 0.15, 0), Fx.up(), r, (int) (r * 10), tick * 0.02, t.primary(), 1.4f);
                    Fx.star(center.clone().add(0, 0.15, 0), Fx.up(), r * 0.7, 7, -tick * 0.02, t.accent(), 1.1f);
                    for (int arm = 0; arm < 4; arm++) {
                        for (int k = 1; k <= 10; k++) {
                            double rr = 7.5 * grow * k / 10.0;
                            double a = arm * TAU / 4 + k * 0.5 - tick * 0.25;
                            Fx.dust(core.clone().add(Math.cos(a) * rr, Math.sin(k + tick * 0.2) * 0.15, Math.sin(a) * rr),
                                    k % 2 == 0 ? t.primary() : t.secondary(), (float) (0.8 + 0.1 * k));
                        }
                    }
                    // two tilted rings of light turning around the hole in opposite directions
                    Fx.ring(core, new Vector(0.35, 1, 0.15), 6.0 * grow, 36, tick * 0.08, t.accent(), 1.2f);
                    Fx.ring(core, new Vector(-0.25, 1, 0.4), 7.0 * grow, 36, -tick * 0.06, t.primary(), 1.1f);
                }
                if (tick > 16 && tick % 3 == 0) {
                    d().spin(hole, new Quaternionf().rotateXYZ(tick * 0.08f, tick * 0.15f, 0f), holeSize, 3);
                }

                if (tick <= charge) {
                    // matter streams up into the forming black hole
                    for (int i = 0; i < Math.min(12, c.n(2)); i++) {
                        double a = rnd().nextDouble(TAU);
                        Location edge = center.clone().add(Math.cos(a) * r, 0.4, Math.sin(a) * r);
                        d().spark(edge, core, i % 2 == 0 ? t.accent() : t.primary(), 235, 0.32f, 10);
                    }
                    if (tick % 5 == 0) c.sound(center, t.cast(), 1.4f, 0.4f + tick / (float) charge);
                    return;
                }

                int t2 = tick - charge;
                if (t2 <= dur) {
                    // pull everything toward the hole (and up into the air)
                    for (LivingEntity e : c.enemies(center.clone().add(0, 2, 0), r * 1.8)) {
                        Vector to = core.toVector().subtract(Combat.center(e).toVector());
                        double dist = to.length();
                        if (dist < 1.5) continue;
                        double str = 0.08 + 0.12 * (1 - Math.min(1, dist / (r * 1.8)));
                        e.setVelocity(e.getVelocity().multiply(0.75).add(to.multiply(str / dist)));
                    }
                    if (t2 % 10 == 0) {
                        d().shockwave(core, t, 7 * grow, 1.5, c.n(16), 9, 0.3f);
                        for (LivingEntity e : c.enemies(center.clone().add(0, 2, 0), r)) c.hit(e, s.damage(), t2 % 30 == 0);
                        c.sound(core, Sound.ENTITY_WARDEN_HEARTBEAT, 2f, 0.5f);
                    }
                    if (t2 % 4 == 0) voidLightning(core, true);
                    if (t2 % 8 == 4) {
                        for (TextDisplay[] sat : sats) {
                            if (sat[0].isValid()) voidLightning(sat[0].getLocation(), false);
                        }
                    }
                    if (t2 % 20 == 0) {
                        // a shock ring of light pulses out of the hole
                        TextDisplay pulse = d().roundRing(core, t.primary(), 1f, 230, 14);
                        d().animate(pulse, Displays.roundTf(140f * fg), 12, 1);
                        d().flash(core, t.accent(), (float) (6 * grow), 8);
                    }
                    if (t2 % 40 == 0) c.sound(core, Sound.BLOCK_END_PORTAL_SPAWN, 0.8f, 0.4f + t2 / (float) dur);
                    return;
                }

                if (t2 == dur + 1) {
                    // the black hole collapses, swallowing the three small ones...
                    d().animate(hole, Displays.orbTf(new Quaternionf().rotateY(3f), 0.01f), 8, 1);
                    d().animate(halo, Displays.quadTf(diamond, 0.01f, 0.01f, new Vector3f()), 8, 1);
                    d().animate(rim, Displays.quadTf(diamond, 0.01f, 0.01f, new Vector3f()), 8, 1);
                    d().animate(rim2, Displays.quadTf(diamond, 0.01f, 0.01f, new Vector3f()), 8, 1);
                    d().animate(ring1, Displays.roundTf(0.01f), 8, 1);
                    d().animate(ring2, Displays.roundTf(0.01f), 8, 1);
                    for (TextDisplay m : disk) d().glide(m, core, 8, 1);
                    for (TextDisplay[] sat : sats) {
                        for (TextDisplay part : sat) {
                            d().glide(part, core, 8, 1);
                            d().animate(part, Displays.roundTf(0.01f), 8, 1);
                        }
                    }
                    d().shockwave(core, t, 10 * grow, 0.3, c.n(20), 8, 0.32f);
                    c.sound(core, Sound.BLOCK_BEACON_DEACTIVATE, 2f, 0.4f);
                }
                if (t2 >= dur + 10) {
                    cancel();
                    detonate();
                }
            }

            /** The three small black holes circle the big one on a tilted orbit. */
            void moveSatellites() {
                for (int i = 0; i < sats.size(); i++) {
                    double a = tick * 0.07 + i * TAU / sats.size();
                    double rr = 6.5 * grow;
                    Location at = core.clone().add(Math.cos(a) * rr, Math.sin(a) * 2.5, Math.sin(a) * rr);
                    for (TextDisplay part : sats.get(i)) {
                        if (part.isValid()) part.teleport(at);
                    }
                }
            }

            /** A bolt of void lightning out of a black hole. The big one hunts enemies every other bolt. */
            void voidLightning(Location from, boolean hunt) {
                strikes++;
                ThreadLocalRandom rand = rnd();
                Location target;
                List<LivingEntity> inside = c.enemies(center.clone().add(0, 2, 0), r);
                if (hunt && strikes % 2 == 0 && !inside.isEmpty()) {
                    target = inside.get(rand.nextInt(inside.size())).getLocation();
                } else {
                    double a = rand.nextDouble(TAU), rr = r * Math.sqrt(rand.nextDouble());
                    target = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                }
                Location g = ground(target.clone().add(0, 3, 0), 8);
                Vector down = g.toVector().subtract(from.toVector());
                d().beam(from, down, down.length(), t.primary(), 120, 0.6f, 7);
                d().beam(from, down, down.length(), Displays.VOID_BLACK, 255, 0.3f, 8);
                d().beam(from, down, down.length(), t.accent(), 245, 0.12f, 8);
                Fx.bolt(from, g, t.accent(), 1.3f, 0.8);
                impact(c, g.clone().add(0, 0.6, 0), 1.0);
                for (LivingEntity e : c.enemies(g.clone().add(0, 0.6, 0), 2.6)) c.hit(e, s.damage());
            }

            void detonate() {
                d().remove(hole);
                d().remove(halo);
                d().remove(rim);
                d().remove(rim2);
                d().remove(ring1);
                d().remove(ring2);
                for (TextDisplay[] sat : sats) {
                    for (TextDisplay part : sat) d().remove(part);
                }
                disk.forEach(m -> d().remove(m));
                fence.forEach(b -> d().remove(b));

                Location mid = center.clone().add(0, 1, 0);
                d().flash(core, Color.WHITE, (float) (r * 1.6), 12);
                d().flash(core, t.primary(), (float) (r * 2.2), 14);
                d().flash(mid, t.accent(), (float) (r * 1.2), 10);
                d().pillar(center, t.primary(), 120, (float) (r * 0.8), 60f, 3, 24);
                d().pillar(center, Displays.VOID_BLACK, 240, 3.0f, 70f, 2, 26);
                d().pillar(center, Color.WHITE, 245, 1.6f, 72f, 2, 20);
                for (int wave = 0; wave < 5; wave++) {
                    final int w = wave;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        d().shockwave(mid.clone().add(0, w * 1.2, 0), t, 0.5, r * (1.2 + w * 0.3), c.n(36), 12 + w * 2, 0.45f);
                        Fx.expandingRing(plugin, center.clone().add(0, 0.2 + w, 0), r * (1.2 + w * 0.3), 12, t.accent(), t.primary());
                    }, wave * 3L);
                }
                TextDisplay blast = d().roundRing(mid, t.primary(), 1f, 240, 20);
                d().animate(blast, Displays.roundTf((float) (r * 11)), 16, 1);
                TextDisplay blast2 = d().roundRing(core, t.accent(), 1f, 200, 22);
                d().animate(blast2, Displays.roundTf((float) (r * 13)), 18, 3);
                d().burst(core, t, c.n(40), r * 0.8, 16);
                d().burst(mid, t, c.n(30), r * 0.6, 14);
                int ring = Math.min(32, c.n(10));
                for (int i = 0; i < ring; i++) {
                    double a = i * TAU / ring;
                    Location at = ground(center.clone().add(Math.cos(a) * r * 0.8, 2, Math.sin(a) * r * 0.8), 6);
                    Color col = i % 3 == 0 ? Displays.VOID_BLACK : (i % 3 == 1 ? t.accent() : t.primary());
                    d().pillar(at, col, 220, 0.6f, 18f, 2, 16);
                }
                // small black holes burst open all around the blast
                for (int i = 0; i < 8; i++) {
                    double a = i * TAU / 8 + 0.3;
                    Location at = mid.clone().add(Math.cos(a) * r * 0.55, 1 + rnd().nextDouble(2.5), Math.sin(a) * r * 0.55);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> d().voidHole(at, t, 1.6f, 16), 2L + i);
                }
                Fx.sphere(core, 4.0 * grow, 200, t.primary(), 2.0f);
                impact(c, mid, 3.0);
                c.sound(center, Sound.ENTITY_GENERIC_EXPLODE, 2.5f, 0.5f);
                c.sound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.5f, 0.6f);
                c.sound(center, Sound.ENTITY_WITHER_BREAK_BLOCK, 2f, 0.5f);
                for (LivingEntity e : c.enemies(mid, r * 1.2)) {
                    if (c.hit(e, s.finaleDamage())) e.setVelocity(outward(center, e).multiply(1.8).setY(0.9));
                }
                Bukkit.getScheduler().runTaskLater(plugin, () -> echo(), 14L);
            }

            /** The echo: the void snaps shut a moment later in a second blast, with lightning all around the edge. */
            void echo() {
                Location mid = center.clone().add(0, 1, 0);
                d().voidHole(mid, t, (float) (r * 0.45), 18);
                d().flash(mid, Color.WHITE, (float) r, 10);
                d().shockwave(mid, t, 0.4, r * 1.5, c.n(30), 12, 0.4f);
                Fx.expandingRing(plugin, center.clone().add(0, 0.3, 0), r * 1.4, 12, t.primary(), t.accent());
                int bolts = 16;
                for (int i = 0; i < bolts; i++) {
                    double a = i * TAU / bolts;
                    Location g = ground(center.clone().add(Math.cos(a) * r * 0.9, 3, Math.sin(a) * r * 0.9), 8);
                    d().strike(g, Displays.VOID_BLACK, t.primary(), 0.8f, 26, 10);
                    Fx.bolt(g.clone().add(0, 20, 0), g, t.accent(), 1.2f, 0.7);
                }
                c.sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2.5f, 0.5f);
                c.sound(center, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.7f);
                for (LivingEntity e : c.enemies(mid, r)) {
                    if (c.hit(e, s.finaleDamage(), false)) e.setVelocity(outward(center, e).multiply(1.2).setY(0.6));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                 JUDGEMENT (StrikeDown's ultimate: Wrath of Heaven)
    // =====================================================================================

    private boolean judgement(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(4, s.radius());
        int dur = Math.max(1, s.duration());
        int charge = 30;
        int total = charge + dur + 20;
        Location center = ground(p.getLocation(), 6);
        center.setYaw(0f);
        center.setPitch(0f);
        Location sky = center.clone().add(0, 12, 0);
        Location heaven = center.clone().add(0, 22, 0);
        // the ability's range is how far the meteors reach: every enemy player within it gets hit
        double meteorRange = s.range() > 0 ? s.range() : 100;

        // rise up into the storm
        p.setVelocity(new Vector(0, 1.15, 0));
        floatDown(p, total + 40);
        c.sound(center, t.cast(), 2f, 0.5f);
        c.sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2f, 0.6f);
        c.sound(center, Sound.BLOCK_BEACON_ACTIVATE, 1.5f, 0.5f);

        // three sigils and a ring of runes on the ground, a crown of runes where the storm gathers
        d().floor(center.clone().add(0, 0.05, 0), t.secondary(), 80, (float) (r * 2.2), total);
        d().floor(center.clone().add(0, 0.07, 0), t.primary(), 70, (float) (r * 1.4), total);
        d().floor(center.clone().add(0, 0.09, 0), t.accent(), 90, (float) (r * 0.5), total);
        d().runeCircle(center.clone().add(0, 0.6, 0), t, r * 0.95, 16, total, 2.4f, 0);
        d().runeCircle(sky.clone(), t, r * 0.6, 12, total, 2.6f, 0);
        d().pillar(center, t.accent(), 230, 0.4f, 12f, charge, total);

        // Void's black hole and Eclipse's black sun: round black discs ringed in light, circling each other
        Color dark = Color.fromRGB(0x050505);
        TextDisplay hole = d().roundOrb(heaven, dark, 0.1f, 255, 0);
        TextDisplay holeRim = d().roundRing(heaven, Color.fromRGB(0xB77DFF), 0.1f, 255, 0);
        TextDisplay sun = d().roundOrb(heaven, dark, 0.1f, 255, 0);
        TextDisplay corona = d().roundRing(heaven, Color.fromRGB(0xFF8A1F), 0.1f, 255, 0);
        TextDisplay coronaGlow = d().roundRing(heaven, Color.fromRGB(0xFFE3A3), 0.1f, 140, 0);
        List<TextDisplay> bodies = List.of(hole, holeRim, sun, corona, coronaGlow);
        for (TextDisplay b : bodies) b.setTeleportDuration(2);
        d().animate(hole, Displays.roundTf(40f), charge, 2);
        d().animate(holeRim, Displays.roundTf(30f), charge, 2);
        d().animate(sun, Displays.roundTf(40f), charge, 2);
        d().animate(corona, Displays.roundTf(30f), charge, 2);
        d().animate(coronaGlow, Displays.roundTf(37f), charge + 6, 2);

        // the darkness of totality falls on everyone near the storm (a potion effect: only while abilities give them)
        if (plugin.powers().abilityPotionsOn()) {
            for (LivingEntity e : c.enemies(center.clone().add(0, 1, 0), r * 1.5)) {
                e.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, total, 0, false, false, true));
            }
        }

        new BukkitRunnable() {
            int tick = 0;
            int strikes = 0;

            @Override
            public void run() {
                tick++;
                if (tick % 2 == 0) moveBodies();
                // the storm eye turning in the sky above the circle on the ground
                if (tick % 3 == 0) {
                    Fx.ring(sky, Fx.up(), r * 0.8, (int) (r * 8), tick * 0.04, t.primary(), 1.6f);
                    Fx.ring(sky, Fx.up(), r * 0.45, (int) (r * 5), -tick * 0.06, t.accent(), 1.3f);
                    Fx.star(sky, Fx.up(), r * 0.45, 6, tick * 0.03, t.secondary(), 1.2f);
                    Location gc = center.clone().add(0, 0.15, 0);
                    Fx.ring(gc, Fx.up(), r, (int) (r * 9), -tick * 0.02, t.primary(), 1.4f);
                    Fx.star(gc, Fx.up(), r * 0.7, 6, tick * 0.02, t.accent(), 1.1f);
                }

                if (tick <= charge) {
                    // the storm gathers: light streams up from the edge into the sky
                    for (int i = 0; i < c.n(2); i++) {
                        double a = rnd().nextDouble(TAU);
                        Location edge = center.clone().add(Math.cos(a) * r, 0.4, Math.sin(a) * r);
                        d().spark(edge, sky, i % 2 == 0 ? t.accent() : t.primary(), 235, 0.3f, 10);
                    }
                    if (tick % 5 == 0) c.sound(center, t.cast(), 1.4f, 0.5f + tick / (float) charge);
                    return;
                }

                int t2 = tick - charge;
                if (t2 <= dur) {
                    pull();
                    if (t2 % 4 == 0) strike();
                    if (t2 % 12 == 0) verdict(t2 % 24 == 0);
                    if (t2 % 6 == 0) Fx.bolt(hole.getLocation(), sun.getLocation(), t.accent(), 1.2f, 0.9);
                    if (t2 == 10 || t2 == 45 || t2 == 80) meteorWave();
                    if (t2 % 20 == 0) c.sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.6f, 0.6f + t2 / (float) dur);
                    return;
                }
                if (t2 >= dur + 8) {
                    cancel();
                    finale();
                }
            }

            /** One bolt: every other one hunts an enemy inside, the rest land anywhere in the circle. */
            void strike() {
                strikes++;
                ThreadLocalRandom rand = rnd();
                Location target;
                List<LivingEntity> inside = c.enemies(center.clone().add(0, 1, 0), r);
                if (strikes % 2 == 0 && !inside.isEmpty()) {
                    target = inside.get(rand.nextInt(inside.size())).getLocation();
                } else {
                    double a = rand.nextDouble(TAU), rr = r * Math.sqrt(rand.nextDouble());
                    target = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                }
                Location g = ground(target.clone().add(0, 3, 0), 8);
                d().strike(g, t.primary(), t.accent(), 0.8f, 20, 7);
                Fx.bolt((strikes % 2 == 0 ? hole : sun).getLocation(), g, t.accent(), 1.3f, 0.8);
                Location hitAt = g.clone().add(0, 0.6, 0);
                impact(c, hitAt, 1.0);
                for (LivingEntity e : c.enemies(hitAt, 2.8)) c.hit(e, s.damage(), false);
            }

            /** Every enemy inside the circle is struck down at once. */
            void verdict(boolean withStatus) {
                for (LivingEntity e : c.enemies(center.clone().add(0, 1, 0), r)) {
                    Location at = e.getLocation();
                    Vector down = at.toVector().subtract(sky.toVector());
                    d().beam(sky, down, down.length(), t.primary(), 130, 0.55f, 6);
                    d().beam(sky, down, down.length(), t.accent(), 245, 0.16f, 7);
                    d().flash(Combat.center(e), t.accent(), 1.8f, 5);
                    c.hit(e, s.damage(), withStatus);
                }
                c.sound(sky, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 2f, 0.8f);
            }

            /** The black hole and the black sun circle each other, then spiral together before the finale. */
            void moveBodies() {
                int end = charge + dur;
                double sep = tick < end - 20 ? 7.0 : Math.max(0.0, 7.0 * (end + 6 - tick) / 26.0);
                double a = tick * 0.06;
                Location holeAt = heaven.clone().add(Math.cos(a) * sep, Math.sin(a * 2) * 0.8, Math.sin(a) * sep);
                Location sunAt = heaven.clone().add(-Math.cos(a) * sep, -Math.sin(a * 2) * 0.8, -Math.sin(a) * sep);
                if (hole.isValid()) hole.teleport(holeAt);
                if (holeRim.isValid()) holeRim.teleport(holeAt);
                if (sun.isValid()) sun.teleport(sunAt);
                if (corona.isValid()) corona.teleport(sunAt);
                if (coronaGlow.isValid()) coronaGlow.teleport(sunAt);
            }

            /** Like Void's Event Horizon, the storm drags everyone near it toward the middle. */
            void pull() {
                for (LivingEntity e : c.enemies(center.clone().add(0, 1, 0), r * 1.5)) {
                    Vector to = center.toVector().subtract(e.getLocation().toVector());
                    to.setY(0);
                    double dist = to.length();
                    if (dist < 2) continue;
                    e.setVelocity(e.getVelocity().multiply(0.85).add(to.multiply(0.06 / dist)));
                }
            }

            /** Meteors fall on every enemy player within meteor range (the 40 closest) and around the storm. */
            void meteorWave() {
                double range2 = meteorRange * meteorRange;
                List<Player> targets = new ArrayList<>();
                for (Player other : center.getWorld().getPlayers()) {
                    if (other.equals(p) || other.getLocation().distanceSquared(center) > range2) continue;
                    if (!plugin.combat().canHit(p, other)) continue;
                    targets.add(other);
                }
                targets.sort(Comparator.comparingDouble(o -> o.getLocation().distanceSquared(center)));
                for (int i = 0; i < Math.min(40, targets.size()); i++) {
                    Player target = targets.get(i);
                    if (target.getLocation().distanceSquared(center) > r * r * 4) {
                        target.sendActionBar(Component.text("☄ Meteors are falling from the sky!", t.text()));
                    }
                    meteor(target.getLocation(), rnd().nextInt(14));
                }
                for (int i = 0; i < Math.min(10, c.n(2)); i++) {
                    double a = rnd().nextDouble(TAU), rr = r * 1.4 * Math.sqrt(rnd().nextDouble());
                    meteor(center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr), rnd().nextInt(14));
                }
            }

            /** One meteor: picks where it lands now, then falls out of the sky a moment later. */
            void meteor(Location target, int delay) {
                Location landing = ground(target.clone().add(0, 2, 0), 12);
                double side = rnd().nextDouble(TAU);
                Location start = landing.clone().add(Math.cos(side) * 14, 42, Math.sin(side) * 14);
                Bukkit.getScheduler().runTaskLater(plugin, () -> fall(start, landing), 1L + delay);
            }

            /** A burning round rock that falls in a straight line, leaving fire behind, then explodes. */
            void fall(Location start, Location end) {
                int ticks = 22;
                TextDisplay rock = d().roundOrb(start, t.accent(), 9f, 255, ticks + 4);
                TextDisplay glow = d().roundRing(start, t.primary(), 9f, 200, ticks + 4);
                rock.setTeleportDuration(1);
                glow.setTeleportDuration(1);
                c.sound(end, Sound.ENTITY_BLAZE_SHOOT, 2f, 0.5f);
                Vector path = end.toVector().subtract(start.toVector());
                new BukkitRunnable() {
                    int k = 0;

                    @Override
                    public void run() {
                        k++;
                        Location at = start.clone().add(path.clone().multiply(Math.min(1.0, k / (double) ticks)));
                        if (rock.isValid()) rock.teleport(at);
                        if (glow.isValid()) glow.teleport(at);
                        d().sprite(at, k % 2 == 0 ? t.primary() : t.secondary(), 200, 1.1f, 10);
                        if (k % 3 == 0) {
                            d().sprite(at.clone().add(rnd().nextDouble(-0.8, 0.8), 1.2, rnd().nextDouble(-0.8, 0.8)), t.accent(), 220, 0.6f, 8);
                        }
                        if (k >= ticks) {
                            cancel();
                            d().remove(rock);
                            d().remove(glow);
                            meteorImpact(end);
                        }
                    }
                }.runTaskTimer(plugin, 1L, 1L);
            }

            /** Where a meteor lands: a fireball blast that burns and throws back everyone close by. */
            void meteorImpact(Location at) {
                Location mid = at.clone().add(0, 0.8, 0);
                d().flash(mid, Color.WHITE, 6f, 8);
                d().flash(mid, t.accent(), 9f, 10);
                d().shockwave(mid, t, 0.5, 7, 28, 10, 0.4f);
                d().burst(mid, t, 18, 5, 12);
                d().floor(at.clone().add(0, 0.05, 0), t.secondary(), 150, 8f, 40);
                d().pillar(at, t.accent(), 200, 1.4f, 16f, 2, 12);
                Fx.sphere(mid, 2.2, 60, t.accent(), 1.6f);
                c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 2.5f, 0.6f);
                c.sound(at, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 2f, 0.7f);
                for (LivingEntity e : c.enemies(mid, 5)) {
                    if (c.hit(e, s.damage(), false)) e.setVelocity(outward(at, e).multiply(1.1).setY(0.7));
                }
            }

            /** The final verdict: the black hole and the black sun collide in one colossal bolt and blast. */
            void finale() {
                for (TextDisplay b : bodies) d().remove(b);
                d().flash(heaven, Color.WHITE, (float) (r * 2.2), 14);
                d().burst(heaven, t, c.n(30), r * 0.8, 16);
                Fx.sphere(heaven, 5.0, 160, t.accent(), 2.2f);
                Location mid = center.clone().add(0, 1, 0);
                d().pillar(center, t.primary(), 130, (float) (r * 0.7), 70f, 3, 26);
                d().pillar(center, Color.WHITE, 245, 1.8f, 72f, 2, 22);
                d().flash(mid, Color.WHITE, (float) (r * 1.6), 12);
                d().flash(sky, t.accent(), (float) (r * 1.2), 10);
                for (int wave = 0; wave < 3; wave++) {
                    final int w = wave;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        d().shockwave(mid.clone().add(0, w * 1.2, 0), t, 0.5, r * (1.2 + w * 0.3), c.n(36), 12 + w * 2, 0.45f);
                        Fx.expandingRing(plugin, center.clone().add(0, 0.2 + w, 0), r * (1.2 + w * 0.3), 12, t.accent(), t.primary());
                    }, wave * 3L);
                }
                int ring = c.n(12);
                for (int i = 0; i < ring; i++) {
                    double a = i * TAU / ring;
                    Location at = ground(center.clone().add(Math.cos(a) * r * 0.85, 2, Math.sin(a) * r * 0.85), 6);
                    d().strike(at, t.primary(), t.accent(), 0.8f, 20, 8);
                    Fx.bolt(sky, at, t.accent(), 1.2f, 0.7);
                }
                d().burst(mid, t, c.n(40), r * 0.7, 16);
                Fx.sphere(mid, 3.0, 160, t.primary(), 2.0f);
                impact(c, mid, 3.0);
                c.sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2.5f, 0.5f);
                c.sound(center, Sound.ENTITY_GENERIC_EXPLODE, 2.5f, 0.6f);
                c.sound(center, Sound.ITEM_TRIDENT_THUNDER, 2f, 0.7f);
                for (LivingEntity e : c.enemies(mid, r * 1.1)) {
                    if (c.hit(e, s.finaleDamage())) e.setVelocity(outward(center, e).multiply(1.6).setY(1.0));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                       CONE (a blast that fans out in front of you)
    // =====================================================================================

    /**
     * Everything in a cone in front of you is hit at once. range = how far the cone reaches, radius = how wide it is at
     * its far end (blocks from its middle to its edge). Enemies behind a wall are safe.
     */
    private boolean cone(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double range = Math.max(1, s.range());
        double width = Math.max(0, s.radius());
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Location start = eye.clone().add(dir.clone().multiply(0.6)).add(0, -0.3, 0);
        Location far = eye.clone().add(dir.clone().multiply(range));
        Vector[] basis = Fx.basis(dir);

        c.sound(eye, t.cast(), 1.4f, 1.0f);
        c.sound(eye, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f);
        d().flash(start, t.accent(), 1.8f, 5);
        d().burst(start, t, c.n(10), 1.2, 7);

        // streams of light fan out from your hands to the far edge of the cone (each is 4 light panels, so not too many)
        int streams = Math.min(12, c.n(5));
        for (int i = 0; i < streams; i++) {
            double a = i * TAU / streams + rnd().nextDouble(0.3);
            Location end = Fx.around(far, basis, a, width * (0.4 + 0.6 * rnd().nextDouble()));
            Vector span = end.toVector().subtract(start.toVector());
            double len = span.length();
            if (len < 0.2) continue;
            Color col = i2c(t, a);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                d().beam(start.clone(), span, len, col, 150, 0.15f, 7);
                d().spark(start.clone(), end, t.accent(), 230, 0.3f, 6);
            }, 1L + i % 3);
        }
        // rings of light where the cone widens and where it ends
        Fx.ring(eye.clone().add(dir.clone().multiply(range * 0.5)), dir, Math.max(0.4, width * 0.5), 12, 0.3, t.secondary(), 1.0f);
        Fx.ring(far, dir, Math.max(0.6, width), Math.max(12, (int) (width * 8)), 0, t.primary(), 1.2f);

        // everyone inside the cone (and in sight) is hit once
        Set<UUID> hit = new HashSet<>();
        for (LivingEntity e : c.enemies(eye, range + 1)) {
            Vector to = Combat.center(e).toVector().subtract(eye.toVector());
            double along = to.dot(dir);
            if (along <= 0 || along > range + e.getWidth() / 2) continue;
            double off = to.clone().subtract(dir.clone().multiply(along)).length();
            if (off > width * (along / range) + e.getWidth() / 2 + 0.6) continue;
            if (!p.hasLineOfSight(e) || !hit.add(e.getUniqueId())) continue;
            Location ctr = Combat.center(e);
            if (!c.hit(e, s.damage())) continue;
            d().burst(ctr, t, 6, 1.0, 7);
            if (s.status() != Status.PULL) {
                Vector push = dir.clone().setY(0);
                if (push.lengthSquared() > 1e-4) push.normalize().multiply(0.55);
                Vector v = e.getVelocity().add(push);
                v.setY(Math.max(v.getY(), 0.25));
                e.setVelocity(v);
            }
        }
        return true;
    }

    // =====================================================================================
    //                   TORNADO (a whirlwind that travels along the ground)
    // =====================================================================================

    /**
     * A whirlwind starts in front of you and travels range blocks the way you look over its duration (range 0 = it stays
     * where it starts). It drags nearby enemies in, and every half second it hits everyone within radius and throws them
     * up and around.
     */
    private boolean tornado(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(0.5, s.radius());
        int dur = Math.max(1, s.duration());
        Vector dir = flatDir(p.getLocation());
        double step = Math.max(0, s.range()) / dur;
        double height = 3.0 + r * 0.8;
        Location start = ground(p.getLocation().add(dir.clone().multiply(1.5)).add(0, 1.0, 0), 6);
        start.setYaw(0f);
        start.setPitch(0f);

        c.sound(start, t.cast(), 1.4f, 0.8f);
        c.sound(start, Sound.ITEM_TRIDENT_RIPTIDE_1, 1.2f, 0.7f);
        d().shockwave(start.clone().add(0, 0.3, 0), t, 0.3, r * 1.2, c.n(14), 7, 0.24f);
        d().flash(start.clone().add(0, 1, 0), t.accent(), 2f, 6);

        new BukkitRunnable() {
            int tick = 0;
            Location at = start.clone();

            @Override
            public void run() {
                tick++;
                if (tick > dur) {
                    cancel();
                    dissipate();
                    return;
                }
                if (step > 0) {
                    Location probe = at.clone().add(dir.clone().multiply(step));
                    Location next = ground(probe.clone().add(0, 1.2, 0), 8);
                    // it follows the ground up and down; over a deeper drop it keeps its height instead of climbing
                    if (next.clone().add(0, -0.05, 0).getBlock().isPassable()) next = probe;
                    next.setYaw(0f);
                    next.setPitch(0f);
                    at = next;
                }
                double spin = tick * 0.5;
                // the funnel: rings of light that widen as they rise, turning fast
                if (tick % 2 == 0) {
                    for (int k = 0; k < 4; k++) {
                        double y = 0.2 + k * height / 4.0;
                        double rr = r * (0.3 + 0.7 * k / 3.0);
                        Fx.ring(at.clone().add(0, y, 0), Fx.up(), rr, 6 + k * 3, spin + k * 0.7,
                                k % 2 == 0 ? t.primary() : t.secondary(), 0.9f);
                    }
                }
                // streaks of wind whipping around it
                if (tick % 3 == 0) {
                    for (int i = 0; i < 3; i++) {
                        double a = spin * 2 + i * TAU / 3;
                        double y = rnd().nextDouble() * height;
                        double rr = r * (0.4 + 0.6 * y / height);
                        Location from = at.clone().add(Math.cos(a) * rr, y, Math.sin(a) * rr);
                        Location to = at.clone().add(Math.cos(a + 1.2) * rr, y + 0.5, Math.sin(a + 1.2) * rr);
                        d().spark(from, to, i == 0 ? t.accent() : t.primary(), 220, 0.2f, 5);
                    }
                }
                // it drags everyone nearby toward its heart
                Location heart = at.clone().add(0, 1, 0);
                if (tick % 2 == 0) {
                    for (LivingEntity e : c.enemies(heart, r * 1.8)) {
                        Vector in = at.toVector().subtract(e.getLocation().toVector());
                        in.setY(0);
                        double dist = in.length();
                        if (dist < 0.6) continue;
                        Vector side = new Vector(-in.getZ(), 0, in.getX()).multiply(0.1 / dist);
                        Vector pull = in.multiply(0.14 / dist).add(side);
                        e.setVelocity(e.getVelocity().multiply(0.8).add(pull));
                    }
                }
                // every half second everyone inside is hit and thrown up and around
                if (tick % 10 == 0) {
                    d().shockwave(at.clone().add(0, 0.3, 0), t, 0.3, r, c.n(10), 6, 0.22f);
                    d().floor(at.clone().add(0, 0.05, 0), t.secondary(), 90, (float) (r * 1.5), 10);
                    c.sound(at, t.impact(), 0.8f, 1.3f);
                    for (LivingEntity e : c.enemies(heart, r)) {
                        if (!c.hit(e, s.damage(), tick == 10 || tick % 30 == 0)) continue;
                        if (s.status() == Status.PULL) continue;
                        Vector around = outward(at, e);
                        Vector swirl = new Vector(-around.getZ(), 0, around.getX()).multiply(0.4);
                        if (step > 0) swirl.add(dir.clone().multiply(0.3));
                        e.setVelocity(swirl.setY(0.55));
                    }
                }
                if (tick % 20 == 0) c.sound(at, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.7f, 1.4f);
            }

            void dissipate() {
                Location mid = at.clone().add(0, 1.2, 0);
                d().burst(mid, t, c.n(14), r, 10);
                d().shockwave(at.clone().add(0, 0.3, 0), t, 0.3, r * 1.3, c.n(16), 8, 0.24f);
                Fx.expandingRing(plugin, at.clone().add(0, 0.1, 0), r * 1.3, 8, t.primary(), t.secondary());
                c.sound(at, Sound.ENTITY_PHANTOM_FLAP, 1f, 0.6f);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //              METEOR (1.29.0: a warning on the ground, then one huge impact)
    // =====================================================================================

    /**
     * A circle of light marks the spot you look at (up to range blocks away) and closes in for duration ticks, then a
     * meteor made of the power's own orb crashes down on it: everyone within radius is hit once and thrown back.
     */
    private boolean meteorStrike(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(1.5, s.radius());
        int delay = Math.max(1, s.duration());
        boolean big = c.ultimate() || c.power().topTier();
        Location g = ground(targetPoint(p, s.range()), 16);
        g.setYaw(0f);
        g.setPitch(0f);
        Location mid = g.clone().add(0, 1, 0);
        // the meteor shows up this many ticks before it lands and falls from high above, a little to one side
        int fall = Math.min(10, delay);
        double side = rnd().nextDouble(TAU);
        Location sky = g.clone().add(Math.cos(side) * 7, big ? 30 : 22, Math.sin(side) * 7);
        float size = big ? 2.6f : 1.5f;

        c.sound(p.getEyeLocation(), t.cast(), 1.3f, 0.6f);
        c.sound(g, Sound.BLOCK_BEACON_ACTIVATE, 1.4f, 0.5f);
        d().floor(g.clone().add(0, 0.05, 0), t.secondary(), 80, (float) (r * 2.0), delay + 6);
        d().runeCircle(g.clone().add(0, 0.3, 0), t, r * 0.85, big ? 10 : 6, delay + 4, big ? 1.8f : 1.3f, 0);

        new BukkitRunnable() {
            int tick = 0;
            int fallingSince = -1;
            ItemDisplay rock = null;
            TextDisplay glow = null;

            @Override
            public void run() {
                tick++;
                if (tick % 3 == 0) {
                    // the warning: a ring that closes in on the spot, and the edge of the blast
                    double k = Math.max(0, 1.0 - tick / (double) delay);
                    Location gc = g.clone().add(0, 0.1, 0);
                    Fx.ring(gc, Fx.up(), r * (0.2 + 0.8 * k), Math.max(12, (int) (r * 5)), tick * 0.12, t.accent(), 1.0f);
                    Fx.ring(gc, Fx.up(), r, Math.max(16, (int) (r * 6)), -tick * 0.04, t.primary(), 0.9f);
                }
                if (tick % 10 == 0) c.sound(g, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.9f, 0.5f + tick / (float) delay);
                if (fallingSince < 0 && tick >= delay - fall) {
                    // the meteor appears in the sky and falls onto the spot
                    fallingSince = tick;
                    rock = d().orb(sky, c.power(), size, fall + 8);
                    glow = d().quad(sky, t.primary(), 120,
                            Displays.quadTf(new Quaternionf().rotationZ(DIAMOND), size * 1.8f, size * 1.8f, new Vector3f()),
                            Display.Billboard.CENTER, fall + 8);
                    d().spin(rock, Displays.randomRot(), size, Math.max(1, fall));
                    d().glide(rock, mid, Math.max(1, fall), 1);
                    d().glide(glow, mid, Math.max(1, fall), 1);
                    d().spark(sky, mid, t.secondary(), 210, big ? 0.6f : 0.35f, fall + 2);
                    c.sound(sky, Sound.ENTITY_BLAZE_SHOOT, 1.6f, 0.5f);
                }
                if (fallingSince >= 0 && tick % 2 == 0) {
                    // a burning trail behind it (worked out here: the display itself only moves on the players' screens)
                    double k = Math.min(1.0, (tick - fallingSince) / (double) Math.max(1, fall));
                    Location at = sky.clone().add(mid.toVector().subtract(sky.toVector()).multiply(k));
                    d().sprite(at, tick % 4 == 0 ? t.accent() : t.primary(), 220, size * 0.6f, 8);
                    if (big) Fx.fade(at, t.primary(), t.secondary(), 1.6f, 4, 0.6);
                }
                if (tick >= delay) {
                    cancel();
                    land();
                }
            }

            void land() {
                if (rock != null) d().remove(rock);
                if (glow != null) d().remove(glow);
                impact(c, mid, big ? 3.0 : 1.8);
                d().flash(mid, Color.WHITE, (float) (r * 1.2), 8);
                d().shockwave(g.clone().add(0, 0.3, 0), t, 0.4, r, c.n(28), 9, 0.36f);
                d().shockwave(mid, t, 0.3, r * 0.7, c.n(16), 8, 0.28f);
                d().burst(mid, t, c.n(big ? 30 : 16), r * 0.6, 12);
                d().pillar(g, t.accent(), 230, big ? 1.2f : 0.7f, big ? 18f : 9f, 2, 12);
                Fx.expandingRing(plugin, g.clone().add(0, 0.1, 0), r, 9, t.accent(), t.primary());
                // a crater ring of light pillars bursts up a moment later
                int ring = c.n(big ? 12 : 7);
                for (int i = 0; i < ring; i++) {
                    double a = i * TAU / ring;
                    Location edge = ground(g.clone().add(Math.cos(a) * r * 0.8, 1.5, Math.sin(a) * r * 0.8), 4);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> d().pillar(edge, i2c(t, a), 210, 0.4f, 2.8f, 2, 9), 2L);
                }
                if (c.power() == Power.EREBUS) {
                    // Erebus: a black hole tears open where it lands and a pillar of nothing shoots up
                    d().voidHole(mid, t, (float) (r * 0.45), 20);
                    d().pillar(g, Displays.VOID_BLACK, 230, 1.4f, 30f, 3, 16);
                }
                c.sound(g, Sound.ENTITY_GENERIC_EXPLODE, 2f, big ? 0.5f : 0.8f);
                c.sound(g, t.impact(), 1.6f, 0.6f);
                for (LivingEntity e : c.enemies(mid, r)) {
                    if (!c.hit(e, s.damage()) || s.status() == Status.PULL) continue;
                    e.setVelocity(outward(g, e).multiply(big ? 1.3 : 0.9).setY(0.6));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //           FIELD (1.29.0: a zone on the ground that hurts everyone standing in it)
    // =====================================================================================

    /**
     * A glowing zone on the ground: on the spot you look at (range blocks away), or with range 0 around you, following
     * you. Every half second everyone standing in it (radius) is hit. Unlike a prison it holds nobody: they can walk out.
     */
    private boolean field(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(1, s.radius());
        int dur = Math.max(1, s.duration());
        boolean big = c.ultimate() || c.power().topTier();
        Location fixed = s.range() > 0 ? ground(targetPoint(p, s.range()), 12) : null;
        if (fixed != null) {
            fixed.setYaw(0f);
            fixed.setPitch(0f);
        }
        Location start = fixed != null ? fixed.clone() : p.getLocation();
        c.sound(start, t.cast(), 1.4f, 0.7f);
        c.sound(start, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 0.8f);
        Fx.expandingRing(plugin, start.clone().add(0, 0.1, 0), r, 10, t.primary(), t.secondary());
        d().shockwave(start.clone().add(0, 0.3, 0), t, 0.3, r, c.n(18), 8, 0.24f);
        if (fixed != null) d().runeCircle(fixed.clone().add(0, 0.25, 0), t, r * 0.75, big ? 8 : 6, dur + 6, 1.4f, 0);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                boolean gone = fixed == null && (!p.isOnline() || p.isDead());
                if (tick > dur || gone) {
                    cancel();
                    if (!gone) {
                        Location end = fixed != null ? fixed : p.getLocation();
                        d().shockwave(end.clone().add(0, 0.3, 0), t, r, 0.3, c.n(16), 8, 0.22f);
                        c.sound(end, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.9f, 1.2f);
                    }
                    return;
                }
                Location base = fixed != null ? fixed.clone() : ground(p.getLocation(), 4);
                base.setYaw(0f);
                base.setPitch(0f);
                if (tick % 4 == 0) {
                    Location gc = base.clone().add(0, 0.12, 0);
                    Fx.ring(gc, Fx.up(), r, Math.max(16, (int) (r * 6)), tick * 0.03, t.primary(), 1.0f);
                    Fx.ring(gc, Fx.up(), r * 0.6, Math.max(10, (int) (r * 4)), -tick * 0.05, t.secondary(), 0.9f);
                    if (big) Fx.star(gc, Fx.up(), r * 0.6, 6, tick * 0.02, t.accent(), 0.9f);
                }
                if (tick % 3 == 0) {
                    // motes rise out of the ground everywhere inside it
                    int motes = c.n(big ? 3 : 2);
                    for (int i = 0; i < motes; i++) {
                        double a = rnd().nextDouble(TAU), rr = r * Math.sqrt(rnd().nextDouble());
                        Location from = base.clone().add(Math.cos(a) * rr, 0.1, Math.sin(a) * rr);
                        d().spark(from, from.clone().add(0, 1.2 + rnd().nextDouble(), 0), i % 2 == 0 ? t.accent() : t.primary(),
                                210, 0.16f, 10);
                    }
                }
                if (tick % 10 == 0) {
                    d().floor(base.clone().add(0, 0.05, 0), t.secondary(), 85, (float) (r * 2.0), 12);
                    c.sound(base, t.impact(), 0.6f, 0.8f);
                    boolean status = tick == 10 || tick % 30 == 0 || s.status() == Status.LIFESTEAL;
                    for (LivingEntity e : c.enemies(base.clone().add(0, 1, 0), r)) {
                        if (Math.abs(e.getLocation().getY() - base.getY()) > 3) continue;
                        if (c.hit(e, s.damage(), status)) d().burst(Combat.center(e), t, 4, 0.8, 6);
                    }
                    if (c.power() == Power.EREBUS && tick % 20 == 0) d().voidHole(base.clone().add(0, 1.2, 0), t, 1.2f, 12);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //      BARRIER (1.29.0: a shell of light around you: less damage, enemies thrown off)
    // =====================================================================================

    /**
     * A shell of light surrounds you for duration ticks. You get Resistance (effects.barrier-resistance-level), enemies
     * who come within radius are thrown back off it and hit (once every half second at most), and projectiles that
     * aren't yours bounce off it.
     */
    private boolean barrier(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(1.5, s.radius());
        int dur = Math.max(1, s.duration());
        boolean big = c.ultimate() || c.power().topTier();
        int resist = plugin.getConfig().getInt("effects.barrier-resistance-level", 2);
        buff(p, PotionEffectType.RESISTANCE, resist, dur);
        // the same share off ability damage too (that goes through every other Resistance)
        plugin.combat().shield(p, resist, dur);
        Location mid0 = p.getLocation().add(0, 1, 0);
        c.sound(mid0, t.cast(), 1.3f, 1.0f);
        c.sound(mid0, Sound.ITEM_SHIELD_BLOCK, 1.2f, 0.8f);
        c.sound(mid0, Sound.BLOCK_BEACON_POWER_SELECT, 0.9f, 1.5f);
        d().shockwave(mid0, t, 0.3, r, c.n(20), 7, 0.26f);
        d().flash(mid0, t.accent(), (float) (r * 0.9), 6);

        // the shell: a round ring and a soft glow that stay around you
        TextDisplay shell = d().roundRing(mid0, t.primary(), 0.2f, 200, dur + 8);
        d().animate(shell, Displays.roundTf((float) (r * 6.5)), 6, 1);
        TextDisplay core = d().roundOrb(mid0, t.secondary(), 0.2f, 90, dur + 8);
        d().animate(core, Displays.roundTf((float) (r * 5.5)), 6, 1);
        List<Display> parts = List.of(shell, core);
        for (Display part : parts) part.setTeleportDuration(2);
        if (c.power() == Power.EREBUS) d().voidHole(mid0.clone().add(0, 1.6, 0), t, 1.2f, 14);

        Map<UUID, Integer> lastHit = new HashMap<>();
        Set<UUID> bounced = new HashSet<>();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > dur || !p.isOnline() || p.isDead()) {
                    cancel();
                    for (Display part : parts) d().animate(part, Displays.roundTf(0.1f), 4, 1);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> parts.forEach(x -> d().remove(x)), 6L);
                    if (p.isOnline() && !p.isDead()) {
                        Location m = p.getLocation().add(0, 1, 0);
                        d().burst(m, t, c.n(12), r, 9);
                        c.sound(m, Sound.BLOCK_GLASS_BREAK, 1f, 1.4f);
                    }
                    return;
                }
                Location mid = p.getLocation().add(0, 1, 0);
                if (tick % 2 == 0) {
                    for (Display part : parts) {
                        if (part.isValid()) part.teleport(mid);
                    }
                    double spin = tick * 0.25;
                    Fx.ring(mid, new Vector(Math.sin(spin) * 0.4, 1, Math.cos(spin) * 0.4), r, Math.max(14, (int) (r * 7)),
                            spin, t.accent(), 0.9f);
                    if (big) {
                        Fx.ring(mid, new Vector(Math.cos(spin) * 0.6, 0.4, Math.sin(spin) * 0.6), r * 0.9,
                                Math.max(12, (int) (r * 6)), -spin, t.primary(), 0.8f);
                    }
                }
                // enemies who touch it are thrown back off it and hurt
                for (LivingEntity e : c.enemies(mid, r)) {
                    e.setVelocity(outward(p.getLocation(), e).multiply(big ? 1.1 : 0.85).setY(0.35));
                    Integer last = lastHit.get(e.getUniqueId());
                    if (last != null && tick - last < 10) continue;
                    lastHit.put(e.getUniqueId(), tick);
                    Location ctr = Combat.center(e);
                    if (c.hit(e, s.damage())) {
                        d().flash(ctr, t.accent(), 1.4f, 5);
                        d().burst(ctr, t, 6, 1.0, 7);
                        c.sound(ctr, t.impact(), 1f, 1.3f);
                    }
                }
                // arrows and other projectiles that aren't yours bounce off it
                if (mid.getWorld() == null) return;
                double reach = (r + 0.5) * (r + 0.5);
                for (Entity en : mid.getWorld().getNearbyEntities(mid, r + 1, r + 1, r + 1)) {
                    if (!(en instanceof Projectile proj) || bounced.contains(en.getUniqueId())) continue;
                    if (proj.getShooter() instanceof Player shooter && shooter.equals(p)) continue;
                    if (en.getLocation().distanceSquared(mid) > reach) continue;
                    Vector v = proj.getVelocity();
                    if (v.lengthSquared() < 0.04) continue;
                    bounced.add(en.getUniqueId());
                    Vector normal = en.getLocation().toVector().subtract(mid.toVector());
                    if (normal.lengthSquared() < 1e-4) normal = v.clone().multiply(-1);
                    normal.normalize();
                    double into = v.dot(normal);
                    if (into < 0) proj.setVelocity(v.clone().subtract(normal.clone().multiply(2 * into)).multiply(0.8));
                    d().flash(en.getLocation(), t.accent(), 1.2f, 4);
                    c.sound(en.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1.3f);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    // =====================================================================================
    //                 HOOK (1.29.0: yank the enemy you look at to your feet)
    // =====================================================================================

    /** A hook flies at the enemy you look at (up to range blocks, aimed as wide as radius), hits them and yanks them to you. */
    private boolean hook(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        LivingEntity target = aimed(p, s.range(), Math.max(0.6, s.radius()));
        if (target == null) return c.miss("no target in sight");
        Location eye = p.getEyeLocation();
        Location hand = eye.clone().add(eye.getDirection().multiply(0.7)).subtract(0, 0.35, 0);
        Location at = Combat.center(target);
        Vector span = at.toVector().subtract(hand.toVector());
        double len = span.length();
        c.sound(hand, t.cast(), 1.2f, 1.3f);
        c.sound(hand, Sound.ENTITY_FISHING_BOBBER_THROW, 1.4f, 0.7f);
        if (len > 0.2) {
            // the chain: a line of light out to them
            d().beam(hand, span, len, t.primary(), 120, 0.2f, 8);
            d().beam(hand, span, len, t.accent(), 240, 0.07f, 9);
            Fx.line(hand, at, 0.5, t.secondary(), 0.8f);
        }
        d().spark(hand, at, t.accent(), 240, 0.4f, 3);
        long arrive = Math.max(1, Math.min(6, Math.round(len / 6.0)));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!target.isValid() || target.isDead() || !p.isOnline() || p.isDead()) return;
            if (!target.getWorld().equals(p.getWorld())) return;
            Location ctr = Combat.center(target);
            impact(c, ctr, 1.0);
            c.sound(ctr, Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1.4f, 0.6f);
            if (!c.hit(target, s.damage())) return;
            if (c.power() == Power.EREBUS) d().voidHole(ctr, t, 1.2f, 10);
            // reel them in: toward a spot just in front of you
            Location to = p.getLocation().add(flatDir(p.getLocation()).multiply(1.6));
            Vector pull = to.toVector().subtract(target.getLocation().toVector());
            double dist = pull.length();
            if (dist > 0.5 && s.status() != Status.PULL) {
                Vector v = pull.multiply(Math.min(2.4, 0.35 + dist * 0.11) / dist);
                v.setY(Math.max(0.35, v.getY() + 0.25));
                target.setVelocity(v);
            }
            // the line snaps back to your hand
            d().spark(ctr, p.getLocation().add(0, 1.1, 0), t.primary(), 230, 0.3f, 5);
        }, arrive);
        return true;
    }

    // =====================================================================================
    //                  SWAP (1.29.0: trade places with the enemy you look at)
    // =====================================================================================

    /**
     * You and the enemy you look at (up to range blocks away) trade places. They are hit, and so is everyone within
     * radius of the spot you arrive at.
     */
    private boolean swap(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        LivingEntity target = aimed(p, s.range(), 1.0);
        if (target == null) return c.miss("no target in sight");
        if (!target.getPassengers().isEmpty() || target.isInsideVehicle()
                || !p.getPassengers().isEmpty() || p.isInsideVehicle()) {
            return c.fail("Nobody can swap while riding something!");
        }
        Location mine = p.getLocation();
        Location theirs = target.getLocation();
        Location myMid = mine.clone().add(0, 1, 0);
        Location theirMid = Combat.center(target);
        // both keep looking the way they were looking
        Location toMe = mine.clone();
        toMe.setYaw(theirs.getYaw());
        toMe.setPitch(theirs.getPitch());
        Location toThem = theirs.clone();
        toThem.setYaw(mine.getYaw());
        toThem.setPitch(mine.getPitch());
        if (!target.teleport(toMe)) return c.fail("They can't be moved right now!");
        if (!p.teleport(toThem)) {
            target.teleport(theirs);
            return c.fail("You can't be moved right now!");
        }
        p.setFallDistance(0);
        target.setFallDistance(0);

        // a twisting stream of light between the two spots and a flash at both ends
        Vector span = theirMid.toVector().subtract(myMid.toVector());
        double len = span.length();
        if (len > 0.2) {
            d().beam(myMid, span, len, t.primary(), 130, 0.3f, 8);
            d().beam(myMid, span, len, t.accent(), 240, 0.09f, 9);
            Fx.helix(myMid, span.clone().normalize(), len, 0.5, Math.max(1, len / 2.5), 0, t.secondary(), 0.9f);
        }
        d().ghost(mine, t.primary(), 12);
        d().ghost(theirs, t.secondary(), 12);
        d().flash(myMid, t.accent(), 2f, 6);
        d().flash(theirMid, t.accent(), 2f, 6);
        c.sound(mine, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
        c.sound(theirs, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.3f);
        c.sound(theirs, t.cast(), 1.2f, 1.1f);
        if (c.power() == Power.EREBUS) {
            d().voidHole(myMid, t, 1.6f, 14);
            d().voidHole(theirMid, t, 1.6f, 14);
        }

        // they are hit where they land, and so is everyone around the spot you land on
        Location arrive = p.getLocation().add(0, 1, 0);
        impact(c, arrive, 1.2);
        Set<UUID> hit = new HashSet<>();
        hit.add(target.getUniqueId());
        c.hit(target, s.damage());
        double r = Math.max(0, s.radius());
        if (r > 0) {
            for (LivingEntity e : c.enemies(arrive, r)) {
                if (!hit.add(e.getUniqueId())) continue;
                if (c.hit(e, s.damage()) && s.status() != Status.PULL) e.setVelocity(outward(arrive, e).multiply(0.6).setY(0.3));
            }
        }
        return true;
    }

    // =====================================================================================
    //         VOLLEY (1.29.0: a fan of bolts, each hits the first enemy it reaches)
    // =====================================================================================

    /**
     * duration bolts fly out in a fan the way you look, range blocks far. Each one hits the first enemy it touches
     * (radius = how big a bolt is) and stops there.
     */
    private boolean volley(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        int count = Math.max(1, s.duration());
        boolean big = c.ultimate() || c.power().topTier();
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        // the fan: about 8 degrees between bolts, never wider than 100 degrees
        double spread = count == 1 ? 0 : Math.min(Math.toRadians(100), Math.toRadians(8) * (count - 1));
        double hitR = Math.max(0.4, s.radius());
        double speed = 1.4;
        int steps = Math.max(1, (int) Math.ceil(Math.max(1, s.range()) / speed));
        c.sound(eye, t.cast(), 1.3f, 1.4f);
        c.sound(eye, Sound.ENTITY_ARROW_SHOOT, 1.2f, 0.8f);
        d().flash(eye.clone().add(look.clone().multiply(0.8)), t.accent(), 1.4f, 4);

        for (int i = 0; i < count; i++) {
            double yaw = count == 1 ? 0 : -spread / 2 + spread * i / (count - 1);
            Vector dir = look.clone().rotateAroundY(yaw);
            Location pos = eye.clone().add(dir.clone().multiply(0.8)).subtract(0, 0.25, 0);
            pos.setYaw(0f);
            pos.setPitch(0f);
            Color col = i % 2 == 0 ? t.primary() : t.accent();
            new BukkitRunnable() {
                int step = 0;

                @Override
                public void run() {
                    step++;
                    if (step > steps || !pos.getBlock().isPassable()) {
                        cancel();
                        d().burst(pos, t, 3, 0.6, 5);
                        return;
                    }
                    Location prev = pos.clone();
                    pos.add(dir.clone().multiply(speed));
                    d().spark(prev, pos.clone(), col, 235, big ? 0.3f : 0.22f, 3);
                    d().sprite(pos, t.secondary(), 200, big ? 0.35f : 0.25f, 3);
                    for (LivingEntity e : c.enemies(pos, hitR + 0.6)) {
                        if (!e.getBoundingBox().expand(hitR).contains(pos.toVector())) continue;
                        cancel();
                        Location ctr = Combat.center(e);
                        d().flash(ctr, t.accent(), 1.2f, 4);
                        if (c.hit(e, s.damage()) && s.status() != Status.PULL) {
                            Vector v = e.getVelocity().add(dir.clone().setY(0).multiply(0.3));
                            v.setY(Math.max(v.getY(), 0.15));
                            e.setVelocity(v);
                        }
                        c.sound(ctr, t.impact(), 0.7f, 1.5f);
                        return;
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }
        return true;
    }

    // =====================================================================================
    //              HEX (1.29.0: a curse that hurts its target every second)
    // =====================================================================================

    /**
     * Curses the enemy you look at (an ultimate: up to five enemies in front of you). For duration ticks, every second
     * the curse hits them, and everyone within radius of them too. It ends early if they die.
     */
    private boolean hex(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        List<LivingEntity> targets = new ArrayList<>();
        if (c.ultimate()) {
            targets.addAll(coneTargets(p, s.range(), 0.86, 5));
        } else {
            LivingEntity one = aimed(p, s.range(), 1.2);
            if (one != null) targets.add(one);
        }
        if (targets.isEmpty()) return c.miss(c.ultimate() ? "no enemies in front of you" : "no target in sight");
        int dur = Math.max(1, s.duration());
        double spread = Math.max(0, s.radius());
        Location eye = p.getEyeLocation();
        c.sound(eye, t.cast(), 1.2f, 0.8f);
        c.sound(eye, Sound.ENTITY_EVOKER_PREPARE_ATTACK, 1f, 1.2f);

        for (LivingEntity target : targets) {
            Fx.bolt(eye, Combat.center(target), t.secondary(), 0.7f, 0.3);
            d().spark(eye.clone().add(eye.getDirection()), Combat.center(target), t.accent(), 230, 0.3f, 5);
            TextDisplay glyph = d().text(target.getEyeLocation().add(0, 0.9, 0),
                    Component.text(t.rune(rnd().nextInt(16)), t.text()).decoration(TextDecoration.BOLD, true),
                    2.4f, Display.Billboard.CENTER, dur + 4);
            glyph.setTeleportDuration(1);

            new BukkitRunnable() {
                int tick = 0;

                @Override
                public void run() {
                    tick++;
                    if (tick > dur || !target.isValid() || target.isDead()) {
                        cancel();
                        d().remove(glyph);
                        if (target.isValid() && !target.isDead()) d().burst(Combat.center(target), t, 8, 1.2, 8);
                        return;
                    }
                    Location ctr = Combat.center(target);
                    if (glyph.isValid()) glyph.teleport(target.getEyeLocation().add(0, 0.9, 0));
                    if (tick % 3 == 0) {
                        Fx.ring(ctr, Fx.up(), 0.9, 12, tick * 0.3, t.primary(), 0.9f);
                        Fx.ring(target.getLocation().add(0, 0.1, 0), Fx.up(), Math.max(0.8, spread), 14, -tick * 0.2,
                                t.secondary(), 0.8f);
                    }
                    if (tick % 20 == 0) {
                        // every second the curse bites: the target, and whoever stands next to them
                        d().flash(ctr, t.accent(), 1.6f, 5);
                        Fx.bolt(ctr.clone().add(0, 2.4, 0), ctr, t.accent(), 0.8f, 0.3);
                        c.sound(ctr, t.impact(), 0.9f, 0.7f);
                        if (c.power() == Power.EREBUS) d().voidHole(ctr, t, 1.0f, 10);
                        boolean status = tick == 20 || tick % 60 == 0 || s.status() == Status.LIFESTEAL;
                        c.hit(target, s.damage(), status);
                        if (spread > 0) {
                            for (LivingEntity e : c.enemies(ctr, spread)) {
                                if (e.equals(target)) continue;
                                if (c.hit(e, s.damage(), status)) d().spark(ctr, Combat.center(e), t.secondary(), 220, 0.2f, 4);
                            }
                        }
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }
        return true;
    }

    // =====================================================================================
    //   FRENZY (1.29.0: a burst around you, then you are faster, stronger and tougher)
    // =====================================================================================

    /**
     * A burst of the power's energy hits everyone within radius and throws them back. Then for duration ticks you have
     * Speed, Strength and Resistance (their levels: effects.frenzy-speed-level, -strength-level and -resistance-level)
     * and the power's light burns around you.
     */
    private boolean frenzy(Cast c) {
        Player p = c.player();
        Theme t = c.theme();
        AbilitySpec s = c.spec();
        double r = Math.max(1.5, s.radius());
        int dur = Math.max(1, s.duration());
        boolean big = c.ultimate() || c.power().topTier();
        int strength = plugin.getConfig().getInt("effects.frenzy-strength-level", 1);
        buff(p, PotionEffectType.SPEED, plugin.getConfig().getInt("effects.frenzy-speed-level", 3), dur);
        buff(p, PotionEffectType.STRENGTH, strength, dur);
        int resist = plugin.getConfig().getInt("effects.frenzy-resistance-level", 1);
        buff(p, PotionEffectType.RESISTANCE, resist, dur);
        // the same share off ability damage too (that goes through every other Resistance); without potion effects
        // (effects.potion-effects off) the shield takes it off every hit by itself
        plugin.combat().shield(p, resist, dur);
        // without potion effects there is no Strength either: their own melee hits do what it would add instead
        if (!plugin.powers().abilityPotionsOn()) plugin.combat().fury(p, strength, dur);

        Location base = p.getLocation();
        Location mid = base.clone().add(0, 1, 0);
        c.sound(mid, t.cast(), 1.6f, 0.7f);
        c.sound(mid, Sound.ENTITY_RAVAGER_ROAR, 0.9f, 1.3f);
        impact(c, mid, big ? 2.4 : 1.6);
        d().shockwave(base.clone().add(0, 0.3, 0), t, 0.4, r, c.n(26), 9, 0.34f);
        d().pillar(base, t.accent(), 230, 0.8f, big ? 24f : 10f, 3, 14);
        d().pillar(base, t.primary(), 120, 2.0f, big ? 26f : 11f, 3, 16);
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), r, 9, t.primary(), t.secondary());
        if (c.power() == Power.EREBUS) d().voidHole(mid.clone().add(0, 2.4, 0), t, 1.6f, 16);
        for (LivingEntity e : c.enemies(mid, r)) {
            if (!c.hit(e, s.damage()) || s.status() == Status.PULL) continue;
            e.setVelocity(outward(base, e).multiply(1.1).setY(0.5));
        }

        // while it lasts: rings of light over and under you and sparks streaming off you
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > dur || !p.isOnline() || p.isDead()) {
                    cancel();
                    if (p.isOnline() && !p.isDead()) {
                        d().burst(p.getLocation().add(0, 1, 0), t, c.n(10), 1.4, 8);
                        c.sound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.4f);
                    }
                    return;
                }
                Location l = p.getLocation();
                if (tick % 3 == 0) {
                    Fx.ring(l.clone().add(0, 2.2, 0), Fx.up(), 0.55, 10, tick * 0.4, t.accent(), 0.8f);
                    Fx.ring(l.clone().add(0, 0.1, 0), Fx.up(), 0.9, 12, -tick * 0.3, t.primary(), 0.8f);
                }
                if (tick % 2 == 0) {
                    d().sprite(l.clone().add(rnd().nextDouble(-0.5, 0.5), rnd().nextDouble(0.2, 1.9), rnd().nextDouble(-0.5, 0.5)),
                            tick % 4 == 0 ? t.accent() : t.secondary(), 210, 0.2f, 8);
                }
                if (big && tick % 10 == 0) Fx.column(l, 2.4, 0.7, tick * 0.3, t.primary(), t.accent(), 0.8f);
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    /**
     * Gives the caster a visible potion effect for a while: level 1 = I, 2 = II... (0 = none). Minecraft keeps a
     * stronger one they already have, and gives back a weaker one (like a passive's) when this one runs out. Only while
     * abilities give potion effects (effects.potion-effects, off by default since 1.35.0).
     */
    private void buff(Player p, PotionEffectType type, int level, int ticks) {
        if (!plugin.powers().abilityPotionsOn()) return;
        int lvl = Math.max(0, Math.min(5, level));
        if (lvl == 0 || ticks <= 0) return;
        p.addPotionEffect(new PotionEffect(type, ticks, lvl - 1, false, false, true));
    }

    /**
     * The caster rose into the sky for an ultimate: for this many ticks they float gently down and take no fall damage.
     * That was Slow Falling until 1.35.0; while abilities give no potion effects (effects.potion-effects, off by default)
     * a fall faster than a slow glide is held back every tick instead, and their fall never counts.
     */
    private void floatDown(Player p, int ticks) {
        if (plugin.powers().abilityPotionsOn()) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, ticks, 0, false, false, true));
            return;
        }
        new BukkitRunnable() {
            int left = ticks;
            double lastY = p.getLocation().getY();

            @Override
            public void run() {
                if (left-- <= 0 || !p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }
                p.setFallDistance(0f);
                double y = p.getLocation().getY();
                // dropping faster than a slow glide: hold the fall back, like Slow Falling did
                if (y < lastY - 0.08 && !p.isFlying()) p.setVelocity(new Vector(0, -0.06, 0));
                lastY = y;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private Location targetPoint(Player p, double range) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.4,
                e -> plugin.combat().canHit(p, e));
        if (r != null) return r.getHitPosition().toLocation(p.getWorld());
        return eye.clone().add(dir.multiply(range));
    }

    /** Snaps a location down onto the ground (or returns it unchanged if no ground is found). */
    private Location ground(Location l, int maxDown) {
        Location x = l.clone();
        for (int i = 0; i < 3 && !x.getBlock().isPassable(); i++) x.add(0, 1, 0);
        for (int i = 0; i < maxDown; i++) {
            Block below = x.clone().add(0, -0.05, 0).getBlock();
            if (!below.isPassable()) {
                x.setY(below.getY() + 1.0);
                return x;
            }
            x.add(0, -1, 0);
        }
        return l.clone();
    }

    private LivingEntity aimed(Player p, double range, double size) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTraceEntities(eye, dir, range, size, e -> plugin.combat().canHit(p, e));
        if (r != null && r.getHitEntity() instanceof LivingEntity le) {
            double dist = eye.distance(Combat.center(le));
            RayTraceResult b = p.getWorld().rayTraceBlocks(eye, dir, dist, FluidCollisionMode.NEVER, true);
            if (b == null) return le;
        }
        List<LivingEntity> cone = coneTargets(p, range, 0.94, 1);
        return cone.isEmpty() ? null : cone.get(0);
    }

    private List<LivingEntity> coneTargets(Player p, double range, double minDot, int limit) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : plugin.combat().enemies(p, eye, range)) {
            Vector to = Combat.center(e).toVector().subtract(eye.toVector());
            if (to.lengthSquared() < 1e-4) continue;
            if (to.normalize().dot(dir) < minDot) continue;
            if (!p.hasLineOfSight(e)) continue;
            out.add(e);
        }
        out.sort(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(eye)));
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    /** Horizontal direction from `center` to the entity (never zero / NaN). */
    private static Vector outward(Location center, LivingEntity e) {
        Vector v = e.getLocation().toVector().subtract(center.toVector());
        v.setY(0);
        if (v.lengthSquared() < 1e-4) {
            double a = rnd().nextDouble(TAU);
            return new Vector(Math.cos(a), 0, Math.sin(a));
        }
        return v.normalize();
    }

    private static Vector flatDir(Location l) {
        Vector v = l.getDirection();
        v.setY(0);
        if (v.lengthSquared() < 1e-4) return new Vector(0, 0, 1);
        return v.normalize();
    }

    private static double distToSegment(Vector p, Vector a, Vector b) {
        Vector ab = b.clone().subtract(a);
        double len2 = ab.lengthSquared();
        if (len2 < 1e-9) return p.distance(a);
        double t = Math.max(0, Math.min(1, p.clone().subtract(a).dot(ab) / len2));
        return p.distance(a.clone().add(ab.multiply(t)));
    }
}

package com.mythicpowers.fx;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Theme;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Glowing orbs of your power (its custom icon) that circle you all the time (vfx.aura-orbs, 3 by default).
 *
 * 1.37.0 made them come alive:
 *  - every power flies its orbs in its own pattern (Orbit): a halo, a tornado, an atom, a figure eight, a swarm...
 *  - each orb is one of your abilities (orb 1 = ability 1, orb 2 = ability 2, orb 3 = the ultimate, then again).
 *    While an ability recharges its orb is small, dark and low, and it slowly grows and lights up again; when it is
 *    ready it pops back to full size, with a soft chime only you hear. A locked ability's orb sleeps until you unlock
 *    it, and a ready ultimate's orb is bigger and its glow shimmers (vfx.aura-orb-cooldowns, vfx.aura-orb-chime)
 *  - every cast flares them out, and an ultimate whirls them up around you
 *  - they fly out of you when they appear and tuck in while you sneak, and only ready orbs leave light behind them
 *    (a stream of it while you run or fly)
 *  - they keep up with you: they are sent to where you are going, not to where you were, so they don't trail behind
 *
 * The orbs stand at your feet and fly their pattern inside their own shape: every few ticks each orb gets the next step
 * of its flight and the client glides it there. So they are only moved when you move, and their light and glow are only
 * sent when they change. (Riding on the player would follow even better, but since 1.21.10 a player that something
 * rides can't be teleported to another world, which would break other plugins' /spawn, /home and so on.)
 */
public final class Aura {

    /** What an orb's ability is doing right now. */
    private enum Charge { READY, COOLING, ASLEEP }

    private static final long LONG_AGO = -1_000_000L;

    /** One player's orbs. (Until 1.34.0 a Void player also had a small black hole over their head.) */
    private static final class Orbs {
        final Power power;
        final Orbit orbit;
        final List<ItemDisplay> displays;
        /** The run they appeared: they fly out of the player first (BIRTH). */
        final long born;
        /** Where the orbs were last sent (where the player was heading): they are only sent again when that changes. */
        Location anchor;
        /** The player's feet at the last follow, to tell how fast they move. */
        Location last;
        /** How fast the player moves sideways, in blocks per tick. */
        double speed;
        /** Each slot's state and how far its recharge is (0 to 1); null until they are first read. */
        final Charge[] charge = new Charge[Power.SLOTS];
        final double[] progress = new double[Power.SLOTS];
        /** The run each slot was ready again (its orbs pop) and the run it was unlocked (they pop bigger). */
        final long[] readyAt = new long[Power.SLOTS];
        final long[] wokeAt = new long[Power.SLOTS];
        /** The player's kills at the last read, to tell an unlock from the end of a silence. */
        int kills;
        /** The last cast: the run it began, whether it was the ultimate, and how far earlier casts whirled the orbs. */
        long flareAt = LONG_AGO;
        boolean ultFlare;
        double whirled;
        /** Per orb: how far it has turned around itself, the run that was for, and what it was last sent. */
        final float[] turn;
        final double[] turnedAt;
        final int[] light;
        final boolean[] glowing;
        final int[] glowRgb;

        Orbs(Power power, List<ItemDisplay> displays, Location feet, long born) {
            this.power = power;
            this.orbit = Orbit.of(power);
            this.displays = displays;
            this.anchor = feet;
            this.last = feet;
            this.born = born;
            Arrays.fill(readyAt, LONG_AGO);
            Arrays.fill(wokeAt, LONG_AGO);
            int n = displays.size();
            turn = new float[n];
            turnedAt = new double[n];
            light = new int[n];
            glowing = new boolean[n];
            glowRgb = new int[n];
            for (int i = 0; i < n; i++) {
                turn[i] = i;
                turnedAt[i] = born;
                light[i] = 15;
                // Displays.orb gives it a glow in the power's colour only while vfx.glow-outlines is on
                glowing[i] = displays.get(i).isGlowing();
                glowRgb[i] = glowing[i] ? power.theme().rawPrimary().asRGB() : -1;
            }
        }
    }

    /** What is the same for every orb of one player in one run. */
    private record Frame(double dist, double height, double center, float size, boolean sneaking, boolean react,
                         boolean glow) {}

    /** Ticks between two follows of the player (every other run of the HUD task). The client glides the orbs over them. */
    private static final int FOLLOW_TICKS = 4;

    /** The orbs are sent to where the player will be this many ticks later if they keep going, so they keep up. */
    private static final double LEAD = 3.0;

    /** Runs (2 ticks each) the orbs take to fly out of the player when they appear. */
    private static final int BIRTH = 5;

    /** How long a cast flares the orbs out, in runs: an ability, an ultimate. */
    private static final int FLARE = 6;
    private static final int ULT_FLARE = 12;

    /** How long a ready orb stays popped (bigger), in runs. */
    private static final int POP = 2;

    private final MythicPowers plugin;
    private final Map<UUID, Orbs> orbs = new HashMap<>();

    public Aura(MythicPowers plugin) {
        this.plugin = plugin;
    }

    /** How many orbs circle each player (1-12). Void, the strongest power, gets twice as many, on two rings. */
    private int count(Power power) {
        int n = Math.max(1, Math.min(12, plugin.getConfig().getInt("vfx.aura-orbs", 3)));
        return power == Power.EREBUS ? n * 2 : n;
    }

    /** How big each orb is (vfx.aura-orb-size). */
    private float size() {
        return (float) Math.max(0.05, Math.min(2.0, plugin.getConfig().getDouble("vfx.aura-orb-size", 0.28)));
    }

    /** How far from the player the orbs fly, in blocks (vfx.aura-orb-distance). */
    private double distance() {
        return Math.max(0.3, Math.min(5.0, plugin.getConfig().getDouble("vfx.aura-orb-distance", 0.85)));
    }

    /**
     * Called every 2 ticks (one run) for each player that has a power, in a world where powers are on.
     * @param vanished true if the player is hidden by a vanish plugin (see vanished)
     */
    public void tick(Player p, Power power, long tick, boolean vanished) {
        boolean hidden = vanished
                || !plugin.getConfig().getBoolean("vfx.aura-shards", true)
                || p.isDead()
                || p.getGameMode() == GameMode.SPECTATOR
                || p.hasPotionEffect(PotionEffectType.INVISIBILITY);
        if (hidden) {
            remove(p);
            return;
        }
        Location feet = p.getLocation();
        feet.setYaw(0f);
        feet.setPitch(0f);
        int count = count(power);
        Orbs o = orbs.get(p.getUniqueId());
        if (o == null || o.power != power || o.displays.size() != count || broken(o, feet)) {
            remove(p);
            o = spawn(p, power, count, feet, tick);
        }
        boolean react = plugin.getConfig().getBoolean("vfx.aura-orb-cooldowns", true);
        // the orbs circle the middle of the body: lower while sneaking, swimming or flying with an elytra
        double height = p.getHeight();
        Frame f = new Frame(distance(), height, height * 0.55, size(), p.isSneaking(), react,
                plugin.getConfig().getBoolean("vfx.glow-outlines", true));
        // every 4 ticks (every other run): after the player, and a look at their abilities. Every move is sent to every
        // player nearby, so following every 2 ticks was a big part of the lag where many players stand together.
        if (tick % 2 == 0) follow(o, feet);
        if (tick % 2 == 0 || o.charge[0] == null) readCharges(p, power, o, tick, react);

        int load = plugin.displays().load();
        Theme t = power.theme();
        List<ItemDisplay> list = o.displays;
        int n = list.size();
        // runs between two steps of one orb (twice as long while the server is busy, see Displays.load)
        int step = o.orbit.step() * (load >= 1 ? 2 : 1);
        boolean birth = tick == o.born + 1;
        boolean flyingOut = tick <= o.born + BIRTH;
        // only ready orbs leave light behind: now and then while standing, a stream of it while running or flying.
        // (While the server is overloaded they leave none.)
        boolean trails = load < 2 && !flyingOut;
        int trailEvery = o.speed > 0.35 ? 3 : o.speed > 0.15 ? 6 : 16;
        if (o.orbit == Orbit.VOID) trailEvery = Math.max(2, trailEvery / 2);
        for (int i = 0; i < n; i++) {
            ItemDisplay d = list.get(i);
            int s = slotOf(o, i) - 1;
            double target;
            int ticks;
            if (birth) {
                // out of the middle of the player to their places
                target = tick + BIRTH;
                ticks = BIRTH * 2;
            } else if (flyingOut) {
                target = -1;
                ticks = 0;
            } else if (o.flareAt == tick || (react && (o.readyAt[s] == tick || o.wokeAt[s] == tick))) {
                // a cast, or its ability is ready again: at once
                target = tick + 1.5;
                ticks = 3;
            } else if ((tick + i) % step == 0) {
                // the next step of its flight: the client glides it there until the step after
                target = tick + step;
                ticks = step * 2;
            } else {
                target = -1;
                ticks = 0;
            }
            if (target >= 0) send(o, d, i, n, target, ticks, f, tick, t);
            if (react && o.readyAt[s] == tick && !flyingOut) pop(o, i, n, feet, f, tick, t, o.wokeAt[s] == tick);
            if (trails && (tick + i) % trailEvery == 0 && looksReady(o, s, react)) {
                Vector3f at = place(o, i, n, tick, f);
                plugin.displays().sprite(feet.clone().add(at.x, at.y, at.z), i % 2 == 0 ? t.primary() : t.accent(), 170,
                        0.12f, o.speed > 0.15 ? 8 : 6);
            }
        }
    }

    /**
     * Sends the orbs after the player: to where they will be LEAD ticks from now if they keep going (their speed over
     * the last 4 ticks), so the orbs arrive together with them instead of trailing behind. The client glides them there.
     */
    private static void follow(Orbs o, Location feet) {
        double vx = (feet.getX() - o.last.getX()) / FOLLOW_TICKS;
        double vy = (feet.getY() - o.last.getY()) / FOLLOW_TICKS;
        double vz = (feet.getZ() - o.last.getZ()) / FOLLOW_TICKS;
        o.last = feet.clone();
        double flat = Math.sqrt(vx * vx + vz * vz);
        // more than 3 blocks a tick is a teleport, not a run: no guessing then
        if (flat > 3 || Math.abs(vy) > 3) {
            vx = 0;
            vy = 0;
            vz = 0;
            flat = 0;
        }
        o.speed = flat;
        // up and down only a little (a jump turns around fast)
        Location to = feet.clone().add(clamp(vx * LEAD, -4, 4), clamp(vy * 1.5, -0.6, 0.6), clamp(vz * LEAD, -4, 4));
        if (o.anchor.distanceSquared(to) < 1.0E-4) return;
        o.anchor = to;
        for (ItemDisplay d : o.displays) d.teleport(to);
    }

    /**
     * Looks at the player's three abilities (ready, recharging or asleep) and reacts to what changed since the last
     * look: one that was just cast flares the orbs out, one that is ready again pops its orbs (with a chime only the
     * player hears), one that was just unlocked wakes its orbs up with a bigger pop.
     */
    private void readCharges(Player p, Power power, Orbs o, long tick, boolean react) {
        PowerManager pm = plugin.powers();
        int kills = pm.kills(p);
        boolean silenced = pm.silenceRemaining(p) > 0;
        boolean first = o.charge[0] == null;
        int chime = 0;
        for (int slot = 1; slot <= Power.SLOTS; slot++) {
            int s = slot - 1;
            int need = pm.requiredKills(power, slot);
            int number = pm.chosen(p, slot);
            Charge c;
            double prog = 1;
            if (number == 0 || kills < need || !pm.abilityEnabled(power, number) || silenced) {
                // locked, turned off, not chosen yet, or the player is silenced
                c = Charge.ASLEEP;
                prog = 0;
            } else {
                double rem = pm.remaining(p, slot);
                if (rem > 0) {
                    c = Charge.COOLING;
                    double total = pm.cooldownSeconds(power, number);
                    prog = total > 0 ? clamp(1 - rem / total, 0, 1) : 1;
                } else {
                    c = Charge.READY;
                }
            }
            Charge was = o.charge[s];
            o.charge[s] = c;
            o.progress[s] = prog;
            if (first || was == c) continue;
            if (was == Charge.READY && c == Charge.COOLING) {
                // just cast: the orbs flare out (an ultimate whirls them up around the player)
                startFlare(o, tick, Power.isUltimateSlot(slot));
            } else if (c == Charge.READY) {
                o.readyAt[s] = tick;
                if (was == Charge.ASLEEP && o.kills < need) {
                    // just unlocked (the unlock has its own sound and title): its orbs wake up
                    o.wokeAt[s] = tick;
                } else {
                    // recharged, or the silence is over
                    chime = Math.max(chime, slot);
                }
            }
        }
        o.kills = kills;
        if (chime > 0 && react && plugin.getConfig().getBoolean("vfx.aura-orb-chime", true)) chime(p, chime);
    }

    /** A soft chime only the player hears: one of their abilities is ready again (the ultimate rings deeper). */
    private static void chime(Player p, int slot) {
        Location at = p.getLocation();
        if (Power.isUltimateSlot(slot)) {
            p.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 0.8f, 1.1f);
            p.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.3f);
        } else {
            p.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.9f, slot == 1 ? 1.5f : 1.75f);
        }
    }

    /** A cast begins: the orbs flare out from where earlier casts left them (an ultimate whirls them up). */
    private static void startFlare(Orbs o, long tick, boolean ult) {
        o.whirled = whirl(o, tick);
        o.flareAt = tick;
        o.ultFlare = ult;
    }

    /** How far casts have whirled the orbs further around by run t: each cast adds a turn that eases in. */
    private static double whirl(Orbs o, double t) {
        double u = clamp((t - o.flareAt) / (o.ultFlare ? ULT_FLARE : FLARE), 0, 1);
        return o.whirled + (o.ultFlare ? 2.4 : 0.9) * (1 - (1 - u) * (1 - u));
    }

    /** How far a cast flares the orbs out at run t: 0 = not at all, 1 = all the way (they go out and come back). */
    private static double flare(Orbs o, double t) {
        double u = (t - o.flareAt) / (o.ultFlare ? ULT_FLARE : FLARE);
        return u <= 0 || u >= 1 ? 0 : Math.sin(Math.PI * u);
    }

    /** Gives orb i its shape at run `target` and lets the client glide it there over `ticks` ticks. */
    private static void send(Orbs o, ItemDisplay d, int i, int n, double target, int ticks, Frame f, long tick, Theme t) {
        int s = slotOf(o, i) - 1;
        Charge c = charge(o, s, f.react());
        // it turns around itself: a ready orb briskly, a recharging or sleeping one slowly
        double rate = c == Charge.READY ? 0.3 : c == Charge.COOLING ? 0.15 : 0.07;
        o.turn[i] += (float) (rate * Math.max(0, target - o.turnedAt[i]));
        o.turnedAt[i] = target;
        Quaternionf rot = new Quaternionf().rotateY(o.turn[i]).rotateX((float) (0.3 * Math.sin(target * 0.1 + i)));
        float scale = (float) (f.size() * grow(o, i, target, c, f.react()));
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(place(o, i, n, target, f), rot, new Vector3f(scale, scale, scale),
                new Quaternionf()));
        // dark while its ability recharges, lighting up as it gets there (only sent when it changes)
        int light = switch (c) {
            case READY -> 15;
            case COOLING -> 4 + (int) Math.round(9 * o.progress[s]);
            default -> 4;
        };
        if (light != o.light[i]) {
            d.setBrightness(new Display.Brightness(light, light));
            o.light[i] = light;
        }
        boolean glow = f.glow() && c == Charge.READY;
        if (glow != o.glowing[i]) {
            d.setGlowing(glow);
            o.glowing[i] = glow;
        }
        if (glow) {
            // a ready ultimate's glow shimmers between the power's colours
            boolean shimmer = f.react() && Power.isUltimateSlot(s + 1);
            Color color = shimmer ? ((tick / 6) % 2 == 0 ? t.accent() : t.secondary()) : t.rawPrimary();
            int rgb = color.asRGB();
            if (rgb != o.glowRgb[i]) {
                d.setGlowColorOverride(color);
                o.glowRgb[i] = rgb;
            }
        }
    }

    /**
     * Where orb i is at run t, from the player's feet: its power's pattern, a cast's flare, sneaking (tucked in), and
     * its ability (lower while it recharges or sleeps, a little higher for a ready ultimate).
     */
    private static Vector3f place(Orbs o, int i, int n, double t, Frame f) {
        int s = slotOf(o, i) - 1;
        Vector3f at = o.orbit.at(i, n, t, f.dist(), f.height(), whirl(o, t));
        double flare = flare(o, t);
        double out = (f.sneaking() ? 0.78 : 1.0) * (1 + (o.ultFlare ? 0.85 : 0.5) * flare);
        double y = at.y + (o.ultFlare ? 0.75 : 0.12) * flare;
        Charge c = charge(o, s, f.react());
        if (c == Charge.COOLING) y -= 0.32 * (1 - o.progress[s]);
        else if (c == Charge.ASLEEP) y -= 0.42;
        else if (f.react() && Power.isUltimateSlot(s + 1)) y += 0.1;
        return new Vector3f((float) (at.x * out), (float) (f.center() + y), (float) (at.z * out));
    }

    /** How big orb i is at run t (times vfx.aura-orb-size): its ability's state, and a pop when it's ready again. */
    private static double grow(Orbs o, int i, double t, Charge c, boolean react) {
        int s = slotOf(o, i) - 1;
        double g = switch (c) {
            // a ready ultimate is bigger and slowly breathes
            case READY -> react && Power.isUltimateSlot(s + 1) ? 1.22 + 0.07 * Math.sin(t * 0.25)
                    : 1 + 0.04 * Math.sin(t * 0.2 + i);
            // it grows back as its ability recharges
            case COOLING -> 0.6 + 0.35 * o.progress[s];
            default -> 0.55;
        };
        if (react) {
            if (t >= o.wokeAt[s] && t <= o.wokeAt[s] + POP + 1) g *= 1.9;
            else if (t >= o.readyAt[s] && t <= o.readyAt[s] + POP) g *= 1.5;
        }
        return g;
    }

    /** A little burst of light where an orb pops back (a big one when its ability was just unlocked). */
    private void pop(Orbs o, int i, int n, Location feet, Frame f, long tick, Theme t, boolean woke) {
        Vector3f at = place(o, i, n, tick + 1.5, f);
        Location l = feet.clone().add(at.x, at.y, at.z);
        if (woke) {
            plugin.displays().flash(l, t.accent(), 0.7f, 6);
            plugin.displays().burst(l, t, 8, 0.9, 9);
        } else {
            plugin.displays().burst(l, t, 4, 0.45, 7);
        }
    }

    /** What orb i shows: its ability's state, or always ready when vfx.aura-orb-cooldowns is off. */
    private static Charge charge(Orbs o, int s, boolean react) {
        return react && o.charge[s] != null ? o.charge[s] : Charge.READY;
    }

    private static boolean looksReady(Orbs o, int s, boolean react) {
        return charge(o, s, react) == Charge.READY;
    }

    /** The ability orb i stands for: 1, 2, 3 (the ultimate), then again. Void's two rings each have all three. */
    private static int slotOf(Orbs o, int i) {
        int k = o.orbit == Orbit.VOID ? i / 2 : i;
        return k % Power.SLOTS + 1;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * True if the player is hidden by a vanish plugin (SuperVanish, PremiumVanish, EssentialsX... mark them "vanished")
     * or some other player can't see them. Their orbs and sparks would give them away, so those are not shown.
     */
    public static boolean vanished(Player p) {
        for (MetadataValue v : p.getMetadata("vanished")) {
            if (v.asBoolean()) return true;
        }
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other != p && !other.canSee(p)) return true;
        }
        return false;
    }

    private boolean broken(Orbs o, Location feet) {
        if (!Objects.equals(o.anchor.getWorld(), feet.getWorld())) return true;
        for (ItemDisplay d : o.displays) {
            if (!d.isValid() || !d.getWorld().equals(feet.getWorld()) || d.getLocation().distanceSquared(feet) > 144) return true;
        }
        return false;
    }

    private Orbs spawn(Player p, Power power, int count, Location feet, long tick) {
        // they start as specks in the middle of the player and fly out to their places (BIRTH)
        Transformation speck = new Transformation(new Vector3f(0f, (float) (p.getHeight() * 0.55), 0f), new Quaternionf(),
                new Vector3f(0.001f, 0.001f, 0.001f), new Quaternionf());
        List<ItemDisplay> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ItemDisplay d = plugin.displays().orb(feet, power, 0.001f, 0);
            d.setTeleportDuration(FOLLOW_TICKS);
            d.setTransformation(speck);
            list.add(d);
        }
        Orbs o = new Orbs(power, list, feet.clone(), tick);
        orbs.put(p.getUniqueId(), o);
        return o;
    }

    public void remove(Player p) {
        Orbs o = orbs.remove(p.getUniqueId());
        if (o == null) return;
        for (ItemDisplay d : o.displays) plugin.displays().remove(d);
    }

    public void removeAll() {
        for (Orbs o : orbs.values()) {
            for (ItemDisplay d : o.displays) plugin.displays().remove(d);
        }
        orbs.clear();
    }
}

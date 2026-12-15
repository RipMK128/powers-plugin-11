package com.mythicpowers.fx;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Theme;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * The custom effect engine. NOTHING here uses Minecraft blocks or items:
 *  - "light" is drawn with coloured, see-through panels (text displays with a coloured background),
 *    shaped into sparks, beams, pillars, rings and ghostly silhouettes in each power's exact colours,
 *  - "orbs" are the power's own custom-textured icon, spinning and glowing.
 * Everything is animated smoothly by the client and is never saved to the world.
 */
public final class Displays {

    private static final float DIAMOND = 0.7854f; // 45 degrees

    /**
     * How far away the tiny, short-lived pieces (motes, sparks, sprites) are drawn: 1.0 = 64 blocks. Big shapes
     * (beams, pillars, rings) keep 2.0 = 128 blocks, so they can still be seen from far away.
     */
    private static final float SMALL_VIEW_RANGE = 1.0f;

    private final MythicPowers plugin;
    private final Set<Entity> live = new HashSet<>();

    /** When each temporary effect should disappear (server tick). One sweep per tick removes them. */
    private final java.util.Map<Entity, Integer> expiry = new java.util.HashMap<>();

    /**
     * Animation steps waiting for their tick (glides, growing, shrinking), by the server tick they run on. They all run
     * from the one task below: before, every spark started two Bukkit tasks of its own (thousands per tick in a fight).
     */
    private final java.util.TreeMap<Integer, List<Runnable>> queue = new java.util.TreeMap<>();

    public Displays(MythicPowers plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        int now = Bukkit.getCurrentTick();
        while (!queue.isEmpty() && queue.firstKey() <= now) {
            for (Runnable step : queue.pollFirstEntry().getValue()) {
                try {
                    step.run();
                } catch (RuntimeException ex) {
                    plugin.getLogger().log(java.util.logging.Level.WARNING, "An effect animation failed", ex);
                }
            }
        }
        sweep(now);
    }

    /** Runs one step of an effect `delay` ticks from now (at least 1). */
    private void later(int delay, Runnable step) {
        queue.computeIfAbsent(Bukkit.getCurrentTick() + Math.max(1, delay), k -> new ArrayList<>()).add(step);
    }

    private void sweep(int now) {
        if (expiry.isEmpty()) return;
        java.util.Iterator<java.util.Map.Entry<Entity, Integer>> it = expiry.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<Entity, Integer> en = it.next();
            if (en.getValue() > now) continue;
            it.remove();
            Entity e = en.getKey();
            live.remove(e);
            if (e.isValid()) e.remove();
        }
    }

    /** A single tiny mote of custom light (used for every point of rings, spirals, trails...). */
    public void mote(Location at, Color color, float size) {
        if (crowded()) return;
        float s = Math.max(0.05f, Math.min(0.6f, size * 0.11f));
        quad(at, color, 225, quadTf(roll(DIAMOND), s, s, new Vector3f()), Display.Billboard.CENTER, 4, SMALL_VIEW_RANGE);
    }

    private boolean glowEnabled() {
        return plugin.getConfig().getBoolean("vfx.glow-outlines", true);
    }

    private static ThreadLocalRandom rnd() { return ThreadLocalRandom.current(); }

    // =====================================================================================
    //                                   SPAWNING
    // =====================================================================================

    /** A flat coloured light panel. Use quadTf / barTf for the shape. */
    public TextDisplay quad(Location at, Color color, int alpha, Transformation tf, Display.Billboard billboard, int life) {
        return quad(at, color, alpha, tf, billboard, life, 2.0f);
    }

    private TextDisplay quad(Location at, Color color, int alpha, Transformation tf, Display.Billboard billboard, int life,
                             float viewRange) {
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        Color bg = Color.fromARGB(Math.max(0, Math.min(255, alpha)), color.getRed(), color.getGreen(), color.getBlue());
        Consumer<TextDisplay> init = d -> {
            d.text(Component.text(" "));
            d.setBillboard(billboard);
            d.setDefaultBackground(false);
            d.setBackgroundColor(bg);
            d.setShadowed(false);
            d.setSeeThrough(false);
            d.setLineWidth(200);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(viewRange);
            d.setShadowRadius(0f);
            d.setPersistent(false);
            d.setTransformation(tf);
        };
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, init);
        track(d, life);
        return d;
    }

    /** Floating item (rendered like an inventory icon). */
    public ItemDisplay item(Location at, ItemStack stack, Transformation tf, int life) {
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        ItemStack copy = stack.clone();
        Consumer<ItemDisplay> init = d -> {
            d.setItemStack(copy);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GUI);
            d.setTransformation(tf);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(1.5f);
            d.setShadowRadius(0f);
            d.setPersistent(false);
        };
        ItemDisplay d = l.getWorld().spawn(l, ItemDisplay.class, init);
        track(d, life);
        return d;
    }

    /** The power's own custom orb (its icon), glowing in the power's colour. */
    public ItemDisplay orb(Location at, Power power, float scale, int life) {
        ItemDisplay d = item(at, Heads.of(power), orbTf(new Quaternionf(), scale), life);
        if (glowEnabled()) {
            d.setGlowing(true);
            d.setGlowColorOverride(power.theme().rawPrimary());
        }
        return d;
    }

    public TextDisplay text(Location at, Component text, float scale, Display.Billboard billboard, int life) {
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        Consumer<TextDisplay> init = d -> {
            d.text(text);
            d.setBillboard(billboard);
            d.setDefaultBackground(false);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(false);
            d.setSeeThrough(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(1.5f);
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(scale, scale, scale), new Quaternionf()));
        };
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, init);
        track(d, life);
        return d;
    }

    /** A round glowing orb: a filled circle that always faces the viewer, centred on `at`. */
    public TextDisplay roundOrb(Location at, Color color, float scale, int opacity, int life) {
        return roundGlyph(at, "●", color, scale, opacity, life);
    }

    /** A round ring of light (an outlined circle) that always faces the viewer, centred on `at`. */
    public TextDisplay roundRing(Location at, Color color, float scale, int opacity, int life) {
        return roundGlyph(at, "◯", color, scale, opacity, life);
    }

    private TextDisplay roundGlyph(Location at, String glyph, Color color, float scale, int opacity, int life) {
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        Component c = Component.text(glyph, TextColor.color(color.asRGB()));
        byte alpha = (byte) Math.max(64, Math.min(255, opacity));
        Consumer<TextDisplay> init = d -> {
            d.text(c);
            d.setBillboard(Display.Billboard.CENTER);
            d.setDefaultBackground(false);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(false);
            d.setSeeThrough(false);
            d.setTextOpacity(alpha);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(2.0f);
            d.setShadowRadius(0f);
            d.setPersistent(false);
            d.setTransformation(roundTf(scale));
        };
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, init);
        track(d, life);
        return d;
    }

    private void track(Entity e, int life) {
        live.add(e);
        if (life > 0) expiry.put(e, Bukkit.getCurrentTick() + life);
    }

    public void remove(Entity e) {
        if (e == null) return;
        live.remove(e);
        expiry.remove(e);
        if (e.isValid()) e.remove();
    }

    public void cleanup() {
        queue.clear();
        for (Entity e : new ArrayList<>(live)) {
            if (e.isValid()) e.remove();
        }
        live.clear();
        expiry.clear();
    }

    // =====================================================================================
    //                                  ANIMATION
    // =====================================================================================

    /** Smoothly morph a display into a new shape over `duration` ticks, starting after `delay` ticks. */
    public void animate(Display d, Transformation to, int duration, int delay) {
        later(delay, () -> {
            if (!d.isValid()) return;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(Math.max(1, duration));
            d.setTransformation(to);
        });
    }

    /** Smoothly glide a display to a new position over `duration` ticks, starting after `delay` ticks. */
    public void glide(Display d, Location to, int duration, int delay) {
        d.setTeleportDuration(Math.max(1, Math.min(59, duration)));
        Location dest = to.clone();
        dest.setYaw(0f);
        dest.setPitch(0f);
        later(delay, () -> {
            if (d.isValid()) d.teleport(dest);
        });
    }

    /** Immediately start rotating an orb. */
    public void spin(Display d, Quaternionf rot, float scale, int duration) {
        if (!d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(duration);
        d.setTransformation(orbTf(rot, scale));
    }

    // =====================================================================================
    //                               SHAPE TRANSFORMS
    // =====================================================================================

    /**
     * A w x h light panel centred on the entity (+ offset), lying in the rotated XY plane.
     * (A text display holding a single space draws a 1/8 x 1/4 block background; scale 8,4 makes it 1x1.)
     */
    public static Transformation quadTf(Quaternionf rot, float w, float h, Vector3f offset) {
        Vector3f t = new Vector3f(-0.1f * w, -0.5f * h, 0f);
        new Quaternionf(rot).transform(t);
        t.add(offset);
        return new Transformation(t, new Quaternionf(rot), new Vector3f(8f * w, 4f * h, 1f), new Quaternionf());
    }

    /** A vertical bar w wide and h tall standing on the entity position (for VERTICAL billboards). */
    public static Transformation barTf(float w, float h) {
        return new Transformation(new Vector3f(-0.1f * w, 0f, 0f), new Quaternionf(),
                new Vector3f(8f * w, 4f * h, 1f), new Quaternionf());
    }

    public static Transformation orbTf(Quaternionf rot, float scale) {
        return new Transformation(new Vector3f(), new Quaternionf(rot), new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /** Size for roundOrb / roundRing. A text display grows up from its base, so it is shifted down to stay centred. */
    public static Transformation roundTf(float scale) {
        return new Transformation(new Vector3f(0f, -0.11f * scale, 0f), new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    public static Quaternionf randomRot() {
        ThreadLocalRandom r = rnd();
        return new Quaternionf().rotateXYZ(r.nextFloat() * 6.283f, r.nextFloat() * 6.283f, r.nextFloat() * 6.283f);
    }

    private static Quaternionf roll(float angle) {
        return new Quaternionf().rotationZ(angle);
    }

    private static Vector3f randomUnit() {
        ThreadLocalRandom r = rnd();
        Vector3f v = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian());
        if (v.lengthSquared() < 1e-4f) v.set(0, 1, 0);
        return v.normalize();
    }

    // =====================================================================================
    //                               LIGHT PRIMITIVES
    // =====================================================================================

    private int sparkTick = -1;
    private int sparksUsed = 0;
    private int voidSparksUsed = 0;
    // the limits, read from config.yml once per tick (not once per spark)
    private int sparkMax = 50;
    private int voidExtra = 25;
    private int liveMax = 800;

    /** Starts a new tick's spark count and reads the limits again (so /power reload and the menu apply at once). */
    private void newTick() {
        int now = Bukkit.getCurrentTick();
        if (now == sparkTick) return;
        sparkTick = now;
        sparksUsed = 0;
        voidSparksUsed = 0;
        // while the server is behind (vfx.auto-reduce), half or a quarter of every limit
        int shift = load();
        // 0 means "no limit" for these two, so a limit never shrinks to 0
        int sparks = plugin.getConfig().getInt("vfx.max-sparks-per-tick", 50);
        sparkMax = sparks > 0 ? Math.max(1, sparks >> shift) : 0;
        int live = plugin.getConfig().getInt("vfx.max-live-effects", 800);
        liveMax = live > 0 ? Math.max(1, live >> shift) : 0;
        // 0 here means "no extra"
        voidExtra = Math.max(0, plugin.getConfig().getInt("vfx.void-extra-sparks-per-tick", 25) >> shift);
    }

    private int loadTick = Integer.MIN_VALUE / 2;
    private int lastRaise = Integer.MIN_VALUE / 2;
    private int load = 0;

    /**
     * How far behind the server is, for vfx.auto-reduce: 0 = fine, 1 = busy (a tick takes 40 ms or more on average),
     * 2 = overloaded (50 ms or more: it can't keep 20 ticks a second). While busy every effect limit is halved, while
     * overloaded quartered, and the always-on effects around players (orbs' trails, motes, sparks) pause. It eases back
     * one step at a time, at most every 5 seconds, so it doesn't flicker. Checked once a second.
     */
    public int load() {
        int now = Bukkit.getCurrentTick();
        if (now - loadTick < 20) return load;
        loadTick = now;
        int target = 0;
        if (plugin.getConfig().getBoolean("vfx.auto-reduce", true)) {
            double mspt = Bukkit.getAverageTickTime();
            target = mspt >= 50 ? 2 : mspt >= 40 ? 1 : 0;
        }
        if (target > load) {
            load = target;
            lastRaise = now;
        } else if (target < load && now - lastRaise >= 100) {
            load--;
            lastRaise = now;
        }
        Fx.load(load);
        return load;
    }

    /**
     * True while the server already shows vfx.max-live-effects short-lived effects: new motes, sparks and sprites are
     * skipped until some fade. Every one of them is an entity the server tracks and sends to every player close by,
     * so this keeps a huge fight from burying the server and the players' games.
     */
    private boolean crowded() {
        newTick();
        return liveMax > 0 && expiry.size() >= liveMax;
    }

    /**
     * How many times more of an effect a power makes at visual intensity fx. Up to 2.0 (the default for most powers)
     * that is fx itself; above it, it grows with the square root: Eclipse (6) makes 3.5x, StrikeDown (10) 4.5x and
     * Void (20) 6.3x instead of 20x. Void still makes by far the most, but one cast no longer asks for thousands.
     */
    public static double amount(double fx) {
        return fx <= 2.0 ? fx : 2.0 * Math.sqrt(fx / 2.0);
    }

    /**
     * Sparks and sprites are the effects that get multiplied by the effect intensity (a Void finale makes
     * thousands). vfx.max-sparks-per-tick caps how many the whole server makes per tick, so big fights stay smooth.
     * Void's bursts and shockwaves may also use vfx.void-extra-sparks-per-tick once that is used up.
     */
    private boolean sparkBudget(boolean voidPool) {
        if (crowded()) return false;
        if (sparkMax <= 0 || sparksUsed < sparkMax) {
            sparksUsed++;
            return true;
        }
        if (!voidPool) return false;
        if (voidSparksUsed >= voidExtra) return false;
        voidSparksUsed++;
        return true;
    }

    /** True for Void's colours: Void, the strongest power, gets its own extra share of sparks. */
    private static boolean isVoid(Theme t) {
        return t == Power.EREBUS.theme();
    }

    /** A glowing diamond of light that always faces the viewer and fades away. */
    public void sprite(Location at, Color color, int alpha, float size, int life) {
        if (!sparkBudget(false)) return;
        TextDisplay d = quad(at, color, alpha, quadTf(roll(DIAMOND), size, size, new Vector3f()), Display.Billboard.CENTER, life + 1,
                SMALL_VIEW_RANGE);
        animate(d, quadTf(roll(DIAMOND + 1.2f), 0.01f, 0.01f, new Vector3f()), Math.max(2, life - 2), 2);
    }

    /** A spark that flies from one point to another while shrinking. */
    public void spark(Location from, Location to, Color color, int alpha, float size, int ticks) {
        spark(false, from, to, color, alpha, size, ticks);
    }

    private void spark(boolean voidPool, Location from, Location to, Color color, int alpha, float size, int ticks) {
        if (!sparkBudget(voidPool)) return;
        TextDisplay d = quad(from, color, alpha, quadTf(roll(DIAMOND), size, size, new Vector3f()), Display.Billboard.CENTER, ticks + 3,
                SMALL_VIEW_RANGE);
        glide(d, to, ticks, 1);
        animate(d, quadTf(roll(DIAMOND + 1.5f), 0.01f, 0.01f, new Vector3f()), ticks, 2);
    }

    /** Sparks exploding outward in every direction. */
    public void burst(Location center, Theme t, int count, double distance, int life) {
        boolean v = isVoid(t);
        for (int i = 0; i < count; i++) {
            Vector3f dir = randomUnit().mul((float) (distance * (0.6 + rnd().nextDouble() * 0.6)));
            Location to = center.clone().add(dir.x, dir.y, dir.z);
            Color c = i % 3 == 0 ? t.accent() : (i % 3 == 1 ? t.primary() : t.secondary());
            spark(v, center, to, c, 230, 0.16f + rnd().nextFloat() * 0.16f, life);
        }
    }

    /** A ring of light sparks racing outward (or inward if r1 < r0). */
    public void shockwave(Location center, Theme t, double r0, double r1, int count, int ticks, float size) {
        boolean v = isVoid(t);
        double phase = rnd().nextDouble(Math.PI * 2);
        for (int i = 0; i < count; i++) {
            double a = phase + i * Math.PI * 2 / count;
            double cx = Math.cos(a), cz = Math.sin(a);
            Location from = center.clone().add(cx * r0, 0, cz * r0);
            Location to = center.clone().add(cx * r1, 0.15, cz * r1);
            spark(v, from, to, i % 2 == 0 ? t.primary() : t.accent(), 235, size, ticks);
        }
    }

    /** The colour of nothing: the black at the heart of Void's black holes. */
    public static final Color VOID_BLACK = Color.fromRGB(0x050008);

    /**
     * Void's signature: a small black hole tears open at a point, ringed in violet light, swallows a ring of sparks
     * and snaps shut again. size = roughly how wide it opens, in blocks; life = ticks it stays open.
     */
    public void voidHole(Location at, Theme t, float size, int life) {
        if (crowded()) return;
        int open = Math.max(2, Math.min(6, life / 3));
        int close = Math.max(2, life - 4);
        // a round glyph at scale 1 is about 0.2 blocks wide
        float s = Math.max(0.2f, size) * 5f;
        TextDisplay disc = roundOrb(at, VOID_BLACK, 0.1f, 255, life + 2);
        TextDisplay rim = roundRing(at, t.primary(), 0.1f, 255, life + 2);
        TextDisplay glow = roundRing(at, t.accent(), 0.1f, 150, life + 2);
        animate(disc, roundTf(s), open, 1);
        animate(rim, roundTf(s * 0.78f), open, 1);
        animate(glow, roundTf(s * 0.95f), open + 2, 1);
        animate(disc, roundTf(0.01f), 4, close);
        animate(rim, roundTf(0.01f), 4, close);
        animate(glow, roundTf(0.01f), 4, close);
        // light from all around falls into it
        shockwave(at, t, Math.max(1.2, size * 2.2), 0.05, Math.max(8, (int) (size * 10)), Math.max(3, life - 3), 0.16f);
    }

    /**
     * A laser: four light panels around the beam's axis (so it is visible from every side)
     * that collapse to nothing.
     */
    public void beam(Location from, Vector dir, double length, Color color, int alpha, float width, int life) {
        if (crowded()) return;
        Vector3f d = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (d.lengthSquared() < 1e-6f) return;
        d.normalize();
        float len = (float) Math.max(0.1, length);
        Quaternionf base = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d);
        Vector3f mid = new Vector3f(d).mul(len / 2f);
        for (int i = 0; i < 4; i++) {
            Quaternionf q = new Quaternionf(base).rotateY(i * 1.5708f);
            TextDisplay p = quad(from, color, alpha, quadTf(q, width, len, mid), Display.Billboard.FIXED, life + 1);
            animate(p, quadTf(q, 0.005f, len, mid), Math.max(2, life - 2), 2);
        }
    }

    /** A pillar of light that rises out of the ground, holds, then thins away (null if the server is crowded). */
    public TextDisplay pillar(Location base, Color color, int alpha, float width, float height, int grow, int life) {
        if (crowded()) return null;
        TextDisplay p = quad(base, color, alpha, barTf(width, 0.02f), Display.Billboard.VERTICAL, life + 1);
        animate(p, barTf(width, height), Math.max(1, grow), 1);
        animate(p, barTf(0.005f, height), Math.max(2, life / 3), Math.max(2, life - life / 3));
        return p;
    }

    /** A bolt of light slamming down from the sky onto a point. */
    public void strike(Location ground, Color outer, Color inner, float width, double height, int life) {
        if (crowded()) return;
        float h = (float) height;
        TextDisplay a = quad(ground, outer, 120, barTf(width * 2.2f, h), Display.Billboard.VERTICAL, life + 1);
        TextDisplay b = quad(ground, inner, 245, barTf(width, h), Display.Billboard.VERTICAL, life + 1);
        animate(a, barTf(0.005f, h), Math.max(2, life - 1), 1);
        animate(b, barTf(0.005f, h), Math.max(2, life - 1), 2);
    }

    /** A see-through glowing silhouette of a person (afterimages, rewinds). */
    public void ghost(Location feet, Color color, int life) {
        if (crowded()) return;
        Location body = feet.clone();
        Location head = feet.clone().add(0, 1.45, 0);
        TextDisplay b = quad(body, color, 110, barTf(0.62f, 1.4f), Display.Billboard.VERTICAL, life + 1);
        TextDisplay h = quad(head, color, 140, barTf(0.46f, 0.46f), Display.Billboard.VERTICAL, life + 1);
        animate(b, barTf(0.01f, 1.4f), Math.max(2, life - 2), 2);
        animate(h, barTf(0.01f, 0.46f), Math.max(2, life - 2), 2);
    }

    /** An X of light that flashes out of every hit. */
    public void hitStar(Location at, Theme theme) {
        if (crowded()) return;
        float spin = rnd().nextFloat() * 1.2f;
        for (int i = 0; i < 2; i++) {
            Quaternionf q = roll((i == 0 ? DIAMOND : -DIAMOND) + spin);
            TextDisplay d = quad(at, i == 0 ? theme.accent() : theme.primary(), 235,
                    quadTf(q, 0.1f, 0.3f, new Vector3f()), Display.Billboard.CENTER, 8);
            animate(d, quadTf(q, 0.02f, 1.7f, new Vector3f()), 5, 1);
        }
        TextDisplay flash = quad(at, Color.WHITE, 160, quadTf(roll(DIAMOND), 0.5f, 0.5f, new Vector3f()), Display.Billboard.CENTER, 5);
        animate(flash, quadTf(roll(DIAMOND), 0.01f, 0.01f, new Vector3f()), 3, 1);
        // and a quick ring of light bursts out of the hit (vfx.hit-rings)
        if (plugin.getConfig().getBoolean("vfx.hit-rings", true)) {
            TextDisplay ring = roundRing(at, theme.accent(), 0.4f, 220, 7);
            animate(ring, roundTf(7f), 5, 1);
        }
    }

    /** A glowing diamond of light lying flat on the ground (seen from above), e.g. under magic circles (null if crowded). */
    public TextDisplay floor(Location at, Color color, int alpha, float size, int life) {
        if (crowded()) return null;
        Quaternionf q = new Quaternionf().rotationX(-1.5708f).rotateZ(DIAMOND);
        TextDisplay d = quad(at, color, alpha, quadTf(q, 0.1f, 0.1f, new Vector3f()), Display.Billboard.FIXED, life + 1);
        animate(d, quadTf(q, size, size, new Vector3f()), 6, 1);
        animate(d, quadTf(q, 0.01f, 0.01f, new Vector3f()), 6, Math.max(2, life - 6));
        return d;
    }

    /** A big soft flash of light. */
    public void flash(Location at, Color color, float size, int life) {
        if (crowded()) return;
        TextDisplay d = quad(at, color, 150, quadTf(roll(DIAMOND), size * 0.3f, size * 0.3f, new Vector3f()), Display.Billboard.CENTER, life + 1);
        animate(d, quadTf(roll(DIAMOND), size, size, new Vector3f()), 2, 1);
        animate(d, quadTf(roll(DIAMOND), 0.01f, 0.01f, new Vector3f()), Math.max(2, life - 3), 3);
    }

    // =====================================================================================
    //                                 BIGGER EFFECTS
    // =====================================================================================

    /** Runes orbiting a point. */
    public void runeCircle(Location center, Theme theme, double radius, int count, int life, float scale, double height) {
        List<TextDisplay> glyphs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            Location l = center.clone().add(Math.cos(a) * radius, height, Math.sin(a) * radius);
            Component c = Component.text(theme.rune(i), theme.text()).decoration(TextDecoration.BOLD, true);
            TextDisplay td = text(l, c, scale, Display.Billboard.CENTER, life);
            td.setTeleportDuration(3);
            glyphs.add(td);
        }
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick += 2;
                if (tick >= life) {
                    cancel();
                    return;
                }
                for (int i = 0; i < glyphs.size(); i++) {
                    TextDisplay td = glyphs.get(i);
                    if (!td.isValid()) continue;
                    double a = tick * 0.05 + i * Math.PI * 2 / glyphs.size();
                    Location l = center.clone().add(Math.cos(a) * radius,
                            height + Math.sin(tick * 0.1 + i) * 0.15, Math.sin(a) * radius);
                    td.teleport(l);
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    /** Floating text that rises from a point and shrinks away. */
    public void risingText(Location at, Component text, float scale, double rise, int life) {
        TextDisplay td = text(at, text, scale, Display.Billboard.CENTER, life);
        glide(td, at.clone().add(0, rise, 0), Math.max(1, life - 4), 2);
        animate(td, new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.05f, 0.05f, 0.05f),
                new Quaternionf()), 5, Math.max(2, life - 6));
    }

    /** Every cast: a sigil under the caster, the power's orb flaring above them and the ability name rising. */
    public void castFx(Player p, Power power, AbilitySpec spec, boolean ultimate, double fx) {
        Theme t = power.theme();
        double amount = amount(fx);
        int extra = Math.max(1, (int) Math.round(amount));
        Location feet = p.getLocation().add(0, 0.06, 0);
        double rot = rnd().nextDouble(Math.PI * 2);
        Fx.ring(feet, Fx.up(), 1.15, 24, rot, t.primary(), 1.0f);
        Fx.star(feet, Fx.up(), 1.15, 5, rot, t.secondary(), 0.8f);
        Fx.ring(feet, Fx.up(), 0.55, 14, -rot, t.accent(), 0.8f);
        shockwave(feet.clone().add(0, 0.2, 0), t, 0.3, 1.4, (int) Math.round(10 * amount), 6, 0.16f);
        floor(feet, t.secondary(), 110, 2.2f, 12);
        pillar(p.getLocation(), t.primary(), 140, 0.5f, 2.8f, 2, 8);

        // energy pulled in from all around into your chest
        Location chest = p.getLocation().add(0, 1.2, 0);
        int pulls = (int) Math.round(6 * amount);
        for (int i = 0; i < pulls; i++) {
            double a = i * Math.PI * 2 / pulls + rot;
            Location from = chest.clone().add(Math.cos(a) * 2.2, rnd().nextDouble(-0.8, 1.2), Math.sin(a) * 2.2);
            spark(from, chest, i % 2 == 0 ? t.accent() : t.primary(), 230, 0.2f, 5);
        }

        ItemDisplay o = orb(p.getEyeLocation().add(0, 0.55, 0), power, 0.05f, 16);
        animate(o, orbTf(new Quaternionf().rotateY(3.1f), ultimate ? 0.75f : 0.45f), 4, 1);
        animate(o, orbTf(new Quaternionf().rotateY(6.2f), 0.01f), 8, 8);

        Component name = Component.text((ultimate ? "✦ " : "") + spec.name() + (ultimate ? " ✦" : ""), t.text())
                .decoration(TextDecoration.BOLD, true);
        risingText(p.getEyeLocation().add(0, 1.1, 0), name, ultimate ? 1.4f : 0.9f, ultimate ? 1.4 : 0.8, ultimate ? 34 : 22);

        if (fx >= 1.8) {
            // at the default intensity (2.0) and up, every power: a second sigil and a halo ring above the caster
            shockwave(p.getLocation().add(0, 2.4, 0), t, 1.6, 0.2, (int) Math.round(8 * amount), 6, 0.14f);
            runeCircle(p.getLocation().add(0, 0.4, 0), t, 1.4, 4 + extra, 22, 1.1f, 0);
        }

        // every cast: a crown of round orbs bursts out above the caster and a ring of light pulses out (vfx.cast-crown);
        // bigger for the strongest power (Erebus)
        boolean voidborn = power.topTier();
        if (plugin.getConfig().getBoolean("vfx.cast-crown", true)) {
            Location crown = p.getLocation().add(0, 2.6, 0);
            int beads = voidborn ? 8 : 5;
            double spread = voidborn ? 2.4 : 1.8;
            for (int i = 0; i < beads; i++) {
                double a = rot + i * Math.PI * 2 / beads;
                TextDisplay bead = roundOrb(crown, i % 2 == 0 ? t.primary() : t.accent(), voidborn ? 1.8f : 1.2f, 255, 12);
                glide(bead, crown.clone().add(Math.cos(a) * spread, rnd().nextDouble(-0.4, 0.6), Math.sin(a) * spread), 10, 1);
            }
            TextDisplay pulse = roundRing(p.getLocation().add(0, 1, 0), t.accent(), 1f, 220, 10);
            animate(pulse, roundTf(voidborn ? 24f : 16f), 8, 1);
        }

        if (voidborn) {
            // their casts also fire a beam of light into the sky
            pillar(p.getLocation(), t.secondary(), 120, 1.2f, 24f, 3, 14);
            if (power == Power.EREBUS) voidCastFx(p, t, rot, ultimate);
        }
        if (power == Power.STARFALL) {
            // Starfall: a shock ring bursts out and a ring of lightning strikes down around you on every cast
            TextDisplay shock = roundRing(p.getLocation().add(0, 1, 0), t.primary(), 1f, 230, 12);
            animate(shock, roundTf(36f), 9, 1);
            for (int i = 0; i < 5; i++) {
                double a = rot + i * Math.PI * 2 / 5;
                Location g = p.getLocation().add(Math.cos(a) * 3, 0, Math.sin(a) * 3);
                strike(g, t.primary(), t.accent(), 0.5f, 18, 6);
                Fx.bolt(g.clone().add(0, 18, 0), g, t.accent(), 1.0f, 0.6);
            }
        }

        if (!ultimate) return;

        // ULTIMATE: pillars of light into the sky, a shockwave and a rune circle
        Location base = p.getLocation();
        pillar(base, t.primary(), 110, 2.4f, 40f, 4, 18);
        pillar(base, t.accent(), 235, 0.7f, 40f, 3, 16);
        shockwave(base.clone().add(0, 0.4, 0), t, 0.5, 6.0, 28, 11, 0.32f);
        runeCircle(base.clone().add(0, 0.3, 0), t, 2.6, 8, 36, 1.7f, 0);
        flash(base.clone().add(0, 1, 0), Color.WHITE, 3.5f, 8);
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 6, 12, t.primary(), t.secondary());

        p.showTitle(Title.title(Component.empty(), name,
                Title.Times.times(Duration.ofMillis(50), Duration.ofMillis(900), Duration.ofMillis(300))));
        if (plugin.getConfig().getBoolean("vfx.ultimate-announce", true)) {
            Component msg = Component.text(p.getName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true)
                    .append(Component.text(" unleashes ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                    .append(name);
            for (Player other : p.getWorld().getPlayers()) {
                double radius = plugin.getConfig().getDouble("vfx.ultimate-announce-radius", 45);
                if (other.equals(p) || other.getLocation().distanceSquared(base) > radius * radius) continue;
                other.sendActionBar(msg);
                other.playSound(other.getLocation(), t.cast(), 0.6f, 0.6f);
            }
        }
    }

    /**
     * Void, the strongest power, on every cast: void lightning lashes down in a ring around you, light is sucked in from
     * all around, a rift opens under your feet and a pillar of nothing shoots into the sky. Ultimates get all of it twice
     * as big. (Until 1.34.0 black holes also tore open over your head on every cast; they were taken out.)
     */
    private void voidCastFx(Player p, Theme t, double rot, boolean ultimate) {
        Location feet = p.getLocation();
        Location chest = feet.clone().add(0, 1.2, 0);
        Location crown = feet.clone().add(0, ultimate ? 4.2 : 3.4, 0);
        float big = ultimate ? 2.0f : 1.0f;

        // void lightning from high above you, down onto a ring around you
        int bolts = ultimate ? 16 : 8;
        double ringR = ultimate ? 6.5 : 3.5;
        for (int i = 0; i < bolts; i++) {
            double a = rot + Math.PI / bolts + i * Math.PI * 2 / bolts;
            Location g = feet.clone().add(Math.cos(a) * ringR, 0, Math.sin(a) * ringR);
            strike(g, VOID_BLACK, t.primary(), 0.45f, 16, 7);
            Fx.bolt(crown, g.clone().add(0, 0.2, 0), i % 2 == 0 ? t.accent() : t.primary(), 1.0f, 0.5);
        }
        // light from all around is sucked into you, then a shock ring and a burst blow back out
        shockwave(chest, t, 4.5 * big, 0.2, 24, 7, 0.24f);
        shockwave(feet.clone().add(0, 0.3, 0), t, 0.4, 5.5 * big, 28, 9, 0.26f);
        burst(crown, t, 24, 3.0 * big, 12);
        TextDisplay shock = roundRing(chest, t.primary(), 1f, 240, 13);
        animate(shock, roundTf(ultimate ? 90f : 48f), 10, 1);
        TextDisplay shock2 = roundRing(chest, t.accent(), 1f, 200, 15);
        animate(shock2, roundTf(ultimate ? 70f : 34f), 12, 3);
        // a rift of nothing under your feet and a pillar of nothing into the sky
        floor(feet.clone().add(0, 0.05, 0), t.secondary(), 230, 4.5f * big, 18);
        floor(feet.clone().add(0, 0.07, 0), t.primary(), 120, 2.8f * big, 16);
        pillar(feet, VOID_BLACK, 230, 0.9f * big, 40f, 3, 16);
        pillar(feet, t.primary(), 130, 2.2f * big, 42f, 3, 18);
        runeCircle(chest, t, 2.4 * big, 8, 24, 1.4f, 0);
        Fx.ring(chest, new Vector(0.35, 1, 0.2), 1.9 * big, 26, rot, t.accent(), 1.1f);
        Fx.ring(chest, new Vector(-0.3, 1, -0.25), 2.3 * big, 26, -rot, t.primary(), 1.0f);
    }

    /** "Soul shatter" where a player dies to a power user: light explodes and the killer's power orb rises. */
    public void killFx(Location deathLoc, Power killerPower) {
        Theme t = killerPower.theme();
        Location mid = deathLoc.clone().add(0, 1, 0);
        if (killerPower == Power.EREBUS) {
            // Void: the victim is swallowed by a black hole, which then explodes with void lightning
            voidHole(mid, t, 2.4f, 34);
            ghost(deathLoc, t.accent(), 18);
            shockwave(mid, t, 6.0, 0.2, 36, 14, 0.3f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                flash(mid, Color.WHITE, 7f, 10);
                flash(mid, t.primary(), 10f, 12);
                burst(mid, t, 40, 5, 14);
                shockwave(mid, t, 0.3, 8, 40, 12, 0.36f);
                pillar(deathLoc, VOID_BLACK, 240, 1.4f, 50f, 3, 24);
                pillar(deathLoc, t.primary(), 140, 3.2f, 52f, 3, 26);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI * 2 / 6;
                    Location g = deathLoc.clone().add(Math.cos(a) * 4, 0, Math.sin(a) * 4);
                    strike(g, VOID_BLACK, t.primary(), 0.5f, 18, 8);
                    Fx.bolt(mid, g, t.accent(), 1.0f, 0.5);
                }
                TextDisplay ring = roundRing(mid, t.accent(), 1f, 230, 16);
                animate(ring, roundTf(70f), 12, 1);
                deathLoc.getWorld().playSound(deathLoc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 1.6f, 0.5f);
            }, 30L);
            deathLoc.getWorld().playSound(deathLoc, Sound.BLOCK_END_PORTAL_SPAWN, SoundCategory.PLAYERS, 0.9f, 0.6f);
        }
        shockwave(mid, t, 0.3, 4.0, 24, 10, 0.3f);
        burst(mid, t, 18, 2.6, 12);
        flash(mid, t.accent(), 2.6f, 8);
        pillar(deathLoc, t.primary(), 150, 1.2f, 7f, 3, 22);
        Fx.sphere(mid, 1.4, 70, t.secondary(), 1.4f);
        ItemDisplay o = orb(mid, killerPower, 0.1f, 36);
        animate(o, orbTf(new Quaternionf().rotateY(3.1f), 1.1f), 6, 1);
        glide(o, mid.clone().add(0, 3, 0), 28, 2);
        animate(o, orbTf(new Quaternionf().rotateY(6.2f), 0.01f), 6, 29);
        deathLoc.getWorld().playSound(deathLoc, t.impact(), SoundCategory.PLAYERS, 1.4f, 0.6f);
        deathLoc.getWorld().playSound(deathLoc, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 0.6f, 1.6f);
    }

    /** Floating "-2.5❤" number that rises and fades. */
    public void damageNumber(Location at, double amount, TextColor color) {
        ThreadLocalRandom r = rnd();
        Location l = at.clone().add(r.nextDouble(-0.4, 0.4), 0, r.nextDouble(-0.4, 0.4));
        String num = String.format(Locale.US, "%.1f", amount / 2.0);
        Component c = Component.text("-" + num + "❤", color).decoration(TextDecoration.BOLD, true);
        risingText(l, c, 1.0f, 0.9, 20);
    }
}

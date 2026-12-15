package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Theme;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.WeatherType;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Reel of Fate: how a power is rolled (roll.style: reel, the default since 1.36.0). It plays in the world in front
 * of the player, in four steps:
 *
 *  1. OPEN   - a dark window opens with a golden marker in the middle, and a reel of power cards pops in: every card is
 *              a power's icon on a back in its rarity's colour (grey Common, blue Rare, purple Epic, gold Legendary,
 *              red Mythic, violet VoidBorn). The reel is made with the real chances, so most cards are Common and
 *              VoidBorn hardly ever flies past (every rarity shows up at least now and then).
 *  2. SPIN   - the reel flies past the marker and slows down, ticking every time a card crosses it, the ticks getting
 *              higher as it slows. In the last stretch a heartbeat joins in and the card under the marker shows its
 *              name. It stops somewhere on a card, often with a rarer power right after it ("so close").
 *  3. SETTLE - a breath, then the reel slides that card into the middle with a clunk: the card lights up in its
 *              rarity's colour with a little fanfare and its real odds ("✔ LEGENDARY · 1 in 13").
 *  4. REVEAL - every other card drops out of the reel, the power grows in the middle under its rarity, fireworks of
 *              light go off (more for rarer ones, roll.fireworks), from Legendary up a pillar of light and the
 *              player's own sky turns dark (roll.dramatic-sky), its 3 abilities circle it and sink into it, then it
 *              flies into the player: Reveal (title, chat card, announcement).
 *
 * The power was decided (and saved) before any of this starts (RollManager.start), and how long the reel spins has
 * nothing to do with what it lands on, so nobody can tell early. Sneaking skips to the reveal (roll.skippable). The
 * window faces open space and gets narrower in tight spaces and lower under low ceilings. Every part is a display
 * entity, so nothing can hurt anyone.
 */
final class ReelSession extends BukkitRunnable implements RollAnimation {

    private enum Phase { OPEN, SPIN, SETTLE, REVEAL }

    /** One card on the reel: the power's icon in front of a back in its rarity's colour. */
    private static final class Card {
        final Power power;
        final ItemDisplay icon;
        final TextDisplay back;
        /** Until this age the card is still popping in, so the reel leaves its size alone. */
        final int readyAt;
        double lastX = Double.NaN;

        Card(Power power, ItemDisplay icon, TextDisplay back, int readyAt) {
            this.power = power;
            this.icon = icon;
            this.back = back;
            this.readyAt = readyAt;
        }
    }

    private static final double TAU = Math.PI * 2;
    /** How far in front of the player the reel stands, at most (closer when a wall is in the way). */
    private static final double MAX_DISTANCE = 4.6;
    /** Ticks for the window to open and the cards to pop in. */
    private static final int OPEN_TICKS = 26;
    /** Once the reel has stopped: a breath, then it slides the card into the middle. */
    private static final int HOLD_TICKS = 7;
    private static final int SLIDE_TICKS = 9;
    /** How big an icon is at the middle of the reel (they get smaller toward the ends). */
    private static final float ICON = 0.95f;
    private static final Color BRAND = Color.fromRGB(0xB98CFF);
    private static final Color GOLD = Color.fromRGB(0xFFD54A);
    private static final Color PANEL = Color.fromRGB(0x0B0714);
    /** How many fireworks of light go off when the power is revealed (Common to VoidBorn). */
    private static final int[] FIREWORKS = {1, 2, 3, 5, 7, 10};
    /** The steps of the major scale in semitones (see note), and the notes of a fanfare (do mi sol do mi sol do). */
    private static final int[] MAJOR = {0, 2, 4, 5, 7, 9, 11};
    private static final int[] ARPEGGIO = {0, 2, 4, 7, 9, 11, 14};
    /** Light in each rarity's colour, for sparks, bursts and shockwaves (they take a Theme). */
    private static final Theme[] TIER_THEMES = new Theme[Rarity.values().length];

    static {
        for (Rarity r : Rarity.values()) {
            int rgb = r.color().value();
            TIER_THEMES[r.ordinal()] = Theme.of(rgb, mix(rgb, 0x000000, 0.45), mix(rgb, 0xFFFFFF, 0.55),
                    Material.GLASS, Material.GLASS, "✦✧", Sound.BLOCK_AMETHYST_BLOCK_CHIME, Sound.BLOCK_AMETHYST_BLOCK_CHIME);
        }
    }

    private final MythicPowers plugin;
    private final RollManager manager;
    private final Player player;
    private final Power result;
    /** True on a player's very first power (no power before): a welcome instead of "fate rewritten". */
    private final boolean firstRoll;
    private final Displays dsp;
    private final boolean skippable;
    private final boolean sky;
    private final boolean glow;
    /** roll.fireworks: fireworks of light when the power is revealed. */
    private final boolean fireworks;

    /** Everything this roll put in the world, so it can always be cleaned up. */
    private final List<Display> scene = new ArrayList<>();

    private Location base;
    private Vector ahead;
    private Vector toPlayer;
    private Vector side;
    /** The middle of the window, where the marker is. */
    private Location center;
    /** Free space in front of the player, found while picking the way they face. */
    private double open = 7.5;
    /** Free height above the scene, and free space behind it (fireworks stay inside both). */
    private double ceiling = 6.5;
    private double behind = 2.0;
    /** Blocks between two cards, how much smaller everything is in a tight space (1 = full size), half the window. */
    private double spacing = 0.92;
    private double zoom = 1.0;
    private double halfWidth = 3.3;
    /** How many cards fit on each side of the marker. */
    private double visibleSlots = 3.6;
    private float cardW = 0.74f;
    private float cardH = 0.96f;
    private BossBar bar;

    private Phase phase = Phase.OPEN;
    /** Ticks in the current phase, and since the start. */
    private int tick;
    private int age;
    /** Until this age the action bar shows something that matters (no "sneak to skip" over it). */
    private int quietUntil;
    private boolean done;
    private boolean skipped;
    private boolean skyChanged;

    // ---------------------------------------------------------------- the reel
    /** Every card on the reel, in order; the one at index winner is the rolled power. */
    private final List<Power> strip = new ArrayList<>();
    /** The powers a card can show, and how likely each one is (its real chance, every rarity at least 4%). */
    private final List<Power> cardPool = new ArrayList<>();
    private final List<Double> cardWeight = new ArrayList<>();
    private double cardTotal;
    private int winner;
    /** True if a rarer power sits right after the winning card (the reel then stops close to it). */
    private boolean teaseAfter;
    /** Where the reel is: the card index under the marker (between two cards when it isn't an integer). */
    private double pos;
    private double startPos;
    private double endPos;
    private double slideFrom;
    private int spinTicks;
    private int lastUnder = Integer.MIN_VALUE;
    private int lastClick = -10;
    private boolean plateBlank = true;
    /** The cards in the window right now, by their index on the reel. */
    private final Map<Integer, Card> shown = new HashMap<>();

    private TextDisplay panel;
    private TextDisplay frameTop;
    private TextDisplay frameBottom;
    private TextDisplay marker;
    private TextDisplay arrowTop;
    private TextDisplay arrowBottom;
    private TextDisplay plate;
    private TextDisplay banner;

    // ---------------------------------------------------------------- the reveal
    /** The rolled power's icon once the reel has stopped. */
    private ItemDisplay hero;
    private final List<TextDisplay> names = new ArrayList<>();
    private boolean[] absorbed = new boolean[0];
    private int shots;

    ReelSession(MythicPowers plugin, RollManager manager, Player player, Power result, boolean firstRoll) {
        this.plugin = plugin;
        this.manager = manager;
        this.player = player;
        this.result = result;
        this.firstRoll = firstRoll;
        this.dsp = plugin.displays();
        this.skippable = plugin.getConfig().getBoolean("roll.skippable", true);
        this.sky = plugin.getConfig().getBoolean("roll.dramatic-sky", true);
        this.glow = plugin.getConfig().getBoolean("vfx.glow-outlines", true);
        this.fireworks = plugin.getConfig().getBoolean("roll.fireworks", true);
    }

    @Override
    public Player player() { return player; }

    // =====================================================================================
    //                                       SETUP
    // =====================================================================================

    @Override
    public void begin() {
        float yaw = bestYaw();
        Location stand = player.getLocation();
        stand.setYaw(yaw);
        stand.setPitch(2f);
        player.teleport(stand);

        double rad = Math.toRadians(yaw);
        ahead = new Vector(-Math.sin(rad), 0, Math.cos(rad));
        toPlayer = ahead.clone().multiply(-1);
        side = new Vector(-ahead.getZ(), 0, ahead.getX());
        double distance = clamp(open - 1.2, 2.8, MAX_DISTANCE);
        behind = Math.max(0.3, open - distance - 0.3);
        base = stand.clone().add(ahead.clone().multiply(distance));
        base.setYaw(0f);
        base.setPitch(0f);
        ceiling = headroom(base);

        // closer = narrower, so the whole reel always fits in view; under a low ceiling it hangs lower
        spacing = clamp(distance * 0.2, 0.62, 0.92);
        zoom = spacing / 0.92;
        halfWidth = spacing * 3.6;
        visibleSlots = halfWidth / spacing;
        cardW = (float) (0.74 * zoom);
        cardH = (float) (0.96 * zoom);
        double centerY = clamp(ceiling - 0.9, 1.05, 1.7);
        center = base.clone().add(0, centerY, 0);

        buildPool();
        buildStrip();

        bar = BossBar.bossBar(Component.text("✦ The Reel of Fate ✦", TextColor.color(0xE0C3FF)).decoration(TextDecoration.BOLD, true),
                0f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
        player.showBossBar(bar);
        player.showTitle(Title.title(
                Component.text(firstRoll ? "✦ THE REEL OF FATE ✦" : "⟲ FATE REWRITTEN ⟳",
                        TextColor.color(firstRoll ? 0xE0C3FF : 0xFF7A7A)).decoration(TextDecoration.BOLD, true),
                Component.text(firstRoll ? "Every soul carries one power. Let's spin for yours." : "The reel spins again...",
                        NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1000), Duration.ofMillis(300))));

        sound(Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 1.0f);
        sound(Sound.BLOCK_END_PORTAL_FRAME_FILL, 0.8f, 0.8f);
        buildFrame();
        runTaskTimer(plugin, 1L, 1L);
    }

    /** Faces the player toward open space, so the reel isn't stuck inside a wall. */
    private float bestYaw() {
        float baseYaw = player.getLocation().getYaw();
        Location eye = player.getEyeLocation();
        float best = baseYaw;
        double bestDist = -1;
        for (int i = 0; i < 8; i++) {
            float offset = ((i + 1) / 2) * 45f * (i % 2 == 1 ? 1 : -1);
            float yaw = baseYaw + offset;
            double rad = Math.toRadians(yaw);
            Vector dir = new Vector(-Math.sin(rad), 0, Math.cos(rad));
            double d = Math.min(clearance(eye, dir), clearance(eye.clone().add(0, -1.0, 0), dir));
            if (d >= 7.0) {
                open = d;
                return yaw;
            }
            if (d > bestDist) {
                bestDist = d;
                best = yaw;
            }
        }
        open = Math.max(0, bestDist);
        return best;
    }

    private static double clearance(Location from, Vector dir) {
        RayTraceResult r = from.getWorld().rayTraceBlocks(from, dir, 7.5, FluidCollisionMode.NEVER, true);
        return r == null ? 7.5 : r.getHitPosition().distance(from.toVector());
    }

    /** Free height above the scene's ground, looking up from head height (at most 6.5 blocks). */
    private static double headroom(Location ground) {
        Location from = ground.clone().add(0, 1.0, 0);
        RayTraceResult r = from.getWorld().rayTraceBlocks(from, new Vector(0, 1, 0), 5.5, FluidCollisionMode.NEVER, true);
        return r == null ? 6.5 : 1.0 + r.getHitPosition().distance(from.toVector());
    }

    /**
     * The powers a card can show: every one that can be rolled (and the rolled one), each as likely as its real chance,
     * except that every rarity shows up at least 4% of the time, split between its powers.
     */
    private void buildPool() {
        int n = Rarity.values().length;
        double[] share = new double[n];
        int[] count = new int[n];
        for (Power p : Power.values()) {
            double c = plugin.powers().chance(p);
            if (c <= 0 && p != result) continue;
            share[p.rarity().ordinal()] += Math.max(0, c);
            count[p.rarity().ordinal()]++;
        }
        for (Power p : Power.values()) {
            if (plugin.powers().chance(p) <= 0 && p != result) continue;
            int o = p.rarity().ordinal();
            double w = Math.max(share[o], 0.04) / Math.max(1, count[o]);
            cardPool.add(p);
            cardWeight.add(w);
            cardTotal += w;
        }
    }

    /** A random card (never the power in not, if it can help it). */
    private Power randomCard(ThreadLocalRandom rnd, Power not) {
        for (int tries = 0; tries < 8 && cardTotal > 0; tries++) {
            double x = rnd.nextDouble() * cardTotal;
            Power pick = cardPool.get(cardPool.size() - 1);
            for (int i = 0; i < cardPool.size(); i++) {
                x -= cardWeight.get(i);
                if (x <= 0) {
                    pick = cardPool.get(i);
                    break;
                }
            }
            if (pick != not) return pick;
        }
        Power[] all = Power.values();
        for (int tries = 0; tries < 8; tries++) {
            Power p = all[rnd.nextInt(all.length)];
            if (p != not) return p;
        }
        return result;
    }

    /** A power rarer than r for the "so close" card (the next rarity up most often), or null if there is none. */
    private Power rarerThan(Rarity r, ThreadLocalRandom rnd) {
        List<Power> list = new ArrayList<>();
        List<Integer> weight = new ArrayList<>();
        int total = 0;
        for (Power p : cardPool) {
            int up = p.rarity().ordinal() - r.ordinal();
            if (up <= 0 || p == result) continue;
            int w = up == 1 ? 3 : up == 2 ? 2 : 1;
            list.add(p);
            weight.add(w);
            total += w;
        }
        if (total == 0) return null;
        int x = rnd.nextInt(total);
        for (int i = 0; i < list.size(); i++) {
            x -= weight.get(i);
            if (x < 0) return list.get(i);
        }
        return list.get(list.size() - 1);
    }

    /** Fills the reel. About 40 cards fly past, and how long it spins doesn't depend on where it stops. */
    private void buildStrip() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        winner = 38 + rnd.nextInt(6);
        int size = winner + 8;
        for (int i = 0; i < size; i++) strip.add(i == winner ? result : randomCard(rnd, null));
        Rarity r = result.rarity();
        // so close: often a rarer power sits right after the card it lands on (and sometimes right before it)
        if (r != Rarity.SECRET && rnd.nextDouble() < 0.55) {
            Power tease = rarerThan(r, rnd);
            if (tease != null) {
                strip.set(winner + 1, tease);
                teaseAfter = true;
            }
        }
        if (r != Rarity.SECRET && rnd.nextDouble() < 0.3) {
            Power tease = rarerThan(r, rnd);
            if (tease != null) strip.set(winner - 1, tease);
        }
        // never the very same power right beside it
        if (strip.get(winner - 1) == result) strip.set(winner - 1, randomCard(rnd, result));
        if (strip.get(winner + 1) == result) strip.set(winner + 1, randomCard(rnd, result));

        startPos = 3.0;
        // it stops somewhere on the card; with a rarer one right after it, it stops close to that one
        double land = teaseAfter ? 0.24 + rnd.nextDouble(0.17) : rnd.nextDouble(-0.38, 0.38);
        endPos = winner + land;
        spinTicks = 116 + rnd.nextInt(18);
        pos = startPos;
    }

    /** The dark window, its violet frame, the golden marker with its arrows, and the name plate under it. */
    private void buildFrame() {
        float w = (float) (2 * halfWidth + 0.5);
        float h = cardH + 0.45f;
        double edge = h / 2.0;
        Location front = center.clone().add(toPlayer.clone().multiply(0.14));
        panel = own(dsp.quad(center.clone().add(ahead.clone().multiply(0.12)), PANEL, 175,
                Displays.quadTf(new Quaternionf(), 0.01f, h, new Vector3f()), Display.Billboard.CENTER, 0));
        frameTop = own(dsp.quad(center.clone().add(0, edge, 0).add(ahead.clone().multiply(0.1)), BRAND, 230,
                Displays.quadTf(new Quaternionf(), 0.01f, 0.035f, new Vector3f()), Display.Billboard.CENTER, 0));
        frameBottom = own(dsp.quad(center.clone().add(0, -edge, 0).add(ahead.clone().multiply(0.1)), BRAND, 230,
                Displays.quadTf(new Quaternionf(), 0.01f, 0.035f, new Vector3f()), Display.Billboard.CENTER, 0));
        dsp.animate(panel, Displays.quadTf(new Quaternionf(), w, h, new Vector3f()), 7, 1);
        dsp.animate(frameTop, Displays.quadTf(new Quaternionf(), w, 0.035f, new Vector3f()), 7, 1);
        dsp.animate(frameBottom, Displays.quadTf(new Quaternionf(), w, 0.035f, new Vector3f()), 7, 1);

        float mw = (float) (0.045 * zoom);
        marker = own(dsp.quad(front, GOLD, 235, Displays.quadTf(new Quaternionf(), mw, 0.01f, new Vector3f()),
                Display.Billboard.CENTER, 0));
        dsp.animate(marker, Displays.quadTf(new Quaternionf(), mw, h - 0.08f, new Vector3f()), 5, 6);
        float arrow = (float) (1.1 * zoom);
        arrowTop = own(dsp.text(front.clone().add(0, edge + 0.06, 0),
                Component.text("▼", TextColor.color(GOLD.asRGB())).decoration(TextDecoration.BOLD, true), 0.01f,
                Display.Billboard.CENTER, 0));
        arrowBottom = own(dsp.text(front.clone().add(0, -edge - 0.36 * zoom, 0),
                Component.text("▲", TextColor.color(GOLD.asRGB())).decoration(TextDecoration.BOLD, true), 0.01f,
                Display.Billboard.CENTER, 0));
        dsp.animate(arrowTop, scaleTf(arrow), 4, 8);
        dsp.animate(arrowBottom, scaleTf(arrow), 4, 8);

        plate = own(dsp.text(platePoint(), Component.text("…", NamedTextColor.GRAY), 0.7f, Display.Billboard.CENTER, 0));
        plate.setBackgroundColor(Color.fromARGB(150, 12, 0, 28));
        plate.setLineWidth(300);
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 2.6, 10, BRAND, Color.WHITE);
    }

    /** Where the name plate stands: under the window (never in the ground). */
    private Location platePoint() {
        double y = Math.max(base.getY() + 0.12, center.getY() - (cardH + 0.45) / 2.0 - 0.95 * zoom);
        Location l = center.clone().add(toPlayer.clone().multiply(0.12));
        l.setY(y);
        return l;
    }

    // =====================================================================================
    //                                     MAIN LOOP
    // =====================================================================================

    @Override
    public void run() {
        if (done) return;
        if (!player.isOnline()) {
            stop();
            cleanup();
            manager.finished(player);
            return;
        }
        if (!player.getWorld().equals(base.getWorld()) || player.getLocation().distanceSquared(base) > 24 * 24) {
            // teleported away in the middle of it: give them their power right away
            finish();
            return;
        }
        age++;
        tick++;
        if (skippable && phase != Phase.REVEAL && age >= 24 && age >= quietUntil && age % 40 == 24) {
            player.sendActionBar(Component.text("⇩ Sneak to skip", NamedTextColor.DARK_GRAY));
        }
        switch (phase) {
            case OPEN -> openTick();
            case SPIN -> spinTick();
            case SETTLE -> settleTick();
            case REVEAL -> revealTick();
        }
    }

    // =====================================================================================
    //                              1. OPEN: the window and the reel
    // =====================================================================================

    private void openTick() {
        // the cards pop in from the middle out
        if (tick >= 5) layout(startPos);
        if (tick % 3 == 0) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            Location from = center.clone().add(side.clone().multiply(rnd.nextDouble(-halfWidth, halfWidth)))
                    .add(0, rnd.nextDouble(-1.2, 1.2), 0).add(ahead.clone().multiply(rnd.nextDouble(0.5, 1.5)));
            dsp.spark(from, center, BRAND, 220, 0.12f, 8);
        }
        if (tick >= OPEN_TICKS) startSpin();
    }

    // =====================================================================================
    //                                 2. SPIN: the reel turns
    // =====================================================================================

    private void startSpin() {
        phase = Phase.SPIN;
        tick = 0;
        pos = startPos;
        sound(Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.2f);
        sound(Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 1.4f);
    }

    private void spinTick() {
        double u = Math.min(1.0, tick / (double) spinTicks);
        // fast at first, then slower and slower (a long, tense stop)
        double eased = 1 - Math.pow(1 - u, 4);
        double before = pos;
        pos = startPos + (endPos - startPos) * eased;
        double speed = pos - before;
        layout(pos);
        underMarker(u, speed);
        if (speed > 0.3) trail(speed);
        if (u > 0.72 && tick % 10 == 0) sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f, 0.9f + (float) u * 0.4f);
        bar.progress((float) clamp(eased, 0, 1));
        if (tick >= spinTicks) {
            phase = Phase.SETTLE;
            tick = 0;
            slideFrom = pos;
            // the reel stops: a soft clunk, then a breath before it settles
            sound(Sound.BLOCK_ANVIL_LAND, 0.25f, 1.9f);
        }
    }

    /** A card crossed the marker: a tick (higher as the reel slows), the marker takes its colour, the plate its name. */
    private void underMarker(double u, double speed) {
        int under = (int) Math.floor(pos + 0.5);
        if (under == lastUnder) return;
        lastUnder = under;
        Power p = under >= 0 && under < strip.size() ? strip.get(under) : null;
        if (p == null) return;
        if (age - lastClick >= 2) {
            lastClick = age;
            sound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.55f, (float) (0.8 + u * 1.0));
        }
        if (marker != null) marker.setBackgroundColor(argb(235, rarityColor(p.rarity())));
        // the name only once it is slow enough to read
        if (plate != null) {
            if (speed < 0.3) {
                plate.text(nameFor(p));
                plateBlank = false;
            } else if (!plateBlank) {
                plate.text(Component.text("…", NamedTextColor.GRAY));
                plateBlank = true;
            }
        }
    }

    /** At speed: streaks of light race along the frame. */
    private void trail(double speed) {
        double edge = (cardH + 0.45) / 2.0;
        for (int i = 0; i < 2; i++) {
            double y = i == 0 ? edge : -edge;
            Location from = center.clone().add(side.clone().multiply(halfWidth)).add(0, y, 0).add(toPlayer.clone().multiply(0.05));
            Location to = from.clone().add(side.clone().multiply(-Math.min(halfWidth * 2, speed * 6)));
            dsp.spark(from, to, i == 0 ? BRAND : Color.WHITE, 200, 0.08f, 6);
        }
    }

    // =====================================================================================
    //                            3. SETTLE: into the middle
    // =====================================================================================

    private void settleTick() {
        int t = tick - HOLD_TICKS;
        if (t >= 1 && t <= SLIDE_TICKS) {
            double u = t / (double) SLIDE_TICKS;
            double e = u * u * (3 - 2 * u);
            pos = slideFrom + (winner - slideFrom) * e;
            layout(pos);
        }
        if (t == SLIDE_TICKS + 1) lockIn();
        if (t >= SLIDE_TICKS + 8) startReveal();
    }

    /** The card is in the middle: it lights up in its rarity's colour, a fanfare plays and the odds show. */
    private void lockIn() {
        Rarity r = result.rarity();
        Color rc = rarityColor(r);
        Card c = shown.get(winner);
        dsp.flash(center, Color.WHITE, 2.0f * (float) zoom, 5);
        dsp.flash(center, rc, 3.2f * (float) zoom, 9);
        TextDisplay ring = own(dsp.roundRing(center.clone().add(toPlayer.clone().multiply(0.1)), rc, 0.5f, 240, 12));
        if (ring != null) dsp.animate(ring, Displays.roundTf((float) (cardH * 2.6 / 0.2)), 8, 1);
        if (c != null && c.back.isValid()) c.back.setBackgroundColor(argb(235, rc));
        if (marker != null) marker.setBackgroundColor(argb(240, rc));
        if (plate != null) plate.text(nameFor(result));
        dsp.shockwave(center, TIER_THEMES[r.ordinal()], 0.3, 2.4, 18, 8, 0.2f);
        bar.name(r.display());
        bar.color(barColor(r));
        bar.progress(1f);
        // a little fanfare that ends on a high note: two notes for Common, all seven for VoidBorn
        fanfare(Sound.BLOCK_NOTE_BLOCK_BELL, 2 + r.ordinal(), 0.8f);
        String chance = oneIn(r);
        Component locked = Component.text("✔ ", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true).append(r.display());
        if (!chance.isEmpty()) locked = locked.append(Component.text("  ·  " + chance, NamedTextColor.GRAY));
        actionBar(locked);
    }

    // =====================================================================================
    //                            4. REVEAL: the power becomes yours
    // =====================================================================================

    private void startReveal() {
        phase = Phase.REVEAL;
        tick = 0;
        Theme t = result.theme();
        Rarity r = result.rarity();
        Color rc = rarityColor(r);

        // every other card drops out of the reel, the ones beside the power last
        Card win = shown.remove(winner);
        for (Map.Entry<Integer, Card> e : shown.entrySet()) {
            dropCard(e.getValue(), Math.max(0, 5 - Math.abs(e.getKey() - winner)));
        }
        shown.clear();

        // the power takes the stage, under its rarity
        if (win != null && win.icon.isValid()) {
            hero = win.icon;
            shrinkAway(win.back, 10);
        } else {
            hero = own(dsp.item(center.clone().add(toPlayer.clone().multiply(0.06)), Heads.of(result),
                    Displays.orbTf(new Quaternionf(), 0.01f), 0));
            hero.setBillboard(Display.Billboard.CENTER);
        }
        dsp.glide(hero, heroPoint(), 6, 1);
        dsp.animate(hero, Displays.orbTf(new Quaternionf(), 1.7f * (float) zoom), 8, 1);
        if (glow) {
            hero.setGlowing(true);
            hero.setGlowColorOverride(t.rawPrimary());
        }
        for (TextDisplay d : new TextDisplay[]{panel, frameTop, frameBottom, marker, arrowTop, arrowBottom}) {
            if (d != null) shrinkAway(d, 8);
        }
        panel = null;
        frameTop = null;
        frameBottom = null;
        marker = null;
        arrowTop = null;
        arrowBottom = null;
        if (plate != null) {
            plate.text(nameFor(result));
            dsp.animate(plate, scaleTf(0.9f), 6, 1);
        }
        Component rarity = Component.text("★".repeat(r.stars()) + " " + r.label().toUpperCase(Locale.ROOT) + " " + "★".repeat(r.stars()),
                r.color()).decoration(TextDecoration.BOLD, true);
        banner = own(dsp.text(center.clone().add(0, 0.95 * zoom, 0).add(toPlayer.clone().multiply(0.25)), rarity, 0.01f,
                Display.Billboard.CENTER, 0));
        dsp.animate(banner, scaleTf((float) ((r.ordinal() >= Rarity.LEGENDARY.ordinal() ? 1.5 : 1.15) * zoom)), 6, 1);

        Location mid = heroPoint();
        dsp.flash(mid, Color.WHITE, 3f, 7);
        dsp.flash(mid, t.primary(), 4.2f, 10);
        dsp.shockwave(mid, t, 0.4, 3.2, 24, 10, 0.24f);
        dsp.burst(mid, t, 22, 2.4, 12);
        dsp.runeCircle(base.clone().add(0, 0.25, 0), t, 1.8, 8, 60, 1.1f, 0);
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 3.0 + r.ordinal() * 0.5, 12, rc, Color.WHITE);
        // the rarer it is, the bigger it gets
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) {
            dsp.pillar(base.clone(), t.primary(), 140, 1.4f + (r.ordinal() - 3) * 0.4f, 18f, 4, 40);
            dsp.pillar(base.clone(), t.accent(), 240, 0.4f, 20f, 3, 36);
            notifyNearby(r);
            if (sky) {
                // the player's own sky darkens: dusk for Legendary, night for Mythic, a storm for VoidBorn
                player.setPlayerTime(r == Rarity.LEGENDARY ? 12800L : 18000L, false);
                if (r == Rarity.SECRET) player.setPlayerWeather(WeatherType.DOWNFALL);
                skyChanged = true;
            }
        }
        if (r.ordinal() >= Rarity.MYTHIC.ordinal()) {
            for (int i = 0; i < 4; i++) {
                double a = i * TAU / 4 + 0.4;
                Location g = base.clone().add(side.clone().multiply(Math.cos(a) * 3)).add(ahead.clone().multiply(Math.sin(a) * 2));
                dsp.strike(g, rc, Color.WHITE, 0.4f, 16, 10);
            }
        }
        if (r == Rarity.SECRET) dsp.voidHole(mid.clone().add(ahead.clone().multiply(1.4)), t, 3.0f, 40);
        bar.name(result.title());
        bar.color(barColor(r));
        bar.overlay(BossBar.Overlay.PROGRESS);
        bar.progress(1f);
        sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        sound(t.cast(), 1f, 1f);
        sound(Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 0.9f);
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.2f);
        if (r == Rarity.SECRET) sound(Sound.ENTITY_WARDEN_SONIC_BOOM, 0.8f, 0.7f);
        absorbed = new boolean[Power.SLOTS];
        int count = FIREWORKS[r.ordinal()];
        shots = !fireworks ? 0 : skipped ? (count + 1) / 2 : count;
    }

    /** A card leaves the reel: it falls and shrinks away (later the closer it was to the power). */
    private void dropCard(Card c, int delay) {
        if (c.icon.isValid()) {
            Location down = c.icon.getLocation().add(0, -1.6, 0).add(ahead.clone().multiply(0.4));
            dsp.glide(c.icon, down, 8, 1 + delay);
            dsp.animate(c.icon, Displays.orbTf(new Quaternionf().rotateZ(1.5f), 0.01f), 8, 1 + delay);
            removeLater(c.icon, 10 + delay);
        }
        if (c.back.isValid()) {
            Location down = c.back.getLocation().add(0, -1.6, 0).add(ahead.clone().multiply(0.4));
            dsp.glide(c.back, down, 8, 1 + delay);
            dsp.animate(c.back, Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f()), 8, 1 + delay);
            removeLater(c.back, 10 + delay);
        }
    }

    /** Where the power floats once it is revealed: the middle of the window, a little toward the player. */
    private Location heroPoint() {
        return center.clone().add(toPlayer.clone().multiply(0.3));
    }

    private void revealTick() {
        Theme t = result.theme();
        int n = Power.SLOTS;
        int gap = skipped ? 2 : 3;
        int first = 10;
        int absorbStart = first + gap * n + (skipped ? 6 : 14);
        // its abilities appear around it, circle it, then sink into it one by one
        for (int j = 0; j < n; j++) {
            if (tick == first + gap * j) spawnName(j, n);
            if (tick == absorbStart + 4 * j) absorbName(j, n);
        }
        if (tick % 2 == 0) placeNames(n, gap, first);
        // fireworks of light (roll.fireworks), in the power's colours and the rarity's
        int every = skipped ? 3 : 4;
        if (tick >= 3 && (tick - 3) % every == 0) {
            int j = (tick - 3) / every;
            if (j < shots) firework(j, j % 2 == 0 ? t : TIER_THEMES[result.rarity().ordinal()]);
        }
        int flyAt = absorbStart + 4 * n + 4;
        if (tick < flyAt && tick % 3 == 0) {
            Fx.ring(heroPoint(), toPlayer, (0.9 + (tick % 12) * 0.05) * zoom, 14, tick * 0.2, t.primary(), 0.9f);
        }
        if (tick == flyAt) flyToPlayer();
        if (tick >= flyAt + 9) finish();
    }

    /** "• Spear of Nothing" (the ultimate: "✦ Devourer of Stars") appears around the power ("• ? ? ?" if not chosen yet). */
    private void spawnName(int j, int n) {
        Theme t = result.theme();
        int number = plugin.powers().chosen(player, j + 1);
        AbilitySpec a = number > 0 ? plugin.powers().spec(result, number) : null;
        boolean ult = Power.isUltimateSlot(j + 1);
        Component c = Component.text((ult ? "✦ " : "• ") + (a != null ? a.name() : "? ? ?"), t.text()).decoration(TextDecoration.BOLD, ult);
        TextDisplay d = own(dsp.text(heroPoint(), c, 0.01f, Display.Billboard.CENTER, 0));
        Location at = namePoint(j, n);
        dsp.glide(d, at, 4, 1);
        dsp.animate(d, scaleTf((float) ((ult ? 0.7 : 0.58) * zoom)), 4, 1);
        names.add(d);
        dsp.sprite(at, t.accent(), 230, 0.3f, 8);
        sound(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, note(6 + j));
    }

    /** The ability names circle the power slowly (each once it has arrived). */
    private void placeNames(int n, int gap, int first) {
        for (int j = 0; j < names.size(); j++) {
            if (j < absorbed.length && absorbed[j]) continue;
            if (tick < first + gap * j + 5) continue;
            TextDisplay d = names.get(j);
            if (!d.isValid()) continue;
            d.setTeleportDuration(2);
            d.teleport(namePoint(j, n));
        }
    }

    private Location namePoint(int j, int n) {
        double a = tick * 0.07 + j * TAU / Math.max(1, n) + Math.PI / 2;
        return heroPoint().add(side.clone().multiply(Math.cos(a) * 1.5 * zoom)).add(0, Math.sin(a) * 0.95 * zoom, 0)
                .add(toPlayer.clone().multiply(0.1));
    }

    /** One ability sinks into the power, which swells a little more each time, one note higher each time. */
    private void absorbName(int j, int n) {
        if (j >= names.size()) return;
        Theme t = result.theme();
        if (j < absorbed.length) absorbed[j] = true;
        TextDisplay d = names.get(j);
        dsp.glide(d, heroPoint(), 4, 1);
        dsp.animate(d, scaleTf(0.01f), 4, 1);
        removeLater(d, 6);
        float share = (j + 1) / (float) Math.max(1, n);
        dsp.flash(heroPoint(), t.accent(), (1.2f + 0.6f * share) * (float) zoom, 5);
        if (hero != null) {
            dsp.animate(hero, Displays.orbTf(new Quaternionf().rotateZ(0.6f * share), (1.7f + 0.36f * share) * (float) zoom), 3, 1);
        }
        sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, note(7 + j));
        sound(Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 1.2f + 0.6f * share);
    }

    /** The power flies into the player's chest. */
    private void flyToPlayer() {
        Theme t = result.theme();
        Location chest = player.getEyeLocation().add(0, -0.45, 0);
        if (hero != null) {
            dsp.glide(hero, chest, 8, 1);
            dsp.animate(hero, Displays.orbTf(new Quaternionf().rotateZ(3f), 0.08f), 8, 1);
        }
        Fx.line(heroPoint(), chest, 0.3, t.primary(), 1.0f);
        if (plate != null) shrinkAway(plate, 5);
        if (banner != null) shrinkAway(banner, 6);
        sound(Sound.ENTITY_ILLUSIONER_CAST_SPELL, 1f, 1.2f);
        sound(Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.6f);
        // it's theirs: a major chord
        chord(Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f);
    }

    // =====================================================================================
    //                                  THE CARDS ON THE REEL
    // =====================================================================================

    /** Shows the cards around position at on the reel: new ones pop in, ones that left the window go away. */
    private void layout(double at) {
        int lo = (int) Math.ceil(at - visibleSlots);
        int hi = (int) Math.floor(at + visibleSlots);
        Iterator<Map.Entry<Integer, Card>> it = shown.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Card> e = it.next();
            int i = e.getKey();
            if (i < lo || i > hi) {
                removeCard(e.getValue());
                it.remove();
            }
        }
        for (int i = Math.max(0, lo); i <= Math.min(strip.size() - 1, hi); i++) {
            double x = (i - at) * spacing;
            Card c = shown.get(i);
            if (c == null) shown.put(i, spawnCard(i, x));
            else placeCard(c, x);
        }
    }

    private Card spawnCard(int i, double x) {
        Power p = strip.get(i);
        Location at = slotPoint(x);
        float f = lens(x);
        // while the window opens they pop in from the middle out, later at once
        int delay = phase == Phase.OPEN ? 1 + (int) Math.round(Math.abs(x / spacing) * 2) : 1;
        TextDisplay back = own(dsp.quad(at.clone().add(ahead.clone().multiply(0.04)), cardColor(p), cardAlpha(x),
                Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f()), Display.Billboard.CENTER, 0));
        ItemDisplay icon = own(dsp.item(at.clone().add(toPlayer.clone().multiply(0.06)), Heads.of(p),
                Displays.orbTf(new Quaternionf(), 0.01f), 0));
        icon.setBillboard(Display.Billboard.CENTER);
        back.setTeleportDuration(2);
        icon.setTeleportDuration(2);
        dsp.animate(back, Displays.quadTf(new Quaternionf(), cardW * f, cardH * f, new Vector3f()), 3, delay);
        dsp.animate(icon, Displays.orbTf(new Quaternionf(), ICON * (float) zoom * f), 3, delay);
        Card c = new Card(p, icon, back, age + delay + 3);
        c.lastX = x;
        return c;
    }

    /** Moves a card to x along the reel: bigger and brighter the closer it is to the marker. */
    private void placeCard(Card c, double x) {
        boolean moved = Double.isNaN(c.lastX) || Math.abs(x - c.lastX) > 0.0005;
        c.lastX = x;
        if (!moved && age < c.readyAt) return;
        Location at = slotPoint(x);
        float f = lens(x);
        boolean sized = age >= c.readyAt;
        if (c.back.isValid()) {
            if (moved) c.back.teleport(at.clone().add(ahead.clone().multiply(0.04)));
            if (sized && moved) {
                c.back.setInterpolationDelay(0);
                c.back.setInterpolationDuration(2);
                c.back.setTransformation(Displays.quadTf(new Quaternionf(), cardW * f, cardH * f, new Vector3f()));
                c.back.setBackgroundColor(argb(cardAlpha(x), cardColor(c.power)));
            }
        }
        if (c.icon.isValid()) {
            if (moved) c.icon.teleport(at.clone().add(toPlayer.clone().multiply(0.06)));
            if (sized && moved) {
                c.icon.setInterpolationDelay(0);
                c.icon.setInterpolationDuration(2);
                c.icon.setTransformation(Displays.orbTf(new Quaternionf(), ICON * (float) zoom * f));
            }
        }
    }

    private void removeCard(Card c) {
        dsp.remove(c.icon);
        dsp.remove(c.back);
    }

    /** A point on the reel, x blocks to the right of the marker (as the player sees it). */
    private Location slotPoint(double x) {
        return center.clone().add(side.clone().multiply(x));
    }

    /** 1 at the marker, smaller toward the ends of the window. */
    private float lens(double x) {
        float e = (float) Math.min(1.0, Math.abs(x) / halfWidth);
        return 1f - 0.45f * e * e;
    }

    /** Card backs fade toward the ends of the window. */
    private int cardAlpha(double x) {
        double e = Math.min(1.0, Math.abs(x) / halfWidth);
        return (int) Math.round(clamp(165 - 105 * e, 50, 255));
    }

    /** A card's back: its rarity's colour, a little darker so the icon stands out. */
    private static Color cardColor(Power p) {
        return Color.fromRGB(mix(p.rarity().color().value(), 0x000000, 0.25));
    }

    // =====================================================================================
    //                                SKIP, FINISH, CLEANUP
    // =====================================================================================

    /** Sneaking skips to the reveal: the reel jumps to the power at once. */
    @Override
    public void skip() {
        if (done || phase == Phase.REVEAL || age < 20) return;
        skipped = true;
        Iterator<Map.Entry<Integer, Card>> it = shown.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Card> e = it.next();
            if (e.getKey() == winner) continue;
            removeCard(e.getValue());
            it.remove();
        }
        pos = winner;
        bar.name(result.rarity().display());
        startReveal();
        sound(Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.2f);
    }

    private void finish() {
        if (done) return;
        done = true;
        stop();
        cleanup();
        manager.finished(player);
        plugin.powers().setRolling(player, false);
        if (player.isOnline()) Reveal.play(plugin, player, result, true);
    }

    @Override
    public void stop() {
        try {
            cancel();
        } catch (IllegalStateException ignored) {
            // not scheduled
        }
    }

    @Override
    public void cleanup() {
        for (Display d : scene) dsp.remove(d);
        scene.clear();
        shown.clear();
        names.clear();
        hero = null;
        panel = null;
        frameTop = null;
        frameBottom = null;
        marker = null;
        arrowTop = null;
        arrowBottom = null;
        plate = null;
        banner = null;
        if (bar != null) player.hideBossBar(bar);
        if (skyChanged && player.isOnline()) {
            player.resetPlayerTime();
            player.resetPlayerWeather();
        }
        skyChanged = false;
    }

    // =====================================================================================
    //                              FIREWORKS OF LIGHT (roll.fireworks)
    // =====================================================================================

    /**
     * A firework of light: a spark shoots up from the ground beside the scene and bursts into a ball, a ring or a willow
     * in the colours of t. Display entities like every other effect, not a real rocket, so it can't hurt anyone. Left
     * out under a low ceiling. k picks the side (they take turns left and right) and the burst.
     */
    private void firework(int k, Theme t) {
        if (!fireworks || base == null) return;
        double top = Math.min(ceiling - 0.4, 6.2);
        if (top < 3.4) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double across = (k % 2 == 0 ? 1 : -1) * rnd.nextDouble(1.8, 4.2);
        Location at = base.clone().add(side.clone().multiply(across)).add(ahead.clone().multiply(rnd.nextDouble(0.1, behind)))
                .add(0, rnd.nextDouble(Math.max(3.0, top - 2.2), top), 0);
        Location from = new Location(at.getWorld(), at.getX(), base.getY() + 0.2, at.getZ());
        int rise = 7 + rnd.nextInt(4);
        TextDisplay rocket = own(dsp.roundOrb(from, Color.WHITE, 0.9f, 255, rise + 1));
        dsp.glide(rocket, at, rise, 1);
        dsp.spark(from, at, t.accent(), 230, 0.12f, rise);
        soundAt(from, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.9f, 0.9f + rnd.nextFloat() * 0.3f);
        int kind = k % 3;
        afterTicks(rise + 1L, () -> burstFirework(at, t, kind));
    }

    /** The burst: a ball of light, a ring that faces the player, or a willow of light that spreads out and falls. */
    private void burstFirework(Location at, Theme t, int kind) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        dsp.flash(at, Color.WHITE, 1.4f, 4);
        dsp.flash(at, t.primary(), 2.6f, 8);
        double size = 1.5 + rnd.nextDouble(0.7);
        int n = 16;
        switch (kind) {
            case 0 -> dsp.burst(at, t, n + 2, size, 12);
            case 1 -> {
                double turn = rnd.nextDouble(TAU);
                for (int i = 0; i < n; i++) {
                    double a = turn + i * TAU / n;
                    Location to = at.clone().add(side.clone().multiply(Math.cos(a) * size)).add(0, Math.sin(a) * size, 0);
                    dsp.spark(at, to, i % 2 == 0 ? t.primary() : t.accent(), 240, 0.17f, 11);
                }
                TextDisplay ring = own(dsp.roundRing(at, t.accent(), 0.5f, 230, 10));
                dsp.animate(ring, Displays.roundTf((float) (size * 2 / 0.2)), 6, 1);
            }
            default -> {
                for (int i = 0; i < n; i++) {
                    double a = i * TAU / n;
                    double spread = size * (0.6 + rnd.nextDouble(0.3));
                    Location to = at.clone().add(side.clone().multiply(Math.cos(a) * spread))
                            .add(ahead.clone().multiply(Math.sin(a) * spread * 0.6)).add(0, -1.0 - rnd.nextDouble(1.0), 0);
                    Color c = i % 3 == 0 ? Color.WHITE : (i % 3 == 1 ? t.primary() : t.accent());
                    dsp.spark(at, to, c, 230, 0.14f, 16 + rnd.nextInt(5));
                }
            }
        }
        soundAt(at, kind == 0 ? Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST : Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f,
                0.9f + rnd.nextFloat() * 0.2f);
        // and it crackles
        afterTicks(9L, () -> {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int i = 0; i < 4; i++) {
                Location glint = at.clone().add(r.nextDouble(-1.4, 1.4), r.nextDouble(-1.2, 0.8), r.nextDouble(-1.4, 1.4));
                dsp.sprite(glint, Color.WHITE, 240, 0.12f, 4);
            }
            soundAt(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8f, 1.0f + r.nextFloat() * 0.3f);
        });
    }

    // =====================================================================================
    //                                       HELPERS
    // =====================================================================================

    /** Remembers a display so cleanup always removes it (null when the server was too crowded to make it). */
    private <T extends Display> T own(T d) {
        if (d != null) scene.add(d);
        return d;
    }

    private void shrinkAway(Display d, int ticks) {
        dsp.animate(d, scaleTf(0.01f), ticks, 1);
        removeLater(d, ticks + 2);
    }

    private void removeLater(Display d, int ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> dsp.remove(d), Math.max(1, ticks));
    }

    private void sound(Sound s, float volume, float pitch) {
        player.playSound(player.getLocation(), s, volume, pitch);
    }

    /** A sound that comes from a place in the scene (a firework going up or bursting). Only this player hears it. */
    private void soundAt(Location at, Sound s, float volume, float pitch) {
        player.playSound(at, s, volume, pitch);
    }

    /** Runs a later step of the roll in this many ticks, unless the roll is over by then. */
    private void afterTicks(long ticks, Runnable step) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!done && player.isOnline()) step.run();
        }, Math.max(1L, ticks));
    }

    /** The major scale from F#3 (note-block pitch 0.5) up: degree 7 is pitch 1.0 and 14 is 2.0, as high as a sound goes. */
    private static float note(int degree) {
        int d = Math.max(0, Math.min(14, degree));
        int semitones = 12 * (d / 7) + MAJOR[d % 7];
        return (float) (0.5 * Math.pow(2, semitones / 12.0));
    }

    /** A little fanfare going up (do mi sol do...), two ticks a note, that always ends on the high do. */
    private void fanfare(Sound instrument, int count, float volume) {
        int notes = Math.max(1, Math.min(count, ARPEGGIO.length));
        int first = ARPEGGIO.length - notes;
        for (int i = 0; i < notes; i++) {
            float pitch = note(ARPEGGIO[first + i]);
            if (i == 0) sound(instrument, volume, pitch);
            else afterTicks(2L * i, () -> sound(instrument, volume, pitch));
        }
    }

    /** do, mi and sol at once: a major chord. */
    private void chord(Sound instrument, float volume) {
        sound(instrument, volume, note(7));
        sound(instrument, volume, note(9));
        sound(instrument, volume, note(11));
    }

    private void actionBar(Component c) {
        player.sendActionBar(c);
        quietUntil = age + 40;
    }

    /** Players close by see how rare the power is. */
    private void notifyNearby(Rarity r) {
        Component msg = Component.text("✦ " + player.getName() + "'s reel landed on ", NamedTextColor.GRAY).append(r.display());
        for (Player o : player.getWorld().getPlayers()) {
            if (o.equals(player) || o.getLocation().distanceSquared(player.getLocation()) > 48 * 48) continue;
            o.sendActionBar(msg);
        }
    }

    /** "1 in 13": the chance of rolling this rarity right now ("" if it can't be rolled). */
    private String oneIn(Rarity r) {
        double c = 0;
        for (Power p : Power.values()) {
            if (p.rarity() == r) c += plugin.powers().chance(p);
        }
        if (c <= 0) return "";
        return "1 in " + String.format(Locale.US, "%,d", Math.max(1L, Math.round(1 / c)));
    }

    private static Color rarityColor(Rarity r) {
        return Color.fromRGB(r.color().value());
    }

    private static Color argb(int alpha, Color c) {
        return Color.fromARGB(Math.max(0, Math.min(255, alpha)), c.getRed(), c.getGreen(), c.getBlue());
    }

    private static BossBar.Color barColor(Rarity r) {
        return switch (r) {
            case COMMON -> BossBar.Color.WHITE;
            case RARE -> BossBar.Color.BLUE;
            case EPIC -> BossBar.Color.PURPLE;
            case LEGENDARY -> BossBar.Color.YELLOW;
            case MYTHIC -> BossBar.Color.RED;
            case SECRET -> BossBar.Color.PINK;
        };
    }

    private static Transformation scaleTf(float s) {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf());
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** a mixed toward b by t (0 = a, 1 = b), as RGB. */
    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static Component nameFor(Power p) {
        return Component.text()
                .append(Heads.icon(p))
                .append(Component.text(" "))
                .append(p.title())
                .append(Component.newline())
                .append(p.rarity().display())
                .build();
    }
}

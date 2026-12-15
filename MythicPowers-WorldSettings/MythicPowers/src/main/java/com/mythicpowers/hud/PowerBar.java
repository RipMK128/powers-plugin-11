package com.mythicpowers.hud;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Passive;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;

/**
 * The bar above the hotbar (1.38.0; hud.style: compact, the default, or full). For every ability: the player's own key
 * for it, its own icon and a meter of ten pipes.
 *  - Ready: the meter glows in the power's colours with a light running along it, and flashes white for a moment when
 *    the ability comes back. A ready ultimate's meter is gold, with READY shining next to it.
 *  - Recharging: the meter fills up with the cooldown, its tip flickering where it charges, and the seconds left.
 *  - Locked: a chain and a grey meter of the kills so far (3/20).
 *  - Silenced: one red meter that drains away. Ashborn's rebirth shows at the end (lit while it is ready).
 * full also shows the power's name in its colours and every ability's name. hud.style: classic is the plain text bar
 * from before 1.38.0 (HudTask.classicBar).
 *
 * The pipes and the box line are in Minecraft's own pixel font (ascii.png), so every meter is exactly as wide as the next.
 */
final class PowerBar {

    /** Pipes in a meter: each one is a tenth. */
    private static final int CELLS = 10;
    private static final String PIPE = "|";

    private static final TextColor EMPTY = TextColor.color(0x3A3A3A);
    private static final TextColor WHITE = TextColor.color(0xFFFFFF);
    private static final TextColor BLACK = TextColor.color(0x000000);
    private static final TextColor GOLD = TextColor.color(0xFFD54A);
    private static final TextColor LOCKED = TextColor.color(0x9A9A9A);
    private static final TextColor SILENCE = TextColor.color(0xFF4D4D);

    /** Frames (bar updates, one every 4 ticks) a meter flashes white when its ability is ready again. */
    private static final int FLASH = 3;

    /** What the bar remembers about one player from one update to the next. */
    private static final class Memory {
        final boolean[] ready = new boolean[Power.SLOTS];
        /** The frame each slot was ready again (it flashes). */
        final long[] readySince = new long[Power.SLOTS];
        /** False until the first update: nothing flashes when the bar first shows. */
        boolean known;
        /** The longest the current silence was, so its meter drains from full. */
        double silenceTotal;
        /** The last frame this player's bar was made, to forget players who left. */
        long seen;

        Memory() {
            Arrays.fill(readySince, -1000L);
        }
    }

    private final MythicPowers plugin;
    private final Map<UUID, Memory> memory = new HashMap<>();

    PowerBar(MythicPowers plugin) {
        this.plugin = plugin;
    }

    /**
     * One player's bar.
     * @param tick the HUD task's run (the bar is sent every other run, so one frame is 4 ticks)
     * @param full true = also the power's name and every ability's name
     */
    Component render(Player p, Power power, long tick, boolean full) {
        long frame = tick / 2;
        PowerManager pm = plugin.powers();
        Theme t = power.theme();
        Memory m = memory.computeIfAbsent(p.getUniqueId(), k -> new Memory());
        m.seen = frame;
        // once a minute: forget the players who left
        if (frame % 300 == 0) memory.values().removeIf(x -> frame - x.seen > 300);

        TextComponent.Builder b = Component.text();
        b.append(Heads.icon(power));
        if (full) {
            b.append(Component.text(" "));
            b.append(gradient(Text.smallCaps(power.displayName()), bright(t.primary()), bright(t.accent())));
        }

        double sil = pm.silenceRemaining(p);
        if (sil > 0) {
            // silenced: one red meter that drains away
            m.silenceTotal = Math.max(m.silenceTotal, sil);
            b.append(Component.text("   ⛔ " + Text.smallCaps("Silenced") + " ", SILENCE));
            b.append(meter(sil / m.silenceTotal, SILENCE));
            b.append(Component.text(" " + Text.seconds(sil), SILENCE));
            return b.build();
        }
        m.silenceTotal = 0;

        int kills = pm.kills(p);
        Combo[] keys = pm.combos(p, power);
        for (int slot = 1; slot <= power.abilityCount(); slot++) {
            int s = slot - 1;
            boolean ult = Power.isUltimateSlot(slot);
            b.append(full ? Component.text("  │  ", NamedTextColor.DARK_GRAY) : Component.text("   "));
            Combo key = keys[s];
            int need = pm.requiredKills(power, slot);
            int number = pm.chosen(p, slot);
            if (kills < need) {
                // locked: a chain and how far the kills are
                m.ready[s] = false;
                b.append(Keys.shortCombo(key, NamedTextColor.DARK_GRAY));
                b.append(Component.text(" ⛓ ", NamedTextColor.DARK_GRAY));
                if (full && number > 0) {
                    b.append(Component.text(pm.spec(power, number).name() + " ", NamedTextColor.DARK_GRAY));
                }
                b.append(meter((double) kills / need, LOCKED));
                b.append(Component.text(" " + kills + "/" + need, NamedTextColor.DARK_GRAY));
                continue;
            }
            if (number == 0) {
                // only while players choose their abilities: unlocked, but nothing picked yet
                m.ready[s] = false;
                b.append(Keys.shortCombo(key, NamedTextColor.GOLD));
                b.append(Component.text(full ? " ✦ Choose it: /power choose" : " ✦?", NamedTextColor.GOLD));
                continue;
            }
            AbilitySpec a = pm.spec(power, number);
            if (!pm.abilityEnabled(power, number)) {
                m.ready[s] = false;
                b.append(Keys.shortCombo(key, NamedTextColor.DARK_GRAY));
                b.append(Component.text(full ? " ✖ " + a.name() + " (off)" : " ✖", NamedTextColor.DARK_RED));
                continue;
            }
            double rem = pm.remaining(p, slot);
            boolean ready = rem <= 0;
            // it just came back: it flashes white for a moment
            if (ready && !m.ready[s] && m.known) m.readySince[s] = frame;
            m.ready[s] = ready;
            boolean flash = ready && frame - m.readySince[s] < FLASH;
            TextColor keyColor = !ready ? NamedTextColor.GRAY : flash ? WHITE : ult ? GOLD : NamedTextColor.YELLOW;
            b.append(Keys.shortCombo(key, keyColor));
            b.append(Component.text(" "));
            b.append(Heads.icon(a.type()));
            b.append(Component.text(" "));
            if (full) b.append(Component.text(a.name() + " ", ready ? t.text() : NamedTextColor.GRAY));
            if (!ready) {
                // recharging: the meter fills up, its tip flickering where it charges
                double total = pm.cooldownSeconds(power, number);
                b.append(charging(total > 0 ? 1 - rem / total : 1, bright(t.primary()), frame));
                b.append(Component.text(" " + Text.seconds(rem), NamedTextColor.GRAY));
            } else if (ult) {
                // a ready ultimate: a gold meter with a quicker light, and READY shining next to it
                b.append(glowing(bright(t.accent()), GOLD, frame, 12, flash));
                b.append(Component.text(" "));
                b.append(shine(Text.smallCaps("Ready"), GOLD, frame));
            } else {
                // (the two abilities' lights run at different times)
                b.append(glowing(bright(t.secondary()), bright(t.primary()), frame + slot * 5L, 16, flash));
            }
        }

        // Ashborn's rebirth: lit while it is ready, else how long until it is
        if (pm.passiveOn(power) && power.passive().special() == Passive.Special.REBIRTH) {
            double r = pm.rebirthRemaining(p);
            TextColor c = r <= 0 ? t.text() : NamedTextColor.DARK_GRAY;
            b.append(full ? Component.text("  │  ", NamedTextColor.DARK_GRAY) : Component.text("   "));
            b.append(Component.text("❂", c));
            if (full) b.append(Component.text(" " + power.passive().name(), c));
            if (r > 0) {
                b.append(Component.text(" " + (r >= 60 ? (int) Math.ceil(r / 60) + "m" : Text.seconds(r)), NamedTextColor.DARK_GRAY));
            }
        }
        m.known = true;
        return b.build();
    }

    // ------------------------------------------------------------------ meters

    /** A meter of how far something is (0 to 1): `fill` up to there and dark after it, the pipe at the edge part-lit. */
    private static Component meter(double progress, TextColor fill) {
        double x = clamp(progress, 0, 1) * CELLS;
        return pipes(k -> mix(EMPTY, fill, clamp(x - k, 0, 1)));
    }

    /** A recharging meter: dimmer than a ready one, with its tip flickering where it charges. */
    private static Component charging(double progress, TextColor color, long frame) {
        double x = clamp(progress, 0, 1) * CELLS;
        int tip = Math.min(CELLS - 1, (int) x);
        TextColor fill = mix(color, BLACK, 0.35);
        boolean lit = (frame / 2) % 2 == 0;
        return pipes(k -> {
            double f = clamp(x - k, 0, 1);
            if (k == tip) return mix(EMPTY, lit ? color : fill, Math.max(0.4, f));
            return mix(EMPTY, fill, f);
        });
    }

    /**
     * A ready meter: the power's colours from one end to the other, with a light that runs along it once every `every`
     * frames (all white while it flashes).
     */
    private static Component glowing(TextColor from, TextColor to, long frame, int every, boolean flash) {
        if (flash) return pipes(k -> WHITE);
        int at = (int) (frame % every);
        return pipes(k -> {
            TextColor base = mix(from, to, (double) k / (CELLS - 1));
            int d = Math.abs(k - at);
            return d == 0 ? WHITE : d == 1 ? mix(base, WHITE, 0.5) : base;
        });
    }

    /** CELLS pipes, colour(k) each; pipes of the same colour side by side share one piece of text. */
    private static Component pipes(IntFunction<TextColor> colour) {
        TextComponent.Builder out = Component.text();
        TextColor run = null;
        int len = 0;
        for (int k = 0; k < CELLS; k++) {
            TextColor c = colour.apply(k);
            if (run != null && !c.equals(run)) {
                out.append(Component.text(PIPE.repeat(len), run));
                len = 0;
            }
            run = c;
            len++;
        }
        if (run != null) out.append(Component.text(PIPE.repeat(len), run));
        return out.build();
    }

    // ------------------------------------------------------------------ text and colours

    /** Text in one colour with a white shine running across it. */
    private static Component shine(String text, TextColor colour, long frame) {
        int n = text.length();
        int at = (int) (frame % (n + 6));
        TextComponent.Builder g = Component.text();
        for (int i = 0; i < n; i++) {
            int d = Math.abs(i - at);
            g.append(Component.text(String.valueOf(text.charAt(i)), d == 0 ? WHITE : d == 1 ? mix(colour, WHITE, 0.45) : colour));
        }
        return g.build();
    }

    /** Text whose letters fade from one colour to the other. */
    private static Component gradient(String text, TextColor from, TextColor to) {
        int n = text.length();
        TextComponent.Builder g = Component.text();
        for (int i = 0; i < n; i++) {
            g.append(Component.text(String.valueOf(text.charAt(i)), mix(from, to, n <= 1 ? 0 : (double) i / (n - 1))));
        }
        return g.build();
    }

    /** a and b mixed: 0 = a, 1 = b. */
    private static TextColor mix(TextColor a, TextColor b, double f) {
        double w = clamp(f, 0, 1);
        return TextColor.color(
                (int) Math.round(a.red() + (b.red() - a.red()) * w),
                (int) Math.round(a.green() + (b.green() - a.green()) * w),
                (int) Math.round(a.blue() + (b.blue() - a.blue()) * w));
    }

    /** A power's colour made light enough to read on the bar (a dark one is mixed with white, like Theme.text). */
    private static TextColor bright(Color c) {
        TextColor tc = TextColor.color(c.asRGB());
        double lum = (0.299 * tc.red() + 0.587 * tc.green() + 0.114 * tc.blue()) / 255.0;
        return lum >= 0.42 ? tc : mix(tc, WHITE, 0.45);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}

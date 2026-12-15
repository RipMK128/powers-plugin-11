package com.mythicpowers.hud;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Aura;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.gui.PowersGui;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

/** Runs every 2 ticks: action-bar HUD, passives, aura orbs, ambient motes, Chrono timeline, live menu refresh. */
public final class HudTask extends BukkitRunnable {

    private final MythicPowers plugin;
    /** The bar above the hotbar since 1.38.0 (hud.style compact and full). */
    private final PowerBar powerBar;
    private long tick = 0;

    public HudTask(MythicPowers plugin) {
        this.plugin = plugin;
        this.powerBar = new PowerBar(plugin);
    }

    @Override
    public void run() {
        tick++;
        PowerManager pm = plugin.powers();
        // the light that always floats around players: every 8 ticks, every 16 while the server is busy, and none
        // while it is overloaded (vfx.auto-reduce, see Displays.load)
        int load = plugin.displays().load();
        int ambientEvery = load == 0 ? 4 : 8;
        boolean ambient = load < 2 && tick % ambientEvery == 0
                && plugin.getConfig().getBoolean("vfx.ambient-particles", true);
        for (Player p : Bukkit.getOnlinePlayers()) {
            Power power = pm.get(p);
            if (power == null || pm.isRolling(p)) {
                plugin.aura().remove(p);
                continue;
            }
            // powers are off in this world (/power settings): no orbs, no HUD, no passives, no effects
            if (!pm.worldEnabled(p.getWorld())) {
                plugin.aura().remove(p);
                continue;
            }
            // checked once per player here (it looks at every other player), not once for the orbs and again for the sparks
            boolean vanished = Aura.vanished(p);
            plugin.aura().tick(p, power, tick, vanished);

            if (tick % 2 == 0) {
                Component flash = pm.activeFlash(p);
                if (flash != null) p.sendActionBar(flash);
                else if (pm.hudEnabled(p)) p.sendActionBar(bar(p, power));
                pm.recordHistory(p, power);
            }
            if (tick % 20 == 0) pm.refreshPassive(p);
            if (ambient && !vanished) ambient(p, power);
            if (tick % 5 == 0) {
                InventoryHolder h = p.getOpenInventory().getTopInventory().getHolder(false);
                if (h instanceof PowersGui.Holder gh && gh.view() == PowersGui.View.MAIN) plugin.gui().refresh(p, gh);
            }
        }
    }

    /**
     * The bar above the hotbar, in the style config.yml picks (hud.style): compact (the default) and full are the
     * PowerBar of 1.38.0 (icons, charge meters, flashes and shines), classic the plain text bar from before.
     */
    private Component bar(Player p, Power power) {
        String style = plugin.getConfig().getString("hud.style", "compact").trim().toLowerCase(java.util.Locale.ROOT);
        return switch (style) {
            case "classic" -> classicBar(p, power);
            case "full" -> powerBar.render(p, power, tick, true);
            default -> powerBar.render(p, power, tick, false);
        };
    }

    /** The plain text bar from before 1.38.0 (hud.style: classic), with the player's own keys: [orb] ⇧F✔  ⇧F² 4.2s  ⇧F³ ⛓3/20 */
    private Component classicBar(Player p, Power power) {
        PowerManager pm = plugin.powers();
        Theme t = power.theme();
        TextComponent.Builder b = Component.text();
        b.append(Heads.icon(power));
        double sil = pm.silenceRemaining(p);
        if (sil > 0) {
            b.append(Component.text(" ⛔ " + Text.seconds(sil), NamedTextColor.RED));
            return b.build();
        }
        int kills = pm.kills(p);
        Combo[] keys = pm.combos(p, power);
        for (int slot = 1; slot <= power.abilityCount(); slot++) {
            Combo key = keys[slot - 1];
            b.append(Component.text(slot == 1 ? " " : "  "));
            int need = pm.requiredKills(power, slot);
            if (kills < need) {
                b.append(Keys.shortCombo(key, NamedTextColor.DARK_GRAY));
                b.append(Component.text("⛓" + kills + "/" + need, NamedTextColor.DARK_GRAY));
                continue;
            }
            int number = pm.chosen(p, slot);
            if (number == 0) {
                // 1.29.0: unlocked but not chosen yet (pressing its key opens the choice)
                b.append(Keys.shortCombo(key, NamedTextColor.GOLD));
                b.append(Component.text("✦?", NamedTextColor.GOLD));
                continue;
            }
            if (!pm.abilityEnabled(power, number)) {
                b.append(Keys.shortCombo(key, NamedTextColor.DARK_GRAY));
                b.append(Component.text("✖", NamedTextColor.DARK_RED));
                continue;
            }
            double rem = pm.remaining(p, slot);
            if (rem <= 0) {
                b.append(Keys.shortCombo(key, t.text()).decoration(TextDecoration.BOLD, true));
                b.append(Component.text("✔", NamedTextColor.GREEN));
            } else {
                b.append(Keys.shortCombo(key, NamedTextColor.GRAY));
                b.append(Component.text(Text.seconds(rem), NamedTextColor.RED));
            }
        }
        return b.build();
    }

    private void ambient(Player p, Power power) {
        if (p.getGameMode() == GameMode.SPECTATOR || p.hasPotionEffect(PotionEffectType.INVISIBILITY)) return;
        Theme t = power.theme();
        double a = tick * 0.25;
        Location base = p.getLocation();
        double y = 0.9 + Math.sin(tick * 0.08) * 0.35;
        Fx.dust(base.clone().add(Math.cos(a) * 0.75, y, Math.sin(a) * 0.75), t.primary(), 0.8f);
        Fx.dust(base.clone().add(Math.cos(a + Math.PI) * 0.75, 1.8 - y, Math.sin(a + Math.PI) * 0.75), t.secondary(), 0.7f);
        if (plugin.powers().fx(power) >= 1.8) {
            // from an effect intensity of 1.8 up (the Voidborn powers, or every power if vfx.intensity is raised to 2)
            // a faint ring of the power's colour trails at their feet
            Fx.ring(base.clone().add(0, 0.1, 0), Fx.up(), 0.9, 10, -a, t.accent(), 0.6f);
        }
        // called every 4 runs (8 ticks): a spark every 16 ticks
        if (tick % 8 == 0 && plugin.getConfig().getBoolean("vfx.ambient-sparks", true)) {
            // a spark of the power's colour drifts up around the player
            java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            Location from = base.clone().add(r.nextDouble(-0.6, 0.6), r.nextDouble(0.1, 1.6), r.nextDouble(-0.6, 0.6));
            plugin.displays().spark(from, from.clone().add(0, 0.9, 0), r.nextBoolean() ? t.primary() : t.accent(), 210, 0.12f, 12);
        }
        if (power == Power.STARFALL && tick % 12 == 0) {
            // StrikeDown crackles with little bolts of lightning all the time
            java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            Location from = base.clone().add(r.nextDouble(-1.4, 1.4), 2.6, r.nextDouble(-1.4, 1.4));
            Location to = base.clone().add(r.nextDouble(-0.7, 0.7), 0.3, r.nextDouble(-0.7, 0.7));
            Fx.bolt(from, to, r.nextBoolean() ? t.accent() : t.primary(), 0.7f, 0.25);
        }
        if (power == Power.EREBUS) {
            // Void, the strongest power: a tilted ring of light turns around you, shards of nothing fall around you,
            // void lightning crackles all the time and a rift of darkness follows your feet
            java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            Fx.ring(base.clone().add(0, 1.1, 0), new org.bukkit.util.Vector(Math.sin(a * 0.3) * 0.45, 1, Math.cos(a * 0.3) * 0.45),
                    1.3, 16, a * 1.5, t.accent(), 0.8f);
            Location top = base.clone().add(r.nextDouble(-1.3, 1.3), 2.9, r.nextDouble(-1.3, 1.3));
            plugin.displays().spark(top, top.clone().add(0, -2.7, 0), r.nextBoolean() ? t.primary() : t.secondary(), 225, 0.15f, 12);
            if (tick % 8 == 0) {
                Location from = base.clone().add(0, 2.75, 0);
                Location to = base.clone().add(r.nextDouble(-1.6, 1.6), 0.2, r.nextDouble(-1.6, 1.6));
                Fx.bolt(from, to, r.nextBoolean() ? t.accent() : t.primary(), 0.7f, 0.3);
            }
            if (tick % 12 == 0 && !base.clone().add(0, -0.2, 0).getBlock().isPassable()) {
                plugin.displays().floor(base.clone().add(0, 0.05, 0), t.secondary(), 200, 2.2f, 14);
            }
        }
    }
}

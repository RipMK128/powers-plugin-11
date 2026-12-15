package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Archetype;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Status;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Choose an ability" (1.29.0): every player picks the 3 abilities they use. Right after the roll they pick ability 1
 * out of 3, when a kill unlocks ability 2 they pick that one out of 3 more, and when the ultimate unlocks they pick 1 of
 * their power's 3 ultimates. The menu is three dark cards side by side, each with a coloured top edge, its type, the
 * ability's name, a NEW badge for the abilities added in 1.29.0, the number key that picks it, what it does and its
 * numbers. Click a card, or press 1, 2 or 3 with the mouse over the menu.
 *
 * Closing it without a pick is fine: the slot just stays empty, and /power choose, the ability's own key, the /power
 * menu or the next join brings the menu back (PowerManager keeps the same 3 offers until one is picked).
 */
public final class ChoiceGui implements Listener {

    /** The open choice menu of one player. */
    public static final class Holder implements InventoryHolder {
        final Power power;
        /** The slot being filled: 1, 2 or 3 (the ultimate). */
        final int slot;
        /** The ability numbers on the cards, left to right (up to 3). */
        final List<Integer> offer;
        /** True once a card was picked, so closing the menu doesn't send the "choose it later" reminder. */
        boolean picked;
        Inventory inventory;

        Holder(Power power, int slot, List<Integer> offer) {
            this.power = power;
            this.slot = slot;
            this.offer = List.copyOf(offer);
        }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    /** The cards' colours, left to right: orange, teal and pink, like the reference picture. */
    private static final TextColor[] CARD_COLORS = {
            TextColor.color(0xFFB020), TextColor.color(0x3DE8C8), TextColor.color(0xFF4F7B)};
    private static final Material[] CARD_TOPS = {
            Material.ORANGE_STAINED_GLASS_PANE, Material.CYAN_STAINED_GLASS_PANE, Material.PINK_STAINED_GLASS_PANE};
    /** The light text and labels of a card. */
    private static final TextColor TEXT = TextColor.color(0xB9B4D6);
    private static final TextColor LABEL = TextColor.color(0x8C86B0);
    private static final TextColor NEW = TextColor.color(0x7FF7FF);

    private static final int SLOT_HEADER = 4;
    private static final int SLOT_LATER = 45;
    private static final int SLOT_FOOTER = 49;
    private static final int SLOT_HELP = 53;

    private final MythicPowers plugin;

    public ChoiceGui(MythicPowers plugin) {
        this.plugin = plugin;
    }

    // =====================================================================================
    //                                      OPENING
    // =====================================================================================

    /**
     * Opens the choice for the first slot this player can fill (PowerManager.nextChoice), or tells them why there is
     * nothing to choose. Used by /power choose, the /power menu and an ability's key.
     */
    public void open(Player p) {
        if (!show(p)) {
            PowerManager pm = plugin.powers();
            if (pm.isRolling(p)) return;
            Power power = pm.get(p);
            if (!pm.pluginOn()) {
                p.sendMessage(Text.msg("MythicPowers is turned off on this server right now.", NamedTextColor.RED));
            } else if (power == null) {
                p.sendMessage(Text.msg("You don't have a power yet! Use /power roll to spin.", NamedTextColor.RED));
            } else if (!pm.choosing()) {
                p.sendMessage(Text.msg("On this server every power has fixed abilities, so there is nothing to choose.",
                        NamedTextColor.GRAY));
            } else {
                p.sendMessage(Text.msg(nothingLeft(p, power), NamedTextColor.GRAY));
            }
        }
    }

    /** Why there's nothing to choose: everything is chosen, or the next slot is still locked. */
    private String nothingLeft(Player p, Power power) {
        PowerManager pm = plugin.powers();
        for (int slot = 1; slot <= Power.SLOTS; slot++) {
            if (pm.chosen(p, slot) != 0) continue;
            int need = pm.requiredKills(power, slot);
            if (pm.kills(p) < need) {
                return "Your " + PowerManager.slotLabel(slot).toLowerCase(Locale.ROOT) + " unlocks at " + need
                        + " player kills (" + pm.kills(p) + "/" + need + "). You choose it then.";
            }
            return "There is nothing left to choose for your " + PowerManager.slotLabel(slot).toLowerCase(Locale.ROOT)
                    + " (the server turned those abilities off).";
        }
        return "You chose all your abilities. A Reverse Card (a new power) lets you choose again.";
    }

    /**
     * After a roll, an unlock, a join or a walk into a world where powers are on: a moment later the menu opens by itself
     * if the player has something to choose (choices.open-automatically, and only while no other menu is open), else they
     * get a message with a click. Nothing pops up while they stand in a world where powers are off (or MythicPowers is
     * off): like the roll, it waits until they go somewhere powers work (PlayerListener.onWorldChange asks again).
     */
    public void prompt(Player p, long delay) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            PowerManager pm = plugin.powers();
            if (!p.isOnline() || !pm.worldEnabled(p.getWorld()) || pm.isRolling(p) || pm.nextChoice(p) == 0) return;
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder) return;
            boolean free = p.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING;
            if (free && plugin.getConfig().getBoolean("choices.open-automatically", true)) show(p);
            else remind(p);
        }, Math.max(1L, delay));
    }

    /** "You can still choose your ability 2. [Choose now]" (not while they roll, or where powers are off). */
    public void remind(Player p) {
        PowerManager pm = plugin.powers();
        int slot = pm.nextChoice(p);
        if (slot == 0 || pm.isRolling(p) || !pm.worldEnabled(p.getWorld())) return;
        p.sendMessage(Text.msg(Component.text("✦ Choose your " + PowerManager.slotLabel(slot).toLowerCase(Locale.ROOT)
                        + "! ", NamedTextColor.GOLD)
                .append(Component.text("[Choose now]", NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true)
                        .clickEvent(ClickEvent.runCommand("/power choose"))
                        .hoverEvent(HoverEvent.showText(Component.text("Pick 1 of 3 (/power choose)", NamedTextColor.YELLOW))))
                .append(Component.text("  or type /power choose", NamedTextColor.GRAY))));
    }

    /** Builds and opens the menu. False (nothing opened) if there is nothing to choose right now. */
    private boolean show(Player p) {
        PowerManager pm = plugin.powers();
        Power power = pm.get(p);
        if (power == null || pm.isRolling(p) || !pm.pluginOn()) return false;
        int slot = pm.nextChoice(p);
        if (slot == 0) return false;
        List<Integer> offer = pm.offer(p, slot);
        if (offer.isEmpty()) return false;

        Holder h = new Holder(power, slot, offer);
        boolean ult = Power.isUltimateSlot(slot);
        Component title = Component.text(ult ? "Choose an ultimate" : "Choose an ability").decoration(TextDecoration.BOLD, true)
                .append(Component.text("  " + slot + "/" + Power.SLOTS, NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false));
        Inventory inv = Bukkit.createInventory(h, 54, title);
        h.inventory = inv;

        // the dark background, then a card in each third of rows 1 to 4
        ItemStack dark = Items.pane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, dark);
        for (int card = 0; card < 3; card++) {
            if (card < offer.size()) drawCard(inv, p, power, slot, offer.get(card), card);
        }
        inv.setItem(SLOT_HEADER, header(p, power, slot));
        inv.setItem(SLOT_FOOTER, footer(offer.size()));
        inv.setItem(SLOT_LATER, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Decide later", NamedTextColor.RED).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Closes this for now. Until you pick,", NamedTextColor.GRAY),
                        Component.text("this slot stays empty.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Come back with /power choose,", NamedTextColor.YELLOW),
                        Component.text("or press the ability's key.", NamedTextColor.YELLOW)), false));
        inv.setItem(SLOT_HELP, help(p, power));
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.7f, 1.3f);
        return true;
    }

    /** Card k fills columns 3k to 3k+2 of rows 1 to 4: a coloured top edge, the ability's icon and a pick button. */
    private void drawCard(Inventory inv, Player p, Power power, int slot, int number, int card) {
        AbilitySpec a = plugin.powers().spec(power, number);
        Component name = cardTitle(a, card);
        List<Component> lore = cardLore(p, power, slot, number, a, card);
        boolean ult = a.ultimate();
        ItemStack top = Items.item(CARD_TOPS[card], name, lore, false);
        ItemStack body = Items.item(Material.GRAY_STAINED_GLASS_PANE, name, lore, false);
        ItemStack icon = Items.item(Heads.of(a.type()), name, lore, ult);
        ItemStack pick = Items.item(Material.LIME_DYE, name, lore, true);
        for (int row = 1; row <= 4; row++) {
            for (int col = card * 3; col < card * 3 + 3; col++) {
                int at = row * 9 + col;
                boolean middle = col == card * 3 + 1;
                if (row == 1) inv.setItem(at, top);
                else if (middle && row == 2) inv.setItem(at, icon);
                else if (middle && row == 4) inv.setItem(at, pick);
                else inv.setItem(at, body);
            }
        }
    }

    /** The card's first line: its type in small letters, in the card's colour, like "ᴍᴇᴛᴇᴏʀ". */
    private static Component cardTitle(AbilitySpec a, int card) {
        String kind = a.type().label() + (a.ultimate() ? " · Ultimate" : "");
        return Component.text(Text.smallCaps(kind), CARD_COLORS[card]).decoration(TextDecoration.BOLD, true);
    }

    private List<Component> cardLore(Player p, Power power, int slot, int number, AbilitySpec a, int card) {
        PowerManager pm = plugin.powers();
        TextColor color = CARD_COLORS[card];
        List<Component> lore = new ArrayList<>();
        // the name, the NEW badge and the key that picks it: "Falling Star  ɴᴇᴡ  [1]"
        Component nameLine = Component.text(a.name(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true);
        if (power.isNew(number)) {
            nameLine = nameLine.append(Component.text("  " + Text.smallCaps("new"), NEW).decoration(TextDecoration.BOLD, true));
        }
        nameLine = nameLine.append(Component.text("  [", NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false))
                .append(Keys.hotbar(card + 1).color(NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("]", NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false));
        lore.add(nameLine);
        lore.add(Component.empty());
        for (String line : Text.wrap(a.description(), 34)) lore.add(Component.text(line, TEXT));

        // what it does to whoever it hits (and to you, for a barrier or a frenzy), with the keyword in the card's colour
        List<Component> extras = new ArrayList<>();
        if (pm.statusWorks(a.status())) extras.add(keyword(pm.statusLabel(a.status()), effectText(a.status()), color));
        String self = pm.selfBuffs(a.type());
        if (self != null) extras.add(keyword("You", "get " + self + " while it lasts", color));
        if (!extras.isEmpty()) {
            lore.add(Component.empty());
            lore.addAll(extras);
        }

        // a thin line, then its numbers: "ᴅᴀᴍᴀɢᴇ  none → 4.5❤ per pulse"
        lore.add(Component.text(" ".repeat(44), NamedTextColor.DARK_GRAY).decoration(TextDecoration.STRIKETHROUGH, true));
        lore.add(stat("Damage", "none → ", Text.hearts(a.damage()), " " + a.type().damageLabel(), color));
        if (a.type().hasFinale()) {
            lore.add(stat("Final blast", "none → ", Text.hearts(a.finaleDamage()), " " + a.type().finaleLabel(), color));
        }
        double cd = Math.round(pm.cooldownSeconds(power, number) * 10) / 10.0;
        lore.add(stat("Cooldown", "", Text.num(cd) + "s", "", color));
        String size = sizeText(a);
        if (!size.isEmpty()) lore.add(stat(sizeLabel(a), "", size, "", color));
        String[] extra = extraStat(a);
        if (extra != null) lore.add(stat(extra[0], "", extra[1], "", color));

        // which of the three slots this is: ▬ ▬ ▬ with this one lit
        Component pips = Component.empty();
        for (int s = 1; s <= Power.SLOTS; s++) {
            pips = pips.append(Component.text(s == 1 ? "▬" : " ▬", s == slot ? color : NamedTextColor.DARK_GRAY));
        }
        lore.add(pips.append(Component.text("  " + PowerManager.slotLabel(slot), LABEL)));
        lore.add(Component.empty());
        lore.add(Component.text("▶ Click or press ", NamedTextColor.YELLOW)
                .append(Keys.hotbar(card + 1).color(NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" to pick it", NamedTextColor.YELLOW)));
        return lore;
    }

    /** "Slowness: slows whoever it hits", the keyword in the card's colour. */
    private static Component keyword(String word, String rest, TextColor color) {
        return Component.text(word, color).decoration(TextDecoration.BOLD, true)
                .append(Component.text(": " + rest, TEXT).decoration(TextDecoration.BOLD, false));
    }

    /** One number row: a small grey label, then the value in white. */
    private static Component stat(String label, String before, String value, String after, TextColor arrow) {
        Component row = Component.text(Text.smallCaps(label) + "  ", LABEL);
        if (!before.isEmpty()) {
            row = row.append(Component.text("none ", NamedTextColor.GRAY)).append(Component.text("→ ", arrow));
        }
        return row.append(Component.text(value, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true))
                .append(Component.text(after, NamedTextColor.DARK_GRAY));
    }

    /** How big it is, like "radius 5 · range 28" (blocks), or "" if neither is used. */
    private static String sizeText(AbilitySpec a) {
        List<String> parts = new ArrayList<>();
        if (a.radius() > 0) parts.add(Text.num(a.radius()));
        if (a.range() > 0) parts.add(Text.num(a.range()));
        if (parts.isEmpty()) return "";
        return String.join(" · ", parts) + " blocks";
    }

    private static String sizeLabel(AbilitySpec a) {
        boolean radius = a.radius() > 0, range = a.range() > 0;
        if (radius && range) return "Size · reach";
        return radius ? "Size" : "Reach";
    }

    /** The one number that depends on the type: how long it lasts, how many bolts... Null if the type has none. */
    private static String[] extraStat(AbilitySpec a) {
        int d = a.duration();
        return switch (a.type().extra()) {
            case TIME -> new String[]{"Lasts", Text.num(d / 20.0) + "s"};
            case DELAY -> new String[]{a.type() == Archetype.METEOR ? "Lands after" : "Goes off after", Text.num(d / 20.0) + "s"};
            case LOOKBACK -> new String[]{"Rewinds", Text.num(d / 20.0) + "s"};
            case MISSILES -> d > 1 ? new String[]{a.type() == Archetype.VOLLEY ? "Bolts" : "Missiles", String.valueOf(d)} : null;
            case TARGETS -> new String[]{"Targets", String.valueOf(d)};
            case LINES -> d > 1 ? new String[]{"Lines", String.valueOf(d)} : null;
            case WAVES -> d > 1 ? new String[]{"Waves", String.valueOf(d)} : null;
            case NONE -> null;
        };
    }

    /** What an effect does to whoever an ability hits, in a few words. */
    private String effectText(Status s) {
        return switch (s) {
            case NONE -> "nothing extra";
            case SLOW -> "slows whoever it hits";
            case ROOT -> "they can barely move";
            case BLIND -> "blinds whoever it hits";
            case DARKNESS -> "darkens their sight";
            case WITHER -> "withers whoever it hits";
            case POISON -> "poisons whoever it hits";
            case BURN -> "sets them on fire";
            case FREEZE -> "freezes whoever it hits";
            case LEVITATE -> "lifts them into the air";
            case WEAKNESS -> "weakens their hits";
            case NAUSEA -> "makes their screen spin";
            case KNOCKUP -> "throws them into the air";
            case PULL -> "pulls them in";
            case LIFESTEAL -> "heals you " + Text.num(plugin.getConfig().getDouble("effects.lifesteal-percent", 40))
                    + "% of the damage";
            case GLOW -> "they glow through walls";
            case SILENCE -> "their powers stop working for a while";
            case RANDOM -> "a random curse on each one";
        };
    }

    /** The top of the menu: "ᴀʙɪʟɪᴛʏ 2 ᴜɴʟᴏᴄᴋᴇᴅ", then "Choose an ability" and what the player has so far. */
    private ItemStack header(Player p, Power power, int slot) {
        PowerManager pm = plugin.powers();
        String reached = switch (slot) {
            case 1 -> "Power awakened";
            case 2 -> "Ability 2 unlocked";
            default -> "Ultimate unlocked";
        };
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(Power.isUltimateSlot(slot) ? "Choose an ultimate" : "Choose an ability", NamedTextColor.WHITE)
                .decoration(TextDecoration.BOLD, true));
        lore.add(Component.text("Pick one to continue.", TEXT));
        lore.add(Component.empty());
        lore.add(power.title().append(Component.text("  ")).append(power.rarity().display()));
        for (int s = 1; s <= Power.SLOTS; s++) {
            AbilitySpec have = pm.slotSpec(p, s);
            Component line;
            if (have != null) {
                line = Component.text((Power.isUltimateSlot(s) ? " ✦ " : " • ") + have.name(), power.theme().text());
            } else if (s == slot) {
                line = Component.text(" ▶ " + PowerManager.slotLabel(s) + ": choosing now", NamedTextColor.YELLOW);
            } else if (pm.kills(p) < pm.requiredKills(power, s)) {
                line = Component.text(" ⛓ " + PowerManager.slotLabel(s) + ": unlocks at " + pm.requiredKills(power, s)
                        + " kills", NamedTextColor.DARK_GRAY);
            } else {
                line = Component.text(" ○ " + PowerManager.slotLabel(s) + ": choose it next", NamedTextColor.GRAY);
            }
            lore.add(line);
        }
        return Items.item(Heads.of(power), Component.text(Text.smallCaps(reached), NEW).decoration(TextDecoration.BOLD, true),
                lore, true);
    }

    /** The bottom of the menu: "Press 1–3 to pick", with the player's own hotbar keys. */
    private static ItemStack footer(int cards) {
        Component keys = cards <= 1 ? Keys.hotbar(1).color(NamedTextColor.WHITE)
                : Keys.hotbar(1).color(NamedTextColor.WHITE).append(Component.text("–", LABEL))
                .append(Keys.hotbar(cards).color(NamedTextColor.WHITE));
        return Items.item(Material.PAPER,
                Component.text("Press ", LABEL).append(keys.decoration(TextDecoration.BOLD, true))
                        .append(Component.text(" to pick", LABEL)),
                List.of(Component.text("Point the mouse at this menu and press", TEXT),
                        Component.text("the number of a card, or click the card.", TEXT),
                        Component.text("Hover a card to read it.", TEXT)), false);
    }

    /** The bottom right: how choosing works, with this power's numbers. */
    private ItemStack help(Player p, Power power) {
        PowerManager pm = plugin.powers();
        int abilities = power.choices(false).size();
        int ults = power.choices(true).size();
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(power.displayName() + " has " + abilities + " abilities and " + ults + " ultimates.", TEXT));
        lore.add(Component.text("You use 3 of them at a time:", TEXT));
        lore.add(Component.text(" • Ability 1: right away", NamedTextColor.GRAY));
        lore.add(Component.text(" • Ability 2: at " + pm.requiredKills(power, 2) + " player kills", NamedTextColor.GRAY));
        lore.add(Component.text(" ✦ Ultimate: at " + pm.requiredKills(power, 3) + " player kills", NamedTextColor.GRAY));
        lore.add(Component.empty());
        lore.add(Component.text("Each time you pick 1 of 3. Your picks", TEXT));
        lore.add(Component.text("stay until you get a new power", TEXT));
        lore.add(Component.text("(a Reverse Card lets you choose again).", TEXT));
        lore.add(Component.empty());
        lore.add(Component.text("You have " + pm.kills(p) + " player kills.", NamedTextColor.DARK_GRAY));
        return Items.item(Material.KNOWLEDGE_BOOK, Component.text("How choosing works", NamedTextColor.WHITE)
                .decoration(TextDecoration.BOLD, true), lore, false);
    }

    // =====================================================================================
    //                                       PICKING
    // =====================================================================================

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int card = -1;
        if (e.getClick() == ClickType.NUMBER_KEY) {
            // keys 1, 2 and 3 pick the cards, wherever the mouse is over the menu
            card = e.getHotbarButton();
        } else if (e.getClickedInventory() == e.getView().getTopInventory()
                && (e.getClick().isLeftClick() || e.getClick().isRightClick())) {
            int raw = e.getRawSlot();
            if (raw == SLOT_LATER) {
                Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
                return;
            }
            int row = raw / 9;
            if (row >= 1 && row <= 4) card = (raw % 9) / 3;
        }
        if (card < 0 || card >= h.offer.size()) return;
        pick(p, h, card);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) e.setCancelled(true);
    }

    /** Closed without a pick: tell them how to come back (unless the next menu is already open). */
    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder(false) instanceof Holder h) || h.picked) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || p.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder) return;
            remind(p);
        }, 2L);
    }

    private void pick(Player p, Holder h, int card) {
        PowerManager pm = plugin.powers();
        int number = h.offer.get(card);
        // the menu may be out of date: their power, the slot or what they may pick could have changed while it was open
        if (pm.get(p) != h.power || pm.nextChoice(p) != h.slot || !pm.options(p, h.slot).contains(number)) {
            h.picked = true;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline()) return;
                if (!show(p)) p.closeInventory();
            });
            return;
        }
        if (!pm.choose(p, h.slot, number)) return;
        h.picked = true;
        celebrate(p, h.power, h.slot, pm.spec(h.power, number));
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            // ability 2 (or the ultimate) may be unlocked already: its choice comes right after
            if (!show(p)) p.closeInventory();
        });
    }

    /** The pick: a title, a line in chat with its key, and a burst of the power's light. */
    private void celebrate(Player p, Power power, int slot, AbilitySpec a) {
        Theme t = power.theme();
        boolean ult = Power.isUltimateSlot(slot);
        Combo combo = plugin.powers().combo(p, power, slot);
        p.showTitle(Title.title(
                Component.text((ult ? "✦ " : "") + a.name() + (ult ? " ✦" : ""), t.text()).decoration(TextDecoration.BOLD, true),
                Component.text(PowerManager.slotLabel(slot) + "  ", NamedTextColor.GRAY).append(Keys.combo(combo, NamedTextColor.YELLOW)),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2000), Duration.ofMillis(600))));
        p.sendMessage(Text.msg(Component.text("You chose ", NamedTextColor.GRAY)
                .append(Component.text(a.name(), t.text()).decoration(TextDecoration.BOLD, true)
                        .hoverEvent(HoverEvent.showText(Component.text(a.description(), NamedTextColor.GRAY))))
                .append(Component.text(" for your " + PowerManager.slotLabel(slot).toLowerCase(Locale.ROOT) + ". ", NamedTextColor.GRAY))
                .append(Keys.howTo(combo, slot, NamedTextColor.YELLOW))
                .append(Component.text(" to use it.", NamedTextColor.GRAY))));
        Location loc = p.getLocation();
        p.getWorld().playSound(loc, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.3f);
        p.getWorld().playSound(loc, t.cast(), SoundCategory.PLAYERS, 1f, 1.2f);
        if (!plugin.powers().worldEnabled(p.getWorld())) return;
        plugin.displays().shockwave(loc.clone().add(0, 1, 0), t, 0.4, 3.0, 18, 8, 0.26f);
        plugin.displays().pillar(loc, t.accent(), 220, 0.5f, ult ? 14f : 8f, 3, 18);
        plugin.displays().flash(loc.clone().add(0, 1, 0), t.accent(), 2f, 6);
        Fx.column(loc, 2.8, 0.8, 0, t.primary(), t.accent(), 1.1f);
    }
}

package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.combat.Trust;
import com.mythicpowers.fx.Orbit;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Archetype;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Status;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

/**
 * /powers menu:
 *  MAIN   - your power, the 3 abilities you chose with live cooldowns (an empty slot: click to choose it), passive and
 *           controls
 *  CODEX  - every power (the VoidBorn power on the top row)
 *  DETAIL - full info for any power from the codex: every ability and ultimate it has to choose from
 *  KEYS   - your own keybinds: the key for each of your abilities (/power keybinds, or click Controls in MAIN)
 *  PICK   - every key you can give one ability
 *  TRUST  - the players you trust: your abilities don't hurt them (/power trust, or click Trusted Players in MAIN)
 *  TRUST_ADD - everyone online you can trust
 */
public final class PowersGui {

    public enum View { MAIN, CODEX, DETAIL, KEYS, PICK, TRUST, TRUST_ADD }

    public static final class Holder implements InventoryHolder {
        final View view;
        final Power power;
        /** CODEX, TRUST, TRUST_ADD: the page shown. DETAIL: the codex page to go back to. PICK: the ability the key is for. */
        final int page;
        /** CODEX, TRUST, TRUST_ADD: how many pages there are. */
        int pages = 1;
        /** PICK: which page of keys (0 = Shift, F and the movement keys, 1 = the sprint key, double clicks, hold). */
        int sub;
        final Map<Integer, Power> slots = new HashMap<>();
        /** PICK: the key behind each button. */
        final Map<Integer, Combo> combos = new HashMap<>();
        /** TRUST, TRUST_ADD: the player behind each head. */
        final Map<Integer, UUID> players = new HashMap<>();
        Inventory inventory;

        Holder(View view, Power power, int page) {
            this.view = view;
            this.power = power;
            this.page = page;
        }

        public View view() { return view; }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    private static final int SLOT_ICON = 4;
    /** MAIN and KEYS: the player's 3 slots (every power has 3 since 1.29.0, Erebus too). */
    private static final int[] SLOT_ABILITIES = {20, 22, 24};

    private static int[] abilitySlots(Power power) {
        return SLOT_ABILITIES;
    }
    private static final int SLOT_PASSIVE = 31;
    private static final int SLOT_CONTROLS = 40;
    /** MAIN: every ability and ultimate your power has to choose from (opens DETAIL for your own power). */
    private static final int SLOT_ALL = 42;
    /** DETAIL: the abilities in row 2 and the ultimates in row 3, so the passive and the controls move down. */
    private static final int SLOT_DETAIL_PASSIVE = 39;
    private static final int SLOT_DETAIL_CONTROLS = 41;
    private static final int SLOT_LEFT = 45;
    /** MAIN: opens Trusted Players. TRUST: "Trust a player". */
    private static final int SLOT_TRUST = 47;
    private static final int SLOT_TRUST_ADD = 49;
    private static final int SLOT_CODEX = 49;
    /** Admins only: opens the settings menu (every setting, worlds, players). */
    private static final int SLOT_ADMIN = 51;
    private static final int SLOT_CLOSE = 53;
    /** CODEX: the page buttons, on both sides of the Rarities button. */
    private static final int SLOT_PREV = 48;
    private static final int SLOT_NEXT = 50;
    /** CODEX: the Voidborn powers sit in the top row of every page; every other power fills a 7x4 grid below. */
    private static final int[] CROWN = {3, 4, 5};
    private static final int CODEX_PAGE = 28;
    private static final String ADMIN = "mythicpowers.admin";

    private final MythicPowers plugin;

    public PowersGui(MythicPowers plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ opening

    public void openMain(Player p) {
        Power power = plugin.powers().get(p);
        if (power == null) {
            p.sendMessage(Text.msg("You don't have a power yet! Use /power roll to spin.", NamedTextColor.RED));
            return;
        }
        openDetail(p, power, View.MAIN);
    }

    public void openDetail(Player p, Power power, View view) {
        openDetail(p, power, view, 0);
    }

    /** codexPage: the codex page the Back button returns to. */
    public void openDetail(Player p, Power power, View view, int codexPage) {
        Holder h = new Holder(view, power, codexPage);
        Inventory inv = Bukkit.createInventory(h, 54,
                Component.text(power.glyph() + " " + power.displayName() + " Power", power.theme().text())
                        .decoration(TextDecoration.BOLD, true));
        h.inventory = inv;
        frame(inv, power.rarity().pane());

        boolean own = view == View.MAIN;
        ItemStack icon = powerIcon(power, own, false);
        if (own) {
            ItemMeta meta = icon.getItemMeta();
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Text.plain(Component.text("⚔ Player kills: ", NamedTextColor.RED)
                    .append(Component.text(plugin.powers().kills(p), NamedTextColor.WHITE))));
            meta.lore(lore);
            icon.setItemMeta(meta);
        }
        inv.setItem(SLOT_ICON, icon);
        if (own) {
            int[] slots = abilitySlots(power);
            for (int slot = 1; slot <= power.abilityCount(); slot++) inv.setItem(slots[slot - 1], slotItem(p, power, slot));
            // (a passive that does nothing on this server, like one that only gave potion effects, isn't shown)
            if (plugin.powers().hasPassive(power)) inv.setItem(SLOT_PASSIVE, passiveItem(power));
            inv.setItem(SLOT_CONTROLS, controlsItem(p, power, true));
            // the button to see every ability to choose from (only while players choose them)
            if (plugin.powers().choosing()) inv.setItem(SLOT_ALL, allItem(power));
        } else {
            // its abilities (row 2) and ultimate (row 3): while players choose them, every one it has to choose from
            placeRow(inv, 2, plugin.powers().inPlay(power, false), p, power);
            placeRow(inv, 3, plugin.powers().inPlay(power, true), p, power);
            if (plugin.powers().hasPassive(power)) inv.setItem(SLOT_DETAIL_PASSIVE, passiveItem(power));
            inv.setItem(SLOT_DETAIL_CONTROLS, controlsItem(p, power, false));
        }
        if (own) {
            boolean hud = plugin.powers().hudEnabled(p);
            inv.setItem(SLOT_LEFT, Items.item(Heads.head(hud ? Heads.ON : Heads.OFF),
                    Component.text("Cooldown HUD: " + (hud ? "ON" : "OFF"), hud ? NamedTextColor.GREEN : NamedTextColor.RED)
                            .decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Shows your cooldowns above the hotbar.", NamedTextColor.GRAY),
                            Component.text("Click to toggle.", NamedTextColor.YELLOW)), false));
        } else if (power == plugin.powers().get(p)) {
            inv.setItem(SLOT_LEFT, Items.item(Heads.head(Heads.BACK),
                    Component.text("← My Power", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(), false));
        } else {
            inv.setItem(SLOT_LEFT, Items.item(Heads.head(Heads.BACK),
                    Component.text("← Back to Codex", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(), false));
        }
        inv.setItem(SLOT_CODEX, Items.item(Heads.head(Heads.CODEX),
                Component.text("✦ Power Codex", TextColor.color(0xC9A2FF)).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Browse all " + Power.values().length + " powers", NamedTextColor.GRAY),
                        Component.text("and every ability.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click to open.", NamedTextColor.YELLOW)), false));
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));
        if (own && plugin.trust().enabled()) inv.setItem(SLOT_TRUST, trustItem(p));
        if (p.hasPermission(ADMIN)) inv.setItem(SLOT_ADMIN, adminItem());
        p.openInventory(inv);
    }

    /** MAIN: the Trusted Players button, with the first few names. */
    private ItemStack trustItem(Player p) {
        List<UUID> list = plugin.trust().trusted(p);
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Your abilities never hurt the", NamedTextColor.GRAY));
        lore.add(Component.text("players you trust.", NamedTextColor.GRAY));
        lore.add(Component.empty());
        if (list.isEmpty()) {
            lore.add(Component.text("You don't trust anyone yet.", NamedTextColor.DARK_GRAY));
        } else {
            lore.add(Component.text("You trust " + list.size() + (list.size() == 1 ? " player:" : " players:"), NamedTextColor.WHITE));
            for (int i = 0; i < Math.min(5, list.size()); i++) {
                lore.add(Component.text(" • " + Trust.name(list.get(i)), NamedTextColor.GREEN));
            }
            if (list.size() > 5) lore.add(Component.text(" ...and " + (list.size() - 5) + " more", NamedTextColor.DARK_GRAY));
        }
        lore.add(Component.empty());
        lore.add(Component.text("▶ Click to see them or trust someone", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true));
        lore.add(Component.text("(or type /power trust <name>)", NamedTextColor.DARK_GRAY));
        return Items.item(Material.TOTEM_OF_UNDYING,
                Component.text("☮ Trusted Players", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true), lore, !list.isEmpty());
    }

    // ------------------------------------------------------------------ trusted players

    /** The player-head grid of TRUST and TRUST_ADD: rows 1 to 4, columns 1 to 7. */
    private static final int[] PLAYER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    private static ItemStack playerHead(UUID id) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        if (it.getItemMeta() instanceof SkullMeta meta) {
            Player online = Bukkit.getPlayer(id);
            meta.setOwningPlayer(online != null ? online : Bukkit.getOfflinePlayer(id));
            it.setItemMeta(meta);
        }
        return it;
    }

    /** Page arrows for TRUST and TRUST_ADD. */
    private static void pageArrows(Inventory inv, int page, int pages) {
        if (page > 0) {
            inv.setItem(SLOT_PREV, Items.item(Material.ARROW,
                    Component.text("← Previous page", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Page " + page + " of " + pages, NamedTextColor.GRAY)), false));
        }
        if (page < pages - 1) {
            inv.setItem(SLOT_NEXT, Items.item(Material.ARROW,
                    Component.text("Next page →", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Page " + (page + 2) + " of " + pages, NamedTextColor.GRAY)), false));
        }
    }

    /** The players you trust (/power trust): click one to stop trusting them. */
    public void openTrust(Player p, int page) {
        List<UUID> list = plugin.trust().trusted(p);
        int pages = Math.max(1, (list.size() + PLAYER_SLOTS.length - 1) / PLAYER_SLOTS.length);
        page = Math.max(0, Math.min(pages - 1, page));
        Holder h = new Holder(View.TRUST, plugin.powers().get(p), page);
        h.pages = pages;
        Component title = Component.text("☮ Trusted Players", NamedTextColor.DARK_GREEN).decoration(TextDecoration.BOLD, true);
        if (pages > 1) title = title.append(Component.text("  " + (page + 1) + "/" + pages, NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false));
        Inventory inv = Bukkit.createInventory(h, 54, title);
        h.inventory = inv;
        frame(inv, Material.LIME_STAINED_GLASS_PANE);

        int max = plugin.trust().max();
        List<Component> about = new ArrayList<>();
        about.add(Component.text("Your abilities never hurt the players", NamedTextColor.GRAY));
        about.add(Component.text("you trust: no damage, no effects, no", NamedTextColor.GRAY));
        about.add(Component.text("pulls or knockback, and their pets", NamedTextColor.GRAY));
        about.add(Component.text("are safe too.", NamedTextColor.GRAY));
        about.add(Component.empty());
        about.add(Component.text("It works one way: they have to trust", NamedTextColor.GOLD));
        about.add(Component.text("you too, or their abilities still", NamedTextColor.GOLD));
        about.add(Component.text("hurt you.", NamedTextColor.GOLD));
        about.add(Component.empty());
        about.add(Component.text("Trusted: " + list.size() + (max > 0 ? " of " + max : ""), NamedTextColor.WHITE));
        if (!plugin.trust().enabled()) {
            about.add(Component.text("⛔ Turned off by the server", NamedTextColor.RED).decoration(TextDecoration.BOLD, true));
        }
        inv.setItem(SLOT_ICON, Items.item(Material.TOTEM_OF_UNDYING,
                Component.text("☮ Trusted Players", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true), about, false));

        for (int i = 0; i < PLAYER_SLOTS.length; i++) {
            int index = page * PLAYER_SLOTS.length + i;
            if (index >= list.size()) break;
            UUID id = list.get(index);
            boolean online = Bukkit.getPlayer(id) != null;
            List<Component> lore = new ArrayList<>();
            lore.add(online ? Component.text("● Online", NamedTextColor.GREEN) : Component.text("● Offline", NamedTextColor.DARK_GRAY));
            lore.add(Component.text("Your abilities don't hurt them.", NamedTextColor.GRAY));
            lore.add(Component.empty());
            lore.add(Component.text("▶ Click to stop trusting them", NamedTextColor.RED));
            inv.setItem(PLAYER_SLOTS[i], Items.item(playerHead(id),
                    Component.text(Trust.name(id), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true), lore, false));
            h.players.put(PLAYER_SLOTS[i], id);
        }
        if (list.isEmpty()) {
            inv.setItem(22, Items.item(Material.PAPER,
                    Component.text("You don't trust anyone yet", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Click \"Trust a player\" below,", NamedTextColor.GRAY),
                            Component.text("or type /power trust <name>.", NamedTextColor.GRAY)), false));
        }
        pageArrows(inv, page, pages);
        if (plugin.trust().enabled()) {
            inv.setItem(SLOT_TRUST_ADD, Items.item(Material.EMERALD,
                    Component.text("➕ Trust a player", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Pick someone who is online.", NamedTextColor.GRAY),
                            Component.text("Offline? Type /power trust <name>.", NamedTextColor.GRAY),
                            Component.empty(),
                            Component.text("▶ Click to choose", NamedTextColor.YELLOW)), true));
        }
        if (plugin.powers().has(p)) {
            inv.setItem(SLOT_LEFT, Items.item(Heads.head(Heads.BACK),
                    Component.text("← My Power", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true), List.of(), false));
        }
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));
        p.openInventory(inv);
    }

    /** Everyone online you can trust: click one to trust them. */
    public void openTrustAdd(Player p, int page) {
        List<UUID> trusted = plugin.trust().trusted(p);
        List<Player> others = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p) || !p.canSee(o) || trusted.contains(o.getUniqueId())) continue;
            others.add(o);
        }
        others.sort(Comparator.comparing(o -> o.getName().toLowerCase(Locale.ROOT)));
        int pages = Math.max(1, (others.size() + PLAYER_SLOTS.length - 1) / PLAYER_SLOTS.length);
        page = Math.max(0, Math.min(pages - 1, page));
        Holder h = new Holder(View.TRUST_ADD, plugin.powers().get(p), page);
        h.pages = pages;
        Component title = Component.text("➕ Trust a player", NamedTextColor.DARK_GREEN).decoration(TextDecoration.BOLD, true);
        if (pages > 1) title = title.append(Component.text("  " + (page + 1) + "/" + pages, NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false));
        Inventory inv = Bukkit.createInventory(h, 54, title);
        h.inventory = inv;
        frame(inv, Material.LIME_STAINED_GLASS_PANE);

        inv.setItem(SLOT_ICON, Items.item(Material.EMERALD,
                Component.text("➕ Trust a player", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Click a player to trust them: your", NamedTextColor.GRAY),
                        Component.text("abilities won't hurt them anymore.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Someone offline? Type", NamedTextColor.GRAY),
                        Component.text("/power trust <name>.", NamedTextColor.YELLOW)), false));
        for (int i = 0; i < PLAYER_SLOTS.length; i++) {
            int index = page * PLAYER_SLOTS.length + i;
            if (index >= others.size()) break;
            Player o = others.get(index);
            List<Component> lore = new ArrayList<>();
            Power theirs = plugin.powers().get(o);
            lore.add(theirs == null ? Component.text("Power: none yet", NamedTextColor.GRAY)
                    : Component.text("Power: ", NamedTextColor.GRAY).append(theirs.title()));
            if (plugin.trust().trusts(o, p.getUniqueId())) {
                lore.add(Component.text("✔ Trusts you already", NamedTextColor.GREEN));
            }
            lore.add(Component.empty());
            lore.add(Component.text("▶ Click to trust them", NamedTextColor.YELLOW));
            inv.setItem(PLAYER_SLOTS[i], Items.item(playerHead(o.getUniqueId()),
                    Component.text(o.getName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true), lore, false));
            h.players.put(PLAYER_SLOTS[i], o.getUniqueId());
        }
        if (others.isEmpty()) {
            inv.setItem(22, Items.item(Material.PAPER,
                    Component.text("Nobody else to trust right now", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Everyone online is trusted already,", NamedTextColor.GRAY),
                            Component.text("or nobody else is online.", NamedTextColor.GRAY),
                            Component.empty(),
                            Component.text("Someone offline? Type", NamedTextColor.GRAY),
                            Component.text("/power trust <name>.", NamedTextColor.YELLOW)), false));
        }
        pageArrows(inv, page, pages);
        inv.setItem(SLOT_LEFT, Items.item(Heads.head(Heads.BACK),
                Component.text("← Trusted Players", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true), List.of(), false));
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));
        p.openInventory(inv);
    }

    /** The button that opens the settings menu (only admins see it). */
    private static ItemStack adminItem() {
        return Items.item(Material.COMPARATOR,
                Component.text("⚙ Server Settings", TextColor.color(0xFFD23F)).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Every MythicPowers setting, the worlds", NamedTextColor.GRAY),
                        Component.text("and the players, all in one menu.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click to open", NamedTextColor.YELLOW),
                        Component.text("(only admins see this button)", NamedTextColor.DARK_GRAY)), true);
    }

    public void openCodex(Player p) {
        openCodex(p, 0);
    }

    public void openCodex(Player p, int page) {
        Power own = plugin.powers().get(p);
        List<Power> sorted = new ArrayList<>(List.of(Power.values()));
        sorted.sort(Comparator.comparingInt((Power x) -> -x.rarity().ordinal()).thenComparing(Power::displayName));

        // the VoidBorn powers sit like a crown in the top row of every page (Void and Eclipse); every other power
        // fills the 7x4 grid below, 28 to a page
        List<Power> crown = new ArrayList<>();
        List<Power> grid = new ArrayList<>();
        for (Power pw : sorted) {
            if (pw.rarity() == com.mythicpowers.power.Rarity.SECRET && crown.size() < CROWN.length) crown.add(pw);
            else grid.add(pw);
        }
        int[] crownSlots = crownSlots(crown.size());
        int pages = Math.max(1, (grid.size() + CODEX_PAGE - 1) / CODEX_PAGE);
        page = Math.max(0, Math.min(pages - 1, page));

        Holder h = new Holder(View.CODEX, null, page);
        h.pages = pages;
        Component title = Component.text("✦ Power Codex ✦", TextColor.color(0xC9A2FF)).decoration(TextDecoration.BOLD, true);
        if (pages > 1) {
            title = title.append(Component.text("  " + (page + 1) + "/" + pages, NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false));
        }
        Inventory inv = Bukkit.createInventory(h, 54, title);
        h.inventory = inv;
        frame(inv, Material.PURPLE_STAINED_GLASS_PANE);

        for (int ci = 0; ci < crown.size(); ci++) {
            Power pw = crown.get(ci);
            inv.setItem(crownSlots[ci], powerIcon(pw, pw == own, true));
            h.slots.put(crownSlots[ci], pw);
        }
        int i = page * CODEX_PAGE;
        for (int row = 1; row <= 4; row++) {
            for (int col = 1; col <= 7; col++) {
                if (i >= grid.size()) break;
                int slot = row * 9 + col;
                Power pw = grid.get(i++);
                inv.setItem(slot, powerIcon(pw, pw == own, true));
                h.slots.put(slot, pw);
            }
        }
        if (page > 0) {
            inv.setItem(SLOT_PREV, Items.item(Material.ARROW,
                    Component.text("← Previous page", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Page " + page + " of " + pages, NamedTextColor.GRAY)), false));
        }
        if (page < pages - 1) {
            inv.setItem(SLOT_NEXT, Items.item(Material.ARROW,
                    Component.text("Next page →", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Page " + (page + 2) + " of " + pages, NamedTextColor.GRAY)), false));
        }
        if (own != null) {
            inv.setItem(SLOT_LEFT, Items.item(Heads.head(Heads.BACK),
                    Component.text("← My Power", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true), List.of(), false));
        }
        inv.setItem(SLOT_CODEX, Items.item(Heads.head(Heads.CODEX),
                Component.text("Rarities", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                rarityLore(), false));
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));
        if (p.hasPermission(ADMIN)) inv.setItem(SLOT_ADMIN, adminItem());
        p.openInventory(inv);
    }

    /** The top-row slots for this many crown powers, centred: one sits in the middle. */
    static int[] crownSlots(int count) {
        if (count == 1) return new int[]{4};
        if (count == 2) return new int[]{3, 5};
        return CROWN;
    }

    private List<Component> rarityLore() {
        List<Component> lore = new ArrayList<>();
        for (int i = com.mythicpowers.power.Rarity.values().length - 1; i >= 0; i--) {
            com.mythicpowers.power.Rarity r = com.mythicpowers.power.Rarity.values()[i];
            long count = Arrays.stream(Power.values()).filter(x -> x.rarity() == r).count();
            double pct = 0;
            for (Power x : Power.values()) {
                if (x.rarity() == r) pct += plugin.powers().chance(x) * 100.0;
            }
            String odds = pct <= 0 ? "" : ", " + String.format(java.util.Locale.US, pct < 0.1 ? "%.2f%%" : "%.1f%%", pct);
            lore.add(Component.text(r.starString() + " " + r.label() + " ", r.color())
                    .append(Component.text("(" + count + (count == 1 ? " power" : " powers") + odds + ")", NamedTextColor.GRAY)));
        }
        return lore;
    }

    private void frame(Inventory inv, Material border) {
        ItemStack dark = Items.pane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack edge = Items.pane(border);
        for (int i = 0; i < inv.getSize(); i++) {
            int row = i / 9, col = i % 9;
            boolean isEdge = row == 0 || row == 5 || col == 0 || col == 8;
            inv.setItem(i, isEdge ? edge : dark);
        }
    }

    // ------------------------------------------------------------------ items

    private ItemStack powerIcon(Power power, boolean own, boolean codex) {
        List<Component> lore = new ArrayList<>();
        lore.add(power.rarity().display());
        if (own) lore.add(Component.text("★ YOUR POWER ★", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true));
        lore.add(Component.empty());
        for (String line : Text.wrap(power.lore(), 36)) lore.add(Component.text(line, NamedTextColor.GRAY));
        lore.add(Component.empty());
        boolean passive = plugin.powers().hasPassive(power);
        if (codex) {
            // its abilities and ultimate (while players choose them: every one it has, a player uses 2 and 1)
            boolean choosing = plugin.powers().choosing();
            List<Integer> abilities = plugin.powers().inPlay(power, false);
            List<Integer> ultimates = plugin.powers().inPlay(power, true);
            lore.add(Component.text(choosing ? "Abilities " : "Abilities:", NamedTextColor.WHITE)
                    .append(Component.text(choosing ? "(you pick 2 of " + abilities.size() + "):" : "", NamedTextColor.GRAY)));
            for (int n : abilities) lore.add(poolLine(power, n));
            lore.add(Component.text(choosing ? "Ultimates " : "Ultimate:", NamedTextColor.WHITE)
                    .append(Component.text(choosing ? "(you pick 1 of " + ultimates.size() + "):" : "", NamedTextColor.GRAY)));
            for (int n : ultimates) lore.add(poolLine(power, n));
            if (passive) {
                lore.add(Component.text("Passive: ", NamedTextColor.WHITE)
                        .append(Component.text(power.passive().name(), power.theme().text())));
            }
            Component orbs = orbitLine(power);
            if (orbs != null) lore.add(orbs);
            lore.add(Component.empty());
            lore.add(Component.text("Click to view details", NamedTextColor.YELLOW));
        } else {
            if (passive) {
                lore.add(Component.text("Passive: ", NamedTextColor.WHITE)
                        .append(Component.text(power.passive().name(), power.theme().text())));
            }
            Component orbs = orbitLine(power);
            if (orbs != null) lore.add(orbs);
        }
        return Items.item(Heads.of(power), power.title(), lore, own);
    }

    /** "Orbs: Tornado" (1.37.0: every power flies its orbs in its own pattern), or null while the orbs are off. */
    private Component orbitLine(Power power) {
        if (!plugin.getConfig().getBoolean("vfx.aura-shards", true)) return null;
        return Component.text("Orbs: ", NamedTextColor.WHITE)
                .append(Component.text(Orbit.of(power).label(), power.theme().text()));
    }

    /** " • Falling Star (Meteor) NEW" for the codex. */
    private Component poolLine(Power power, int number) {
        AbilitySpec a = plugin.powers().spec(power, number);
        Component line = Component.text((a.ultimate() ? " ✦ " : " • ") + a.name(), power.theme().text())
                .append(Component.text(" (" + a.type().label() + ")", NamedTextColor.DARK_GRAY));
        if (plugin.powers().choosing() && power.isNew(number)) line = line.append(Component.text(" NEW", NamedTextColor.AQUA));
        return line;
    }

    /**
     * DETAIL: a row of abilities (row 2) or ultimates (row 3), centred: up to 7 in a row. Every item shows the ability
     * in full; the viewer's own picks glow.
     */
    private void placeRow(Inventory inv, int row, List<Integer> numbers, Player viewer, Power power) {
        int count = Math.min(7, numbers.size());
        int first = row * 9 + 1 + (7 - count) / 2;
        for (int i = 0; i < count; i++) inv.setItem(first + i, abilityItem(viewer, power, numbers.get(i), 0));
    }

    /** MAIN: the button that shows every ability of your power, chosen or not. */
    private ItemStack allItem(Power power) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(power.displayName() + " has " + power.choices(false).size() + " abilities", NamedTextColor.GRAY));
        lore.add(Component.text("and " + power.choices(true).size() + " ultimates. You use 2 and 1.", NamedTextColor.GRAY));
        lore.add(Component.empty());
        lore.add(Component.text("Click to see all of them", NamedTextColor.YELLOW));
        return Items.item(Material.BOOK, Component.text("📖 Every ability", NamedTextColor.WHITE)
                .decoration(TextDecoration.BOLD, true), lore, false);
    }

    /** MAIN: one of your 3 slots: the ability you chose in it, or a button to choose one. */
    private ItemStack slotItem(Player viewer, Power power, int slot) {
        int number = plugin.powers().chosen(viewer, slot);
        if (number != 0) return abilityItem(viewer, power, number, slot);
        boolean ult = Power.isUltimateSlot(slot);
        int need = plugin.powers().requiredKills(power, slot);
        int kills = plugin.powers().kills(viewer);
        boolean open = kills >= need;
        int options = power.choices(ult).size();
        Component name = Component.text((ult ? "✦ ULTIMATE: " : "Ability " + slot + ": ") + "not chosen yet", power.theme().text())
                .decoration(TextDecoration.BOLD, true);
        List<Component> lore = new ArrayList<>();
        Combo key = plugin.powers().combo(viewer, power, slot);
        lore.add(Component.text("⌨ ", NamedTextColor.YELLOW).append(Keys.howTo(key, slot, NamedTextColor.YELLOW)));
        lore.add(Component.empty());
        lore.add(Component.text("You pick what goes here: 1 of 3", NamedTextColor.GRAY));
        lore.add(Component.text("offered " + (ult ? "ultimates" : "abilities") + " (" + power.displayName() + " has " + options + ").",
                NamedTextColor.GRAY));
        lore.add(Component.empty());
        if (open) {
            lore.add(Component.text("▶ Click to choose", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true));
            lore.add(Component.text("(or /power choose, or press its key)", NamedTextColor.DARK_GRAY));
        } else {
            lore.add(Component.text("⛓ LOCKED", NamedTextColor.RED).decoration(TextDecoration.BOLD, true));
            lore.add(Component.text("Get " + need + " player kills (" + kills + "/" + need + "),", NamedTextColor.GRAY));
            lore.add(Component.text("then you choose it.", NamedTextColor.GRAY));
        }
        return Items.item(open ? Material.NETHER_STAR : Material.GRAY_DYE, name, lore, open);
    }

    /**
     * One ability. slot 1-3 = it is in that slot of the viewer's own power (with its key, lock and cooldown);
     * slot 0 = the DETAIL list of a power's abilities.
     */
    private ItemStack abilityItem(Player viewer, Power power, int number, int slot) {
        AbilitySpec a = plugin.powers().spec(power, number);
        TextColor tc = power.theme().text();
        boolean own = slot > 0;
        boolean ult = a.ultimate();

        String prefix = own ? (ult ? "✦ ULTIMATE: " : "Ability " + slot + ": ") : (ult ? "✦ Ultimate: " : "Ability: ");
        Component name = Component.text(prefix + a.name(), tc).decoration(TextDecoration.BOLD, true);
        if (!own && plugin.powers().choosing() && power.isNew(number)) name = name.append(Component.text("  NEW", NamedTextColor.AQUA));
        List<Component> lore = new ArrayList<>();
        if (own) {
            Combo key = plugin.powers().combo(viewer, power, slot);
            lore.add(Component.text("⌨ ", NamedTextColor.YELLOW).append(Keys.howTo(key, slot, NamedTextColor.YELLOW))
                    .append(Component.text(key == Combo.NONE ? "" : "  (or /power cast " + slot + ")", NamedTextColor.DARK_GRAY)));
        }
        lore.add(Component.text("Type: " + a.type().label(), NamedTextColor.DARK_GRAY));
        lore.add(Component.empty());
        for (String line : Text.wrap(a.description(), 36)) lore.add(Component.text(line, NamedTextColor.GRAY));
        lore.add(Component.empty());

        // exactly the damage in config.yml
        lore.add(stat("⚔ Damage: ", Text.hearts(a.damage()) + " " + a.type().damageLabel(), NamedTextColor.RED));
        if (a.type().hasFinale()) {
            lore.add(stat("✸ Final blast: ", Text.hearts(a.finaleDamage()) + " " + a.type().finaleLabel(), NamedTextColor.RED));
        }
        // damage.max-per-cast: no cast takes more than this from one player, so nothing one-shots
        double perCast = plugin.powers().maxPerCast();
        if (perCast > 0) lore.add(stat("✋ Most per cast: ", Text.hearts(perCast * 2) + " to one player", NamedTextColor.RED));
        double cd = plugin.powers().cooldownSeconds(power, number);
        lore.add(stat("⌛ Cooldown: ", Text.num(Math.round(cd * 10) / 10.0) + "s", NamedTextColor.AQUA));
        if (a.range() > 0) {
            String label = switch (a.type()) {
                case WALL -> "➶ Distance in front: ";
                case TORNADO -> "➶ Travels: ";
                case CONE -> "➶ Reach: ";
                case VOLLEY -> "➶ Bolts fly: ";
                default -> "➶ Range: ";
            };
            lore.add(stat(label, Text.num(a.range()) + " blocks", NamedTextColor.GREEN));
        } else if (a.type() == Archetype.FIELD) {
            lore.add(stat("➶ Where: ", "around you (it follows you)", NamedTextColor.GREEN));
        }
        if (a.radius() > 0) {
            String label = switch (a.type()) {
                case CHAIN -> "↯ Jump range: ";
                case WALL -> "↔ Half width: ";
                case CONE -> "↔ Half width at the end: ";
                case TORNADO -> "◎ Tornado radius: ";
                case RAY -> "◎ Ray width: ";
                case TOTEM -> "◎ Reach: ";
                case TRAP -> "◎ Trap radius: ";
                case TETHER -> "◎ Snap radius: ";
                case METEOR -> "◎ Impact radius: ";
                case BARRIER -> "◎ Barrier size: ";
                case HOOK -> "◎ Aim help: ";
                case SWAP -> "◎ Blast where you land: ";
                case VOLLEY -> "◎ Bolt size: ";
                case HEX -> "◎ Spreads to enemies within: ";
                case FRENZY -> "◎ Burst radius: ";
                default -> "◎ Radius: ";
            };
            lore.add(stat(label, Text.num(a.radius()) + " blocks", NamedTextColor.GREEN));
        } else if (a.type() == Archetype.PRISON) {
            lore.add(stat("◎ Target: ", "single enemy", NamedTextColor.GREEN));
        }
        String extra = switch (a.type().extra()) {
            case TIME -> "⏱ Duration: " + Text.num(a.duration() / 20.0) + "s";
            case MISSILES -> a.duration() > 1 ? (a.type() == Archetype.VOLLEY ? "✧ Bolts: " : "✧ Missiles: ") + a.duration() : null;
            case TARGETS -> "↯ Max targets: " + a.duration();
            case LINES -> a.duration() > 1 ? "≡ Lines: " + a.duration() : null;
            case WAVES -> a.duration() > 1 ? "≋ Waves: " + a.duration() : null;
            case DELAY -> (a.type() == Archetype.METEOR ? "⏱ Lands after: " : "⏱ Detonates after: ") + Text.num(a.duration() / 20.0) + "s";
            case LOOKBACK -> "⏱ Rewinds: " + Text.num(a.duration() / 20.0) + "s";
            case NONE -> null;
        };
        if (extra != null) lore.add(Component.text(extra, NamedTextColor.GOLD));
        // (an effect that is only a potion effect isn't shown while abilities give none: effects.potion-effects)
        if (plugin.powers().statusWorks(a.status())) {
            String effect = a.status() == Status.LIFESTEAL
                    ? "Lifesteal (" + Text.num(plugin.getConfig().getDouble("effects.lifesteal-percent", 40)) + "%)"
                    : plugin.powers().statusLabel(a.status());
            lore.add(stat("✧ Effect: ", effect, NamedTextColor.LIGHT_PURPLE));
        }
        String self = plugin.powers().selfBuffs(a.type());
        if (self != null) lore.add(stat("✧ You get: ", self + " while it lasts", NamedTextColor.LIGHT_PURPLE));
        if (plugin.getConfig().getDouble("damage.armor-bypass", 1.0) > 0) {
            lore.add(Component.text("Pierces armor & Protection", NamedTextColor.DARK_GRAY)
                    .decoration(TextDecoration.ITALIC, true));
        }
        boolean mine = !own && viewer != null && plugin.powers().get(viewer) == power && hasChosen(viewer, number);
        if (!own) {
            // which slot it can go in, and when that slot unlocks
            int need = plugin.powers().requiredKills(power, ult ? Power.SLOTS : 2);
            lore.add(Component.text(ult ? "✦ Can be your ultimate (unlocks at " + need + " kills)"
                    : "• Can be your ability 1 or 2 (ability 2 at " + need + " kills)", NamedTextColor.DARK_GRAY));
        }
        int need = own ? plugin.powers().requiredKills(power, slot) : 0;
        if (!plugin.powers().abilityEnabled(power, number)) {
            lore.add(Component.empty());
            lore.add(Component.text("⛔ TURNED OFF", NamedTextColor.RED).decoration(TextDecoration.BOLD, true));
            lore.add(Component.text("The server turned this ability off.", NamedTextColor.GRAY));
        } else if (own && !plugin.powers().unlocked(viewer, slot)) {
            lore.add(Component.empty());
            lore.add(Component.text("⛓ LOCKED", NamedTextColor.RED).decoration(TextDecoration.BOLD, true));
            lore.add(Component.text("Get " + need + " player kills to unlock (" + plugin.powers().kills(viewer) + "/" + need + ")",
                    NamedTextColor.GRAY));
        } else if (own) {
            lore.add(Component.empty());
            double rem = plugin.powers().remaining(viewer, slot);
            if (rem > 0) lore.add(Component.text("⌛ Recharging: " + Text.seconds(rem), NamedTextColor.RED).decoration(TextDecoration.BOLD, true));
            else lore.add(Component.text("✔ READY", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true));
        } else if (mine) {
            lore.add(Component.empty());
            lore.add(Component.text("✔ You chose this one", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true));
        }
        return Items.item(Heads.of(a.type()), name, lore, ult || mine);
    }

    /** True if this ability (by number) is in one of the player's 3 slots. */
    private boolean hasChosen(Player p, int number) {
        for (int slot = 1; slot <= Power.SLOTS; slot++) {
            if (plugin.powers().chosen(p, slot) == number) return true;
        }
        return false;
    }

    private static Component stat(String label, String value, NamedTextColor color) {
        return Component.text(label, color).append(Component.text(value, NamedTextColor.WHITE));
    }

    private ItemStack passiveItem(Power power) {
        List<Component> lore = new ArrayList<>();
        boolean on = plugin.powers().passiveOn(power);
        lore.add(on ? Component.text("Always active", NamedTextColor.DARK_GRAY)
                : Component.text("⛔ Turned off by the server", NamedTextColor.RED));
        lore.add(Component.empty());
        // with this server's numbers and potion effects (config.yml)
        String desc = on ? plugin.powers().passiveDescription(power) : power.passive().description();
        for (String line : Text.wrap(desc, 36)) lore.add(Component.text(line, NamedTextColor.GRAY));
        // (without potion effects, the default since 1.34.0, the text is always made from what is left: no note then)
        if (on && plugin.powers().passiveEffectsOn() && !desc.equals(power.passive().description())) {
            lore.add(Component.empty());
            lore.add(Component.text("(changed by the server)", NamedTextColor.GOLD));
        }
        return Items.item(Heads.head(Heads.PASSIVE),
                Component.text("Passive: " + power.passive().name(), power.theme().text()).decoration(TextDecoration.BOLD, true),
                lore, false);
    }

    /** True if keys cast abilities at all (controls.swap-hands). */
    private boolean keysOn() {
        return plugin.getConfig().getBoolean("controls.swap-hands", true);
    }

    /** True if keys cast abilities and players may pick their own (controls.swap-hands and controls.custom-keybinds). */
    private boolean keysEditable() {
        return keysOn() && plugin.powers().customKeys();
    }

    private static String abilityLabel(Power power, int slot) {
        return Power.isUltimateSlot(slot) ? "Ultimate" : "Ability " + slot;
    }

    /** The icon of what this player has in a slot (its type's head), or a book while it isn't chosen yet. */
    private ItemStack slotIcon(Player p, Power power, int slot) {
        AbilitySpec a = plugin.powers().slotSpec(p, slot);
        return a != null ? Heads.of(a.type()) : new ItemStack(Material.BOOK);
    }

    private ItemStack controlsItem(Player viewer, Power power, boolean own) {
        List<Component> lore = new ArrayList<>();
        if (plugin.getConfig().getBoolean("controls.swap-hands", true)) {
            Combo[] keys = plugin.powers().combos(viewer, power);
            lore.add(Component.text("Your keys:", NamedTextColor.GRAY));
            for (int slot = 1; slot <= power.abilityCount(); slot++) {
                lore.add(Keys.combo(keys[slot - 1], NamedTextColor.YELLOW)
                        .append(Component.text(" → " + abilityLabel(power, slot), NamedTextColor.WHITE)));
            }
            if (Combo.slotOf(keys, Combo.F) == 0) {
                lore.add(Keys.combo(Combo.F, NamedTextColor.YELLOW)
                        .append(Component.text(" on its own → swaps hands like normal", NamedTextColor.GRAY)));
            }
            lore.add(Component.text("(shows YOUR keys from your Minecraft controls)", NamedTextColor.DARK_GRAY));
        } else {
            lore.add(Component.text("Keys don't cast abilities on this server.", NamedTextColor.GRAY));
        }
        lore.add(Component.empty());
        // this power's own numbers (powers.<name>.unlock-kills can have their own)
        lore.add(Component.text("Player kills needed (" + power.displayName() + "):", NamedTextColor.GRAY));
        for (int slot = 2; slot <= power.abilityCount(); slot++) {
            lore.add(Component.text(" " + abilityLabel(power, slot) + ": " + plugin.powers().requiredKills(power, slot), NamedTextColor.GRAY));
        }
        lore.add(Component.empty());
        lore.add(Component.text("/power cast <1-" + power.abilityCount() + "> also works", NamedTextColor.GRAY));
        lore.add(Component.text("(bind it to a key with a mod/macro)", NamedTextColor.DARK_GRAY));
        if (own && keysOn()) {
            lore.add(Component.empty());
            lore.add(Component.text(keysEditable() ? "▶ Click to change your keys" : "▶ Click to see your keys", NamedTextColor.YELLOW)
                    .decoration(TextDecoration.BOLD, true));
            if (keysEditable()) lore.add(Component.text("and see every key you can choose", NamedTextColor.YELLOW));
            lore.add(Component.text("(or type /power keybinds)", NamedTextColor.DARK_GRAY));
        }
        return Items.item(Heads.head(Heads.CONTROLS),
                Component.text("Controls", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true), lore, own && keysEditable());
    }

    // ------------------------------------------------------------------ your keybinds

    /**
     * The buttons of the PICK screen: Shift + F taps on the left and F taps on the right of "Press a key" (top row),
     * Shift + every hotbar key in a full row below, then a row of Shift keys (Q, clicks, jump, sprint, the mouse wheel,
     * 2 and 3 taps of Shift), a row of double-taps (W A S D with Shift, A S D on their own, jump, sprint), and in the
     * bottom row no key at all.
     */
    private static final Map<Combo, Integer> PICK_SLOTS = Map.ofEntries(
            Map.entry(Combo.SHIFT_F, 10), Map.entry(Combo.SHIFT_F2, 11), Map.entry(Combo.SHIFT_F3, 12),
            Map.entry(Combo.F, 14), Map.entry(Combo.F2, 15), Map.entry(Combo.F3, 16),
            Map.entry(Combo.SHIFT_1, 18), Map.entry(Combo.SHIFT_2, 19), Map.entry(Combo.SHIFT_3, 20),
            Map.entry(Combo.SHIFT_4, 21), Map.entry(Combo.SHIFT_5, 22), Map.entry(Combo.SHIFT_6, 23),
            Map.entry(Combo.SHIFT_7, 24), Map.entry(Combo.SHIFT_8, 25), Map.entry(Combo.SHIFT_9, 26),
            Map.entry(Combo.SHIFT_Q, 27), Map.entry(Combo.SHIFT_CLICK, 28), Map.entry(Combo.SHIFT_USE, 29),
            Map.entry(Combo.SHIFT_JUMP, 30), Map.entry(Combo.SHIFT_SPRINT, 31),
            Map.entry(Combo.SHIFT_SCROLL_UP, 32), Map.entry(Combo.SHIFT_SCROLL_DOWN, 33),
            Map.entry(Combo.DOUBLE_SHIFT, 34), Map.entry(Combo.TRIPLE_SHIFT, 35),
            Map.entry(Combo.SHIFT_FORWARD2, 36), Map.entry(Combo.SHIFT_LEFT2, 37), Map.entry(Combo.SHIFT_BACK2, 38),
            Map.entry(Combo.SHIFT_RIGHT2, 39), Map.entry(Combo.DOUBLE_LEFT, 40), Map.entry(Combo.DOUBLE_BACK, 41),
            Map.entry(Combo.DOUBLE_RIGHT, 42), Map.entry(Combo.DOUBLE_JUMP, 43), Map.entry(Combo.DOUBLE_SPRINT, 44),
            Map.entry(Combo.NONE, 48));
    /**
     * The second page of the PICK screen: the sprint key (Ctrl) with F, Q, the clicks and the mouse wheel around
     * "Press a key", the sprint key + every hotbar key in a full row below, then double clicks and holding Shift.
     */
    private static final Map<Combo, Integer> PICK_SLOTS_2 = Map.ofEntries(
            Map.entry(Combo.SPRINT_F, 10), Map.entry(Combo.SPRINT_Q, 11), Map.entry(Combo.SPRINT_CLICK, 12),
            Map.entry(Combo.SPRINT_USE, 14), Map.entry(Combo.SPRINT_SCROLL_UP, 15), Map.entry(Combo.SPRINT_SCROLL_DOWN, 16),
            Map.entry(Combo.SPRINT_1, 18), Map.entry(Combo.SPRINT_2, 19), Map.entry(Combo.SPRINT_3, 20),
            Map.entry(Combo.SPRINT_4, 21), Map.entry(Combo.SPRINT_5, 22), Map.entry(Combo.SPRINT_6, 23),
            Map.entry(Combo.SPRINT_7, 24), Map.entry(Combo.SPRINT_8, 25), Map.entry(Combo.SPRINT_9, 26),
            Map.entry(Combo.SHIFT_CLICK2, 29), Map.entry(Combo.SHIFT_USE2, 31), Map.entry(Combo.HOLD_SHIFT, 33),
            Map.entry(Combo.NONE, 48));
    /** PICK: "Press a key" (the next key the player presses becomes this ability's key). */
    private static final int SLOT_PICK_PRESS = 13;
    private static final int SLOT_PICK_HELP = 50;
    /** PICK: switches between the two pages of keys. */
    private static final int SLOT_PICK_PAGE = 51;
    private static final int SLOT_KEYS_RESET = 49;
    /** KEYS: every key you can choose, and how to use any other key. */
    private static final int SLOT_KEYS_LIST = 39;
    private static final int SLOT_KEYS_HELP = 41;

    /** The "Keys you can choose" item: every key from Keys.choices(). */
    private ItemStack choicesItem(boolean edit) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(edit ? "You can give each ability any of these:" : "The keys abilities can have:", NamedTextColor.GRAY));
        lore.addAll(Keys.choices(true));
        lore.add(Component.empty());
        lore.add(Component.text("Any other key (like R) works too:", NamedTextColor.WHITE));
        lore.add(Component.text("see the book next to this one.", NamedTextColor.GRAY));
        if (edit) {
            lore.add(Component.empty());
            lore.add(Component.text("▶ Click an ability to choose its key", NamedTextColor.YELLOW));
        }
        return Items.item(Material.KNOWLEDGE_BOOK,
                Component.text("⌨ Keys you can choose", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true), lore, false);
    }

    /** How any key can be used, for the book in the keybind menus. */
    private List<Component> anyKeyHelp(Power power, boolean edit) {
        List<Component> help = new ArrayList<>();
        help.add(Component.text("Minecraft only tells a server about", NamedTextColor.GRAY));
        help.add(Component.text("some keys: ", NamedTextColor.GRAY).append(Keys.offhand()).append(Component.text(" (swap hands), ", NamedTextColor.GRAY))
                .append(Keys.drop()).append(Component.text(" (drop),", NamedTextColor.GRAY)));
        help.add(Component.text("Sneak, Jump, Sprint, the movement", NamedTextColor.GRAY));
        help.add(Component.text("keys, clicks, the mouse wheel and", NamedTextColor.GRAY));
        help.add(Component.text("the hotbar keys (1-9).", NamedTextColor.GRAY));
        help.add(Component.empty());
        help.add(Component.text("To use ANY other key (like R or G):", NamedTextColor.WHITE));
        help.add(Component.text("1. Esc → Options → Controls → Key Binds", NamedTextColor.YELLOW));
        help.add(Component.text("2. Put one of those controls on R,", NamedTextColor.YELLOW));
        help.add(Component.text("   e.g. \"Swap Item With Offhand\" on R", NamedTextColor.YELLOW));
        if (edit) help.add(Component.text("3. Click \"Press a key\" and press R", NamedTextColor.YELLOW));
        help.add(Component.empty());
        help.add(Component.text("Your menus and HUD show your keys.", NamedTextColor.GRAY));
        help.add(Component.text("Or bind /power cast <1-" + power.abilityCount() + "> with a macro mod.", NamedTextColor.DARK_GRAY));
        return help;
    }

    /**
     * Your keybinds (/power keybinds): every ability of your power with the key that casts it. Click one to give it
     * another key. With controls.custom-keybinds off, it only shows the server's keys.
     */
    public void openKeys(Player p) {
        // opening the menu again stops a "Press a key" that is still waiting
        plugin.keyCapture().cancel(p);
        Power power = plugin.powers().get(p);
        if (power == null || !keysOn()) {
            openMain(p);
            return;
        }
        boolean edit = keysEditable();
        Holder h = new Holder(View.KEYS, power, 0);
        Inventory inv = Bukkit.createInventory(h, 54,
                Component.text("⌨ Your Keybinds", power.theme().text()).decoration(TextDecoration.BOLD, true));
        h.inventory = inv;
        frame(inv, power.rarity().pane());

        List<Component> about = new ArrayList<>();
        if (edit) {
            about.add(Component.text("Click an ability, then press the key", NamedTextColor.GRAY));
            about.add(Component.text("you want or pick one from the list.", NamedTextColor.GRAY));
            about.add(Component.empty());
            about.add(Component.text("Only you use these keys, and they", NamedTextColor.GRAY));
            about.add(Component.text("stay when you log out.", NamedTextColor.GRAY));
            about.add(Component.empty());
            about.add(Component.text("One key never casts two abilities:", NamedTextColor.GRAY));
            about.add(Component.text("picking a key another ability has", NamedTextColor.GRAY));
            about.add(Component.text("swaps the two.", NamedTextColor.GRAY));
        } else {
            about.add(Component.text("The keys for each of your abilities.", NamedTextColor.GRAY));
            about.add(Component.empty());
            about.add(Component.text("This server doesn't let players", NamedTextColor.GOLD));
            about.add(Component.text("change their keys.", NamedTextColor.GOLD));
        }
        inv.setItem(SLOT_ICON, Items.item(Heads.head(Heads.CONTROLS),
                Component.text("⌨ Your Keybinds", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true), about, false));

        Combo[] keys = plugin.powers().combos(p, power);
        int[] slots = abilitySlots(power);
        for (int slot = 1; slot <= power.abilityCount(); slot++) {
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("Key: ", NamedTextColor.GRAY).append(Keys.combo(keys[slot - 1], NamedTextColor.YELLOW)));
            lore.add(Component.text("⌨ ", NamedTextColor.YELLOW).append(Keys.howTo(keys[slot - 1], slot, NamedTextColor.YELLOW)));
            if (edit) {
                lore.add(Component.empty());
                lore.add(Component.text("▶ Click to change its key", NamedTextColor.YELLOW));
            }
            boolean ult = Power.isUltimateSlot(slot);
            Component name = Component.text((ult ? "✦ ULTIMATE: " : "Ability " + slot + ": ") + plugin.powers().slotName(p, slot),
                    power.theme().text()).decoration(TextDecoration.BOLD, true);
            inv.setItem(slots[slot - 1], Items.item(slotIcon(p, power, slot), name, lore, ult));
        }

        inv.setItem(SLOT_KEYS_LIST, choicesItem(edit));
        inv.setItem(SLOT_KEYS_HELP, Items.item(Material.BOOK,
                Component.text("Want any key, like R?", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                anyKeyHelp(power, edit), false));

        inv.setItem(SLOT_LEFT, Items.item(Heads.head(Heads.BACK),
                Component.text("← My Power", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true), List.of(), false));
        if (edit && plugin.powers().hasOwnCombos(p, power.abilityCount())) {
            inv.setItem(SLOT_KEYS_RESET, Items.item(Material.WATER_BUCKET,
                    Component.text("↺ Back to the server's keys", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Forgets the keys you picked.", NamedTextColor.GRAY)), false));
        }
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));
        p.openInventory(inv);
    }

    /** Every key one ability can have, on the page that has the key it has now. */
    public void openPick(Player p, int abilitySlot) {
        Power power = plugin.powers().get(p);
        int sub = 0;
        if (power != null && abilitySlot >= 1 && abilitySlot <= power.abilityCount()) {
            Combo now = plugin.powers().combos(p, power)[abilitySlot - 1];
            if (now != Combo.NONE && PICK_SLOTS_2.containsKey(now)) sub = 1;
        }
        openPick(p, abilitySlot, sub);
    }

    /** Every key one ability can have: page 0 = Shift, F and the movement keys, page 1 = the sprint key and more. */
    public void openPick(Player p, int abilitySlot, int sub) {
        Power power = plugin.powers().get(p);
        if (power == null || !keysEditable() || abilitySlot < 1 || abilitySlot > power.abilityCount()) {
            openMain(p);
            return;
        }
        String slotName = plugin.powers().slotName(p, abilitySlot);
        boolean ultSlot = Power.isUltimateSlot(abilitySlot);
        Holder h = new Holder(View.PICK, power, abilitySlot);
        h.sub = sub == 1 ? 1 : 0;
        Inventory inv = Bukkit.createInventory(h, 54,
                Component.text("Key for " + slotName + (h.sub == 1 ? " (2/2)" : " (1/2)"), power.theme().text())
                        .decoration(TextDecoration.BOLD, true));
        h.inventory = inv;
        frame(inv, power.rarity().pane());

        Combo[] keys = plugin.powers().combos(p, power);
        inv.setItem(SLOT_ICON, Items.item(slotIcon(p, power, abilitySlot),
                Component.text((ultSlot ? "✦ ULTIMATE: " : "Ability " + abilitySlot + ": ") + slotName,
                        power.theme().text()).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Key now: ", NamedTextColor.GRAY).append(Keys.combo(keys[abilitySlot - 1], NamedTextColor.YELLOW)),
                        Component.empty(),
                        Component.text("Click \"Press a key\" and press the key", NamedTextColor.YELLOW),
                        Component.text("you want, or click one of the keys below.", NamedTextColor.YELLOW)), ultSlot));
        List<Component> press = new ArrayList<>();
        press.add(Component.text("Click, then press the key you want", NamedTextColor.GRAY));
        press.add(Component.text("within 10 seconds. These work:", NamedTextColor.GRAY));
        press.addAll(Keys.choices(false));
        press.add(Component.empty());
        press.add(Component.text("Want a key like R? Read the book", NamedTextColor.GOLD));
        press.add(Component.text("below first.", NamedTextColor.GOLD));
        press.add(Component.empty());
        press.add(Component.text("▶ Click to press your key", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true));
        inv.setItem(SLOT_PICK_PRESS, Items.item(Material.NAME_TAG,
                Component.text("⌨ Press a key", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true), press, true));
        for (Map.Entry<Combo, Integer> e : (h.sub == 1 ? PICK_SLOTS_2 : PICK_SLOTS).entrySet()) {
            inv.setItem(e.getValue(), pickItem(power, keys, abilitySlot, e.getKey()));
            h.combos.put(e.getValue(), e.getKey());
        }
        inv.setItem(SLOT_PICK_HELP, Items.item(Material.BOOK,
                Component.text("Want any key, like R?", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                anyKeyHelp(power, true), false));
        // the other page, and whether the key this ability has now is on it
        boolean onOther = (h.sub == 1 ? PICK_SLOTS : PICK_SLOTS_2).containsKey(keys[abilitySlot - 1])
                && keys[abilitySlot - 1] != Combo.NONE;
        List<Component> other = new ArrayList<>();
        if (h.sub == 0) {
            other.add(Component.text("More keys: hold ", NamedTextColor.GRAY).append(Keys.sprint().color(NamedTextColor.YELLOW))
                    .append(Component.text(" with F, Q,", NamedTextColor.GRAY)));
            other.add(Component.text("clicks, hotbar keys or the wheel, Shift +", NamedTextColor.GRAY));
            other.add(Component.text("double clicks, and holding Shift.", NamedTextColor.GRAY));
        } else {
            other.add(Component.text("Back to Shift, F, the hotbar keys,", NamedTextColor.GRAY));
            other.add(Component.text("the mouse wheel and the movement keys.", NamedTextColor.GRAY));
        }
        if (onOther) {
            other.add(Component.empty());
            other.add(Component.text("This ability's key now is on that page.", NamedTextColor.GOLD));
        }
        other.add(Component.empty());
        other.add(Component.text("▶ Click to turn the page", NamedTextColor.YELLOW));
        inv.setItem(SLOT_PICK_PAGE, Items.item(Material.ARROW,
                Component.text(h.sub == 0 ? "More keys (2/2) →" : "← Keys (1/2)", NamedTextColor.YELLOW)
                        .decoration(TextDecoration.BOLD, true), other, onOther));
        inv.setItem(SLOT_LEFT, Items.item(Heads.head(Heads.BACK),
                Component.text("← Your Keybinds", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true), List.of(), false));
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));
        p.openInventory(inv);
    }

    private ItemStack pickItem(Power power, Combo[] keys, int abilitySlot, Combo option) {
        boolean current = keys[abilitySlot - 1] == option;
        int usedBy = Combo.slotOf(keys, option);
        Material icon = switch (option.key()) {
            case SWAP -> option.sprint() ? Material.BLAZE_ROD : option.sneak() ? Material.SHIELD : Material.TOTEM_OF_UNDYING;
            case DROP -> option.sprint() ? Material.HOPPER : Material.DROPPER;
            case ATTACK -> option.sprint() ? Material.GOLDEN_SWORD : option.taps() > 1 ? Material.DIAMOND_SWORD : Material.IRON_SWORD;
            case USE -> option.sprint() ? Material.CROSSBOW : option.taps() > 1 ? Material.TRIDENT : Material.BOW;
            case SNEAK -> Material.LEATHER_BOOTS;
            case SNEAK_HOLD -> Material.CLOCK;
            case JUMP -> Material.RABBIT_FOOT;
            case SPRINT -> Material.SUGAR;
            case HOTBAR -> option.sprint() ? Material.GLOW_ITEM_FRAME : Material.ITEM_FRAME;
            case SCROLL_UP, SCROLL_DOWN -> option.sprint() ? Material.TRIPWIRE_HOOK : Material.LEVER;
            case FORWARD, BACK, LEFT, RIGHT -> option.sneak() ? Material.CHAINMAIL_BOOTS : Material.FEATHER;
            default -> Material.PAPER;
        };
        // the sprint key: what it is, and the catch with toggle sprint
        String ctrl = " (Your Sprint key, Ctrl unless you changed it. If you use toggle sprint, turn sprinting off first, "
                + "or it counts as held.)";
        // controls.double-tap-ticks, in seconds
        String window = Text.num(Math.max(2, plugin.getConfig().getInt("controls.double-tap-ticks", 6)) / 20.0);
        String note = switch (option) {
            case SHIFT_F -> "Fires about a third of a second after the tap if you also use more Shift + F taps.";
            case SHIFT_F2, SHIFT_F3 -> "Keep Shift held and tap quickly, each tap within " + window + " seconds of the one before.";
            case F -> "F on its own will cast this instead of swapping hands.";
            case F2, F3 -> "F on its own still swaps hands: the second tap swaps them back, so nothing moves.";
            case SHIFT_Q -> "Only works while you hold an item. Q without Shift still drops items.";
            case SHIFT_CLICK -> "Click at the air. Hitting a mob or a player doesn't count.";
            case DOUBLE_SHIFT -> "Tap Shift twice within " + window + " seconds. Careful: crouch-spamming or fast "
                    + "sneak-bridging casts it too.";
            case SHIFT_JUMP -> "Hold Shift and press Jump. You still jump. Works in the air too.";
            case SHIFT_SPRINT -> "Hold Shift, then press Sprint. You can't sprint while sneaking, so it does nothing else.";
            case SHIFT_1, SHIFT_2, SHIFT_3, SHIFT_4, SHIFT_5, SHIFT_6, SHIFT_7, SHIFT_8, SHIFT_9 ->
                    "Hold Shift and press hotbar key " + option.hotbar() + ". While you sneak, it casts instead of picking "
                    + "slot " + option.hotbar() + " (scrolling onto that slot while sneaking casts too). Doesn't work while "
                    + "slot " + option.hotbar() + " is the one you hold.";
            case SHIFT_USE -> "Hold Shift and right-click the air while holding any item (with an empty hand the game "
                    + "sends nothing). The item isn't used. Right clicks on blocks still place and open things.";
            case SHIFT_SCROLL_UP, SHIFT_SCROLL_DOWN -> "Hold Shift and turn the mouse wheel " + (option == Combo.SHIFT_SCROLL_UP
                    ? "up" : "down") + " one notch. Your hotbar slot doesn't change. While you sneak, the number key next "
                    + "to your slot counts as a scroll too.";
            case TRIPLE_SHIFT -> "Tap Shift three times, each tap within " + window + " seconds of the one before. If a "
                    + "double-tap of Shift casts something too, it waits that long to see if a third tap comes.";
            case SHIFT_FORWARD2, SHIFT_LEFT2, SHIFT_BACK2, SHIFT_RIGHT2 -> "Hold Shift and tap the key twice within "
                    + window + " seconds. You only shuffle a little, so it rarely happens by accident.";
            case DOUBLE_LEFT, DOUBLE_BACK, DOUBLE_RIGHT -> "Tap the key twice within " + window + " seconds, like a dash "
                    + "in other games. Careful: quick strafing in a fight can cast it too.";
            case DOUBLE_JUMP -> "Tap Jump twice within " + window + " seconds (the second tap is usually in the air). "
                    + "Holding Jump down doesn't count.";
            case DOUBLE_SPRINT -> "Tap Sprint twice within " + window + " seconds. It doesn't change how you move.";
            case SPRINT_F -> "Hold Sprint and press F, without Shift. F on its own still does what it did." + ctrl;
            case SPRINT_Q -> "Hold Sprint and press Q while holding an item. Normally that drops the whole stack; this casts "
                    + "instead (you can still drop stacks from your inventory)." + ctrl;
            case SPRINT_CLICK -> "Hold Sprint and click the air. Hitting a mob or a player doesn't count." + ctrl;
            case SPRINT_USE -> "Hold Sprint and right-click the air while holding any item. The item isn't used." + ctrl;
            case SPRINT_SCROLL_UP, SPRINT_SCROLL_DOWN -> "Hold Sprint and turn the mouse wheel " + (option == Combo.SPRINT_SCROLL_UP
                    ? "up" : "down") + " one notch. Your hotbar slot doesn't change." + ctrl;
            case SPRINT_1, SPRINT_2, SPRINT_3, SPRINT_4, SPRINT_5, SPRINT_6, SPRINT_7, SPRINT_8, SPRINT_9 ->
                    "Hold Sprint and press hotbar key " + option.hotbar() + ". While you hold Sprint, it casts instead of "
                    + "picking slot " + option.hotbar() + ". Doesn't work while slot " + option.hotbar() + " is the one you hold." + ctrl;
            case SHIFT_CLICK2 -> "Hold Shift and click the air twice within " + window + " seconds. If one Shift + click "
                    + "casts something too, it waits that long to see if a second click comes.";
            case SHIFT_USE2 -> "Hold Shift and right-click the air twice within " + window + " seconds, holding an item "
                    + "(holding the button down counts too). The item isn't used.";
            case HOLD_SHIFT -> "Hold Shift for one second without walking. Careful: standing still while sneaking, like at "
                    + "a ledge, casts it too.";
            case NONE -> "No key: cast it with /power cast " + abilitySlot + " (or a macro mod).";
        };
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("⌨ ", NamedTextColor.YELLOW).append(Keys.howTo(option, abilitySlot, NamedTextColor.YELLOW)));
        for (String line : Text.wrap(note, 34)) lore.add(Component.text(line, NamedTextColor.GRAY));
        lore.add(Component.empty());
        if (current) {
            lore.add(Component.text("✔ This ability's key now", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true));
        } else {
            if (usedBy > 0) {
                lore.add(Component.text("Used by " + abilityLabel(power, usedBy) + ": picking it", NamedTextColor.GOLD));
                lore.add(Component.text("swaps the two keys.", NamedTextColor.GOLD));
            }
            lore.add(Component.text("▶ Click to pick", NamedTextColor.YELLOW));
        }
        ItemStack item = Items.item(icon, Keys.combo(option, NamedTextColor.YELLOW), lore, current);
        // the number on the item: how many taps, or which hotbar key
        item.setAmount(option.key() == Combo.Key.HOTBAR ? option.hotbar() : Math.max(1, option.taps()));
        return item;
    }

    // ------------------------------------------------------------------ clicks & live refresh

    public void click(Player p, Holder h, int slot) {
        // only these screens have the settings button
        boolean adminButton = h.view == View.MAIN || h.view == View.DETAIL || h.view == View.CODEX;
        if (slot == SLOT_ADMIN && adminButton && p.hasPermission(ADMIN)) {
            sound(p);
            reopen(p, () -> plugin.configGui().open(p, "", 0));
            return;
        }
        switch (h.view) {
            case MAIN -> {
                int ability = abilityAt(h.power, slot);
                if (ability > 0 && plugin.powers().get(p) == h.power && plugin.powers().chosen(p, ability) == 0
                        && plugin.powers().nextChoice(p) > 0) {
                    // an empty slot: choose what goes in it (the menu starts with the first slot still to choose)
                    sound(p);
                    reopen(p, () -> plugin.choices().open(p));
                } else if (slot == SLOT_ALL && plugin.powers().choosing() && plugin.powers().get(p) == h.power) {
                    sound(p);
                    Power own = h.power;
                    reopen(p, () -> openDetail(p, own, View.DETAIL));
                } else if (slot == SLOT_LEFT) {
                    plugin.powers().setHud(p, !plugin.powers().hudEnabled(p));
                    sound(p);
                    reopen(p, () -> openMain(p));
                } else if (slot == SLOT_CONTROLS && keysOn()) {
                    sound(p);
                    reopen(p, () -> openKeys(p));
                } else if (slot == SLOT_TRUST && plugin.trust().enabled()) {
                    sound(p);
                    reopen(p, () -> openTrust(p, 0));
                } else if (slot == SLOT_CODEX) {
                    sound(p);
                    reopen(p, () -> openCodex(p));
                } else if (slot == SLOT_CLOSE) {
                    p.closeInventory();
                }
            }
            case DETAIL -> {
                if (slot == SLOT_LEFT && h.power != null && h.power == plugin.powers().get(p)) {
                    // the list of your own power's abilities goes back to your power
                    sound(p);
                    reopen(p, () -> openMain(p));
                } else if (slot == SLOT_LEFT || slot == SLOT_CODEX) {
                    sound(p);
                    int back = h.page;
                    reopen(p, () -> openCodex(p, back));
                } else if (slot == SLOT_CLOSE) {
                    p.closeInventory();
                }
            }
            case CODEX -> {
                Power pw = h.slots.get(slot);
                if (pw != null) {
                    sound(p);
                    View v = pw == plugin.powers().get(p) ? View.MAIN : View.DETAIL;
                    int back = h.page;
                    reopen(p, () -> openDetail(p, pw, v, back));
                } else if (slot == SLOT_PREV && h.page > 0) {
                    sound(p);
                    int to = h.page - 1;
                    reopen(p, () -> openCodex(p, to));
                } else if (slot == SLOT_NEXT && h.page < h.pages - 1) {
                    sound(p);
                    int to = h.page + 1;
                    reopen(p, () -> openCodex(p, to));
                } else if (slot == SLOT_LEFT && plugin.powers().has(p)) {
                    sound(p);
                    reopen(p, () -> openMain(p));
                } else if (slot == SLOT_CLOSE) {
                    p.closeInventory();
                }
            }
            case KEYS -> {
                int ability = abilityAt(h.power, slot);
                if (ability > 0 && keysEditable()) {
                    sound(p);
                    reopen(p, () -> openPick(p, ability));
                } else if (slot == SLOT_LEFT) {
                    sound(p);
                    reopen(p, () -> openMain(p));
                } else if (slot == SLOT_KEYS_RESET && keysEditable() && plugin.powers().hasOwnCombos(p, h.power.abilityCount())) {
                    plugin.powers().resetCombos(p, h.power.abilityCount());
                    p.sendMessage(Text.msg("Your keys are back to the server's keys.", NamedTextColor.GREEN));
                    sound(p);
                    reopen(p, () -> openKeys(p));
                } else if (slot == SLOT_CLOSE) {
                    p.closeInventory();
                }
            }
            case PICK -> {
                Combo pick = h.combos.get(slot);
                if (slot == SLOT_PICK_PRESS) {
                    if (plugin.powers().get(p) != h.power || !keysEditable()) {
                        reopen(p, () -> openMain(p));
                        return;
                    }
                    sound(p);
                    Power power = h.power;
                    int ability = h.page;
                    // the menu closes and the next key the player presses is saved (KeyCapture)
                    reopen(p, () -> plugin.keyCapture().start(p, power, ability));
                } else if (slot == SLOT_PICK_PAGE) {
                    sound(p);
                    int ability = h.page;
                    int to = h.sub == 1 ? 0 : 1;
                    reopen(p, () -> openPick(p, ability, to));
                } else if (pick != null) {
                    // the power may have changed while the menu was open
                    if (plugin.powers().get(p) != h.power) {
                        reopen(p, () -> openMain(p));
                        return;
                    }
                    plugin.powers().setCombo(p, h.power, h.page, pick);
                    p.sendMessage(Text.msg(Component.text(plugin.powers().slotName(p, h.page) + ": ", NamedTextColor.WHITE)
                            .append(Keys.combo(pick, NamedTextColor.YELLOW))));
                    sound(p);
                    reopen(p, () -> openKeys(p));
                } else if (slot == SLOT_LEFT) {
                    sound(p);
                    reopen(p, () -> openKeys(p));
                } else if (slot == SLOT_CLOSE) {
                    p.closeInventory();
                }
            }
            case TRUST -> {
                UUID id = h.players.get(slot);
                int page = h.page;
                if (id != null) {
                    plugin.trust().untrust(p, id);
                    sound(p);
                    reopen(p, () -> openTrust(p, page));
                } else if (slot == SLOT_TRUST_ADD && plugin.trust().enabled()) {
                    sound(p);
                    reopen(p, () -> openTrustAdd(p, 0));
                } else if (slot == SLOT_PREV && page > 0) {
                    sound(p);
                    reopen(p, () -> openTrust(p, page - 1));
                } else if (slot == SLOT_NEXT && page < h.pages - 1) {
                    sound(p);
                    reopen(p, () -> openTrust(p, page + 1));
                } else if (slot == SLOT_LEFT && plugin.powers().has(p)) {
                    sound(p);
                    reopen(p, () -> openMain(p));
                } else if (slot == SLOT_CLOSE) {
                    p.closeInventory();
                }
            }
            case TRUST_ADD -> {
                UUID id = h.players.get(slot);
                int page = h.page;
                if (id != null) {
                    // they may have left while the menu was open: trusting works for offline players too
                    plugin.trust().trust(p, Bukkit.getOfflinePlayer(id));
                    reopen(p, () -> openTrust(p, 0));
                } else if (slot == SLOT_PREV && page > 0) {
                    sound(p);
                    reopen(p, () -> openTrustAdd(p, page - 1));
                } else if (slot == SLOT_NEXT && page < h.pages - 1) {
                    sound(p);
                    reopen(p, () -> openTrustAdd(p, page + 1));
                } else if (slot == SLOT_LEFT) {
                    sound(p);
                    reopen(p, () -> openTrust(p, 0));
                } else if (slot == SLOT_CLOSE) {
                    p.closeInventory();
                }
            }
        }
    }

    /** Which ability (1-based) sits in this slot of the KEYS screen. 0 = none. */
    private static int abilityAt(Power power, int invSlot) {
        if (power == null) return 0;
        int[] slots = abilitySlots(power);
        for (int i = 0; i < Math.min(slots.length, power.abilityCount()); i++) {
            if (slots[i] == invSlot) return i + 1;
        }
        return 0;
    }

    /** Called by the HUD task while a MAIN menu is open so cooldowns tick down live. */
    public void refresh(Player p, Holder h) {
        if (h.view != View.MAIN || h.power == null || h.inventory == null) return;
        Power current = plugin.powers().get(p);
        if (current != h.power) return;
        int[] slots = abilitySlots(h.power);
        for (int slot = 1; slot <= h.power.abilityCount(); slot++) {
            h.inventory.setItem(slots[slot - 1], slotItem(p, h.power, slot));
        }
    }

    private void reopen(Player p, Runnable open) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) open.run();
        });
    }

    private static void sound(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }
}

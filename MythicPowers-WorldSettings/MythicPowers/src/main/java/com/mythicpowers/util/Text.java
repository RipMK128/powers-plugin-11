package com.mythicpowers.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Text {

    private Text() {}

    public static final TextColor BRAND = TextColor.color(0xC9A2FF);

    public static Component prefix() {
        return Component.text("✦ ", BRAND)
                .append(Component.text("Mythic", TextColor.color(0xE0C3FF)).decoration(TextDecoration.BOLD, true))
                .append(Component.text("Powers", TextColor.color(0x9F6BFF)).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" » ", NamedTextColor.DARK_GRAY));
    }

    public static Component msg(String text, TextColor color) {
        return prefix().append(Component.text(text, color));
    }

    public static Component msg(Component body) {
        return prefix().append(body);
    }

    public static String seconds(double s) {
        if (s < 10) return String.format(Locale.US, "%.1fs", s);
        return ((int) Math.ceil(s)) + "s";
    }

    public static String hearts(double hp) {
        double h = hp / 2.0;
        if (h == Math.floor(h)) return ((int) h) + "❤";
        return String.format(Locale.US, "%.1f❤", h);
    }

    public static String num(double d) {
        if (d == Math.floor(d)) return String.valueOf((int) d);
        return String.format(Locale.US, "%.1f", d);
    }

    public static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && line.length() + word.length() + 1 > width) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** Removes the default italic that Minecraft puts on item names / lore. */
    public static Component plain(Component c) {
        return c.decoration(TextDecoration.ITALIC, false);
    }

    /** Small capital letters for a-z, in order (Minecraft draws them from its built-in Unicode font). */
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    /** "Ability 2" -> "ᴀʙɪʟɪᴛʏ 2": the small label style of the choice menu. Other characters stay as they are. */
    public static String smallCaps(String text) {
        StringBuilder b = new StringBuilder(text.length());
        for (char ch : text.toCharArray()) {
            char low = Character.toLowerCase(ch);
            b.append(low >= 'a' && low <= 'z' ? SMALL_CAPS.charAt(low - 'a') : ch);
        }
        return b.toString();
    }
}

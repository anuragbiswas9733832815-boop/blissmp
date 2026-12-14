package com.blissmp.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Faithful re-implementation of Skript's {@code TextComponentParser} pipeline so
 * that every name/lore comparison in the original scripts keeps working.
 *
 * <p>Pipeline (identical order to Skript):</p>
 * <ol>
 *   <li>{@code <##RRGGBB>} → {@code <#RRGGBB>} and {@code <multi word>} →
 *       {@code <multi_word>} colour tags,</li>
 *   <li>legacy {@code &x} / {@code §x} codes (including {@code &x&R&R&G&G&B&B}
 *       hex form) → MiniMessage tags,</li>
 *   <li>MiniMessage deserialisation.</li>
 * </ol>
 *
 * <p>Comparisons are performed on the canonical MiniMessage serialisation of both
 * sides, which is symmetric with item construction — exactly the semantics the
 * original Skript {@code contains} checks relied on.</p>
 */
public final class Text {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    /** {@code <##aabbcc>} double-hashtag hex tags. */
    private static final Pattern DOUBLE_HASHTAG =
            Pattern.compile("<(##[a-fA-F0-9]{6})>");
    /** {@code <two words>} potential colour names. */
    private static final Pattern TWO_WORDS =
            Pattern.compile("<([a-zA-Z]+ [a-zA-Z]+)>");
    /** Minecraft legacy {@code &x&R&R&G&G&B&B} hex form. */
    private static final Pattern LEGACY_HEX =
            Pattern.compile("[&§]x(?:[&§][0-9A-Fa-f]){6}");
    /** Standard legacy codes. */
    private static final Pattern LEGACY_CODE =
            Pattern.compile("[&§]([0-9A-Fa-fk-oK-OrR])");
    /** Backslash escapes before tags/codes. */
    private static final Pattern ESCAPE = Pattern.compile("(\\\\+)([&§<])");

    private static final Map<Character, String> LEGACY_NAMES = Map.ofEntries(
            Map.entry('0', "black"), Map.entry('1', "dark_blue"),
            Map.entry('2', "dark_green"), Map.entry('3', "dark_aqua"),
            Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"),
            Map.entry('6', "gold"), Map.entry('7', "gray"),
            Map.entry('8', "dark_gray"), Map.entry('9', "blue"),
            Map.entry('a', "green"), Map.entry('b', "aqua"),
            Map.entry('c', "red"), Map.entry('d', "light_purple"),
            Map.entry('e', "yellow"), Map.entry('f', "white"),
            Map.entry('k', "obfuscated"), Map.entry('l', "bold"),
            Map.entry('m', "strikethrough"), Map.entry('n', "underlined"),
            Map.entry('o', "italic"), Map.entry('r', "reset"));

    private Text() {
    }

    // ------------------------------------------------------------------
    // Parsing
    // ------------------------------------------------------------------

    /** Parses Skript-style formatted text (legacy codes + hex tags + MiniMessage). */
    public static Component parse(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        try {
            return MM.deserialize(reformat(input));
        } catch (RuntimeException ex) {
            // Mirrors Skript's TextComponentParser fallback: unparseable legacy
            // formatting is kept as literal text instead of failing the whole line.
            return Component.text(input);
        }
    }

    /** Parses MiniMessage input (alias of {@link #parse} — pipeline is unified). */
    public static Component mm(String input) {
        return parse(input);
    }

    /** Legacy {@code &} colour parsing (alias of {@link #parse}). */
    public static Component legacy(String input) {
        return parse(input);
    }

    /** Reformats text exactly like Skript's {@code TextComponentParser.reformatText}. */
    static String reformat(String text) {
        if (text.indexOf('<') != -1) {
            text = DOUBLE_HASHTAG.matcher(text).replaceAll(result -> {
                String tag = result.group(1); // ##RRGGBB
                return "<#" + tag.substring(2) + ">";
            });
            text = TWO_WORDS.matcher(text).replaceAll(result -> {
                String tag = result.group(1).replace(' ', '_');
                if (isColorTag(tag)) {
                    return "<" + tag + ">";
                }
                return result.group();
            });
        }
        if (text.indexOf('&') != -1 || text.indexOf('§') != -1) {
            text = replaceLegacyHex(text);
            text = replaceLegacyCodes(text);
        }
        return text;
    }

    private static boolean isColorTag(String tag) {
        try {
            NamedTextColor.NAMES.value(tag);
            return true;
        } catch (IllegalArgumentException ex) {
            return tag.startsWith("#") && tag.length() == 7;
        }
    }

    private static String replaceLegacyHex(String text) {
        Matcher m = LEGACY_HEX.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String raw = m.group();
            StringBuilder hex = new StringBuilder("<#");
            for (int i = 3; i <= 13; i += 2) {
                hex.append(Character.toUpperCase(raw.charAt(i)));
            }
            hex.append('>');
            m.appendReplacement(out, Matcher.quoteReplacement(hex.toString()));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String replaceLegacyCodes(String text) {
        Matcher m = LEGACY_CODE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            int backslashes = 0;
            int idx = m.start() - 1;
            while (idx >= 0 && text.charAt(idx) == '\\') {
                backslashes++;
                idx--;
            }
            String kept = "\\".repeat(Math.max(backslashes - 1, 0));
            String replacement;
            if (backslashes % 2 == 1) {
                replacement = kept + m.group(); // escaped → literal
            } else {
                String name = LEGACY_NAMES.get(
                        Character.toLowerCase(m.group(1).charAt(0)));
                replacement = kept + '<' + name + '>';
            }
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    // ------------------------------------------------------------------
    // Serialisation / comparison (symmetric with parse)
    // ------------------------------------------------------------------

    /** Canonical MiniMessage serialisation of a component. */
    public static String serialize(Component component) {
        if (component == null) {
            return "";
        }
        return MM.serialize(component);
    }

    /** Plain text without any formatting. */
    public static String plain(Component component) {
        if (component == null) {
            return "";
        }
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    /**
     * Skript's {@code component contains "needle"}: both sides are pushed through
     * the same parse → serialise pipeline, then a plain substring test is run.
     */
    public static boolean contains(Component container, String needle) {
        if (container == null || needle == null) {
            return false;
        }
        return serialize(container).contains(serialize(parse(needle)));
    }

    /** True if any of the needles is contained (Skript's {@code contains a or b}). */
    public static boolean containsAny(Component container, String... needles) {
        for (String needle : needles) {
            if (contains(container, needle)) {
                return true;
            }
        }
        return false;
    }

    /** String-side contains (both raw strings, Skript's string contains). */
    public static boolean stringContains(String container, String needle) {
        if (container == null || needle == null) {
            return false;
        }
        return container.contains(needle);
    }

    /** List containment where elements may be components or strings. */
    public static boolean listContains(List<?> list, String needle) {
        if (list == null || needle == null) {
            return false;
        }
        for (Object element : list) {
            if (element == null) {
                continue;
            }
            if (element instanceof Component component) {
                if (contains(component, needle)) {
                    return true;
                }
            } else if (String.valueOf(element).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Lore containment used by the original gem/mythical checks: per-line
     * containment plus adjacent lines joined with a space (some original checks
     * matched two consecutive lore lines as one string).
     */
    public static boolean loreContains(net.kyori.adventure.text.Component[] lore,
                                       String needle) {
        if (lore == null || needle == null) {
            return false;
        }
        String target = serialize(parse(needle));
        for (Component line : lore) {
            if (serialize(line).contains(target)) {
                return true;
            }
        }
        for (int i = 0; i + 1 < lore.length; i++) {
            String joined = serialize(lore[i]) + " " + serialize(lore[i + 1]);
            if (joined.contains(target)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Helpers used across converted scripts
    // ------------------------------------------------------------------

    /** Strips all formatting, returning plain text. */
    public static String strip(String input) {
        if (input == null) {
            return "";
        }
        return plain(parse(input));
    }

    /** Translates {@code &} codes to legacy {@code §} form (item-meta legacy APIs). */
    public static String legacySection(String input) {
        if (input == null) {
            return "";
        }
        return input.replace('&', '§');
    }

    /** Replaces {@code %nl%} the way Skript did. */
    public static String newlines(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("%nl%", "\n");
    }

    /** Joins a list of parts with a separator (Skript's {@code join ... by}). */
    public static String join(String separator, List<?> parts) {
        StringBuilder out = new StringBuilder();
        boolean first = true;
        for (Object part : parts) {
            if (!first) {
                out.append(separator);
            }
            out.append(part);
            first = false;
        }
        return out.toString();
    }

    /** Formats a double the way Skript rendered numbers (drops trailing .0). */
    public static String number(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }

    /** Sends a formatted message to a command sender. */
    public static void send(net.kyori.adventure.audience.Audience audience,
                            String input) {
        if (audience != null) {
            audience.sendMessage(parse(input));
        }
    }

    /** Bold white component used in several original messages. */
    public static Component boldWhite(String text) {
        return Component.text(text, NamedTextColor.WHITE, TextDecoration.BOLD);
    }

    /** Lowercased key helper (locale-safe). */
    public static String key(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}

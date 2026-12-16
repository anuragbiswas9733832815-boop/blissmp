package com.blissmp.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Unified Skript / legacy / MiniMessage text parser and serialiser for Paper 1.21+.
 *
 * <p>Supported colour and formatting syntaxes (freely mixable in the same string):</p>
 * <ul>
 *   <li>Skript double-hash hex: {@code <##RRGGBB>}</li>
 *   <li>MiniMessage / single-hash hex: {@code <#RRGGBB>}</li>
 *   <li>Java / Spigot shorthand hex: {@code &#RRGGBB} / {@code §#RRGGBB}</li>
 *   <li>Bukkit legacy hex: {@code &x&R&R&G&G&B&B} / {@code §x§R§R§G§G§B§B}</li>
 *   <li>Legacy colours &amp; formats: {@code &0}–{@code &f}, {@code &k}–{@code &o},
 *       {@code &r} (and {@code §} equivalents)</li>
 *   <li>Skript named two-word colours: {@code <dark red>}, {@code <light purple>}, etc.</li>
 *   <li>Native MiniMessage tags: {@code <gradient:...>}, {@code <click:...>},
 *       {@code <hover:...>}, {@code <font:...>}, {@code <rainbow>}, etc.</li>
 * </ul>
 *
 * <p><b>Java/Paper colour semantics fixes:</b></p>
 * <ol>
 *   <li>Every colour code resets active text decorations ({@code bold}, {@code italic},
 *       {@code underlined}, {@code strikethrough}, {@code obfuscated}) via explicit
 *       MiniMessage negation tags — matching Minecraft/Skript legacy behaviour so
 *       {@code &l}, {@code &k}, {@code &o}, etc. never bleed past the next colour code,
 *       while preserving enclosing {@code <click>}/{@code <hover>}/{@code <font>} tags.</li>
 *   <li>Parsed components default {@link TextDecoration#ITALIC} to {@code FALSE} when
 *       unset so item display names and lore never render in Minecraft's unwanted
 *       default italics (explicit {@code &o} / {@code <italic>} still renders italic).</li>
 *   <li>Canonical serialisation uses flat legacy {@code §} + {@code §x§R§R§G§G§B§B}
 *       hex format (identical to Skript's internal string checks), making
 *       {@link #contains}, {@link #loreContains}, and item-name equality symmetric and
 *       immune to closing-tag or {@code <!italic>} mismatches.</li>
 * </ol>
 */
public final class Text {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    /** Bounded cache of canonical §-serialized needle strings used by contains/lore checks. */
    private static final int NEEDLE_CACHE_MAX = 4096;
    private static final Map<String, String> CANONICAL_NEEDLE_CACHE = new ConcurrentHashMap<>();

    /**
     * Flat legacy § serialiser with full 24-bit RGB hex ({@code §x§R§R§G§G§B§B}).
     * Produces canonical strings matching Skript's colour/contains semantics.
     */
    private static final LegacyComponentSerializer LEGACY_HEX_SER =
            LegacyComponentSerializer.builder()
                    .character('§')
                    .hexColors()
                    .useUnusualXRepeatedCharacterHexFormat()
                    .build();

    /**
     * Negates all 5 formatting decorations without closing enclosing MiniMessage
     * interactive/font tags ({@code <click>}, {@code <hover>}, {@code <font>}).
     */
    private static final String RESET_DECORATIONS = "<!b><!i><!u><!st><!obf>";

    /** {@code <##aabbcc>} Skript double-hashtag hex tags. */
    private static final Pattern DOUBLE_HASHTAG =
            Pattern.compile("<##([a-fA-F0-9]{6})>");
    /** {@code <#aabbcc>} single-hashtag hex tags (exact 6 hex digits; leaves gradients untouched). */
    private static final Pattern SINGLE_HASHTAG =
            Pattern.compile("<#([a-fA-F0-9]{6})>");
    /** {@code &#aabbcc} / {@code §#aabbcc} shorthand hex codes. */
    private static final Pattern AMP_HEX =
            Pattern.compile("[&§]#([0-9A-Fa-f]{6})");
    /** {@code <two words>} potential colour names. */
    private static final Pattern TWO_WORDS =
            Pattern.compile("<([a-zA-Z]+ [a-zA-Z]+)>");
    /** Minecraft legacy {@code &x&R&R&G&G&B&B} hex form. */
    private static final Pattern LEGACY_HEX =
            Pattern.compile("[&§]x(?:[&§][0-9A-Fa-f]){6}");
    /** Standard legacy codes. */
    private static final Pattern LEGACY_CODE =
            Pattern.compile("[&§]([0-9A-Fa-fk-oK-OrR])");

    private static final Map<Character, String> LEGACY_COLORS = Map.ofEntries(
            Map.entry('0', "black"), Map.entry('1', "dark_blue"),
            Map.entry('2', "dark_green"), Map.entry('3', "dark_aqua"),
            Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"),
            Map.entry('6', "gold"), Map.entry('7', "gray"),
            Map.entry('8', "dark_gray"), Map.entry('9', "blue"),
            Map.entry('a', "green"), Map.entry('b', "aqua"),
            Map.entry('c', "red"), Map.entry('d', "light_purple"),
            Map.entry('e', "yellow"), Map.entry('f', "white"));

    private static final Map<Character, String> LEGACY_FORMATS = Map.ofEntries(
            Map.entry('k', "obfuscated"), Map.entry('l', "bold"),
            Map.entry('m', "strikethrough"), Map.entry('n', "underlined"),
            Map.entry('o', "italic"), Map.entry('r', "reset"));

    private Text() {
    }

    // ------------------------------------------------------------------
    // Parsing
    // ------------------------------------------------------------------

    /**
     * Parses Skript-style formatted text (legacy codes + hex tags + MiniMessage)
     * with non-italic default and legacy decoration-reset semantics.
     */
    public static Component parse(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        if (isPlainLiteral(input)) {
            return Component.text(input)
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }
        try {
            return MM.deserialize(reformat(input))
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        } catch (RuntimeException ex) {
            // Mirrors Skript's TextComponentParser fallback: unparseable legacy
            // formatting is kept as literal text instead of failing the whole line.
            return Component.text(input)
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }
    }

    /** True when {@code s} contains no colour/MiniMessage/escape control characters. */
    private static boolean isPlainLiteral(String s) {
        return s.indexOf('<') == -1 && s.indexOf('&') == -1
                && s.indexOf('§') == -1 && s.indexOf('\\') == -1;
    }

    /**
     * Returns the canonical {@code §}-hex representation of {@code needle},
     * cached across calls so hot 1-tick gem/lore checks avoid re-running
     * regexes and MiniMessage deserialization on static patterns.
     */
    public static String canonicalNeedle(String needle) {
        if (needle == null || needle.isEmpty()) {
            return "";
        }
        if (isPlainLiteral(needle)) {
            return needle;
        }
        String cached = CANONICAL_NEEDLE_CACHE.get(needle);
        if (cached != null) {
            return cached;
        }
        String computed = serialize(parse(needle));
        if (CANONICAL_NEEDLE_CACHE.size() < NEEDLE_CACHE_MAX) {
            CANONICAL_NEEDLE_CACHE.put(needle, computed);
        }
        return computed;
    }

    /** Parses formatted text for item display names and lore (alias of {@link #parse}). */
    public static Component item(String input) {
        return parse(input);
    }

    /** Parses MiniMessage input (alias of {@link #parse} — pipeline is unified). */
    public static Component mm(String input) {
        return parse(input);
    }

    /** Legacy {@code &} colour parsing (alias of {@link #parse}). */
    public static Component legacy(String input) {
        return parse(input);
    }

    /**
     * Reformats Skript/legacy colour codes and hex tags into MiniMessage markup
     * with proper Minecraft decoration-reset semantics on every colour code.
     */
    static String reformat(String text) {
        if (text.indexOf('<') != -1) {
            // Order matters: convert <##RRGGBB> to <#RRGGBB> first, then add
            // decoration reset to every standalone <#RRGGBB> tag once.
            text = DOUBLE_HASHTAG.matcher(text).replaceAll("<#$1>");
            text = replaceSingleHashtag(text);
            text = TWO_WORDS.matcher(text).replaceAll(result -> {
                String tag = result.group(1).replace(' ', '_').toLowerCase(Locale.ROOT);
                if (isColorTag(tag)) {
                    return Matcher.quoteReplacement(RESET_DECORATIONS + '<' + tag + '>');
                }
                return Matcher.quoteReplacement(result.group());
            });
        }
        if (text.indexOf('&') != -1 || text.indexOf('§') != -1) {
            text = replaceLegacyHex(text);
            text = replaceAmpHex(text);
            text = replaceLegacyCodes(text);
        }
        return text;
    }

    private static boolean isColorTag(String tag) {
        return NamedTextColor.NAMES.value(tag) != null
                || (tag.startsWith("#") && tag.length() == 7);
    }

    private static String replaceSingleHashtag(String text) {
        Matcher m = SINGLE_HASHTAG.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            int backslashes = countPrecedingBackslashes(text, m.start());
            if (backslashes % 2 == 1) {
                // Escaped \<#RRGGBB> → leave intact for MiniMessage escaping
                m.appendReplacement(out, Matcher.quoteReplacement(m.group()));
            } else {
                String hex = m.group(1).toUpperCase(Locale.ROOT);
                m.appendReplacement(out,
                        Matcher.quoteReplacement(RESET_DECORATIONS + "<#" + hex + '>'));
            }
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String replaceLegacyHex(String text) {
        Matcher m = LEGACY_HEX.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String raw = m.group();
            StringBuilder hex = new StringBuilder(RESET_DECORATIONS).append("<#");
            for (int i = 3; i <= 13; i += 2) {
                hex.append(Character.toUpperCase(raw.charAt(i)));
            }
            hex.append('>');
            m.appendReplacement(out, Matcher.quoteReplacement(hex.toString()));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String replaceAmpHex(String text) {
        Matcher m = AMP_HEX.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            int backslashes = countPrecedingBackslashes(text, m.start());
            if (backslashes % 2 == 1) {
                m.appendReplacement(out, Matcher.quoteReplacement(m.group()));
            } else {
                String hex = m.group(1).toUpperCase(Locale.ROOT);
                m.appendReplacement(out,
                        Matcher.quoteReplacement(RESET_DECORATIONS + "<#" + hex + '>'));
            }
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String replaceLegacyCodes(String text) {
        Matcher m = LEGACY_CODE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            int backslashes = countPrecedingBackslashes(text, m.start());
            if (backslashes > 0) {
                m.appendReplacement(out, "");
                // Remove the preceding backslashes just appended so we can emit
                // the unescaped count cleanly (\&a -> &a, \\&a -> \\<!b>... -> \ + <green>).
                int remove = Math.min(backslashes, out.length());
                out.setLength(out.length() - remove);
                if (backslashes % 2 == 1) {
                    out.append("\\".repeat(backslashes / 2));
                    out.append(m.group()); // escaped -> literal
                } else {
                    // Double for MiniMessage because the emitted tag starts with '<'
                    out.append("\\".repeat(backslashes));
                    appendLegacyCode(out, m.group(1).charAt(0));
                }
            } else {
                StringBuilder rep = new StringBuilder();
                appendLegacyCode(rep, m.group(1).charAt(0));
                m.appendReplacement(out, Matcher.quoteReplacement(rep.toString()));
            }
        }
        m.appendTail(out);
        return out.toString();
    }

    private static void appendLegacyCode(StringBuilder out, char rawCode) {
        char code = Character.toLowerCase(rawCode);
        String color = LEGACY_COLORS.get(code);
        if (color != null) {
            out.append(RESET_DECORATIONS).append('<').append(color).append('>');
        } else {
            String fmt = LEGACY_FORMATS.get(code);
            out.append('<').append(fmt).append('>');
        }
    }

    private static int countPrecedingBackslashes(String text, int start) {
        int backslashes = 0;
        int idx = start - 1;
        while (idx >= 0 && text.charAt(idx) == '\\') {
            backslashes++;
            idx--;
        }
        return backslashes;
    }

    // ------------------------------------------------------------------
    // Serialisation / comparison (symmetric with parse)
    // ------------------------------------------------------------------

    /**
     * Canonical flat legacy {@code §} + {@code §x§R§R§G§G§B§B} serialisation.
     * Symmetric with {@link #parse(String)} and immune to MiniMessage closing-tag
     * or {@code <!italic>} wrapper discrepancies during substring checks.
     */
    public static String serialize(Component component) {
        if (component == null) {
            return "";
        }
        return LEGACY_HEX_SER.serialize(component);
    }

    /** MiniMessage serialisation of a component (for tools that need tag markup). */
    public static String miniSerialize(Component component) {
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
     * the same parse → canonical legacy serialise pipeline, then tested via substring.
     */
    public static boolean contains(Component container, String needle) {
        if (container == null || needle == null) {
            return false;
        }
        return serialize(container).contains(canonicalNeedle(needle));
    }

    /** True if any of the needles is contained (Skript's {@code contains a or b}). */
    public static boolean containsAny(Component container, String... needles) {
        if (container == null || needles == null || needles.length == 0) {
            return false;
        }
        String serialized = serialize(container);
        for (String needle : needles) {
            if (needle != null && serialized.contains(canonicalNeedle(needle))) {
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

    /** Serialises a list of lore components once for multi-needle checks. */
    public static String[] serializeLines(List<Component> lore) {
        if (lore == null || lore.isEmpty()) {
            return new String[0];
        }
        String[] out = new String[lore.size()];
        for (int i = 0; i < lore.size(); i++) {
            out[i] = serialize(lore.get(i));
        }
        return out;
    }

    /** Tests a single needle against pre-serialised canonical lore lines. */
    public static boolean loreLinesContain(String[] serializedLines, String needle) {
        if (serializedLines == null || serializedLines.length == 0 || needle == null) {
            return false;
        }
        String target = canonicalNeedle(needle);
        for (String line : serializedLines) {
            if (line.contains(target)) {
                return true;
            }
        }
        if (serializedLines.length >= 2 && target.indexOf(' ') >= 0) {
            for (int i = 0; i + 1 < serializedLines.length; i++) {
                if ((serializedLines[i] + " " + serializedLines[i + 1]).contains(target)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Tests multiple needles against pre-serialised canonical lore lines. */
    public static boolean loreLinesContainAny(String[] serializedLines, String... needles) {
        if (serializedLines == null || serializedLines.length == 0 || needles == null) {
            return false;
        }
        for (String needle : needles) {
            if (needle != null && loreLinesContain(serializedLines, needle)) {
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
        if (lore == null || lore.length == 0 || needle == null) {
            return false;
        }
        String[] serialized = new String[lore.length];
        for (int i = 0; i < lore.length; i++) {
            serialized[i] = serialize(lore[i]);
        }
        return loreLinesContain(serialized, needle);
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

    /**
     * Translates Skript/MiniMessage/legacy input into full Bukkit legacy {@code §}
     * form (including {@code §x§R§R§G§G§B§B} hex) for external legacy String APIs.
     */
    public static String legacySection(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        return serialize(parse(input));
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
        return Component.text(text, NamedTextColor.WHITE, TextDecoration.BOLD)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** Lowercased key helper (locale-safe). */
    public static String key(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}

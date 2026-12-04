package com.modernchat.util;

import lombok.extern.slf4j.Slf4j;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Expands the game's text markup in chat messages, e.g. {@code <int_0=500000>} and
 * {@code <int_0:spacer>} in drop broadcasts, or {@code <switch,int_p1,he's,she's,they're>}
 * in pet broadcasts.
 * <p>
 * The server sends this markup raw; the client expands it when a script sets a widget's text,
 * so the vanilla chatbox shows "500,000" while RuneLite's chat events still carry the markup.
 * Modern Chat draws messages itself, so it expands them the same way. This mirrors the
 * client's own formatter, quirks included, so a message reads exactly as it does in the
 * vanilla chatbox:
 * <ul>
 *   <li>{@code <int_N=v>}, {@code <long_N=v>}, {@code <bool_N=0|1>} and {@code <str_N="v">}
 *       set a variable and print nothing; {@code <int_N=pronoun>} stores the player's pronoun.</li>
 *   <li>{@code <int_N>} and {@code <long_N>} print the value, {@code <int_N:spacer>} formats it
 *       (see {@link ChatMarkupFormats}); {@code <bool_N>} prints 1, 0 or -1 when unset;
 *       {@code <str_N>} prints the string, {@code :lower}/{@code :upper} change its case, and
 *       {@code str_name} falls back to the player's name.</li>
 *   <li>{@code <switch,selector,a,b,...>} picks the option at the selector's value (an int,
 *       long, bool or {@code pronoun}), or the last option when out of range.</li>
 *   <li>{@code <cond,expression,then,else>} compares variables or numbers.</li>
 *   <li>{@code <text_pronoun(he,she,they)>} picks by the player's pronoun.</li>
 *   <li>Text tags ({@code col}, {@code br}, {@code img}, ...) and unknown tags pass through.</li>
 * </ul>
 * Variables only live for one message.
 */
@Slf4j
public final class ChatMarkupUtil {

    /**
     * Pronoun index the game uses when it can't read the player's own: 0 is he, 1 she, 2 they.
     * RuneLite doesn't expose the player's pronoun, so markup that asks for it gets this one.
     * Broadcasts about other players carry their pronoun in the message itself.
     */
    public static final int DEFAULT_PRONOUN = 2;

    private static final String TEXT_PRONOUN = "text_pronoun(";
    private static final Pattern ARG_SEPARATOR = Pattern.compile("(?<!\\\\),");
    private static final Pattern COMPARISON = Pattern.compile("[<>=!]+");

    private ChatMarkupUtil() {
    }

    /**
     * Expands the markup in a chat message. Text without a tag is returned as-is.
     *
     * @param pronoun the player's pronoun index, see {@link #DEFAULT_PRONOUN}
     * @param playerName the local player's name, for {@code str_name}
     */
    public static String format(@Nullable String text, int pronoun, @Nullable String playerName) {
        if (text == null || text.indexOf('<') < 0) return text;

        try {
            return new Formatter(pronoun, playerName).format(text);
        } catch (RuntimeException ex) {
            // Never lose the message over its markup
            log.debug("Failed to format chat markup in {}", text, ex);
            return text;
        }
    }

    private static final class Formatter {
        private final int pronoun;
        @Nullable private final String playerName;
        private final Map<String, Integer> ints = new HashMap<>();
        private final Map<String, Long> longs = new HashMap<>();
        private final Map<String, Boolean> bools = new HashMap<>();
        private final Map<String, String> strings = new HashMap<>();

        Formatter(int pronoun, @Nullable String playerName) {
            this.pronoun = pronoun;
            this.playerName = playerName;
        }

        String format(String text) {
            StringBuilder out = new StringBuilder(text.length());
            int end = -1;
            while (true) {
                int open = indexOfUnescaped(text, '<', end + 1);
                if (open == -1) {
                    if (end == -1) return text;
                    out.append(text, end + 1, text.length());
                    break;
                }

                out.append(text, end + 1, open);

                int bodyStart = open + 1;
                if (text.startsWith("cond", bodyStart)) {
                    // A condition may compare with < or >, so its tag closes after the
                    // expression, which is the second argument
                    int comma = text.indexOf(',', bodyStart);
                    comma = text.indexOf(',', comma + 1);
                    end = comma == -1 ? -1 : findClose(text, comma + 1);
                } else {
                    end = findClose(text, bodyStart);
                }

                // Like the game, an unclosed tag drops the rest of the text
                if (end == -1) break;

                apply(text.substring(bodyStart, end), out);
            }
            return out.toString();
        }

        private void apply(String tag, StringBuilder out) {
            int mark = out.length();
            try {
                applyTag(tag, out);
            } catch (RuntimeException ex) {
                // A malformed tag is kept as written for the renderer, which skips tags it
                // doesn't know, so only that tag is lost and the rest of the message formats
                log.debug("Failed to format chat markup tag <{}>", tag, ex);
                out.setLength(mark);
                out.append('<').append(tag).append('>');
            }
        }

        private void applyTag(String tag, StringBuilder out) {
            if (isTextTag(tag)) {
                out.append('<').append(tag).append('>');
            } else if (tag.startsWith("int")) {
                intTag(tag, out);
            } else if (tag.startsWith("long")) {
                longTag(tag, out);
            } else if (tag.startsWith("str")) {
                stringTag(tag, out);
            } else if (tag.startsWith("bool")) {
                boolTag(tag, out);
            } else if (tag.startsWith("switch")) {
                switchTag(tag, out);
            } else if (tag.startsWith("cond")) {
                condTag(tag, out);
            } else if (tag.startsWith(TEXT_PRONOUN)) {
                out.append(textPronoun(tag));
            } else {
                out.append('<').append(tag).append('>');
            }
        }

        private void intTag(String tag, StringBuilder out) {
            String[] set = tag.split("=");
            if (set.length == 1) {
                String[] get = tag.split(":");
                int value = ints.getOrDefault(get[0], -1);
                out.append(get.length > 1 ? ChatMarkupFormats.format(value, get[1]) : Integer.toString(value));
            } else if (set[1].equals("pronoun")) {
                ints.put(set[0], pronoun);
            } else {
                ints.put(set[0], parseInt(set[1], 0));
            }
        }

        private void longTag(String tag, StringBuilder out) {
            String[] set = tag.split("=");
            if (set.length == 1) {
                String[] get = tag.split(":");
                long value = longs.getOrDefault(get[0], -1L);
                out.append(get.length > 1 ? ChatMarkupFormats.format(value, get[1]) : Long.toString(value));
            } else {
                long value;
                try {
                    value = Long.parseLong(set[1]);
                } catch (NumberFormatException ex) {
                    value = 0L;
                }
                longs.put(set[0], value);
            }
        }

        private void boolTag(String tag, StringBuilder out) {
            String[] set = tag.split("=");
            if (set.length == 1) {
                Boolean value = bools.get(tag);
                out.append(value == null ? -1 : value ? 1 : 0);
            } else {
                int value = parseInt(set[1], -1);
                bools.put(set[0], value == 0 ? Boolean.FALSE : value == 1 ? Boolean.TRUE : null);
            }
        }

        private void stringTag(String tag, StringBuilder out) {
            int eq = tag.indexOf('=');
            if (eq != -1) {
                strings.put(tag.substring(0, eq), unquote(tag.substring(eq + 1)));
                return;
            }

            String[] get = tag.split(":");
            String value = string(get[0]);
            if (value != null && get.length > 1) {
                String modifier = get[1].toLowerCase(Locale.ROOT);
                if (modifier.equals("lower")) {
                    value = changeCase(value, true);
                } else if (modifier.equals("upper")) {
                    value = changeCase(value, false);
                }
            }
            // An unset string prints "null", as it does in the vanilla chatbox
            out.append(value);
        }

        private void switchTag(String tag, StringBuilder out) {
            String[] args = splitArgs(tag);
            String selector = args[1];

            int index = -1;
            if (selector.equals("pronoun")) {
                index = pronoun;
            } else if (ints.containsKey(selector)) {
                index = ints.get(selector);
            } else if (longs.containsKey(selector)) {
                index = (int) (long) longs.get(selector);
            } else {
                Boolean value = bools.get(selector);
                if (value != null) index = value ? 1 : 0;
            }

            String choice = index >= 0 && index < args.length - 2 ? args[2 + index] : args[args.length - 1];
            out.append(format(choice));
        }

        private void condTag(String tag, StringBuilder out) {
            String[] args = splitArgs(tag);
            if (args.length != 4) return;

            Boolean result = evaluate(args[1].trim());
            String choice = Boolean.TRUE.equals(result) ? args[2] : args[3];
            out.append(format(choice));
        }

        @Nullable
        private Boolean evaluate(String expression) {
            if (expression.startsWith("bool")) {
                String[] sides = COMPARISON.split(expression);
                if (sides.length == 1) return bools.get(expression);

                Boolean left = bools.get(sides[0].trim());
                Boolean right = bools.get(sides[1].trim());
                String op = operator(expression, sides);
                if (op.equals("=")) return Objects.equals(left, right);
                if (op.equals("!")) return !Objects.equals(left, right);
                return null;
            }

            if (expression.startsWith("!")) {
                Boolean value = bools.get(expression.substring(1));
                return value == null ? null : !value;
            }

            if (expression.startsWith("str")) {
                String value = string(expression);
                return value != null && !value.isEmpty();
            }

            String[] sides = COMPARISON.split(expression);
            String leftName = sides[0].trim();
            long left = ints.containsKey(leftName) ? ints.get(leftName) : longs.getOrDefault(leftName, -1L);
            long right = operand(sides[1].trim());

            String op = operator(expression, sides);
            switch (op) {
                case "=": return left == right;
                case "!": return left != right;
                case "<": return left < right;
                case "<=": return left <= right;
                case ">": return left > right;
                case ">=": return left >= right;
                default: return null;
            }
        }

        private long operand(String name) {
            if (ints.containsKey(name)) return ints.get(name);
            if (longs.containsKey(name)) return longs.get(name);
            if (name.equals("max_int")) return Integer.MAX_VALUE;
            if (name.equals("max_long")) return Long.MAX_VALUE;
            try {
                return Long.parseLong(name);
            } catch (NumberFormatException ex) {
                return -1L;
            }
        }

        private String textPronoun(String tag) {
            if (pronoun < 0 || pronoun > 2) return "";

            int open = tag.indexOf('(');
            if (open != TEXT_PRONOUN.length() - 1) return "";

            int close = tag.lastIndexOf(')');
            if (close != tag.length() - 1) return "";

            return splitArgs(tag.substring(open + 1, close))[pronoun];
        }

        @Nullable
        private String string(String name) {
            String value = strings.get(name);
            return value == null && name.equals("str_name") ? playerName : value;
        }
    }

    /**
     * Tags the font draws itself (see RichTextParser), so they pass through untouched. Checked
     * before the variable tags, as {@code <str>} and {@code <str=RRGGBB>} would otherwise be
     * read as {@code str_N} string variables.
     */
    private static boolean isTextTag(String tag) {
        return tag.startsWith("col=") || tag.equals("/col")
            || tag.startsWith("u=") || tag.equals("u") || tag.equals("/u")
            || tag.startsWith("shad=") || tag.equals("shad") || tag.equals("/shad")
            || tag.startsWith("str=") || tag.equals("str") || tag.equals("/str")
            || tag.equals("br") || tag.equals("n")
            || tag.equals("lt") || tag.equals("gt") || tag.equals("at")
            || tag.equals("nbh") || tag.equals("nbsp") || tag.equals("shy")
            || tag.startsWith("img=");
    }

    /** Index of {@code ch} at or after {@code from} that isn't escaped with a backslash. */
    private static int indexOfUnescaped(String text, char ch, int from) {
        int i = text.indexOf(ch, from);
        while (i > 0 && text.charAt(i - 1) == '\\') {
            i = text.indexOf(ch, i + 1);
        }
        return i;
    }

    /** Index of the '>' closing a tag whose body starts at {@code from}, counting nested tags. */
    private static int findClose(String text, int from) {
        int pos = from;
        int depth = 1;
        while (depth > 0) {
            int open = indexOfUnescaped(text, '<', pos);
            int close = indexOfUnescaped(text, '>', pos);
            if (close == -1) return -1;

            if (open > -1 && open < close) {
                pos = open + 1;
                depth++;
            } else {
                pos = close + 1;
                depth--;
            }
        }
        return pos - 1;
    }

    /** Splits a tag's arguments on commas not escaped as {@code \,}. */
    private static String[] splitArgs(String text) {
        String[] args = ARG_SEPARATOR.split(text, -1);
        for (int i = 0; i < args.length; i++) {
            args[i] = unquote(args[i]).replace("\\,", ",");
        }
        return args;
    }

    /** Strips the quotes around a value and unescapes {@code \"}. */
    private static String unquote(String value) {
        if (value.startsWith("\"")) {
            if (value.length() == 1) {
                value = "";
            } else if (value.endsWith("\"") && !value.endsWith("\\\"")) {
                value = value.substring(1, value.length() - 1);
            }
        }
        return value.replace("\\\"", "\"");
    }

    /** The comparison operator between the two sides of an expression. */
    private static String operator(String expression, String[] sides) {
        String op = expression.substring(sides[0].length());
        return op.substring(0, op.length() - sides[1].length());
    }

    /** Changes the case of the text outside tags and macros. */
    private static String changeCase(String text, boolean lower) {
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '<' || c == '@') {
                int end = text.indexOf(c == '<' ? '>' : '@', i + 1);
                if (end != -1) {
                    out.append(text, i, end + 1);
                    i = end + 1;
                    continue;
                }
            }
            out.append(lower ? Character.toLowerCase(c) : Character.toUpperCase(c));
            i++;
        }
        return out.toString();
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}

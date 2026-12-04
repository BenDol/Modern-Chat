package com.modernchat.draw;

import com.modernchat.util.ColorUtil;

import javax.annotation.Nullable;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Splits chat text into styled segments the way the game's font renderer reads its tags:
 * <ul>
 *   <li>{@code <col=RRGGBB>} sets the text color; {@code </col>} goes back to the line's base
 *       color (not to the previous color).</li>
 *   <li>{@code <u>}, {@code <u=RRGGBB>}, {@code </u>} underline; {@code <str>},
 *       {@code <str=RRGGBB>}, {@code </str>} strike through; {@code <shad>},
 *       {@code <shad=RRGGBB>}, {@code </shad>} set the shadow color. Without a color, the
 *       game draws black underlines and dark red strikethroughs for its parchment chatbox;
 *       Modern Chat draws them in the text's color so they stay visible on any backdrop.</li>
 *   <li>{@code <br>} starts a new line and resets every style; {@code <n>} starts a new line
 *       and keeps them.</li>
 *   <li>{@code <img=N>} is icon N of the game's mod icons; a missing icon draws nothing.</li>
 *   <li>{@code <lt>}, {@code <gt>}, {@code <at>}, {@code <nbh>}, {@code <nbsp>} and
 *       {@code <shy>} are characters; see {@link #SOFT_HYPHEN} and {@link #NO_BREAK_SPACE}.</li>
 *   <li>Any other tag is skipped, as the game draws nothing for it.</li>
 * </ul>
 */
public final class RichTextParser
{
    /** A {@code <shy>}: drawn as nothing, or as "-" where a line wraps at it. */
    public static final char SOFT_HYPHEN = (char) 0x00AD;
    /** A {@code <nbsp>}: a space lines never wrap at. */
    public static final char NO_BREAK_SPACE = (char) 0x00A0;

    private RichTextParser() {
    }

    /**
     * Parses text into lines of segments. There is always at least one line, and every line
     * but the last has at least one segment.
     *
     * @param base the line's base color, used before any {@code <col>} and after {@code </col>}
     */
    public static List<List<TextSegment>> parse(@Nullable String text, Color base) {
        return new State(base).parse(text == null ? "" : text);
    }

    /** Text as it reads when copied: soft hyphens dropped, no-break spaces as spaces. */
    public static String toPlainText(String text) {
        if (text.indexOf(SOFT_HYPHEN) < 0 && text.indexOf(NO_BREAK_SPACE) < 0) return text;
        return text.replace(String.valueOf(SOFT_HYPHEN), "").replace(NO_BREAK_SPACE, ' ');
    }

    private static final class State
    {
        private final Color base;
        private final List<List<TextSegment>> lines = new ArrayList<>();
        private List<TextSegment> line = new ArrayList<>();
        private final StringBuilder buf = new StringBuilder();

        private Color color;
        // null when off; textColor flags draw the line in the text's color
        @Nullable private Color underline;
        private boolean underlineInTextColor;
        @Nullable private Color strikethrough;
        private boolean strikethroughInTextColor;
        @Nullable private Color shadow;

        State(Color base) {
            this.base = base;
            this.color = base;
        }

        List<List<TextSegment>> parse(String s) {
            for (int i = 0; i < s.length(); ) {
                char ch = s.charAt(i);
                if (ch != '<') {
                    buf.append(ch);
                    i++;
                    continue;
                }

                int j = s.indexOf('>', i + 1);
                if (j < 0)
                    break; // unterminated, stop parsing

                // Original case is kept for colors and icon ids
                String raw = s.substring(i + 1, j);
                applyTag(raw, raw.toLowerCase(Locale.ROOT));
                i = j + 1;
            }

            flush();
            lines.add(line);
            return lines;
        }

        private void applyTag(String raw, String tag) {
            char entity = entity(tag);
            if (entity != 0) {
                buf.append(entity);
                return;
            }

            flush();

            if (tag.startsWith("col")) {
                color = ColorUtil.parseHexColor(raw.substring(raw.contains("=") ? 4 : 3), color);
            } else if (tag.equals("/col")) {
                color = base;
            } else if (tag.equals("u")) {
                underline = Color.BLACK;
                underlineInTextColor = true;
            } else if (tag.startsWith("u=")) {
                Color c = parseColor(raw.substring(2));
                if (c != null) {
                    underline = c;
                    underlineInTextColor = false;
                }
            } else if (tag.equals("/u")) {
                underline = null;
            } else if (tag.equals("str")) {
                strikethrough = Color.BLACK;
                strikethroughInTextColor = true;
            } else if (tag.startsWith("str=")) {
                Color c = parseColor(raw.substring(4));
                if (c != null) {
                    strikethrough = c;
                    strikethroughInTextColor = false;
                }
            } else if (tag.equals("/str")) {
                strikethrough = null;
            } else if (tag.equals("shad")) {
                shadow = Color.BLACK;
            } else if (tag.startsWith("shad=")) {
                Color c = parseColor(raw.substring(5));
                if (c != null) shadow = c;
            } else if (tag.equals("/shad")) {
                shadow = null;
            } else if (tag.equals("br")) {
                breakLine();
                color = base;
                underline = null;
                strikethrough = null;
                shadow = null;
            } else if (tag.equals("n")) {
                breakLine();
            } else if (tag.startsWith("img=")) {
                try {
                    // An id with no icon behind it draws nothing, so it needs no check here
                    line.add(new ImageSegment(Integer.parseInt(raw.substring(4)), color));
                } catch (NumberFormatException ignored) {
                    // Not an icon: skipped like any other unknown tag
                }
            }
            // Any other tag is skipped: the game draws nothing for it
        }

        private void breakLine() {
            if (line.isEmpty())
                line.add(new TextSegment("", color, decoration()));
            lines.add(line);
            line = new ArrayList<>();
        }

        private void flush() {
            if (buf.length() == 0) return;
            line.add(new TextSegment(buf.toString(), color, decoration()));
            buf.setLength(0);
        }

        private TextDecoration decoration() {
            if (underline == null && strikethrough == null && shadow == null) return TextDecoration.NONE;
            return new TextDecoration(
                underline != null && underlineInTextColor ? color : underline,
                strikethrough != null && strikethroughInTextColor ? color : strikethrough,
                shadow);
        }
    }

    /** The character a tag stands for, or 0 when it isn't a character. */
    private static char entity(String tag) {
        switch (tag) {
            case "lt": return '<';
            case "gt": return '>';
            case "at": return '@'; // the game escapes '@' so it can't start a color macro
            case "nbh": return '-'; // non-breaking hyphen, like RuneLite's Text.unescapeJagex
            case "nbsp": return NO_BREAK_SPACE;
            case "shy": return SOFT_HYPHEN;
            default: return 0;
        }
    }

    /** An opaque RRGGBB color, or null when the value isn't one (the game then ignores the tag). */
    @Nullable
    private static Color parseColor(String hex) {
        return ColorUtil.parseHexColor(hex, null);
    }
}

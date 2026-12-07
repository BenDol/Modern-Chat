package com.modernchat.draw;

import lombok.Data;

import java.awt.Color;

@Data
public class TextSegment implements Segment
{
    private final String text;
    private final Color color;
    private final TextDecoration decoration;
    private String textCache = null;

    public TextSegment() {
        this("", Color.BLACK);
    }

    public TextSegment(String t, Color c) {
        this(t, c, TextDecoration.NONE);
    }

    public TextSegment(String t, Color c, TextDecoration decoration) {
        text = t;
        color = c;
        this.decoration = decoration == null ? TextDecoration.NONE : decoration;
    }

    /** The same kind of segment with other text. */
    public final TextSegment withText(String t) {
        return create(t, color, decoration);
    }

    /**
     * This segment for a line whose base color changed. Only what was drawn in that very color
     * object changes: a color the message itself asked for stays, even if it looks the same.
     */
    public final TextSegment recolored(Color from, Color to) {
        TextDecoration newDecoration = decoration.recolored(from, to);
        return color == from || newDecoration != decoration
            ? create(text, color == from ? to : color, newDecoration) : this;
    }

    protected TextSegment create(String t, Color c, TextDecoration d) {
        return new TextSegment(t, c, d);
    }

    @Override
    public void resetCache() {
        textCache = null;
    }
}

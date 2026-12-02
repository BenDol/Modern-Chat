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

    /** A plain text segment with this segment's color and decoration. */
    public TextSegment withText(String t) {
        return new TextSegment(t, color, decoration);
    }

    @Override
    public void resetCache() {
        textCache = null;
    }
}

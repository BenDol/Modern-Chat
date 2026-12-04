package com.modernchat.draw;

import lombok.Value;
import lombok.With;

import javax.annotation.Nullable;
import java.awt.Color;

/**
 * Styles the game's text tags put on a run of text: {@code <u>} underline, {@code <str>}
 * strikethrough and {@code <shad>} shadow. A null color means the style is off (for the
 * shadow: Modern Chat's own shadow settings apply).
 */
@Value
@With
public class TextDecoration
{
    public static final TextDecoration NONE = new TextDecoration(null, null, null);

    @Nullable Color underline;
    @Nullable Color strikethrough;
    @Nullable Color shadow;

    public boolean hasLines() {
        return underline != null || strikethrough != null;
    }
}

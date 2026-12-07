package com.modernchat.draw;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.awt.Color;
import java.awt.Image;

/** An {@code <img=N>} icon: slot N of the game's mod icons. */
@Data
@EqualsAndHashCode(callSuper = true)
public final class ImageSegment extends TextSegment
{
    private final int id;
    private final Color color;
    /** The icon the line was laid out with, or null when the slot was empty. */
    private Image imageCache = null;

    public ImageSegment(int id, Color c) {
        super("<img=" + id + ">", c);
        this.id = id;
        color = c;
    }

    /** The same icon, not yet laid out. */
    public ImageSegment copy() {
        return new ImageSegment(id, color);
    }

    @Override
    protected ImageSegment create(String t, Color c, TextDecoration d) {
        return new ImageSegment(id, c);
    }

    /** Width in pixels: the icon's, or 0 for a missing icon, which the game also skips. */
    public static int widthOf(Image icon) {
        return icon != null ? Math.max(0, icon.getWidth(null)) : 0;
    }

    @Override
    public void resetCache() {
        super.resetCache();
        imageCache = null;
    }
}

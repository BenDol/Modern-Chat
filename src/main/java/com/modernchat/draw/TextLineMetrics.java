package com.modernchat.draw;

import javax.annotation.Nullable;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

/**
 * Where underlines and strikethroughs sit for one font, so they line up for every font family
 * and size. The strikethrough runs through the middle of the lowercase letters (the
 * x-height), the underline sits where the font asks for it, and both use the font's own line
 * thickness.
 * <p>
 * The x-height is read from an 'x' drawn with the same render settings as the chat, because
 * outline measurements drift from the drawn pixels for pixel fonts such as the RuneScape ones
 * at large sizes. Measured once per font change, never per frame.
 */
public final class TextLineMetrics
{
    // A glyph that reaches exactly the x-height in Latin fonts
    private static final String X_HEIGHT_GLYPH = "x";

    private final Font font;
    private final FontRenderContext frc;
    private final int thickness;
    private final int strikethroughTop;
    private final int underlineTop;

    private TextLineMetrics(Font font, FontRenderContext frc, int thickness, int strikethroughTop, int underlineTop) {
        this.font = font;
        this.frc = frc;
        this.thickness = thickness;
        this.strikethroughTop = strikethroughTop;
        this.underlineTop = underlineTop;
    }

    public static TextLineMetrics of(Font font, FontRenderContext frc) {
        LineMetrics lm = font.getLineMetrics(X_HEIGHT_GLYPH, frc);
        int thickness = Math.max(1, Math.round(lm.getUnderlineThickness()));

        // Rows of the drawn 'x', relative to the baseline: {top, bottom}, both inclusive
        int[] ink = drawnRows(font, frc);
        float xTop, xBottom;
        if (ink != null) {
            xTop = ink[0];
            xBottom = ink[1];
        } else {
            Rectangle2D x = font.createGlyphVector(frc, X_HEIGHT_GLYPH).getVisualBounds();
            // A font without an 'x' glyph: fall back to half the ascent, a typical x-height
            xTop = x.getHeight() > 0 ? (float) Math.floor(x.getY()) : -lm.getAscent() / 2f;
            xBottom = -1;
        }

        // Centered on the middle of the x-height
        int strikethroughTop = Math.round((xTop + xBottom) / 2f - (thickness - 1) / 2f);
        // Below the baseline, never touching it and never past the descent
        int maxUnderline = Math.max(1, (int) Math.floor(lm.getDescent()) - thickness);
        int underlineTop = Math.min(maxUnderline, Math.max(1, Math.round(lm.getUnderlineOffset())));

        return new TextLineMetrics(font, frc, thickness, strikethroughTop, underlineTop);
    }

    /** True when these were measured for this font and render context (positions are in the
     * chat's own coordinates, so any display scaling applies to them like to the text). */
    public boolean isFor(Font font, FontRenderContext frc) {
        return this.font.equals(font) && this.frc.equals(frc);
    }

    /** Line thickness in pixels, at least 1. */
    public int getThickness() {
        return thickness;
    }

    /** Top of the strikethrough, relative to the baseline (negative is above it). */
    public int getStrikethroughTop() {
        return strikethroughTop;
    }

    /** Top of the underline, relative to the baseline (at least 1 below it). */
    public int getUnderlineTop() {
        return underlineTop;
    }

    /**
     * Draws an 'x' as the chat would and returns its first and last rows that hold ink,
     * relative to the baseline, or null when nothing was drawn.
     */
    @Nullable
    static int[] drawnRows(Font font, FontRenderContext frc) {
        LineMetrics lm = font.getLineMetrics(X_HEIGHT_GLYPH, frc);
        int pad = 2;
        int ascent = (int) Math.ceil(lm.getAscent());
        int height = ascent + (int) Math.ceil(lm.getDescent()) + pad * 2;
        int width = (int) Math.ceil(font.getStringBounds(X_HEIGHT_GLYPH, frc).getWidth()) + pad * 2;
        if (width <= pad * 2 || height <= pad * 2) return null;

        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        int baseline = pad + ascent;
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, frc.isAntiAliased()
                ? RenderingHints.VALUE_TEXT_ANTIALIAS_ON : RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, frc.usesFractionalMetrics()
                ? RenderingHints.VALUE_FRACTIONALMETRICS_ON : RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
            g.setFont(font);
            g.setColor(Color.WHITE);
            g.drawString(X_HEIGHT_GLYPH, pad, baseline);
        } finally {
            g.dispose();
        }
        return inkRows(img, baseline);
    }

    /**
     * First and last rows, relative to the baseline, whose strongest pixel is at least half as
     * opaque as the image's strongest, so faint anti-aliased edges don't count as the letter.
     */
    @Nullable
    static int[] inkRows(BufferedImage img, int baseline) {
        int[] rowAlpha = new int[img.getHeight()];
        int maxAlpha = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++)
                rowAlpha[y] = Math.max(rowAlpha[y], img.getRGB(x, y) >>> 24);
            maxAlpha = Math.max(maxAlpha, rowAlpha[y]);
        }
        if (maxAlpha == 0) return null;

        int top = -1, bottom = -1;
        for (int y = 0; y < rowAlpha.length; y++) {
            if (rowAlpha[y] * 2 >= maxAlpha) {
                if (top < 0) top = y;
                bottom = y;
            }
        }
        return new int[]{top - baseline, bottom - baseline};
    }
}

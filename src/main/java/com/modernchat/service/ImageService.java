package com.modernchat.service;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.IndexedSprite;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.util.ImageUtil;

import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.regex.Pattern;

@Slf4j
@Singleton
public class ImageService implements ChatService
{
    public static final Pattern IMG_TAG = Pattern.compile(".*?<img=(\\d+)>\\s*(?:<[^>]+>\\s*)*([^:<>]+?)\\s*:", Pattern.CASE_INSENSITIVE);

    // Converted mod icons by slot; replaced (never resized in place) when a higher slot appears
    private volatile ModIcon[] modIconCache = new ModIcon[0];
    private BufferedImage filterIcon;

    @Inject private Client client;
    @Inject private SpriteManager spriteManager;

    @Override
    public void startUp() {

    }

    @Override
    public void shutDown() {
        modIconCache = new ModIcon[0];
    }

    public @Nullable BufferedImage getFilterIcon() {
        if (filterIcon == null) {
            try {
                filterIcon = ImageUtil.loadImageResource(getClass(), "/com/modernchat/images/filter.png");
            } catch (Exception e) {
                log.warn("Failed to load filter icon: {}", e.getMessage());
            }
        }
        return filterIcon;
    }

    /**
     * The icon an {@code <img=N>} tag draws: slot N of the game's mod icons, or null when there
     * is no such slot (the game then draws nothing). The slot is read on every call because
     * RuneLite swaps sprites in place, such as an emoji whose image finished loading after its
     * slot was reserved; the converted image is reused while the slot holds the same sprite.
     */
    public @Nullable Image getModIcon(int id) {
        return getModIcon(client.getModIcons(), id);
    }

    public boolean isValidModIcon(int id) {
        return spriteAt(client.getModIcons(), id) != null;
    }

    @Nullable
    Image getModIcon(@Nullable IndexedSprite[] icons, int id) {
        IndexedSprite sprite = spriteAt(icons, id);
        if (sprite == null)
            return null;

        // Called per drawn icon every frame, so the cache is indexed by slot (no boxing or
        // hashing). Races are harmless: a lost or unseen entry is converted again, and ModIcon
        // is immutable, so a published one is always complete.
        ModIcon[] cache = modIconCache;
        ModIcon cached = id < cache.length ? cache[id] : null;
        if (cached != null && cached.sprite == sprite)
            return cached.image;

        BufferedImage image = indexedToBufferedImage(sprite);
        if (image == null)
            return null;
        if (id >= cache.length) {
            cache = Arrays.copyOf(cache, icons.length);
            modIconCache = cache;
        }
        cache[id] = new ModIcon(sprite, image);
        return image;
    }

    private static @Nullable IndexedSprite spriteAt(@Nullable IndexedSprite[] icons, int id) {
        return icons != null && id >= 0 && id < icons.length ? icons[id] : null;
    }

    /**
     * Converts a game sprite to an image of its full size, with the pixels at the sprite's
     * offset, as the game's font draws and spaces it. Palette index 0 is transparent.
     */
    public static @Nullable BufferedImage indexedToBufferedImage(@Nullable IndexedSprite s) {
        if (s == null) return null;

        final int w = s.getWidth();
        final int h = s.getHeight();
        final int offsetX = Math.max(0, s.getOffsetX());
        final int offsetY = Math.max(0, s.getOffsetY());
        final int fullW = Math.max(s.getOriginalWidth(), offsetX + w);
        final int fullH = Math.max(s.getOriginalHeight(), offsetY + h);
        final byte[] pix = s.getPixels();
        final int[] pal = s.getPalette();
        if (fullW <= 0 || fullH <= 0 || pix == null || pal == null) return null;

        final int[] out = new int[fullW * fullH];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (i >= pix.length) break;

                int idx = pix[i] & 0xFF;
                if (idx == 0 || idx >= pal.length)
                    continue; // transparent

                int argb = pal[idx];
                // Palettes carry no alpha; every non-zero index is opaque
                if ((argb & 0xFF000000) == 0) argb |= 0xFF000000;
                out[(offsetY + y) * fullW + offsetX + x] = argb;
            }
        }

        BufferedImage bi = new BufferedImage(fullW, fullH, BufferedImage.TYPE_INT_ARGB);
        bi.setRGB(0, 0, fullW, fullH, out, 0, fullW);
        return bi;
    }

    private static final class ModIcon
    {
        final IndexedSprite sprite;
        final BufferedImage image;

        ModIcon(IndexedSprite sprite, BufferedImage image) {
            this.sprite = sprite;
            this.image = image;
        }
    }
}

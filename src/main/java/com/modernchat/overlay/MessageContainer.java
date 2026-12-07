package com.modernchat.overlay;

import com.modernchat.common.ChatMode;
import com.modernchat.common.FontStyle;
import com.modernchat.common.MessageLine;
import com.modernchat.draw.ImageSegment;
import com.modernchat.draw.Margin;
import com.modernchat.draw.Padding;
import com.modernchat.draw.PrefixSegment;
import com.modernchat.draw.RichLine;
import com.modernchat.draw.RichTextParser;
import com.modernchat.draw.RowHit;
import com.modernchat.draw.SenderSegment;
import com.modernchat.draw.TextDecoration;
import com.modernchat.draw.TextLineMetrics;
import com.modernchat.draw.TextSegment;
import com.modernchat.draw.TimestampSegment;
import com.modernchat.draw.VisualLine;
import com.modernchat.feature.ToggleChatFeature;
import com.modernchat.service.FontService;
import com.modernchat.service.ForceRecolorService;
import com.modernchat.service.ImageService;
import com.modernchat.service.MessageFilterService;
import com.modernchat.util.CanvasDrag;
import com.modernchat.util.ChatUtil;
import com.modernchat.util.ClientUtil;
import com.modernchat.util.FormatUtil;
import com.modernchat.util.GeometryUtil;
import com.modernchat.util.MathUtil;
import com.modernchat.util.StringUtil;
import com.modernchat.util.TextDrawUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.MessageNode;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.input.MouseListener;
import net.runelite.client.input.MouseManager;
import net.runelite.client.input.MouseWheelListener;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.Text;

import javax.annotation.Nullable;
import javax.inject.Inject;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

@Slf4j
public class MessageContainer extends Overlay
{
    private static final int DEFAULT_MAX_LINES = 20;
    private static final int MIN_THUMB_H = 24;
    private static final int SCROLL_TO_BOTTOM_SENTINEL = Integer.MAX_VALUE;
    /** How long after capture a line keeps being re-checked for edits by other plugins */
    public static final long EDIT_REFRESH_WINDOW_MS = 15_000L;
    /** RuneLite's default game-message highlight (ChatColorConfig #EF1020), used when unconfigured */
    private static final Color RUNELITE_HIGHLIGHT_COLOR = new Color(0xEF, 0x10, 0x20);
    /** parseRich pushes a new line on <br> and <n>, which would corrupt an in-place rebuild */
    private static final Pattern BR_TAG_PATTERN = Pattern.compile("(?i)<(br|n)>");
    // The game's chat script empties a timed line 500 client cycles (20 ms each) after it arrives
    private static final long TIMED_LINE_MILLIS = 10_000L;

    @Getter @Setter private int maxLines = DEFAULT_MAX_LINES;

    @Inject protected Client client;
    @Inject protected MouseManager mouseManager;
    @Inject protected OverlayManager overlayManager;
    @Inject protected FontService fontService;
    @Inject protected ImageService imageService;
    @Inject protected ChannelFilterState channelFilterState;
    @Inject protected ForceRecolorService forceRecolorService;
    @Inject protected MessageFilterService messageFilterService;

    // Config
    @Getter protected MessageContainerConfig config;
    @Getter protected ChatMode chatMode;
    @Getter @Setter protected boolean chromeEnabled = true;
    @Getter @Setter protected Supplier<Rectangle> boundsProvider;
    @Getter @Setter protected Function<MessageContainer, Boolean> canShowDecider = mc -> true;
    // Reports whether an interface above this overlay covers a canvas point; the mouse
    // handlers must not react to events that belong to that interface
    @Getter @Setter protected Predicate<java.awt.Point> occlusionGate = p -> false;

    // State
    @Getter @Setter protected volatile boolean hidden = false;
    @Getter @Setter protected volatile boolean isPrivate = false;
    @Getter @Setter protected volatile boolean applyChannelFilters = false;
    @Getter @Setter protected volatile boolean isPeekOverlay = false;
    @Getter @Setter protected volatile float alpha = 1f;
    @Getter private volatile float fadeAlpha = 1f;
    @Getter private volatile long fadeStartAtMs = Long.MAX_VALUE;
    @Getter private volatile boolean fading = false;
    @Getter private volatile long lastFadeResetMs = 0;
    // Per-line fade: reusable per-row alpha scratch so steady-state frames allocate nothing
    private float[] rowAlphas = new float[64];
    // Per-line fade: when non-zero, pushRich stamps this fade clock base on incoming lines
    protected long pendingFadeStartOverrideMs = 0;

    protected final Deque<RichLine> lines = new ArrayDeque<>();
    protected Font lineFont = null;
    protected FontStyle lineFontStyle = null;

    // Count of edit-tracked lines currently in the deque, kept in step with every
    // add/remove/untrack so refresh sweeps can bail out without walking anything
    private int trackedLineCount = 0;
    // Per-line fade: newest fade clock base (timestamp or override) of any line pushed so
    // far, so a fully faded container can skip its render pass without touching the lines
    private long newestFadeBaseMs = 0;

    // Viewport and scrolling
    @Getter protected volatile Rectangle lastViewport = null;
    protected final Rectangle msgViewport = new Rectangle();
    // Also set by the mouse, on the AWT thread
    @Getter @Setter protected volatile int scrollOffsetPx = 0;
    protected int contentHeightPx = 0;
    @Getter @Setter protected volatile boolean userScrolled = false;
    @Getter protected int lastLineHeight = 16;
    // Underline and strikethrough placement for the current font, re-measured when it changes
    private TextLineMetrics textLineMetrics = null;
    // Gap the last render put between messages; hit-testing must use the same layout
    protected int lastMessageGap = 0;

    // What the cached line wrapping was computed for
    private int wrapWidth = -1;
    private Font wrapFont = null;
    // Reused by the render pass; the rows themselves live in each line's cache
    private final List<VisualLine> flattenedRows = new ArrayList<>(64);
    // Parallel to flattenedRows: true for the first row of every message after the first,
    // where the message spacing gap goes. Reused so steady-state frames allocate nothing.
    private boolean[] rowStartsMessage = new boolean[64];
    // The chat colors the lines have
    private final Color[] lineColors = new Color[8];
    // Last bounds calculateViewPort was given, before its margin is applied
    private Rectangle lastRawBounds = null;

    // Scrollbar geometry for hit-tests
    protected final Rectangle thumb = new Rectangle(0, 0, 0, 0);
    @Getter protected int trackTop = 0;
    @Getter protected int trackHeight = 1;
    @Getter protected int maxScroll = 0;

    @Getter protected MouseHandler mouse;

    public MessageContainer() {
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPriority(Overlay.PRIORITY_HIGH);
    }

    public boolean isEnabled() {
        return config.isEnabled();
    }

    /**
     * The container is treated as transparent when chrome is disabled (no backdrop drawn) or
     * when the configured backdrop color is more than half-transparent. ForceRecolor and
     * Chat Colors use this to choose between their opaque and transparent palettes.
     */
    public boolean isTransparentBackdrop() {
        if (!chromeEnabled) return true;
        return isTransparentBackdrop(config != null ? config.getBackdropColor() : null);
    }

    // Assumes chrome is enabled (a backdrop is actually drawn); callers without a container
    // instance cannot apply the chromeEnabled short-circuit of the instance method above.
    public static boolean isTransparentBackdrop(Color backdrop) {
        return backdrop == null || backdrop.getAlpha() < 128;
    }

    public void startUp(MessageContainerConfig config, ChatMode chatMode) {
        startUp(config, chatMode, true);
    }

    public void startUp(MessageContainerConfig config, ChatMode chatMode, boolean registerMouse) {
        this.config = config;
        this.chatMode = chatMode;

        refreshLayer();

        // Containers shared by several chat modes are started once per mode
        if (registerMouse && this.mouse == null) {
            this.mouse = new MouseHandler();
            registerMouseListener();
        }
    }

    public void shutDown() {
        if (this.mouse != null) {
            unregisterMouseListener();
            this.mouse = null;
        }
    }

    /**
     * Applies the configured overlay layer. A layer change only takes effect when the
     * overlay is re-registered, so re-add it if it is currently attached.
     */
    public void refreshLayer() {
        OverlayLayer target = config != null && config.isRenderBehindInterfaces()
            ? OverlayLayer.UNDER_WIDGETS
            : OverlayLayer.ABOVE_WIDGETS;
        if (getLayer() == target)
            return;

        boolean attached = overlayManager.remove(this);
        setLayer(target);
        if (attached)
            overlayManager.add(this);
    }

    @Override
    public Dimension render(Graphics2D g) {
        if (!isEnabled() || hidden)
            return null;

        if (!canShow()) {
            resetFade();
            return null;
        }

        final boolean perLineFade = isFadePerLine();
        // Frame clock for line expiry and, with per-line fade, each visible line's alpha;
        // fade params are hoisted so the flatten pass computes each alpha once per frame
        final long now = System.currentTimeMillis();
        final long fadeDelayMs = perLineFade ? Math.max(0, fadeDelaySeconds() * 1000L) : 0L;
        final int fadeDurMs = perLineFade ? Math.max(1, fadeDurationMs()) : 1;
        if (perLineFade) {
            // Per-line mode bypasses the container-wide fade; lines fade individually
            fadeAlpha = 1f;
            fading = false;
            if (isFullyFadedPerLine(now, fadeDelayMs, fadeDurMs))
                return null; // every line is past its fade; skip the whole pass
        } else {
            updateFadeAlpha();
            if (fadeAlpha <= 0.01f)
                return null; // fully faded; nothing to render
        }

        // Not set until ChatOverlay first renders this container
        Rectangle vp = boundsProvider != null ? boundsProvider.get() : null;
        if (vp == null || vp.width <= 0 || vp.height <= 0)
            return null;

        // Cache the viewport for wheel/drag hit-tests
        lastViewport = calculateViewPort(vp);
        if (lastViewport == null) return null;

        // Padding and layout
        final Padding pad = config.getPadding();
        final int sbW = config.getScrollbarWidth();
        final int innerW = Math.max(1, lastViewport.width - pad.getLeft() - pad.getRight() - sbW - 6); // room for scrollbar
        final int left = lastViewport.x + pad.getLeft();
        final int right = lastViewport.x + lastViewport.width - pad.getRight();
        final int top = lastViewport.y + pad.getTop();
        final int bottom = lastViewport.y + lastViewport.height - pad.getBottom();

        // Our message viewport
        msgViewport.setBounds(left, top, innerW, bottom - top);

        // In per-line mode the container-wide fade is bypassed (fading stays false),
        // so only the external alpha applies at container level
        float actualFade = isFading() ? fadeAlpha : alpha;
        final float containerAlpha = Math.max(0f, Math.min(1f, actualFade));
        final Composite containerComposite = AlphaComposite.SrcOver.derive(containerAlpha);

        // Respect external alpha
        final Composite oldComp = g.getComposite();
        g.setComposite(containerComposite);
        try {
            // Font styles
            Font font = getLineFont();
            float fontSize = config.getLineFontSize();
            if (fontSize > 0) font = font.deriveFont(fontSize);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            if (textLineMetrics == null || !textLineMetrics.isFor(font, g.getFontRenderContext()))
                textLineMetrics = TextLineMetrics.of(font, g.getFontRenderContext());
            final int lineH = fm.getAscent() + fm.getDescent() + config.getLineSpacing();
            lastLineHeight = Math.max(1, lineH);
            final int messageGap = Math.max(0, config.getMessageSpacing());
            lastMessageGap = messageGap;

            // Background tabs and the peek overlay are not told about a resize, so a line
            // cache is only valid for the width and font it was wrapped with
            if (innerW != wrapWidth || !font.equals(wrapFont)) {
                wrapWidth = innerW;
                wrapFont = font;
                dirty();
            }

            // Messages already in the chat follow the settings too, such as when choosing a design
            if (updateLineColors())
                lines.forEach(this::recolor);

            float newestLineAlpha = 0f;

            // Visibility filters hoisted out of the per-line loop; each is a config lookup
            final boolean showPm = config.isShowPrivateMessages();
            final boolean showNpc = config.isShowNpcMessages();
            final boolean useFilters = applyChannelFilters && channelFilterState != null;
            final int filterFlags = useFilters ? channelFilterState.getCurrentFlags() : 0;

            // Flatten wrapped lines (oldest to newest)
            final List<VisualLine> all = flattenedRows;
            all.clear();
            boolean anyExpired = false;
            int messageGaps = 0;
            for (RichLine rl : lines) {
                if (rl.isExpired(now)) {
                    anyExpired = true;
                    continue;
                }

                if (!isLineVisible(rl, showPm, showNpc, useFilters, filterFlags)) {
                    continue;
                }

                if (rl.getLineCache() == null) {
                    rl.setLineCache(wrapRichLine(rl, fm, innerW));
                }
                final List<VisualLine> cache = rl.getLineCache();
                if (cache != null && !cache.isEmpty()) {
                    final int rowBase = all.size();
                    if (perLineFade) {
                        final float lineAlpha = lineFadeAlpha(rl, now, fadeDelayMs, fadeDurMs);
                        if (lineAlpha > newestLineAlpha)
                            newestLineAlpha = lineAlpha;
                        ensureRowAlphaCapacity(rowBase + cache.size());
                        for (int i = 0; i < cache.size(); i++)
                            rowAlphas[rowBase + i] = lineAlpha;
                    }
                    // Message spacing goes above each message, never between the rows of one
                    final boolean gapAbove = rowBase > 0 && !rl.isContinuesMessage();
                    ensureRowStartCapacity(rowBase + cache.size());
                    for (int i = 0; i < cache.size(); i++) {
                        rowStartsMessage[rowBase + i] = i == 0 && gapAbove;
                        all.add(cache.get(i));
                    }
                    if (gapAbove)
                        messageGaps++;
                }
            }

            // Every visible line fully faded; nothing to render (finally restores composite)
            if (perLineFade && newestLineAlpha <= 0.01f)
                return null;

            if (chromeEnabled) {
                // Backdrop and border; in per-line mode they follow the newest visible line's
                // fade so the box disappears along with the last visible line
                if (perLineFade)
                    g.setComposite(AlphaComposite.SrcOver.derive(Math.max(0f, Math.min(1f, containerAlpha * newestLineAlpha))));

                g.setColor(config.getBackdropColor());
                g.fillRoundRect(lastViewport.x, lastViewport.y, lastViewport.width, lastViewport.height, 8, 8);

                g.setColor(config.getBorderColor());
                g.drawRoundRect(lastViewport.x, lastViewport.y, lastViewport.width, lastViewport.height, 8, 8);

                if (perLineFade)
                    g.setComposite(containerComposite);
            }
            if (anyExpired)
                lines.removeIf(rl -> rl.isExpired(now));

            // Measure content height and auto-stick to bottom when needed
            contentHeightPx = all.size() * lineH + messageGaps * messageGap + 5;

            final int bottomPx = Math.max(0, contentHeightPx - msgViewport.height);
            if (bottomPx == 0)
                userScrolled = false; // it all fits now, so later messages stick to the bottom again
            // Stays at the bottom when a resize or the settings change the height
            scrollOffsetPx = userScrolled ? MathUtil.clamp(scrollOffsetPx, 0, bottomPx) : bottomPx;

            // Anchor short content to the bottom of the viewport when configured
            final int bottomAlignPx = config.isBottomAligned()
                ? Math.max(0, msgViewport.height - contentHeightPx) : 0;

            // Hoist override colors out of the per-segment loop; the config proxy is
            // otherwise hit once per segment per frame
            final Color timestampOverride = config.getTimestampColor();
            final Color prefixOverride = config.getTypePrefixColor();
            final Color nameOverride = config.getNameColor();
            // Text style is constant for the frame too; reading it per segment was the
            // single largest source of config lookups on the render path
            final Color shadowColor = config.getShadowColor();
            final int textShadow = config.getTextShadow();
            final int textOutline = config.getTextOutline();

            // Clip to message viewport (outlines reach past the text) and draw from top honoring scroll
            Shape oldClip = g.getClip();
            g.setClip(new Rectangle(msgViewport.x - textOutline, msgViewport.y, msgViewport.width + textOutline * 2, msgViewport.height));

            int y = msgViewport.y + bottomAlignPx - scrollOffsetPx + fm.getAscent();
            boolean relayout = false;
            for (int rowIdx = 0; rowIdx < all.size(); rowIdx++) {
                final VisualLine vl = all.get(rowIdx);
                if (rowStartsMessage[rowIdx])
                    y += messageGap;
                final float rowAlpha = perLineFade ? rowAlphas[rowIdx] : 1f;
                if (y - fm.getAscent() > msgViewport.y + msgViewport.height)
                    break; // below viewport
                // Fully faded rows keep their slot (no reflow) but are not drawn
                if (y + fm.getDescent() >= msgViewport.y && rowAlpha > 0.01f) {
                    // Rows at full alpha draw under the container composite as-is
                    final boolean rowComposite = perLineFade && rowAlpha < 1f;
                    if (rowComposite)
                        g.setComposite(AlphaComposite.SrcOver.derive(Math.max(0f, Math.min(1f, containerAlpha * rowAlpha))));

                    int dx = left;
                    for (TextSegment seg : vl.getSegs()) {
                        if (seg instanceof ImageSegment) {
                            ImageSegment imageSeg = (ImageSegment) seg;
                            // The slot can change after layout (an emoji that finished loading,
                            // icons that arrived after login): draw what it holds now, and lay
                            // the lines out again when that changes the width
                            Image icon = imageService.getModIcon(imageSeg.getId());
                            int iw = ImageSegment.widthOf(imageSeg.getImageCache());
                            if (icon != imageSeg.getImageCache()) {
                                if (ImageSegment.widthOf(icon) != iw) {
                                    // Not drawn into room sized for the old icon; the relayout
                                    // places it next frame
                                    relayout = true;
                                    icon = null;
                                } else {
                                    imageSeg.setImageCache(icon);
                                }
                            }

                            if (icon != null) {
                                int ih = icon.getHeight(null);
                                int iconY = y - fm.getAscent() + ((fm.getAscent() + fm.getDescent()) - ih) / 2;
                                g.drawImage(icon, dx, iconY, null);
                            }
                            dx += iw;
                            if (dx > right) break;
                            continue;
                        }

                        String segText = seg.getText();
                        if (dx == left && (segText == null || segText.isBlank()))
                            continue;

                        // Determine color: use config override if not transparent, else segment color
                        Color segColor = seg.getColor();
                        if (seg instanceof TimestampSegment) {
                            if (timestampOverride.getAlpha() > 0) {
                                segColor = timestampOverride;
                            }
                        } else if (seg instanceof PrefixSegment) {
                            if (prefixOverride.getAlpha() > 0) {
                                segColor = prefixOverride;
                            }
                        } else if (seg instanceof SenderSegment) {
                            if (nameOverride.getAlpha() > 0) {
                                segColor = nameOverride;
                            }
                        }

                        // Draw text with shadow or outline. A <shad> tag tints the shadow and,
                        // as in the game, draws one even when shadows are turned off.
                        TextDecoration deco = seg.getDecoration();
                        Color segShadow = shadowColor;
                        int shadowOffset = textShadow;
                        if (deco.getShadow() != null) {
                            segShadow = deco.getShadow();
                            if (textOutline == 0)
                                shadowOffset = Math.max(1, shadowOffset);
                        }
                        TextDrawUtil.drawTextWithShadow(g, segText, dx, y,
                            segColor, segShadow, shadowOffset, textOutline);

                        int segW = fm.stringWidth(segText);
                        if (deco.hasLines())
                            drawTextLines(g, deco, dx, y, segW, textLineMetrics);

                        dx += segW;
                        if (dx > right)
                            break;
                    }

                    if (rowComposite)
                        g.setComposite(containerComposite);
                }
                y += lineH;
            }

            g.setClip(oldClip);
            if (relayout)
                dirty();

            drawScrollbar(g, msgViewport, sbW);
        } finally {
            g.setComposite(oldComp);
        }
        return null;
    }

    /** Draws the underline and strikethrough of a run of text, placed for the current font. */
    private static void drawTextLines(Graphics2D g, TextDecoration deco, int x, int baseline, int width, TextLineMetrics m) {
        if (width <= 0) return;

        if (deco.getStrikethrough() != null) {
            g.setColor(deco.getStrikethrough());
            g.fillRect(x, baseline + m.getStrikethroughTop(), width, m.getThickness());
        }
        if (deco.getUnderline() != null) {
            g.setColor(deco.getUnderline());
            g.fillRect(x, baseline + m.getUnderlineTop(), width, m.getThickness());
        }
    }

    private void drawScrollbar(Graphics2D g, Rectangle view, int sbW) {
        // Track
        final int trackX = view.x + view.width + 7; // a bit inside the right border
        final int height = view.height - 1;

        if (!config.isDrawScrollbar() || contentHeightPx <= view.height) {
            // No scrollbar, clear thumb hitbox so dragging is disabled
            thumb.setBounds(0, 0, 0, 0);
            trackTop = 0; trackHeight = 1; maxScroll = 0;
            if (mouse != null)
                mouse.updateScrollbar(0, 0, 0, 0, trackTop, trackHeight, maxScroll);
            return;
        }

        g.setColor(config.getScrollbarTrackColor());
        g.fillRoundRect(trackX, view.y, sbW, height, sbW, sbW);

        // Thumb
        int thumbH = Math.min(height, Math.max(MIN_THUMB_H, (int) (height * (view.height / (double) contentHeightPx))));
        int maxThumbTravel = height - thumbH;
        int maxScrollLocal = contentHeightPx - view.height;
        int thumbY = view.y + (int) Math.round(maxThumbTravel * (scrollOffsetPx / (double) maxScrollLocal));

        g.setColor(config.getScrollbarThumbColor());
        g.fillRoundRect(trackX, thumbY, sbW, thumbH, sbW, sbW);

        // Update drag geometry for mouse handler
        thumb.setBounds(trackX, thumbY, sbW, thumbH);
        trackTop = view.y;
        trackHeight = height;
        maxScroll = maxScrollLocal;

        mouse.updateScrollbar(thumb.x, thumb.y, thumb.width, thumb.height, trackTop, trackHeight, maxScroll);
    }

    private Font getLineFont() {
        if (lineFontStyle == null || lineFontStyle != config.getLineFontStyle()) {
            lineFontStyle = config.getLineFontStyle();
            lineFont = null;
        }
        if (lineFont == null) {
            lineFont = fontService.getFont(lineFontStyle != null ? lineFontStyle : FontStyle.RUNE);
        }
        if (lineFont == null) {
            log.error("Font {} not found, using default Runescape font", lineFontStyle);
            lineFont = FontManager.getRunescapeFont();
        }
        return lineFont;
    }

    protected Rectangle calculateViewPort(Rectangle r) {
        if (GeometryUtil.isInvalidChatBounds(r)) {
            if (lastRawBounds == null) {
                if (GeometryUtil.isInvalidChatBounds(ToggleChatFeature.LAST_CHAT_BOUNDS))
                    return null;
                r = ToggleChatFeature.LAST_CHAT_BOUNDS;
            } else {
                r = lastRawBounds;
            }
        }

        lastRawBounds = r;
        lastViewport = r;

        Margin margin = config.getMargin();
        Point offset = config.getOffset();

        return new Rectangle(
            r.x + margin.getLeft() + offset.getX(),
            r.y + margin.getTop() + offset.getY(),
            r.width - margin.getWidth(),
            r.height - margin.getHeight());
    }

    public void clearMessages() {
        clear();
        clearChatWidget();
    }

    /**
     * Returns a copy of the lines for reading.
     * This allows external code to iterate over messages without modifying the internal state.
     */
    public Deque<RichLine> getLines() {
        return new ArrayDeque<>(lines);
    }

    public void clearChatWidget() {
        lastViewport = null;
        lastRawBounds = null;
    }

    public boolean canShow() {
        return canShowDecider.apply(this);
    }

    /** Remembers the current chat colors, and whether any is new. */
    private boolean updateLineColors() {
        return updateLineColor(0, config.getPublicColor())
            | updateLineColor(1, config.getFriendColor())
            | updateLineColor(2, config.getClanColor())
            | updateLineColor(3, config.getClanGuestColor())
            | updateLineColor(4, config.getPrivateColor())
            | updateLineColor(5, config.getTradeColor())
            | updateLineColor(6, config.getWelcomeColor())
            | updateLineColor(7, config.getSystemColor());
    }

    private boolean updateLineColor(int index, Color color) {
        if (Objects.equals(color, lineColors[index]))
            return false;

        lineColors[index] = color;
        return true;
    }

    private void recolor(RichLine rl) {
        final Color from = rl.getBaseColor();
        final Color to = getColor(rl.getType());
        if (from == null || from.equals(to))
            return;

        rl.getSegs().replaceAll(seg -> seg.recolored(from, to));
        rl.setBaseColor(to);
        rl.resetCache();
    }

    /** The chat color of a channel. */
    public @Nullable Color getColor(ChatMode mode) {
        Color c = null;
        switch (mode) {
            case PUBLIC:
                c = config.getPublicColor();
                break;
            case FRIENDS_CHAT:
                c = config.getFriendColor();
                break;
            case CLAN_MAIN:
            case CLAN_GIM:
                c = config.getClanColor();
                break;
            case CLAN_GUEST:
                c = config.getClanGuestColor();
                break;
            case PRIVATE:
                c = config.getPrivateColor();
                break;
        }
        return c;
    }

    private Color getColor(ChatMessageType type) {
        Color c;
        switch (type) {
            case PUBLICCHAT:
            case MODCHAT:
                c = config.getPublicColor();
                break;
            case FRIENDSCHATNOTIFICATION:
            case FRIENDSCHAT:
                c = config.getFriendColor();
                break;
            case CLAN_CHAT:
            case CLAN_GIM_CHAT:
                c = config.getClanColor();
                break;
            case CLAN_GUEST_CHAT:
                c = config.getClanGuestColor();
                break;
            case PRIVATECHATOUT:
            case PRIVATECHAT:
            case MODPRIVATECHAT:
            case FRIENDNOTIFICATION:
                c = config.getPrivateColor();
                break;
            case TRADEREQ:
            case TRADE_SENT:
                c = config.getTradeColor();
                break;
            case WELCOME:
                c = config.getWelcomeColor();
                break;
            default:
                c = config.getSystemColor();
        }
        return c == null ? Color.WHITE : c;
    }

    public void pushLine(MessageLine line) {
        ChatMessageType type = line.getType();
        String senderName = line.getSenderName();
        String receiverName = line.getReceiverName();
        String targetName = type == ChatMessageType.PRIVATECHATOUT || type == ChatMessageType.FRIENDNOTIFICATION
            ? receiverName
            : senderName;

        pushLine(line.getText(),
            type,
            line.getTimestamp(),
            senderName,
            receiverName,
            targetName,
            line.getPrefix(),
            line.getDuplicateKey(),
            line.isCollapsed(),
            line);
    }

    public void pushLine(
        String s,
        ChatMessageType type,
        long timestamp,
        String sender,
        String receiver,
        String targetName,
        String prefix
    ) {
        pushLine(s, type, timestamp, sender, receiver, targetName, prefix, null, false);
    }

    public void pushLine(
        String s,
        ChatMessageType type,
        long timestamp,
        String sender,
        String receiver,
        String targetName,
        String prefix,
        String duplicateKey,
        boolean collapsed
    ) {
        pushLine(s, type, timestamp, sender, receiver, targetName, prefix, duplicateKey, collapsed, null);
    }

    public void pushLine(
        String s,
        ChatMessageType type,
        long timestamp,
        String sender,
        String receiver,
        String targetName,
        String prefix,
        String duplicateKey,
        boolean collapsed,
        @Nullable MessageLine source
    ) {
        type = type == null ? ChatMessageType.GAMEMESSAGE : type;

        // Always use default color as base (for sender name, etc.)
        Color baseColor = getColor(type);

        // Check ForceRecolor for message body color
        String messageToRender = s == null ? "" : s;
        if (forceRecolorService != null) {
            Color forceColor = forceRecolorService.getRecolorForMessage(s, type, isTransparentBackdrop());
            if (forceColor != null) {
                log.debug("Applying force recolor to {} message (peekOverlay={})", type, isPeekOverlay);
                // Apply ForceRecolor only to message body, sender gets base color
                messageToRender = applyForceRecolorToBody(s, sender, forceColor);
            }
        }

        RichLine rl = parseRich(messageToRender, baseColor, type, timestamp, prefix, sender);
        rl.setType(type);
        rl.setSender(sender);
        rl.setReceiver(receiver);
        rl.setTargetName(targetName);
        rl.setDuplicateKey(duplicateKey);
        rl.setCollapsed(collapsed);

        if (source != null && source.getMessageNode() != null) {
            rl.setMessageNode(source.getMessageNode());
            rl.setMessageNodeId(source.getMessageNodeId());
            rl.setNodeValueSnapshot(source.getNodeValueSnapshot());
            rl.setSenderPrefix(source.getSenderPrefix());
            rl.setLiveUpdating(source.isLiveUpdating());
            // A message split over several rows is not checked for edits: a rebuild only
            // replaces this, its last row, so the rows above would keep the old text
            rl.setTracked(!rl.isContinuesMessage());
        }

        // If this is a collapsed message (has count suffix), remove previous messages with same key
        if (collapsed && duplicateKey != null) {
            Iterator<RichLine> it = lines.iterator();
            while (it.hasNext()) {
                RichLine existing = it.next();
                if (duplicateKey.equals(existing.getDuplicateKey())) {
                    it.remove();
                    onLineRemoved(existing);
                }
            }
        }

        pushRich(rl);
    }

    /**
     * Re-read the MessageNodes behind recently captured lines and rebuild any whose text was
     * edited after capture (e.g. Chat Commands rewriting a !kc result). Each line keeps a
     * reference to the node it was captured from, so a check is a few field reads and the
     * whole deque is walked; lines stop being checked once their edit window expires, while
     * live-updating lines (system update timer) never expire.
     */
    public void refreshTrackedLines() {
        if (trackedLineCount <= 0)
            return;

        final long now = System.currentTimeMillis();
        for (RichLine rl : lines) {
            if (!rl.isTracked())
                continue;

            // Plugin edits (Chat Commands lookups) land within seconds of the message; once
            // the window expires the line stops being swept so idle ticks cost nothing. The
            // expiring sweep below is still a full check, so edits that happened while this
            // container was hidden are applied on the first sweep after it becomes visible.
            // Live-updating lines (system update timer) never expire.
            final boolean expired = !rl.isLiveUpdating() && now - rl.getTimestamp() > EDIT_REFRESH_WINDOW_MS;

            MessageNode node = rl.getMessageNode();
            if (node == null || node.getId() != rl.getMessageNodeId()) {
                // The node object no longer carries the captured message (reused by the
                // client); there is nothing left to track
                untrackLine(rl);
                continue;
            }

            String rlFormat = node.getRuneLiteFormatMessage();
            String effective = rlFormat != null ? rlFormat : node.getValue();
            if (effective != null && !effective.equals(rl.getNodeValueSnapshot()))
                rebuildTrackedLine(rl, node, effective);

            if (expired)
                untrackLine(rl);
        }
    }

    private void onLineAdded(RichLine rl) {
        if (rl.isTracked())
            trackedLineCount++;
    }

    private void onLineRemoved(RichLine rl) {
        if (rl.isTracked())
            trackedLineCount--;
    }

    /** Stops edit checks for the line; the node reference stays for menu lookups. */
    private void untrackLine(RichLine rl) {
        if (!rl.isTracked())
            return;
        onLineRemoved(rl);
        rl.setTracked(false);
    }

    /** The local player's name, for the markup that names the player, or null before login. */
    private @Nullable String localPlayerName() {
        Player player = client.getLocalPlayer();
        return player != null ? player.getName() : null;
    }

    private void rebuildTrackedLine(RichLine rl, MessageNode node, String effectiveText) {
        ChatMessageType type = rl.getType() == null ? ChatMessageType.GAMEMESSAGE : rl.getType();

        // Re-apply the same filter transform the capture path ran on the original event
        String body = effectiveText;
        if (messageFilterService != null) {
            ChatMessage synthetic = new ChatMessage(node, type, node.getName(), effectiveText,
                node.getSender(), node.getTimestamp());
            body = messageFilterService.filterMessage(synthetic, effectiveText);
            if (body == null) {
                // Filter blocks the edited text; keep the old rendered line but advance the
                // snapshot so the same edit isn't re-filtered on every sweep
                rl.setNodeValueSnapshot(effectiveText);
                return;
            }
        }

        Color baseColor = getColor(type);
        Color highlight = forceRecolorService != null
            ? forceRecolorService.getGameMessageHighlight(isTransparentBackdrop())
            : null;
        if (highlight == null)
            highlight = RUNELITE_HIGHLIGHT_COLOR;

        // Same composition as capture (ChatUtil.createMessageLine): the game's split, markup and
        // macros, plus the RuneLite-format color tags edits such as Chat Commands' carry
        String translated = ChatUtil.translateRuneLiteColorTags(body, highlight);
        String rendered = ChatUtil.composeLineText(rl.getSenderPrefix(), translated, type, client,
            localPlayerName());

        // The node text never contains the collapse count; carry the " (n)" suffix captured
        // at collapse time over to the edited line (unless the filter re-appended it). It goes
        // on after the split, so it can't land in a hidden part such as a broadcast link code
        if (rl.isCollapsed()) {
            String suffix = findCollapseSuffix(rl);
            if (suffix != null && !rendered.endsWith(suffix))
                rendered = rendered + suffix;
        }

        String messageToRender = rendered;
        if (forceRecolorService != null) {
            Color forceColor = forceRecolorService.getRecolorForMessage(rendered, type, isTransparentBackdrop());
            if (forceColor != null) {
                messageToRender = applyForceRecolorToBody(rendered, rl.getSender(), forceColor);
            }
        }

        messageToRender = BR_TAG_PATTERN.matcher(messageToRender).replaceAll(" ");

        // Keep the original resolved prefix text; parseRich would otherwise re-derive it
        String prefix = null;
        for (TextSegment seg : rl.getSegs()) {
            if (seg instanceof PrefixSegment) {
                prefix = seg.getText();
                break;
            }
        }

        RichLine parsed = parseRich(messageToRender, baseColor, type, rl.getTimestamp(), prefix, rl.getSender());
        rl.getSegs().clear();
        rl.getSegs().addAll(parsed.getSegs());
        rl.setBaseColor(baseColor);
        rl.setNodeValueSnapshot(effectiveText);
        rl.resetCache();
    }

    /** Reads the trailing " (n)" collapse suffix from the currently rendered segments. */
    private @Nullable String findCollapseSuffix(RichLine rl) {
        List<TextSegment> segs = rl.getSegs();
        for (int i = segs.size() - 1; i >= 0; i--) {
            TextSegment seg = segs.get(i);
            if (seg instanceof ImageSegment)
                continue;
            String text = seg.getText();
            if (text == null || text.isEmpty())
                continue;
            return ChatUtil.extractCollapseSuffix(text);
        }
        return null;
    }

    /**
     * Applies ForceRecolor color to the message body. The sender name keeps the line's color.
     * The message format is typically: "SenderName: message body" or just "message body"
     */
    private String applyForceRecolorToBody(String message, String sender, Color forceColor) {
        if (message == null || message.isEmpty() || forceColor == null) {
            return message;
        }

        String forceHex = String.format("%06X", forceColor.getRGB() & 0xFFFFFF);
        String forceTag = "<col=" + forceHex + ">";
        String endTag = "</col>";

        // If no sender, color the entire message with ForceRecolor
        if (sender == null || sender.isEmpty()) {
            return forceTag + stripBodyColorTags(message) + endTag;
        }

        // Find the ": " separator after the sender name
        // The sender might have formatting like "<img=1>PlayerName"
        int separatorIdx = message.indexOf(": ");
        if (separatorIdx > 0) {
            String senderPart = message.substring(0, separatorIdx + 2); // Include ": "
            String bodyPart = message.substring(separatorIdx + 2);

            return senderPart + forceTag + stripBodyColorTags(bodyPart) + endTag;
        }

        // Sender present but no ": " separator (e.g. DIALOG messages where the sender's
        // color tag wraps the entire line): leave the message untouched - stripping
        // color tags here would destroy the sender's own color wrap.
        return message;
    }

    /**
     * Removes embedded color tags from the message body so the ForceRecolor wrapper actually
     * wins - game messages frequently carry their own <col> tags, and during parseRich an
     * embedded tag overrides the outer wrapper for the rest of the line. Non-color tags
     * (<img=N>, <lt>, <gt>, <br>, ...) are preserved.
     */
    private String stripBodyColorTags(String body) {
        String stripped = ChatUtil.removeColorTags(body);
        if (log.isDebugEnabled() && stripped.length() != body.length()) {
            long removedTags = body.chars().filter(c -> c == '<').count()
                - stripped.chars().filter(c -> c == '<').count();
            log.debug("ForceRecolor: stripped {} embedded color tag(s) from message body", removedTags);
        }
        return stripped;
    }

    private RichLine parseRich(String s, Color base, ChatMessageType type, long timestamp, String prefix, String sender) {
        final long expiresAt = expiryOf(type, timestamp);
        RichLine out = newRow(type, timestamp, expiresAt, base);
        if (s == null) return out;

        // The time, type and name get their own colors when they are drawn, so those can change
        out.getSegs().add(new TimestampSegment("[" + FormatUtil.toHmTime(timestamp) + "] ", base));
        out.getSegs().add(new PrefixSegment(StringUtil.isNullOrEmpty(prefix) ? ChatUtil.getPrefix(type) : prefix, base));

        // Each <br> or <n> starts a row of its own
        List<List<TextSegment>> parsed = RichTextParser.parse(s, base);
        markSender(parsed.get(0), sender);
        for (int n = 0; n < parsed.size(); n++) {
            if (n > 0) {
                pushRich(out);
                out = newRow(type, timestamp, expiresAt, base);
                out.setContinuesMessage(true);
            }
            out.getSegs().addAll(parsed.get(n));
        }

        return out;
    }

    /**
     * Marks the sender's name at the start of a parsed row as {@link SenderSegment} runs, so
     * the name color setting can recolor it at render time. Only a row whose visible text
     * starts with "sender: " is marked; icons in front of the name (rank, account type) take
     * no text and are skipped.
     */
    static void markSender(List<TextSegment> row, @Nullable String sender) {
        if (StringUtil.isNullOrEmpty(sender))
            return;
        String name = Text.removeTags(sender);
        if (name.isEmpty() || !visibleText(row, name.length() + 2).startsWith(name + ": "))
            return;

        int remaining = name.length();
        for (int i = 0; i < row.size() && remaining > 0; i++) {
            TextSegment seg = row.get(i);
            if (seg instanceof ImageSegment || seg.getText().isEmpty())
                continue;
            String text = seg.getText();
            int take = Math.min(remaining, text.length());
            row.set(i, new SenderSegment(text.substring(0, take), seg.getColor(), seg.getDecoration()));
            if (take < text.length())
                row.add(i + 1, seg.withText(text.substring(take)));
            remaining -= take;
        }
    }

    /** The first {@code max} or more visible characters of a parsed row (icons take none). */
    private static String visibleText(List<TextSegment> row, int max) {
        StringBuilder sb = new StringBuilder(max);
        for (TextSegment seg : row) {
            if (sb.length() >= max)
                break;
            if (!(seg instanceof ImageSegment))
                sb.append(seg.getText());
        }
        return sb.toString();
    }

    /** A row of a message; every row of it shares the type, time and expiry, so it filters and expires as one. */
    private static RichLine newRow(ChatMessageType type, long timestamp, long expiresAt, Color base) {
        RichLine row = new RichLine();
        row.setType(type);
        row.setBaseColor(base);
        row.setTimestamp(timestamp);
        row.setExpiresAt(expiresAt);
        return row;
    }

    /** The game blanks a {@link ChatMessageType#TENSECTIMEOUT} line 10 seconds after it arrives. */
    static long expiryOf(ChatMessageType type, long timestamp) {
        return type == ChatMessageType.TENSECTIMEOUT ? timestamp + TIMED_LINE_MILLIS : 0L;
    }

    private List<VisualLine> wrapRichLine(RichLine rl, FontMetrics fm, int maxWidth)
    {
        LineWrap wrap = new LineWrap();

        for (TextSegment s : rl.getSegs()) {
            if (s instanceof TimestampSegment) {
                if (!config.isShowTimestamp())
                    continue; // skip timestamp segments if disabled
            }

            if (s instanceof PrefixSegment) {
                if (!config.isPrefixChatType() && s.getText().startsWith("["))
                    continue; // skip prefix segments if disabled
            }

            // Icons are unbreakable tokens. A missing one takes no room, as in the game, but
            // stays in the line so the renderer notices when its slot fills in.
            if (s instanceof ImageSegment) {
                ImageSegment img = (ImageSegment) s;
                Image icon = imageService.getModIcon(img.getId());
                img.setImageCache(icon);

                int iw = ImageSegment.widthOf(icon);
                if (wrap.width + iw > maxWidth && !wrap.isEmpty())
                    wrap.newLine();
                wrap.add(img, iw); // keep as ImageSegment for renderer
                continue;
            }

            // Timestamp and Prefix segments: unbreakable tokens that preserve their type
            if (s instanceof TimestampSegment || s instanceof PrefixSegment) {
                String txt = s.getText();
                if (txt == null || txt.isEmpty())
                    continue;

                int sw = fm.stringWidth(txt);
                if (wrap.width + sw > maxWidth && !wrap.isEmpty())
                    wrap.newLine();
                wrap.add(s, sw); // preserve original segment type for renderer
                continue;
            }

            // Plain text wraps at spaces, and at soft hyphens inside words. A no-break space
            // is part of its word, as in the game.
            final String txt = s.getTextCache() != null ? s.getTextCache() : s.getText();
            if (txt == null || txt.isEmpty())
                continue;

            int i = 0;
            while (i < txt.length()) {
                int nextSpace = txt.indexOf(' ', i);
                int endWord = (nextSpace == -1 ? txt.length() : nextSpace);

                String word = txt.substring(i, endWord);
                // Keep the sender name and its colon together: when the ": msg" run would wrap
                // right after the name, the name moves down with it
                if (i == 0 && word.equals(":") && !(s instanceof SenderSegment)
                        && wrap.width + fm.stringWidth(word) > maxWidth)
                    wrap.newLineKeepingSender(fm);
                wrapWord(wrap, s, word, fm, maxWidth);

                if (nextSpace != -1) {
                    int spW = fm.stringWidth(" ");
                    if (wrap.width + spW > maxWidth)
                        wrap.newLine();
                    wrap.add(s.withText(" "), spW);
                }

                i = (nextSpace == -1) ? txt.length() : nextSpace + 1;
            }
        }

        List<VisualLine> out = wrap.finish();
        for (VisualLine line : out)
            coalesceRuns(line);
        return out;
    }

    /**
     * Places one word, which may hold soft hyphens: on the current line when it fits, else
     * split at the last soft hyphen that leaves room for its "-", else on a new line, and
     * split by characters only when it can't fit a line on its own.
     */
    private void wrapWord(LineWrap wrap, TextSegment s, String word, FontMetrics fm, int maxWidth) {
        boolean hasSoftHyphen = word.indexOf(RichTextParser.SOFT_HYPHEN) >= 0;
        while (true) {
            String visible = withoutSoftHyphens(word);
            int visibleW = fm.stringWidth(visible);
            if (wrap.width + visibleW <= maxWidth) {
                if (!visible.isEmpty())
                    wrap.add(s.withText(visible), visibleW);
                return;
            }

            int hyphen = hasSoftHyphen ? lastFittingSoftHyphen(fm, word, maxWidth - wrap.width) : -1;
            if (hyphen >= 0) {
                String head = withoutSoftHyphens(word.substring(0, hyphen)) + "-";
                wrap.add(s.withText(head), fm.stringWidth(head));
                wrap.newLine();
                word = word.substring(hyphen + 1);
                continue;
            }

            if (!wrap.isEmpty() && (visibleW <= maxWidth || hasSoftHyphen)) {
                wrap.newLine();
                continue;
            }

            splitByCharacters(wrap, s, visible, fm, maxWidth);
            return;
        }
    }

    /** Fills lines with as many characters of a word as fit, for words wider than a line. */
    private void splitByCharacters(LineWrap wrap, TextSegment s, String word, FontMetrics fm, int maxWidth) {
        int start = 0;
        while (start < word.length()) {
            int fit = fitCharsForWidth(fm, word, start, maxWidth - wrap.width);
            if (fit == 0) {
                if (!wrap.isEmpty()) {
                    wrap.newLine();
                    continue;
                }
                fit = Math.max(1, fitCharsForWidth(fm, word, start, maxWidth));
            }
            String part = word.substring(start, start + fit);
            wrap.add(s.withText(part), fm.stringWidth(part));
            start += fit;

            if (start < word.length())
                wrap.newLine();
        }
    }

    /** Index of the last soft hyphen whose text before it, plus "-", fits in {@code room}, or -1. */
    private static int lastFittingSoftHyphen(FontMetrics fm, String word, int room) {
        for (int i = word.lastIndexOf(RichTextParser.SOFT_HYPHEN); i > 0; i = word.lastIndexOf(RichTextParser.SOFT_HYPHEN, i - 1)) {
            String head = withoutSoftHyphens(word.substring(0, i));
            if (!head.isEmpty() && fm.stringWidth(head + "-") <= room)
                return i;
        }
        return -1;
    }

    private static String withoutSoftHyphens(String text) {
        return text.indexOf(RichTextParser.SOFT_HYPHEN) < 0
            ? text
            : text.replace(String.valueOf(RichTextParser.SOFT_HYPHEN), "");
    }

    /** The visual lines a message wraps into, filled left to right. */
    static final class LineWrap
    {
        private final List<VisualLine> lines = new ArrayList<>();
        private VisualLine cur = new VisualLine();
        private int width = 0;

        boolean isEmpty() {
            return cur.getSegs().isEmpty();
        }

        void add(TextSegment seg, int segWidth) {
            cur.getSegs().add(seg);
            width += segWidth;
        }

        void newLine() {
            lines.add(cur);
            cur = new VisualLine();
            width = 0;
        }

        /**
         * Starts a new line that takes the trailing sender-name run along, so a ":" that
         * would wrap right after the name stays glued to it. Only {@link SenderSegment}
         * runs move, up to a space (names can contain spaces; they break there as usual).
         */
        void newLineKeepingSender(FontMetrics fm) {
            List<TextSegment> segs = cur.getSegs();
            int idx = segs.size();
            while (idx > 0) {
                TextSegment seg = segs.get(idx - 1);
                String t = seg.getText();
                if (!(seg instanceof SenderSegment) || t.isEmpty() || t.charAt(t.length() - 1) == ' ')
                    break;
                idx--;
            }
            List<TextSegment> moved = new ArrayList<>(segs.subList(idx, segs.size()));
            segs.subList(idx, segs.size()).clear();
            if (!segs.isEmpty())
                lines.add(cur);
            cur = new VisualLine();
            width = 0;
            for (TextSegment seg : moved)
                add(seg, fm.stringWidth(seg.getText()));
        }

        List<VisualLine> finish() {
            if (!isEmpty())
                lines.add(cur);
            return lines;
        }
    }

    /**
     * Merges neighbouring runs that draw identically, so a row costs one draw per colour
     * rather than one per word and space; text shadow and outline multiply every draw.
     * Blank runs at the start of a row go first: the renderer skips them, which it can
     * no longer do once they are merged into the word after them.
     */
    static void coalesceRuns(VisualLine line) {
        List<TextSegment> segs = line.getSegs();
        int start = 0;
        while (start < segs.size() && isPlainRun(segs.get(start)) && segs.get(start).getText().isBlank())
            start++;

        List<TextSegment> merged = new ArrayList<>(segs.size() - start);
        StringBuilder run = null; // text of the last merged entry while it is being extended
        for (int i = start; i < segs.size(); i++) {
            TextSegment seg = segs.get(i);
            int last = merged.size() - 1;
            if (last >= 0 && canMergeRuns(merged.get(last), seg)) {
                if (run == null)
                    run = new StringBuilder(merged.get(last).getText());
                run.append(seg.getText());
            } else {
                finishRun(merged, run);
                run = null;
                merged.add(seg);
            }
        }
        finishRun(merged, run);

        segs.clear();
        segs.addAll(merged);
    }

    private static void finishRun(List<TextSegment> merged, @Nullable StringBuilder run) {
        if (run != null) {
            int last = merged.size() - 1;
            merged.set(last, merged.get(last).withText(run.toString()));
        }
    }

    private static boolean isPlainRun(TextSegment seg) {
        return seg.getClass() == TextSegment.class || seg.getClass() == SenderSegment.class;
    }

    private static boolean canMergeRuns(TextSegment a, TextSegment b) {
        return a.getClass() == b.getClass() && isPlainRun(a)
            && Objects.equals(a.getColor(), b.getColor()) && a.getDecoration().equals(b.getDecoration());
    }

    private int fitCharsForWidth(FontMetrics fm, String s, int start, int remainingWidth) {
        if (remainingWidth <= 0)
            return 0;
        int lo = start, hi = s.length(), ans = start;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            String sub = s.substring(start, mid);
            int w = fm.stringWidth(sub);
            if (w <= remainingWidth) {
                ans = mid; lo = mid + 1;
            }
            else hi = mid - 1;
        }
        return Math.max(0, ans - start);
    }

    public void dirty() {
        for (RichLine line : lines) {
            line.resetCache();
        }
    }

    public void pushLines(List<String> lines) {
        pushLines(lines, ChatMessageType.GAMEMESSAGE);
    }

    public void pushLines(List<String> lines, ChatMessageType type) {
        for (String line : lines) {
            pushLine(line, type, System.currentTimeMillis(), null, null, null, null);
        }
    }

    /**
     * Copy a RichLine to this container by duplicating its segments.
     * This avoids sharing lineCache between containers with different widths.
     */
    public void copyLine(RichLine source) {
        if (source == null || source.getSegs().isEmpty()) return;

        RichLine copy = new RichLine();
        copy.setType(source.getType());
        copy.setBaseColor(source.getBaseColor());
        copy.setTimestamp(source.getTimestamp());
        copy.setSender(source.getSender());
        copy.setReceiver(source.getReceiver());
        copy.setTargetName(source.getTargetName());
        copy.setMessageNode(source.getMessageNode());
        copy.setMessageNodeId(source.getMessageNodeId());
        copy.setNodeValueSnapshot(source.getNodeValueSnapshot());
        copy.setSenderPrefix(source.getSenderPrefix());
        copy.setLiveUpdating(source.isLiveUpdating());
        copy.setTracked(source.isTracked());
        // A rebuild of a collapsed copy must keep its " (n)" suffix, and later collapses
        // must find the copies they replace
        copy.setDuplicateKey(source.getDuplicateKey());
        copy.setCollapsed(source.isCollapsed());
        copy.setExpiresAt(source.getExpiresAt());
        copy.setContinuesMessage(source.isContinuesMessage());

        // Text segments are safe to share. Icons are not: each container remembers the icon it
        // laid a line out with, to notice when the slot changes.
        for (TextSegment seg : source.getSegs())
            copy.getSegs().add(seg instanceof ImageSegment ? ((ImageSegment) seg).copy() : seg);

        recolor(copy); // the peek overlay can use other chat colors
        pushRich(copy);
    }

    /**
     * Make pushRich accessible for internal use.
     */
    protected void pushRich(RichLine rl) {
        if (rl == null || rl.getSegs().isEmpty()) return;
        if (pendingFadeStartOverrideMs != 0)
            rl.setFadeStartOverrideMs(pendingFadeStartOverrideMs);
        lines.addLast(rl);
        onLineAdded(rl);
        final long fadeBase = rl.getFadeStartOverrideMs() != 0 ? rl.getFadeStartOverrideMs() : rl.getTimestamp();
        if (fadeBase > newestFadeBaseMs)
            newestFadeBaseMs = fadeBase;
        while (lines.size() > maxLines) onLineRemoved(lines.removeFirst());

        // If we haven't scrolled up, auto-stick to bottom on next render
        if (!userScrolled) {
            scrollOffsetPx = SCROLL_TO_BOTTOM_SENTINEL;
        }
    }

    public @Nullable RowHit rowAt(Point p) {
        if (hidden || lastViewport == null || msgViewport.isEmpty() || !msgViewport.contains(new java.awt.Point(p.getX(), p.getY())))
            return null;

        // If we haven't measured content yet, bail (render() populates these).
        if (lastLineHeight <= 0 || contentHeightPx <= 0)
            return null;

        // Use current (possibly auto-stick) scroll offset
        final int viewportH = Math.max(1, msgViewport.height);
        final int effectiveScroll = (scrollOffsetPx == SCROLL_TO_BOTTOM_SENTINEL)
            ? Math.max(0, contentHeightPx - viewportH)
            : Math.max(0, Math.min(scrollOffsetPx, Math.max(0, contentHeightPx - viewportH)));

        // Mirror render()'s bottom anchoring so hit-tests line up with drawn rows
        final int bottomAlignPx = config.isBottomAligned()
            ? Math.max(0, viewportH - contentHeightPx) : 0;

        // Mouse Y in content space: 0 at the top of the first message
        final int relY = p.getY() - msgViewport.y - bottomAlignPx + effectiveScroll;
        if (relY < 0 || relY >= contentHeightPx) return null;

        final int rowH = lastLineHeight;
        final int messageGap = lastMessageGap;

        // Must skip what render() skips, or rows below a hidden line resolve to the wrong line
        final boolean showPm = config.isShowPrivateMessages();
        final boolean showNpc = config.isShowNpcMessages();
        final boolean useFilters = applyChannelFilters && channelFilterState != null;
        final int filterFlags = useFilters ? channelFilterState.getCurrentFlags() : 0;

        // Walk messages in render() order, keeping the content-space top of each one
        int messageTop = 0;
        boolean firstMessage = true;
        for (RichLine rl : lines)
        {
            if (!isLineVisible(rl, showPm, showNpc, useFilters, filterFlags))
                continue;

            final List<VisualLine> cache = rl.getLineCache();
            if (cache == null || cache.isEmpty()) continue;

            // Same rule as render(): a gap above each message, none between the rows of one
            final boolean gapAbove = !firstMessage && !rl.isContinuesMessage();
            if (gapAbove)
                messageTop += messageGap;
            firstMessage = false;

            if (gapAbove && relY < messageTop)
                return null; // in the gap between two messages

            final int n = cache.size();
            if (relY < messageTop + n * rowH)
            {
                final int rowInMessage = (relY - messageTop) / rowH;
                final VisualLine vl = cache.get(rowInMessage);

                // Compute this row's on-screen rect on the fly
                final int yTop = msgViewport.y + bottomAlignPx + messageTop + rowInMessage * rowH - effectiveScroll;
                final Rectangle r = new Rectangle(msgViewport.x, yTop, msgViewport.width, rowH);

                return new RowHit(r, rl, vl);
            }
            messageTop += n * rowH;
        }
        return null;
    }

    public void clear() {
        lines.clear();
        trackedLineCount = 0;
        newestFadeBaseMs = 0;
    }

    public void registerMouseListener() {
        mouseManager.registerMouseListener(1, mouse);
        mouseManager.registerMouseWheelListener(mouse);
    }

    public void unregisterMouseListener() {
        mouseManager.unregisterMouseListener(mouse);
        mouseManager.unregisterMouseWheelListener(mouse);
    }

    public boolean hitAt(Point mouse) {
        final Rectangle viewport = lastViewport;
        return viewport != null && viewport.contains(new java.awt.Point(mouse.getX(), mouse.getY()));
    }

    public int fadeDelaySeconds() {
        return config.getFadeDelay();
    }

    public int fadeDurationMs() {
        return config.getFadeDuration();
    }

    public boolean isFadePerLine() {
        return config.isFadeEnabled() && config.isFadePerLine();
    }

    public void resetFade() {
        fadeAlpha = 1f;
        fading = false;
        lastFadeResetMs = System.currentTimeMillis();
        fadeStartAtMs = lastFadeResetMs + Math.max(0, fadeDelaySeconds() * 1000);
    }

    private void updateFadeAlpha() {
        final long now = System.currentTimeMillis();

        if (!config.isFadeEnabled()) {
            fadeAlpha = 1f;
            fading = false;
            return;
        }

        if (now < fadeStartAtMs) {
            fadeAlpha = 1f;
            fading = false;
            return;
        }

        final int dur = Math.max(1, fadeDurationMs());
        final long t = now - fadeStartAtMs;
        if (t <= 0) {
            fadeAlpha = 1f;
            fading = false;
            return;
        }

        fading = true;
        fadeAlpha = easedFadeAlpha(t, dur);
    }

    /**
     * Render visibility filters shared by the flatten pass and per-line fade bookkeeping.
     * The config-backed inputs are read once by the caller and passed in, so a pass over
     * the deque costs no config lookups per line.
     */
    private boolean isLineVisible(RichLine rl, boolean showPm, boolean showNpc, boolean useFilters, int filterFlags) {
        final ChatMessageType type = rl.getType();
        if (!showPm && ChatUtil.isPrivateMessage(type))
            return false;

        if (!showNpc && ChatUtil.isNpcMessage(type))
            return false;

        // Channel filter check - only apply to containers with filters enabled (All tab)
        return !useFilters || channelFilterState.shouldShowMessageWithFlags(type, filterFlags);
    }

    /**
     * Per-line fade steady state: once the newest fade clock base of any line (or the last
     * global reset) plus delay and duration is behind us, every line has alpha 0 and the
     * render pass can be skipped without touching fonts or lines. The base is tracked over
     * all pushed lines, visible or not, so it can only delay the skip, never draw early.
     */
    private boolean isFullyFadedPerLine(long now, long delayMs, int durationMs) {
        if (lines.isEmpty())
            return true;
        final long base = Math.max(newestFadeBaseMs, lastFadeResetMs);
        return now > base + delayMs + durationMs;
    }

    /**
     * Per-line fade alpha. The line's fade clock starts at its own timestamp (or its
     * fade-start override for suppressed lines), or at the last global fade reset
     * (chat closed, config change) if that is more recent, so a reset re-reveals every
     * line before each re-ages independently.
     */
    private float lineFadeAlpha(RichLine rl, long now, long delayMs, int durationMs) {
        final long override = rl.getFadeStartOverrideMs();
        final long fadeStart = Math.max(override != 0 ? override : rl.getTimestamp(), lastFadeResetMs) + delayMs;
        if (now <= fadeStart)
            return 1f;
        return easedFadeAlpha(now - fadeStart, durationMs);
    }

    /** Grows the reusable message-start flags; steady-state frames allocate nothing. */
    private void ensureRowStartCapacity(int needed) {
        if (rowStartsMessage.length < needed)
            rowStartsMessage = Arrays.copyOf(rowStartsMessage, Math.max(needed, rowStartsMessage.length * 2));
    }

    /** Grows the reusable per-row alpha scratch; steady-state frames allocate nothing. */
    private void ensureRowAlphaCapacity(int needed) {
        if (rowAlphas.length < needed)
            rowAlphas = Arrays.copyOf(rowAlphas, Math.max(needed, rowAlphas.length * 2));
    }

    /**
     * Marks lines pushed until {@link #endInheritedFadePush()} with a fade clock inherited
     * from the newest visible line (or one already fully aged when none is visible), so a
     * suppressed line renders at the current overlay alpha instead of reviving the fade.
     */
    protected void beginInheritedFadePush() {
        final boolean showPm = config.isShowPrivateMessages();
        final boolean showNpc = config.isShowNpcMessages();
        final boolean useFilters = applyChannelFilters && channelFilterState != null;
        final int filterFlags = useFilters ? channelFilterState.getCurrentFlags() : 0;

        long newestBase = 0;
        for (RichLine rl : lines) {
            if (!isLineVisible(rl, showPm, showNpc, useFilters, filterFlags))
                continue;
            final long override = rl.getFadeStartOverrideMs();
            final long base = override != 0 ? override : rl.getTimestamp();
            if (base > newestBase)
                newestBase = base;
        }
        if (newestBase <= 0) {
            // Nothing visible to inherit from: age the incoming line past the full fade
            newestBase = System.currentTimeMillis()
                - Math.max(0, fadeDelaySeconds() * 1000L) - Math.max(1, fadeDurationMs());
        }
        pendingFadeStartOverrideMs = newestBase;
    }

    protected void endInheritedFadePush() {
        pendingFadeStartOverrideMs = 0;
    }

    /** Shared fade curve for container-wide and per-line fades: easeOutCubic from 1 to 0. */
    private static float easedFadeAlpha(long elapsedMs, int durationMs) {
        float p = Math.min(1f, elapsedMs / (float) durationMs);
        p = 1f - (float) Math.pow(1f - p, 3); // easeOutCubic
        return 1f - p;
    }

    protected final class MouseHandler implements MouseListener, MouseWheelListener
    {
        private final Rectangle thumb = new Rectangle(0,0,0,0);
        private int trackTop = 0, trackHeight = 1, maxScroll = 0;

        private boolean dragging = false;
        private final CanvasDrag drag = new CanvasDrag();
        private int dragOffsetY = 0; // pointer offset within the thumb

        void updateScrollbar(int x, int y, int w, int h, int trackTop, int trackHeight, int maxScroll) {
            this.thumb.setBounds(x, y, w, h);
            this.trackTop = trackTop;
            this.trackHeight = Math.max(1, trackHeight);
            this.maxScroll = Math.max(0, maxScroll);
        }

        @Override public MouseEvent mouseClicked(MouseEvent e) { return e; }
        @Override public MouseEvent mouseEntered(MouseEvent e) { return e; }
        @Override public MouseEvent mouseExited(MouseEvent e) { return e; }
        @Override public MouseEvent mouseMoved(MouseEvent e) { return e; }

        @Override
        public MouseWheelEvent mouseWheelMoved(MouseWheelEvent e) {
            if (!isEnabled() || isHidden() || !canShow())
                return e;
            if (!config.isScrollable())
                return e;

            java.awt.Point p = ClientUtil.getMouseCanvasPoint(client, e);

            final Rectangle viewport = lastViewport;
            if (viewport == null || !viewport.contains(p))
                return e;
            if (msgViewport.isEmpty() || !msgViewport.contains(p))
                return e;
            if (occlusionGate.test(p))
                return e; // the wheel belongs to the interface covering this overlay

            final int viewportH = Math.max(1, msgViewport.height);

            final int maxScrollLocal = Math.max(0, contentHeightPx - viewportH);
            if (maxScrollLocal == 0)
                return e;

            // Normalize sentinel to a real bottom offset; also clamp any stale value
            int offset = (scrollOffsetPx == SCROLL_TO_BOTTOM_SENTINEL)
                ? maxScrollLocal
                : clamp(scrollOffsetPx, 0, maxScrollLocal);

            // Use precise rotation
            final double ticks = e.getPreciseWheelRotation();
            final int stepPx = Math.max(1, config.getScrollStep());
            final int deltaPx = (int) Math.round(ticks * stepPx);

            // Apply and clamp
            offset = clamp(offset + deltaPx, 0, maxScrollLocal);
            // Mark whether user is away from the bottom, before moving: render holds the offset there otherwise
            userScrolled = offset < maxScrollLocal;
            scrollOffsetPx = offset;

            e.consume();
            return e;
        }

        @Override
        public MouseEvent mousePressed(MouseEvent e) {
            if (!isEnabled() || isHidden() || !canShow())
                return e;

            java.awt.Point p = ClientUtil.getMouseCanvasPoint(client, e);

            final Rectangle viewport = lastViewport;
            if (viewport == null || !viewport.contains(p))
                return e;
            if (occlusionGate.test(p))
                return e; // the click belongs to the interface covering this overlay

            if (thumb.contains(p)) {
                dragging = true;
                drag.begin(client, e);
                dragOffsetY = p.y - thumb.y;
                e.consume(); // consume press
                return e;
            }
            return e;
        }

        @Override
        public MouseEvent mouseDragged(MouseEvent e) {
            if (!isEnabled() || isHidden() || !canShow() || !dragging)
                return e;

            int thumbTravel = trackHeight - thumb.height;
            // Consumed, so in Stretched Mode the client's tracked position would stay at the
            // press; follow the drag from the press instead
            int newThumbY = clamp(drag.point(client, e).y - dragOffsetY, trackTop, trackTop + thumbTravel);
            double p = thumbTravel == 0 ? 0.0 : (newThumbY - trackTop) / (double) thumbTravel;

            int offset = (int) Math.round(maxScroll * p);
            userScrolled = offset < maxScroll;
            scrollOffsetPx = offset;

            e.consume();
            return e; // consume drag
        }

        @Override
        public MouseEvent mouseReleased(MouseEvent e) {
            dragging = false;
            drag.end();
            return e;
        }

        private int clamp(int v, int lo, int hi) {
            return Math.max(lo, Math.min(hi, v));
        }
    }
}

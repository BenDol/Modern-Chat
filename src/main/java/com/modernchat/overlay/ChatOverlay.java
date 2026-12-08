package com.modernchat.overlay;

import com.modernchat.ModernChatConfig;
import com.modernchat.common.ChatProxy;
import com.modernchat.event.ChatPrivateMessageSentEvent;
import com.modernchat.feature.ToggleChatFeature;
import com.modernchat.common.ChatMessageBuilder;
import com.modernchat.common.ChatMode;
import com.modernchat.common.FontStyle;
import com.modernchat.common.InputColorMode;
import com.modernchat.common.MessageLine;
import com.modernchat.common.NotificationService;
import com.modernchat.common.TabCloseButtonVisibility;
import com.modernchat.common.TabNotificationStyle;
import com.modernchat.common.WidgetBucket;
import com.modernchat.draw.ChannelFilterType;
import com.modernchat.draw.Dropdown;
import com.modernchat.draw.DropdownItem;
import com.modernchat.draw.Padding;
import com.modernchat.draw.RichLine;
import com.modernchat.draw.RichTextParser;
import com.modernchat.draw.RowHit;
import com.modernchat.draw.Tab;
import com.modernchat.draw.TabLayout;
import com.modernchat.draw.TextSegment;
import com.modernchat.event.ChatMenuOpenedEvent;
import com.modernchat.event.ChatResizedEvent;
import com.modernchat.event.ChatToggleEvent;
import com.modernchat.event.DialogOptionsClosedEvent;
import com.modernchat.event.DialogOptionsOpenedEvent;
import com.modernchat.event.ModernChatVisibilityChangeEvent;
import com.modernchat.event.NavigateHistoryEvent;
import com.modernchat.event.SetPeekSourceEvent;
import com.modernchat.event.TabChangeEvent;
import com.modernchat.event.TabClosedEvent;
import com.modernchat.service.FilterService;
import com.modernchat.service.FontService;
import com.modernchat.service.GameChatBridge;
import com.modernchat.service.ImageService;
import com.modernchat.service.MessageService;
import com.modernchat.service.RsnHiderService;
import com.modernchat.service.MessageService.SubmitResult;
import com.modernchat.service.SpamFilterService;
import com.modernchat.util.CanvasDrag;
import com.modernchat.util.ChatLineParts;
import com.modernchat.util.ChatUtil;
import com.modernchat.util.ClientUtil;
import com.modernchat.util.MathUtil;
import com.modernchat.util.StringUtil;
import com.modernchat.util.TextDrawUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.FriendsChatManager;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.MessageNode;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.ScriptID;
import net.runelite.api.clan.ClanID;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.VarClientStrChanged;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.Keybind;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseListener;
import net.runelite.client.input.MouseManager;
import net.runelite.client.input.MouseWheelListener;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.Text;
import org.apache.commons.lang3.tuple.Pair;

import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Provider;
import javax.inject.Singleton;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Singleton
public class ChatOverlay extends OverlayPanel
{
    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private EventBus eventBus;
    @Inject private OverlayManager overlayManager;
    @Inject private MouseManager mouseManager;
    @Inject private KeyManager keyManager;
    @Inject private WidgetBucket widgetBucket;
    @Inject private FontService fontService;
    @Inject private NotificationService notificationService;
    @Inject private FilterService filterService;
    @Inject private MessageService messageService;
    @Inject private GameChatBridge gameChatBridge;
    @Inject private ImageService imageService;
    @Inject private SpamFilterService spamFilterService;
    @Inject private RsnHiderService rsnHiderService;
    @Inject @Getter private ResizePanel resizePanel;
    @Inject private Provider<MessageContainer> messageContainerProvider;
    @Inject @Getter private ChannelFilterState channelFilterState;
    @Inject private Provider<ChatProxy> chatProxyProvider;
    @Inject private ModernChatConfig mainConfig;

    private ChatOverlayConfig config;
    @Getter private final ChatMouse mouse = new ChatMouse();
    @Getter private final InputKeys keys = new InputKeys();

    @Getter private final Map<String, Integer> suggestedOrder = new ConcurrentHashMap<>();
    // Rendered on the client thread, reordered from AWT mouse and key handlers
    @Getter private final List<Tab> tabOrder = new CopyOnWriteArrayList<>();
    // Read on the client thread to drive the private message prompt (GameChatBridge)
    @Getter private volatile Tab activeTab = null;
    @Getter private final Map<String, Tab> tabsByKey = new ConcurrentHashMap<>();
    @Getter private final Map<ChatMode, String> defaultTabNames = new ConcurrentHashMap<>();
    private final Rectangle tabsBarBounds = new Rectangle();
    @Getter private int lastTabBarHeight = 0;

    @Getter private final Map<String, MessageContainer> messageContainers = new ConcurrentHashMap<>();
    @Getter private final Map<String, MessageContainer> privateContainers = new ConcurrentHashMap<>();
    @Getter @Nullable private volatile MessageContainer messageContainer = null;
    @Getter @Nullable private MessageContainer allContainer = null;
    @Getter private EnumSet<ChatMode> availableChatModes = EnumSet.noneOf(ChatMode.class);

    // Deduped snapshot of this overlay's containers for refresh sweeps; invalidated
    // (set to null) whenever containers are added or removed
    private volatile List<MessageContainer> sweepContainers = null;
    // Containers owned by other features (e.g. the peek overlay) that join our sweep
    private final List<MessageContainer> externalRefreshContainers = new CopyOnWriteArrayList<>();
    // Client cycle of the last sweep; both features sweep on the same events, so repeat
    // calls within one cycle are deduped
    private int lastSweepCycle = -1;

    // All tab constants (replaces Public, receives all messages)
    private static final String ALL_TAB_KEY = "ALL";
    private static final int ALL_TAB_MAX_LINES = 100;

    // Static tab constants
    private static final String GAME_TAB_KEY = "GAME";
    private static final String TRADE_TAB_KEY = "TRADE";
    @Getter @Nullable private MessageContainer gameContainer = null;
    @Getter @Nullable private MessageContainer tradeContainer = null;

    @Getter private volatile Rectangle lastViewport = null;

    // Debounce for the render() All-tab fallback so a bad state can't warn every frame
    private boolean allTabFallbackAttempted = false;

    // Default Chat Mode channel whose tab did not exist yet when the default tab was picked
    // (the clan channel loads a little after login); opened if its tab appears in time
    private static final long PENDING_DEFAULT_TAB_MS = 30_000;
    private volatile ChatMode pendingDefaultMode = null;
    private volatile long pendingDefaultUntil = 0;

    // Input box state
    private final Rectangle inputBounds = new Rectangle();
    @Getter private volatile boolean inputFocused = false;
    // The Enter press that sent a message while Auto-hide on send is off. The game sends the
    // message when that press reaches it, so it cannot be consumed; ToggleChatFeature, which
    // gets every key after this overlay, skips it instead so the chat stays open
    private volatile KeyEvent sendOnlyEnter;
    private final StringBuilder inputBuf = new StringBuilder();
    private int caret = 0;
    private int inputScrollPx = 0;
    private long lastBlinkMs = 0;
    private boolean caretOn = true;
    private volatile boolean syncingInput = false;
    // Metrics of the input font from the last render, for caret hit-tests on the AWT mouse thread
    private volatile FontMetrics inputFontMetrics = null;

    // Selection state
    private int selStart = 0;
    private int selEnd = 0;
    private int selAnchor = -1; // -1 no anchor
    private boolean selectingText = false;

    // Input padding used for hit-testing
    private static final int INPUT_PAD_X = 8;
    private static final int INPUT_PAD_Y = 6;

    // Selection highlight color
    private static final Color INPUT_SELECTION_BG = new Color(0, 120, 215, 120);

    // Tab metrics
    private static final int TAB_PAD_Y = 3;
    private static final int TAB_GAP = 4;
    private static final int TAB_ARC = 7;
    private static final int TAB_ICON_GAP = 2;
    private static final Color TAB_TEXT_SHADOW = new Color(0, 0, 0, 180);

    // Unread badge tuning
    private static final int BADGE_MIN_H = 12;
    private static final int BADGE_TEXT_PAD = 7; // left and right together
    private static final int BADGE_DOT_SIZE = 7;

    // Close button tuning
    private static final int CLOSE_HIT_PAD = 2; // clickable margin around the drawn button
    private static final int CLOSE_HOVER_ALPHA = 60; // added to the button color under the mouse
    private static final float CLOSE_ARM = 0.22f; // half the X, as a share of the button
    private static final Stroke CLOSE_STROKE = new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    @Getter private volatile boolean hidden = false;
    @Getter private volatile boolean legacyShowing = false;
    @Getter private boolean wasHidden = false;
    // Whether the player was typing when the game's chatbox took over (a dialog, a prompt), so
    // focus comes back with the chat only then. Cleared by any show.
    private boolean refocusAfterLegacy = false;
    // Whether a game input (the world map search) had the keyboard last client tick
    private boolean gameInputFocused = false;

    // Shared decider for message containers; runs on the AWT mouse thread
    private final Function<MessageContainer, Boolean> containerCanShowDecider = c -> !isHidden();

    @Getter private int desiredChatWidth;
    @Getter private int desiredChatHeight;

    // Tab drag state. The mouse handlers write it on the AWT thread and the tab bar reads it
    // while rendering, so the shared fields are volatile and the bar reads each one once
    private static final int DRAG_THRESHOLD_PX = 3;
    // How fast a tab slides to a new slot: it covers 1 - 1/e of the remaining distance per
    // this many ms, so a move settles in about three times this
    private static final float TAB_SLIDE_TAU_MS = 45f;
    // A frame further apart than this (the bar was not drawn) places tabs without sliding
    private static final long TAB_SLIDE_MAX_FRAME_GAP_MS = 250;
    private volatile boolean draggingTab = false;
    private boolean didReorder = false;
    private volatile Tab dragTab = null;
    private String pendingSelectTabKey = null;

    private int pressX = 0;
    private int dragOffsetX = 0;
    private volatile int dragVisualX = 0;
    private int dragStartIndex = -1;
    // Where the dragged tab drops, among the other tabs; set by the tab bar from what it draws
    private volatile int dragTargetIndex = -1;
    private long lastTabBarFrameNanos = 0;

    private int tabsScrollPx = 0;
    private int tabsTotalWidth = 0;
    private int tabsMaxScroll = 0;
    private static final int TAB_WHEEL_STEP = 48;

    // Unread flash settings
    private static final int UNREAD_FLASH_PERIOD_MS = 900;

    // Font caching
    private FontStyle fontStyle;
    private Font font;

    private static boolean PASTE_WARNING_SHOWN = false;

    // Channel filter state
    private final Rectangle filterButtonBounds = new Rectangle();
    private Dropdown<ChannelFilterType> filterDropdown;
    private int filterInputInnerRight = 0; // Tracks reduced input width when filter button is shown
    private long filterFlashUntilMs = 0; // Timestamp until which the filter indicator should flash
    // Tinted filter icon, rebuilt only when the source icon or the tint colour changes;
    // tinting on every frame allocated a BufferedImage and ran a per-pixel loop each time
    private volatile BufferedImage tintedFilterIcon;
    private volatile BufferedImage tintedFilterIconSource;
    private volatile Color tintedFilterIconColor;
    private static final long FILTER_FLASH_DURATION_MS = 5_000; // 5 seconds

    // Report button / session timer
    private final Rectangle reportButtonBounds = new Rectangle();
    @Setter private volatile Instant loginTime = null;
    private volatile String playerPrefixName = null;
    private volatile String playerPrefix = "Player: ";
    private long sessionTimerSeconds = -1;
    private String sessionTimerText = "";

    // Combat achievement lookup
    private static final String WIKI_SEARCH_URL = "https://oldschool.runescape.wiki/w/Special:Search?search=";

    /**
     * Matches combat achievement broadcasts, both the local "Congratulations, you've completed
     * a hard combat task: ..." phrasing and the clan "Player has completed a hard combat task: ..."
     * variant, capturing the task name.
     */
    private static final Pattern COMBAT_TASK_PATTERN = Pattern.compile(
        "completed an? (?:easy|medium|hard|elite|master|grandmaster) combat task:\\s*(.+)",
        Pattern.CASE_INSENSITIVE);

    /** Strips surrounding quotes left over from broadcast formatting. */
    private static final Pattern QUOTE_TRIM = Pattern.compile("^[\"']+|[\"']+$");

    /**
     * Message types combat achievement broadcasts arrive as: the local completion
     * message is a GAMEMESSAGE and clan broadcasts are clan system messages.
     * Player-typed types (public/private/clan chat) must not trigger the lookup entry.
     */
    private static final EnumSet<ChatMessageType> COMBAT_TASK_BROADCAST_TYPES = EnumSet.of(
        ChatMessageType.GAMEMESSAGE,
        ChatMessageType.CLAN_MESSAGE,
        ChatMessageType.CLAN_GUEST_MESSAGE,
        ChatMessageType.CLAN_GIM_MESSAGE);

    public ChatOverlay() {
    }

    public boolean isEnabled() {
        return config != null && config.isEnabled();
    }

    public void startUp(ChatOverlayConfig config) {
        startUp(config, config.getMessageContainerConfig());
    }

    public void startUp(ChatOverlayConfig config, MessageContainerConfig containerConfig) {
        this.config = config;
        channelFilterState.setConfig(config);

        clientThread.invoke(() -> hideLegacyChat(false));

        setPosition(OverlayPosition.DYNAMIC);
        applyLayer();
        setClearChildren(false);

        defaultTabNames.clear();
        defaultTabNames.put(ChatMode.PUBLIC, "Public");
        defaultTabNames.put(ChatMode.FRIENDS_CHAT, "Friends Chat");
        defaultTabNames.put(ChatMode.CLAN_MAIN, "Clan");
        defaultTabNames.put(ChatMode.CLAN_GUEST, "Clan Guest");
        defaultTabNames.put(ChatMode.CLAN_GIM, "Group");

        eventBus.register(this);

        registerMouseListener();
        registerKeyboardListener();

        // Note: need to make sure the resize panel is started after the mouse listener is registered,
        // as we will be consuming events in the chat that will stop the resize panel from receiving them otherwise.
        resizePanel.setSidesEnabled(false, true, true, false);
        resizePanel.setBaseBoundsProvider(() -> lastViewport);
        resizePanel.setListener(this::setDesiredChatSize);
        resizePanel.setOcclusionGate(this::isPointOccluded);
        resizePanel.startUp(() -> isResizable() && !isHidden() && !client.isMenuOpen());

        MessageContainer clanContainer = messageContainerProvider.get();

        messageContainers.putAll(Map.of(
            ChatMode.PUBLIC.name(), messageContainerProvider.get(),
            ChatMode.FRIENDS_CHAT.name(), messageContainerProvider.get(),
            ChatMode.CLAN_MAIN.name(), clanContainer,
            ChatMode.CLAN_GUEST.name(), clanContainer,
            ChatMode.CLAN_GIM.name(), clanContainer
        ));

        messageContainers.forEach((mode, container) -> {
            container.setChromeEnabled(true);
            container.setCanShowDecider(containerCanShowDecider);
            container.setOcclusionGate(this::isPointOccluded);
            container.startUp(containerConfig, ChatMode.valueOf(mode));
        });

        // Initialize single chat container for combined mode
        allContainer = messageContainerProvider.get();
        allContainer.setChromeEnabled(true);
        allContainer.setMaxLines(ALL_TAB_MAX_LINES);
        allContainer.setApplyChannelFilters(true);
        allContainer.setCanShowDecider(containerCanShowDecider);
        allContainer.setOcclusionGate(this::isPointOccluded);
        allContainer.startUp(containerConfig, ChatMode.PUBLIC);

        // Initialize Game and Trade containers (read-only tabs)
        gameContainer = messageContainerProvider.get();
        gameContainer.setChromeEnabled(true);
        gameContainer.setCanShowDecider(containerCanShowDecider);
        gameContainer.setOcclusionGate(this::isPointOccluded);
        gameContainer.startUp(containerConfig, ChatMode.PUBLIC);

        tradeContainer = messageContainerProvider.get();
        tradeContainer.setChromeEnabled(true);
        tradeContainer.setCanShowDecider(containerCanShowDecider);
        tradeContainer.setOcclusionGate(this::isPointOccluded);
        tradeContainer.startUp(containerConfig, ChatMode.PUBLIC);

        sweepContainers = null;

        refreshTabs();

        ChatProxy chatProxy = chatProxyProvider.get();
        clientThread.invoke(() -> setHidden(config.isStartHidden()));
        clientThread.invokeAtTickEnd(this::selectDefaultTab);
    }

    public void shutDown() {
        clientThread.invoke(() -> {
            gameChatBridge.syncPrivatePrompt(null);
            showLegacyChat(true);
            resetChatbox(true);
        });

        reset();
        unregisterMouseListener();
        unregisterKeyboardListener();

        eventBus.unregister(this);

        activeTab = null;
        messageContainer = null;
        messageContainers.values().forEach(MessageContainer::shutDown);
        messageContainers.clear();
        privateContainers.values().forEach(MessageContainer::shutDown);
        privateContainers.clear();
        if (allContainer != null) {
            allContainer.shutDown();
            allContainer = null;
        }
        if (gameContainer != null) {
            gameContainer.shutDown();
            gameContainer = null;
        }
        if (tradeContainer != null) {
            tradeContainer.shutDown();
            tradeContainer = null;
        }
        sweepContainers = null;

        lastViewport = null;
        tintedFilterIcon = null;
        tintedFilterIconSource = null;
        tintedFilterIconColor = null;
        syncingInput = false;

        resizePanel.shutDown();
        overlayManager.remove(resizePanel);
        panelComponent.getChildren().clear();
    }

    @Override
    public Dimension render(Graphics2D g) {
        if (!isEnabled() || hidden)
            return null;

        Rectangle vp = updateAndGetLastViewPort();
        if (vp == null)
            return null;

        // Keep the interface-occlusion snapshot fresh whenever the feature is enabled,
        // even while Front While Typing has the chat temporarily fronted, so it is
        // current the moment focus drops and the chat falls behind again; the mouse
        // handlers hit-test against it from the AWT thread
        if (config.isRenderBehindInterfaces())
            widgetBucket.refreshInterfaceOcclusion();

        if (messageContainer == null) {
            // Only attempt once until refreshTabs runs again, so a pathological state
            // (no All tab) can't warn every frame
            if (!allTabFallbackAttempted) {
                allTabFallbackAttempted = true;
                selectDefaultTab();
            }

            if (messageContainer == null)
                return null;
        }

        // Panel chrome (style only)
        Composite oc = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(config.getBackdropColor());
        g.fillRoundRect(vp.x + 4, vp.y + 4, vp.width - 8, vp.height - 8, 8, 8);

        g.setColor(config.getBorderColor());
        g.drawRoundRect(vp.x + 3, vp.y + 3, vp.width - 7, vp.height - 7, 8, 8);

        // Layout constants
        final Padding pad = config.getPadding();
        final Font font = getFont();
        Font inputFont = font.deriveFont((float) config.getInputFontSize());
        g.setFont(inputFont);
        FontMetrics fm = g.getFontMetrics();
        inputFontMetrics = fm;
        final int lineH = fm.getAscent() + fm.getDescent() + config.getInputLineSpacing();

        final int inputPadX = 8;
        final int inputPadY = 6;
        final int inputHeight = lineH + inputPadY * 2;
        final int gapAboveInput = 1;

        final int left = vp.x + pad.getLeft();
        final int top = vp.y + pad.getTop();
        final int bottom = vp.y + vp.height - pad.getBottom();
        final int innerW = Math.max(1, vp.width - pad.getWidth());

        Font tabFont = font.deriveFont((float) config.getTabFontSize());
        g.setFont(tabFont);
        FontMetrics tfm = g.getFontMetrics();

        lastTabBarHeight = drawTabBar(g, tfm, left, top, innerW);
        final int msgAreaTop = top + lastTabBarHeight + 3; // gap under tabs
        final int msgBottom = bottom - inputHeight - gapAboveInput;
        final Rectangle msgArea = new Rectangle(left, msgAreaTop, innerW, Math.max(1, msgBottom - msgAreaTop));

        // Inject the msg area into the MessageContainer
        messageContainer.setBoundsProvider(() -> msgArea);
        //messageContainer.setHidden(false);
        //messageContainer.setAlpha(1f);

        // Let MessageContainer paint inside the message area
        Shape oldClip = g.getClip();
        g.setClip(new Rectangle(vp.x, vp.y, vp.width, msgBottom - vp.y + 1)); // the border's last row
        messageContainer.render(g);
        g.setClip(oldClip);

        // Reset the font for the input box
        g.setFont(inputFont);

        // Draw input box
        drawInputBox(g, fm, left, msgBottom, innerW, inputHeight, inputPadX, inputPadY, gapAboveInput);

        // Draw filter dropdown on top of everything else
        drawFilterDropdown(g, fm, left, msgBottom + gapAboveInput, inputHeight, vp);

        resizePanel.render(g);

        g.setComposite(oc);
        return super.render(g);
    }

    private Rectangle updateAndGetLastViewPort() {
        Rectangle vp = getViewPort();
        if (vp == null)
            return null;

        lastViewport = new Rectangle(vp);
        return lastViewport;
    }

    public Rectangle getViewPort() {
        Widget chatRoot = widgetBucket.getChatboxViewportWidget();
        if (chatRoot == null || chatRoot.isHidden())
            return null;

        Rectangle vp = chatRoot.getBounds();
        if (vp == null || vp.width <= 0 || vp.height <= 0)
            return null;

        return new Rectangle(vp);
    }

    private Font getFont() {
        if (fontStyle == null || fontStyle != config.getFontStyle()) {
            fontStyle = config.getFontStyle();
            font = null;
        }
        if (font == null) {
            font = fontService.getFont(fontStyle != null ? fontStyle : FontStyle.RUNE);
        }
        if (font == null) {
            log.error("Font {} not found, using default Runescape font", fontStyle);
            font = FontManager.getRunescapeFont();
        }
        return font;
    }

    /**
     * Opens the tab the Default Chat Mode setting names. Public chat lives in the All tab.
     * A channel the player is not in yet opens the All tab, and its own tab is opened if it
     * appears soon after (see {@link #selectPendingDefaultTab()}).
     */
    public void selectDefaultTab() {
        ChatMode mode = config.getDefaultChatMode();
        String key = defaultTabKey(mode);
        pendingDefaultMode = null;
        if (key == null || !tabsByKey.containsKey(key)) {
            selectTabByKey(ALL_TAB_KEY);
            if (key != null) {
                pendingDefaultUntil = System.currentTimeMillis() + PENDING_DEFAULT_TAB_MS;
                pendingDefaultMode = mode;
            }
            return;
        }
        selectTabByKey(key);
    }

    /** The tab key for a Default Chat Mode, or null when that mode is shown in the All tab. */
    static @Nullable String defaultTabKey(@Nullable ChatMode mode) {
        // Public has no tab of its own and private chat has one tab per player
        if (mode == null || mode == ChatMode.PUBLIC || mode == ChatMode.PRIVATE)
            return null;
        return tabKey(mode);
    }

    /**
     * Opens a default channel tab that was missing when the default tab was picked, once the
     * channel loads. Joining the channel later in the session does not switch tabs.
     */
    private void selectPendingDefaultTab() {
        ChatMode mode = pendingDefaultMode;
        if (mode == null)
            return;
        if (System.currentTimeMillis() > pendingDefaultUntil) {
            pendingDefaultMode = null;
            return;
        }
        String key = defaultTabKey(mode);
        if (key == null || !tabsByKey.containsKey(key))
            return;
        pendingDefaultMode = null;
        // Only while the fallback All tab is still showing
        if (activeTab != null && ALL_TAB_KEY.equals(activeTab.getKey()))
            selectTabByKey(key);
    }

    public void selectTab(ChatMode chatMode) {
        selectTab(chatMode, false);
    }

    public void selectTab(ChatMode chatMode, boolean autoCreate) {
        String key = tabKey(chatMode);
        if (StringUtil.isNullOrEmpty(key)) {
            log.warn("Attempted to select tab with null or empty key for chat mode: {}", chatMode);
            return;
        }

        if (!tabsByKey.containsKey(key)) {
            log.debug("No tab found for chat mode: {}", chatMode);
            if (autoCreate) {
                // Create a new tab if it doesn't exist
                Tab newTab = new Tab(key, defaultTabNames.getOrDefault(chatMode, chatMode.name()), false);
                addTab(newTab);
            } else {
                return;
            }
        }

        selectTabByKey(key);
    }

    private int drawTabBar(Graphics2D g, FontMetrics fm, int x, int y, int width) {
        final int h = tabHeight(fm); // compact

        // Badge font/metrics
        final float badgeSize = Math.max(0f, (float) config.getTabBadgeFontSize());
        final Font badgeFont = badgeSize > 0f ? fm.getFont().deriveFont(badgeSize) : fm.getFont();
        final FontMetrics badgeFm = g.getFontMetrics(badgeFont);

        // Measured once, so every tab is drawn exactly as wide as it was counted
        final Map<Tab, TabLayout> layouts = new LinkedHashMap<>();
        int total = TAB_GAP; // initial left gap
        for (Tab t : tabOrder) {
            final TabLayout layout = layoutTab(t, fm, badgeFm);
            layouts.put(t, layout);
            total += layout.getWidth() + TAB_GAP;
        }
        tabsTotalWidth = total;
        clampTabScroll(width);

        // Read once: the mouse handlers change these on another thread mid-frame
        final Tab dragCandidate = draggingTab ? dragTab : null;
        final TabLayout dragLayout = dragCandidate != null ? layouts.get(dragCandidate) : null;
        final Tab dragged = dragLayout != null ? dragCandidate : null;
        // No hover highlight while a tab is dragged: tabs slide under a cursor that stays put
        final java.awt.Point mouse = dragged == null ? hoverPoint() : null;

        // Canvas x of the first tab slot; slot positions below are measured from it
        final int origin = x + TAB_GAP - tabsScrollPx;
        final float follow = tabSlideFollow();

        // clip everything we draw for the tab bar, with room above for corner badges
        Shape oldClip = g.getClip();
        g.setClip(new Rectangle(x, y - TabLayout.CORNER_OVERHANG, width, h + TabLayout.CORNER_OVERHANG + 1));

        // Bar background
        g.setColor(config.getTabBarBackgroundColor());
        g.fillRoundRect(x, y, width, h, 8, 8);

        // The dragged tab follows the mouse inside the bar, and drops into the slot nearest to
        // where it is drawn. The slots come from the tab widths alone, never from where tabs
        // were drawn last frame, so the drop slot cannot feed back on itself and flicker
        int dragDrawX = 0;
        int dropAt = -1;
        if (dragged != null) {
            final int dw = dragLayout.getWidth();
            dragDrawX = MathUtil.clamp(dragVisualX, x + 2, Math.max(x + 2, x + width - dw - 2));
            final int[] otherWidths = new int[layouts.size() - 1];
            int i = 0;
            for (Map.Entry<Tab, TabLayout> entry : layouts.entrySet())
                if (entry.getKey() != dragged)
                    otherWidths[i++] = entry.getValue().getWidth();
            dropAt = dropIndex(otherWidths, TAB_GAP, dragDrawX - origin);
            dragTargetIndex = dropAt;
        }

        int slot = 0;      // left of the next tab, from origin
        int otherIdx = 0;  // counts the tabs other than the dragged one
        for (Map.Entry<Tab, TabLayout> entry : layouts.entrySet()) {
            final Tab t = entry.getKey();
            final TabLayout layout = entry.getValue();
            final int w = layout.getWidth();

            if (t == dragged)
                continue; // drawn on top after the others

            // Leave the dragged tab's room open where it would drop
            final boolean afterDropSlot = dropAt >= 0 && otherIdx >= dropAt;
            if (otherIdx == dropAt)
                slot += dragLayout.getWidth() + TAB_GAP;

            final int tx = origin + Math.round(t.slideTo(slot, afterDropSlot ? otherIdx + 1 : otherIdx, follow));
            t.getBounds().setBounds(tx, y, w, h);
            drawTab(g, t, layout, fm, tx, y, mouse);
            updateCloseBounds(t, layout);

            slot += w + TAB_GAP;
            otherIdx++;
        }

        // Badges go on last: a corner badge reaches over the tab beside it
        layouts.forEach((t, layout) -> {
            if (t != dragged)
                drawTabBadge(g, t, layout, badgeFont, t.getBounds().x, y, mouse);
        });

        // Draw the dragged tab on top (also clipped)
        if (dragged != null) {
            final int w = dragLayout.getWidth();
            // Remembered so that on release the tab slides from here into its slot
            dragged.holdAt(dragDrawX - origin);

            g.setColor(new Color(0, 0, 0, 120));
            g.fillRoundRect(dragDrawX + 2, y + 2, w, h, TAB_ARC, TAB_ARC);
            drawTab(g, dragged, dragLayout, fm, dragDrawX, y, null);
            drawTabBadge(g, dragged, dragLayout, badgeFont, dragDrawX, y, null);
        }

        // restore clip
        g.setClip(oldClip);

        tabsBarBounds.setBounds(x, y, width, h);
        return h;
    }

    private static int tabHeight(FontMetrics fm) {
        return fm.getAscent() + fm.getDescent() + TAB_PAD_Y * 2;
    }

    private TabLayout layoutTab(Tab t, FontMetrics fm, FontMetrics badgeFm) {
        final int h = tabHeight(fm);
        final Image icon = tabIcon(t);

        int badgeW = 0;
        int badgeH = 0;
        if (t.getUnread() > 0 && config.isShowNotificationBadge()) {
            if (config.getTabNotificationStyle() == TabNotificationStyle.DOT) {
                badgeW = badgeH = BADGE_DOT_SIZE;
            } else {
                badgeH = Math.max(BADGE_MIN_H, badgeFm.getAscent() + badgeFm.getDescent() - 2);
                // keep the pill at least as wide as tall
                badgeW = Math.max(badgeH, badgeFm.stringWidth(String.valueOf(t.getUnread())) + BADGE_TEXT_PAD);
            }
        }

        return TabLayout.builder()
            .height(h)
            .iconWidth(icon != null ? icon.getWidth(null) + TAB_ICON_GAP : 0)
            .labelWidth(fm.stringWidth(t.getTitle()))
            .badgeWidth(badgeW)
            .badgeHeight(badgeH)
            .badgePosition(config.getTabNotificationPosition())
            .closeSize(t.isCloseable() ? MathUtil.clamp(config.getTabCloseButtonSize(), 1, h) : 0)
            .closePosition(config.getTabCloseButtonPosition())
            .closeOnHover(config.getTabCloseButtonVisibility() == TabCloseButtonVisibility.ON_HOVER)
            .build();
    }

    private @Nullable Image tabIcon(Tab t) {
        return config.isShowTabIcons() && t.getIconId() >= 0 ? imageService.getModIcon(t.getIconId()) : null;
    }

    /** Where the mouse hovers the chat, or null when it is elsewhere or over an interface covering the chat. */
    private @Nullable java.awt.Point hoverPoint() {
        final Point p = client.getMouseCanvasPosition();
        if (p == null)
            return null;

        final java.awt.Point point = new java.awt.Point(p.getX(), p.getY());
        return isPointOccluded(point) ? null : point;
    }

    /** Everything on a tab but its badge, which {@link #drawTabBadge} adds. */
    private void drawTab(Graphics2D g, Tab t, TabLayout layout, FontMetrics fm, int x, int y,
                         @Nullable java.awt.Point mouse) {
        final int w = layout.getWidth();
        final int h = tabHeight(fm);
        final boolean selected = isTabSelected(t);

        // Background + border
        g.setColor(selected ? config.getTabSelectedColor() : config.getTabColor());
        g.fillRoundRect(x, y, w, h, TAB_ARC, TAB_ARC);
        g.setColor(selected ? config.getTabBorderSelectedColor() : config.getTabBorderColor());
        g.drawRoundRect(x, y, w, h, TAB_ARC, TAB_ARC);

        // Peek source indicator border
        final Color peekIndicatorColor = mainConfig.featurePeek_SourceTabIndicatorColor();
        if (peekIndicatorColor.getAlpha() > 0 && t.getKey().equals(mainConfig.featurePeek_SourceTabKey())) {
            g.setColor(peekIndicatorColor);
            g.drawRoundRect(x + 1, y + 1, w - 2, h - 2, TAB_ARC - 1, TAB_ARC - 1);
        }

        // Icon (before label text)
        final Image icon = tabIcon(t);
        if (icon != null)
            g.drawImage(icon, x + layout.getIconX(), y + (h - icon.getHeight(null)) / 2, null);

        // Label (with subtle shadow)
        Color labelColor = config.getTabTextColor();
        if (!selected && t.getUnread() > 0) {
            long now = System.currentTimeMillis();
            int offset = (t.getKey().hashCode() & 0x7fffffff) % UNREAD_FLASH_PERIOD_MS;
            float phase = flashPhase(now, UNREAD_FLASH_PERIOD_MS, offset);
            labelColor = lerpColor(config.getTabUnreadPulseFromColor(), config.getTabUnreadPulseToColor(), phase);
        }
        g.setFont(fm.getFont());
        TextDrawUtil.drawTextWithShadow(g, t.getTitle(), x + layout.getLabelX(), y + TAB_PAD_Y + fm.getAscent(),
            labelColor, TAB_TEXT_SHADOW, 1, 0);

        final Rectangle close = layout.getClose();
        if (close != null && isCloseButtonShown(t, mouse)) {
            final Rectangle button = new Rectangle(x + close.x, y + close.y, close.width, close.height);
            drawCloseButton(g, button, mouse != null && t.getCloseBounds().contains(mouse));
        }
    }

    private boolean isCloseButtonShown(Tab t, @Nullable java.awt.Point mouse) {
        return config.getTabCloseButtonVisibility() != TabCloseButtonVisibility.ON_HOVER
            || mouse != null && tabsBarBounds.contains(mouse) && t.getBounds().contains(mouse);
    }

    private void drawCloseButton(Graphics2D g, Rectangle b, boolean hovered) {
        final Color color = config.getTabCloseButtonColor();
        g.setColor(hovered
            ? new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.min(255, color.getAlpha() + CLOSE_HOVER_ALPHA))
            : color);
        g.fillOval(b.x, b.y, b.width, b.height);

        // Pure strokes are not snapped to the pixel grid, which would pull the X off center
        final Stroke oldStroke = g.getStroke();
        final Object oldControl = g.getRenderingHint(RenderingHints.KEY_STROKE_CONTROL);
        g.setStroke(CLOSE_STROKE);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        final double cx = b.getCenterX();
        final double cy = b.getCenterY();
        final double arm = b.width * CLOSE_ARM;
        g.setColor(config.getTabCloseButtonTextColor());
        g.draw(new Line2D.Double(cx - arm, cy - arm, cx + arm, cy + arm));
        g.draw(new Line2D.Double(cx - arm, cy + arm, cx + arm, cy - arm));

        g.setStroke(oldStroke);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
            oldControl != null ? oldControl : RenderingHints.VALUE_STROKE_DEFAULT);
    }

    /** The clickable area: a little larger than the button, but never past its tab. */
    private void updateCloseBounds(Tab t, TabLayout layout) {
        final Rectangle close = layout.getClose();
        if (close == null)
            return;

        final Rectangle area = new Rectangle(close);
        area.translate(t.getBounds().x, t.getBounds().y);
        area.grow(CLOSE_HIT_PAD, CLOSE_HIT_PAD);
        t.setCloseBounds(area.intersection(t.getBounds()));
    }

    private void drawTabBadge(Graphics2D g, Tab t, TabLayout layout, Font font, int tabX, int tabY,
                              @Nullable java.awt.Point mouse) {
        final Rectangle badge = layout.getBadge();
        if (badge == null || layout.isShared() && isCloseButtonShown(t, mouse))
            return;

        final int x = tabX + badge.x;
        final int y = tabY + badge.y;
        g.setColor(config.getTabNotificationColor());
        g.fillRoundRect(x, y, badge.width, badge.height, badge.height, badge.height);

        if (config.getTabNotificationStyle() == TabNotificationStyle.DOT)
            return;

        // Centered by the digits themselves: font metrics leave room for tails digits don't have
        final String text = String.valueOf(t.getUnread());
        final Rectangle2D ink = font.createGlyphVector(g.getFontRenderContext(), text).getVisualBounds();
        g.setFont(font);
        g.setColor(config.getTabNotificationTextColor());
        g.drawString(text,
            (int) Math.round(x + badge.width / 2.0 - ink.getCenterX()),
            (int) Math.round(y + badge.height / 2.0 - ink.getCenterY()));
    }

    @SuppressWarnings({"SameParameterValue", "UnnecessaryLocalVariable"})
    private void drawInputBox(
        Graphics2D g,
        FontMetrics fm,
        int left,
        int top,
        int innerW,
        int inputHeight,
        int inputPadX,
        int inputPadY,
        int marginY)
    {
        final int inputX = left;
        final int inputY = top + marginY;
        final int inputW = innerW;
        final int inputInnerLeft = inputX + inputPadX;
        int inputInnerRight = inputX + inputW - inputPadX;

        inputBounds.setBounds(inputX, inputY, inputW, inputHeight);

        // Box
        g.setColor(config.getInputBackgroundColor());
        g.fillRoundRect(inputX, inputY, inputW, inputHeight, 8, 8);
        g.setColor(config.getInputBorderColor());
        g.drawRoundRect(inputX, inputY, inputW, inputHeight, 8, 8);

        // Draw filter button if applicable
        if (shouldShowFilterButton()) {
            final int filterBtnSize = inputHeight - 8;
            final int filterBtnX = inputX + inputW - inputPadX - filterBtnSize;
            final int filterBtnY = inputY + (inputHeight - filterBtnSize) / 2;
            filterButtonBounds.setBounds(filterBtnX, filterBtnY, filterBtnSize, filterBtnSize);
            drawFilterButton(g, filterBtnX, filterBtnY, filterBtnSize);
            // Reduce input text width to make room for button
            inputInnerRight = filterBtnX - 4;
        } else {
            filterButtonBounds.setBounds(0, 0, 0, 0);
        }

        // Draw report button left of the filter button (or right edge if no filter)
        boolean showReportBtn = mainConfig.featureRedesign_ShowReportButton();
        boolean showTimerOnly = !showReportBtn && mainConfig.featureRedesign_ShowSessionTimer() && loginTime != null;
        if (showReportBtn || showTimerOnly) {
            int reportFontSize = config.getReportButtonFontSize();
            FontMetrics rfm;
            java.awt.Font oldFont = null;
            if (reportFontSize > 0) {
                oldFont = g.getFont();
                g.setFont(oldFont.deriveFont((float) reportFontSize));
                rfm = g.getFontMetrics();
            } else {
                rfm = fm;
            }

            String reportText = getReportButtonText();
            int reportTextW = rfm.stringWidth(reportText);
            int timerW = rfm.stringWidth("0:00:00");
            int minTextW = Math.max(reportTextW, timerW);
            int reportBtnH = inputHeight - 8;
            int reportBtnW = minTextW + 6;
            int reportBtnX = inputInnerRight - reportBtnW;
            int reportBtnY = inputY + (inputHeight - reportBtnH) / 2;

            if (showReportBtn) {
                g.setColor(config.getReportButtonColor());
                g.fillRoundRect(reportBtnX, reportBtnY, reportBtnW, reportBtnH, 4, 4);
                reportButtonBounds.setBounds(reportBtnX, reportBtnY, reportBtnW, reportBtnH);
            } else {
                reportButtonBounds.setBounds(0, 0, 0, 0);
            }

            g.setColor(config.getReportButtonTextColor());
            int reportBaseline = reportBtnY + (reportBtnH - rfm.getHeight()) / 2 + rfm.getAscent();
            int textX = reportBtnX + (reportBtnW - reportTextW) / 2;
            g.drawString(reportText, textX, reportBaseline);
            inputInnerRight = reportBtnX - 4;

            if (oldFont != null) {
                g.setFont(oldFont);
            }
        } else {
            reportButtonBounds.setBounds(0, 0, 0, 0);
        }
        filterInputInnerRight = inputInnerRight;

        // Prefix
        String prefix = getPlayerPrefix();
        int prefixW = fm.stringWidth(prefix);
        int baseline = inputY + inputPadY + fm.getAscent();

        // caret layout + horizontal scroll
        int caretPx = fm.stringWidth(inputBuf.substring(0, Math.min(caret, inputBuf.length())));
        int leftLimit = inputInnerLeft + prefixW;
        int rightLimit = inputInnerRight;
        // Back to the start of the text once there is room for it, such as in a wider chat
        inputScrollPx = Math.min(inputScrollPx, Math.max(0, fm.stringWidth(inputBuf.toString()) - (rightLimit - leftLimit)));

        int caretScreenX = leftLimit + caretPx - inputScrollPx;
        if (caretScreenX > rightLimit) {
            inputScrollPx += (caretScreenX - rightLimit);
            caretScreenX = rightLimit;
        } else if (caretScreenX < leftLimit) {
            inputScrollPx -= (leftLimit - caretScreenX);
            caretScreenX = leftLimit;
        }
        if (inputScrollPx < 0) inputScrollPx = 0;

        if (hasSelection()) {
            int selL = Math.min(selStart, selEnd);
            int selR = Math.max(selStart, selEnd);

            int selStartX = inputInnerLeft + prefixW + fm.stringWidth(inputBuf.substring(0, selL)) - inputScrollPx;
            int selEndX   = inputInnerLeft + prefixW + fm.stringWidth(inputBuf.substring(0, selR)) - inputScrollPx;

            int sx = Math.max(selStartX, leftLimit);
            int ex = Math.min(selEndX, rightLimit);

            if (ex > sx) {
                g.setColor(INPUT_SELECTION_BG);
                int caretTop = baseline - fm.getAscent();
                int caretBottom = baseline + fm.getDescent();
                g.fillRect(sx, caretTop, ex - sx, caretBottom - caretTop);
            }
        }

        // Prefix + input text (with shadow)
        String inputText = visibleInputText(fm, inputInnerRight - (inputInnerLeft + prefixW), inputScrollPx);
        TextDrawUtil.drawTextWithShadow(g, prefix, inputInnerLeft, baseline,
            getInputPrefixColor(), config.getInputShadowColor(), 1, 0);
        TextDrawUtil.drawTextWithShadow(g, inputText, inputInnerLeft + prefixW, baseline,
            getInputTextColor(), config.getInputShadowColor(), 1, 0);

        // Caret
        long now = System.currentTimeMillis();
        if (now - lastBlinkMs > 500) { caretOn = !caretOn; lastBlinkMs = now; }
        if (inputFocused && caretOn && !hasSelection()) {
            g.setColor(config.getInputCaretColor());
            int caretTop = baseline - fm.getAscent();
            int caretBottom = baseline + fm.getDescent();
            g.fillRect(caretScreenX, caretTop, 1, caretBottom - caretTop);
        }
    }

    private boolean shouldShowFilterButton() {
        // Show filter button only if the current container has filtering enabled
        return messageContainer != null && messageContainer.isApplyChannelFilters();
    }

    private String getReportButtonText() {
        final Instant login = loginTime;
        if (mainConfig.featureRedesign_ShowSessionTimer() && login != null) {
            // Drawn every frame but only changes once a second
            long elapsed = Math.max(0, (System.currentTimeMillis() - login.toEpochMilli()) / 1000);
            if (elapsed != sessionTimerSeconds) {
                sessionTimerSeconds = elapsed;
                long h = elapsed / 3600;
                long m = (elapsed % 3600) / 60;
                long s = elapsed % 60;
                if (h > 0)
                    sessionTimerText = String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
                else if (m > 0)
                    sessionTimerText = String.format(Locale.ROOT, "%d:%02d", m, s);
                else
                    sessionTimerText = String.format(Locale.ROOT, "%ds", s);
            }
            return sessionTimerText;
        }
        return "Report";
    }

    private void drawFilterButton(Graphics2D g, int x, int y, int size) {
        // Draw filter icon with configured tint color
        BufferedImage filterIcon = imageService.getFilterIcon();
        Color iconColor = config.getFilterButtonColor();

        if (filterIcon != null) {
            int iconSize = size - 4;
            int iconX = x + (size - iconSize) / 2;
            int iconY = y + (size - iconSize) / 2;

            // Apply color tint to icon
            BufferedImage tintedIcon = getTintedFilterIcon(filterIcon, iconColor);
            g.drawImage(tintedIcon, iconX, iconY, iconSize, iconSize, null);
        } else {
            // Fallback: draw a simple filter symbol
            g.setColor(iconColor);
            int cx = x + size / 2;
            int cy = y + size / 2;
            g.drawLine(cx - 3, cy - 2, cx + 3, cy - 2);
            g.drawLine(cx - 2, cy, cx + 2, cy);
            g.drawLine(cx - 1, cy + 2, cx + 1, cy + 2);
        }

        // Draw indicator dot only when a filtered message was received
        long now = System.currentTimeMillis();
        boolean isFlashing = now < filterFlashUntilMs;

        if (isFlashing) {
            // Fade in/out using sine wave (smoother than abrupt on/off)
            long elapsed = FILTER_FLASH_DURATION_MS - (filterFlashUntilMs - now);
            double phase = (elapsed * 0.006); // ~166ms per cycle
            float alpha = (float) ((Math.sin(phase) + 1) / 2); // 0 to 1

            g.setColor(new Color(255, 50, 50, (int)(alpha * 255)));
            g.fillOval(x + size - 5, y + 1, 5, 5);
        }
    }

    private BufferedImage getTintedFilterIcon(BufferedImage src, Color tint) {
        if (tintedFilterIcon == null || tintedFilterIconSource != src || !Objects.equals(tint, tintedFilterIconColor)) {
            tintedFilterIcon = tintImage(src, tint);
            tintedFilterIconSource = src;
            tintedFilterIconColor = tint;
        }
        return tintedFilterIcon;
    }

    private BufferedImage tintImage(BufferedImage src, Color tint) {
        BufferedImage result = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                int pixel = src.getRGB(x, y);
                int alpha = ((pixel >> 24) & 0xFF) * tint.getAlpha() / 255;
                if (alpha > 0) {
                    result.setRGB(x, y, (alpha << 24) | (tint.getRed() << 16) | (tint.getGreen() << 8) | tint.getBlue());
                }
            }
        }
        return result;
    }

    private void drawFilterDropdown(Graphics2D g, FontMetrics fm, int left, int inputY, int inputHeight, Rectangle viewport) {
        if (filterDropdown == null || !filterDropdown.isVisible()) {
            return;
        }

        filterDropdown.draw(g, fm,
            filterButtonBounds.x, filterButtonBounds.y,
            filterButtonBounds.width, filterButtonBounds.height,
            viewport.y, viewport.y + viewport.height,
            config.getFilterPopupBackgroundColor(),
            config.getFilterPopupBorderColor(),
            config.getFilterPopupTextColor(),
            config.getFilterPopupCheckboxColor(),
            config.getFilterPopupCheckmarkColor());
    }

    private void initFilterDropdown() {
        if (filterDropdown == null) {
            filterDropdown = new Dropdown<>();
        }
        filterDropdown.getItems().clear();
        for (ChannelFilterType type : ChannelFilterType.values()) {
            filterDropdown.getItems().add(new DropdownItem<>(type, type.getDisplayName(), channelFilterState.isEnabled(type)));
        }
    }

    private @Nullable String selectPrivateContainer(String targetName) {
        if (StringUtil.isNullOrEmpty(targetName)) {
            log.warn("Attempted to select private container with null or empty target name");
            return null;
        }

        if (targetName.startsWith("private_")) {
            log.warn("Attempted to select private container with contained name starting with 'private_'");
        }

        String tabKey = "private_" + targetName;
        // Create a new tab for this private chat
        if (!tabsByKey.containsKey(tabKey)) {
            Tab tab = createPrivateTab(tabKey, targetName);
            addTab(tab);
        }

        // Use openPrivateMessageContainer to ensure existing messages are copied
        MessageContainer privateContainer = openPrivateMessageContainer(targetName);

        if (messageContainer != null) {
            messageContainer.setHidden(true);
        }

        messageContainer = privateContainer;
        if (messageContainer == null) {
            log.warn("Failed to get or create private message container for target: {}", targetName);
            return null;
        }

        messageContainer.setHidden(false);
        messageContainer.setAlpha(1f);
        return tabKey;
    }

    private Tab createPrivateTab(String key, String targetName) {
        Tab tab = new Tab(key, targetName, true);
        return tab;
    }

    private void selectMessageContainer(ChatMode chatMode) {
        MessageContainer container = messageContainers.get(chatMode.name());
        if (container == null) {
            log.debug("No message container found for chat mode: {}", chatMode);
            return;
        }

        if (messageContainer == container) {
            log.debug("Already selected message container for chat mode: {}", chatMode);
            return;
        }

        if (messageContainer != null) {
            messageContainer.setHidden(true);
        }

        messageContainer = container;
        messageContainer.setHidden(false);
        messageContainer.setAlpha(1f);
    }

    public void refreshTabs() {
        tabsScrollPx = 0;
        allTabFallbackAttempted = false;

        boolean isAutoClosePm = config.isAutoClosePrivateTab();

        int i = -1;
        Map<ChatMode, Integer> orderMap = new HashMap<>();
        for (Tab tab : tabOrder) {
            suggestedOrder.put(tab.getKey(), ++i);
            if (tab.isPrivate())
                continue;
            try {
                orderMap.put(ChatMode.valueOf(tab.getKey()), i);
                suggestedOrder.put(tab.getKey(), i);
            } catch (Exception ignore) {
                log.debug("Ignoring tab {} because it is unknown", tab);
            }
        }

        // Remove only the mode tabs that went away so the active tab, the input focus
        // and a peek source on a surviving tab are left alone.
        // Skip PRIVATE (handled separately) and PUBLIC (now using ALL_TAB_KEY)
        Set<ChatMode> previousModes = EnumSet.copyOf(availableChatModes);
        recomputeAvailableModes();
        previousModes.forEach((mode) -> {
            if (mode == ChatMode.PRIVATE || mode == ChatMode.PUBLIC || availableChatModes.contains(mode)) return;
            removeTab(mode);
        });

        // Always add "All" tab first (replaces Public, receives all messages)
        if (!tabsByKey.containsKey(ALL_TAB_KEY)) {
            Tab allTab = new Tab(ALL_TAB_KEY, "All", false);
            addTab(allTab, 0);
        }

        // Add other mode tabs (Clan, Friends Chat, etc.)
        for (ChatMode mode : availableChatModes) {
            if (mode == ChatMode.PRIVATE || mode == ChatMode.PUBLIC) continue;

            String tabKey = tabKey(mode);
            if (!tabsByKey.containsKey(tabKey)) {
                String tabName = defaultTabNames.getOrDefault(mode, mode.name());
                int index = orderMap.getOrDefault(mode, -1);
                addTab(new Tab(tabKey, tabName, false), index != -1
                    ? index
                    : suggestedOrder.getOrDefault(mode.name(), -1));
            }
        }

        // Select "All" tab if no tab is active or current tab was removed
        if (activeTab == null || !tabsByKey.containsKey(activeTab.getKey())) {
            selectTabByKey(ALL_TAB_KEY);
        }

        selectPendingDefaultTab();

        // Handle Game tab (read-only, static)
        if (config.isGameTabEnabled()) {
            if (!tabsByKey.containsKey(GAME_TAB_KEY)) {
                Tab gameTab = new Tab(GAME_TAB_KEY, "Game", false);
                gameTab.setReadOnly(true);
                addTab(gameTab);
            }
        } else {
            if (tabsByKey.containsKey(GAME_TAB_KEY)) {
                removeTab(GAME_TAB_KEY, false);
            }
        }

        // Handle Trade tab (read-only, static)
        if (config.isTradeTabEnabled()) {
            if (!tabsByKey.containsKey(TRADE_TAB_KEY)) {
                Tab tradeTab = new Tab(TRADE_TAB_KEY, "Trade", false);
                tradeTab.setReadOnly(true);
                addTab(tradeTab);
            }
        } else {
            if (tabsByKey.containsKey(TRADE_TAB_KEY)) {
                removeTab(TRADE_TAB_KEY, false);
            }
        }
    }

    private int removeTab(Tab t) {
        return removeTab(t, true);
    }

    private int removeTab(Tab t, boolean keepContainer) {
        if (t == null) {
            log.warn("Attempted to remove null tab");
            return -1;
        }

        if (t.isPrivate()) {
            return removePrivateTab(t.getKey(), keepContainer);
        } else {
            return removeTab(t.getKey(), keepContainer);
        }
    }

    public int removePrivateTab(String targetName) {
        return removePrivateTab(targetName, true);
    }

    public int removePrivateTab(String targetName, boolean keepContainer) {
        if (StringUtil.isNullOrEmpty(targetName)) {
            log.warn("Attempted to remove private tab with null or empty target name");
            return -1;
        }

        String key = targetName.startsWith("private_") ? targetName : "private_" + targetName;
        return removeTab(key, keepContainer);
    }

    public int removeTab(ChatMode chatMode) {
        if (chatMode == ChatMode.PRIVATE) {
            log.warn("Attempted to remove tab for private chat mode, use removePrivateTab instead");
            return -1;
        }

        String key = tabKey(chatMode);
        if (StringUtil.isNullOrEmpty(key)) {
            log.warn("Attempted to remove tab with null or empty key for chat mode: {}", chatMode);
            return -1;
        }

        return removeTab(key, true);
    }

    public int removeTab(String key) {
        return removeTab(key, true);
    }

    public int removeTab(String key, boolean keepContainer) {
        if (StringUtil.isNullOrEmpty(key)) {
            log.warn("Attempted to remove tab with null or empty key");
            return -1;
        }

        // Post TabClosedEvent before removing so listeners can react
        eventBus.post(new TabClosedEvent(key));

        int tabIndex = -1;
        Tab nextTab = null;
        Tab tab = tabsByKey.remove(key);
        // Only closing the shown tab moves the selection; closing one in the background
        // leaves the player on the tab they are reading
        boolean wasShown = tab != null && tab.equals(activeTab);
        if (tab != null) {
            tabIndex = tabOrder.indexOf(tab);
            if (tabIndex >= 0 && tabIndex < tabOrder.size() - 1) {
                nextTab = tabOrder.get(tabIndex + 1);
            } else if (tabIndex > 0) {
                nextTab = tabOrder.get(tabIndex - 1);
            }
            tabOrder.remove(tab);
        } else {
            log.warn("Attempted to remove non-existing tab for key {}", key);
        }

        Map<String, MessageContainer> containers = null;
        String containerKey = key;

        if (key.startsWith("private_")) {
            containers = privateContainers;
            containerKey = key.substring("private_".length());
        } else {
            containers = messageContainers;
        }

        if (containers != null) {
            if (!keepContainer) {
                MessageContainer container = containers.remove(containerKey);
                if (container != null) {
                    container.shutDown();
                    sweepContainers = null;
                } else {
                    log.warn("Attempted to remove non-existing container for key: {}", containerKey);
                }
            }
        }

        if (wasShown && nextTab != null) {
            selectTab(nextTab);
        }

        return tabIndex;
    }

    public void recomputeAvailableModes() {
        availableChatModes = computeAvailableModes();
    }

    /**
     * Rebuilds the channel tabs only when the joined channels differ from the current tabs.
     * Use for events that can fire without a real join or leave (e.g. friends chat resyncs),
     * since a full refresh rebuilds the channel tabs and would move a player off the channel tab
     * they are reading.
     */
    public void refreshTabsIfModesChanged() {
        if (!computeAvailableModes().equals(availableChatModes))
            refreshTabs();
    }

    private EnumSet<ChatMode> computeAvailableModes() {
        EnumSet<ChatMode> set = EnumSet.of(ChatMode.PUBLIC); // always if logged in

        FriendsChatManager friendsChatManager = client.getFriendsChatManager();
        if (friendsChatManager != null && friendsChatManager.getName() != null) {
            set.add(ChatMode.FRIENDS_CHAT);
        }

        if (client.getClanChannel() != null)
            set.add(ChatMode.CLAN_MAIN);
        if (client.getGuestClanChannel() != null)
            set.add(ChatMode.CLAN_GUEST);
        if (client.getClanChannel(ClanID.GROUP_IRONMAN) != null)
            set.add(ChatMode.CLAN_GIM);

        return set;
    }

    private void addTab(Tab t) {
        addTab(t, -1);
    }

    private void addTab(Tab t, int index) {
        if (index < 0 || index >= tabOrder.size()) {
            tabOrder.add(t);
        } else {
            // Insert at the specified index
            tabOrder.add(index, t);
        }

        // Apply muted state from config
        if (config != null && config.isTabMuted(t.getKey())) {
            t.setMuted(true);
        }

        try {
            tabsByKey.put(t.getKey(), t);
        } catch (Exception e) {
            log.error("Failed to add tab for key '{}': {}", t.getKey(), e.getMessage());
        }
    }

    public void selectTabByKey(String key) {
        Tab t = tabsByKey.get(key);
        if (t == null) {
            log.warn("Attempted to select non-existing tab with key: {}", key);
            return;
        }

        t.setUnread(0);

        // Handle "All" tab
        if (ALL_TAB_KEY.equals(key)) {
            selectAllContainer();
            channelFilterState.setCurrentChatMode(null); // Global filter for All tab
        } else if (GAME_TAB_KEY.equals(key)) {
            selectGameContainer();
            channelFilterState.setCurrentChatMode(null);
        } else if (TRADE_TAB_KEY.equals(key)) {
            selectTradeContainer();
            channelFilterState.setCurrentChatMode(null);
        } else if (t.isPrivate()) {
            selectPrivateContainer(t.getTargetName());
            // Private tabs don't use channel filters, keep current mode
        } else {
            ChatMode mode = ChatMode.valueOf(key);
            selectMessageContainer(mode);
            channelFilterState.setCurrentChatMode(mode);
        }

        if (activeTab != null && activeTab.equals(t)) // already selected
            return;

        Tab lastActive = activeTab;
        activeTab = t;
        eventBus.post(new TabChangeEvent(activeTab, lastActive));

        if (messageContainer != null) {
            messageContainer.setUserScrolled(false);
            messageContainer.setScrollOffsetPx(Integer.MAX_VALUE);
            messageContainer.setAlpha(1f);
        }
        // Switching tabs leaves typing as it was; the input takes focus only when asked
    }

    private void selectAllContainer() {
        if (allContainer == null) {
            log.warn("All container is null");
            return;
        }

        if (messageContainer != null) {
            messageContainer.setHidden(true);
        }

        messageContainer = allContainer;
        messageContainer.setHidden(false);
        messageContainer.setAlpha(1f);
    }

    private void selectGameContainer() {
        if (gameContainer == null) {
            log.warn("Game container is null");
            return;
        }

        if (messageContainer != null) {
            messageContainer.setHidden(true);
        }

        messageContainer = gameContainer;
        messageContainer.setHidden(false);
        messageContainer.setAlpha(1f);
    }

    private void selectTradeContainer() {
        if (tradeContainer == null) {
            log.warn("Trade container is null");
            return;
        }

        if (messageContainer != null) {
            messageContainer.setHidden(true);
        }

        messageContainer = tradeContainer;
        messageContainer.setHidden(false);
        messageContainer.setAlpha(1f);
    }

    private @Nullable MessageContainer containerForTab(@Nullable Tab tab) {
        if (tab == null)
            return null;

        String key = tab.getKey();
        if (key == null)
            return null;

        if (ALL_TAB_KEY.equals(key))
            return allContainer;
        if (GAME_TAB_KEY.equals(key))
            return gameContainer;
        if (TRADE_TAB_KEY.equals(key))
            return tradeContainer;
        if (tab.isPrivate()) {
            String targetName = tab.getTargetName();
            // ConcurrentHashMap rejects null keys
            return targetName != null ? privateContainers.get(targetName) : null;
        }
        return messageContainers.get(key);
    }

    public Color getInputPrefixColor() {
        InputColorMode mode = config.getInputColorMode();
        if (mode != InputColorMode.PREFIX && mode != InputColorMode.BOTH)
            return config.getInputPrefixColor();

        Color prefixColor = getInputChannelColor();
        return prefixColor != null ? prefixColor : config.getInputPrefixColor();
    }

    public Color getInputTextColor() {
        InputColorMode mode = config.getInputColorMode();
        if (mode != InputColorMode.TEXT && mode != InputColorMode.BOTH)
            return config.getInputTextColor();

        // Same indicator as the prefix: the active tab's channel (the game routes channel prefixes)
        Color textColor = getInputChannelColor();
        return textColor != null ? textColor : config.getInputTextColor();
    }

    /** The active tab's chat color. The clan tabs share a container, so it can't tell them apart. */
    private @Nullable Color getInputChannelColor() {
        final MessageContainer container = messageContainer;
        return container != null ? container.getColor(getCurrentMode()) : null;
    }

    public boolean isTabSelected(Tab t) {
        return t.equals(activeTab);
    }

    public static String tabKey(ChatMode mode) {
        return mode.name();
    }

    @Subscribe
    public void onDialogOptionsOpenedEvent(DialogOptionsOpenedEvent e) {
        clientThread.invokeLater(() -> showLegacyChat());
    }

    @Subscribe
    public void onDialogOptionsClosedEvent(DialogOptionsClosedEvent e) {
        clientThread.invokeLater(() -> hideLegacyChat());
    }

    @Subscribe
    public void onChatToggleEvent(ChatToggleEvent e) {
        /*if (e.isHidden() != hidden) {
            setHidden(e.isHidden());
        }*/
    }

    @Subscribe
    public void onVarClientStrChanged(VarClientStrChanged e) {
        if (e.getIndex() == VarClientID.CHATINPUT && !syncingInput) {
            // keep the legacy chat input in sync, if the text matches it will be ignored
            setInputText(ClientUtil.getChatInputText(client), false);
        }
    }

    @Subscribe
    public void onClientTick(ClientTick tick) {
        // The player clicked into the world map search or another game input while typing in
        // the chat: the keys go there now. Only on the change, so a click back into the chat
        // input while that field stays open keeps working.
        boolean gameInput = ClientUtil.isGameInputFocused(client);
        if (gameInput && !gameInputFocused && inputFocused)
            releaseInputFocus();
        gameInputFocused = gameInput;

        gameChatBridge.syncPrivatePrompt(getPrivatePromptTarget());

        // While legacy chat is showing (bank search, GE search, dialogs, etc.) the
        // chatbox must stay at default size so the game's fixed-width children render
        // without overflowing. resetChatbox(true) in showLegacyChat sets that up; this
        // tick must not undo it.
        if (legacyShowing)
            return;
        resizeChatbox(desiredChatWidth, desiredChatHeight);
    }

    @Subscribe
    public void onScriptPostFired(ScriptPostFired e) {
        if (legacyShowing)
            return;
        switch (e.getScriptId()) {
            case ScriptID.BUILD_CHATBOX:
            case ScriptID.MESSAGE_LAYER_OPEN:
            case ScriptID.MESSAGE_LAYER_CLOSE:
            case ScriptID.CHAT_TEXT_INPUT_REBUILD:
                resizeChatbox(desiredChatWidth, desiredChatHeight);
                break;
        }
    }

    @Subscribe
    public void onMenuOpened(MenuOpened e) {
        if (!isEnabled() || hidden || messageContainer == null)
            return;

        Point mp = client.getMouseCanvasPosition();
        Point mouse = new Point(mp.getX(), mp.getY());

        // No chat menu entries when an interface covers the point the menu was opened on
        if (isPointOccluded(new java.awt.Point(mp.getX(), mp.getY())))
            return;

        Menu rootMenu = client.getMenu();

        if (messageContainer != null && messageContainer.hitAt(mouse)) {
            rootMenu.createMenuEntry(1)
                .setOption("Clear messages")
                .setType(MenuAction.RUNELITE)
                .onClick(me -> {
                    if (messageContainer != null)
                        messageContainer.clearMessages();
                });
        }

        RowHit hit = messageContainer != null ? messageContainer.rowAt(mouse) : null;
        if (hit != null) {
            final String rowText = buildPlainRowText(hit.getLine());
            // Spam corpus matches against the raw ChatMessage text (no timestamp / sender prefix),
            // so derive the message body from the duplicate key when available.
            final String spamKey = extractRawMessage(hit.getLine(), rowText);

            rootMenu.createMenuEntry(1)
                .setOption("Copy line")
                .setType(MenuAction.RUNELITE)
                .onClick(me -> copyToClipboardIfFree(rowText));

            // Only broadcast-capable lines can be combat achievement messages;
            // player-typed text (public/private/clan chat) must not trigger the entry
            final String taskName = COMBAT_TASK_BROADCAST_TYPES.contains(hit.getLine().getType())
                ? extractCombatTaskName(spamKey)
                : null;
            if (taskName != null) {
                rootMenu.createMenuEntry(1)
                    .setOption("Copy wiki link")
                    .setTarget(ColorUtil.wrapWithColorTag(taskName, Color.ORANGE))
                    .setType(MenuAction.RUNELITE)
                    .onClick(me -> copyLinkToClipboard("Wiki link",
                        WIKI_SEARCH_URL + URLEncoder.encode(taskName, StandardCharsets.UTF_8)));
            }

            if (hit.getLine().getType() == ChatMessageType.BROADCAST) {
                final String newspostUrl = resolveNewspostUrl(hit.getLine());
                if (newspostUrl != null) {
                    rootMenu.createMenuEntry(1)
                        .setOption("Copy newspost link")
                        .setType(MenuAction.RUNELITE)
                        .onClick(me -> copyLinkToClipboard("Newspost link", newspostUrl));
                }
            }

            // Spam filter menu options
            boolean isMarkedSpam = spamFilterService.isMarkedSpam(spamKey);
            boolean isMarkedHam = spamFilterService.isMarkedHam(spamKey);

            if (isMarkedSpam) {
                rootMenu.createMenuEntry(1)
                    .setOption("Unmark spam")
                    .setType(MenuAction.RUNELITE)
                    .onClick(me -> spamFilterService.removeFromSpam(spamKey));
            } else {
                rootMenu.createMenuEntry(1)
                    .setOption("Mark spam")
                    .setType(MenuAction.RUNELITE)
                    .onClick(me -> spamFilterService.markSpam(spamKey));
            }

            // Ham (whitelist override) only matters when there's an existing spam classification
            // to override or an existing ham entry to remove. Hide otherwise — the menu would
            // imply functionality that doesn't apply unless the user runs SpamFilterPlugin too.
            if (isMarkedHam) {
                rootMenu.createMenuEntry(1)
                    .setOption("Unmark not spam")
                    .setType(MenuAction.RUNELITE)
                    .onClick(me -> spamFilterService.removeFromHam(spamKey));
            } else if (isMarkedSpam) {
                rootMenu.createMenuEntry(1)
                    .setOption("Mark not spam")
                    .setType(MenuAction.RUNELITE)
                    .onClick(me -> spamFilterService.markHam(spamKey));
            }

            String targetName = hit.getTargetName();
            if (targetName != null && !targetName.isBlank() && !targetName.equals(getLocalPlayerName())) {
                // Shown under Message (entries inserted at the same index stack upwards).
                // Friend and ignore are left to the game: adding menu entries that send
                // actions to the server is not allowed on the Plugin Hub
                if (ChatUtil.isPlayerChatMessage(hit.getLine().getType())) {
                    rootMenu.createMenuEntry(2)
                        .setOption("Copy name")
                        .setTarget(ColorUtil.wrapWithColorTag(targetName, Color.WHITE))
                        .setType(MenuAction.RUNELITE)
                        .onClick(me -> copyToClipboardIfFree(Text.sanitize(targetName)));
                }

                rootMenu.createMenuEntry(2)
                    .setOption("Message " + ColorUtil.wrapWithColorTag(targetName, Color.ORANGE))
                    .setType(MenuAction.RUNELITE)
                    .onClick(me -> {
                        setHidden(false);
                        selectPrivateTab(targetName);
                        focusInput();
                    });
            }
        }

        // Tab bar menu
        Tab hovered = tabAt(mouse);
        if (hovered != null) {
            MenuEntry parent = client.getMenu().createMenuEntry(1)
                .setOption("Tab:")
                .setTarget(hovered.getTitle())
                .setType(MenuAction.RUNELITE);

            Menu sub = parent.createSubMenu();

            int index = 0;
            if (hovered.isCloseable()) {
                sub.createMenuEntry(index++)
                    .setOption("Close")
                    .setType(MenuAction.RUNELITE)
                    .onClick(me -> removeTab(hovered));
            }

            sub.createMenuEntry(index++)
                .setOption("Clear messages")
                .setType(MenuAction.RUNELITE)
                .onClick(me -> {
                    MessageContainer container = containerForTab(hovered);
                    if (container != null)
                        container.clearMessages();
                });

            sub.createMenuEntry(index++)
                .setOption("Move left")
                .setType(MenuAction.RUNELITE)
                .onClick(me -> moveTab(hovered, -1));

            sub.createMenuEntry(index++)
                .setOption("Move right")
                .setType(MenuAction.RUNELITE)
                .onClick(me -> moveTab(hovered, +1));

            sub.createMenuEntry(index++)
                .setOption("Mark all as read")
                .setType(MenuAction.RUNELITE)
                .onClick(me -> hovered.setUnread(0));

            sub.createMenuEntry(index++)
                .setOption(hovered.isMuted() ? "Unmute notifications" : "Mute notifications")
                .setType(MenuAction.RUNELITE)
                .onClick(me -> {
                    boolean newMuted = !hovered.isMuted();
                    hovered.setMuted(newMuted);
                    config.setTabMuted(hovered.getKey(), newMuted);
                });

            sub.createMenuEntry(index++)
                .setOption("Set as peek source")
                .setType(MenuAction.RUNELITE)
                .onClick(me -> eventBus.post(new SetPeekSourceEvent(hovered.getKey())));

            // Vanilla Game-tab filter mode (mirrors the OSRS chatbox dropdown: the game's
            // setting is a single bit, so On and Filtered are its only modes). The varbit is
            // server-synced at login but vanilla writes it client-only mid-session, so a direct
            // setVarbit on the client thread reproduces the in-game tab click.
            if (GAME_TAB_KEY.equals(hovered.getKey())) {
                int currentMode = client.getVarbitValue(VarbitID.GAME_FILTER);
                // Flat entries (RuneLite's mini-menu doesn't support 3-deep submenus reliably).
                index = addGameFilterOption(sub, 0, "Filter: On", currentMode, index);
                index = addGameFilterOption(sub, 1, "Filter: Filtered", currentMode, index);
            }
        }

        eventBus.post(new ChatMenuOpenedEvent());
    }

    @Subscribe
    public void onChatPrivateMessageSentEvent(ChatPrivateMessageSentEvent e) {
        // In single chat mode with PM tabs disabled, close the PM tab after sending
        // This allows the user to send a PM and return to the All chat view
        if (!config.isAutoClosePrivateTab()) {
            return;
        }

        // Close the PM tab for the target, regardless of whether it's active
        String targetName = e.getTargetName();
        if (isPrivateTabOpen(targetName)) {
            removePrivateTab(targetName, false);
            selectTabByKey(ALL_TAB_KEY);
        }
    }

    private String getLocalPlayerName() {
        Player lp = client.getLocalPlayer();
        return lp != null && lp.getName() != null ? Text.removeTags(lp.getName()) : "Player";
    }

    public void inputTick() {
        if (inputFocused) {
            long now = System.currentTimeMillis();
            if (now - lastBlinkMs > 500) {
                caretOn = !caretOn;
                lastBlinkMs = now;
            }
        }
    }

    /**
     * Where a dragged tab drops: the index, among the other tabs, of the slot whose left edge
     * is nearest to the dragged tab's. Slot 0 starts at 0 and each other tab moves the next
     * one along by its width plus the gap, so the dragged tab takes a neighbour's place once
     * it has covered half of that neighbour. Depends on nothing drawn, so it cannot flicker.
     */
    static int dropIndex(int[] otherWidths, int gap, int dragLeft) {
        int best = 0;
        int bestDistance = Math.abs(dragLeft);
        int slot = 0;
        for (int i = 0; i < otherWidths.length; i++) {
            slot += otherWidths[i] + gap;
            int distance = Math.abs(dragLeft - slot);
            if (distance >= bestDistance)
                break; // slots only move further away from here
            best = i + 1;
            bestDistance = distance;
        }
        return best;
    }

    /**
     * The share of the distance to its slot a tab covers this frame: frame-rate independent
     * easing, 1 (no slide) for the first frame or after the bar went undrawn for a while.
     */
    private float tabSlideFollow() {
        long now = System.nanoTime();
        long last = lastTabBarFrameNanos;
        lastTabBarFrameNanos = now;
        return slideFollow(last == 0 ? -1 : (now - last) / 1_000_000f);
    }

    static float slideFollow(float frameGapMs) {
        if (frameGapMs < 0 || frameGapMs > TAB_SLIDE_MAX_FRAME_GAP_MS)
            return 1f;
        return 1f - (float) Math.exp(-frameGapMs / TAB_SLIDE_TAU_MS);
    }

    private String visibleInputText(FontMetrics fm, int availWidth, int scrollPx) {
        String full = inputBuf.toString();
        if (full.isEmpty())
            return "";
        int start = 0, acc = 0;
        while (start < full.length()) {
            int w = fm.charWidth(full.charAt(start));
            if (acc + w > scrollPx)
                break;
            acc += w; start++;
        }
        int end = start, used = 0;
        while (end < full.length()) {
            int w = fm.charWidth(full.charAt(end));
            if (used + w > availWidth)
                break;
            used += w; end++;
        }
        return full.substring(start, end);
    }

    private boolean commitReorder(Tab tab, int filteredIndex) {
        int old = tabOrder.indexOf(tab);
        if (old < 0)
            return false;

        // Remove the dragged tab first, then insert at filtered index (list w/o tab)
        tabOrder.remove(old);
        filteredIndex = MathUtil.clamp(filteredIndex, 0, tabOrder.size());
        tabOrder.add(filteredIndex, tab);
        return filteredIndex != old;
    }

    private String getPlayerPrefix() {
        // RSN Hider rewrites the legacy input widget but skips it while hidden,
        // so mirror its custom name here to avoid leaking the real name
        String customRsnPrefix = rsnHiderService.getCustomRsnPrefix();
        if (customRsnPrefix != null)
            return customRsnPrefix;

        // RSN Hider without a custom name substitutes a random alias we cannot
        // read, so fall back to a neutral masked prefix instead of the real name
        if (rsnHiderService.isPluginEnabled())
            return "Player: ";

        Player lp = client.getLocalPlayer();
        final String rawName = lp != null ? lp.getName() : null;
        if (rawName == null)
            return "Player: ";

        // Drawn every frame; stripping tags is a regex pass. The prefix is written first
        // so a thread that sees the new name also sees its prefix
        if (!rawName.equals(playerPrefixName)) {
            playerPrefix = Text.removeTags(rawName) + ": ";
            playerPrefixName = rawName;
        }
        return playerPrefix;
    }

    public void setHidden(boolean hidden) {
        if (this.hidden == hidden)
            return; // no change

        if (!hidden && legacyShowing) {
            log.debug("Attempted to show ModernChat while legacy chat is showing");
            return;
        }

        if (!hidden && ClientUtil.isSystemWidgetActive(client)) {
            log.debug("Attempted to show ModernChat while a system widget is active");
            return;
        }

        this.hidden = hidden;

        // Showing never focuses the input by itself: the keys stay with the game until the
        // player asks to type (the toggle key, a click on the input), see focusInput()
        if (hidden) {
            unfocusInput();
            resizePanel.resetCursor();
            // Drop the cached viewport so the container's global mouse listener can't
            // hit-test against a stale rect while the overlay is hidden; render()
            // repopulates it when the overlay is shown again
            if (messageContainer != null)
                messageContainer.clearChatWidget();
        } else {
            // Any show settles what a dialog left behind (see hideLegacyChat)
            refocusAfterLegacy = false;
        }

        eventBus.post(new ModernChatVisibilityChangeEvent(!this.hidden));
    }

    public void focusInput() {
        if (hidden) return;

        setInputFocused(true);
        caret = inputBuf.length(); // place caret at end
        clearSelection();
    }

    public void unfocusInput() {
        setInputFocused(false);
        caretOn = false;
        lastBlinkMs = 0;
    }

    /**
     * Unfocuses the input after a click took focus away from it, inside the chat or out, and
     * tells listeners the player stopped typing so Key Remapping gives the camera keys back.
     */
    private void releaseInputFocus() {
        boolean wasFocused = inputFocused;
        unfocusInput();
        if (wasFocused)
            eventBus.post(new ChatToggleEvent(true));
    }

    /**
     * The other half of releaseInputFocus(): a click that focused the input tells listeners
     * the player is typing again, so Key Remapping stops turning the letters they type into
     * camera keys.
     */
    private void noteInputFocusTaken(boolean wasFocused) {
        if (!wasFocused && inputFocused)
            eventBus.post(new ChatToggleEvent(false));
    }

    private void setInputFocused(boolean focused) {
        if (inputFocused == focused)
            return;

        inputFocused = focused;
        applyLayer(); // focus drives the Front While Typing layer swap
    }

    public boolean isBehindInterfaces() {
        return getLayer() == OverlayLayer.UNDER_WIDGETS;
    }

    /**
     * Whether the given canvas point is covered by an interface (bank, GE, etc.) that
     * renders above the chat. Always false unless the chat is on the UNDER_WIDGETS layer.
     */
    public boolean isPointOccluded(java.awt.Point p) {
        return isBehindInterfaces() && widgetBucket.isPointCoveredByInterface(p);
    }

    private OverlayLayer getTargetLayer() {
        if (config == null || !config.isRenderBehindInterfaces())
            return OverlayLayer.ABOVE_WIDGETS;
        if (config.isFrontWhileTyping() && inputFocused)
            return OverlayLayer.ABOVE_WIDGETS;
        return OverlayLayer.UNDER_WIDGETS;
    }

    /**
     * Applies the target layer on the client thread (inline when already there). Callers
     * are AWT focus changes and config changes on the EDT, and the layer field is read by
     * the renderer, so the swap must not happen off-thread.
     */
    public void applyLayer() {
        clientThread.invoke(this::applyLayerNow);
    }

    private synchronized void applyLayerNow() {
        OverlayLayer target = getTargetLayer();
        if (getLayer() == target)
            return;

        // A layer change only takes effect when the overlay is re-registered
        boolean attached = overlayManager.remove(this);
        setLayer(target);
        if (attached)
            overlayManager.add(this);
    }

    public void registerMouseListener() {
        mouseManager.registerMouseListener(1, mouse);
        mouseManager.registerMouseWheelListener(mouse);
    }

    public void unregisterMouseListener() {
        mouseManager.unregisterMouseListener(mouse);
        mouseManager.unregisterMouseWheelListener(mouse);
    }

    public void registerKeyboardListener() {
        keyManager.registerKeyListener(keys);
    }

    public void unregisterKeyboardListener() {
        keyManager.unregisterKeyListener(keys);
    }

    public String getInputText() {
        return inputBuf.toString();
    }

    private boolean isCurrentTabReadOnly() {
        return activeTab != null && activeTab.isReadOnly();
    }

    private SubmitResult commitInput() {
        final String text = getInputText();
        SubmitResult result = SubmitResult.HANDLED;
        if (!text.trim().isEmpty()) {
            // No local player while hopping or loading: nothing can be sent, so keep the text
            Player player = client.getLocalPlayer();
            result = player != null
                ? messageService.submit(text, getCurrentMode(), getCurrentTarget(), this::restoreUnsentInput)
                : SubmitResult.RETAINED;

            if (result == SubmitResult.RETAINED)
                return result; // keep the text so the player can try again

            if (messageContainer != null) {
                messageContainer.setUserScrolled(false);
                messageContainer.setScrollOffsetPx(Integer.MAX_VALUE); // snap to bottom
            } else {
                log.warn("Attempted to send chat message to null message container, likely a bug");
            }
        }

        // A message handed to the game is loaded into the game's input when its key
        // script runs, so clearing ours here can't race the send
        inputBuf.setLength(0);
        caret = 0;
        inputScrollPx = 0;
        clearSelection(); // ensure selection cleared after send
        return result;
    }

    /**
     * Puts a message the game did not send back into the input.
     * Called on the client thread.
     *
     * @return whether the text is back in the input
     */
    private boolean restoreUnsentInput(String text) {
        if (!isEnabled())
            return false;
        // Never overwrite something the player has started typing since
        boolean restored = getInputText().isEmpty();
        if (restored)
            setInputText(text, true);
        if (hidden)
            setHidden(false);
        focusInput();
        return restored;
    }

    /**
     * The player whose private tab is being typed in, while Modern Chat owns the chat;
     * the game's private message prompt is held open for them so Enter can send.
     */
    private @Nullable String getPrivatePromptTarget() {
        if (!isEnabled() || hidden || !inputFocused || legacyShowing || !ChatUtil.LEGACY_CHAT_CONCEALED.get())
            return null;
        return getCurrentTarget();
    }

    public boolean submitInput(KeyEvent e) {
        if (!inputFocused) {
            // Enter on the shown chat starts typing. The toggle feature never sees this key
            // (it is consumed), so tell Key Remapping here whatever the toggle setting.
            focusInput();
            noteInputFocusTaken(false);
            e.consume();
            return false;
        }

        final SubmitResult result = commitInput();
        if (result == SubmitResult.RETAINED) {
            e.consume(); // keep the chat open with the unsent text
            return true;
        }

        if (!mainConfig.featureToggle_Enabled() || !mainConfig.featureToggle_AutoHideOnSend()) {
            unfocusInput();
            if (!mainConfig.featureToggle_Enabled()) {
                eventBus.post(new ChatToggleEvent(true));
            }
            // A handed-off message is sent by the game when this Enter press reaches it
            if (result == SubmitResult.PASS_TO_GAME)
                sendOnlyEnter = e;
            else
                e.consume();
        }

        return true;
    }

    /**
     * Whether this Enter press sent a message that must not also toggle the chat: it is let
     * through to the game, which sends the message, while Auto-hide on send is off.
     */
    public boolean isSendOnlyEnter(KeyEvent e) {
        return e != null && e == sendOnlyEnter;
    }

    public @Nullable String getCurrentTarget() {
        return activeTab != null && activeTab.isPrivate() ? activeTab.getTargetName() : null;
    }

    private int getCharacterLimit() {
        // Seems the limit is 80 for all chat modes, so I
        // will leave this here in case it changes in the future
        switch (getCurrentMode()) {
            case PUBLIC:
                return 80;
            case FRIENDS_CHAT:
            case CLAN_MAIN:
            case CLAN_GUEST:
                return 80;
            case CLAN_GIM:
                return 80;
            case PRIVATE:
                return 80;
            default:
                log.warn("Unknown chat mode: {}, using default character limit", getCurrentMode());
                return 80; // fallback limit
        }
    }

    public ChatMode getCurrentMode() {
        // Clan modes (CLAN_MAIN/GUEST/GIM) share a single MessageContainer, so the
        // container's stored mode is whichever initializer ran last. Derive from the
        // active tab key instead so we send to the clan channel the user is viewing.
        if (activeTab != null && !activeTab.isPrivate()) {
            String key = activeTab.getKey();
            if (!ALL_TAB_KEY.equals(key) && !GAME_TAB_KEY.equals(key) && !TRADE_TAB_KEY.equals(key)) {
                try {
                    return ChatMode.valueOf(key);
                } catch (IllegalArgumentException ignored) {
                    // Not a ChatMode-keyed tab; fall through.
                }
            }
        }
        return messageContainer != null ? messageContainer.getChatMode() : config.getDefaultChatMode();
    }

    public void addMessage(MessageLine line) {
        addMessage(
            line.getText(),
            line.getType(),
            line.getTimestamp(),
            line.getSenderName(),
            line.getReceiverName(),
            line.getPrefix(),
            line.getDuplicateKey(),
            line.isCollapsed(),
            line.getSenderIconId(),
            line);
    }

    public void addMessage(
        String line,
        ChatMessageType type,
        long timestamp,
        String senderName,
        String receiverName,
        String prefix
    ) {
        addMessage(line, type, timestamp, senderName, receiverName, prefix, null, false, -1, null);
    }

    public void addMessage(
        String line,
        ChatMessageType type,
        long timestamp,
        String senderName,
        String receiverName,
        String prefix,
        String duplicateKey,
        boolean collapsed,
        int senderIconId,
        @Nullable MessageLine source
    ) {
        ChatMode mode = ChatUtil.toChatMode(type);
        String targetName = type == ChatMessageType.PRIVATECHATOUT || type == ChatMessageType.FRIENDNOTIFICATION
            ? receiverName
            : senderName;

        // Check if message passes through filters (for unread badge suppression)
        ChannelFilterType filterType = channelFilterState.mapMessageTypeToFilter(type);
        boolean messagePassesFilters = filterType == null || channelFilterState.isEnabled(filterType);

        // If viewing All tab and message passes filters, user already saw it - suppress unread on other tabs
        boolean viewingAllTab = messageContainer == allContainer;
        boolean suppressOtherTabUnread = viewingAllTab && messagePassesFilters;

        // A private tab is a conversation waiting for a reply, so a message from that player
        // stays unread there until the tab is opened, even when All already showed the line.
        // Your own sends and friend login notices keep the All tab rule above.
        boolean incomingPrivate = type == ChatMessageType.PRIVATECHAT || type == ChatMessageType.MODPRIVATECHAT;
        boolean suppressPrivateTabUnread = suppressOtherTabUnread && !incomingPrivate;

        // Always push to All container first (receives all messages)
        if (allContainer != null) {
            allContainer.pushLine(line, type, timestamp, senderName, receiverName, targetName, prefix, duplicateKey, collapsed, source);
        }

        // Track if message was routed to any specific tab (to avoid double unread on All tab)
        // If user is viewing that tab, they've already "read" it there
        boolean routedToSpecificTab = false;

        // Route to Game tab if it's a game message and tab is enabled
        if (filterType == ChannelFilterType.GAME && config.isGameTabEnabled() && gameContainer != null) {
            gameContainer.pushLine(line, type, timestamp, senderName, receiverName, targetName, prefix, duplicateKey, collapsed, source);
            routedToSpecificTab = true;
            Tab gameTab = tabsByKey.get(GAME_TAB_KEY);
            if (gameTab != null && messageContainer != gameContainer && !suppressOtherTabUnread && !collapsed && gameTab.getUnread() < 99) {
                gameTab.incrementUnread();
            }
        }

        // Route to Trade tab if it's a trade message and tab is enabled
        if (filterType == ChannelFilterType.TRADE && config.isTradeTabEnabled() && tradeContainer != null) {
            tradeContainer.pushLine(line, type, timestamp, senderName, receiverName, targetName, prefix, duplicateKey, collapsed, source);
            routedToSpecificTab = true;
            Tab tradeTab = tabsByKey.get(TRADE_TAB_KEY);
            if (tradeTab != null && messageContainer != tradeContainer && !suppressOtherTabUnread && !collapsed && tradeTab.getUnread() < 99) {
                tradeTab.incrementUnread();
            }
        }

        // Route to mode-specific tab (Clan, Clan Guest, Clan GIM, Friends Chat)
        if (mode != ChatMode.PRIVATE && mode != ChatMode.PUBLIC) {
            MessageContainer modeContainer = messageContainers.get(mode.name());
            if (modeContainer != null) {
                modeContainer.pushLine(line, type, timestamp, senderName, receiverName, targetName, prefix, duplicateKey, collapsed, source);
                routedToSpecificTab = true;
                Tab modeTab = tabsByKey.get(tabKey(mode));
                if (modeTab != null && messageContainer != modeContainer && !suppressOtherTabUnread && !collapsed && modeTab.getUnread() < 99) {
                    modeTab.incrementUnread();
                }
            }
        }

        // Handle private messages
        if (mode == ChatMode.PRIVATE) {
            if (StringUtil.isNullOrEmpty(targetName) && !line.startsWith("Unable to send message ")) {
                log.warn("Attempted to add private message without a receiver name");
                return;
            }

            // Flash filter indicator if incoming PM is filtered and no tab will open for it
            if (type != ChatMessageType.PRIVATECHATOUT && type != ChatMessageType.FRIENDNOTIFICATION) {
                boolean isPrivateFiltered = !channelFilterState.isEnabled(ChannelFilterType.PRIVATE);
                boolean noTabWillOpen = !config.isOpenTabOnIncomingPM() && !isPrivateTabOpen(targetName);
                if (isPrivateFiltered && noTabWillOpen) {
                    filterFlashUntilMs = System.currentTimeMillis() + FILTER_FLASH_DURATION_MS;
                }
            }

            // Route to private tab if exists or should be created
            if (isPrivateTabOpen(targetName)) {
                String tabKey = "private_" + targetName;
                Tab pmTab = tabsByKey.get(tabKey);
                MessageContainer pmContainer = privateContainers.get(targetName);
                if (pmContainer != null) {
                    pmContainer.pushLine(line, type, timestamp, senderName, receiverName, targetName, prefix, duplicateKey, collapsed, source);
                    routedToSpecificTab = true;
                    // Update tab icon from incoming PM sender
                    if (pmTab != null && senderIconId >= 0 && type != ChatMessageType.PRIVATECHATOUT) {
                        pmTab.setIconId(senderIconId);
                    }
                    if (pmTab != null && messageContainer != pmContainer && !suppressPrivateTabUnread && !collapsed && pmTab.getUnread() < 99) {
                        pmTab.incrementUnread();
                    }
                }
            } else if (config.isOpenTabOnIncomingPM() && type != ChatMessageType.PRIVATECHATOUT && type != ChatMessageType.FRIENDNOTIFICATION) {
                // A new container copies this player's lines from All (openPrivateMessageContainer),
                // and All already holds this one, so pushing it as well would show it twice
                boolean copiedFromAll = allContainer != null && !privateContainers.containsKey(targetName);
                Pair<Tab, MessageContainer> pair = openTabForPrivateChat(targetName);
                if (pair != null) {
                    // Set tab icon from incoming PM sender
                    if (senderIconId >= 0) {
                        pair.getLeft().setIconId(senderIconId);
                    }
                    if (!copiedFromAll) {
                        pair.getRight().pushLine(line, type, timestamp, senderName, receiverName, targetName, prefix, duplicateKey, collapsed, source);
                    }
                    routedToSpecificTab = true;
                    if (messageContainer != pair.getRight() && !suppressPrivateTabUnread && !collapsed && pair.getLeft().getUnread() < 99) {
                        pair.getLeft().incrementUnread();
                    }
                }
            }
        }

        // Mark unread on All tab if:
        // - Message passes through filters (will actually be visible in All tab)
        // - Message didn't route to any other specific tab, OR is PUBLIC/SYSTEM type
        // - Message is not a collapsed duplicate update
        Tab allTab = tabsByKey.get(ALL_TAB_KEY);
        boolean isAllTabOnlyMessage = filterType == ChannelFilterType.PUBLIC || filterType == ChannelFilterType.SYSTEM;
        boolean shouldMarkAllUnread = messagePassesFilters && (!routedToSpecificTab || isAllTabOnlyMessage) && !collapsed;
        if (allTab != null && messageContainer != allContainer && shouldMarkAllUnread && allTab.getUnread() < 99) {
            allTab.incrementUnread();
        }
    }

    /**
     * Re-check tracked MessageNodes across all containers - including externally registered
     * ones such as the peek overlay - and rebuild lines other plugins edited after capture
     * (e.g. Chat Commands, issue #20). Each line holds its own node reference, so a sweep
     * is a handful of field reads per tracked line and needs no index of the chat buffers.
     * Both the redesign and peek features call this for the same events, so repeat calls
     * within one client cycle are no-ops; a node edit landing later in the same cycle is
     * caught by the next BUILD_CHATBOX sweep.
     */
    public void refreshTrackedLines() {
        int cycle = client.getGameCycle();
        if (cycle == lastSweepCycle)
            return;
        lastSweepCycle = cycle;

        // Own containers are not rendered while hidden or while legacy chat is showing;
        // they catch up on the first sweep after becoming visible again
        if (!hidden && !legacyShowing) {
            for (MessageContainer container : getSweepContainers()) {
                container.refreshTrackedLines();
            }
        }
        for (MessageContainer container : externalRefreshContainers) {
            container.refreshTrackedLines();
        }
    }

    /** Registers a container owned by another feature to be included in refresh sweeps. */
    public void registerRefreshContainer(MessageContainer container) {
        if (container != null && !externalRefreshContainers.contains(container))
            externalRefreshContainers.add(container);
    }

    public void unregisterRefreshContainer(MessageContainer container) {
        externalRefreshContainers.remove(container);
    }

    private List<MessageContainer> getSweepContainers() {
        List<MessageContainer> cached = sweepContainers;
        if (cached == null) {
            // De-dupe: the clan modes share one container instance
            Set<MessageContainer> set = new HashSet<>();
            if (allContainer != null)
                set.add(allContainer);
            if (gameContainer != null)
                set.add(gameContainer);
            if (tradeContainer != null)
                set.add(tradeContainer);
            set.addAll(messageContainers.values());
            set.addAll(privateContainers.values());
            cached = new ArrayList<>(set);
            sweepContainers = cached;
        }
        return cached;
    }

    public boolean isPrivateTabOpen(String targetName) {
        if (StringUtil.isNullOrEmpty(targetName)) {
            log.warn("Attempted to check private tab with null or empty target name");
            return false;
        }

        String tabKey = "private_" + targetName;
        return tabsByKey.containsKey(tabKey);
    }

    public Tab selectPrivateTab(String targetName) {
        if (StringUtil.isNullOrEmpty(targetName)) {
            log.warn("Attempted to select private tab with null or empty target name");
            return null;
        }

        Pair<Tab, MessageContainer> pair = openTabForPrivateChat(targetName);
        Tab tab = pair.getLeft();

        selectTab(tab);
        return tab;
    }

    private Tab getPrivateTab(String targetName) {
        if (StringUtil.isNullOrEmpty(targetName)) {
            log.warn("Attempted to get private tab with null or empty target name");
            return null;
        }

        String tabKey = "private_" + targetName;
        Tab tab = tabsByKey.get(tabKey);
        if (tab == null) {
            log.warn("No private tab found for target: {}", targetName);
        }
        return tab;
    }

    public void selectTab(Tab tab) {
        selectTabByKey(tab.getKey());
    }

    public Pair<Tab, MessageContainer> openTabForPrivateChat(String targetName) {
        if (StringUtil.isNullOrEmpty(targetName)) {
            log.warn("Attempted to open private chat tab with null or empty target name");
            return null;
        }

        Tab tab;
        String tabKey = "private_" + targetName;
        if (!tabsByKey.containsKey(tabKey)) {
            tab = createPrivateTab(tabKey, targetName);
            addTab(tab);

            if (config.isAutoSelectPrivateTab()) {
                selectTab(tab); // auto-select if configured
            }
        } else {
            tab = tabsByKey.get(tabKey);
        }

        // For private messages we need to create a container if it doesn't exist
        MessageContainer container = openPrivateMessageContainer(targetName);
        return Pair.of(tab, container);
    }

    private MessageContainer openPrivateMessageContainer(String targetName) {
        if (StringUtil.isNullOrEmpty(targetName)) {
            log.warn("Attempted to open private message container with null or empty target name");
            return null;
        }

        MessageContainer container = privateContainers.get(targetName);
        if (container == null) {
            container = messageContainerProvider.get();
            container.setPrivate(true);
            container.setCanShowDecider(containerCanShowDecider);
            container.setOcclusionGate(this::isPointOccluded);
            container.startUp(config.getMessageContainerConfig(), ChatMode.PRIVATE);
            privateContainers.put(targetName, container);
            sweepContainers = null;

            // Copy existing private messages for this target from the All container
            if (allContainer != null) {
                for (RichLine rl : allContainer.getLines()) {
                    if (ChatUtil.isPrivateMessage(rl.getType()) && targetName.equals(rl.getTargetName())) {
                        container.copyLine(rl);
                    }
                }
            }
        }
        return container;
    }

    private String buildPlainRowText(RichLine rl) {
        StringBuilder sb = new StringBuilder();
        for (TextSegment ts : rl.getSegs()) sb.append(ts.getText());
        return RichTextParser.toPlainText(sb.toString());
    }

    private int addGameFilterOption(Menu menu, int mode, String label, int currentMode, int index) {
        String display = mode == currentMode
            ? ColorUtil.wrapWithColorTag(label, Color.YELLOW)
            : label;
        menu.createMenuEntry(index)
            .setOption(display)
            .setType(MenuAction.RUNELITE)
            .onClick(me -> clientThread.invoke(() -> client.setVarbit(VarbitID.GAME_FILTER, mode)));
        return index + 1;
    }

    /**
     * Returns the raw message body of a row (no timestamp, prefix, or sender prefix), suitable
     * for storing in the spam corpus where it can be matched against {@code ChatMessage#getMessage()}.
     * Falls back to the rendered row text if the original is unavailable.
     */
    private String extractRawMessage(RichLine rl, String fallback) {
        String dupKey = rl.getDuplicateKey();
        if (dupKey != null) {
            int colon = dupKey.indexOf(':');
            if (colon >= 0) {
                return dupKey.substring(colon + 1);
            }
        }
        return fallback;
    }

    /** Returns the task name from a combat achievement line, or null if the line isn't one. */
    private static @Nullable String extractCombatTaskName(@Nullable String text) {
        if (text == null)
            return null;
        Matcher m = COMBAT_TASK_PATTERN.matcher(Text.removeTags(text));
        if (!m.find())
            return null;
        String name = m.group(1).trim();
        if (name.endsWith("."))
            name = name.substring(0, name.length() - 1);
        // Strip surrounding quotes left over from broadcast formatting
        name = QUOTE_TRIM.matcher(name).replaceAll("").trim();
        return name.isEmpty() ? null : name;
    }

    /**
     * Resolves the newspost URL of a broadcast line from its MessageNode's raw value
     * ("display text|c"), or null when the line carries no resolvable link code. Runs on the
     * client thread (menu opening), which the game's link table lookup needs.
     */
    private @Nullable String resolveNewspostUrl(RichLine rl) {
        if (rl == null)
            return null;
        MessageNode node = rl.getMessageNode();
        // The client may reuse node objects; only trust one that still carries the captured id
        if (node == null || node.getId() != rl.getMessageNodeId())
            return null;
        String linkCode = ChatLineParts.of(ChatMessageType.BROADCAST, node.getValue()).getData();
        return ChatUtil.getBroadcastWebLink(client, linkCode);
    }

    private void copyToClipboard(String s) {
        Toolkit.getDefaultToolkit().getSystemClipboard()
            .setContents(new StringSelection(s == null ? "" : s), null);
    }

    /** Another application can hold the clipboard; that must not abort a key or menu handler. */
    private void copyToClipboardIfFree(String s) {
        try {
            copyToClipboard(s);
        } catch (IllegalStateException e) {
            log.debug("Clipboard is busy", e);
        }
    }

    /**
     * Opening a browser is not allowed on the Plugin Hub (LinkBrowser is a restricted
     * API), so links are copied to the clipboard for the player to paste themselves.
     */
    private void copyLinkToClipboard(String what, String url) {
        try {
            copyToClipboard(url);
            notificationService.pushChatMessage(new ChatMessageBuilder()
                .append(what + " copied to clipboard - paste it into your browser."));
        } catch (Exception ex) {
            // Clipboard can be unavailable or locked by another process; still
            // surface the url so the player can get to it manually
            notificationService.pushChatMessage(new ChatMessageBuilder()
                .append("Couldn't access the clipboard. " + what + ": " + url));
        }
    }

    private @Nullable Tab tabAt(Point p) {
        java.awt.Point point = new java.awt.Point(p.getX(), p.getY());
        if (lastViewport == null || !tabsBarBounds.contains(point))
            return null;
        for (Tab t : tabOrder)
            if (t.getBounds().contains(point))
                return t;
        return null;
    }

    private void moveTab(Tab t, int dir) {
        int i = tabOrder.indexOf(t);
        if (i < 0)
            return;
        int j = Math.max(0, Math.min(tabOrder.size() - 1, i + dir));
        if (i == j)
            return;
        tabOrder.remove(i);
        tabOrder.add(j, t);
    }

    private void clampTabScroll(int viewWidth) {
        tabsMaxScroll = Math.max(0, tabsTotalWidth - viewWidth);
        tabsScrollPx = MathUtil.clamp(tabsScrollPx, 0, tabsMaxScroll);
    }

    @Override
    public boolean isResizable() {
        return config.isResizeable() && client.isResized();
    }

    public void setDesiredChatSize(String newW, String newH) {
        if (newW == null || newH == null) {
            log.debug("Attempted to set desired chat size with null width or height");
            return;
        }

        try {
            int width = Integer.parseInt(newW);
            int height = Integer.parseInt(newH);
            setDesiredChatSize(width, height);
        } catch (NumberFormatException e) {
            log.debug("Unable to parse desired chat size: {}x{} - {}", newW, newH, e.getMessage());
        }
    }

    public void setDesiredChatSize(int newW, int newH) {
        if (newW <= 0 || newH <= 0) return;

        desiredChatWidth = newW;
        desiredChatHeight = newH;
        clientThread.invoke(() -> resizeChatbox(desiredChatWidth, desiredChatHeight));
    }

    private void resizeChatbox(int width, int height) {
        if (width <= 0 || height <= 0)
            return;

        // The fixed layout has no room to grow into, so the chat keeps the game's size there
        if (!client.isResized())
            return;

        if (lastViewport != null && (width == lastViewport.width && height == lastViewport.height))
            return;

        Widget chatViewport = widgetBucket.getChatboxViewportWidget();
        if (chatViewport == null)
            return;

        Widget chatboxParent = widgetBucket.getChatParentWidget();
        if (chatboxParent == null)
            return;

        // Already at the requested size; skipping avoids refreshChat() retriggering
        // BUILD_CHATBOX -> onScriptPostFired -> resizeChatbox in a rebuild loop.
        if (chatViewport.getOriginalWidth() == width && chatViewport.getOriginalHeight() == height
            && chatboxParent.getOriginalWidth() == width && chatboxParent.getOriginalHeight() == height
            && chatboxParent.getWidthMode() == WidgetSizeMode.ABSOLUTE
            && chatboxParent.getHeightMode() == WidgetSizeMode.ABSOLUTE)
            return;

        // This method re-applies modes every call while unrendered; only a real size
        // delta may queue the split pm reanchor or it would run every client tick
        boolean sizeChanged = chatViewport.getOriginalWidth() != width || chatViewport.getOriginalHeight() != height
            || chatboxParent.getOriginalWidth() != width || chatboxParent.getOriginalHeight() != height;

        chatViewport.setOriginalHeight(height);
        chatViewport.setOriginalWidth(width);

        chatboxParent.setHeightMode(WidgetSizeMode.ABSOLUTE);
        chatboxParent.setWidthMode(WidgetSizeMode.ABSOLUTE);
        chatboxParent.setOriginalHeight(chatViewport.getOriginalHeight());
        chatboxParent.setOriginalWidth(chatViewport.getOriginalWidth());

        ChatUtil.layoutChatbox(chatboxParent);

        client.refreshChat();

        eventBus.post(new ChatResizedEvent(width, height));

        if (sizeChanged)
            reanchorSplitPmBox();
    }

    public void resetChatbox() {
        resetChatbox(false);
    }

    public void resetChatbox(boolean resetSize) {
        boolean sizeChanged = false;
        if (resetSize) {
            Widget chatViewport = widgetBucket.getChatboxViewportWidget();
            if (chatViewport != null && !chatViewport.isHidden()) {
                sizeChanged = chatViewport.getOriginalHeight() != 165 || chatViewport.getOriginalWidth() != 519;
                chatViewport.setOriginalHeight(165);
                chatViewport.setOriginalWidth(519);
                chatViewport.revalidate();
            }
        }

        Widget chatboxParent = widgetBucket.getChatParentWidget();
        if (chatboxParent != null) {
            if (chatboxParent.getOriginalHeight() != 0 || chatboxParent.getOriginalWidth() != 0)
                sizeChanged = true;
            chatboxParent.setOriginalHeight(0);
            chatboxParent.setOriginalWidth(0);
            chatboxParent.setHeightMode(WidgetSizeMode.MINUS);
            chatboxParent.setWidthMode(WidgetSizeMode.MINUS);
            // Fills its slot again; laid out inside the slot, not against the canvas
            ChatUtil.layoutChatbox(chatboxParent);
        }

        client.refreshChat();

        lastViewport = null;

        if (sizeChanged)
            reanchorSplitPmBox();
    }

    /**
     * The split pm box (game broadcasts and the system update timer) bakes its
     * y-position relative to the chatbox parent height at rebuild time, and
     * refreshChat() never re-runs that layout - only SPLITPM_CHANGED does.
     */
    private void reanchorSplitPmBox() {
        clientThread.invokeAtTickEnd(() -> {
            if (client.getGameState() == GameState.LOGGED_IN)
                client.runScript(ScriptID.SPLITPM_CHANGED);
        });
    }

    public void showLegacyChat() {
        showLegacyChat(true);
    }

    public void showLegacyChat(boolean tryHideOverlay) {
        if (!legacyShowing) {
            wasHidden = hidden; // remember if we were hidden before
            refocusAfterLegacy = inputFocused; // and whether the player was typing
        }
        legacyShowing = true;
        resetChatbox(true);

        if (ClientUtil.setChatHidden(client, false) && tryHideOverlay) {
            setHidden(true);
        }
    }

    public void hideLegacyChat() {
        hideLegacyChat(true);
    }

    public void hideLegacyChat(boolean tryShowOverlay) {
        boolean systemWidgetActive = ClientUtil.isSystemWidgetActive(client);
        if (log.isDebugEnabled()) {
            log.debug("Hiding legacy chat (tryShowOverlay={}, systemWidgetActive={}, wasHidden={}, legacyShowing={})",
                tryShowOverlay, systemWidgetActive, wasHidden, legacyShowing);
        }
        if (systemWidgetActive)
            return;

        legacyShowing = false;
        resizeChatbox(desiredChatWidth, desiredChatHeight);

        if (ClientUtil.setChatHidden(client, true) && (tryShowOverlay || !mainConfig.featureToggle_Enabled())) {
            // The chat comes back as it was before the dialog: typing only if the player was
            boolean refocus = refocusAfterLegacy; // the show below clears it
            setHidden(wasHidden && mainConfig.featureToggle_Enabled());
            if (refocus && !hidden)
                focusInput();
        }
    }

    public void reset() {
        clear();

        inputBuf.setLength(0);
        caret = 0;
        inputScrollPx = 0;
        inputFocused = false;
        caretOn = true;
        lastBlinkMs = 0;
        lastViewport = null;
        fontStyle = null;
        dragTab = null;
        draggingTab = false;
        dragTargetIndex = -1;

        selStart = 0;
        selEnd = 0;
        selAnchor = -1;
        selectingText = false;

        activeTab = null;
        tabsScrollPx = 0;
        tabsTotalWidth = 0;
        tabsMaxScroll = 0;
        tabsByKey.clear();
        tabOrder.clear();
        availableChatModes.clear();

        refreshTabs(); // reinitialize tabs
    }

    public void clear() {
        activeTab = null;
        messageContainer = null;
        messageContainers.forEach((chatMode, container) -> {
            container.clear();
        });
        privateContainers.forEach((targetName, container) -> {
            container.clear();
        });
    }

    public void clearInputText(boolean sync) {
        setInputText("", sync);
    }

    public boolean setInputText(String value, boolean sync) {
        if (value == null) {
            log.warn("Attempted to set input text to null");
            return false;
        }

        if (inputBuf.toString().equals(value))
            return false; // no change

        int charLimit = getCharacterLimit();
        if (value.length() > charLimit) {
            log.debug("Input text exceeds character limit of {}: {}", charLimit, value);
            value = value.substring(0, charLimit);
        }

        if (filterService.isFiltered(value.trim()))
            return false; // don't insert filtered text

        inputBuf.setLength(0);
        inputBuf.append(value);
        caret = inputBuf.length();
        inputScrollPx = 0;
        caretOn = true;
        selStart = selEnd = caret; // clear selection on set
        selAnchor = -1;
        lastBlinkMs = System.currentTimeMillis();
        if (sync)
            syncChatInputLater();
        return true;
    }

    private static float flashPhase(long nowMs, int periodMs, int offsetMs) {
        float p = ((nowMs + offsetMs) % periodMs) / (float) periodMs; // 0..1
        // smoother than on/off ease with sine
        return 0.5f * (1f + (float)Math.sin(p * (float)(Math.PI * 2)));
    }

    private static Color lerpColor(Color a, Color b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int)(a.getRed() + (b.getRed() - a.getRed()) * t);
        int g = (int)(a.getGreen() + (b.getGreen() - a.getGreen()) * t);
        int bch = (int)(a.getBlue() + (b.getBlue() - a.getBlue()) * t);
        int alpha = (int)(a.getAlpha() + (b.getAlpha() - a.getAlpha())* t);
        return new Color(r, g, bch, alpha);
    }

    public void dirty() {
        for (MessageContainer container : messageContainers.values()) {
            container.dirty();
        }
        for (MessageContainer container : privateContainers.values()) {
            container.dirty();
        }
        if (allContainer != null) allContainer.dirty();
        if (gameContainer != null) gameContainer.dirty();
        if (tradeContainer != null) tradeContainer.dirty();
    }

    private boolean hasSelection() { return selStart != selEnd; }
    private void clearSelection() { selStart = selEnd = caret; selAnchor = -1; }
    private void setSelectionRange(int a, int b) {
        selStart = Math.max(0, Math.min(a, inputBuf.length()));
        selEnd = Math.max(0, Math.min(b, inputBuf.length()));
    }
    private int clampIndex(int i) { return Math.max(0, Math.min(i, inputBuf.length())); }

    private void startAnchorIfNeeded() { if (selAnchor == -1) selAnchor = caret; }
    private void setCaretAndMaybeExtend(int newCaret, boolean extend) {
        newCaret = clampIndex(newCaret);
        if (extend) {
            startAnchorIfNeeded();
            caret = newCaret;
            setSelectionRange(selAnchor, caret);
        } else {
            caret = newCaret;
            clearSelection();
        }
    }

    private void deleteSelection() {
        if (!hasSelection()) return;
        int lo = Math.min(selStart, selEnd), hi = Math.max(selStart, selEnd);
        inputBuf.delete(lo, hi);
        caret = lo;
        clearSelection();
    }

    private void insertTextAtCaret(String s) {
        if (s == null || s.isEmpty())
            return;

        int charLimit = getCharacterLimit();
        int canTake = Math.max(0, charLimit - inputBuf.length() + (hasSelection() ? Math.abs(selEnd - selStart) : 0));
        if (canTake == 0)
            return;
        if (s.length() > canTake)
            s = s.substring(0, canTake);

        if (filterService.isFiltered(s))
            return; // don't insert filtered text

        if (hasSelection())
            deleteSelection();

        inputBuf.insert(caret, s);
        caret += s.length();
    }

    private int prevWordIndex(int from) {
        int i = clampIndex(from);
        if (i == 0)
            return 0;
        while (i > 0 && Character.isWhitespace(inputBuf.charAt(i - 1))) i--;
        while (i > 0 && !Character.isWhitespace(inputBuf.charAt(i - 1))) i--;
        return i;
    }

    private int nextWordIndex(int from) {
        int i = clampIndex(from), n = inputBuf.length();
        if (i >= n)
            return n;
        while (i < n && !Character.isWhitespace(inputBuf.charAt(i))) i++;
        while (i < n && Character.isWhitespace(inputBuf.charAt(i))) i++;
        return i;
    }

    private void syncChatInputLater() {
        if (syncingInput) {
            return;
        }

        syncingInput = true;

        clientThread.invokeLater(() -> {
            String input = getInputText();
            ClientUtil.setChatInputText(client, input);
            eventBus.post(new VarClientStrChanged(VarClientID.CHATINPUT));

            syncingInput = false;
        });
    }

    private int indexFromMouseX(FontMetrics fm, int mouseX, int inputX, int inputW, int prefixW) {
        int leftLimit  = inputX + INPUT_PAD_X + prefixW;
        int rightLimit = inputX + inputW - INPUT_PAD_X;

        int x = Math.max(leftLimit, Math.min(mouseX, rightLimit));
        int xWithin = (x - (inputX + INPUT_PAD_X + prefixW)) + inputScrollPx;
        if (xWithin <= 0)
            return 0;

        int acc = 0, i = 0, len = inputBuf.length();
        while (i < len) {
            int w = fm.charWidth(inputBuf.charAt(i));
            if (acc + w / 2 >= xWithin)
                break; // snap at half char
            acc += w; i++;
        }
        return i;
    }

    public boolean isTabSelected(ChatMessage msg) {
        ChatMessageType type = msg.getType();

        if (ChatUtil.isPrivateMessage(type)) {
            ChatUtil.SenderReceiver senderReceiver = ChatUtil.getSenderAndReceiver(msg, getLocalPlayerName());
            String senderName = senderReceiver.getSenderName();

            if (StringUtil.isNullOrEmpty(senderName)) {
                log.warn("Private message with null or empty sender/receiver name: {}", msg.getMessage());
                return false;
            }

            return isPrivateTabOpen(senderName);
        } else {
            ChatMode mode = ChatUtil.toChatMode(type);
            if (mode == null) {
                log.warn("Unknown chat mode for message type: {}", type);
                return false;
            }
            return messageContainer != null && messageContainer.getChatMode() == mode;
        }
    }

    private final class ChatMouse implements MouseListener, MouseWheelListener
    {
        private final CanvasDrag drag = new CanvasDrag();

        private boolean clickThroughNotificationSent = false;
        private boolean scrollDisabledNotificationSent = false;

        private boolean shouldBlockClickThrough(MouseEvent e) {
            boolean shouldBlock = !config.isAllowClickThrough()
                && e.getButton() == MouseEvent.BUTTON1
                && !isHidden()
                && !e.isAltDown()
                && !client.isMenuOpen();
            final Rectangle viewport = lastViewport;
            if (shouldBlock) {
                java.awt.Point p = ClientUtil.getMouseCanvasPoint(client, e);
                shouldBlock = viewport != null && viewport.contains(p) && !isPointOccluded(p);
            }
            if (shouldBlock && !clickThroughNotificationSent) {
                notificationService.pushHelperNotification(new ChatMessageBuilder()
                    .append("Left-click did not pass through the chat because ")
                    .append(Color.ORANGE, "Allow click-through")
                    .append(" is disabled. This can be changed in the settings."));
                clickThroughNotificationSent = true;
            }

            return shouldBlock;
        }

        @Override public MouseEvent mouseEntered(MouseEvent e) { return e; }
        @Override public MouseEvent mouseExited(MouseEvent e) { return e; }
        @Override public MouseEvent mouseMoved(MouseEvent e) { return e; }

        @Override
        public MouseEvent mouseClicked(MouseEvent e) {
            boolean hit = handleMouseClicked(e);
            if (!e.isConsumed() && !hit && shouldBlockClickThrough(e)) {
                e.consume(); // block underlying handlers
            }
            return e;
        }

        public boolean handleMouseClicked(MouseEvent e) {
            if (!isEnabled() || isHidden())
                return false;

            return true;
        }

        @Override
        public MouseWheelEvent mouseWheelMoved(MouseWheelEvent e) {
            if (!isEnabled() || isHidden())
                return e;

            java.awt.Point p = ClientUtil.getMouseCanvasPoint(client, e);

            // The wheel belongs to the interface covering the chat (e.g. the bank)
            if (isPointOccluded(p))
                return e;

            // Scroll the tab bar when the cursor is over it
            if (tabsBarBounds.contains(p)) {
                final double rot = e.getPreciseWheelRotation(); // +ve = wheel down
                final int step = e.isShiftDown() ? TAB_WHEEL_STEP * 2 : TAB_WHEEL_STEP;
                tabsScrollPx += (int) Math.round(rot * step);   // down -> scroll right
                clampTabScroll(tabsBarBounds.width);
                e.consume();
                return e;
            }

            // Warn once if scrolling is disabled but user tries to scroll in message area
            final Rectangle scrollViewport = lastViewport;
            if (!config.getMessageContainerConfig().isScrollable()
                    && scrollViewport != null
                    && scrollViewport.contains(p)
                    && !scrollDisabledNotificationSent) {
                notificationService.pushHelperNotification(new ChatMessageBuilder()
                    .append("Scrolling is disabled because ")
                    .append(Color.ORANGE, "Scrollable")
                    .append(" is turned off in the settings."));
                scrollDisabledNotificationSent = true;
            }

            return e;
        }

        @Override
        public MouseEvent mousePressed(MouseEvent e) {
            boolean hit = handleMousePressed(e);
            if (!e.isConsumed() && !hit && shouldBlockClickThrough(e)) {
                e.consume(); // block underlying handlers
            }
            return e;
        }

        public boolean handleMousePressed(MouseEvent e) {
            if (!isEnabled() || isHidden())
                return false;
            final Rectangle viewport = lastViewport;
            if (viewport == null)
                return false;

            // Anchors a text selection or tab drag that may follow
            java.awt.Point p = drag.begin(client, e);
            boolean occluded = isPointOccluded(p);

            // Handle filter dropdown clicks first (it's rendered on top)
            if (filterDropdown != null && filterDropdown.isVisible()) {
                if (occluded) {
                    // The click belongs to the interface covering the chat; close the
                    // dropdown without consuming so the interface still receives it
                    filterDropdown.close();
                } else {
                    DropdownItem<ChannelFilterType> item = filterDropdown.itemAt(p);
                    if (item != null && e.getButton() == MouseEvent.BUTTON1) {
                        // Toggle the filter
                        item.setSelected(!item.isSelected());
                        channelFilterState.setEnabled(item.getValue(), item.isSelected());
                        e.consume();
                        return true;
                    }
                    // If click is outside dropdown, close it
                    if (!filterDropdown.hitTest(p) && !filterButtonBounds.contains(p)) {
                        filterDropdown.close();
                        e.consume();
                        return true;
                    }
                }
            }

            if (client.isMenuOpen()) {
                return false;
            }

            // A point covered by an interface above the chat is treated as an outside click
            if (!viewport.contains(p) || occluded) {
                // Close dropdown if clicking outside
                if (filterDropdown != null && filterDropdown.isVisible()) {
                    filterDropdown.close();
                }
                if (config.isClickOutsideToClose() && mainConfig.featureToggle_Enabled()) {
                    setHidden(true);
                    eventBus.post(new ChatToggleEvent(true));
                } else if (!config.isPreserveFocusOnOutsideClick()) {
                    releaseInputFocus();
                }
                return false;
            }

            // Handle filter button click
            if (shouldShowFilterButton() && filterButtonBounds.contains(p)) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    if (filterDropdown == null || !filterDropdown.isVisible()) {
                        initFilterDropdown();
                        filterDropdown.open();
                    } else {
                        filterDropdown.close();
                    }
                    e.consume();
                    return true;
                }
            }

            // Handle report button click
            if (mainConfig.featureRedesign_ShowReportButton() && reportButtonBounds.contains(p)) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    // TODO: figure out how we can invoke the report display
                }
            }

            if (tabsBarBounds.contains(p)) {
                for (Tab t : tabOrder) {
                    if (!t.getBounds().contains(p)) continue;

                    // Close button (LMB only)
                    if (t.isCloseable() && t.getCloseBounds().contains(p)) {
                        if (e.getButton() != MouseEvent.BUTTON1)
                            return false;

                        if (t.getUnread() > 0) t.setUnread(0);
                        removeTab(t);
                        e.consume();
                        return true;
                    }

                    // Prepare drag/click (LEFT only); don't select yet
                    if (e.getButton() == MouseEvent.BUTTON1) {
                        pressX = p.x;
                        dragTab = t;
                        draggingTab = false;
                        didReorder = false;
                        pendingSelectTabKey = t.getKey();

                        Rectangle b = t.getBounds();
                        dragOffsetX = p.x - b.x;
                        dragVisualX = b.x;
                        dragStartIndex = tabOrder.indexOf(t);
                        dragTargetIndex = dragStartIndex; // dropping where it was moves nothing

                        e.consume();
                        return true;
                    }
                    return false; // RMB falls through for RuneLite menu
                }
            }

            // Input focus + selection: LMB only
            if (inputBounds.contains(p)) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    boolean wasFocused = inputFocused;
                    setInputFocused(true);
                    noteInputFocusTaken(wasFocused);

                    // caret/selection update
                    FontMetrics fm = inputFontMetrics;
                    String prefix = getPlayerPrefix();
                    int prefixW = fm.stringWidth(prefix);

                    int clickedIdx = indexFromMouseX(fm, p.x, inputBounds.x, inputBounds.width, prefixW);
                    if (e.isShiftDown()) {
                        if (!hasSelection()) selAnchor = caret;
                        setCaretAndMaybeExtend(clickedIdx, true);
                    } else {
                        caret = clickedIdx;
                        selAnchor = caret;
                        clearSelection();
                    }

                    selectingText = true;
                    e.consume();
                    return true;
                }
                return false;
            } else {
                if (e.getButton() == MouseEvent.BUTTON1 && !config.isPreserveFocusOnOutsideClick())
                    releaseInputFocus();
            }
            return false;
        }

        @Override
        public MouseEvent mouseDragged(MouseEvent e)  {
            boolean hit = handleMouseDragged(e);
            if (!e.isConsumed() && !hit && shouldBlockClickThrough(e)) {
                e.consume(); // block underlying handlers
            }
            return e;
        }

        public boolean handleMouseDragged(MouseEvent e)  {
            if (!isEnabled() || isHidden())
                return false;

            if (client.isMenuOpen())
                return false;

            // Selection and tab drags are consumed, so in Stretched Mode the client's tracked
            // position would stay at the press; follow the drag from the press instead
            java.awt.Point p = drag.point(client, e);

            // Selection drag
            if (selectingText && inputFocused) {
                FontMetrics fm = inputFontMetrics;
                String prefix = getPlayerPrefix();
                int prefixW = fm.stringWidth(prefix);

                int idx = indexFromMouseX(fm, p.x, inputBounds.x, inputBounds.width, prefixW);
                if (selAnchor == -1) selAnchor = caret;
                caret = idx;
                setSelectionRange(selAnchor, caret);
                e.consume();
                return true;
            }

            if (dragTab == null)
                return false;

            if (!draggingTab && Math.abs(p.x - pressX) >= DRAG_THRESHOLD_PX) {
                draggingTab = true;
            }

            if (draggingTab) {
                // The tab follows the mouse; the tab bar works out where it drops from where it is drawn
                dragVisualX = p.x - dragOffsetX;

                e.consume();
                return true;
            }
            return false;
        }

        @Override
        public MouseEvent mouseReleased(MouseEvent e) {
            boolean hit = handleMouseReleased(e);
            if (!e.isConsumed() && !hit && shouldBlockClickThrough(e)) {
                e.consume(); // block underlying handlers
            }
            return e;
        }

        public boolean handleMouseReleased(MouseEvent e) {
            drag.end();
            if (client.isMenuOpen()) {
                return false;
            }

            // End selection drag
            if (selectingText && e.getButton() == MouseEvent.BUTTON1) {
                selectingText = false;
                e.consume();
                return false;
            }

            if (dragTab != null && e.getButton() == MouseEvent.BUTTON1) {
                if (draggingTab) {
                    // Commit reorder if target differs from original index
                    didReorder = (dragTargetIndex != dragStartIndex) && commitReorder(dragTab, dragTargetIndex);
                } else {
                    didReorder = false;
                }

                // Only select if we did not drop/reorder
                if (!didReorder && pendingSelectTabKey != null) {
                    pendingDefaultMode = null; // the player's own pick wins over a late default
                    selectTabByKey(pendingSelectTabKey);
                }

                // reset drag state
                draggingTab = false;
                dragTab = null;
                pendingSelectTabKey = null;
                dragStartIndex = -1;
                dragTargetIndex = -1;
                e.consume();
                return true;
            }
            return false;
        }
    }

    private final class InputKeys implements KeyListener
    {
        @Override
        public void keyTyped(KeyEvent e) {
            if (!isEnabled() || isHidden() || !inputFocused)
                return;
            char ch = e.getKeyChar();
            // Enter sends through the game's chat scripts, and Escape belongs to the chat toggle
            // and Key Remapping, so both reach the game as before
            if (ch == '\n' || ch == '\r' || ch == '\u001b')
                return;
            if (ch < 32 || ch == 127) {
                // Tab, Backspace, Delete and the Ctrl shortcuts are handled in keyPressed. Their
                // typed character must not reach the game either: while a private tab is typed
                // in, the game's key scripts include the held private message prompt's
                e.consume();
                return;
            }

            // insert with selection awareness
            insertTextAtCaret(String.valueOf(ch));
            e.consume();

            caretOn = true;
            lastBlinkMs = System.currentTimeMillis();
            syncChatInputLater();
        }

        @Override
        public void keyPressed(KeyEvent e) {
            if (!isEnabled())
                return;

            int code = e.getKeyCode();

            if (isHidden())
                return;

            // The world map search or another game input has the keyboard: Enter and Escape
            // are its own, so leave every key alone unless the player is typing in the chat
            if (!inputFocused && chatProxyProvider.get().isGameInputFocused())
                return;

            final boolean shift = e.isShiftDown();
            final boolean ctrl = e.isControlDown();
            final boolean alt = e.isAltDown();

            // Hide hotkey is handled by ToggleChatFeature to avoid duplicate calls
            // and ensure KeyRemapping sees the event to exit typing mode.
            // Only handled here when the Toggle feature is disabled (so the overlay
            // alone is responsible for unfocusing input).
            Keybind hideKb = mainConfig.featureToggle_EscapeHides();
            if (hideKb != null && !Keybind.NOT_SET.equals(hideKb) && hideKb.matches(e)) {
                if (!mainConfig.featureToggle_Enabled())
                    leaveTyping(e);
                return;
            }

            switch (code) {
                case KeyEvent.VK_LEFT: {
                    if (!inputFocused) return;
                    int newCaret = ctrl ? prevWordIndex(caret) : Math.max(0, caret - 1);
                    setCaretAndMaybeExtend(newCaret, shift);
                    e.consume();
                    break;
                }
                case KeyEvent.VK_RIGHT: {
                    if (!inputFocused) return;
                    int newCaret = ctrl ? nextWordIndex(caret) : Math.min(inputBuf.length(), caret + 1);
                    setCaretAndMaybeExtend(newCaret, shift);
                    e.consume();
                    break;
                }
                case KeyEvent.VK_UP: {
                    if (!inputFocused) return;
                    if (e.isShiftDown()) {
                        eventBus.post(new NavigateHistoryEvent(NavigateHistoryEvent.PREV));
                        e.consume();
                    }
                    break;
                }
                case KeyEvent.VK_DOWN: {
                    if (!inputFocused) return;
                    if (e.isShiftDown()) {
                        eventBus.post(new NavigateHistoryEvent(NavigateHistoryEvent.NEXT));
                        e.consume();
                    }
                    break;
                }
                case KeyEvent.VK_HOME: {
                    if (!inputFocused) return;
                    setCaretAndMaybeExtend(0, shift);
                    e.consume();
                    break;
                }
                case KeyEvent.VK_END: {
                    if (!inputFocused) return;
                    setCaretAndMaybeExtend(inputBuf.length(), shift);
                    e.consume();
                    break;
                }
                case KeyEvent.VK_BACK_SPACE: {
                    if (!inputFocused) return;
                    if (hasSelection()) {
                        deleteSelection();
                    }
                    // TODO: need to figure out why Ctrl + Backspace isn't heard by the key listeners
                    else if (alt/*ctrl*/) {
                        int ni = prevWordIndex(caret);
                        if (ni < caret) {
                            inputBuf.delete(ni, caret);
                            caret = ni;
                        }
                    } else if (caret > 0) {
                        inputBuf.deleteCharAt(caret - 1);
                        caret--;
                    }
                    e.consume();
                    syncChatInputLater();
                    break;
                }
                case KeyEvent.VK_DELETE: {
                    if (!inputFocused) return;
                    if (hasSelection()) {
                        deleteSelection();
                    } else if (ctrl) {
                        int ni = nextWordIndex(caret);
                        if (ni > caret && ni <= inputBuf.length()) inputBuf.delete(caret, ni);
                    } else if (caret < inputBuf.length()) {
                        inputBuf.deleteCharAt(caret);
                    }
                    e.consume();
                    syncChatInputLater();
                    break;
                }
                case KeyEvent.VK_ENTER: {
                    submitInput(e);
                    break;
                }
                case KeyEvent.VK_ESCAPE:
                    // Escape is handled by ToggleChatFeature to avoid duplicate calls
                    // and ensure KeyRemapping sees the event to exit typing mode
                    if (!mainConfig.featureToggle_Enabled())
                        leaveTyping(e);
                    break;
                case KeyEvent.VK_TAB: {
                    if (inputFocused) {
                        if (activeTab != null && !tabOrder.isEmpty()) {
                            final int size = tabOrder.size();
                            final int dir = e.isShiftDown() ? -1 : 1;
                            int currentIndex = tabOrder.indexOf(activeTab);
                            if (currentIndex < 0) currentIndex = 0;

                            // Chat History may answer this Tab by reopening a held private message
                            // prompt for another player; it must not show the game chatbox
                            gameChatBridge.expectPromptCycle();

                            // wrap properly even when dir is -1
                            int nextIndex = Math.floorMod(currentIndex + dir, size);
                            selectTab(tabOrder.get(nextIndex));
                        }
                        e.consume();
                    }
                    break;
                }
                case KeyEvent.VK_A: {
                    if (inputFocused) {
                        if (ctrl) {
                            selAnchor = 0;
                            caret = inputBuf.length();
                            setSelectionRange(0, caret);
                        }
                        e.consume();
                    }
                    break;
                }
                case KeyEvent.VK_C: {
                    if (inputFocused) {
                        if (ctrl && hasSelection()){
                            int lo = Math.min(selStart, selEnd), hi = Math.max(selStart, selEnd);
                            copyToClipboardIfFree(inputBuf.substring(lo, hi));
                        }
                        e.consume();
                    }
                    break;
                }
                case KeyEvent.VK_X: {
                    if (inputFocused) {
                        if (ctrl && hasSelection()) {
                            int lo = Math.min(selStart, selEnd), hi = Math.max(selStart, selEnd);
                            copyToClipboardIfFree(inputBuf.substring(lo, hi));
                            deleteSelection();
                            syncChatInputLater();
                        }
                        e.consume();
                    }
                    break;
                }
                case KeyEvent.VK_V: {
                    if (inputFocused && ctrl) {
                        if (!PASTE_WARNING_SHOWN) {
                            notificationService.pushChatMessage(new ChatMessageBuilder()
                                .append("Jagex does not allow pasting into the chat input."));
                            PASTE_WARNING_SHOWN = true;
                        }
                    }
                    if (inputFocused)
                        e.consume(); // same as the default case: the game must not see it
                    break;
                }
                default: {
                    if (inputFocused && e.getKeyChar() != KeyEvent.CHAR_UNDEFINED) {
                        e.consume();
                    }
                }
            }
            // keep caret visible after nav/edit
            if (inputFocused) {
                caretOn = true;
                lastBlinkMs = System.currentTimeMillis();
            }
        }

        /**
         * The hide key with the Toggle feature off: it ends typing, and only then is it the
         * chat's (as Key Remapping blocks Escape when leaving typing). Otherwise it reaches the
         * game, which closes the open interface.
         */
        private void leaveTyping(KeyEvent e) {
            if (!inputFocused)
                return;
            releaseInputFocus();
            e.consume();
        }

        @Override
        public void keyReleased(KeyEvent e) {
        }
    }
}

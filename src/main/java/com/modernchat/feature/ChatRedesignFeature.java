package com.modernchat.feature;

import com.google.inject.Provides;
import com.modernchat.ModernChatConfig;
import com.modernchat.ModernChatConfigBase;
import com.modernchat.common.ChatMessageBuilder;
import com.modernchat.common.ChatMode;
import com.modernchat.common.ChatProxy;
import com.modernchat.common.FontStyle;
import com.modernchat.common.InputColorMode;
import com.modernchat.common.MessageLine;
import com.modernchat.common.NotificationService;
import com.modernchat.common.TabCloseButtonPosition;
import com.modernchat.common.TabCloseButtonVisibility;
import com.modernchat.common.TabNotificationPosition;
import com.modernchat.common.TabNotificationStyle;
import com.modernchat.common.WidgetBucket;
import com.modernchat.draw.Margin;
import com.modernchat.draw.Padding;
import com.modernchat.event.ChatResizedEvent;
import com.modernchat.event.ChatSendLockedEvent;
import com.modernchat.event.LegacyChatVisibilityChangeEvent;
import com.modernchat.event.MessageLayerClosedEvent;
import com.modernchat.event.MessageLayerOpenedEvent;
import com.modernchat.event.ModernChatVisibilityChangeEvent;
import com.modernchat.overlay.ChannelFilterState;
import com.modernchat.overlay.ChatOverlay;
import com.modernchat.overlay.ChatOverlayConfig;
import com.modernchat.overlay.MessageContainer;
import com.modernchat.overlay.MessageContainerConfig;
import com.modernchat.service.ChatColorsService;
import com.modernchat.service.MessageFilterService;
import com.modernchat.service.MessageService;
import com.modernchat.service.RankIconService;
import com.modernchat.util.ChatUtil;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Point;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.FriendsChatSync;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.ui.overlay.OverlayManager;

import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.Color;
import java.util.Locale;

import static com.modernchat.ModernChatConfig.CHAT_HEIGHT;
import static com.modernchat.ModernChatConfig.CHAT_WIDTH;
import static com.modernchat.ModernChatConfig.GROUP;
import static com.modernchat.feature.ChatRedesignFeature.ChatRedesignFeatureConfig;

@Slf4j
@Singleton
public class ChatRedesignFeature extends AbstractChatFeature<ChatRedesignFeatureConfig>
{
    @Override public String getConfigGroup() {
        return "featureRedesign";
    }

    public interface ChatRedesignFeatureConfig extends ChatFeatureConfig
    {
        boolean featureRedesign_Enabled();
        boolean featureRedesign_OpenTabOnIncomingPM();
        boolean featureRedesign_ClickOutsideToClose();
        boolean featureRedesign_PreserveFocusOnOutsideClick();
        boolean featureRedesign_ShowNotificationBadge();
        boolean featureRedesign_AllowClickThrough();
        boolean featureRedesign_AutoSelectPrivateTab();
        boolean featureRedesign_Resizeable();
        boolean featureRedesign_ShowNpc();
        boolean featureRedesign_AutoClosePrivateTab();
        boolean featureRedesign_GameTabEnabled();
        boolean featureRedesign_TradeTabEnabled();
        boolean featureRedesign_ShowTabIcons();
        boolean featureRedesign_RenderBehindInterfaces();
        boolean featureRedesign_FrontWhileTyping();
        ChatMode featureRedesign_DefaultChatMode();
        FontStyle featureRedesign_FontStyle();
        int featureRedesign_Padding();
        Color featureRedesign_BackdropColor();
        Color featureRedesign_BorderColor();
        int featureRedesign_InputFontSize();
        InputColorMode featureRedesign_InputColorMode();
        Color featureRedesign_InputPrefixColor();
        Color featureRedesign_InputBackgroundColor();
        Color featureRedesign_InputBorderColor();
        Color featureRedesign_InputShadowColor();
        Color featureRedesign_InputTextColor();
        Color featureRedesign_InputCaretColor();
        int featureRedesign_TabFontSize();
        int featureRedesign_TabBadgeFontSize();
        Color featureRedesign_TabBarBackgroundColor();
        Color featureRedesign_TabColor();
        Color featureRedesign_TabSelectedColor();
        Color featureRedesign_TabBorderColor();
        Color featureRedesign_TabBorderSelectedColor();
        Color featureRedesign_TabTextColor();
        Color featureRedesign_TabUnreadPulseToColor();
        Color featureRedesign_TabUnreadPulseFromColor();
        Color featureRedesign_TabNotificationColor();
        Color featureRedesign_TabNotificationTextColor();
        Color featureRedesign_TabCloseButtonColor();
        Color featureRedesign_TabCloseButtonTextColor();
        TabNotificationStyle featureRedesign_TabNotificationStyle();
        TabNotificationPosition featureRedesign_TabNotificationPosition();
        TabCloseButtonPosition featureRedesign_TabCloseButtonPosition();
        TabCloseButtonVisibility featureRedesign_TabCloseButtonVisibility();
        int featureRedesign_TabCloseButtonSize();
        Color featureRedesign_FilterButtonColor();
        Color featureRedesign_FilterPopupBackgroundColor();
        Color featureRedesign_FilterPopupBorderColor();
        Color featureRedesign_FilterPopupTextColor();
        Color featureRedesign_FilterPopupCheckboxColor();
        Color featureRedesign_FilterPopupCheckmarkColor();
        int featureRedesign_ReportButtonFontSize();
        Color featureRedesign_ReportButtonColor();
        Color featureRedesign_ReportButtonTextColor();

        // MessageContainerConfig
        boolean featureRedesign_MessageContainer_PrefixChatType();
        boolean featureRedesign_MessageContainer_ShowTimestamp();
        boolean featureRedesign_MessageContainer_Scrollable();
        boolean featureRedesign_MessageContainer_DrawScrollbar();
        boolean featureRedesign_MessageContainer_BottomAlign();
        int featureRedesign_MessageContainer_OffsetX();
        int featureRedesign_MessageContainer_OffsetY();
        int featureRedesign_MessageContainer_Margin();
        int featureRedesign_MessageContainer_PaddingTop();
        int featureRedesign_MessageContainer_PaddingLeft();
        int featureRedesign_MessageContainer_PaddingBottom();
        int featureRedesign_MessageContainer_PaddingRight();
        int featureRedesign_MessageContainer_LineSpacing();
        int featureRedesign_MessageContainer_MessageSpacing();
        int featureRedesign_MessageContainer_ScrollStep();
        int featureRedesign_MessageContainer_ScrollbarWidth();
        FontStyle featureRedesign_MessageContainer_LineFontStyle();
        int featureRedesign_MessageContainer_LineFontSize();
        int featureRedesign_MessageContainer_TextShadow();
        int featureRedesign_MessageContainer_TextOutline();
        Color featureRedesign_MessageContainer_BackdropColor();
        Color featureRedesign_MessageContainer_BorderColor();
        Color featureRedesign_MessageContainer_ShadowColor();
        Color featureRedesign_MessageContainer_ScrollbarTrackColor();
        Color featureRedesign_MessageContainer_ScrollbarThumbColor();
        Color featureRedesign_TimestampColor();
        Color featureRedesign_TypePrefixColor();
        Color featureRedesign_NameColor();
    }

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ConfigManager configManager;
    @Inject private OverlayManager overlayManager;
    @Inject private WidgetBucket widgetBucket;
    @Inject private MessageService messageService;
    @Inject private MessageFilterService messageFilterService;
    @Inject private ChatColorsService chatColorsService;
    @Inject private NotificationService notificationService;
    @Inject private ChatOverlay overlay;
    @Inject private ChannelFilterState channelFilterState;
    @Inject private ChatProxy chatProxy;
    @Inject private RankIconService rankIconService;

    private final ModernChatConfig mainConfig;
    private static final String CHANNEL_FILTER_PREFIX = "channelFilter_";
    private static final String MUTED_TABS_KEY = "mutedTabs";

    @Getter private volatile boolean sizeApplied;
    @Getter private volatile boolean loggedIn;

    @Inject
    public ChatRedesignFeature(ModernChatConfig config, EventBus eventBus) {
        super(config, eventBus);
        mainConfig = config;
    }

    @Provides
    MessageContainer provideMessageContainer(ChatRedesignFeatureConfig cfg) {
        return new MessageContainer();
    }

    @Override
    protected ChatRedesignFeatureConfig partitionConfig(ModernChatConfig cfg) {
        return new ChatRedesignFeatureConfig() {
            @Override public boolean featureRedesign_Enabled() { return cfg.featureRedesign_Enabled(); }
            @Override public boolean featureRedesign_OpenTabOnIncomingPM() { return cfg.featureRedesign_OpenTabOnIncomingPM(); }
            @Override public boolean featureRedesign_ClickOutsideToClose() { return cfg.featureRedesign_ClickOutsideToClose(); }
            @Override public boolean featureRedesign_PreserveFocusOnOutsideClick() { return cfg.featureRedesign_PreserveFocusOnOutsideClick(); }
            @Override public boolean featureRedesign_ShowNotificationBadge() { return cfg.featureRedesign_ShowNotificationBadge(); }
            @Override public boolean featureRedesign_AllowClickThrough() { return cfg.featureRedesign_AllowClickThrough(); }
            @Override public boolean featureRedesign_AutoSelectPrivateTab() { return cfg.featureRedesign_AutoSelectPrivateTab(); }
            @Override public boolean featureRedesign_Resizeable() { return cfg.featureRedesign_Resizeable(); }
            @Override public boolean featureRedesign_ShowNpc() { return cfg.featureRedesign_ShowNpc(); }
            @Override public boolean featureRedesign_AutoClosePrivateTab() { return cfg.featureRedesign_AutoClosePrivateTab(); }
            @Override public boolean featureRedesign_GameTabEnabled() { return cfg.featureRedesign_GameTabEnabled(); }
            @Override public boolean featureRedesign_TradeTabEnabled() { return cfg.featureRedesign_TradeTabEnabled(); }
            @Override public boolean featureRedesign_ShowTabIcons() { return cfg.featureRedesign_ShowTabIcons(); }
            @Override public boolean featureRedesign_RenderBehindInterfaces() { return cfg.featureRedesign_RenderBehindInterfaces(); }
            @Override public boolean featureRedesign_FrontWhileTyping() { return cfg.featureRedesign_FrontWhileTyping(); }
            @Override public FontStyle featureRedesign_FontStyle() { return cfg.featureRedesign_FontStyle(); }
            @Override public int featureRedesign_Padding() { return cfg.featureRedesign_Padding(); }
            @Override public int featureRedesign_InputFontSize() { return cfg.featureRedesign_InputFontSize(); }
            @Override public Color featureRedesign_BackdropColor() { return cfg.featureRedesign_BackdropColor(); }
            @Override public Color featureRedesign_BorderColor() { return cfg.featureRedesign_BorderColor(); }
            @Override public InputColorMode featureRedesign_InputColorMode() { return cfg.featureRedesign_InputColorMode(); }
            @Override public Color featureRedesign_InputPrefixColor() { return cfg.featureRedesign_InputPrefixColor(); }
            @Override public Color featureRedesign_InputBackgroundColor() { return cfg.featureRedesign_InputBackgroundColor(); }
            @Override public Color featureRedesign_InputBorderColor() { return cfg.featureRedesign_InputBorderColor(); }
            @Override public Color featureRedesign_InputShadowColor() { return cfg.featureRedesign_InputShadowColor(); }
            @Override public Color featureRedesign_InputTextColor() { return cfg.featureRedesign_InputTextColor(); }
            @Override public Color featureRedesign_InputCaretColor() { return cfg.featureRedesign_InputCaretColor(); }
            @Override public int featureRedesign_TabFontSize() { return cfg.featureRedesign_TabFontSize(); }
            @Override public int featureRedesign_TabBadgeFontSize() { return cfg.featureRedesign_TabBadgeFontSize(); }
            @Override public Color featureRedesign_TabBarBackgroundColor() { return cfg.featureRedesign_TabBarBackgroundColor(); }
            @Override public Color featureRedesign_TabColor() { return cfg.featureRedesign_TabColor(); }
            @Override public Color featureRedesign_TabSelectedColor() { return cfg.featureRedesign_TabSelectedColor(); }
            @Override public Color featureRedesign_TabBorderColor() { return cfg.featureRedesign_TabBorderColor(); }
            @Override public Color featureRedesign_TabBorderSelectedColor() { return cfg.featureRedesign_TabBorderSelectedColor(); }
            @Override public Color featureRedesign_TabTextColor() { return cfg.featureRedesign_TabTextColor(); }
            @Override public Color featureRedesign_TabUnreadPulseToColor() { return cfg.featureRedesign_TabUnreadPulseToColor(); }
            @Override public Color featureRedesign_TabUnreadPulseFromColor() { return cfg.featureRedesign_TabUnreadPulseFromColor(); }
            @Override public Color featureRedesign_TabNotificationColor() { return cfg.featureRedesign_TabNotificationColor(); }
            @Override public Color featureRedesign_TabNotificationTextColor() { return cfg.featureRedesign_TabNotificationTextColor(); }
            @Override public Color featureRedesign_TabCloseButtonColor() { return cfg.featureRedesign_TabCloseButtonColor(); }
            @Override public Color featureRedesign_TabCloseButtonTextColor() { return cfg.featureRedesign_TabCloseButtonTextColor(); }
            @Override public TabNotificationStyle featureRedesign_TabNotificationStyle() { return cfg.featureRedesign_TabNotificationStyle(); }
            @Override public TabNotificationPosition featureRedesign_TabNotificationPosition() { return cfg.featureRedesign_TabNotificationPosition(); }
            @Override public TabCloseButtonPosition featureRedesign_TabCloseButtonPosition() { return cfg.featureRedesign_TabCloseButtonPosition(); }
            @Override public TabCloseButtonVisibility featureRedesign_TabCloseButtonVisibility() { return cfg.featureRedesign_TabCloseButtonVisibility(); }
            @Override public int featureRedesign_TabCloseButtonSize() { return cfg.featureRedesign_TabCloseButtonSize(); }
            @Override public Color featureRedesign_FilterButtonColor() { return cfg.featureRedesign_FilterButtonColor(); }
            @Override public Color featureRedesign_FilterPopupBackgroundColor() { return cfg.featureRedesign_FilterPopupBackgroundColor(); }
            @Override public Color featureRedesign_FilterPopupBorderColor() { return cfg.featureRedesign_FilterPopupBorderColor(); }
            @Override public Color featureRedesign_FilterPopupTextColor() { return cfg.featureRedesign_FilterPopupTextColor(); }
            @Override public Color featureRedesign_FilterPopupCheckboxColor() { return cfg.featureRedesign_FilterPopupCheckboxColor(); }
            @Override public Color featureRedesign_FilterPopupCheckmarkColor() { return cfg.featureRedesign_FilterPopupCheckmarkColor(); }
            @Override public int featureRedesign_ReportButtonFontSize() { return cfg.featureRedesign_ReportButtonFontSize(); }
            @Override public Color featureRedesign_ReportButtonColor() { return cfg.featureRedesign_ReportButtonColor(); }
            @Override public Color featureRedesign_ReportButtonTextColor() { return cfg.featureRedesign_ReportButtonTextColor(); }
            @Override public ChatMode featureRedesign_DefaultChatMode() { return cfg.featureRedesign_DefaultChatMode(); }
            @Override public boolean featureRedesign_MessageContainer_PrefixChatType() { return cfg.featureRedesign_MessageContainer_PrefixChatType(); }
            @Override public boolean featureRedesign_MessageContainer_ShowTimestamp() { return cfg.featureRedesign_MessageContainer_ShowTimestamp(); }
            @Override public boolean featureRedesign_MessageContainer_Scrollable() { return cfg.featureRedesign_MessageContainer_Scrollable(); }
            @Override public boolean featureRedesign_MessageContainer_DrawScrollbar() { return cfg.featureRedesign_MessageContainer_DrawScrollbar(); }
            @Override public boolean featureRedesign_MessageContainer_BottomAlign() { return cfg.featureRedesign_MessageContainer_BottomAlign(); }
            @Override public int featureRedesign_MessageContainer_OffsetX() { return cfg.featureRedesign_MessageContainer_OffsetX(); }
            @Override public int featureRedesign_MessageContainer_OffsetY() { return cfg.featureRedesign_MessageContainer_OffsetY(); }
            @Override public int featureRedesign_MessageContainer_Margin() { return cfg.featureRedesign_MessageContainer_Margin(); }
            @Override public int featureRedesign_MessageContainer_PaddingTop() { return cfg.featureRedesign_MessageContainer_PaddingTop(); }
            @Override public int featureRedesign_MessageContainer_PaddingLeft() { return cfg.featureRedesign_MessageContainer_PaddingLeft(); }
            @Override public int featureRedesign_MessageContainer_PaddingBottom() { return cfg.featureRedesign_MessageContainer_PaddingBottom(); }
            @Override public int featureRedesign_MessageContainer_PaddingRight() { return cfg.featureRedesign_MessageContainer_PaddingRight(); }
            @Override public int featureRedesign_MessageContainer_LineSpacing() { return cfg.featureRedesign_MessageContainer_LineSpacing(); }
            @Override public int featureRedesign_MessageContainer_MessageSpacing() { return cfg.featureRedesign_MessageContainer_MessageSpacing(); }
            @Override public int featureRedesign_MessageContainer_ScrollStep() { return cfg.featureRedesign_MessageContainer_ScrollStep(); }
            @Override public int featureRedesign_MessageContainer_ScrollbarWidth() { return cfg.featureRedesign_MessageContainer_ScrollbarWidth(); }
            @Override public FontStyle featureRedesign_MessageContainer_LineFontStyle() { return cfg.featureRedesign_MessageContainer_LineFontStyle(); }
            @Override public int featureRedesign_MessageContainer_LineFontSize() { return cfg.featureRedesign_MessageContainer_LineFontSize(); }
            @Override public int featureRedesign_MessageContainer_TextShadow() { return cfg.featureRedesign_MessageContainer_TextShadow(); }
            @Override public int featureRedesign_MessageContainer_TextOutline() { return cfg.featureRedesign_MessageContainer_TextOutline(); }
            @Override public Color featureRedesign_MessageContainer_BackdropColor() { return cfg.featureRedesign_MessageContainer_BackdropColor(); }
            @Override public Color featureRedesign_MessageContainer_BorderColor() { return cfg.featureRedesign_MessageContainer_BorderColor(); }
            @Override public Color featureRedesign_MessageContainer_ShadowColor() { return cfg.featureRedesign_MessageContainer_ShadowColor(); }
            @Override public Color featureRedesign_MessageContainer_ScrollbarTrackColor() { return cfg.featureRedesign_MessageContainer_ScrollbarTrackColor(); }
            @Override public Color featureRedesign_MessageContainer_ScrollbarThumbColor() { return cfg.featureRedesign_MessageContainer_ScrollbarThumbColor(); }
            @Override public Color featureRedesign_TimestampColor() { return cfg.featureRedesign_TimestampColor(); }
            @Override public Color featureRedesign_TypePrefixColor() { return cfg.featureRedesign_TypePrefixColor(); }
            @Override public Color featureRedesign_NameColor() { return cfg.featureRedesign_NameColor(); }
        };
    }

    protected ChatOverlayConfig partitionConfig(ChatRedesignFeatureConfig cfg) {
        return new ChatOverlayConfig.Default() {
            @Override public boolean isEnabled() { return cfg.featureRedesign_Enabled(); }
            @Override public boolean isHideOnSend() { return mainConfig.featureToggle_AutoHideOnSend(); }
            @Override public boolean isStartHidden() { return mainConfig.featureToggle_StartHidden(); }
            @Override public boolean isShowNotificationBadge() { return cfg.featureRedesign_ShowNotificationBadge(); }
            @Override public boolean isAllowClickThrough() { return cfg.featureRedesign_AllowClickThrough(); }
            @Override public boolean isAutoSelectPrivateTab() { return cfg.featureRedesign_AutoSelectPrivateTab(); }
            @Override public boolean isResizeable() { return cfg.featureRedesign_Resizeable(); }
            @Override public FontStyle getFontStyle() { return cfg.featureRedesign_FontStyle(); }
            @Override public Padding getPadding() { return new Padding(cfg.featureRedesign_Padding()); }
            @Override public boolean isOpenTabOnIncomingPM() { return cfg.featureRedesign_OpenTabOnIncomingPM(); }
            @Override public boolean isClickOutsideToClose() { return cfg.featureRedesign_ClickOutsideToClose(); }
            @Override public boolean isPreserveFocusOnOutsideClick() { return cfg.featureRedesign_PreserveFocusOnOutsideClick(); }
            @Override public ChatMode getDefaultChatMode() { return cfg.featureRedesign_DefaultChatMode(); }
            @Override public boolean isAutoClosePrivateTab() { return cfg.featureRedesign_AutoClosePrivateTab(); }
            @Override public boolean isGameTabEnabled() { return cfg.featureRedesign_GameTabEnabled(); }
            @Override public boolean isTradeTabEnabled() { return cfg.featureRedesign_TradeTabEnabled(); }
            @Override public boolean isShowTabIcons() { return cfg.featureRedesign_ShowTabIcons(); }
            @Override public boolean isRenderBehindInterfaces() { return cfg.featureRedesign_RenderBehindInterfaces(); }
            @Override public boolean isFrontWhileTyping() { return cfg.featureRedesign_FrontWhileTyping(); }
            @Override public int getInputFontSize() { return cfg.featureRedesign_InputFontSize(); }
            @Override public Color getBackdropColor() { return cfg.featureRedesign_BackdropColor(); }
            @Override public Color getBorderColor() { return cfg.featureRedesign_BorderColor(); }
            @Override public InputColorMode getInputColorMode() { return cfg.featureRedesign_InputColorMode(); }
            @Override public Color getInputPrefixColor() { return cfg.featureRedesign_InputPrefixColor(); }
            @Override public Color getInputBackgroundColor() { return cfg.featureRedesign_InputBackgroundColor(); }
            @Override public Color getInputBorderColor() { return cfg.featureRedesign_InputBorderColor(); }
            @Override public Color getInputShadowColor() { return cfg.featureRedesign_InputShadowColor(); }
            @Override public Color getInputTextColor() { return cfg.featureRedesign_InputTextColor(); }
            @Override public Color getInputCaretColor() { return cfg.featureRedesign_InputCaretColor();}
            @Override public int getTabFontSize() { return cfg.featureRedesign_TabFontSize(); }
            @Override public int getTabBadgeFontSize() { return cfg.featureRedesign_TabBadgeFontSize(); }
            @Override public Color getTabBarBackgroundColor() { return cfg.featureRedesign_TabBarBackgroundColor(); }
            @Override public Color getTabColor() { return cfg.featureRedesign_TabColor(); }
            @Override public Color getTabSelectedColor() { return cfg.featureRedesign_TabSelectedColor(); }
            @Override public Color getTabBorderColor() { return cfg.featureRedesign_TabBorderColor(); }
            @Override public Color getTabBorderSelectedColor() { return cfg.featureRedesign_TabBorderSelectedColor(); }
            @Override public Color getTabTextColor() { return cfg.featureRedesign_TabTextColor(); }
            @Override public Color getTabUnreadPulseToColor() { return cfg.featureRedesign_TabUnreadPulseToColor(); }
            @Override public Color getTabUnreadPulseFromColor() { return cfg.featureRedesign_TabUnreadPulseFromColor(); }
            @Override public Color getTabNotificationColor() { return cfg.featureRedesign_TabNotificationColor(); }
            @Override public Color getTabNotificationTextColor() { return cfg.featureRedesign_TabNotificationTextColor(); }
            @Override public Color getTabCloseButtonColor() { return cfg.featureRedesign_TabCloseButtonColor(); }
            @Override public Color getTabCloseButtonTextColor() { return cfg.featureRedesign_TabCloseButtonTextColor(); }
            @Override public TabNotificationStyle getTabNotificationStyle() { return cfg.featureRedesign_TabNotificationStyle(); }
            @Override public TabNotificationPosition getTabNotificationPosition() { return cfg.featureRedesign_TabNotificationPosition(); }
            @Override public TabCloseButtonPosition getTabCloseButtonPosition() { return cfg.featureRedesign_TabCloseButtonPosition(); }
            @Override public TabCloseButtonVisibility getTabCloseButtonVisibility() { return cfg.featureRedesign_TabCloseButtonVisibility(); }
            @Override public int getTabCloseButtonSize() { return cfg.featureRedesign_TabCloseButtonSize(); }
            @Override public Color getFilterButtonColor() { return cfg.featureRedesign_FilterButtonColor(); }
            @Override public Color getFilterPopupBackgroundColor() { return cfg.featureRedesign_FilterPopupBackgroundColor(); }
            @Override public Color getFilterPopupBorderColor() { return cfg.featureRedesign_FilterPopupBorderColor(); }
            @Override public Color getFilterPopupTextColor() { return cfg.featureRedesign_FilterPopupTextColor(); }
            @Override public Color getFilterPopupCheckboxColor() { return cfg.featureRedesign_FilterPopupCheckboxColor(); }
            @Override public Color getFilterPopupCheckmarkColor() { return cfg.featureRedesign_FilterPopupCheckmarkColor(); }
            @Override public int getReportButtonFontSize() { return cfg.featureRedesign_ReportButtonFontSize(); }
            @Override public Color getReportButtonColor() { return cfg.featureRedesign_ReportButtonColor(); }
            @Override public Color getReportButtonTextColor() { return cfg.featureRedesign_ReportButtonTextColor(); }

            @Override public MessageContainerConfig getMessageContainerConfig() { return containerConfig; }

            @Override
            public int getChannelFilterFlags(ChatMode chatMode) {
                String key = CHANNEL_FILTER_PREFIX + (chatMode != null ? chatMode.name() : "GLOBAL");
                String value = configManager.getConfiguration(GROUP, key);
                if (value == null || value.isEmpty()) {
                    return 0; // All filters enabled by default
                }
                try {
                    return Integer.parseInt(value);
                } catch (NumberFormatException e) {
                    return 0;
                }
            }

            @Override
            public void setChannelFilterFlags(ChatMode chatMode, int flags) {
                String key = CHANNEL_FILTER_PREFIX + (chatMode != null ? chatMode.name() : "GLOBAL");
                configManager.setConfiguration(GROUP, key, String.valueOf(flags));
            }

            @Override
            public String getMutedTabs() {
                String value = configManager.getConfiguration(GROUP, MUTED_TABS_KEY);
                return value != null ? value : "";
            }

            @Override
            public void setMutedTabs(String mutedTabs) {
                configManager.setConfiguration(GROUP, MUTED_TABS_KEY, mutedTabs != null ? mutedTabs : "");
            }

            final MessageContainerConfig containerConfig = new MessageContainerConfig.Default() {
                @Override public boolean isRenderBehindInterfaces() { return cfg.featureRedesign_RenderBehindInterfaces(); }
                @Override public boolean isPrefixChatType() { return cfg.featureRedesign_MessageContainer_PrefixChatType(); }
                @Override public boolean isShowTimestamp() { return cfg.featureRedesign_MessageContainer_ShowTimestamp(); }
                @Override public boolean isScrollable() { return cfg.featureRedesign_MessageContainer_Scrollable(); }
                @Override public boolean isDrawScrollbar() { return cfg.featureRedesign_MessageContainer_DrawScrollbar(); }
                @Override public boolean isBottomAligned() { return cfg.featureRedesign_MessageContainer_BottomAlign(); }
                @Override public boolean isShowNpcMessages() { return cfg.featureRedesign_ShowNpc(); }
                @Override public Point getOffset() { return new Point(cfg.featureRedesign_MessageContainer_OffsetX(), cfg.featureRedesign_MessageContainer_OffsetY()); }
                @Override public Margin getMargin() { return new Margin(cfg.featureRedesign_MessageContainer_Margin()); }
                @Override public Padding getPadding() { return new Padding(cfg.featureRedesign_MessageContainer_PaddingTop(), cfg.featureRedesign_MessageContainer_PaddingBottom(), cfg.featureRedesign_MessageContainer_PaddingLeft(), cfg.featureRedesign_MessageContainer_PaddingRight()); }
                @Override public int getLineSpacing() { return cfg.featureRedesign_MessageContainer_LineSpacing(); }
                @Override public int getMessageSpacing() { return cfg.featureRedesign_MessageContainer_MessageSpacing(); }
                @Override public int getScrollStep() { return cfg.featureRedesign_MessageContainer_ScrollStep(); }
                @Override public int getScrollbarWidth() { return cfg.featureRedesign_MessageContainer_ScrollbarWidth(); }
                @Override public FontStyle getLineFontStyle() { return cfg.featureRedesign_MessageContainer_LineFontStyle(); }
                @Override public int getLineFontSize() { return cfg.featureRedesign_MessageContainer_LineFontSize(); }
                @Override public int getTextShadow() { return cfg.featureRedesign_MessageContainer_TextShadow(); }
                @Override public int getTextOutline() { return cfg.featureRedesign_MessageContainer_TextOutline(); }
                @Override public Color getBackdropColor() { return cfg.featureRedesign_MessageContainer_BackdropColor(); }
                @Override public Color getBorderColor() { return cfg.featureRedesign_MessageContainer_BorderColor(); }
                @Override public Color getShadowColor() { return cfg.featureRedesign_MessageContainer_ShadowColor(); }
                @Override public Color getScrollbarTrackColor() { return cfg.featureRedesign_MessageContainer_ScrollbarTrackColor(); }
                @Override public Color getScrollbarThumbColor() { return cfg.featureRedesign_MessageContainer_ScrollbarThumbColor(); }
                // Chat Colors has no welcome message color, so it always uses the general color
                @Override public Color getWelcomeColor() { return mainConfig.general_WelcomeChatColor(); }
                @Override public Color getPublicColor() { Color c = chatColorFor(ChatColorsService.Channel.PUBLIC); return c != null ? c : mainConfig.general_PublicChatColor(); }
                @Override public Color getPrivateColor() { Color c = chatColorFor(ChatColorsService.Channel.PRIVATE); return c != null ? c : mainConfig.general_PrivateChatColor(); }
                @Override public Color getFriendColor() { Color c = chatColorFor(ChatColorsService.Channel.FRIENDS); return c != null ? c : mainConfig.general_FriendsChatColor(); }
                @Override public Color getClanColor() { Color c = chatColorFor(ChatColorsService.Channel.CLAN); return c != null ? c : mainConfig.general_ClanChatColor(); }
                @Override public Color getClanGuestColor() {
                    Color c = chatColorFor(ChatColorsService.Channel.CLAN_GUEST);
                    if (c != null) return c;
                    // Transparent means "use the Clan Chat Color", wherever that comes from
                    Color guest = mainConfig.general_ClanGuestChatColor();
                    return guest.getAlpha() > 0 ? guest : getClanColor();
                }
                @Override public Color getSystemColor() { Color c = chatColorFor(ChatColorsService.Channel.SYSTEM); return c != null ? c : mainConfig.general_SystemChatColor(); }
                @Override public Color getTradeColor() { Color c = chatColorFor(ChatColorsService.Channel.TRADE); return c != null ? c : mainConfig.general_TradeChatColor(); }
                @Override public Color getTimestampColor() { return cfg.featureRedesign_TimestampColor(); }
                @Override public Color getTypePrefixColor() { return cfg.featureRedesign_TypePrefixColor(); }
                @Override public Color getNameColor() { return cfg.featureRedesign_NameColor(); }
            };
        };
    }

    /**
     * Chat Colors colour for the channel when the integration is on and the user set one,
     * otherwise null so the caller falls back to the plugin's own colour. The backdrop
     * lookup only happens on the enabled branch and nothing is allocated: this runs per
     * message and on the input line every frame.
     */
    private @Nullable Color chatColorFor(ChatColorsService.Channel channel) {
        if (!chatColorsService.isEnabled())
            return null;
        return chatColorsService.getColor(channel,
            MessageContainer.isTransparentBackdrop(mainConfig.featureRedesign_MessageContainer_BackdropColor()));
    }

    @Override
    public boolean isEnabled() {
        return config.featureRedesign_Enabled();
    }

    @Override
    public void startUp() {
        super.startUp();

        ChatOverlayConfig overlayConfig = partitionConfig(config);
        channelFilterState.setConfig(overlayConfig);
        overlay.startUp(overlayConfig);
        overlayManager.add(overlay);

        // Hide original message lines on the client thread
        clientThread.invoke(() -> {
            if (!overlay.isLegacyShowing())
                overlay.hideLegacyChat(false);
        });
    }

    @Override
    public void shutDown(boolean fullShutdown) {
        overlay.shutDown();
        overlayManager.remove(overlay);

        super.shutDown(fullShutdown);

        // Restore original
        clientThread.invokeAtTickEnd(this::showLegacyChatAndHideOverlay);
    }

    private void loadChatSize() {
        overlay.setDesiredChatSize(
            configManager.getRSProfileConfiguration(GROUP, CHAT_WIDTH),
            configManager.getRSProfileConfiguration(GROUP, CHAT_HEIGHT));
    }

    @Subscribe
    public void onModernChatVisibilityChangeEvent(ModernChatVisibilityChangeEvent e) {
        // load on the first show to avoid legacy chat size bricking the original view
        if (e.isVisible() && !sizeApplied)
            loadChatSize();
    }

    @Subscribe
    public void onChatResizedEvent(ChatResizedEvent e) {
        configManager.setRSProfileConfiguration(GROUP, CHAT_WIDTH, e.getWidth());
        configManager.setRSProfileConfiguration(GROUP, CHAT_HEIGHT, e.getHeight());
    }

    @Subscribe
    public void onProfileChanged(ProfileChanged e) {
        // When the profile changes, we need to refresh
        if (!overlay.isHidden())
            loadChatSize();
        else
            sizeApplied = false;
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged e) {
        if (!e.getGroup().equals(ModernChatConfig.GROUP))
            return;

        String key = e.getKey();
        if (!key.startsWith(getConfigGroup() + "_"))
            return;

        // Config changes arrive on the EDT; the line deques belong to the client thread
        clientThread.invoke(overlay::dirty);

        // Re-register the overlay on the target layer when layering settings change
        if (key.equals(ModernChatConfigBase.Keys.featureRedesign_RenderBehindInterfaces)
         || key.equals(ModernChatConfigBase.Keys.featureRedesign_FrontWhileTyping))
        {
            overlay.applyLayer();
        }

        // Refresh tabs when tab settings change
        if (key.equals(ModernChatConfigBase.Keys.featureRedesign_AutoClosePrivateTab)
         || key.equals(ModernChatConfigBase.Keys.featureRedesign_GameTabEnabled)
         || key.equals(ModernChatConfigBase.Keys.featureRedesign_TradeTabEnabled))
        {
            clientThread.invokeAtTickEnd(() -> overlay.refreshTabs());
        }
    }

    @Subscribe
    public void onLegacyChatVisibilityChangeEvent(LegacyChatVisibilityChangeEvent e) {
        if (e.isVisible() && !overlay.isLegacyShowing()) {
            overlay.hideLegacyChat(false);
        }
    }

    @Subscribe
    public void onMessageLayerOpenedEvent(MessageLayerOpenedEvent e) {
        clientThread.invoke(() -> {
            overlay.showLegacyChat();
        });
    }

    @Subscribe
    public void onMessageLayerClosedEvent(MessageLayerClosedEvent e) {
        clientThread.invoke(() -> {
            overlay.hideLegacyChat(false);
        });
    }

    @Subscribe
    public void onScriptPostFired(ScriptPostFired e) {
        if (e.getScriptId() == ScriptID.BUILD_CHATBOX) {
            clientThread.invoke(() -> {
                if (!overlay.isLegacyShowing()) {
                    overlay.hideLegacyChat(false);
                }
                // Other plugins (e.g. Chat Commands) edit MessageNodes and then call
                // refreshChat(); when that does rebuild the chatbox, re-read our tracked
                // lines now rather than waiting for the game tick sweep
                overlay.refreshTrackedLines();
            });
        }
    }

    @Subscribe
    public void onWidgetLoaded(WidgetLoaded e) {
        // If the chatbox is loaded, we can suppress original message lines
        if (e.getGroupId() == InterfaceID.CHATBOX) {
            clientThread.invoke(() -> {
                if (!overlay.isLegacyShowing()) {
                    overlay.hideLegacyChat(false);
                    loadChatSize();
                }
            });
        }
    }

    @Subscribe
    public void onWidgetClosed(WidgetClosed e) {
        // If the chatbox is loaded, we can suppress original message lines
        if (e.getGroupId() == InterfaceID.CHATBOX) {
            clientThread.invoke(() -> overlay.resetChatbox());
        }
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged e) {
        if (e.getGameState() == GameState.LOGGED_IN && !loggedIn) {
            clientThread.invoke(() -> overlay.hideLegacyChat(false));

            overlay.refreshTabs();

            clientThread.invokeAtTickEnd(() -> overlay.selectDefaultTab());

            if (mainConfig.featureToggle_StartHidden())
                clientThread.invokeAtTickEnd(() -> overlay.setHidden(true));

            loggedIn = true;
        }
        else if (e.getGameState() == GameState.LOGIN_SCREEN || e.getGameState() == GameState.HOPPING) {
            loggedIn = false;
        }
    }

    @Subscribe
    public void onGameTick(GameTick tick) {
        overlay.inputTick();
        // Full sweep per tick: the client never rebuilds the hidden chatbox, so BUILD_CHATBOX
        // does not fire for plugin edits (Chat Commands) while Modern Chat is active. Cost is
        // bounded by the per-line edit window; idle ticks exit on the tracked-line counter.
        overlay.refreshTrackedLines();
    }

    @Subscribe(priority = -3) // run after ChatMessageManager
    public void onChatMessage(ChatMessage e) {
        // Run message through filter service (replicates ChatFilterPlugin logic internally)
        String filteredMessage = messageFilterService.filterMessage(e);
        if (filteredMessage == null) {
            log.debug("Message blocked by chat filter plugin");
            return;
        }

        // Use the filtered message text
        MessageLine line = ChatUtil.createMessageLine(e, client, false, filteredMessage, rankIconService::getRankIconId);
        if (line == null) {
            log.error("Failed to parse chat message event: {}", e);
            return; // Ignore empty messages
        }

        log.debug("Chat message received: {}", line);
        overlay.addMessage(line);
    }

    @Subscribe
    public void onChatSendLockedEvent(ChatSendLockedEvent e) {
        var lockDelay = Math.max(0, messageService.getSendLockedUntil() - System.currentTimeMillis());

        ChatMessageBuilder messageBuilder = new ChatMessageBuilder()
            .append("You are sending messages too quickly. Please wait ")
            .append(Color.RED, String.format(Locale.ROOT, "%.1f", lockDelay / 1000.0))
            .append(Color.RED, " seconds")
            .append(". Your message is still in the chat input.");

        notificationService.pushChatMessage(messageBuilder);
    }

    @Subscribe
    public void onFriendsChatSync(FriendsChatSync e) {
        // Also fires when the server resyncs a channel we are already in, so only rebuild tabs on a real join/leave
        clientThread.invokeAtTickEnd(() -> overlay.refreshTabsIfModesChanged());
    }

    @Subscribe
    public void onClanChannelChanged(ClanChannelChanged e)  {
        clientThread.invokeAtTickEnd(() -> overlay.refreshTabs());
    }

    public void showLegacyChatAndHideOverlay() {
        overlay.showLegacyChat();
    }

    public void hideLegacyChatAndShowOverlay() {
        overlay.hideLegacyChat();
    }
}

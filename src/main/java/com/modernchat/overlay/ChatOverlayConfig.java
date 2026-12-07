package com.modernchat.overlay;

import com.modernchat.common.ChatMode;
import com.modernchat.common.FontStyle;
import com.modernchat.common.InputColorMode;
import com.modernchat.common.TabCloseButtonPosition;
import com.modernchat.common.TabCloseButtonVisibility;
import com.modernchat.common.TabNotificationPosition;
import com.modernchat.common.TabNotificationStyle;
import com.modernchat.draw.Padding;

import javax.annotation.Nullable;
import java.awt.Color;

public interface ChatOverlayConfig
{
    boolean isEnabled();

    boolean isStartHidden();

    boolean isHideOnSend();

    boolean isOpenTabOnIncomingPM();

    boolean isClickOutsideToClose();

    boolean isPreserveFocusOnOutsideClick();

    boolean isShowNotificationBadge();

    boolean isAllowClickThrough();

    boolean isRenderBehindInterfaces();

    boolean isFrontWhileTyping();

    boolean isAutoSelectPrivateTab();

    boolean isAutoClosePrivateTab();

    boolean isResizeable();

    FontStyle getFontStyle();

    Padding getPadding();

    int getInputLineSpacing();

    int getInputFontSize();

    Color getBackdropColor();

    Color getBorderColor();

    Color getInputBackgroundColor();

    Color getInputBorderColor();

    Color getInputShadowColor();

    InputColorMode getInputColorMode();

    Color getInputPrefixColor();

    Color getInputTextColor();

    Color getInputCaretColor();

    Color getTabBarBackgroundColor();

    int getTabFontSize();

    int getTabBadgeFontSize();

    Color getTabColor();

    Color getTabSelectedColor();

    Color getTabBorderColor();

    Color getTabBorderSelectedColor();

    Color getTabTextColor();

    Color getTabUnreadPulseToColor();

    Color getTabUnreadPulseFromColor();

    Color getTabNotificationColor();

    Color getTabNotificationTextColor();

    Color getTabCloseButtonColor();

    Color getTabCloseButtonTextColor();

    TabNotificationStyle getTabNotificationStyle();

    TabNotificationPosition getTabNotificationPosition();

    TabCloseButtonPosition getTabCloseButtonPosition();

    TabCloseButtonVisibility getTabCloseButtonVisibility();

    int getTabCloseButtonSize();

    ChatMode getDefaultChatMode();

    boolean isGameTabEnabled();

    boolean isTradeTabEnabled();

    boolean isShowTabIcons();

    MessageContainerConfig getMessageContainerConfig();

    Color getFilterButtonColor();

    Color getFilterPopupBackgroundColor();

    Color getFilterPopupBorderColor();

    Color getFilterPopupTextColor();

    Color getFilterPopupCheckboxColor();

    Color getFilterPopupCheckmarkColor();

    int getReportButtonFontSize();

    Color getReportButtonColor();

    Color getReportButtonTextColor();

    // Channel filter methods - filters are stored as a bitmask integer per ChatMode
    // A set bit means the filter type is DISABLED (hidden)
    // Pass null for chatMode to use a global/default filter set
    int getChannelFilterFlags(@Nullable ChatMode chatMode);

    void setChannelFilterFlags(@Nullable ChatMode chatMode, int flags);

    // Muted tabs - stored as comma-separated tab keys
    String getMutedTabs();

    void setMutedTabs(String mutedTabs);

    default boolean isTabMuted(String tabKey) {
        String muted = getMutedTabs();
        if (muted == null || muted.isEmpty()) {
            return false;
        }
        for (String key : muted.split(",")) {
            if (key.equals(tabKey)) {
                return true;
            }
        }
        return false;
    }

    default void setTabMuted(String tabKey, boolean muted) {
        String current = getMutedTabs();
        java.util.Set<String> mutedSet = new java.util.HashSet<>();
        if (current != null && !current.isEmpty()) {
            for (String key : current.split(",")) {
                if (!key.isEmpty()) {
                    mutedSet.add(key);
                }
            }
        }
        if (muted) {
            mutedSet.add(tabKey);
        } else {
            mutedSet.remove(tabKey);
        }
        setMutedTabs(String.join(",", mutedSet));
    }

    class Default implements ChatOverlayConfig
    {
        @Override
        public boolean isEnabled() {
            return true;
        }

        @Override
        public boolean isStartHidden() {
            return true;
        }

        @Override
        public boolean isHideOnSend() {
            return true;
        }

        @Override
        public boolean isOpenTabOnIncomingPM() {
            return false;
        }

        @Override
        public boolean isClickOutsideToClose() {
            return false;
        }

        @Override
        public boolean isPreserveFocusOnOutsideClick() {
            return true;
        }

        @Override
        public boolean isShowNotificationBadge() {
            return true;
        }

        @Override
        public boolean isAllowClickThrough() {
            return true;
        }

        @Override
        public boolean isRenderBehindInterfaces() {
            return true;
        }

        @Override
        public boolean isFrontWhileTyping() {
            return true;
        }

        @Override
        public boolean isAutoSelectPrivateTab() {
            return false;
        }

        @Override
        public boolean isResizeable() {
            return true;
        }

        @Override
        public FontStyle getFontStyle() {
            return FontStyle.RUNE;
        }

        @Override
        public Padding getPadding() {
            return new Padding(8);
        }

        @Override
        public int getInputLineSpacing() {
            return 0;
        }

        @Override
        public int getInputFontSize() {
            return 16;
        }

        @Override
        public Color getBackdropColor() {
            return new Color(0, 0, 0, 160);
        }

        @Override
        public Color getBorderColor() {
            return new Color(12, 12, 12, 0);
        }

        @Override
        public InputColorMode getInputColorMode() {
            return InputColorMode.PREFIX;
        }

        @Override
        public Color getInputPrefixColor() {
            return new Color(160, 200, 255);
        }

        @Override
        public Color getInputBackgroundColor() {
            return new Color(0, 0, 0, 200);
        }

        @Override
        public Color getInputBorderColor() {
            return new Color(255, 255, 255, 40);
        }

        @Override
        public Color getInputShadowColor() {
            return new Color(0, 0, 0, 200);
        }

        @Override
        public Color getInputTextColor() {
            return Color.WHITE;
        }

        @Override
        public Color getInputCaretColor() {
            return Color.WHITE;
        }

        @Override
        public int getTabFontSize() {
            return 16;
        }

        @Override
        public int getTabBadgeFontSize() {
            return 12;
        }

        @Override
        public Color getTabBarBackgroundColor() {
            return new Color(0, 0, 0, 80);
        }

        @Override
        public Color getTabColor() {
            return new Color(35, 35, 35, 180);
        }

        @Override
        public Color getTabSelectedColor() {
            return new Color(60, 60, 60, 220);
        }

        @Override
        public Color getTabBorderColor() {
            return new Color(255, 255, 255, 70);
        }

        @Override
        public Color getTabBorderSelectedColor() {
            return new Color(255, 255, 255, 140);
        }

        @Override
        public Color getTabTextColor() {
            return Color.WHITE;
        }

        @Override
        public Color getTabUnreadPulseToColor() {
            return new Color(255,180,60);
        }

        @Override
        public Color getTabUnreadPulseFromColor() {
            return Color.WHITE;
        }

        @Override
        public Color getTabNotificationColor() {
            return new Color(200, 60, 60, 230);
        }

        @Override
        public Color getTabNotificationTextColor() {
            return Color.WHITE;
        }

        @Override
        public Color getTabCloseButtonColor() {
            return new Color(200, 60, 60, 230);
        }

        @Override
        public Color getTabCloseButtonTextColor() {
            return Color.WHITE;
        }

        @Override
        public TabNotificationStyle getTabNotificationStyle() {
            return TabNotificationStyle.COUNT;
        }

        @Override
        public TabNotificationPosition getTabNotificationPosition() {
            return TabNotificationPosition.RIGHT;
        }

        @Override
        public TabCloseButtonPosition getTabCloseButtonPosition() {
            return TabCloseButtonPosition.RIGHT;
        }

        @Override
        public TabCloseButtonVisibility getTabCloseButtonVisibility() {
            return TabCloseButtonVisibility.ALWAYS;
        }

        @Override
        public int getTabCloseButtonSize() {
            return 13;
        }

        @Override
        public ChatMode getDefaultChatMode() {
            return ChatMode.PUBLIC;
        }

        @Override
        public boolean isAutoClosePrivateTab() {
            return false;
        }

        @Override
        public boolean isGameTabEnabled() {
            return true;
        }

        @Override
        public boolean isTradeTabEnabled() {
            return true;
        }

        @Override
        public boolean isShowTabIcons() {
            return true;
        }

        @Override
        public MessageContainerConfig getMessageContainerConfig() {
            return new MessageContainerConfig.Default();
        }

        @Override
        public Color getFilterButtonColor() {
            return Color.WHITE;
        }

        @Override
        public Color getFilterPopupBackgroundColor() {
            return new Color(35, 35, 35, 240);
        }

        @Override
        public Color getFilterPopupBorderColor() {
            return new Color(80, 80, 80);
        }

        @Override
        public Color getFilterPopupTextColor() {
            return Color.WHITE;
        }

        @Override
        public Color getFilterPopupCheckboxColor() {
            return new Color(40, 40, 40);
        }

        @Override
        public Color getFilterPopupCheckmarkColor() {
            return new Color(100, 200, 100);
        }

        @Override
        public int getReportButtonFontSize() {
            return -1;
        }

        @Override
        public Color getReportButtonColor() {
            return new Color(180, 40, 40);
        }

        @Override
        public Color getReportButtonTextColor() {
            return Color.WHITE;
        }

        @Override
        public int getChannelFilterFlags(@Nullable ChatMode chatMode) {
            return 0; // All filters enabled by default (no bits set)
        }

        @Override
        public void setChannelFilterFlags(@Nullable ChatMode chatMode, int flags) {
            // No-op in default implementation
        }

        @Override
        public String getMutedTabs() {
            return ""; // No tabs muted by default
        }

        @Override
        public void setMutedTabs(String mutedTabs) {
            // No-op in default implementation
        }
    }
}

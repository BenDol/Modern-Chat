package com.modernchat;

import com.modernchat.common.ChatMode;
import com.modernchat.common.FontStyle;
import com.modernchat.common.InputColorMode;
import com.modernchat.common.Sfx;
import com.modernchat.common.TabCloseButtonPosition;
import com.modernchat.common.TabCloseButtonVisibility;
import com.modernchat.common.TabNotificationPosition;
import com.modernchat.common.TabNotificationStyle;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

import java.awt.Color;
import java.awt.event.KeyEvent;

@ConfigGroup(ModernChatConfig.GROUP)
public interface ModernChatConfig extends Config, ModernChatConfigBase
{
    /* ------------ Sections ------------ */

    @ConfigSection(
        name = "Modern Design (beta)",
        description = "Modern Chat redesign settings",
        position = 0,
        closedByDefault = false
    )
    String modernChatSection = "modernChatSection";

    @ConfigSection(
        name = "Modern Design Style",
        description = "Modern Chat style settings (Modern Design must be enabled)",
        position = 1,
        closedByDefault = true
    )
    String modernChatStyleSection = "modernChatStyleSection";

    @ConfigSection(
        name = "General",
        description = "General settings for Modern Chat",
        position = 2,
        closedByDefault = false
    )
    String generalSection = "generalSection";

    @ConfigSection(
        name = "Chat Toggle",
        description = "Show/hide chat with a hotkey",
        position = 3,
        closedByDefault = false
    )
    String toggleChatSection = "toggleChatSection";

    @ConfigSection(
        name = "Peek Overlay",
        description = "Show a peek overlay when chat is hidden",
        position = 4,
        closedByDefault = true
    )
    String peekOverlaySection = "peekOverlaySection";

    @ConfigSection(
        name = "Filters",
        description = "Apply chat filters from other plugins to Modern Chat",
        position = 5,
        closedByDefault = true
    )
    String filtersSection = "filtersSection";

    @ConfigSection(
        name = "Chat Commands",
        description = "Custom chat commands for quick actions",
        position = 6,
        closedByDefault = true
    )
    String commandsSection = "commandsSection";

    @ConfigSection(
        name = "Notifications",
        description = "Notification settings for chat events",
        position = 7,
        closedByDefault = true
    )
    String notificationsSection = "notificationsSection";

    @ConfigSection(
        name = "Message History",
        description = "Cycle through your message history",
        position = 8,
        closedByDefault = true
    )
    String messageHistorySection = "messageHistorySection";

    /* ------------ Feature: Example ------------ */

    @ConfigItem(
        keyName = Keys.featureExample_Enabled,
        name = "Enable",
        description = "Enable the chat toggle feature",
        position = 0,
        hidden = true // This is just an example, not a real feature
    )
    @Override
    default boolean featureExample_Enabled() {
        return false;
    }

    /* ------------ Modern Chat ------------ */

    @ConfigItem(
        keyName = Keys.featureRedesign_Enabled,
        name = "Enable",
        description = "Enable Modern Chat redesign",
        warning = "This is a beta feature and may not work as expected for all features. " +
                  "Feel free to give it a go, but be aware that some features may not be fully functional yet.",
        position = 0,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_Enabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_DefaultChatMode,
        name = "Default Chat Mode",
        description = "The tab shown at login. Public (and Private) open the All tab; a channel that is still loading at login opens once it loads.",
        position = 1,
        section = modernChatSection
    )
    @Override
    default ChatMode featureRedesign_DefaultChatMode() {
        return ChatMode.PUBLIC;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_OpenTabOnIncomingPM,
        name = "Open Tab on Incoming PM",
        description = "Open a new tab when receiving a private message",
        position = 2,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_OpenTabOnIncomingPM() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_PrefixChatType,
        name = "Show Type",
        description = "Prefix messages with their chat type (e.g. [Clan], [System], etc.)",
        position = 3,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_MessageContainer_PrefixChatType() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_ShowTimestamp,
        name = "Show Timestamp",
        description = "Show timestamps in the message container",
        position = 4,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_MessageContainer_ShowTimestamp() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_Resizeable,
        name = "Resizeable",
        description = "Allow resizing the chat window",
        position = 5,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_Resizeable() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_Scrollable,
        name = "Scrollable",
        description = "Allow scrolling in the message container",
        position = 6,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_MessageContainer_Scrollable() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ClickOutsideToClose,
        name = "Click Outside Closes",
        description = "Close chat by clicking outside the chat area",
        position = 7,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_ClickOutsideToClose() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_PreserveFocusOnOutsideClick,
        name = "Preserve Focus On Outside Click",
        description = "Keep chat input focused when clicking away from the input box, both within the chat area (including click-through clicks) and outside it (outside clicks close the chat instead when 'Click Outside Closes' is enabled)",
        position = 8,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_PreserveFocusOnOutsideClick() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ShowNotificationBadge,
        name = "Show Notification Badge",
        description = "Show a notification badge on the tab button when there are unread messages",
        position = 9,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_ShowNotificationBadge() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_AllowClickThrough,
        name = "Allow Click-Through",
        description = "Allow clicking through the chat overlay to interact with game elements",
        position = 10,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_AllowClickThrough() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_AutoSelectPrivateTab,
        name = "Auto Select Private Tab",
        description = "Automatically select the private chat tab when receiving a private message",
        position = 11,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_AutoSelectPrivateTab() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_AutoClosePrivateTab,
        name = "Auto Close Private Tab",
        description = "Automatically close private message tabs when sending a message",
        position = 12,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_AutoClosePrivateTab() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ShowNpc,
        name = "Show NPC Messages",
        description = "Show NPC messages in the chat",
        position = 13,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_ShowNpc() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_GameTabEnabled,
        name = "Game Tab",
        description = "Show a dedicated Game tab for game messages",
        position = 14,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_GameTabEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TradeTabEnabled,
        name = "Trade Tab",
        description = "Show a dedicated Trade tab for trade messages",
        position = 15,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_TradeTabEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ShowTabIcons,
        name = "Show Tab Icons",
        description = "Show player icons (ironman, moderator, etc.) in private message tab titles",
        position = 16,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_ShowTabIcons() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_RenderBehindInterfaces,
        name = "Render Behind Interfaces",
        description = "Draw the chat behind game interfaces such as the bank, matching the vanilla chatbox behavior",
        position = 21,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_RenderBehindInterfaces() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_FrontWhileTyping,
        name = "Front While Typing",
        description = "Temporarily bring the chat back above interfaces while the chat input is focused (only applies when Render Behind Interfaces is enabled)",
        position = 22,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_FrontWhileTyping() {
        return true;
    }

    /* ------------ Modern Chat Style ------------ */

    @ConfigItem(
        keyName = Keys.featureRedesign_FontStyle,
        name = "Font Style",
        description = "Font style for the outer chat text like input, tabs, etc (see Line Font Style for message text)",
        position = 1,
        section = modernChatStyleSection
    )
    @Override
    default FontStyle featureRedesign_FontStyle() {
        return FontStyle.IBM_PLEX_BOLD;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_InputFontSize,
        name = "Input Font Size",
        description = "Font size for the input field",
        position = 2,
        section = modernChatStyleSection
    )
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_InputFontSize() {
        return 15;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabFontSize,
        name = "Tab Font Size",
        description = "Font size for tabs in the tab bar",
        position = 3,
        section = modernChatStyleSection
    )
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_TabFontSize() {
        return 14;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabBadgeFontSize,
        name = "Badge Font Size",
        description = "Font size for the notification badge on tabs",
        position = 4,
        section = modernChatStyleSection
    )
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_TabBadgeFontSize() {
        return 11;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_LineFontStyle,
        name = "Message Font Style",
        description = "Font style for messages in the message container",
        position = 5,
        section = modernChatStyleSection
    )
    @Override
    default FontStyle featureRedesign_MessageContainer_LineFontStyle() {
        return FontStyle.IBM_PLEX_MED;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_LineFontSize,
        name = "Message Font Size",
        description = "Font size for messages in the message container",
        position = 6,
        section = modernChatStyleSection
    )
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_MessageContainer_LineFontSize() {
        return 15;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_Padding,
        name = "Padding",
        description = "Padding around the chat view port",
        position = 7,
        section = modernChatStyleSection
    )
    @Range(max = 200)
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_Padding() {
        return 10;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_DrawScrollbar,
        name = "Draw Scrollbar",
        description = "Draw a scrollbar in the message container",
        position = 8,
        section = modernChatStyleSection
    )
    @Override
    default boolean featureRedesign_MessageContainer_DrawScrollbar() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_BottomAlign,
        name = "Bottom-Align Messages",
        description = "Anchor messages to the bottom of the message container when it is not full, like the vanilla chatbox",
        position = 59,
        section = modernChatStyleSection
    )
    @Override
    default boolean featureRedesign_MessageContainer_BottomAlign() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_ScrollbarWidth,
        name = "Scrollbar Width",
        description = "Width of the scrollbar in the message container",
        position = 9,
        section = modernChatStyleSection
    )
    @Range(max = 100)
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_MessageContainer_ScrollbarWidth() {
        return 5;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_BackdropColor,
        name = "Backdrop Color",
        description = "Color for the chat backdrop",
        position = 10,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_BackdropColor() {
        return new Color(12, 17, 22, 92);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_BorderColor,
        name = "Border Color",
        description = "Border color for the chat view",
        position = 11,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_BorderColor() {
        return new Color(255, 255, 255, 56);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_InputColorMode,
        name = "Input Color Mode",
        description = "Which parts of the input line use the target channel's chat color: " +
                      "PREFIX colors the player name, TEXT colors the typed message, BOTH colors both, " +
                      "OFF uses the static input colors below for everything",
        position = 12,
        section = modernChatStyleSection
    )
    @Override
    default InputColorMode featureRedesign_InputColorMode() {
        return InputColorMode.PREFIX;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_InputPrefixColor,
        name = "Input Prefix Color",
        description = "Color for the input prefix name",
        position = 13,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_InputPrefixColor() {
        return new Color(94, 234, 212);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_InputBackgroundColor,
        name = "Input Background Color",
        description = "Background color for the input field",
        position = 14,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_InputBackgroundColor() {
        return new Color(8, 12, 16, 150);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_InputBorderColor,
        name = "Input Border Color",
        description = "Border color for the input field",
        position = 15,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_InputBorderColor() {
        return new Color(255, 255, 255, 60);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_InputShadowColor,
        name = "Input Shadow Color",
        description = "Shadow color for the input field",
        position = 16,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_InputShadowColor() {
        return new Color(0, 0, 0, 170);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_InputTextColor,
        name = "Input Text Color",
        description = "Text color for the input field",
        position = 17,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_InputTextColor() {
        return Color.WHITE;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_InputCaretColor,
        name = "Input Caret Color",
        description = "Caret (cursor) color for the input field",
        position = 18,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_InputCaretColor() {
        return new Color(94, 234, 212);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabBarBackgroundColor,
        name = "Tab Bar Background Color",
        description = "Background color for the tab bar",
        position = 19,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabBarBackgroundColor() {
        return new Color(0, 0, 0, 0);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabColor,
        name = "Tab Color",
        description = "Color for inactive tabs in the tab bar",
        position = 20,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabColor() {
        return new Color(255, 255, 255, 20);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabSelectedColor,
        name = "Tab Selected Color",
        description = "Color for the selected tab in the tab bar",
        position = 21,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabSelectedColor() {
        return new Color(15, 118, 110, 200);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabBorderColor,
        name = "Tab Border Color",
        description = "Border color for the tab bar",
        position = 22,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabBorderColor() {
        return new Color(255, 255, 255, 16);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabBorderSelectedColor,
        name = "Tab Border Selected Color",
        description = "Border color for the selected tab in the tab bar",
        position = 23,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabBorderSelectedColor() {
        return new Color(94, 234, 212, 170);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabTextColor,
        name = "Tab Text Color",
        description = "Text color for tabs in the tab bar",
        position = 24,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabTextColor() {
        return Color.WHITE;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabUnreadPulseToColor,
        name = "Unread Pulse To Color",
        description = "Color to pulse to when a tab has unread messages",
        position = 25,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabUnreadPulseToColor() {
        return new Color(94, 234, 212);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabUnreadPulseFromColor,
        name = "Unread Pulse From Color",
        description = "Color to pulse from when a tab has unread messages",
        position = 26,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabUnreadPulseFromColor() {
        return Color.WHITE;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabNotificationColor,
        name = "Tab Notification Color",
        description = "Color for the tab notification (e.g. when a new message arrives)",
        position = 27,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabNotificationColor() {
        return new Color(244, 63, 94, 245);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabNotificationTextColor,
        name = "Tab Notification Text Color",
        description = "Text color for the tab notification",
        position = 28,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabNotificationTextColor() {
        return Color.WHITE;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabNotificationPosition,
        name = "Tab Notification Position",
        description = "Where a tab shows its unread notification: left or right of the name, or over the tab's top right corner",
        position = 28,
        section = modernChatStyleSection
    )
    @Override
    default TabNotificationPosition featureRedesign_TabNotificationPosition() {
        return TabNotificationPosition.RIGHT;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabNotificationStyle,
        name = "Tab Notification Style",
        description = "Show the number of unread messages, or just a dot",
        position = 28,
        section = modernChatStyleSection
    )
    @Override
    default TabNotificationStyle featureRedesign_TabNotificationStyle() {
        return TabNotificationStyle.COUNT;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabCloseButtonColor,
        name = "Tab Close Button Color",
        description = "Color for the tab close button",
        position = 29,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabCloseButtonColor() {
        return new Color(255, 255, 255, 26);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabCloseButtonTextColor,
        name = "Tab Close Text Color",
        description = "Text color for the tab close button",
        position = 30,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TabCloseButtonTextColor() {
        return new Color(255, 255, 255, 200);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabCloseButtonPosition,
        name = "Tab Close Button Position",
        description = "Which side of the tab the close button is on",
        position = 30,
        section = modernChatStyleSection
    )
    @Override
    default TabCloseButtonPosition featureRedesign_TabCloseButtonPosition() {
        return TabCloseButtonPosition.RIGHT;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabCloseButtonSize,
        name = "Tab Close Button Size",
        description = "Size of the tab close button",
        position = 30,
        section = modernChatStyleSection
    )
    @Range(min = 8, max = 32)
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_TabCloseButtonSize() {
        return 13;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TabCloseButtonVisibility,
        name = "Tab Close Button Visibility",
        description = "Always show the tab close button, or only while the mouse is over the tab. Tabs can also be closed from the right-click menu.",
        position = 30,
        section = modernChatStyleSection
    )
    @Override
    default TabCloseButtonVisibility featureRedesign_TabCloseButtonVisibility() {
        return TabCloseButtonVisibility.ALWAYS;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_FilterButtonColor,
        name = "Filter Button Color",
        description = "Color for the filter button icon",
        position = 31,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_FilterButtonColor() {
        return new Color(211, 221, 230);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_FilterPopupBackgroundColor,
        name = "Filter Popup Background",
        description = "Background color for the filter popup",
        position = 32,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_FilterPopupBackgroundColor() {
        return new Color(12, 17, 22, 240);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_FilterPopupBorderColor,
        name = "Filter Popup Border",
        description = "Border color for the filter popup",
        position = 33,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_FilterPopupBorderColor() {
        return new Color(94, 234, 212, 110);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_FilterPopupTextColor,
        name = "Filter Popup Text",
        description = "Text color for filter popup labels",
        position = 34,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_FilterPopupTextColor() {
        return Color.WHITE;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_FilterPopupCheckboxColor,
        name = "Filter Popup Checkbox",
        description = "Background color for filter popup checkboxes",
        position = 35,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_FilterPopupCheckboxColor() {
        return new Color(34, 48, 58);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_FilterPopupCheckmarkColor,
        name = "Filter Popup Checkmark",
        description = "Checkmark color for filter popup checkboxes",
        position = 36,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_FilterPopupCheckmarkColor() {
        return new Color(94, 234, 212);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ReportButtonFontSize,
        name = "Report Button Font Size",
        description = "Font size for the report / session timer button text (-1 = use input font size)",
        position = 37,
        section = modernChatStyleSection
    )
    @Range(min = -1, max = 48)
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_ReportButtonFontSize() {
        return 12;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ReportButtonColor,
        name = "Report Button Color",
        description = "Background color for the report / session timer button",
        position = 38,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_ReportButtonColor() {
        return new Color(0, 0, 0, 0);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ReportButtonTextColor,
        name = "Report Button Text Color",
        description = "Text color for the report / session timer button",
        position = 39,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_ReportButtonTextColor() {
        return new Color(211, 221, 230);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_OffsetX,
        name = "Message Offset X",
        description = "Horizontal offset for the message container",
        position = 40,
        section = modernChatStyleSection
    )
    @Range(min = -500, max = 500)
    @Override
    default int featureRedesign_MessageContainer_OffsetX() {
        return 0;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_OffsetY,
        name = "Message Offset Y",
        description = "Vertical offset for the message container",
        position = 41,
        section = modernChatStyleSection
    )
    @Range(min = -500, max = 500)
    @Override
    default int featureRedesign_MessageContainer_OffsetY() {
        return 0;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_Margin,
        name = "Message Margin",
        description = "Margin around the message container",
        position = 42,
        section = modernChatStyleSection
    )
    @Range(min = -500, max = 500)
    @Override
    default int featureRedesign_MessageContainer_Margin() {
        return 0;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_PaddingTop,
        name = "Message Padding Top",
        description = "Padding at the top of the message container",
        position = 43,
        section = modernChatStyleSection
    )
    @Range(min = -500, max = 500)
    @Override
    default int featureRedesign_MessageContainer_PaddingTop() {
        return 6;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_PaddingLeft,
        name = "Message Padding Left",
        description = "Padding at the left of the message container",
        position = 44,
        section = modernChatStyleSection
    )
    @Range(min = -500, max = 500)
    @Override
    default int featureRedesign_MessageContainer_PaddingLeft() {
        return 8;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_PaddingBottom,
        name = "Message Padding Bottom",
        description = "Padding at the bottom of the message container",
        position = 45,
        section = modernChatStyleSection
    )
    @Range(min = -500, max = 500)
    @Override
    default int featureRedesign_MessageContainer_PaddingBottom() {
        return 6;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_PaddingRight,
        name = "Message Padding Right",
        description = "Padding at the right of the message container",
        position = 46,
        section = modernChatStyleSection
    )
    @Range(min = -500, max = 500)
    @Override
    default int featureRedesign_MessageContainer_PaddingRight() {
        return 4;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_LineSpacing,
        name = "Line Spacing",
        description = "Extra vertical space between every line of text, including the wrapped lines of a long message",
        position = 47,
        section = modernChatStyleSection
    )
    @Range(max = 100)
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_MessageContainer_LineSpacing() {
        return 0;
    }

    // Shares Line Spacing's position; RuneLite orders equal positions by name, so it lists right after it
    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_MessageSpacing,
        name = "Message Spacing",
        description = "Extra vertical space between messages. The wrapped lines of one message stay together.",
        position = 47,
        section = modernChatStyleSection
    )
    @Range(max = 50)
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_MessageContainer_MessageSpacing() {
        return 3;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_ScrollStep,
        name = "Message Scroll Step",
        description = "Number of pixels to scroll when using the mouse wheel",
        position = 48,
        section = modernChatStyleSection
    )
    @Range(max = 120)
    @Override
    default int featureRedesign_MessageContainer_ScrollStep() {
        return 32;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_TextShadow,
        name = "Message Text Shadow",
        description = "Shadow effect for text in the message container",
        position = 49,
        section = modernChatStyleSection
    )
    @Range(max = 32)
    @Override
    default int featureRedesign_MessageContainer_TextShadow() {
        return 1;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_TextOutline,
        name = "Message Text Outline",
        description = "Outline thickness for message text (0 = off; combines with the text shadow when both are set)",
        position = 50,
        section = modernChatStyleSection
    )
    @Range(max = 10)
    @Units(Units.PIXELS)
    @Override
    default int featureRedesign_MessageContainer_TextOutline() {
        return 1;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_BackdropColor,
        name = "Message Backdrop Color",
        description = "Color for the message container backdrop",
        position = 51,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_MessageContainer_BackdropColor() {
        return new Color(12, 17, 22, 0);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_BorderColor,
        name = "Message Border Color",
        description = "Color for the message container border",
        position = 52,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_MessageContainer_BorderColor() {
        return new Color(0, 0, 0, 0);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_ShadowColor,
        name = "Message Shadow Color",
        description = "Shadow color for the message container",
        position = 53,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_MessageContainer_ShadowColor() {
        return new Color(0, 0, 0, 150);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_ScrollbarTrackColor,
        name = "Scrollbar Track Color",
        description = "Color for the scrollbar track in the message container",
        position = 54,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_MessageContainer_ScrollbarTrackColor() {
        return new Color(255, 255, 255, 14);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_MessageContainer_ScrollbarThumbColor,
        name = "Scrollbar Thumb Color",
        description = "Color for the scrollbar thumb in the message container",
        position = 55,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_MessageContainer_ScrollbarThumbColor() {
        return new Color(94, 234, 212, 150);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TimestampColor,
        name = "Timestamp Color",
        description = "Color for message timestamps. Set fully transparent to use line color.",
        position = 56,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TimestampColor() {
        return new Color(211, 221, 230);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_TypePrefixColor,
        name = "Type Prefix Color",
        description = "Color for message type prefixes ([Clan], [System], etc.). Set fully transparent to use line color.",
        position = 57,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_TypePrefixColor() {
        return new Color(94, 234, 212);
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_NameColor,
        name = "Name Color",
        description = "Color for sender names in chat messages. Set fully transparent to use message color.",
        position = 58,
        section = modernChatStyleSection
    )
    @Alpha
    @Override
    default Color featureRedesign_NameColor() {
        return Color.WHITE;
    }

    /* ------------ General Settings ------------ */

    @Override default Color getWelcomeColor() { return general_WelcomeChatColor(); }
    @Override default Color getPublicColor() { return general_PublicChatColor(); }
    @Override default Color getPrivateColor() { return general_PrivateChatColor(); }
    @Override default Color getFriendColor() { return general_FriendsChatColor(); }
    @Override default Color getClanColor() { return general_ClanChatColor(); }
    @Override default Color getSystemColor() { return general_SystemChatColor(); }
    @Override default Color getTradeColor() { return general_TradeChatColor(); }

    @ConfigItem(
        keyName = Keys.general_AnchorPrivateChat,
        name = "Anchor Private Chat",
        description = "Anchor the split private chat window to the top of the chatbox",
        position = 1,
        section = generalSection
    )
    @Override
    default boolean general_AnchorPrivateChat() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.general_AnchorPrivateChatOffsetX,
        name = "Anchor Offset X",
        description = "Horizontal offset for the private chat anchor",
        position = 3,
        section = generalSection
    )
    @Range(min = -500, max = 500)
    @Units(Units.PIXELS)
    @Override
    default int general_AnchorPrivateChatOffsetX() {
        return 0;
    }

    @ConfigItem(
        keyName = Keys.general_AnchorPrivateChatOffsetY,
        name = "Anchor Offset Y",
        description = "Vertical offset for the private chat anchor",
        position = 4,
        section = generalSection
    )
    @Range(min = -500, max = 500)
    @Units(Units.PIXELS)
    @Override
    default int general_AnchorPrivateChatOffsetY() {
        return 30;
    }

    @ConfigItem(
        keyName = Keys.general_HelperNotifications,
        name = "Helper Notifications",
        description = "Show notifications for helper messages in the chat",
        position = 5,
        section = generalSection
    )
    @Override
    default boolean general_HelperNotifications() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.general_ChatWithMenuEnabled,
        name = "Show 'Chat with' Menu Option",
        description = "Show the 'Chat with' option when right-clicking a player (in chat, friends list or world). Disable to remove this menu entry.",
        position = 6,
        section = generalSection
    )
    @Override
    default boolean general_ChatWithMenuEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ShowReportButton,
        name = "Show Report Button",
        description = "Show the report button in the chat input box",
        position = 19,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_ShowReportButton() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureRedesign_ShowSessionTimer,
        name = "Session Timer",
        description = "Show a session timer in the chat input box (replaces report button text when report button is enabled)",
        position = 20,
        section = modernChatSection
    )
    @Override
    default boolean featureRedesign_ShowSessionTimer() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.general_UseChatColorsPlugin,
        name = "Use Chat Colors Plugin",
        description = "Use the Chat Colors plugin's colors for chat channels when available, instead of the colors below",
        position = 7,
        section = generalSection
    )
    @Override
    default boolean general_UseChatColorsPlugin() {
        return false;
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.general_PublicChatColor,
        name = "Public Chat Color",
        description = "Color for public chat messages",
        position = 8,
        section = generalSection
    )
    @Override
    default Color general_PublicChatColor() {
        return new Color(233, 240, 245);
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.general_FriendsChatColor,
        name = "Friends Chat Color",
        description = "Color for friends chat messages",
        position = 9,
        section = generalSection
    )
    @Override
    default Color general_FriendsChatColor() {
        return new Color(125, 245, 180);
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.general_ClanChatColor,
        name = "Clan Chat Color",
        description = "Color for clan chat messages",
        position = 10,
        section = generalSection
    )
    @Override
    default Color general_ClanChatColor() {
        return new Color(134, 208, 255);
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.general_ClanGuestChatColor,
        name = "Clan Guest Chat Color",
        description = "Color for guest clan chat messages. Set fully transparent to use the Clan Chat Color.",
        position = 11,
        section = generalSection
    )
    @Override
    default Color general_ClanGuestChatColor() {
        return new Color(200, 184, 255);
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.general_PrivateChatColor,
        name = "Private Chat Color",
        description = "Color for private chat messages",
        position = 12,
        section = generalSection
    )
    @Override
    default Color general_PrivateChatColor() {
        return new Color(255, 166, 225);
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.general_SystemChatColor,
        name = "System Chat Color",
        description = "Color for system chat messages",
        position = 13,
        section = generalSection
    )
    @Override
    default Color general_SystemChatColor() {
        return new Color(211, 221, 230);
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.general_WelcomeChatColor,
        name = "Welcome Chat Color",
        description = "Color for welcome chat messages",
        position = 14,
        section = generalSection
    )
    @Override
    default Color general_WelcomeChatColor() {
        return new Color(94, 234, 212);
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.general_TradeChatColor,
        name = "Trade Chat Color",
        description = "Color for trade chat messages",
        position = 15,
        section = generalSection
    )
    @Override
    default Color general_TradeChatColor() {
        return new Color(255, 210, 122);
    }

    /* ------------ Feature: Toggle Chat ------------ */

    @ConfigItem(
        keyName = Keys.featureToggle_Enabled,
        name = "Enable",
        description = "Enable the chat toggle feature",
        position = 0,
        section = toggleChatSection
    )
    @Override
    default boolean featureToggle_Enabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureToggle_ToggleKey,
        name = "Toggle hotkey",
        description = "Key used to show/hide the chatbox",
        position = 1,
        section = toggleChatSection
    )
    @Override
    default Keybind featureToggle_ToggleKey() {
        return new Keybind(KeyEvent.VK_ENTER, 0);
    }

    @ConfigItem(
        keyName = Keys.featureToggle_OpenOnTypedKeys,
        name = "Open Chat On / : !",
        description = "Pressing /, : or ! while the chat is hidden or unfocused opens the chat, keeping the key you pressed",
        position = 2,
        section = toggleChatSection
    )
    @Override
    default boolean featureToggle_OpenOnTypedKeys() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featureToggle_AutoHideOnSend,
        name = "Auto-hide on send",
        description = "Hide chat automatically after sending a message",
        position = 3,
        section = toggleChatSection
    )
    @Override
    default boolean featureToggle_AutoHideOnSend() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureToggle_EscapeHides,
        name = "Hide hotkey",
        description = "Key used to hide the chatbox. Clear (Backspace in the binder) to disable. Respects RuneLite's Key Remapping plugin.",
        position = 4,
        section = toggleChatSection
    )
    @Override
    default Keybind featureToggle_EscapeHides() {
        return new Keybind(KeyEvent.VK_ESCAPE, 0);
    }

    @ConfigItem(
        keyName = Keys.featureToggle_StartHidden,
        name = "Start hidden",
        description = "Hide the chatbox when the plugin starts",
        position = 5,
        section = toggleChatSection
    )
    @Override
    default boolean featureToggle_StartHidden() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureToggle_LockCameraWhenVisible,
        name = "Lock camera keys",
        description = "Lock the camera key arrows when chat is visible",
        position = 6,
        section = toggleChatSection
    )
    @Override
    default boolean featureToggle_LockCameraWhenVisible() {
        return false;
    }

    /* ------------ Filters ------------ */

    @ConfigItem(
        keyName = Keys.filters_Enabled,
        name = "Enable Filters",
        description = "Apply chat filters from other plugins to Modern Chat",
        position = 0,
        section = filtersSection
    )
    @Override
    default boolean filters_Enabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.filters_ChatFilterEnabled,
        name = "Chat Filter",
        description = "Apply the Chat Filter plugin's word/regex filtering and duplicate collapse",
        position = 1,
        section = filtersSection
    )
    @Override
    default boolean filters_ChatFilterEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.filters_AreaMuteEnabled,
        name = "Area Mute",
        description = "Apply the Area Mute plugin's region-based message blocking",
        position = 2,
        section = filtersSection
    )
    @Override
    default boolean filters_AreaMuteEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.filters_SpamCorpusEnabled,
        name = "Spam Corpus",
        description = "Hide messages whose text was marked as spam via the chat right-click menu",
        position = 3,
        section = filtersSection
    )
    @Override
    default boolean filters_SpamCorpusEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.filters_VanillaTabFilterEnabled,
        name = "Vanilla Tab Filter",
        description = "Honour the OSRS Game-tab filter (On/Filtered): Filtered hides flavor text like 'You catch a shrimp.'",
        position = 4,
        section = filtersSection
    )
    @Override
    default boolean filters_VanillaTabFilterEnabled() {
        return true;
    }

    /* ------------ Feature: Peek Overlay ------------ */

    @ConfigItem(
        keyName = Keys.featurePeek_Enabled,
        name = "Enable",
        description = "Enable the peek overlay feature",
        position = 0,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_Enabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_FollowChatBox,
        name = "Follow Chat Box",
        description = "Follow the Chat Box position",
        position = 1,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_FollowChatBox() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_ShowPrivateMessages,
        name = "Show Private Messages",
        description = "Show private messages in the peek overlay",
        position = 2,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_ShowPrivateMessages() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_HideSplitPrivateMessages,
        name = "Hide Split Private Messages",
        description = "Hide split private messages when peek overlay is visible",
        position = 3,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_HideSplitPrivateMessages() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_ShowBroadcasts,
        name = "Show Broadcasts",
        description = "Keep game broadcasts and the system update timer visible above the peek overlay while the chat is hidden",
        position = 29,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_ShowBroadcasts() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_ShowTimestamp,
        name = "Show Timestamp",
        description = "Show timestamps in the peek overlay",
        position = 4,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_ShowTimestamp() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_PrefixChatTypes,
        name = "Show Type",
        description = "Prefix messages with their chat type in the peek overlay",
        position = 5,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_PrefixChatTypes() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_ShowNpcMessages,
        name = "Show NPC Messages",
        description = "Show NPC messages in the peek overlay",
        position = 6,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_ShowNpcMessages() {
        return false;
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.featurePeek_BackgroundColor,
        name = "Background Color",
        description = "Background color for the peek overlay",
        position = 7,
        section = peekOverlaySection
    )
    @Override
    default Color featurePeek_BackgroundColor() {
        return new Color(0, 0, 0, 0);
    }

    @Alpha
    @ConfigItem(
        keyName = Keys.featurePeek_BorderColor,
        name = "Border Color",
        description = "Border color for the peek overlay",
        position = 8,
        section = peekOverlaySection
    )
    @Override
    default Color featurePeek_BorderColor() {
        return new Color(0, 0, 0, 0);
    }

    @ConfigItem(
        keyName = Keys.featurePeek_FontStyle,
        name = "Font Style",
        description = "Font style for the peek overlay",
        position = 9,
        section = peekOverlaySection
    )
    @Override
    default FontStyle featurePeek_FontStyle() {
        return FontStyle.IBM_PLEX_BOLD;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_FontSize,
        name = "Font Size",
        description = "Font size for the peek overlay",
        position = 10,
        section = peekOverlaySection
    )
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_FontSize() {
        return 15;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_TextShadow,
        name = "Text Shadow",
        description = "Shadow offset for text in the peek overlay",
        position = 11,
        section = peekOverlaySection
    )
    @Range(min = 0, max = 10)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_TextShadow() {
        return 1;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_TextOutline,
        name = "Text Outline",
        description = "Outline thickness for peek overlay text (0 = off; combines with the text shadow when both are set)",
        position = 12,
        section = peekOverlaySection
    )
    @Range(max = 10)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_TextOutline() {
        return 1;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_OffsetX,
        name = "Offset X",
        description = "Horizontal offset for the peek overlay",
        position = 13,
        section = peekOverlaySection
    )
    @Range(min = -500, max = 500)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_OffsetX() {
        return 0;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_OffsetY,
        name = "Offset Y",
        description = "Vertical offset for the peek overlay",
        position = 14,
        section = peekOverlaySection
    )
    @Range(min = -500, max = 500)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_OffsetY() {
        return 0;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_Padding,
        name = "Padding",
        description = "Padding around the text in the peek overlay",
        position = 15,
        section = peekOverlaySection
    )
    @Range(min = 0, max = 100)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_Padding() {
        return 14;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_MarginRight,
        name = "Margin Right",
        description = "Right margin for the peek overlay (apply a background color to see effect)",
        position = 16,
        section = peekOverlaySection
    )
    @Range(min = -500, max = 500)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_MarginRight() {
        return 0;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_MarginBottom,
        name = "Margin Bottom",
        description = "Bottom margin for the peek overlay (apply a background color to see effect)",
        position = 17,
        section = peekOverlaySection
    )
    @Range(min = -500, max = 500)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_MarginBottom() {
        return 0;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_FadeEnabled,
        name = "Fade Enabled",
        description = "Enable fade-in/out effect for the peek overlay (overlay will automatically reappear when a message is received)",
        position = 18,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_FadeEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_FadePerLine,
        name = "Fade Lines Individually",
        description = "Fade each peek message line individually once it reaches the fade delay, instead of fading the whole overlay at once",
        position = 19,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_FadePerLine() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_FadeDelay,
        name = "Fade Delay (s)",
        description = "Delay (seconds) of inactivity before fading in/out the peek overlay",
        position = 20,
        section = peekOverlaySection
    )
    @Override
    default int featurePeek_FadeDelay() {
        return 10;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_FadeDuration,
        name = "Fade Duration (ms)",
        description = "Duration (ms) for fade-in/out effect in the peek overlay",
        position = 21,
        section = peekOverlaySection
    )
    @Range(max = 10000)
    @Override
    default int featurePeek_FadeDuration() {
        return 600;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_SourceTabKey,
        name = "Peek Source Tab",
        description = "Tab to use as the source for peek messages (empty = all messages)",
        position = 22,
        section = peekOverlaySection,
        hidden = true
    )
    @Override
    default String featurePeek_SourceTabKey() {
        return "";
    }

    @ConfigItem(
        keyName = Keys.featurePeek_SuppressFadeAtGE,
        name = "Suppress Fade at GE",
        description = "Don't auto-reset fade when at the Grand Exchange (busy area)",
        position = 23,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_SuppressFadeAtGE() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_TimestampColor,
        name = "Timestamp Color",
        description = "Color for message timestamps. Set fully transparent to use Modern Design color, or line color if that is also transparent.",
        position = 24,
        section = peekOverlaySection
    )
    @Alpha
    @Override
    default Color featurePeek_TimestampColor() {
        return new Color(0, 0, 0, 0); // Fully transparent = use fallback
    }

    @ConfigItem(
        keyName = Keys.featurePeek_TypePrefixColor,
        name = "Type Prefix Color",
        description = "Color for message type prefixes ([Clan], [System], etc.). Set fully transparent to use Modern Design color, or line color if that is also transparent.",
        position = 25,
        section = peekOverlaySection
    )
    @Alpha
    @Override
    default Color featurePeek_TypePrefixColor() {
        return new Color(0, 0, 0, 0); // Fully transparent = use fallback
    }

    @ConfigItem(
        keyName = Keys.featurePeek_NameColor,
        name = "Name Color",
        description = "Color for sender names in chat messages. Set fully transparent to use Modern Design color, or message color if that is also transparent.",
        position = 28,
        section = peekOverlaySection
    )
    @Alpha
    @Override
    default Color featurePeek_NameColor() {
        return new Color(0, 0, 0, 0); // Fully transparent = use fallback
    }

    @ConfigItem(
        keyName = Keys.featurePeek_SourceTabIndicatorColor,
        name = "Source Tab Indicator",
        description = "Border color to highlight which tab is the peek overlay source. Set fully transparent to disable.",
        position = 26,
        section = peekOverlaySection
    )
    @Alpha
    @Override
    default Color featurePeek_SourceTabIndicatorColor() {
        return new Color(0, 200, 255, 200); // Cyan highlight
    }

    @ConfigItem(
        keyName = Keys.featurePeek_LineSpacing,
        name = "Line Spacing",
        description = "Extra vertical space between every line of text in the peek overlay, including the wrapped lines of a long message",
        position = 27,
        section = peekOverlaySection
    )
    @Range(min = 0, max = 10)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_LineSpacing() {
        return 0;
    }

    // Shares Line Spacing's position; RuneLite orders equal positions by name, so it lists right after it
    @ConfigItem(
        keyName = Keys.featurePeek_MessageSpacing,
        name = "Message Spacing",
        description = "Extra vertical space between messages in the peek overlay. The wrapped lines of one message stay together.",
        position = 27,
        section = peekOverlaySection
    )
    @Range(max = 20)
    @Units(Units.PIXELS)
    @Override
    default int featurePeek_MessageSpacing() {
        return 2;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_UnfadeOnCollapsed,
        name = "Unfade On Repeated Messages",
        description = "Re-show the faded peek overlay when a collapsed/repeated message arrives (e.g. duplicate messages collapsed into 'message (2)' by the chat filter)",
        position = 30,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_UnfadeOnCollapsed() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_BottomAlign,
        name = "Bottom-Align Messages",
        description = "Anchor messages to the bottom of the peek overlay when it is not full, like the vanilla chatbox",
        position = 31,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_BottomAlign() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featurePeek_RenderBehindInterfaces,
        name = "Render Behind Interfaces",
        description = "Draw the peek overlay behind game interfaces such as the bank",
        position = 32,
        section = peekOverlaySection
    )
    @Override
    default boolean featurePeek_RenderBehindInterfaces() {
        return true;
    }

    /* ------------ Feature: Commands ------------ */

    @ConfigItem(
        keyName = Keys.featureCommands_Enabled,
        name = "Enable",
        description = "Enable custom commands in chat",
        position = 0,
        section = commandsSection
    )
    @Override
    default boolean featureCommands_Enabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureCommands_ReplyEnabled,
        name = "Reply Enabled",
        description = "Enable the /r command to quickly respond to the last private message",
        position = 1,
        section = commandsSection
    )
    @Override
    default boolean featureCommands_ReplyEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureCommands_WhisperEnabled,
        name = "Whisper Enabled",
        description = "Enable the /w command to quickly private message players",
        position = 2,
        section = commandsSection
    )
    @Override
    default boolean featureCommands_WhisperEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureCommands_PrivateMessageEnabled,
        name = "Private Message Enabled",
        description =
            "Enable the /pm command to quickly private message players holding the " +
            "player's message prompt until cancelled (Esc or empty message). Avoids " +
            "having use commands each message.",
        position = 3,
        section = commandsSection
    )
    @Override
    default boolean featureCommands_PrivateMessageEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = "featureCommands_GroupChatEnabled",
        name = "Catch /gim and /group",
        description = "Hold back messages starting with /gim or /group, which the game would send to friends chat. Use the game's /g to talk in Group Ironman group chat from any tab",
        position = 4,
        section = commandsSection
    )
    @Override
    default boolean featureCommands_GroupChatEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureCommands_ChannelAliasesEnabled,
        name = "Catch channel word aliases",
        description = "Hold back messages starting with /s, /say, /public, /cc, /fc, /clan or /guest, which the game would send to friends chat. Use the game's /p, /f, // or /// prefixes instead",
        position = 5,
        section = commandsSection
    )
    @Override
    default boolean featureCommands_ChannelAliasesEnabled() {
        return false;
    }

    /* ------------ Feature: Message History ------------ */

    @ConfigItem(
        keyName = Keys.featureMessageHistory_Enabled,
        name = "Enable",
        description = "Enable message history to cycle using Shift + Up/Down arrows",
        position = 0,
        section = messageHistorySection
    )
    @Override
    default boolean featureMessageHistory_Enabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureMessageHistory_MaxEntries,
        name = "Max Entries",
        description = "Maximum number of entries to keep in message history",
        position = 1,
        section = messageHistorySection
    )
    @Override
    default int featureMessageHistory_MaxEntries() {
        return 50;
    }

    @ConfigItem(
        keyName = Keys.featureMessageHistory_IncludeCommands,
        name = "Include Commands",
        description = "Include commands in message history",
        position = 2,
        section = messageHistorySection
    )
    @Override
    default boolean featureMessageHistory_IncludeCommands() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureMessageHistory_SkipDuplicates,
        name = "Skip Duplicates",
        description = "Skip duplicate messages in history",
        position = 3,
        section = messageHistorySection
    )
    @Override
    default boolean featureMessageHistory_SkipDuplicates() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureMessageHistory_PrevKey,
        name = "Previous Key",
        description = "Key to cycle to the previous message in history",
        position = 4,
        section = messageHistorySection
    )
    @Override
    default Keybind featureMessageHistory_PrevKey() {
        return new Keybind(KeyEvent.VK_PAGE_UP, 0);
    }

    @ConfigItem(
        keyName = Keys.featureMessageHistory_NextKey,
        name = "Next Key",
        description = "Key to cycle to the next message in history",
        position = 5,
        section = messageHistorySection
    )
    @Override
    default Keybind featureMessageHistory_NextKey() {
        return new Keybind(KeyEvent.VK_PAGE_DOWN, 0);
    }

    /* ------------ Notification Settings ------------ */

    @ConfigItem(
        keyName = Keys.featureNotify_Enabled,
        name = "Enable",
        description = "Enable chat notifications for new messages",
        position = 0,
        section = notificationsSection
    )
    @Override
    default boolean featureNotify_Enabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureNotify_SoundEnabled,
        name = "Enable Sounds",
        description = "Play a sound when a new message arrives",
        position = 1,
        section = notificationsSection
    )
    @Override
    default boolean featureNotify_SoundEnabled() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureNotify_UseRuneLiteSound,
        name = "Use RuneLite Sound",
        description = "Use the default RuneLite notification sound for new messages",
        position = 2,
        section = notificationsSection
    )
    @Override
    default boolean featureNotify_UseRuneLiteSound() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featureNotify_VolumePercent,
        name = "Volume Percent",
        description = "Volume percentage for notification sounds (0-100)",
        position = 3,
        section = notificationsSection
    )
    @Range(min = 0, max = 100)
    @Override
    default int featureNotify_VolumePercent() {
        return 30;
    }

    @ConfigItem(
        keyName = Keys.featureNotify_MessageReceivedSfx,
        name = "Message Received Sound",
        description = "Sound to play when a new message is received",
        position = 4,
        section = notificationsSection
    )
    @Override
    default Sfx featureNotify_MessageReceivedSfx() {
        return Sfx.MSG_RECEIVED_1;
    }

    @ConfigItem(
        keyName = Keys.featureNotify_OnPublicMessage,
        name = "Public Messages",
        description = "Notify when a new public message arrives",
        position = 5,
        section = notificationsSection
    )
    @Override
    default boolean featureNotify_OnPublicMessage() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featureNotify_OnPrivateMessage,
        name = "Private Messages",
        description = "Notify when a new private message arrives",
        position = 6,
        section = notificationsSection
    )
    @Override
    default boolean featureNotify_OnPrivateMessage() {
        return true;
    }

    @ConfigItem(
        keyName = Keys.featureNotify_OnFriendsChat,
        name = "Friends Messages",
        description = "Notify when a new friends message arrives",
        position = 7,
        section = notificationsSection
    )
    @Override
    default boolean featureNotify_OnFriendsChat() {
        return false;
    }

    @ConfigItem(
        keyName = Keys.featureNotify_OnClan,
        name = "Clan Chat",
        description = "Notify when a new clan chat message arrives",
        position = 8,
        section = notificationsSection
    )
    @Override
    default boolean featureNotify_OnClan() {
        return false;
    }
}

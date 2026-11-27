package com.modernchat.util;

import com.modernchat.common.ChatMessageBuilder;
import com.modernchat.common.ChatMode;
import com.modernchat.common.MessageLine;

import com.google.common.base.CharMatcher;
import lombok.Value;

import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.FriendsChatManager;
import net.runelite.api.FriendsChatMember;
import net.runelite.api.FriendsChatRank;
import net.runelite.api.MenuAction;
import net.runelite.api.MessageNode;
import net.runelite.api.Player;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.clan.ClanID;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.widgets.Widget;

import net.runelite.client.chat.ChatColorType;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.Text;

import javax.annotation.Nullable;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatUtil
{
    public static final AtomicBoolean LEGACY_CHAT_HIDDEN = new AtomicBoolean(false);
    /**
     * True while Modern Chat conceals the game chatbox: kept unhidden so the game's own
     * key handling stays attached (sending needs it), but drawn off-screen.
     */
    public static final AtomicBoolean LEGACY_CHAT_CONCEALED = new AtomicBoolean(false);
    /** Target of the game's private message prompt while Modern Chat holds it open, else null. */
    public static final AtomicReference<String> OWN_PRIVATE_PROMPT_TARGET = new AtomicReference<>();
    // Far enough past any canvas that the concealed chatbox can neither draw nor take clicks.
    // Must be positive: the client re-applies a forced position on every layout only when it
    // is above -1 (negative means "cleared"), so a negative one is undone by the next rebuild.
    // Forced positions are stored as shorts, so it must also stay below Short.MAX_VALUE.
    private static final int CONCEALED_POSITION = 30000;
    private static final int FULLY_TRANSPARENT = 255;
    // Chatbox component kept reachable for keys inside the concealed chatbox, or -1
    private static final AtomicInteger CONCEALED_KEY_INPUT = new AtomicInteger(-1);
    // Widgets the concealment moved off-screen, so a later pass can put back the ones it
    // no longer conceals, and the kept input with its own opacity. Client thread only.
    private static Set<Widget> concealedWidgets = newWidgetSet();
    private static Widget transparentInput;
    private static int transparentInputOpacity;
    public static final String MODERN_CHAT_TAG = "[ModernChat]";

    private static final Pattern IMG_TAG_PATTERN = Pattern.compile("<img=(\\d+)>");

    @Value
    public static class SenderReceiver {
        String senderName;
        String receiverName;
        int senderIconId; // -1 if none (first icon when multiple)
        List<Integer> senderIconIds; // all icons in order, empty if none
    }

    public static int extractIconId(@Nullable String name) {
        if (name == null || name.isEmpty()) return -1;
        Matcher m = IMG_TAG_PATTERN.matcher(name);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    public static List<Integer> extractIconIds(@Nullable String name) {
        if (name == null || name.isEmpty()) return List.of();
        List<Integer> ids = null;
        Matcher m = IMG_TAG_PATTERN.matcher(name);
        while (m.find()) {
            if (ids == null) ids = new ArrayList<>();
            ids.add(Integer.parseInt(m.group(1)));
        }
        return ids == null ? List.of() : ids;
    }

    /**
     * Strips formatting tags the way the Force Recolor plugin's removeMostTags does:
     * every tag is removed EXCEPT &lt;lt&gt;, &lt;gt&gt; and &lt;img=N&gt; (case-sensitive,
     * digits only), and NBSP (U+00A0) is then normalized to a regular space - the original
     * plugin appends that replace so multi-word patterns still match NBSP-separated text.
     * Force Recolor patterns are built from Text.escapeJagex'd text, so the surviving
     * lt/gt entities line up with the escaped pattern text when matching.
     */
    public static String removeMostTags(@Nullable String s) {
        String stripped = stripTags(s, false);
        if (stripped == null || stripped.isEmpty()) return stripped;
        return stripped.replace('\u00A0', ' ');
    }

    /**
     * Strips only color tags (&lt;col=...&gt;, &lt;colNORMAL&gt;, &lt;/col&gt;) so an outer
     * color wrapper actually wins; all other tags (&lt;img=N&gt;, &lt;lt&gt;, &lt;gt&gt;,
     * &lt;br&gt;, ...) are preserved.
     */
    public static String removeColorTags(@Nullable String s) {
        return stripTags(s, true);
    }

    private static String stripTags(@Nullable String s, boolean colorTagsOnly) {
        if (s == null || s.isEmpty() || s.indexOf('<') < 0) return s;

        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            char ch = s.charAt(i);
            if (ch != '<') {
                out.append(ch);
                i++;
                continue;
            }

            int j = s.indexOf('>', i + 1);
            if (j < 0) {
                // Unterminated tag: keep the remainder as-is. The original Force Recolor
                // plugin strips tags with a regex that requires a closing '>', so
                // unterminated text is never consumed as a tag there either.
                out.append(s, i, s.length());
                break;
            }

            boolean keep;
            if (colorTagsOnly) {
                // Match parseRich's case-insensitive color tag detection:
                // <col=HEX>, <colHEX>, <colNORMAL>, </col>
                keep = !(s.regionMatches(true, i + 1, "col", 0, 3)
                    || (j - i - 1 == 4 && s.regionMatches(true, i + 1, "/col", 0, 4)));
            } else {
                keep = isKeptMatchTag(s, i + 1, j);
            }
            if (keep) {
                out.append(s, i, j + 1);
            }
            i = j + 1;
        }
        return out.toString();
    }

    /**
     * Case-sensitive keep rule matching the original Force Recolor plugin's
     * removeMostTags: only &lt;lt&gt;, &lt;gt&gt; and &lt;img=N&gt; (N = digits) survive.
     * The tag body spans {@code [start, end)} of {@code s} (angle brackets excluded).
     */
    private static boolean isKeptMatchTag(String s, int start, int end) {
        int len = end - start;
        if (len == 2) {
            return s.regionMatches(start, "lt", 0, 2) || s.regionMatches(start, "gt", 0, 2);
        }
        if (len > 4 && s.regionMatches(start, "img=", 0, 4)) {
            for (int k = start + 4; k < end; k++) {
                char c = s.charAt(k);
                if (c < '0' || c > '9') return false;
            }
            return true;
        }
        return false;
    }

    public static boolean isPrivateMessage(ChatMessageType t) {
        return t == ChatMessageType.PRIVATECHAT
            || t == ChatMessageType.PRIVATECHATOUT
            || t == ChatMessageType.MODPRIVATECHAT;
    }

    public static boolean isPlayerType(MenuAction t) {
        switch (t) {
            case PLAYER_FIRST_OPTION:
            case PLAYER_SECOND_OPTION:
            case PLAYER_THIRD_OPTION:
            case PLAYER_FOURTH_OPTION:
            case PLAYER_FIFTH_OPTION:
            case PLAYER_SIXTH_OPTION:
            case PLAYER_SEVENTH_OPTION:
            case PLAYER_EIGHTH_OPTION:
            case RUNELITE_PLAYER: // when a RL player-targeted entry is present
                return true;
            default:
                return false;
        }
    }

    public static ChatMode toChatMode(ChatMessageType t) {
        switch (t) {
            case PRIVATECHAT:
            case PRIVATECHATOUT:
            case MODPRIVATECHAT:
            case FRIENDNOTIFICATION:
                return ChatMode.PRIVATE;
            case CLAN_CHAT:
            case CLAN_MESSAGE:
                return ChatMode.CLAN_MAIN;
            case CLAN_GUEST_CHAT:
            case CLAN_GUEST_MESSAGE:
                return ChatMode.CLAN_GUEST;
            case CLAN_GIM_CHAT:
            case CLAN_GIM_FORM_GROUP:
            case CLAN_GIM_MESSAGE:
            case CLAN_GIM_GROUP_WITH:
                return ChatMode.CLAN_GIM;
            case FRIENDSCHAT:
            case FRIENDSCHATNOTIFICATION:
                return ChatMode.FRIENDS_CHAT;
            default:
                return ChatMode.PUBLIC;
        }
    }

    public static String extractNameFromMessage(String line) {
        return extractNameFromMessage(line, null);
    }

    public static String extractNameFromMessage(String line, String orDefault) {
        if (line == null || line.isEmpty()) {
            return orDefault;
        }

        int idx = line.indexOf(':');
        if (idx < 0) {
            return orDefault; // No colon found, cannot extract name
        }

        String name = line.substring(0, idx).trim();
        if (name.isEmpty()) {
            return orDefault; // Empty name
        }

        return name;
    }

    public static boolean isClanMessage(ChatMessageType type) {
        return type == ChatMessageType.CLAN_CHAT
            || type == ChatMessageType.CLAN_MESSAGE
            || type == ChatMessageType.CLAN_GUEST_CHAT
            || type == ChatMessageType.CLAN_GUEST_MESSAGE
            || type == ChatMessageType.CLAN_GIM_CHAT
            || type == ChatMessageType.CLAN_GIM_FORM_GROUP
            || type == ChatMessageType.CLAN_GIM_MESSAGE
            || type == ChatMessageType.CLAN_GIM_GROUP_WITH;
    }

    public static boolean isFriendsChatMessage(ChatMessageType type) {
        return type == ChatMessageType.FRIENDSCHAT
            || type == ChatMessageType.FRIENDSCHATNOTIFICATION;
    }

    public static SenderReceiver getSenderAndReceiver(ChatMessage msg, String localPlayerName) {
        String receiverName = null;
        String senderName = msg.getSender();
        String name = msg.getName();
        ChatMessageType type = msg.getType();

        // Extract icon IDs from the raw name *before* stripping tags
        List<Integer> senderIconIds = List.of();

        if (type == ChatMessageType.PRIVATECHATOUT) {
            // For outgoing PMs, the "name" is the receiver - no sender icon
            receiverName = name != null ? Text.removeTags(name) : null;
            senderName = "You";
        }
        else if (type == ChatMessageType.PRIVATECHAT) {
            // For incoming PMs, the "name" is the sender - extract their icons
            senderIconIds = extractIconIds(name);
            receiverName = localPlayerName;
            senderName = name != null ? Text.removeTags(name) : null;
        }
        else if (ChatUtil.isClanMessage(type) || ChatUtil.isFriendsChatMessage(type)) {
            senderIconIds = extractIconIds(name);
            senderName = name != null ? Text.removeTags(name) : null;
        }
        else if (senderName == null) {
            senderIconIds = extractIconIds(name);
            senderName = name != null ? Text.removeTags(name) : null;
        }
        else {
            senderIconIds = extractIconIds(senderName);
            senderName = Text.removeTags(senderName);
        }

        if (receiverName == null) {
            receiverName = localPlayerName;
        }

        int senderIconId = senderIconIds.isEmpty() ? -1 : senderIconIds.get(0);
        return new SenderReceiver(senderName, receiverName, senderIconId, List.copyOf(senderIconIds));
    }

    public static String getCustomPrefix(ChatMessage msg) {
        ChatMessageType type = msg.getType();
        if (type == ChatMessageType.PRIVATECHATOUT) {
            return "";
        }
        else if (type == ChatMessageType.PRIVATECHAT) {
            return "";
        }
        else if (ChatUtil.isClanMessage(type) || ChatUtil.isFriendsChatMessage(type)) {
            return msg.getSender() != null ? "(" + msg.getSender() + ") " : "";
        }
        return "";
    }

    /** Separators {@link Text#toJagexName} turns into spaces: non-breaking space, underscore, hyphen. */
    private static final Pattern JAGEX_NAME_SEPARATORS = Pattern.compile("[\\u00A0_-]");

    /**
     * Same normalisation as {@link Text#toJagexName}, which compiles its regex on every call;
     * this runs for every clan and friends chat message, twice (redesign and peek). Use this
     * everywhere the plugin normalises a name so there is a single implementation.
     */
    public static String toJagexName(String str) {
        return CharMatcher.ascii().retainFrom(JAGEX_NAME_SEPARATORS.matcher(str).replaceAll(" ")).trim();
    }

    /**
     * Resolve the clan/friends chat rank icon for a message sender, or -1 if none.
     * The game injects rank icons at widget-build time, so they never arrive in the
     * ChatMessage name - we have to look the rank up from the relevant channel.
     */
    public static int getRankIconId(ChatMessageType type, @Nullable String senderName, Client client, ChatIconManager chatIconManager) {
        // Only friends chat and clan messages carry rank icons - bail out on cheap
        // enum compares before doing any name normalization work
        boolean friendsChat = isFriendsChatMessage(type);
        boolean clanChat = isClanMessage(type);
        if (!friendsChat && !clanChat)
            return -1;

        if (StringUtil.isNullOrEmpty(senderName))
            return -1;

        // Chat names carry non-breaking spaces - normalize before member lookups
        String cleanName = toJagexName(senderName);
        if (cleanName.isEmpty())
            return -1;

        if (friendsChat) {
            FriendsChatManager friendsChatManager = client.getFriendsChatManager();
            if (friendsChatManager == null)
                return -1;
            FriendsChatMember member = friendsChatManager.findByName(cleanName);
            if (member == null)
                return -1;
            FriendsChatRank rank = member.getRank();
            if (rank == null || rank == FriendsChatRank.UNRANKED)
                return -1;
            return chatIconManager.getIconNumber(rank);
        }

        ClanChannel channel;
        ClanSettings settings;
        switch (toChatMode(type)) {
            case CLAN_MAIN:
                channel = client.getClanChannel();
                settings = client.getClanSettings();
                break;
            case CLAN_GUEST:
                channel = client.getGuestClanChannel();
                settings = client.getGuestClanSettings();
                break;
            case CLAN_GIM:
                channel = client.getClanChannel(ClanID.GROUP_IRONMAN);
                settings = client.getClanSettings(ClanID.GROUP_IRONMAN);
                break;
            default:
                return -1;
        }
        if (channel == null || settings == null)
            return -1;
        ClanChannelMember member = channel.findMember(cleanName);
        if (member == null)
            return -1;
        ClanRank rank = member.getRank();
        if (rank == null)
            return -1;
        ClanTitle title = settings.titleForRank(rank);
        if (title == null)
            return -1;
        return chatIconManager.getIconNumber(title);
    }

    public static int getModImageId(String msg) {
        if (msg == null || msg.isEmpty())
            return -1;
        String idStr = msg.replace("IMG:", "");
        try {
            return Integer.parseInt(idStr);
        } catch (NumberFormatException e) {
            // Ignore and return default
        }
        return -1; // Default icon ID if not found
    }

    public static @Nullable MessageLine createMessageLine(ChatMessage e, Client client) {
        return createMessageLine(e, client, true);
    }

    public static @Nullable MessageLine createMessageLine(ChatMessage e, Client client, boolean requireLocalPlayer) {
        return createMessageLine(e, client, requireLocalPlayer, null);
    }

    /** Pattern to detect ChatFilterPlugin's collapse suffix like " (2)", " (15)" etc. */
    private static final Pattern COLLAPSE_PATTERN = Pattern.compile(" \\(\\d+\\)$");

    /** Returns the trailing collapse suffix (e.g. " (2)") of the given text, or null when absent. */
    public static @Nullable String extractCollapseSuffix(@Nullable String s) {
        if (s == null || s.isEmpty()) return null;
        Matcher m = COLLAPSE_PATTERN.matcher(s);
        return m.find() ? m.group() : null;
    }

    /** Message types whose text a player typed, as opposed to the game composing it */
    private static final Set<ChatMessageType> PLAYER_TYPED_MESSAGETYPES = EnumSet.of(
        ChatMessageType.PUBLICCHAT,
        ChatMessageType.MODCHAT,
        ChatMessageType.PRIVATECHAT,
        ChatMessageType.PRIVATECHATOUT,
        ChatMessageType.MODPRIVATECHAT,
        ChatMessageType.FRIENDSCHAT,
        ChatMessageType.CLAN_CHAT,
        ChatMessageType.CLAN_GUEST_CHAT,
        ChatMessageType.CLAN_GIM_CHAT,
        ChatMessageType.AUTOTYPER,
        ChatMessageType.MODAUTOTYPER
    );

    /** Player-typed types the game may prefix with a mod icon ("IMG:x|message") */
    private static final Set<ChatMessageType> MOD_MESSAGETYPES = EnumSet.of(
        ChatMessageType.MODCHAT,
        ChatMessageType.MODPRIVATECHAT,
        ChatMessageType.MODAUTOTYPER
    );

    /** Message types that ChatFilterPlugin considers collapsible (game message types) */
    private static final Set<ChatMessageType> COLLAPSIBLE_MESSAGETYPES = EnumSet.of(
        ChatMessageType.ENGINE,
        ChatMessageType.GAMEMESSAGE,
        ChatMessageType.ITEM_EXAMINE,
        ChatMessageType.NPC_EXAMINE,
        ChatMessageType.OBJECT_EXAMINE,
        ChatMessageType.SPAM,
        ChatMessageType.PUBLICCHAT,
        ChatMessageType.MODCHAT,
        ChatMessageType.NPC_SAY
    );

    public static @Nullable MessageLine createMessageLine(ChatMessage e, Client client, boolean requireLocalPlayer, @Nullable String filteredMessage) {
        return createMessageLine(e, client, requireLocalPlayer, filteredMessage, null);
    }

    /**
     * Create a MessageLine from a ChatMessage, optionally using a filtered message text.
     *
     * @param e the chat message event
     * @param client the game client
     * @param requireLocalPlayer whether to require local player info
     * @param filteredMessage optional filtered message text (from chat filter plugins), or null to use original
     * @param chatIconManager optional icon manager used to render clan/friends chat rank icons, or null to skip
     */
    public static @Nullable MessageLine createMessageLine(ChatMessage e, Client client, boolean requireLocalPlayer,
                                                          @Nullable String filteredMessage, @Nullable ChatIconManager chatIconManager) {
        Player localPlayer = client.getLocalPlayer();
        if (localPlayer == null && requireLocalPlayer)
            return null;

        String localPlayerName = "";
        if (localPlayer != null) {
            localPlayerName = localPlayer.getName();
            if (StringUtil.isNullOrEmpty(localPlayerName) && requireLocalPlayer)
                return null;
        }

        // Use local system time so timestamps reflect the player's clock, not the server's
        long timestamp = System.currentTimeMillis();

        SenderReceiver senderReceiver = ChatUtil.getSenderAndReceiver(e, localPlayerName);

        ChatMessageType type = e.getType();
        String originalMsg = e.getMessage();
        // Use filtered message if provided, otherwise use original
        String msg = filteredMessage != null ? filteredMessage : originalMsg;
        String[] params = msg.split("\\|", 3);
        String receiverName = senderReceiver.getReceiverName();
        String senderName = senderReceiver.getSenderName();
        int senderIconId = senderReceiver.getSenderIconId();
        String prefix = ChatUtil.getCustomPrefix(e);

        if (type == ChatMessageType.DIALOG) {
            senderName = ColorUtil.wrapWithColorTag(params.length > 1 ? params[params.length - 2] : senderName, Color.CYAN);
        }

        ChatMessageBuilder senderBuilder = new ChatMessageBuilder();

        if (!StringUtil.isNullOrEmpty(senderName)) {
            // Rank icon (clan/friends chat) renders first, before account-type icons.
            if (chatIconManager != null) {
                int rankIconId = getRankIconId(type, senderName, client, chatIconManager);
                if (rankIconId > -1)
                    senderBuilder.img(rankIconId);
            }
            // Render account-type icons (ironman, leagues, etc.) before the sender name.
            // senderName itself stays tag-free - it is used for tab keys and target names.
            for (int iconId : senderReceiver.getSenderIconIds()) {
                senderBuilder.img(iconId);
            }
            senderBuilder.append(senderName, false).append(": ");
        }

        String senderPrefix = senderBuilder.build();
        // Game messages carry color macros such as @mes_hl_red@ that the vanilla chatbox expands
        String text = composeLineText(senderPrefix, ChatMacroUtil.expand(client, msg), type);

        // Generate duplicate key from name + original message (for collapse detection)
        String duplicateKey = e.getName() + ":" + originalMsg;

        // Check if the filtered message has a collapse suffix like " (2)"
        // Only detect collapse for COLLAPSIBLE_MESSAGETYPES (game message types)
        boolean collapsed = filteredMessage != null && originalMsg != null
            && COLLAPSIBLE_MESSAGETYPES.contains(type)
            && COLLAPSE_PATTERN.matcher(filteredMessage).find()
            && !originalMsg.equals(filteredMessage); // only if filtered differs from original

        // Track the backing MessageNode so lines can be rebuilt when other
        // plugins edit the node after the fact (e.g. Chat Commands, issue #20)
        MessageNode node = e.getMessageNode();
        int messageNodeId = node != null ? node.getId() : -1;
        String nodeValueSnapshot = null;
        if (node != null) {
            String rlFormat = node.getRuneLiteFormatMessage();
            nodeValueSnapshot = rlFormat != null ? rlFormat : node.getValue();
        }
        // Resolved once here rather than by every container the line is pushed into
        boolean liveUpdating = isLiveUpdatingText(nodeValueSnapshot);

        return new MessageLine(text, type, timestamp, senderName, receiverName, prefix, duplicateKey, collapsed,
            senderIconId, node, messageNodeId, nodeValueSnapshot, senderPrefix, liveUpdating);
    }

    /**
     * Compose the rendered line text from an already-composed sender prefix (icons + name + ": ",
     * may be null or empty) and the raw message body. Splits off mod icon params ("IMG:x|message")
     * the same way message capture does, so refreshed lines render identically to captured ones.
     * Broadcast values instead carry a trailing newspost url code ("display text|c") which is
     * dropped from the rendered text.
     */
    public static String composeLineText(@Nullable String senderPrefix, @Nullable String msg, @Nullable ChatMessageType type) {
        if (msg == null)
            msg = "";

        ChatMessageBuilder builder = new ChatMessageBuilder();
        if (!StringUtil.isNullOrEmpty(senderPrefix)) {
            builder.append(senderPrefix, false);
        }

        if (type == ChatMessageType.BROADCAST) {
            String display = getBroadcastDisplayText(msg);
            if (display != null) {
                builder.append(display, false);
                return builder.build();
            }
        }

        String message = msg;
        String[] params = msg.split("\\|", 3);
        // Players can type '|' themselves, so in their messages it only separates params
        // for the game's own "IMG:x|" on mod messages; anyone else could fake a mod icon
        boolean hasParams = params.length > 1 && (!PLAYER_TYPED_MESSAGETYPES.contains(type)
            || (MOD_MESSAGETYPES.contains(type) && params[0].startsWith("IMG:")));
        if (hasParams) {
            int icon = ChatUtil.getModImageId(params[0]);
            if (icon != -1) {
                builder.img(icon);
            }

            // message should always be last
            message = params[params.length - 1];
        }

        builder.append(message, false);
        return builder.build();
    }

    /**
     * Clickable broadcast values are "display text|c" (cs2 proc chat_broadcast_parseurl):
     * the char after the trailing pipe is looked up in this alphabet and the resulting index
     * keys the newspost URL game enum (BROADCAST_URL_ENUM_ID, which has no EnumID constant).
     * We parse end-anchored on purpose - see getBroadcastUrlIndex.
     */
    public static final String BROADCAST_URL_ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz";
    public static final int BROADCAST_URL_ENUM_ID = 63;

    /**
     * Returns the newspost url-code index of a broadcast value, or -1 when it carries none.
     * The code is a single trailing char after a '|' ("display text|c"); anchoring on the last
     * pipe keeps display texts that themselves contain a '|' intact.
     */
    public static int getBroadcastUrlIndex(@Nullable String value) {
        if (value == null || value.length() < 2 || value.charAt(value.length() - 2) != '|')
            return -1;
        return BROADCAST_URL_ALPHABET.indexOf(value.charAt(value.length() - 1));
    }

    /** Returns the display text of a broadcast value carrying a url code, or null otherwise. */
    public static @Nullable String getBroadcastDisplayText(@Nullable String value) {
        int index = getBroadcastUrlIndex(value);
        return index >= 0 ? value.substring(0, value.length() - 2) : null;
    }

    /**
     * Translate RuneLite-format color tags (<colNORMAL>, <colHIGHLIGHT>) - as emitted by
     * ChatMessageBuilder and RuneLite's Chat Commands plugin - into concrete <col=RRGGBB>
     * tags that the rich-text parser understands.
     */
    public static String translateRuneLiteColorTags(String s, Color normal, Color highlight) {
        if (s == null || s.indexOf('<') < 0)
            return s;

        String out = s;
        if (normal != null)
            out = out.replace("<col" + ChatColorType.NORMAL.name() + ">", ColorUtil.colorTag(normal));
        if (highlight != null)
            out = out.replace("<col" + ChatColorType.HIGHLIGHT.name() + ">", ColorUtil.colorTag(highlight));
        return out;
    }

    /** Chat lines the client rewrites in place each tick start with this (issue #14) */
    public static final String SYSTEM_UPDATE_PREFIX = "System update";

    /**
     * True when the text, with any {@code <...>} tags ignored, starts with the system update
     * prefix. Same result as stripping the tags first, without the regex pass and the
     * allocations; this runs for every split-pm child on every client tick while the chat
     * is hidden.
     */
    public static boolean isLiveUpdatingText(@Nullable String s) {
        return s != null && startsWithIgnoringTags(s, SYSTEM_UPDATE_PREFIX);
    }

    /**
     * Whether {@code s} starts with {@code prefix} once tag sequences ({@code <...>}) are
     * skipped. Mirrors {@link Text#removeTags}: an unterminated '<' is kept as a literal.
     */
    static boolean startsWithIgnoringTags(String s, String prefix) {
        int n = 0;
        for (int i = 0; i < s.length() && n < prefix.length(); ) {
            char ch = s.charAt(i);
            if (ch == '<') {
                int close = s.indexOf('>', i + 1);
                if (close >= 0) {
                    i = close + 1;
                    continue;
                }
            }
            if (ch != prefix.charAt(n))
                return false;
            n++;
            i++;
        }
        return n == prefix.length();
    }

    public static String getPrefix(ChatMessageType type) {
        String prefix = "";
        switch (type) {
            case PUBLICCHAT:
            case PRIVATECHAT:
            case PRIVATECHATOUT:
            case FRIENDSCHAT:
            case FRIENDSCHATNOTIFICATION:
            case FRIENDNOTIFICATION:
            case AUTOTYPER:
                break;
            case CLAN_CHAT:
            case CLAN_GIM_FORM_GROUP:
            case CLAN_GUEST_CHAT:
            case CLAN_GUEST_MESSAGE:
                prefix = "[Clan] ";
                break;
            case NPC_SAY:
            case DIALOG:
                prefix = "[NPC] ";
                break;
            case TRADE_SENT:
            case TRADEREQ:
                prefix = "[Trade] ";
                break;
            case SPAM:
                prefix = "[Spam] ";
                break;
            default:
                prefix = "[System] ";
        }
        return prefix;
    }

    public static void setChatHidden(Widget chat, boolean hidden) {
        if (LEGACY_CHAT_CONCEALED.getAndSet(false))
            applyConcealment(chat, false);
        chat.setHidden(hidden);
        LEGACY_CHAT_HIDDEN.set(hidden);
    }

    /**
     * Conceals or restores the game chatbox while Modern Chat is drawing the chat. The
     * chatbox root stays unhidden so the game keeps dispatching keys to it (RuneLite only
     * lets the game's own chat scripts send messages), and its children are moved
     * off-screen instead. The root keeps its bounds, which other features read.
     *
     * @return true when the concealed state changed
     */
    public static boolean setChatConcealed(Widget chat, boolean concealed) {
        boolean changed = LEGACY_CHAT_CONCEALED.getAndSet(concealed) != concealed;
        if (chat.isSelfHidden())
            chat.setHidden(false);
        // Applied every time: a reloaded chatbox comes back with fresh, unpositioned widgets
        applyConcealment(chat, concealed);
        LEGACY_CHAT_HIDDEN.set(concealed);
        return changed;
    }

    /**
     * Whether the game chatbox is out of view, either hidden or concealed by Modern Chat.
     */
    public static boolean isChatHidden(Widget chat) {
        return LEGACY_CHAT_CONCEALED.get() || chat.isHidden();
    }

    /**
     * Keeps one component of the concealed chatbox in place, fully transparent, so the game
     * still dispatches keys to it: the client only runs a widget's key handler while its
     * clipped bounds are on-screen and neither it nor a parent is hidden. Everything around
     * the path to it stays off-screen. Pass -1 to conceal the whole chatbox again.
     * MUST be on client thread.
     *
     * @param chat the chatbox root, or null when no chatbox is loaded
     */
    public static void setConcealedKeyInput(@Nullable Widget chat, int componentId) {
        CONCEALED_KEY_INPUT.set(componentId);
        if (chat == null) {
            // The chatbox went away and its widgets with it
            concealedWidgets = newWidgetSet();
            transparentInput = null;
            return;
        }
        applyConcealment(chat, LEGACY_CHAT_CONCEALED.get());
    }

    private static void applyConcealment(Widget chat, boolean concealed) {
        Set<Widget> conceal = newWidgetSet();
        Widget input = null;
        if (concealed) {
            List<Widget> path = findStaticPath(chat, CONCEALED_KEY_INPUT.get());
            if (path == null) {
                addChildren(conceal, chat.getStaticChildren(), null);
            } else {
                // The root's static children only, as for the whole chatbox; below it
                // everything beside the path, including built and nested children
                addChildren(conceal, chat.getStaticChildren(), path.get(0));
                for (int i = 1; i < path.size(); i++) {
                    Widget parent = path.get(i - 1);
                    Widget keep = path.get(i);
                    addChildren(conceal, parent.getStaticChildren(), keep);
                    addChildren(conceal, parent.getDynamicChildren(), keep);
                    addChildren(conceal, parent.getNestedChildren(), keep);
                }
                input = path.get(path.size() - 1);
            }
        }

        // A forced position takes effect at once, but clearing one leaves the widget at -1,-1
        // until the next layout, so anything put back needs the chatbox laid out again
        boolean restored = false;
        for (Widget widget : concealedWidgets) {
            if (!conceal.contains(widget)) {
                widget.setForcedPosition(-1, -1);
                restored = true;
            }
        }
        if (!concealed) {
            // Also clears positions this set no longer knows about (an earlier plugin instance)
            Widget[] children = chat.getStaticChildren();
            if (children != null) {
                for (Widget child : children) {
                    if (child != null)
                        child.setForcedPosition(-1, -1);
                }
            }
            restored = true;
        }
        // Applied every time: a reloaded chatbox comes back with fresh, unpositioned widgets
        for (Widget widget : conceal)
            widget.setForcedPosition(CONCEALED_POSITION, CONCEALED_POSITION);
        concealedWidgets = conceal;
        setTransparentInput(input);

        if (restored)
            layoutChatbox(chat);
    }

    /**
     * Lays the chatbox out again inside the slot it sits in, the way the game does on a
     * resize. Widget.revalidate() is not enough: it lays a widget out against the whole
     * canvas, so the chatbox parts sized from their parent (the chat area fills the
     * chatbox above the tab buttons) come out canvas-sized until the game's next layout.
     * Forced positions are re-applied by that layout.
     * MUST be on client thread.
     */
    public static void layoutChatbox(Widget chat) {
        Widget slot = chat.getParent();
        // revalidateScroll lays the widget out, then its children (nested interfaces too)
        // against its own size
        (slot != null ? slot : chat).revalidateScroll();
    }

    // Path of static widgets from below the parent down to the component, or null
    private static @Nullable List<Widget> findStaticPath(Widget parent, int componentId) {
        if (componentId == -1)
            return null;

        Widget[] children = parent.getStaticChildren();
        if (children == null)
            return null;

        for (Widget child : children) {
            if (child == null)
                continue;
            List<Widget> path = child.getId() == componentId ? new ArrayList<>() : findStaticPath(child, componentId);
            if (path != null) {
                path.add(0, child);
                return path;
            }
        }
        return null;
    }

    private static void addChildren(Set<Widget> out, @Nullable Widget[] children, @Nullable Widget keep) {
        if (children == null)
            return;
        for (Widget child : children) {
            if (child != null && child != keep)
                out.add(child);
        }
    }

    private static void setTransparentInput(@Nullable Widget input) {
        if (transparentInput != null && transparentInput != input)
            transparentInput.setOpacity(transparentInputOpacity);
        if (input != null) {
            if (input != transparentInput)
                transparentInputOpacity = input.getOpacity();
            // Re-applied every time in case a game script reset it
            input.setOpacity(FULLY_TRANSPARENT);
        }
        transparentInput = input;
    }

    private static Set<Widget> newWidgetSet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    public static boolean isNpcMessage(ChatMessage e) {
        return isNpcMessage(e.getType());
    }

    public static boolean isNpcMessage(ChatMessageType type) {
        return type == ChatMessageType.NPC_SAY || type == ChatMessageType.DIALOG;
    }

    public static boolean isSpamMessage(ChatMessageType type) {
        return type == ChatMessageType.SPAM;
    }

    public static boolean isModernChatMessage(String message) {
        return message != null && Text.removeTags(message).startsWith(MODERN_CHAT_TAG);
    }
}
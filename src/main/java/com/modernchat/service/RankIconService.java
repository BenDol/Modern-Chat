package com.modernchat.service;

import com.modernchat.util.ChatUtil;
import com.modernchat.util.ConfigUtil;
import com.modernchat.util.StringUtil;

import lombok.extern.slf4j.Slf4j;

import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.FriendsChatManager;
import net.runelite.api.FriendsChatMember;
import net.runelite.api.FriendsChatRank;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.clan.ClanID;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;

import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;

import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Resolves the rank icon drawn before a chat sender's name.
 * <p>
 * Clan titles are drawn by the game itself in clan, guest clan and group ironman chat, so
 * those always get their icon. Friends chat ranks are not a game feature: RuneLite's core
 * "Chat Channels" plugin adds them while the vanilla chatbox is built, behind three of its
 * settings (friends chat, public chat and private messages). Modern Chat draws its own chat,
 * so it never sees those icons and mirrors the plugin's settings here instead: friends chat
 * ranks show only where the player has the plugin and the matching setting turned on.
 */
@Slf4j
@Singleton
public class RankIconService implements ChatService {
    private static final String CHAT_CHANNELS_GROUP = "clanchat";
    private static final String CHAT_CHANNELS_PLUGIN_NAME = "Chat Channels";
    // Chat Channels config keys and their defaults (ChatChannelConfig)
    private static final String FRIENDS_CHAT_ICONS_KEY = "clanChatIcons";
    private static final boolean FRIENDS_CHAT_ICONS_DEFAULT = true;
    private static final String PUBLIC_CHAT_ICONS_KEY = "publicChatIcons";
    private static final boolean PUBLIC_CHAT_ICONS_DEFAULT = false;
    private static final String PRIVATE_MESSAGE_ICONS_KEY = "privateMessageIcons";
    private static final boolean PRIVATE_MESSAGE_ICONS_DEFAULT = false;

    @Inject private Client client;
    @Inject private ChatIconManager chatIconManager;
    @Inject private ConfigManager configManager;
    @Inject private EventBus eventBus;
    @Inject private PluginManager pluginManager;

    private volatile boolean pluginEnabled = false;
    private volatile boolean friendsChatIcons = false;
    private volatile boolean publicChatIcons = false;
    private volatile boolean privateMessageIcons = false;

    @Override
    public void startUp() {
        eventBus.register(this);
        checkPluginEnabled();
        refreshConfig();
    }

    @Override
    public void shutDown() {
        eventBus.unregister(this);
        pluginEnabled = false;
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged e) {
        if (CHAT_CHANNELS_GROUP.equals(e.getGroup()))
            refreshConfig();
    }

    @Subscribe
    public void onPluginChanged(PluginChanged e) {
        if (CHAT_CHANNELS_PLUGIN_NAME.equals(e.getPlugin().getName())) {
            pluginEnabled = e.isLoaded();
            log.debug("Chat Channels plugin {}, friends chat rank icons follow it", pluginEnabled ? "enabled" : "disabled");
        }
    }

    /**
     * The rank icon to draw before the sender of a message of the given type, or -1 for none.
     * Must be called on the client thread (reads the channel member lists).
     */
    public int getRankIconId(ChatMessageType type, @Nullable String senderName) {
        // Bail out on cheap checks before any name normalisation or member lookup
        boolean friendsChatRank = showsFriendsChatRank(type);
        boolean clanTitle = !friendsChatRank && ChatUtil.isClanMessage(type);
        if (!friendsChatRank && !clanTitle)
            return -1;

        if (StringUtil.isNullOrEmpty(senderName))
            return -1;

        // Chat names carry non-breaking spaces; normalise before member lookups
        String cleanName = ChatUtil.toJagexName(senderName);
        if (cleanName.isEmpty())
            return -1;

        return friendsChatRank
            ? getFriendsChatRankIconId(cleanName)
            : getClanTitleIconId(type, cleanName);
    }

    private boolean showsFriendsChatRank(ChatMessageType type) {
        return showsFriendsChatRank(type, pluginEnabled, friendsChatIcons, publicChatIcons, privateMessageIcons);
    }

    /**
     * Whether Chat Channels would add a friends chat rank icon to a message of this type, given
     * whether the plugin is on and its friends chat, public chat and private message settings.
     */
    static boolean showsFriendsChatRank(ChatMessageType type, boolean pluginEnabled,
                                        boolean friendsChatIcons, boolean publicChatIcons, boolean privateMessageIcons) {
        if (!pluginEnabled)
            return false;

        switch (type) {
            case FRIENDSCHAT:
                return friendsChatIcons;
            case PUBLICCHAT:
            case MODCHAT:
                return publicChatIcons;
            case PRIVATECHAT:
            case MODPRIVATECHAT:
                return privateMessageIcons;
            default:
                return false;
        }
    }

    private int getFriendsChatRankIconId(String cleanName) {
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

    private int getClanTitleIconId(ChatMessageType type, String cleanName) {
        ClanChannel channel;
        ClanSettings settings;
        switch (ChatUtil.toChatMode(type)) {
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

    private void checkPluginEnabled() {
        boolean enabled = false;
        for (Plugin plugin : pluginManager.getPlugins()) {
            if (CHAT_CHANNELS_PLUGIN_NAME.equals(plugin.getName()) && pluginManager.isPluginEnabled(plugin)) {
                enabled = true;
                break;
            }
        }
        pluginEnabled = enabled;
        log.debug("Chat Channels plugin enabled check: {}", pluginEnabled);
    }

    private void refreshConfig() {
        friendsChatIcons = ConfigUtil.getBool(configManager, CHAT_CHANNELS_GROUP, FRIENDS_CHAT_ICONS_KEY, FRIENDS_CHAT_ICONS_DEFAULT);
        publicChatIcons = ConfigUtil.getBool(configManager, CHAT_CHANNELS_GROUP, PUBLIC_CHAT_ICONS_KEY, PUBLIC_CHAT_ICONS_DEFAULT);
        privateMessageIcons = ConfigUtil.getBool(configManager, CHAT_CHANNELS_GROUP, PRIVATE_MESSAGE_ICONS_KEY, PRIVATE_MESSAGE_ICONS_DEFAULT);
        log.debug("Chat Channels rank icons: friends chat={}, public={}, private={}",
            friendsChatIcons, publicChatIcons, privateMessageIcons);
    }
}

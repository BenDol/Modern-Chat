package com.modernchat.feature.command;

import com.modernchat.common.ChatMessageBuilder;
import com.modernchat.common.NotificationService;
import com.modernchat.feature.command.CommandsChatFeature.CommandsChatConfig;
import lombok.RequiredArgsConstructor;
import net.runelite.client.events.ChatboxInput;
import net.runelite.client.util.Text;

import javax.annotation.Nullable;
import javax.inject.Inject;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Holds back word aliases for channels the game has no prefix for (/clan, /say, ...). The
 * game reads them as its "/" friends chat prefix, and Modern Chat must not rewrite a message
 * the player sends, so the player is pointed at the game's own prefix instead. Modern Chat's
 * own input holds them back before sending (see {@link CommandsChatFeature#holdBackChannelAlias});
 * this catches the game's chatbox.
 */
public class ChannelAliasChatCommand extends AbstractChatCommand {

    @RequiredArgsConstructor
    private enum Channel
    {
        PUBLIC("/p", "public chat"),
        FRIENDS("/f", "friends chat"),
        CLAN("//", "clan chat"),
        GUEST("///", "guest clan chat");

        private final String prefix;
        private final String name;
    }

    /** Alias (without the slash) to the channel the player most likely meant. */
    private static final Map<String, Channel> ALIASES = Map.of(
        "s", Channel.PUBLIC,
        "say", Channel.PUBLIC,
        "public", Channel.PUBLIC,
        "cc", Channel.FRIENDS,
        "fc", Channel.FRIENDS,
        "clan", Channel.CLAN,
        "guest", Channel.GUEST);

    @Inject private NotificationService notificationService;

    /** The aliases this command is registered under, without the slash. */
    static Set<String> aliases() {
        return ALIASES.keySet();
    }

    @Override
    public boolean isEnabled(CommandsChatConfig config) {
        return config.featureCommands_ChannelAliasesEnabled();
    }

    @Override
    public void handleSubmit(String[] args, ChatboxInput ev) {
        if (ev == null || !isEnabled(feature.getConfig()))
            return;

        ev.consume(); // RuneLite blanks the message so the game does not send it
        notifyHeldBack(ev.getValue(), false);
    }

    /**
     * Tells the player which of the game's prefixes to use for the alias the text starts with.
     */
    void notifyHeldBack(String typed, boolean keptInInput) {
        Channel channel = channelOf(typed);
        ChatMessageBuilder notice = new ChatMessageBuilder().append(channel != null
            ? "Not sent: use " + channel.prefix + " to talk in " + channel.name + "."
            : "Not sent: use /p, /f, // or /// to pick a channel.");
        if (keptInInput)
            notice.append(" Your message is still in the chat input.");
        notificationService.pushChatMessage(notice);
    }

    /**
     * The channel for the alias the text starts with. The game's chatbox hands over the
     * message without its leading slash, so the slash is optional.
     */
    private static @Nullable Channel channelOf(@Nullable String typed) {
        if (typed == null)
            return null;

        String text = Text.removeTags(typed).trim();
        if (text.startsWith("/"))
            text = text.substring(1);
        int space = text.indexOf(' ');
        String alias = (space < 0 ? text : text.substring(0, space)).toLowerCase(Locale.ROOT);
        return ALIASES.get(alias);
    }
}

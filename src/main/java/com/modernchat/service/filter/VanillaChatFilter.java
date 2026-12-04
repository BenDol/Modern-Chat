package com.modernchat.service.filter;

import com.modernchat.ModernChatConfig;
import com.modernchat.service.MessageFilter;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.gameval.VarbitID;

import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Honours OSRS's vanilla Game-tab filter. Modern Chat overlays its own UI, which means the
 * vanilla Game tab's "On / Filtered" choice no longer takes effect: flavor-text spam (e.g.
 * "You catch a shrimp.") still renders even when the player has set the Game tab to Filtered.
 * This filter reads the setting and reproduces the vanilla behavior.
 *
 * Game tab varbit ({@link VarbitID#GAME_FILTER}), a single bit:
 *   0 = On       - show everything
 *   1 = Filtered - hide {@link ChatMessageType#SPAM} (flavor text)
 */
@Singleton
public class VanillaChatFilter implements MessageFilter {

    private static final int GAME_FILTERED = 1;

    @Inject private Client client;
    @Inject private ModernChatConfig config;

    @Override
    public boolean isEnabled() {
        return config.filters_VanillaTabFilterEnabled();
    }

    @Override
    public @Nullable String apply(ChatMessage message, String currentText) {
        ChatMessageType type = message.getType();

        if (type == ChatMessageType.SPAM && client.getVarbitValue(VarbitID.GAME_FILTER) == GAME_FILTERED) {
            return null;
        }

        return currentText;
    }
}

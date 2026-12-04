package com.modernchat.service;

import com.modernchat.ModernChatConfig;
import com.modernchat.service.filter.AreaMutePluginFilter;
import com.modernchat.service.filter.ChatFilterPluginFilter;
import com.modernchat.service.filter.SpamCorpusFilter;
import com.modernchat.service.filter.VanillaChatFilter;
import com.modernchat.util.ChatUtil;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.eventbus.EventBus;

import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Orchestrator service that applies message filters in order.
 */
@Slf4j
@Singleton
public class MessageFilterService implements ChatService {

    @Inject private EventBus eventBus;
    @Inject private ModernChatConfig config;

    @Inject private ChatFilterPluginFilter chatFilterPluginFilter;
    @Inject private AreaMutePluginFilter areaMutePluginFilter;
    @Inject private SpamCorpusFilter spamCorpusFilter;
    @Inject private VanillaChatFilter vanillaChatFilter;

    private final CopyOnWriteArrayList<MessageFilter> filters = new CopyOnWriteArrayList<>();

    @Override
    public void startUp() {
        eventBus.register(this);

        chatFilterPluginFilter.startUp();
        areaMutePluginFilter.startUp();

        registerFilter(vanillaChatFilter);
        registerFilter(chatFilterPluginFilter);
        registerFilter(areaMutePluginFilter);
        registerFilter(spamCorpusFilter);
    }

    @Override
    public void shutDown() {
        eventBus.unregister(this);

        chatFilterPluginFilter.shutDown();
        areaMutePluginFilter.shutDown();

        filters.clear();
    }

    /**
     * Run all registered filters on the given message. Filters start from the text the
     * game's chatbox would show, so edits other plugins made (emojis) survive filtering.
     *
     * @param message the ChatMessage event
     * @return the filtered text, or null if the message should be blocked
     */
    public @Nullable String filterMessage(ChatMessage message) {
        return filterMessage(message, ChatUtil.getShownMessage(message));
    }

    /**
     * Run all registered filters on the given message, starting from {@code text} rather
     * than what the message node shows (a rebuilt line starts from the node's RuneLite-format
     * text, which the node value does not carry).
     *
     * @param message the ChatMessage event
     * @param text the text the filters start from
     * @return the filtered text, or null if the message should be blocked
     */
    public @Nullable String filterMessage(ChatMessage message, String text) {
        if (!config.filters_Enabled())
            return text;

        for (MessageFilter filter : filters) {
            if (!filter.isEnabled())
                continue;

            text = filter.apply(message, text);
            if (text == null)
                return null;
        }
        return text;
    }

    public void registerFilter(MessageFilter filter) {
        filters.addIfAbsent(filter);
    }

    public void unregisterFilter(MessageFilter filter) {
        filters.remove(filter);
    }
}

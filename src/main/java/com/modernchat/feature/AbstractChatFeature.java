package com.modernchat.feature;

import com.modernchat.ModernChatConfig;
import com.modernchat.event.FeatureChangedEvent;
import com.modernchat.event.FeatureStartedEvent;
import com.modernchat.event.FeatureStoppedEvent;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;

public abstract class AbstractChatFeature<T extends ChatFeatureConfig> implements ChatFeature<T> {

    protected final T config;
    protected final EventBus eventBus;

    private ConfigChangedHandler configChangeHandler;

    // Whether the feature is started. The Enable setting is compared against this rather than
    // the change's old value, which is null while the setting still holds its default.
    private volatile boolean running = false;

    protected AbstractChatFeature(ModernChatConfig config, EventBus eventBus) {
        this.config = partitionConfig(config);
        this.eventBus = eventBus;
    }

    protected abstract T partitionConfig(ModernChatConfig config);

    protected void onFeatureConfigChanged(ConfigChanged e) {
        // Default implementation does nothing
    }

    @Override
    public T getConfig() {
        return config;
    }

    @Override
    public void startUp() {
        running = true;
        eventBus.register(this);

        if (configChangeHandler == null) {
            configChangeHandler = new ConfigChangedHandler();
            eventBus.register(configChangeHandler);
        }
    }

    @Override
    public void shutDown(boolean fullShutdown) {
        running = false;
        eventBus.unregister(this);

        if (fullShutdown) {
            if (configChangeHandler != null) {
                eventBus.unregister(configChangeHandler);
                configChangeHandler = null;
            }
        }
    }

    public class ConfigChangedHandler {

        @Subscribe
        public void onConfigChanged(ConfigChanged e) {
            if (!e.getGroup().equals(ModernChatConfig.GROUP))
                return;

            String configGroup = getConfigGroup();
            String key = e.getKey();
            if (!key.startsWith(configGroup + "_"))
                return;

            if (key.endsWith("_Enabled")) {
                // If the feature is disabled, we can soft-shut it down. The setting is read back
                // (an unset value reads as its default) and compared with whether it runs.
                boolean enabling = isEnabled();
                if (!enabling && running) {
                    shutDown();
                    eventBus.post(new FeatureStoppedEvent(AbstractChatFeature.this));
                } else if (enabling && !running) {
                    startUp();
                    eventBus.post(new FeatureStartedEvent(AbstractChatFeature.this));
                }
            }

            onFeatureConfigChanged(e);
            eventBus.post(new FeatureChangedEvent(AbstractChatFeature.this));
        }
    }
}

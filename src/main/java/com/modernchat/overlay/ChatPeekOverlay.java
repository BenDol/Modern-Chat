package com.modernchat.overlay;

import com.modernchat.ModernChatConfig;
import com.modernchat.common.ChatProxy;
import com.modernchat.common.MessageLine;
import com.modernchat.draw.Tab;
import com.modernchat.util.ChatUtil;
import com.modernchat.util.ClientUtil;
import com.modernchat.util.StringUtil;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Point;

import javax.inject.Inject;
import javax.inject.Provider;
import java.awt.Rectangle;

public class ChatPeekOverlay extends MessageContainer
{
    @Inject private ChatProxy chatProxy;
    @Inject private ModernChatConfig mainConfig;
    @Inject private Provider<ChatOverlay> chatOverlayProvider;

    public ChatPeekOverlay() {
        setPeekOverlay(true);
        setCanShowDecider((c) -> {
            // The system widget check is the per-client-tick snapshot; the direct widget
            // walk used to run here on every frame and every client tick
            return !isHidden() && (chatProxy == null ||
                (chatProxy.isHidden() && chatProxy.isLegacyHidden() && !chatProxy.isSystemWidgetActive()));
        });
        setBoundsProvider(() -> chatProxy != null ? chatProxy.getBounds() : null);
    }

    @Override
    protected Rectangle calculateViewPort(Rectangle r) {
        Rectangle viewPort = super.calculateViewPort(r);
        if (viewPort == null || config.isFollowChatBox())
            return viewPort;

        // The bottom left of the game
        Point offset = config.getOffset();
        return new Rectangle(offset.getX(), client.getCanvasHeight() - viewPort.height + offset.getY(),
            viewPort.width, viewPort.height);
    }

    @Override
    public void pushLine(MessageLine line) {
        pushFadeAware(line.getType(), line.isCollapsed(), () -> super.pushLine(line));
    }

    @Override
    public void pushLine(String s, ChatMessageType type, long timestamp, String sender,
                         String receiver, String targetName, String prefix)
    {
        pushFadeAware(type, false, () -> super.pushLine(s, type, timestamp, sender, receiver, targetName, prefix));
    }

    /**
     * In per-line fade mode an allowed line un-fades itself via its fresh timestamp, while a
     * suppressed line (spam, collapsed, muted tab, GE suppression) inherits the current
     * overlay fade so it cannot revive the backdrop. In container mode an allowed line
     * resets the container-wide fade, matching the original behavior.
     */
    private void pushFadeAware(ChatMessageType type, boolean collapsed, Runnable push) {
        final boolean autoReset = canAutoResetFade(type, collapsed);

        if (isFadePerLine()) {
            if (!autoReset) {
                beginInheritedFadePush();
            }
            try {
                push.run();
            } finally {
                endInheritedFadePush();
            }
            return;
        }

        push.run();

        if (autoReset) {
            resetFade();
        }
    }

    public boolean canAutoResetFade(ChatMessageType type, boolean isCollapsed) {
        if (type == ChatMessageType.AUTOTYPER || type == ChatMessageType.SPAM) {
            return false;
        }

        // Collapsed (repeated) messages only block the fade reset when the user opted out
        if (isCollapsed && !config.isUnfadeOnCollapsed()) {
            return false;
        }

        // Check if the peek source tab itself is muted
        if (isPeekSourceTabMuted()) {
            return false;
        }

        // Check if we're at the GE and suppression is enabled
        // Exception: always allow fade reset for Friends Chat, Clan Chat, and Private messages
        if (mainConfig.featurePeek_SuppressFadeAtGE() && ClientUtil.isAtGrandExchange(client)) {
            return isImportantMessageType(type);
        }

        return true;
    }

    private boolean isPeekSourceTabMuted() {
        String sourceKey = mainConfig.featurePeek_SourceTabKey();
        if (StringUtil.isNullOrEmpty(sourceKey)) {
            return false;
        }

        Tab sourceTab = chatOverlayProvider.get().getTabsByKey().get(sourceKey);
        return sourceTab != null && sourceTab.isMuted();
    }

    private boolean isImportantMessageType(ChatMessageType type) {
        return ChatUtil.isPrivateMessage(type)
            || ChatUtil.isFriendsChatMessage(type)
            || ChatUtil.isClanMessage(type);
    }
}

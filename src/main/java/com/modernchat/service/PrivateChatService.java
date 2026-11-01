package com.modernchat.service;

import com.modernchat.ModernChatConfig;
import com.modernchat.common.ChatMessageBuilder;
import com.modernchat.common.ChatProxy;
import com.modernchat.common.NotificationService;
import com.modernchat.event.ChatSendLockedEvent;
import com.modernchat.util.ChatUtil;
import com.modernchat.util.ClientUtil;
import com.modernchat.util.StringUtil;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.PostClientTick;
import net.runelite.api.events.VarClientStrChanged;
import net.runelite.api.gameval.VarClientID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.Keybind;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.KeyManager;
import net.runelite.client.util.Text;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.Color;
import java.awt.event.KeyEvent;
import java.util.Locale;

@Slf4j
@Singleton
public class PrivateChatService implements ChatService, KeyListener {

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private EventBus eventBus;
    @Inject private KeyManager keyManager;
    @Inject private NotificationService notificationService;
    @Inject private MessageService messageService;
    @Inject private ChatProxy chatProxy;
    @Inject private ModernChatConfig config;

    private volatile String lastPmFrom = null;
    private volatile boolean canShowLockMessage = true;
    @Getter private volatile String lastChatInput;

    // Queue to execute scripts after the frame (avoids reentrancy)
    @Getter
    private volatile String pmTarget = null;
    private volatile String pendingPmTarget = null;
    private volatile String pendingPrefill = null;
    // Compose window to bring back once the send lock expires; polled on the client thread
    private volatile String reopenPmTarget = null;
    private volatile long reopenPmAtMs = 0L;

    @Override
    public void startUp() {
        eventBus.register(this);
        keyManager.registerKeyListener(this);

        reset();
    }

    @Override
    public void shutDown() {
        eventBus.unregister(this);
        keyManager.unregisterKeyListener(this);

        reset();
    }

    protected void reset() {
        lastPmFrom = null;
        lastChatInput = null;
        pmTarget = null;
        pendingPmTarget = null;
        pendingPrefill = null;
        reopenPmTarget = null;
        canShowLockMessage = true;
    }

    @Override
    public void keyTyped(KeyEvent e) {
    }

    @Override
    public void keyReleased(KeyEvent e) {
    }

    @Override
    public void keyPressed(KeyEvent e) {
        Keybind hideKb = config.featureToggle_EscapeHides();
        if (hideKb != null && !Keybind.NOT_SET.equals(hideKb) && hideKb.matches(e)) {
            cancelPrivateMessage();
        } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
            clientThread.invoke(() -> {
                if (ClientUtil.isSystemTextEntryActive(client)) {
                    String lastInputText = ClientUtil.getSystemInputText(client);
                    if (StringUtil.isNullOrEmpty(lastInputText)) {
                        cancelPrivateMessage();
                    }
                }
            });
        }
    }

    @Subscribe
    public void onChatMessage(ChatMessage e) {
        final ChatMessageType t = e.getType();
        if (t == ChatMessageType.PRIVATECHAT || t == ChatMessageType.MODPRIVATECHAT) {
            lastPmFrom = ChatUtil.toJagexName(Text.removeTags(e.getName()));
            log.debug("lastPmFrom = {}", lastPmFrom);
        }
    }

    @Subscribe
    public void onVarClientStrChanged(VarClientStrChanged e) {
        if (e.getIndex() != VarClientID.CHATINPUT)
            return;

        if (chatProxy.isHidden())
            return;

        if (ClientUtil.isSystemTextEntryActive(client))
            return; // Don't do anything if a system prompt is active

        lastChatInput = client.getVarcStrValue(VarClientID.CHATINPUT);
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged e) {
        if (e.getGameState() == GameState.LOGIN_SCREEN)
            reset();
    }

    @Subscribe
    public void onPostClientTick(PostClientTick e) {
        final String reopen = reopenPmTarget;
        if (reopen != null && System.currentTimeMillis() >= reopenPmAtMs) {
            reopenPmTarget = null;
            if (StringUtil.isNullOrEmpty(pmTarget))
                setPmTarget(reopen);
        }

        if (ClientUtil.isSystemTextEntryActive(client)) {
            // If a system prompt is active, don't open PM interface
            return;
        }

        String target = pendingPmTarget;
        if (target == null || target.isEmpty()) {
            target = pmTarget; // Use the current target if no pending
        }

        if (target == null || target.isEmpty()) {
            return;
        }

         if (messageService.isSendLocked()) {
            if (canShowLockMessage) {
                long remainingLock = Math.max(0, messageService.getSendLockedUntil() - System.currentTimeMillis());
                canShowLockMessage = false;
                notificationService.pushChatMessage(new ChatMessageBuilder()
                    .append("You are sending PMs too quickly. Please wait ")
                    .append(Color.RED, String.format(Locale.ROOT, "%.1f", remainingLock / 1000.0))
                    .append(Color.RED, " seconds."));
            }
            return;
        }

        canShowLockMessage = true;

        final String currentTarget = ChatUtil.toJagexName(target);
        final String body = pendingPrefill;
        pendingPmTarget = null;
        pendingPrefill = null;

        if (!chatProxy.startPrivateMessage(currentTarget, body, () -> {}))
            setPmTarget(null);
    }

    @Subscribe
    public void onChatSendLockedEvent(ChatSendLockedEvent e) {
        if (!e.isPrivate())
            return;

        var lockDelay = Math.max(0, messageService.getSendLockedUntil() - System.currentTimeMillis());

        String lastPmTarget = getPmTarget();
        cancelPrivateMessage();

        ChatMessageBuilder messageBuilder = new ChatMessageBuilder()
            .append("You are sending PMs too quickly. Please wait ")
            .append(Color.RED, String.format(Locale.ROOT, "%.1f", lockDelay / 1000.0))
            .append(Color.RED, " seconds");

        if (lockDelay < 10000 && !StringUtil.isNullOrEmpty(lastPmTarget)) {
            messageBuilder.append(" (reopening chat momentarily)");
            reopenPmAtMs = System.currentTimeMillis() + lockDelay;
            reopenPmTarget = lastPmTarget;
        }

        notificationService.pushChatMessage(messageBuilder);
    }

    public void setPmTarget(String pmTarget) {
        this.pmTarget = pmTarget;
        canShowLockMessage = true; // Reset lock message state
    }

    public void cancelPrivateMessage() {
        reopenPmTarget = null;

        String lastPmTarget = getPmTarget();
        if (lastPmTarget == null || lastPmTarget.isEmpty()) {
            return;
        }

        setPmTarget(null);

        ClientUtil.cancelPrivateMessage(client, clientThread, ()-> {});
    }

    public void replyTo(String target) {
        if (target == null || target.isEmpty()) {
            log.warn("Reply target is empty or null");
            return;
        }

        // Queue for AFTER the frame to avoid "scripts are not reentrant"
        // If something is already queued, don't enqueue again this frame.
        if (pendingPmTarget == null) {
            pendingPmTarget = target;
            pendingPrefill = null; // currently null; kept for future use
        }
    }

    public void replyToLastPm(String body) {
        final String target = lastPmFrom;
        if (target == null || target.isEmpty()) {
            return;
        }

        // Queue for AFTER the frame to avoid "scripts are not reentrant"
        // If something is already queued, don't enqueue again this frame.
        if (pendingPmTarget == null) {
            pendingPmTarget = target;
            pendingPrefill = body; // currently null; kept for future use
        }
    }

    public void clearChatInput() {
        chatProxy.clearInput(()-> {
            lastChatInput = null; // Clear last chat input
        });
    }
}

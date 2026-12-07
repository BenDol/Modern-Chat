package com.modernchat.feature;

import com.modernchat.ModernChatConfig;
import com.modernchat.common.ChatProxy;
import com.modernchat.common.WidgetBucket;
import com.modernchat.compat.remapper.KeyRemappingService;
import com.modernchat.event.ChatToggleEvent;
import com.modernchat.event.DialogOptionsClosedEvent;
import com.modernchat.event.FeatureStartedEvent;
import com.modernchat.util.ClientUtil;
import com.modernchat.util.GeometryUtil;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.Keybind;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.util.Text;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.Canvas;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;

import static com.modernchat.feature.ToggleChatFeature.ToggleChatFeatureConfig;

@Slf4j
@Singleton
public class ToggleChatFeature extends AbstractChatFeature<ToggleChatFeatureConfig>
	implements KeyListener
{
	@Override
	public String getConfigGroup() {
		return "featureToggle";
	}

	public interface ToggleChatFeatureConfig extends ChatFeatureConfig
	{
		boolean featureToggle_Enabled();
		Keybind featureToggle_ToggleKey();
		Keybind featureToggle_EscapeHides();
		boolean featureToggle_StartHidden();
		boolean featureToggle_AutoHideOnSend();
		boolean featureToggle_LockCameraWhenVisible();
		boolean featureToggle_OpenOnTypedKeys();
	}

	private static final int DEFER_HIDE_DELAY_TICKS = 0;   // initial wait before first check
	private static final int DEFER_HIDE_TIMEOUT_TICKS = 5; // give up if input never clears
	private static final int PENDING_OPEN_TIMEOUT_TICKS = 2; // safety: drop a pending open that never ran
	public static Rectangle LAST_CHAT_BOUNDS = null;

	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private KeyManager keyManager;
	@Inject private MouseManager mouseManager;
	@Inject private WidgetBucket widgetBucket;
	@Inject private ChatProxy chatProxy;
	@Inject private KeyRemappingService keyRemappingService;

	private boolean loggedIn = false;

	// Deferred hide state
	private boolean deferredHideRequested = false;
	private int deferDelayTicksLeft = 0;
	private int deferTimeoutTicksLeft = 0;

	// Pending-open state: set on the AWT thread when a typed trigger char is
	// consumed, cleared on the client thread once the deferred show() runs (or
	// aborts/expires). While set, keyTyped consumes and buffers every printable
	// keystroke so none leak to the client in the consume-then-invoke gap.
	// pendingOpenSeed guards all pending-open fields; pendingOpen is volatile
	// so the AWT fast path can check it without locking.
	private final StringBuilder pendingOpenSeed = new StringBuilder();
	private volatile boolean pendingOpen = false;
	private int pendingOpenTimeoutTicks = 0;

	@Inject
	public ToggleChatFeature(ModernChatConfig config, EventBus eventBus) {
		super(config, eventBus);
	}

	@Override
	protected ToggleChatFeatureConfig partitionConfig(ModernChatConfig config) {
		return new ToggleChatFeatureConfig() {
			@Override public boolean featureToggle_Enabled() { return config.featureToggle_Enabled(); }
			@Override public Keybind featureToggle_ToggleKey() { return config.featureToggle_ToggleKey(); }
			@Override public Keybind featureToggle_EscapeHides() { return config.featureToggle_EscapeHides(); }
			@Override public boolean featureToggle_StartHidden() { return config.featureToggle_StartHidden(); }
			@Override public boolean featureToggle_AutoHideOnSend() { return config.featureToggle_AutoHideOnSend(); }
			@Override public boolean featureToggle_LockCameraWhenVisible() { return config.featureToggle_LockCameraWhenVisible(); }
			@Override public boolean featureToggle_OpenOnTypedKeys() { return config.featureToggle_OpenOnTypedKeys(); }
		};
	}

	@Override
	public boolean isEnabled() {
		return config.featureToggle_Enabled();
	}

	@Override
	public void startUp() {
		super.startUp();

		keyManager.registerKeyListener(this);

		if (loggedIn) {
			clientThread.invokeAtTickEnd(() -> setHidden(config.featureToggle_StartHidden(), false));
		}
	}

	@Override
	public void shutDown(boolean fullShutdown) {
		super.shutDown(fullShutdown);

		keyManager.unregisterKeyListener(this);

		// Never leave keystroke consumption armed; this also cancels any open
		// still queued on the client thread (the invoke re-checks pendingOpen).
		endPendingOpen();

		clientThread.invoke(() -> setHidden(false, false));
	}

	@Override
	public void onFeaturesStarted() {
		super.onFeaturesStarted();

		// We want to register this after all the other features have started,
		// so that it can be overridden.
		keyManager.unregisterKeyListener(this);
		keyManager.registerKeyListener(this);
	}

	@Subscribe
	public void onFeatureStartedEvent(FeatureStartedEvent e) {
		if (e.getFeature().getClass().equals(ChatRedesignFeature.class)) {
			// We need to make sure our key listener is registered after the chat redesign's,
			// so that we don't take priority and consume first.
			keyManager.unregisterKeyListener(this);
			keyManager.registerKeyListener(this);
		}
	}

	@Override
	public void keyTyped(KeyEvent e) {
		if (e.isConsumed())
			return;

		char ch = e.getKeyChar();

		// A deferred open is already queued on the client thread; buffer the
		// keystroke so it can't leak to the client before the input takes focus.
		if (pendingOpen) {
			bufferPendingKeystroke(e, ch);
			return;
		}

		// Cheap char test first, before any config lookup
		if (ch != '/' && ch != ':' && ch != '!')
			return;

		if (!config.featureToggle_OpenOnTypedKeys())
			return;

		// Modern chat only - KeyRemapping's slash-unlock owns the legacy path
		if (chatProxy.isLegacy())
			return;

		// Only seed when the input isn't already taking typed keys; the overlay's
		// key listener runs before this one and consumes typed chars when focused.
		if (!chatProxy.isHidden() && chatProxy.isInputFocused())
			return;

		if (chatProxy.isSystemWidgetActive())
			return;

		// Another game input owns the keyboard (world map search, etc.); a per-tick
		// snapshot here, re-checked on the client thread in canOpenChatCT() below.
		if (chatProxy.isGameInputFocused())
			return;

		// Consume so the client never sees the char; it is seeded below instead.
		e.consume();

		beginPendingOpen(ch);

		clientThread.invoke(() -> {
			try {
				// Skip if the pending open was cancelled (shutdown/timeout) meanwhile,
				// and re-check widget state on the client thread before showing.
				if (pendingOpen && canOpenChatCT()) {
					show();
					flushPendingOpenCT();
				}
			} finally {
				// Always clear, even if the open aborted or threw, so keyTyped
				// can't keep consuming keystrokes. On abort the seed is dropped.
				endPendingOpen();
			}
		});
	}

	/**
	 * While an open is pending, consume printable keystrokes and append them to
	 * the seed buffer so they arrive in the chat input instead of the client.
	 */
	private void bufferPendingKeystroke(KeyEvent e, char ch) {
		if (ch == KeyEvent.CHAR_UNDEFINED || Character.isISOControl(ch))
			return; // let non-printable keys through untouched

		synchronized (pendingOpenSeed) {
			if (!pendingOpen)
				return;

			pendingOpenSeed.append(ch);
		}
		e.consume();
	}

	private void beginPendingOpen(char ch) {
		synchronized (pendingOpenSeed) {
			pendingOpenSeed.setLength(0);
			pendingOpenSeed.append(ch);
			pendingOpenTimeoutTicks = PENDING_OPEN_TIMEOUT_TICKS;
			pendingOpen = true;
		}

		// Notify the key remapping compat synchronously (still on AWT) so camera
		// or F-key remapping can't remap keystrokes typed in the gap - mirrors
		// how KeyRemappingKeyListener flips typing on AWT for VK_SLASH.
		keyRemappingService.setChatOpenPending(true);
	}

	/**
	 * MUST be on client thread: seeds the buffered keystrokes into the chat input
	 * and clears the pending-open state. Runs under the seed lock so a keystroke
	 * is either buffered before the splice or handled by the now-focused input.
	 */
	private void flushPendingOpenCT() {
		synchronized (pendingOpenSeed) {
			if (pendingOpen && pendingOpenSeed.length() > 0)
				chatProxy.setInputText(chatProxy.getInputText() + pendingOpenSeed);

			pendingOpenSeed.setLength(0);
			pendingOpenTimeoutTicks = 0;
			pendingOpen = false;
		}
		keyRemappingService.setChatOpenPending(false);
	}

	/** Clears the pending-open state and drops any buffered seed. Idempotent. */
	private void endPendingOpen() {
		synchronized (pendingOpenSeed) {
			pendingOpenSeed.setLength(0);
			pendingOpenTimeoutTicks = 0;
			pendingOpen = false;
		}
		keyRemappingService.setChatOpenPending(false);
	}

	/**
	 * MUST be on client thread: widget-dependent re-check that nothing else owns
	 * keyboard input before opening chat. Mirrors the guards KeyRemappingService
	 * uses in chatboxFocused() and isDialogOpen().
	 */
	private boolean canOpenChatCT() {
		if (ClientUtil.isSystemWidgetActive(client))
			return false;

		if (ClientUtil.isGameInputFocused(client))
			return false;

		// Bank pin keypad visible - don't open over the Keyboard Bankpin feature
		return ClientUtil.isHidden(client, InterfaceID.BankpinKeypad.UNIVERSE);
	}

	@Override
	public void keyReleased(KeyEvent e) {
	}

	@Override
	public void keyPressed(KeyEvent e) {
		if (!chatProxy.isHidden() && config.featureToggle_LockCameraWhenVisible()) {
			switch (e.getKeyCode()) {
				case java.awt.event.KeyEvent.VK_LEFT:
				case java.awt.event.KeyEvent.VK_RIGHT:
				case java.awt.event.KeyEvent.VK_UP:
				case java.awt.event.KeyEvent.VK_DOWN:
					e.consume(); // don’t let the client see the key
					return;
			}
		}

		// Handle the configured hide hotkey before isConsumed check - KeyRemapping
		// consumes Escape when exiting typing mode, but we still need to hide our chat.
		// Do NOT consume the event so the client can still process it (e.g. close interfaces).
		Keybind hideKb = config.featureToggle_EscapeHides();
		if (hideKb != null && !Keybind.NOT_SET.equals(hideKb) && hideKb.matches(e) && !chatProxy.isSystemWidgetActive()) {
			clientThread.invoke(this::hide);
			return;
		}

		Keybind kb = config.featureToggle_ToggleKey();
		if (kb == null || kb.getKeyCode() != e.getKeyCode() || kb.getModifiers() != e.getModifiersEx()) {
			// log out the key event and kb for debugging purposes
			log.debug("KeyPressed: keycode={}, char='{}', modifiers={}, kb={}",
				e.getKeyCode(), e.getKeyChar(), e.getModifiersEx(), kb);
            return;
        }

		if (log.isDebugEnabled()) {
			log.debug("Toggle key pressed (systemWidgetActive={}, hidden={}, legacy={})",
				chatProxy.isSystemWidgetActive(), chatProxy.isHidden(), chatProxy.isLegacy());
		}

		// Enter that just sent a message with Auto-hide on send off: the game needs the key to
		// send it (so it is not consumed), but the chat stays open
		if (chatProxy.isSendOnlyEnter(e)) {
			return;
		}

		// Don't toggle when a system widget is active (dialog, "Enter amount:", etc.)
		// This prevents the deferred toggle from firing after the system input closes.
		if (chatProxy.isSystemWidgetActive()) {
			return;
		}

		// Enter belongs to the world map search (or another game input) while it has the keyboard
		if (chatProxy.isGameInputFocused()) {
			return;
		}

		clientThread.invokeLater(() -> {
			// If we are currently typing in a system prompt,
			// do not toggle chat visibility.
			if (ClientUtil.isSystemWidgetActive(client)) {
				log.debug("Toggle aborted, system widget active");
				cancelDeferredHide();
				return;
			}

			if (ClientUtil.isGameInputFocused(client)) {
				log.debug("Toggle aborted, a game input has the keyboard");
				return;
			}

			// If there is actual text ready to send in chat, defer the hide.
			if (hasPendingChatInputCT()) {
				if (!chatProxy.isHidden() && config.featureToggle_AutoHideOnSend()) {
					scheduleDeferredHide();
				}
				return;
			}

			boolean hidden = !chatProxy.isHidden();
			setHidden(hidden, true); // the toggle key opens the chat to type in
		});

		//e.consume();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e) {
		if (e.getGameState() == GameState.LOGGED_IN && !loggedIn) {
			clientThread.invokeLater(() -> {
				// If logging in while a prompt is open, avoid immediate hide
				if (config.featureToggle_StartHidden()) {
					scheduleDeferredHide();
				} else {
					setHidden(false, false);
				}
			});
			loggedIn = true;
		} else if (e.getGameState() == GameState.LOGIN_SCREEN || e.getGameState() == GameState.HOPPING) {
			loggedIn = false;
		}
	}

	@Subscribe
	public void onDialogOptionsClosedEvent(DialogOptionsClosedEvent e) {
		clientThread.invoke(() -> {
			if (chatProxy.isAutoHide() && !chatProxy.isHidden() && chatProxy.isLegacy()) {
				chatProxy.setHidden(true);
			}
		});
	}

	@Subscribe
	public void onGameTick(GameTick tick) {
		expirePendingOpen();
		handleDeferredHide();
	}

	/**
	 * Safety net: if the queued open never ran (client stall, shutdown race),
	 * stop consuming keystrokes after a couple of game ticks.
	 */
	private void expirePendingOpen() {
		if (!pendingOpen)
			return;

		synchronized (pendingOpenSeed) {
			if (!pendingOpen)
				return;

			if (--pendingOpenTimeoutTicks > 0)
				return;
		}

		log.debug("Pending chat open never completed, dropping buffered keystrokes");
		endPendingOpen();
	}

	private boolean handleDeferredHide() {
		if (!deferredHideRequested && !chatProxy.isAutoHide()) {
			return false;
		}

		// If a system prompt appears during deferral, abort the hide
		if (ClientUtil.isSystemWidgetActive(client)) {
			cancelDeferredHide();
			return false;
		} else if (chatProxy.isAutoHide()) {
			chatProxy.setAutoHide(false);
			hide();
			cancelDeferredHide();
			return true;
		}

		// Initial short delay to allow the client to process an Enter press
		if (deferDelayTicksLeft > 0) {
			deferDelayTicksLeft--;
			return false;
		}

		// After delay, wait until the chat input has cleared (message sent)
		Widget chatWidget = widgetBucket.getChatboxViewportWidget();
		if (chatWidget != null) {
			LAST_CHAT_BOUNDS = chatWidget.getBounds();
		}

		boolean isChatBoundsValid = (LAST_CHAT_BOUNDS != null && !GeometryUtil.isInvalidChatBounds(LAST_CHAT_BOUNDS));

		if (!hasPendingChatInputCT() && isChatBoundsValid) {
			hide();
			return true;
		}

		// Still pending; keep waiting up to the timeout
		if (deferTimeoutTicksLeft > 0) {
			deferTimeoutTicksLeft--;
		}
		else if (isChatBoundsValid) {
			// Timed out, do nothing
			cancelDeferredHide();
		}
		return false;
	}

	public void hide() {
		setHidden(true, false);
	}

	/** Opens the chat to type in: shown with the input focused. */
	public void show() {
		setHidden(false, true);
	}

	public void scheduleDeferredHide() {
		deferredHideRequested = true;
		deferDelayTicksLeft = DEFER_HIDE_DELAY_TICKS;
		deferTimeoutTicksLeft = DEFER_HIDE_TIMEOUT_TICKS;
	}

	public void cancelDeferredHide() {
		deferredHideRequested = false;
		deferDelayTicksLeft = 0;
		deferTimeoutTicksLeft = 0;
	}

	/**
	 * Shows or hides the chat. A show with {@code focus} is the player opening it to type: the
	 * input takes the keys and Key Remapping stops remapping them. A show without it (login,
	 * the feature turning off) leaves the keys with the game, so nothing is posted.
	 */
	private void setHidden(boolean hidden, boolean focus) {
		cancelDeferredHide();

		Widget root = widgetBucket.getChatWidget();
		if (root != null) {
			LAST_CHAT_BOUNDS = root.getBounds();
		}

		boolean wasHidden = chatProxy.isHidden();
		if (wasHidden == hidden)
			return;

		chatProxy.setHidden(hidden);
		if (hidden) {
			eventBus.post(new ChatToggleEvent(true));
		} else if (focus && !chatProxy.isHidden()) {
			chatProxy.focusInput();
			eventBus.post(new ChatToggleEvent(false));
		}
	}

	private boolean isCanvasFocused() {
		Canvas canvas = client.getCanvas();
		return canvas != null && canvas.hasFocus();
	}

	/** MUST be on client thread: true if the chat input line contains a real message to send. */
	private boolean hasPendingChatInputCT() {
		if (chatProxy.isLegacyHidden())
			return false;

		Widget input = ClientUtil.getChatInputWidget(client);
		if (input == null || input.isHidden())
			return false;

		String raw = input.getText();
		if (raw == null)
			return false;

		String t = Text.removeTags(raw).trim();
		if (t.isEmpty())
			return false;

        // empty chat placeholder
        return !t.endsWith(": *") && !t.endsWith(ClientUtil.PRESS_ENTER_TO_CHAT);
    }

}

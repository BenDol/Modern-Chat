package com.modernchat;

import com.google.inject.Provides;
import com.modernchat.compat.remapper.KeyRemappingService;
import com.modernchat.common.Anchor;
import com.modernchat.common.ChatMessageBuilder;
import com.modernchat.common.ChatProxy;
import com.modernchat.common.NotificationService;
import com.modernchat.common.PrivateChatAnchor;
import com.modernchat.common.WidgetBucket;
import com.modernchat.event.DialogOptionsClosedEvent;
import com.modernchat.event.DialogOptionsOpenedEvent;
import com.modernchat.event.FeatureStartedEvent;
import com.modernchat.event.FeatureStoppedEvent;
import com.modernchat.event.LegacyChatVisibilityChangeEvent;
import com.modernchat.event.MessageLayerClosedEvent;
import com.modernchat.event.MessageLayerOpenedEvent;
import com.modernchat.event.NotificationEvent;
import com.modernchat.feature.ChatFeature;
import com.modernchat.feature.ChatRedesignFeature;
import com.modernchat.feature.MessageHistoryChatFeature;
import com.modernchat.overlay.ChatOverlay;
import com.modernchat.feature.NotificationChatFeature;
import com.modernchat.feature.PeekChatFeature;
import com.modernchat.feature.ToggleChatFeature;
import com.modernchat.feature.command.CommandsChatFeature;
import com.modernchat.service.ChatColorsService;
import com.modernchat.service.FilterService;
import com.modernchat.service.FontService;
import com.modernchat.service.ForceRecolorService;
import com.modernchat.service.GameChatBridge;
import com.modernchat.service.ImageService;
import com.modernchat.service.MessageFilterService;
import com.modernchat.service.MessageService;
import com.modernchat.service.PrivateChatService;
import com.modernchat.service.ProfileService;
import com.modernchat.service.RankIconService;
import com.modernchat.service.RsnHiderService;
import com.modernchat.service.SoundService;
import com.modernchat.service.SpamFilterService;
import com.modernchat.service.TutorialService;
import com.modernchat.util.ChatUtil;
import com.modernchat.util.ClientUtil;
import com.modernchat.util.GeometryUtil;
import com.modernchat.util.StringUtil;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.PostClientTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.VarClientStrChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

import javax.inject.Inject;
import javax.inject.Named;
import java.awt.Color;
import java.awt.Rectangle;
import java.io.IOException;
import java.time.Instant;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.modernchat.common.NotifyType.MESSAGE_RECEIVED;

@Slf4j
@PluginDescriptor(
	name = "Modern Chat",
	description = "A chat plugin for RuneLite that modernizes the chat experience with additional features.",
	tags = {"chat", "modern", "quality of life"},
	// must match the Plugin Hub manifest name (plugin-hub plugins/modern-chat), the packager
	// rejects anything else; data lives in .runelite/plugin-data/<internalName>
	internalName = "modern-chat",
	// moves the pre-Filepath .runelite/modern-chat folder (profiles) on first use
	legacyDataDirectory = "modern-chat"/*,
	conflicts = "Key Remapping"*/
)
public class ModernChatPlugin extends Plugin {

	private static final String EXTENDED_BINDING_ID = "toggleChat";

	@Inject private Client client;
	@Inject @Named("developerMode") private boolean developerMode;
	@Inject private ClientThread clientThread;
	@Inject private ClientToolbar clientToolbar;
	@Inject private EventBus eventBus;
	@Inject private ConfigManager configManager;
	@Inject private ChatMessageManager chatMessageManager;
	@Inject private FontService fontService;
	@Inject private SoundService soundService;
	@Inject private NotificationService notificationService;
	@Inject private ProfileService profileService;
	@Inject private TutorialService tutorialService;
	@Inject private ModernChatConfig config;
	@Inject private PrivateChatService privateChatService;
    @Inject private FilterService filterService;
    @Inject private MessageService messageService;
    @Inject private GameChatBridge gameChatBridge;
    @Inject private ImageService imageService;
    @Inject private SpamFilterService spamFilterService;
	@Inject private ForceRecolorService forceRecolorService;
	@Inject private RsnHiderService rsnHiderService;
	@Inject private RankIconService rankIconService;
	@Inject private ChatColorsService chatColorsService;
	@Inject private MessageFilterService messageFilterService;
	@Inject private KeyRemappingService keyRemappingService;
	@Inject private WidgetBucket widgetBucket;
	@Inject private ChatProxy chatProxy;
	@Inject private ChatOverlay chatOverlay;

	//@Inject private ExampleChatFeature exampleChatFeature;
	@Inject private ToggleChatFeature toggleChatFeature;
	@Inject private PeekChatFeature peekChatFeature;
	@Inject private CommandsChatFeature commandsChatFeature;
	@Inject private NotificationChatFeature notificationChatFeature;
	@Inject private MessageHistoryChatFeature messageHistoryChatFeature;
	@Inject private ChatRedesignFeature chatRedesignFeature;

	private ModernChatPanel panel;
	private NavigationButton navButton;

	private Set<ChatFeature<?>> features;
	private final AtomicBoolean chatVisible = new AtomicBoolean(false);
	private final AtomicBoolean dialogOpen = new AtomicBoolean(false);
	private volatile Anchor pmAnchor = null;
	private volatile Rectangle lastChatBounds;
	private boolean loggedIn;

	@Provides
	ModernChatConfig provideConfig(ConfigManager configManager) {
		return configManager.getConfig(ModernChatConfig.class);
	}

	@Override
	protected void startUp() {
		initDataDirectories();
		profileService.startUp();
		panel = new ModernChatPanel(profileService, spamFilterService, configManager);

		widgetBucket.startUp();
        filterService.startUp();
        messageService.startUp();
        gameChatBridge.startUp();
        privateChatService.startUp();
        spamFilterService.startUp();
		fontService.startUp();
		soundService.startUp();
		imageService.startUp();
		forceRecolorService.startUp();
		rsnHiderService.startUp();
		rankIconService.startUp();
		chatColorsService.startUp();
		messageFilterService.startUp();

		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "/com/modernchat/images/icon.png");
		if (icon == null) {
			// Fallback: 16x16 transparent
			icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		}

		navButton = NavigationButton.builder()
			.tooltip("Modern Chat")
			.icon(icon)
			.priority(5)
			.panel(panel)
			.build();

		clientToolbar.addNavigation(navButton);

		features = new HashSet<>();
		//addFeature(exampleChatFeature);
		addFeature(chatRedesignFeature);
		addFeature(toggleChatFeature);
		addFeature(peekChatFeature);
		addFeature(commandsChatFeature);
		addFeature(notificationChatFeature);
		addFeature(messageHistoryChatFeature);

		features.forEach((f) -> {
			f.startUp();

			if (!f.isEnabled())
				f.shutDown(false);
		});

		features.forEach((f) -> {
			if (f.isEnabled())
				f.onFeaturesStarted();
		});

		// Force an initial re-anchor if enabled once widgets are available
		lastChatBounds = null;

		keyRemappingService.startUp();
		keyRemappingService.checkConflictingPlugin();

		if (!config.featureExample_Enabled()) {
			toggleChatFeature.scheduleDeferredHide();

			Player localPlayer = client.getLocalPlayer();
			if (localPlayer != null) {
				startInstallIntro();
			}
		} else if (client.getGameState() == GameState.LOGGED_IN) {
			spamFilterService.showImportNoticeOnce();
		}
	}

	@Override
	protected void shutDown() {
		dialogOpen.set(false);
		if (navButton != null) {
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
		if (panel != null) {
			panel.onClose();
			panel = null;
		}
		profileService.shutDown();

		clientThread.invoke(this::resetSplitPmAnchor);

		widgetBucket.shutDown();
        filterService.shutDown();
        messageService.shutDown();
        gameChatBridge.shutDown();
        privateChatService.shutDown();
        spamFilterService.shutDown();
		fontService.shutDown();
		soundService.shutDown();
		tutorialService.shutDown();
		imageService.shutDown();
		forceRecolorService.shutDown();
		rsnHiderService.shutDown();
		rankIconService.shutDown();
		chatColorsService.shutDown();
		messageFilterService.shutDown();
		keyRemappingService.shutDown();

		if (features != null) {
			features.forEach((feature) -> {
				try {
					feature.shutDown(true);
				} catch (Exception e) {
					log.error("Error shutting down feature: {}", feature.getClass().getSimpleName(), e);
				}
			});
		}
		features = null;
	}

	protected void addFeature(ChatFeature<?> feature) {
		if (features == null) {
			log.warn("Cannot add feature {}: plugin is not started", feature.getClass().getSimpleName());
			return;
		}

		if (features.contains(feature)) {
			log.warn("Feature {} is already registered", feature.getClass().getSimpleName());
			return;
		}

		features.add(feature);
		log.debug("Feature {} added successfully", feature.getClass().getSimpleName());
	}

	/**
	 * Hand the plugin data folder to the services that persist files. Profiles
	 * live in the folder root (where the legacy migration puts them).
	 */
	private void initDataDirectories() {
		try {
			Filepath dataDir = getPluginDirectory();
			profileService.setProfilesDir(dataDir);
			spamFilterService.setDataDir(dataDir.joinSegment(SpamFilterService.SPAMFILTER_DIR));
		} catch (IOException | RuntimeException e) {
			// services keep working in memory, they just can't save
			log.error("Unable to open the Modern Chat data folder", e);
		}
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted e) {
		if (developerMode && "testbroadcast".equals(e.getCommand()))
			conjureTestBroadcast();
	}

	/**
	 * Dev-only (::testbroadcast): conjures a fake broadcast the same way the server
	 * does, so the banner and the newspost link (chain icon, "Copy newspost link") can
	 * be tested on demand. It carries the first link code the game maps to a web page.
	 * Commands arrive from inside the chat input script and scripts are not reentrant,
	 * so SPLITPM_CHANGED waits for the tick end, when no script is running.
	 */
	private void conjureTestBroadcast() {
		clientThread.invokeAtTickEnd(() -> {
			String linkCode = "";
			for (char code : ChatUtil.BROADCAST_LINK_CODES.toCharArray()) {
				String url = ChatUtil.getBroadcastWebLink(client, String.valueOf(code));
				if (url != null) {
					linkCode = String.valueOf(code);
					log.debug("Test broadcast uses link code {} ({})", code, url);
					break;
				}
			}
			client.addChatMessage(ChatMessageType.BROADCAST, "",
				"Test broadcast: banner layering check - right-click to copy the newspost link."
					+ (linkCode.isEmpty() ? "" : "|" + linkCode), null);
			client.setVarcIntValue(VarClientID.CHAT_LASTBROADCAST_TIME, client.getGameCycle());
			client.setVarcIntValue(VarClientID.BROADCAST_CLEARED_TIME, 0);
			client.runScript(ScriptID.SPLITPM_CHANGED);
		});
	}

	@Subscribe
	public void onMenuOpened(MenuOpened e) {
		MenuEntry[] entries = e.getMenuEntries();
		if (entries.length == 1)
			return;

		if (!config.general_ChatWithMenuEnabled())
			return;

		tryAddPrivateMessageMenuOption(entries);
	}

	private boolean tryAddPrivateMessageMenuOption(MenuEntry[] entries) {
		List<MenuEntry> targetEntries = new ArrayList<>();
		String playerTarget = null;
		int order = 0;

		for (int i = entries.length - 1; i >= 0; --i) {
			MenuEntry entry = entries[i];
			String option = entry.getOption();
			String target = entry.getTarget();

			if (!StringUtil.isNullOrEmpty(target) && ChatUtil.isPlayerType(entry.getType())) {
				playerTarget = entry.getTarget();
			}

			// try find sub-menu entry for private message first
			if (!StringUtil.isNullOrEmpty(target) && StringUtil.isNullOrEmpty(option) && entry.getType() == MenuAction.RUNELITE) {
				targetEntries.add(entry);
			}
			else if (!StringUtil.isNullOrEmpty(option) && option.equalsIgnoreCase("Message")) {
				playerTarget = target;
				order = i; // insert before this entry
			}
		}

		boolean addedToSubMenu = false;

		for (MenuEntry targetEntry : targetEntries) {
			String target = targetEntry.getTarget();
			if (StringUtil.isNullOrEmpty(target)) {
				continue;
			}

			Menu menu = targetEntry.getSubMenu();
			if (menu == null)
				continue;

			menu.createMenuEntry(1)
				.setOption("Chat with")
				.setTarget(target)
				.setType(MenuAction.RUNELITE_PLAYER)
				.setIdentifier(0)
				.onClick(me -> onPrivateMessageRightClick(target));
			addedToSubMenu = true;
		}

		if (!addedToSubMenu && !StringUtil.isNullOrEmpty(playerTarget)) {
			String finalTarget = playerTarget;
			client.getMenu().createMenuEntry(order)
				.setOption("Chat with")
				.setTarget(playerTarget)
				.setType(MenuAction.RUNELITE_PLAYER)
				.setIdentifier(0)
				.onClick(me -> onPrivateMessageRightClick(finalTarget));
		}

		return true;
	}

	private void onPrivateMessageRightClick(String target) {
		log.debug("Private message right-clicked: {}", target);
		String cleanedTarget = Text.removeTags(target);
		int index = cleanedTarget.indexOf(" (");
		if (index != -1)
			cleanedTarget = cleanedTarget.substring(0, index - 1);

		privateChatService.setPmTarget(cleanedTarget);
		privateChatService.clearChatInput();
	}

	@Subscribe
	public void onDialogOptionsOpenedEvent(DialogOptionsOpenedEvent e) {
		clientThread.invokeLater(() -> {
			if (chatProxy.isLegacyHidden()) {
				chatProxy.ensureLegacyChatVisible();
				chatProxy.setAutoHide(config.featureToggle_Enabled());
			}
		});
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged e) {
		if (e.getVarpId() == VarPlayerID.OPTION_PM) {
			if (!ClientUtil.isOnline(client))
				return;

			// Check if split PM chat is enabled or disabled at the end of the tick
			clientThread.invokeAtTickEnd(() -> {
				boolean disabled = client.getVarpValue(VarPlayerID.OPTION_PM) == 0;
				if (disabled && config.general_AnchorPrivateChat()) {
					notificationService.pushHelperNotification("Split PM chat was disabled, resetting anchor.");
					resetSplitPmAnchor();
				}
			});
		}
	}

	@Subscribe
	public void onPluginChanged(PluginChanged e) {
		if ("Key Remapping".equals(e.getPlugin().getName()))
			keyRemappingService.checkConflictingPlugin();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e) {
		if (!e.getGroup().equals(ModernChatConfig.GROUP))
			return;

		String key = e.getKey();
		if (key == null)
			return;

		if (key.endsWith("AnchorPrivateChat")) {
			if (Boolean.parseBoolean(e.getNewValue()) && client.getVarpValue(VarPlayerID.OPTION_PM) == 0) {
				notificationService.pushHelperNotification(new ChatMessageBuilder()
					.append("Please enable ")
					.append(Color.ORANGE, "Split friends private chat")
					.append(" in the OSRS settings for the 'Anchor Private Chat' feature."));
			}
		}
	}

	@Subscribe
	public void onFeatureStartedEvent(FeatureStartedEvent e) {
		keyRemappingService.shutDown();
		keyRemappingService.startUp();
	}

	@Subscribe
	public void onFeatureStoppedEvent(FeatureStoppedEvent e) {
		keyRemappingService.shutDown();
		keyRemappingService.startUp();
	}

	@Subscribe
	public void onVarClientStrChanged(VarClientStrChanged e) {
		if (e.getIndex() == VarClientID.MESLAYERINPUT) {
			// When the player starts typing into a system prompt, ensure chat is shown
			String s = client.getVarcStrValue(VarClientID.MESLAYERINPUT);
			if (s != null && chatProxy.isLegacyHidden() && chatProxy.isLegacy()) {
				chatProxy.ensureLegacyChatVisible();
				chatProxy.setAutoHide(config.featureToggle_Enabled());
			}
		}
	}

	@Subscribe
	public void onScriptPostFired(ScriptPostFired e) {
		Widget messageWidget = widgetBucket.getMessageLayerWidget();

		switch (e.getScriptId()) {
			case ScriptID.MESSAGE_LAYER_OPEN:
				// The private message prompt Modern Chat holds open to send PMs is not
				// a game dialog; it must not bring the legacy chat into view
				if (ClientUtil.isOwnPrivatePrompt(client))
					break;
				eventBus.post(new MessageLayerOpenedEvent(messageWidget,
					widgetBucket.isPmWidget(messageWidget)));
				break;
			case ScriptID.MESSAGE_LAYER_CLOSE:
				if (ChatUtil.OWN_PRIVATE_PROMPT_TARGET.get() != null)
					break;
				eventBus.post(new MessageLayerClosedEvent(messageWidget,
					widgetBucket.isPmWidget(messageWidget)));
				break;
		}
	}

	@Subscribe(priority = 1)
	public void onClientTick(ClientTick e) {
		chatProxy.refreshSystemWidgetActive();

		// Poll dialog state every tick to catch changes missed by WidgetLoaded/WidgetClosed
		// (e.g. game reusing widgets for the same NPC, or dialogs closing without events)
		updateDialogState(0);

		Widget chatWidget = widgetBucket.getChatWidget();
		boolean visible = chatWidget != null &&
			!ChatUtil.isChatHidden(chatWidget) && !GeometryUtil.isInvalidChatBounds(chatWidget.getBounds());
		if (chatVisible.get() != visible) {
			chatVisible.set(visible);
			eventBus.post(new LegacyChatVisibilityChangeEvent(chatWidget, chatVisible.get()));
		}
	}

	@Subscribe(priority = 1)
	public void onPostClientTick(PostClientTick e) {
		// Poll once per tick but do nothing unless bounds changed
		maybeReanchor(false);
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded e) {
		if (e.getGroupId() == InterfaceID.CHATBOX) {
			lastChatBounds = null;

			if (!config.featureToggle_Enabled()) {
				clientThread.invokeLater(() -> chatProxy.setHidden(false));
			}

			// force once loaded
			clientThread.invokeAtTickEnd(() -> maybeReanchor(true));
		}

		if (e.getGroupId() == InterfaceID.PM_CHAT) {
			maybeReanchor(true);
		}

		int groupId = e.getGroupId();
		clientThread.invokeAtTickEnd(() -> updateDialogState(groupId));
	}

	@Subscribe
	public void onWidgetClosed(WidgetClosed e) {
		if (e.getGroupId() == InterfaceID.CHATBOX) {
			lastChatBounds = null;
		}
		else if (e.getGroupId() == InterfaceID.PM_CHAT) {
			resetSplitPmAnchor();
		}

		int groupId = e.getGroupId();
		clientThread.invokeAtTickEnd(() -> updateDialogState(groupId));
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e) {
		lastChatBounds = null;

		if (e.getGameState() == GameState.LOGGED_IN && !loggedIn) {
			chatOverlay.setLoginTime(Instant.now());

			if (!config.featureExample_Enabled()) {
				Player localPlayer = client.getLocalPlayer();
				if (localPlayer != null) {
					startInstallIntro();
				}
			} else {
				spamFilterService.showImportNoticeOnce();
			}

			loggedIn = true;
		}

		if (e.getGameState() == GameState.LOGIN_SCREEN || e.getGameState() == GameState.HOPPING) {
			chatOverlay.setLoginTime(null);
			loggedIn = false;
		}
	}

	@Subscribe(priority = -3) // run after ChatMessageManager
	public void onChatMessage(ChatMessage e) {
		boolean isPrivate = ChatUtil.isPrivateMessage(e.getType());
		if (isPrivate) {
			clientThread.invoke(() -> maybeReanchor(true));
		}

		if (chatProxy.isHidden() || !chatProxy.isTabOpen(e)) {
			eventBus.post(new NotificationEvent(MESSAGE_RECEIVED,
				e.getType(), e.getMessage(), true, isPrivate, chatProxy));
		}
	}

	private void updateDialogState(int groupId) {
		boolean isDialog = ClientUtil.isDialogOpen(client) || ClientUtil.isSystemWidgetActive(client);
		if (dialogOpen.getAndSet(isDialog) != isDialog) {
			if (isDialog) {
				eventBus.post(new DialogOptionsOpenedEvent(groupId));
			} else {
				eventBus.post(new DialogOptionsClosedEvent(groupId));
			}
		}
	}

	private void maybeReanchor(boolean force) {
		// The anchor assumes the resizable layouts, where the PM box spans the canvas
		if (!config.general_AnchorPrivateChat() || !client.isResized()) {
			if (pmAnchor != null && !pmAnchor.isReset())
				resetSplitPmAnchor();
			return;
		}

		final Widget chat = widgetBucket.getChatboxViewportWidget();
		if (chat == null)
			return;

		Rectangle cur = chatProxy.getBounds();
		if (cur == null)
			return;

		if (chatProxy.isHidden())
			cur = new Rectangle(cur.x, cur.y, cur.width, 0); // hide height if chat is hidden

		int offsetX = config.general_AnchorPrivateChatOffsetX();
		int offsetY = config.general_AnchorPrivateChatOffsetY();

		if (!force && Objects.equals(cur, lastChatBounds)) {
			if (pmAnchor != null && !pmAnchor.isReset() && pmAnchor.getOffsetX() == offsetX && pmAnchor.getOffsetY() == offsetY) {
				return; // nothing changed
			}
		}

		if (!chatProxy.isHidden() && GeometryUtil.isInvalidChatBounds(cur)) {
			return; // invalid bounds, skip re-anchoring for now
		}

		lastChatBounds = new Rectangle(cur);

		clientThread.invokeLater(() -> anchorSplitPm(offsetX, offsetY));
	}

	private void anchorSplitPm(int offsetX, int offsetY)
	{
		Widget pm = widgetBucket.getPmWidget();
		if (pm == null || pm.isHidden())
			return;

		Widget pmParent = pm.getParent();
		if (pmParent == null || pmParent.isHidden())
			return;

		Widget chat = widgetBucket.getChatboxViewportWidget();
		if (chat == null)
			return;

		if (pmAnchor == null) {
			pmAnchor = new PrivateChatAnchor(client, pmParent);
		}
		pmAnchor.setOffsetX(offsetX);
		pmAnchor.setOffsetY(offsetY);

		pmAnchor.apply(pmParent, chat);
	}

	private void resetSplitPmAnchor() {
		Widget pm = widgetBucket.getPmWidget();
		if (pm == null) {
			return;
		}

		Widget pmParent = pm.getParent();
		if (pmParent == null) {
			return;
		}

		if (pmAnchor != null) {
			pmAnchor.reset(pmParent);
		}
	}

	private void startInstallIntro() {
		showInstallMessage();

		notificationService.showQuestionConfirmDialog(
			"Plugin Installed",
			"This plugin is designed to enhance your chat experience with additional features. " +
				"Would you like to see a brief introduction to the main features?",
			(choice) -> {
				if (choice == 0 && client.getGameState() == GameState.LOGGED_IN) {
					tutorialService.startUp();

					clientThread.invoke(() -> peekChatFeature.unFade());
				}
			}
		);
	}

	private void showInstallMessage() {
		clientThread.invokeLater(() -> {
			toggleChatFeature.scheduleDeferredHide();

			ChatMessageBuilder builder = new ChatMessageBuilder()
				.append("Plugin installed! This is the ")
				.append(Color.CYAN, "Peek Overlay ")
				.append("feature for a more subtle chat experience. ")
				.append("You can press ")
				.append(Color.ORANGE, "Enter")
				.append(" to show/hide the chat window (and send messages). ")
				.append(Color.GREEN, "Give it a try! ");

			boolean isSplitPmDisabled = client.getVarpValue(VarPlayerID.OPTION_PM) == 0;
			if (isSplitPmDisabled) {
				builder.append("We recommend turning on ")
					.append(Color.ORANGE, "Split friends private chat")
					.append(" OSRS setting for some private chat features with Modern Design disabled. ")
					.build();
			}

			notificationService.pushChatMessage(builder
				.append("To learn more about the features and create custom configurations, check the plugin settings."),
				ChatMessageType.WELCOME);

			configManager.setConfiguration(ModernChatConfig.GROUP, ModernChatConfigBase.Keys.featureExample_Enabled, true);
			spamFilterService.markImportNoticeShown();
		});
	}

}

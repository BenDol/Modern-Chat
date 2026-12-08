package com.modernchat.util;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.ScriptID;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.util.Text;

import java.awt.Point;
import java.awt.event.MouseEvent;

@Slf4j
public class ClientUtil
{
    // Unfortunately this hack is required for KeyRemappingPlugin compatibility
    public static final String PRESS_ENTER_TO_CHAT = "Press Enter to Chat...";
    // VarClientID.MESLAYERMODE value of the "Enter message to send to" prompt
    public static final int MESLAYER_MODE_PRIVATE_MESSAGE = 6;

    /**
     * Resolves a mouse event's position in real canvas space. With Stretched Mode
     * enabled, the raw AWT event can arrive in stretched (window) coordinates when
     * the stretched plugin's translating listener hasn't run ahead of ours (observed
     * when the client boots with Stretched Mode already enabled), so prefer the
     * client's own tracked canvas position - the same source the menu system uses -
     * and fall back to the event point when it's unavailable.
     * <p>
     * The tracked position only moves when the game sees the event, so it stays at the
     * press for a drag a listener consumes. Follow such drags with {@link CanvasDrag}.
     */
    public static Point getMouseCanvasPoint(Client client, MouseEvent e) {
        return getMouseCanvasPoint(client.isStretchedEnabled(), client.getMouseCanvasPosition(), e);
    }

    static Point getMouseCanvasPoint(boolean stretched, net.runelite.api.Point canvasPos, MouseEvent e) {
        if (!stretched)
            return e.getPoint();

        // (-1,-1) is the client's off-canvas sentinel (e.g. mid-drag past the canvas
        // edge); hit-testing against it would snap drags, so treat it as unavailable
        if (canvasPos == null || (canvasPos.getX() == -1 && canvasPos.getY() == -1))
            return e.getPoint();

        return new Point(canvasPos.getX(), canvasPos.getY());
    }

    /**
     * MUST be on client thread.
     */
    public static boolean isSystemTextEntryActive(Client client) {
        // The private message prompt Modern Chat holds open to send PMs is not a system prompt
        if (isOwnPrivatePrompt(client))
            return false;

        // MESLAYERMODE is a VarClient int id, so it must be read as a varc int.
        // Varc access can still fail very early in the client lifecycle
        // (pre-login); treat any failure as "no system text entry active" -
        // the widget fallbacks below are naturally safe since getWidget
        // returns null when interfaces aren't loaded.
        try {
            int type = client.getVarcIntValue(VarClientID.MESLAYERMODE);
            if (type != 0 && type != 1) {
                return true;
            }
        } catch (Throwable ignored) {
            // varc cache not ready yet
        }

        // Fallback: the system prompts
        Widget full = client.getWidget(InterfaceID.Chatbox.MES_TEXT2);
        if (full != null && !full.isHidden()) {
            return true;
        }

        // Fallback: typed text buffer for system inputs
        try {
            String s = client.getVarcStrValue(VarClientID.MESLAYERINPUT);
            return s != null && !s.isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isSystemWidgetActive(Client client) {
        if (isSystemTextEntryActive(client)) {
            return true;
        }

        Widget dialogLeft = client.getWidget(InterfaceID.ChatLeft.UNIVERSE);
        if (dialogLeft != null && !dialogLeft.isHidden()) {
            return true;
        }

        Widget dialogRight = client.getWidget(InterfaceID.ChatRight.UNIVERSE);
        if (dialogRight != null && !dialogRight.isHidden()) {
            return true;
        }

        Widget dialogOptions = client.getWidget(InterfaceID.Chatmenu.UNIVERSE);
        if (dialogOptions != null && !dialogOptions.isHidden()) {
            return true;
        }

        Widget dialogOptions2 = client.getWidget(InterfaceID.Objectbox.UNIVERSE);
        if (dialogOptions2 != null && !dialogOptions2.isHidden()) {
            return true;
        }

        Widget dialogBoth = client.getWidget(InterfaceID.ChatBoth.UNIVERSE);
        if (dialogBoth != null && !dialogBoth.isHidden()) {
            return true;
        }

        Widget dialogDoubleSprite = client.getWidget(InterfaceID.ObjectboxDouble.UNIVERSE);
        if (dialogDoubleSprite != null && !dialogDoubleSprite.isHidden()) {
            return true;
        }

        Widget messageBox = client.getWidget(InterfaceID.Messagebox.UNIVERSE);
        if (messageBox != null && !messageBox.isHidden()) {
            return true;
        }

        return false;
    }

    /**
     * Whether a game input other than the chat owns the keyboard: the world map search, the
     * report interface, or any focused input field. Enter and Escape belong to it then.
     * MUST be on client thread.
     */
    public static boolean isGameInputFocused(Client client) {
        // While the world map search is focused, ~keypress_permit blocks the chatbox keys
        if (client.getVarcIntValue(VarClientID.WORLDMAP_SEARCHING) == 1
            && client.getWidget(InterfaceID.Worldmap.MAPLIST_DISPLAY) != null)
            return true;

        // The report interface hides 162:54 to block the chatbox keys. Dialogs hide it too, so
        // the interface itself is checked, not 162:54
        if (client.getWidget(InterfaceID.Reportabuse.UNIVERSE) != null)
            return true;

        return client.getFocusedInputFieldWidget() != null;
    }

    public static boolean isPmComposeOpen(Client client) {
        try {
            String t = client.getVarcStrValue(VarClientID.FRIENDTOMESSAGE);
            if (t != null && !t.isEmpty()) return true;
        } catch (Throwable ignored) {
            return true; // varc not available on this build, assume it is to avoid getting stuck
        }

        return false;
    }

    public static String getSystemInputText(Client client) {
        try {
            return client.getVarcStrValue(VarClientID.MESLAYERINPUT);
        } catch (Throwable ignored) {
        }

        return null;
    }

    public static Widget getChatWidget(Client client) {
        return client.getWidget(InterfaceID.Chatbox.UNIVERSE);
    }

    public static Widget getChatInputWidget(Client client) {
        return client.getWidget(InterfaceID.Chatbox.INPUT);
    }

    public static boolean isChatHidden(Client client) {
        Widget root = getChatWidget(client);
        if (root != null) {
            return ChatUtil.isChatHidden(root);
        }
        return false;
    }

    /**
     * Conceals (hidden = true) or reveals the game chatbox while Modern Chat is drawing
     * the chat. See {@link ChatUtil#setChatConcealed}.
     * MUST be on client thread.
     */
    public static boolean setChatHidden(Client client, boolean hidden) {
        Widget chatWidget = getChatWidget(client);
        if (chatWidget == null) {
            // No chatbox loaded (login screen, hopping): nothing is concealed any more, and
            // a stale flag would keep GameChatBridge gating the vanilla chat keys
            if (!hidden)
                ChatUtil.LEGACY_CHAT_CONCEALED.set(false);
            return false;
        }

        // Only a reveal needs a rebuild. The concealed chatbox stays live and rebuilds
        // itself, so refreshing on every conceal would loop through BUILD_CHATBOX.
        if (ChatUtil.setChatConcealed(chatWidget, hidden) && !hidden)
            client.refreshChat();
        return true;
    }

    /**
     * Keeps a chatbox component reachable for keys while the chatbox is concealed, or
     * none with -1. See {@link ChatUtil#setConcealedKeyInput}.
     * MUST be on client thread.
     */
    public static void setConcealedKeyInput(Client client, int componentId) {
        ChatUtil.setConcealedKeyInput(getChatWidget(client), componentId);
    }

    /**
     * Whether the game's private message prompt is open for the target Modern Chat is
     * holding it open for (see GameChatBridge).
     * MUST be on client thread.
     */
    public static boolean isOwnPrivatePrompt(Client client) {
        String target = ChatUtil.OWN_PRIVATE_PROMPT_TARGET.get();
        return target != null && (isPrivatePromptOpenFor(client, target) || isCycledPrivatePrompt(client));
    }

    /**
     * Whether a Tab press may just have reopened the private message prompt Modern Chat holds
     * for another player (Chat History's "PM target cycling"). That prompt counts as Modern
     * Chat's own until GameChatBridge closes it, so it never brings the game chatbox into view.
     * MUST be on client thread.
     */
    public static boolean isCycledPrivatePrompt(Client client) {
        return ChatUtil.OWN_PRIVATE_PROMPT_TARGET.get() != null
            && System.currentTimeMillis() < ChatUtil.PROMPT_CYCLE_EXPECTED_UNTIL.get()
            && client.getVarcIntValue(VarClientID.MESLAYERMODE) == MESLAYER_MODE_PRIVATE_MESSAGE;
    }

    /**
     * Whether the game's "Enter message to send to" prompt is open for the given player.
     * MUST be on client thread.
     */
    public static boolean isPrivatePromptOpenFor(Client client, String target) {
        if (client.getVarcIntValue(VarClientID.MESLAYERMODE) != MESLAYER_MODE_PRIVATE_MESSAGE)
            return false;
        String current = client.getVarcStrValue(VarClientID.FRIENDTOMESSAGE);
        return current != null && isSamePlayer(current, target);
    }

    /**
     * Whether two display names are the same player, the way the game compares them.
     */
    public static boolean isSamePlayer(String a, String b) {
        return ChatUtil.toJagexName(a).equalsIgnoreCase(ChatUtil.toJagexName(b));
    }

    public static void clearChatInput(Client client, ClientThread clientThread, Runnable callback) {
        clientThread.invokeLater(() -> {
            callback.run();
            client.setVarcStrValue(VarClientID.CHATINPUT, "");
            client.runScript(ScriptID.CHAT_TEXT_INPUT_REBUILD, "");
        });
    }

    public static void cancelPrivateMessage(Client client, ClientThread clientThread, Runnable callback) {
        clientThread.invokeLater(() -> {
            try {
                client.setVarcStrValue(VarClientID.FRIENDTOMESSAGE, "");
            } catch (Throwable ex) {
                // Varc access can fail before the client is ready; safe to ignore
            }

            try {
                client.runScript(ScriptID.MESSAGE_LAYER_CLOSE, 1, 1, 1);
            } catch (Throwable ex) {
                log.debug("Failed to close message layer script", ex);
            }

            client.runScript(ScriptID.CHAT_TEXT_INPUT_REBUILD, "");
            callback.run();
        });
    }

    public static void startPrivateMessage(
        Client client,
        ClientThread clientThread,
        String currentTarget,
        String body,
        Runnable callback
    ) {
        // Schedule after current client scripts have finished
        clientThread.invokeLater(() -> {
            try {
                // Open "To <target>:" compose line
                client.runScript(ScriptID.OPEN_PRIVATE_MESSAGE_INTERFACE, currentTarget);

                // Optional: prefill message body if you start using it
                if (body != null && !body.isEmpty()) {
                    client.runScript(ScriptID.CHAT_TEXT_INPUT_REBUILD, body);
                }

                callback.run();
            } catch (Throwable ex) {
                log.warn("Failed to open PM to {} via chat command", currentTarget, ex);
            }
        });
    }

    public static boolean isOnline(Client client) {
        Player player = client.getLocalPlayer();
        return player != null &&
            player.getWorldLocation() != null &&
            player.getWorldLocation().getRegionID() != 0;
    }

    // VarbitID.IRONMAN values for the group ironman account types (see the is_group_iron cs2 proc)
    private static final int IRONMAN_GROUP = 4;
    private static final int IRONMAN_GROUP_HARDCORE = 5;
    private static final int IRONMAN_GROUP_UNRANKED = 6;

    /**
     * MUST be on client thread.
     */
    public static boolean isGroupIronman(Client client) {
        int type = client.getVarbitValue(VarbitID.IRONMAN);
        return type == IRONMAN_GROUP || type == IRONMAN_GROUP_HARDCORE || type == IRONMAN_GROUP_UNRANKED;
    }

    public static void setChatInputText(Client client, String value) {
        final String v = value == null ? "" : value;
        try {
            client.setVarcStrValue(VarClientID.CHATINPUT, v);
            client.runScript(ScriptID.CHAT_TEXT_INPUT_REBUILD, "");
        } catch (Throwable ex) {
            log.debug("setChatInputText failed", ex);
        }
    }

    public static boolean isChatInputEditable(Client client) {
        try {
            // MESLAYERMODE is a VarClient int id, so it must be read as a varc int
            if (client.getVarcIntValue(VarClientID.MESLAYERMODE) != 0)
                return false;
        } catch (Throwable ignored) {
            // varc cache not ready yet - fall through to widget check
        }

        Widget w = ClientUtil.getChatInputWidget(client);
        return w != null && !w.isHidden();
    }

    public static String getChatInputText(Client client) {
        try {
            String s = client.getVarcStrValue(VarClientID.CHATINPUT);
            return s != null ? Text.removeTags(s) : "";
        } catch (Throwable t) {
            return "";
        }
    }

    // Grand Exchange center coordinates and radius
    private static final int GE_CENTER_X = 3165;
    private static final int GE_CENTER_Y = 3472;
    private static final int GE_RADIUS = 35;

    public static boolean isAtGrandExchange(Client client) {
        Player localPlayer = client.getLocalPlayer();
        if (localPlayer == null) {
            return false;
        }

        WorldPoint loc = localPlayer.getWorldLocation();
        if (loc == null) {
            return false;
        }

        int dx = loc.getX() - GE_CENTER_X;
        int dy = loc.getY() - GE_CENTER_Y;
        return (dx * dx + dy * dy) <= (GE_RADIUS * GE_RADIUS);
    }

    public static boolean isChatLocked(Client client) {
        String input = getChatboxWidgetInput(client);
        return input != null && input.endsWith(PRESS_ENTER_TO_CHAT);
    }

    public static String getChatboxWidgetInput(Client client) {
        Widget chatboxInput = client.getWidget(InterfaceID.Chatbox.INPUT);
        if (chatboxInput != null) {
            return chatboxInput.getText();
        }
        return null;
    }

    public static void setChatboxWidgetInput(Client client, String input) {
        Widget chatboxInput = client.getWidget(InterfaceID.Chatbox.INPUT);
        if (chatboxInput != null) {
            setChatboxWidgetInput(chatboxInput, input);
        }
    }

    public static void setChatboxWidgetInput(Widget widget, String input) {
        String text = widget.getText();
        int idx = text.indexOf(':');
        if (idx != -1) {
            String newText = text.substring(0, idx) + ": " + input;
            widget.setText(newText);
        }
    }

    public static boolean isDialogOpen(Client client) {
        // The private message prompt Modern Chat holds open hides the chat display too
        if (isOwnPrivatePrompt(client))
            return false;
        return isHidden(client, InterfaceID.Chatbox.MES_LAYER_HIDE)
            || isHidden(client, InterfaceID.Chatbox.CHATDISPLAY);
    }

    public static boolean isOptionsDialogOpen(Client client) {
        return client.getWidget(InterfaceID.Chatmenu.OPTIONS) != null;
    }

    public static boolean isHidden(Client client, int component) {
        Widget w = client.getWidget(component);
        return w == null || w.isSelfHidden();
    }
}

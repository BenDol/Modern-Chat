package com.modernchat.common;

import com.modernchat.util.ClientUtil;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.WidgetNode;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetModalMode;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@Singleton
public class WidgetBucket {

    @Inject private Client client;
    @Inject private EventBus eventBus;

    private Widget chatViewportWidget = null;
    private Widget chatParentWidget = null;
    private Widget chatWidget = null;
    private Widget chatBoxArea = null;
    private Widget messageLayerWidget = null;
    private Widget pmWidget = null;
    private Widget dialogLeft = null;
    private Widget dialogRight = null;
    private Widget dialogOptions = null;
    private boolean viewportResized = false;

    // Bounds of open modal sub-interfaces (bank, GE, settings, etc.) that draw above
    // overlays on the UNDER_WIDGETS layer. Written on the client thread, read from the
    // AWT mouse thread.
    private volatile List<Rectangle> interfaceOcclusionRects = Collections.emptyList();
    private int lastOcclusionCycle = -1;

    public void startUp() {
        clearCache(); // events missed while stopped may have invalidated these
        eventBus.register(this);
    }

    public void shutDown() {
        eventBus.unregister(this);
        clearCache();
    }

    private void clearCache() {
        chatBoxArea = null;
        chatWidget = null;
        chatParentWidget = null;
        chatViewportWidget = null;
        messageLayerWidget = null;
        pmWidget = null;
        dialogLeft = null;
        dialogRight = null;
        dialogOptions = null;
    }

    // Runs before other subscribers so nothing reads a widget from the previous
    // interface instance once the group has been reloaded (e.g. after a world hop).
    @Subscribe(priority = 1)
    public void onWidgetLoaded(WidgetLoaded e) {
        invalidateGroup(e.getGroupId());
    }

    // Runs after other subscribers so close handlers can still reach the old widget.
    @Subscribe(priority = -1)
    public void onWidgetClosed(WidgetClosed e) {
        invalidateGroup(e.getGroupId());
    }

    /**
     * Drops every cached widget that lives in the given interface group.
     * Widget events carry plain interface ids (e.g. {@link InterfaceID#CHATBOX}),
     * never packed component ids, so compare against the group each component belongs to.
     */
    private void invalidateGroup(int groupId) {
        if (groupId == InterfaceID.CHATBOX) {
            chatWidget = null;
            chatParentWidget = null;
            chatBoxArea = null;
            messageLayerWidget = null;
        }
        else if (groupId == InterfaceID.PM_CHAT) {
            pmWidget = null;
        }
        else if (groupId == WidgetUtil.componentToInterface(InterfaceID.ToplevelPreEoc.CHAT_CONTAINER)
              || groupId == WidgetUtil.componentToInterface(InterfaceID.ToplevelOsrsStretch.CHAT_CONTAINER)
              || groupId == WidgetUtil.componentToInterface(InterfaceID.Toplevel.CHAT_CONTAINER)) {
            chatViewportWidget = null;
        }
        else if (groupId == InterfaceID.CHAT_LEFT) {
            dialogLeft = null;
        }
        else if (groupId == InterfaceID.CHAT_RIGHT) {
            dialogRight = null;
        }
        else if (groupId == InterfaceID.CHATMENU) {
            dialogOptions = null;
        }
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged e) {
        if (e.getGameState() == GameState.LOGIN_SCREEN
         || e.getGameState() == GameState.LOGGING_IN
         || e.getGameState() == GameState.HOPPING) {
            clearCache();
        }
    }
    public Widget getDialogLeft() {
        if (dialogLeft == null)
            dialogLeft = client.getWidget(InterfaceID.ChatLeft.UNIVERSE);
        return dialogLeft;
    }

    public void clearDialogLeft() {
        dialogLeft = null;
    }
    public Widget getDialogRight() {
        if (dialogRight == null)
            dialogRight = client.getWidget(InterfaceID.ChatRight.UNIVERSE);
        return dialogRight;
    }

    public void clearDialogRight() {
        dialogRight = null;
    }
    public Widget getDialogOptions() {
        if (dialogOptions == null)
            dialogOptions = client.getWidget(InterfaceID.Chatmenu.UNIVERSE);
        return dialogOptions;
    }

    public void clearDialogOptions() {
        dialogOptions = null;
    }
    public Widget getPmWidget() {
        if (pmWidget == null)
            pmWidget = client.getWidget(InterfaceID.PmChat.CONTAINER);
        return pmWidget;
    }

    public void clearPmWidget() {
        pmWidget = null;
    }
    public Widget getChatParentWidget() {
        if (chatParentWidget == null)
            chatParentWidget = client.getWidget(InterfaceID.Chatbox.UNIVERSE);
        return chatParentWidget;
    }

    public void clearChatParentWidget() {
        chatParentWidget = null;
    }
    public Widget getChatboxViewportWidget() {
        // A fixed/resizable switch swaps the root interface without relying on our events
        boolean resized = client.isResized();
        if (resized != viewportResized) {
            viewportResized = resized;
            chatViewportWidget = null;
        }

        if (chatViewportWidget == null) {
            chatViewportWidget = client.getWidget(InterfaceID.ToplevelPreEoc.CHAT_CONTAINER);
            if (chatViewportWidget == null) {
                chatViewportWidget = client.getWidget(InterfaceID.ToplevelOsrsStretch.CHAT_CONTAINER);
            }
            if (chatViewportWidget == null) {
                chatViewportWidget = client.getWidget(InterfaceID.Toplevel.CHAT_CONTAINER); // fixed mode
            }
        }
        return chatViewportWidget;
    }

    public void clearChatboxViewportWidget() {
        chatViewportWidget = null;
    }
    public Widget getChatWidget() {
        if (chatWidget == null)
            chatWidget = ClientUtil.getChatWidget(client);
        return chatWidget;
    }

    public void clearChatWidget() {
        chatWidget = null;
    }
    public Widget getChatBoxArea() {
        if (chatBoxArea == null)
            chatBoxArea = client.getWidget(InterfaceID.Chatbox.CHATAREA);
        return chatBoxArea;
    }

    public void clearChatBoxArea() {
        chatBoxArea = null;
    }
    public Widget getMessageLayerWidget() {
        if (messageLayerWidget == null)
            messageLayerWidget = client.getWidget(InterfaceID.Chatbox.MES_TEXT2);
        return messageLayerWidget;
    }

    public void clearMessageLayerWidget() {
        messageLayerWidget = null;
    }

    public Widget getSplitPmParentIfVisible() {
        Widget pm = getPmWidget();
        if (pm == null || pm.isHidden())
            return null;

        Widget pmParent = pm.getParent();
        if (pmParent == null || pmParent.isHidden())
            return null;
        return pmParent;
    }

    public boolean isPmWidget(Widget widget) {
        return widget != null && widget == getPmWidget();
    }

    /**
     * Refreshes the cached bounds of the modal sub-interfaces currently open in the
     * component table. Must be called from the client thread (typically during overlay
     * render); the result is cached per game cycle so repeated calls in a frame are free.
     */
    public void refreshInterfaceOcclusion() {
        int cycle = client.getGameCycle();
        if (cycle == lastOcclusionCycle)
            return;
        lastOcclusionCycle = cycle;

        List<Rectangle> rects = null;
        for (WidgetNode node : client.getComponentTable()) {
            // Non-modal sub-interfaces (side panels, the chatbox itself, etc.) either
            // never overlap the chat area or are managed by this plugin; only modal
            // interfaces such as the bank act as occluders.
            if (node.getModalMode() == WidgetModalMode.NON_MODAL)
                continue;

            int groupId = node.getId();
            if (groupId == InterfaceID.CHATBOX || groupId == InterfaceID.PM_CHAT)
                continue;

            Widget parent = client.getWidget((int) node.getHash());
            if (parent == null || parent.isHidden())
                continue;

            Rectangle bounds = parent.getBounds();
            if (bounds == null || bounds.isEmpty())
                continue;

            if (rects == null)
                rects = new ArrayList<>(4);
            rects.add(bounds);
        }
        interfaceOcclusionRects = rects == null ? Collections.emptyList() : rects;
    }

    /**
     * Whether an open modal interface (bank, GE, etc.) covers the given canvas point.
     * Safe to call from any thread; reads the snapshot built by refreshInterfaceOcclusion.
     */
    public boolean isPointCoveredByInterface(Point p) {
        if (p == null)
            return false;
        for (Rectangle r : interfaceOcclusionRects) {
            if (r.contains(p))
                return true;
        }
        return false;
    }
}

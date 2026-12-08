package com.modernchat.draw;

import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import javax.annotation.Nullable;
import java.awt.Rectangle;
import java.util.Objects;

@Data
public final class Tab {
    final String key;
    final String title;
    final boolean closeable;
    final Rectangle bounds = new Rectangle();
    Rectangle closeBounds = new Rectangle();
    int unread = 0;
    boolean hidden;
    boolean readOnly;
    boolean muted = false;
    int iconId = -1;

    // Where the tab bar last drew this tab, from the left of its first slot (so scrolling and
    // moving the chat are never animated), NaN until first drawn; its place in the bar then
    // (-1 while held by a drag); and whether it is still sliding. Render thread only
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    float slideX = Float.NaN;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    int slideOrder = -1;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    boolean sliding;

    public Tab(String key, String title, boolean closeable) {
        this(key, title, closeable, false);
    }

    public Tab(String key, String title, boolean closeable, boolean hidden) {
        this.key = key;
        this.title = title;
        this.closeable = closeable;
        this.hidden = hidden;
    }

    public void incrementUnread() {
        if (muted) {
            return; // Don't increment unread on muted tabs
        }
        if (unread < Integer.MAX_VALUE) {
            unread++;
        }
    }

    /**
     * Where to draw this tab this frame, from the left of the first slot. A tab whose place in
     * the bar changed (a drag, a move, a tab closed before it) slides from where it was drawn,
     * covering {@code follow} of the remaining distance per frame; anything else, such as a
     * font change resizing the tabs, shows at once. Render thread only.
     *
     * @param slot   left of the tab's slot, from the left of the first slot
     * @param order  the tab's place in the bar, counting the room left open for a dragged tab
     * @param follow share of the remaining distance to cover this frame, 1 to place at once
     */
    public float slideTo(int slot, int order, float follow) {
        if (Float.isNaN(slideX)) {
            slideX = slot;
        } else if (sliding || order != slideOrder) {
            slideX += (slot - slideX) * follow;
            sliding = Math.abs(slot - slideX) >= 0.5f;
            if (!sliding)
                slideX = slot;
        } else {
            slideX = slot;
        }
        slideOrder = order;
        return slideX;
    }

    /** Draws this tab at x while it is dragged; when it is let go it slides from there into its slot. */
    public void holdAt(float x) {
        slideX = x;
        slideOrder = -1;
        sliding = true;
    }

    public boolean isPrivate() {
        return key != null && key.startsWith("private_");
    }

    public @Nullable String getTargetName() {
        return isPrivate() ? getTitle() : null;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Tab tab = (Tab) o;
        return Objects.equals(key, tab.key);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(key);
    }
}
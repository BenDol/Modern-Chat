package com.modernchat.draw;

import com.modernchat.common.TabCloseButtonPosition;
import com.modernchat.common.TabNotificationPosition;

import lombok.Builder;
import lombok.Value;

import javax.annotation.Nullable;
import java.awt.Rectangle;

/**
 * Where the parts of a chat tab sit, measured from the tab's top left corner.
 */
@Value
public class TabLayout {
    /** How far a corner badge reaches past the tab's top and right edges. */
    public static final int CORNER_OVERHANG = 5;

    /** Space between the tab's edge and its name. */
    private static final int PAD = 10;
    /** Space between the tab's edge and a badge or close button. */
    private static final int BUTTON_PAD = 7;
    private static final int GAP = 6;

    int width;
    int iconX;
    int labelX;
    /** Null when there is nothing unread to show. */
    @Nullable Rectangle badge;
    /** Null when the tab can't be closed. */
    @Nullable Rectangle close;
    /** The close button takes the badge's place, so only one of them is drawn at a time. */
    boolean shared;

    /**
     * @param badgeWidth   0 for no badge
     * @param closeSize    0 for no close button
     * @param closeOnHover whether the close button may share the badge's place
     */
    @Builder
    private static TabLayout create(int height, int iconWidth, int labelWidth,
                                    int badgeWidth, int badgeHeight, TabNotificationPosition badgePosition,
                                    int closeSize, TabCloseButtonPosition closePosition, boolean closeOnHover) {
        final boolean cornerBadge = badgeWidth > 0 && badgePosition == TabNotificationPosition.CORNER;
        final boolean leftBadge = badgeWidth > 0 && badgePosition == TabNotificationPosition.LEFT;
        final boolean rightBadge = badgeWidth > 0 && badgePosition == TabNotificationPosition.RIGHT;
        final boolean leftClose = closeSize > 0 && closePosition == TabCloseButtonPosition.LEFT;
        final boolean rightClose = closeSize > 0 && closePosition == TabCloseButtonPosition.RIGHT;
        final boolean shared = closeOnHover && (leftBadge && leftClose || rightBadge && rightClose);
        final int closeWidth = shared ? Math.max(closeSize, badgeWidth) : closeSize;

        int badgeX = 0;
        int closeX = 0;

        // Close button, badge, icon and name from the left; name, badge and close button to the right
        int x = leftClose || leftBadge ? BUTTON_PAD : PAD;
        if (leftClose) {
            closeX = x;
            x += closeWidth + GAP;
        }
        if (leftBadge && !shared) {
            badgeX = x;
            x += badgeWidth + GAP;
        }

        final int iconX = x;
        final int labelX = iconX + iconWidth;
        x = labelX + labelWidth;

        if (rightBadge && !shared) {
            badgeX = x + GAP;
            x = badgeX + badgeWidth;
        }
        if (rightClose) {
            closeX = x + GAP;
            x = closeX + closeWidth;
        }

        int rightPad = rightClose || rightBadge ? BUTTON_PAD : PAD;
        if (cornerBadge && rightClose)
            rightPad = Math.max(rightPad, badgeWidth - CORNER_OVERHANG + 1); // keep the close button clear of it
        final int width = x + rightPad;

        if (shared) {
            badgeX = closeX + (closeWidth - badgeWidth) / 2;
            closeX += (closeWidth - closeSize) / 2;
        }

        Rectangle badge = null;
        if (cornerBadge)
            badge = new Rectangle(width - badgeWidth + CORNER_OVERHANG, -CORNER_OVERHANG, badgeWidth, badgeHeight);
        else if (badgeWidth > 0)
            badge = new Rectangle(badgeX, centered(badgeHeight, height), badgeWidth, badgeHeight);

        Rectangle close = null;
        if (closeSize > 0)
            close = new Rectangle(closeX, centered(closeSize, height), closeSize, closeSize);

        return new TabLayout(width, iconX, labelX, badge, close, shared);
    }

    /** The outline is drawn on the pixel past the tab's height, so that row counts as part of the tab. */
    private static int centered(int size, int height) {
        return (height + 1 - size) / 2;
    }
}

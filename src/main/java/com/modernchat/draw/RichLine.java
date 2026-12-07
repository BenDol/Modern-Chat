package com.modernchat.draw;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import net.runelite.api.ChatMessageType;
import net.runelite.api.MessageNode;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

@Data
public final class RichLine
{
    private final List<TextSegment> segs = new ArrayList<>();
    private ChatMessageType type = ChatMessageType.GAMEMESSAGE;
    /** The chat color the line was made with, which its segments share */
    private Color baseColor;
    private long timestamp;
    private String sender;
    private String receiver;
    private String targetName;
    /** Key for duplicate detection: name + original message */
    private String duplicateKey;
    /** True if this message has a collapse count suffix like " (2)" */
    private boolean collapsed;
    /** True for a row after the first of a message the game split at <br> or <n>; it sits
     *  flush under the row above, with no message spacing between them */
    private boolean continuesMessage;
    /** When non-zero, replaces timestamp as the per-line fade clock base so suppressed
     *  lines inherit the current overlay fade instead of reviving it */
    private long fadeStartOverrideMs;

    /** The MessageNode this line was captured from, or null when no node is available.
     *  A live client object: kept out of equality and toString, messageNodeId identifies it */
    @ToString.Exclude @EqualsAndHashCode.Exclude
    private MessageNode messageNode;
    /** Id of that node at capture time, or -1; detects the client reusing the node object */
    private int messageNodeId = -1;
    /** True while the node is still re-checked for edits by other plugins */
    private boolean tracked;
    /** The node's effective text when this line was last (re)built, for change detection */
    private String nodeValueSnapshot;
    /** Composed sender part (icons + name + ": ") reused when rebuilding the line text */
    private String senderPrefix;
    /** True when the snapshot matches a live-updating pattern (e.g. system update timer) */
    private boolean liveUpdating;
    /** When the line disappears (epoch millis), or 0 to keep it */
    private long expiresAt;

    // Cached values for performance
    private List<VisualLine> lineCache = null;

    public boolean isExpired(long now) {
        return expiresAt > 0 && now >= expiresAt;
    }

    public void resetCache() {
        if (lineCache != null) {
            lineCache.clear();
        }
        lineCache = null;

        for (TextSegment seg : segs) {
            seg.resetCache();
        }
    }
}
package com.modernchat.common;

import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.Value;
import net.runelite.api.ChatMessageType;
import net.runelite.api.MessageNode;

import javax.annotation.Nullable;

@Value
@ToString
public class MessageLine
{
    String text;
    ChatMessageType type;
    long timestamp;
    String senderName;
    String receiverName;
    String prefix;
    /** Key for duplicate detection: name + original message (before filter modification) */
    @Nullable String duplicateKey;
    /** True if this message has a collapse count suffix like " (2)" */
    boolean collapsed;
    /** Icon ID from the sender's name tag (e.g. ironman icon), or -1 if none */
    int senderIconId;
    /** The MessageNode this line was captured from, or null when no node is available.
     *  A live client object: kept out of equality and toString, messageNodeId identifies it */
    @ToString.Exclude @EqualsAndHashCode.Exclude
    @Nullable MessageNode messageNode;
    /** Id of the MessageNode this line was captured from, or -1 when no node is available */
    int messageNodeId;
    /** The node's effective text (RuneLite format message if set, else value) at capture time */
    @Nullable String nodeValueSnapshot;
    /** Composed sender part (icons + name + ": ") reused when rebuilding the line text */
    @Nullable String senderPrefix;
    /** True when the node text matches a live-updating pattern (system update timer) */
    boolean liveUpdating;
}

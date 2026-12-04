package com.modernchat.util;

import lombok.Value;
import net.runelite.api.ChatMessageType;

import javax.annotation.Nullable;

/**
 * A chat message split into the parts the game's chatbox shows and hides, following its chat
 * builder script ({@code [proc,rebuildchatbox]}, which RuneLite runs as {@code ChatBuilder}).
 * Several message types pack hidden data in front of a {@code '|'}: the script splits them at
 * the FIRST bar only, so any later bar is plain text.
 * <ul>
 *   <li>Game messages and clan broadcasts: {@code data|text} when there is a bar, such as
 *       {@code CA_ID:270|Name has completed a combat task}, where the data makes the line
 *       open the task. PvP Arena broadcasts ({@code p|text}) read the same way.</li>
 *   <li>Group ironman broadcasts arrive as {@code |data|text}: the game drops the leading bar,
 *       then splits the rest. RuneLite drops that bar itself for messages from the server and
 *       reports them as {@link ChatMessageType#CLAN_GIM_MESSAGE}, but a message a plugin adds
 *       with {@code Client.addChatMessage} reaches us as it was added, bar included.</li>
 *   <li>NPC dialogue and overhead text: {@code speaker|text}.</li>
 *   <li>Level-up messages and group ironman invitations: {@code data|text}, always split.</li>
 *   <li>Broadcasts: {@code text|linkcode}, the code naming a web page the line links to.</li>
 * </ul>
 * Every other type is shown as it arrives.
 */
@Value
public class ChatLineParts {

    private static final char SEPARATOR = '|';

    /** The speaker of NPC dialogue or overhead text, or null for other types. */
    @Nullable String speaker;
    /** The text the chatbox shows. */
    String text;
    /** The hidden part (a task id, link code or skill id), or "" when there is none. */
    String data;

    public static ChatLineParts of(ChatMessageType type, @Nullable String message) {
        String msg = message == null ? "" : message;
        if (type == ChatMessageType.CLAN_MESSAGE && msg.indexOf(SEPARATOR) == 0) {
            // A group ironman broadcast RuneLite did not already strip
            return of(ChatMessageType.CLAN_GIM_MESSAGE, msg.substring(1));
        }
        int bar = msg.indexOf(SEPARATOR);
        // The script's split: no bar leaves the whole message in front and nothing after it
        String head = bar < 0 ? msg : msg.substring(0, bar);
        String tail = bar < 0 ? "" : msg.substring(bar + 1);

        switch (type) {
            case GAMEMESSAGE:
            case CLAN_MESSAGE:
            case CLAN_GIM_MESSAGE:
                return bar < 0 ? new ChatLineParts(null, msg, "") : new ChatLineParts(null, tail, head);
            case DIALOG:
            case NPC_SAY:
                return new ChatLineParts(head, tail, "");
            case LEVELUPMESSAGE:
            case CLAN_GIM_FORM_GROUP:
            case CLAN_GIM_GROUP_WITH:
                return new ChatLineParts(null, tail, head);
            case BROADCAST:
                return new ChatLineParts(null, head, tail);
            default:
                return new ChatLineParts(null, msg, "");
        }
    }
}

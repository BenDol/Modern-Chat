package com.modernchat.event;

import lombok.Value;

@Value
public class ChatMessageSentEvent
{
    String text;
    int mode;
    int clanType;
}

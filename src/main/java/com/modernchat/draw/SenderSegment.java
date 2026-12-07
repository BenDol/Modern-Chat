package com.modernchat.draw;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.awt.Color;

/**
 * The sender's name in a chat line, kept apart from the message text so the name color
 * setting can recolor it at render time.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SenderSegment extends TextSegment
{
    public SenderSegment(String t, Color c) {
        super(t, c);
    }

    public SenderSegment(String t, Color c, TextDecoration decoration) {
        super(t, c, decoration);
    }

    /** Part of the name, still a name: wrapping and run merging keep it recolorable. */
    @Override
    protected SenderSegment create(String t, Color c, TextDecoration d) {
        return new SenderSegment(t, c, d);
    }
}

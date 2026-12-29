package com.wintercogs.beyonddimensions.common.machine.setting;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;

public enum FilterMode
{
    IGNORE, // Ignore
    WHITE, // Allowlist mode
    BLACK; // Denylist mode

    /**
     * Whether this resource passes the filter. Fuzzy matching checks type only; otherwise components must also match the flag.
     *
     * @param marks flags in the filter slots
     */
    public boolean passes(Iterable<KeyAmount> marks, IStackKey<?> key, boolean fuzzy)
    {
        return switch (this)
        {
            case IGNORE -> true;
            case WHITE -> marked(marks, key, fuzzy);
            case BLACK -> !marked(marks, key, fuzzy);
        };
    }

    private static boolean marked(Iterable<KeyAmount> marks, IStackKey<?> key, boolean fuzzy)
    {
        for (KeyAmount mark : marks)
        {
            if (fuzzy ? mark.key().isSame(key) : mark.key().isSameTypeSameComponents(key))
                return true;
        }
        return false;
    }
}

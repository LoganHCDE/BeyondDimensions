package com.wintercogs.beyonddimensions.integration;

import com.wintercogs.beyonddimensions.integration.module.jei.JeiSearchText;
import org.jetbrains.annotations.Nullable;

/**
 * Synchronize search text with the installed recipe viewer (currently JEI). Its classes are not loaded when it is absent.
 */
public final class RecipeViewerSearch
{
    /**
     * The JEI search box accepts at most 128 characters. Longer text makes JEI and the vanilla input repeatedly set each other until stack overflow.
     */
    private static final int MAX_LENGTH = 128;

    private RecipeViewerSearch()
    {
    }

    /**
     * Current search text in the recipe viewer, or null if none is installed
     */
    public static @Nullable String get()
    {
        if (ModPresence.isLoaded(OtherModIds.JEI))
        {
            return JeiSearchText.get();
        }
        return null;
    }

    /**
     * Set recipe viewer search text, truncating beyond {@link #MAX_LENGTH}; when synchronization is enabled, the storage screen search also reads back this length
     */
    public static void set(String text)
    {
        int end = Math.min(text.length(), MAX_LENGTH);
        if (end < text.length() && Character.isSurrogatePair(text.charAt(end - 1), text.charAt(end)))
            end--;
        if (ModPresence.isLoaded(OtherModIds.JEI))
            JeiSearchText.set(text.substring(0, end));
    }
}

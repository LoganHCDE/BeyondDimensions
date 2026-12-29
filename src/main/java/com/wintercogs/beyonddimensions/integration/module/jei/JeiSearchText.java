package com.wintercogs.beyonddimensions.integration.module.jei;

import org.jetbrains.annotations.Nullable;

/**
 * JEI search box text; call only when JEI is loaded
 */
public final class JeiSearchText
{
    private JeiSearchText()
    {
    }

    public static @Nullable String get()
    {
        return BDJEIPlugin.runtime().map(runtime -> runtime.getGuiRuntime().getIngredientFilter().getFilterText()).orElse(null);
    }

    public static void set(String text)
    {
        BDJEIPlugin.runtime().ifPresent(runtime -> {
            var filter = runtime.getGuiRuntime().getIngredientFilter();
            if (!text.equals(filter.getFilterText()))
                filter.setFilterText(text);
        });
    }
}

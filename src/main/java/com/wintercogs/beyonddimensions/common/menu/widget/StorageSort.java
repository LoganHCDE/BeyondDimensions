package com.wintercogs.beyonddimensions.common.menu.widget;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.Locale;

/**
 * The sort orders of the storage screen, in the order the screen lists them
 */
public enum StorageSort implements TranslatableEnum
{
    NAME,
    QUANTITY,
    MODID,
    CREATIVE_TAB,
    MAX_STACK,
    INSERTED_TIME,
    MODIFIED_TIME;

    /**
     * The name on the config screen, the same as on the storage screen
     */
    @Override
    public Component getTranslatedName()
    {
        return Component.translatable("ui.beyonddimensions.storage.sort." + name().toLowerCase(Locale.ROOT));
    }
}

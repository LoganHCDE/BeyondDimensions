package com.wintercogs.beyonddimensions.platform;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.NotNull;

public final class DeferredItem<T extends Item> extends DeferredHolder<Item, T> implements ItemLike
{
    DeferredItem(Identifier id)
    {
        super(id);
    }

    @Override
    public @NotNull Item asItem()
    {
        return get().asItem();
    }
}

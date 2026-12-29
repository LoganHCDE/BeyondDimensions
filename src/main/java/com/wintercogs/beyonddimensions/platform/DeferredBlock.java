package com.wintercogs.beyonddimensions.platform;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;

public final class DeferredBlock<T extends Block> extends DeferredHolder<Block, T> implements ItemLike
{
    DeferredBlock(Identifier id)
    {
        super(id);
    }

    @Override
    public @NotNull Item asItem()
    {
        return get().asItem();
    }
}

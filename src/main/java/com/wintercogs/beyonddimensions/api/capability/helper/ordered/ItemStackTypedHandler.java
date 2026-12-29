package com.wintercogs.beyonddimensions.api.capability.helper.ordered;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.world.item.ItemStack;

/**
 * Item view of a {@link StackHandler}; see {@link ResourceStackTypedHandler} for the rules
 */
public class ItemStackTypedHandler extends ResourceStackTypedHandler<ItemVariant>
{
    public ItemStackTypedHandler(StackHandler handlerStorage)
    {
        super(handlerStorage, ItemStackKey.ID, ItemVariant.blank(), 99L, 1L);
    }

    @Override
    protected ItemStackKey toKey(ItemVariant variant)
    {
        return new ItemStackKey(variant.toStack());
    }

    @Override
    protected ItemVariant toVariant(Object stack)
    {
        return stack instanceof ItemStack item ? ItemVariant.of(item) : ItemVariant.blank();
    }

    @Override
    protected long maxStackSize(ItemVariant variant)
    {
        return toKey(variant).getVanillaMaxStackSize();
    }
}

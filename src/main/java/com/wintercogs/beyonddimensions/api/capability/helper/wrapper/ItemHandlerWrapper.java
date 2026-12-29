package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public class ItemHandlerWrapper extends ResourceStorageWrapper<ItemVariant, ItemStack>
{
    @SuppressWarnings("unchecked")
    public ItemHandlerWrapper(Object storage)
    {
        super((Storage<ItemVariant>) storage, 1L);
    }

    @Override
    public Identifier getTypeId()
    {
        return ItemStackKey.ID;
    }

    @Override
    protected ItemVariant variantOf(ItemStack stack)
    {
        return ItemVariant.of(stack);
    }

    @Override
    protected long countOf(ItemStack stack)
    {
        return stack == null ? 0L : stack.getCount();
    }

    @Override
    protected ItemStack stackOf(ItemVariant variant, int amount)
    {
        return variant.toStack(amount);
    }

    @Override
    protected ItemStack emptyStack()
    {
        return ItemStack.EMPTY;
    }
}

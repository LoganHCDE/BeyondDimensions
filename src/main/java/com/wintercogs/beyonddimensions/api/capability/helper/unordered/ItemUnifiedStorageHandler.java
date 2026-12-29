package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.world.item.ItemStack;

/**
 * Item view of {@link UnifiedStorage}; see {@link ResourceUnifiedStorageHandler} for the rules
 */
public class ItemUnifiedStorageHandler extends ResourceUnifiedStorageHandler<ItemVariant>
{
    public ItemUnifiedStorageHandler(UnifiedStorage storage)
    {
        super(storage, ItemStackKey.ID, ItemVariant.blank(), 1L);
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
}

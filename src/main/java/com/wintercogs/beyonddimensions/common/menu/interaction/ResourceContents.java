package com.wintercogs.beyonddimensions.common.menu.interaction;

import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.IStackHandlerWrapper;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.StackKeyRegistry;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import com.wintercogs.beyonddimensions.common.item.XpExchangeItem;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Resource carried by an item: an XP rod represents XP fluid; a storage-capable container represents its first content
 */
public final class ResourceContents
{
    private ResourceContents()
    {
    }

    public static @Nullable IStackKey<?> of(ItemStack stack)
    {
        if (stack.getItem() instanceof XpExchangeItem)
            return new FluidStackKey(new FluidStack(BDFluids.XP_FLUID.source().get(), 1));
        HeldContainer held = new HeldContainer(stack); // Mekanism items expose capabilities only when the stack size is 1.
        for (var entry : CapabilityHelper.ItemCapabilityMap.entrySet())
        {
            IStackHandlerWrapper<Object> handler = held.wrapper(entry.getKey());
            if (handler == null)
                continue;
            for (int slot = 0; slot < handler.getSlots(); slot++)
            {
                KeyAmount contents = StackKeyRegistry.getType(entry.getKey()).fromStackObject(handler.getStackInSlot(slot));
                if (contents != null && !contents.key().isEmpty())
                    return contents.key();
            }
        }
        return null;
    }
}

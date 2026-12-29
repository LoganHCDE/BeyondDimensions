package com.wintercogs.beyonddimensions.common.menu.interaction;

import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.IStackHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.StackHandlerWrapperHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * A single container item (bucket, tank, battery, etc.). Filling or draining can replace it with another item, such as an empty bucket becoming a water bucket,
 * so operate on it in a temporary single-slot container and retrieve it from {@link #stack} afterward.
 */
final class HeldContainer
{
    private final SimpleContainer slot = new SimpleContainer(1);
    private final ItemAccess access = ItemAccess.forHandlerIndexStrict(VanillaContainerWrapper.of(slot), 0);

    /**
     * Take only one; the supplied stack is not modified
     */
    HeldContainer(ItemStack stack)
    {
        slot.setItem(0, stack.copyWithCount(1));
    }

    /**
     * Container after the operation
     */
    ItemStack stack()
    {
        return slot.getItem(0);
    }

    /**
     * Capability for the container to store this resource, or null if absent
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Nullable IStackHandlerWrapper<Object> wrapper(Identifier typeId)
    {
        ItemCapability<?, ItemAccess> capability = CapabilityHelper.ItemCapabilityMap.get(typeId);
        Function getter = StackHandlerWrapperHelper.stackWrappers.get(typeId);
        if (capability == null || getter == null || slot.isEmpty())
            return null;
        Object handler = stack().getCapability(capability, access);
        return handler == null ? null : (IStackHandlerWrapper<Object>) getter.apply(handler);
    }
}

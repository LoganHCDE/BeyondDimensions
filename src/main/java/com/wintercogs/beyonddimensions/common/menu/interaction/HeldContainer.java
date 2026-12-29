package com.wintercogs.beyonddimensions.common.menu.interaction;

import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.IStackHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.StackHandlerWrapperHelper;
import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.resources.Identifier;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * A single container item (bucket, tank, battery, etc.). Filling or draining can replace it with another item, such as an empty bucket becoming a water bucket,
 * so operate on it in a temporary single-slot container and retrieve it from {@link #stack} afterward.
 */
final class HeldContainer
{
    private final SimpleContainer slot = new SimpleContainer(1);
    private final ContainerItemContext access = ContainerItemContext.ofSingleSlot(ContainerStorage.of(slot, null).getSlot(0));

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
        ItemApiLookup<?, ContainerItemContext> lookup = CapabilityHelper.ItemCapabilityMap.get(typeId);
        Function getter = StackHandlerWrapperHelper.stackWrappers.get(typeId);
        if (lookup == null || getter == null || slot.isEmpty())
            return null;
        Object handler = access.find(lookup);
        return handler == null ? null : (IStackHandlerWrapper<Object>) getter.apply(handler);
    }

    /**
     * The container's fluids counted in droplets, or null when it cannot hold any
     */
    @Nullable Storage<FluidVariant> fluids()
    {
        return slot.isEmpty() ? null : access.find(FluidStorage.ITEM);
    }
}

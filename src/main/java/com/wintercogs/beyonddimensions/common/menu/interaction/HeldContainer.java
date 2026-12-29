package com.wintercogs.beyonddimensions.common.menu.interaction;

import net.minecraftforge.fluids.capability.wrappers.FluidBucketWrapper;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.BucketItem;
import net.minecraftforge.common.capabilities.Capability;
import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.IStackHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.StackHandlerWrapperHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * A separately held container item (bucket, tank, battery, etc.). Filling or emptying may replace it with another item, such as an empty bucket becoming a water bucket,
 * so retrieve it from {@link #stack} after the operation.
 */
final class HeldContainer
{
    private ItemStack stack;
    private @Nullable IStackHandlerWrapper<Object> current;

    /**
     * Take only one; the supplied stack is not modified
     */
    HeldContainer(ItemStack stack)
    {
        this.stack = stack.copyWithCount(1);
    }

    /**
     * Container after the operation
     */
    ItemStack stack()
    {
        return current == null ? stack : current.getContainer().orElse(stack);
    }

    /**
     * Capability for the container to store this resource, or null if absent
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Nullable IStackHandlerWrapper<Object> wrapper(Identifier typeId)
    {
        Capability<?> capability = CapabilityHelper.ItemCapabilityMap.get(typeId);
        Function getter = StackHandlerWrapperHelper.stackWrappers.get(typeId);
        // The previous operation may have replaced the container.
        stack = stack();
        current = null;
        if (capability == null || getter == null || stack.isEmpty())
            return null;
        Object handler = stack.getCapability(capability).orElse(null);
        // Forge 26.4 buckets do not provide a fluid capability. Subclasses such as mob buckets lose their contents when emptied, so they are not treated as containers.
        if (handler == null && capability == ForgeCapabilities.FLUID_HANDLER_ITEM && (stack.getItem().getClass() == BucketItem.class || stack.is(Items.MILK_BUCKET)))
            handler = new FluidBucketWrapper(stack);
        if (handler != null)
            current = (IStackHandlerWrapper<Object>) getter.apply(handler);
        return current;
    }
}

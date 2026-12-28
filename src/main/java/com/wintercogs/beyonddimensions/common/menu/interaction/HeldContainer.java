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
 * 单独放着的一个容器物品（桶、储罐、电池等）。装入与倒出都可能把它换成另一种物品，如空桶变成水桶，
 * 所以操作之后要从 {@link #stack} 取回
 */
final class HeldContainer
{
    private ItemStack stack;
    private @Nullable IStackHandlerWrapper<Object> current;

    /**
     * 只取其中一个，传入的堆叠不会被修改
     */
    HeldContainer(ItemStack stack)
    {
        this.stack = stack.copyWithCount(1);
    }

    /**
     * 操作之后的容器
     */
    ItemStack stack()
    {
        return current == null ? stack : current.getContainer().orElse(stack);
    }

    /**
     * 容器存放这种资源的能力；没有时为 null
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Nullable IStackHandlerWrapper<Object> wrapper(Identifier typeId)
    {
        Capability<?> capability = CapabilityHelper.ItemCapabilityMap.get(typeId);
        Function getter = StackHandlerWrapperHelper.stackWrappers.get(typeId);
        // 上一次操作可能已经换了容器
        stack = stack();
        current = null;
        if (capability == null || getter == null || stack.isEmpty())
            return null;
        Object handler = stack.getCapability(capability).orElse(null);
        // Forge 26.4 的桶自己不提供流体能力。生物桶等子类倒空会丢掉里面的东西，不算容器
        if (handler == null && capability == ForgeCapabilities.FLUID_HANDLER_ITEM && (stack.getItem().getClass() == BucketItem.class || stack.is(Items.MILK_BUCKET)))
            handler = new FluidBucketWrapper(stack);
        if (handler != null)
            current = (IStackHandlerWrapper<Object>) getter.apply(handler);
        return current;
    }
}

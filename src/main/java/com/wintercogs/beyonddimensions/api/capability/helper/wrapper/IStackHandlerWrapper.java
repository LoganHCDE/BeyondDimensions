package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * Wrapper for classes like IItemHandler, dynamically wrapping other mods' handlers so the mod can access their storage with common interaction logic.
 */
public interface IStackHandlerWrapper<T>
{

    /**
     * Handler type representation
     */
    Identifier getTypeId();

    /**
     * Get the container's total slot count
     */
    int getSlots();

    /**
     * Get the stack in the corresponding slot
     *
     * @param slot slot index
     * @return stack
     */
    T getStackInSlot(int slot);

    /**
     * Get the capacity of the specified slot
     *
     * @param slot slot index
     * @return slot capacity
     */
    long getCapacity(int slot);

    /**
     * Whether the specified stack can be inserted into the slot
     * <p>
     * This interface reads other mods' contents, so do not interpret it using the description of {@link IStackHandler#isStackValid(int, IStackKey)}
     *
     * @param slot slot index
     * @param stack specified stack
     * @return true if allowed
     */
    boolean isStackValid(int slot, T stack);

    /**
     * Insert the specified stack into the specified slot and return the remainder
     *
     * @param slot slot index
     * @param stack specified stack
     * @param sim whether the operation is simulated
     * @return theoretical remainder
     */
    long insert(int slot, T stack, boolean sim);

    /**
     * Insert the specified stack into the container and return the remainder
     *
     * @param stack specified stack
     * @param sim whether the operation is simulated
     * @return theoretical remainder
     */
    long insert(T stack, boolean sim);

    /**
     * Extract the specified amount from the specified slot and return the amount extracted
     *
     * @param slot slot index
     * @param amount specified amount
     * @param sim whether the operation is simulated
     * @return theoretical extracted amount
     */
    long extract(int slot, long amount, boolean sim);

    /**
     * Extract the specified stack and return the amount extracted
     *
     * @param stack specified stack
     * @param sim whether the operation is simulated
     * @return theoretical extracted amount
     */
    long extract(T stack, boolean sim);


    /**
     * Get the corresponding item container; returns nonempty only when the wrapped container is an item container.
     */
    default Optional<ItemStack> getContainer()
    {
        return Optional.empty();
    }
}

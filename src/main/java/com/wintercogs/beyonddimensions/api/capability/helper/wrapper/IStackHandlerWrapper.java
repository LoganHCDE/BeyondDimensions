package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.resources.Identifier;

/**
 * Wrapper for classes like IItemHandler, dynamically wrapping other mods' handlers so the mod can access their storage with common interaction logic.
 * <p>
 * Methods with sim open and complete a root transaction. If one is already open, use the transaction-taking method and let the caller commit or roll back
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
     * @param transaction caller's transaction
     * @return theoretical remainder
     */
    long insert(int slot, T stack, TransactionContext transaction);

    /**
     * Insert the specified stack into the specified slot and return the remainder, taking effect immediately
     *
     * @param slot slot index
     * @param stack specified stack
     * @param sim whether to simulate
     * @return theoretical remainder
     */
    default long insert(int slot, T stack, boolean sim)
    {
        try (Transaction transaction = Transaction.openOuter())
        {
            long left = insert(slot, stack, transaction);
            if (!sim) transaction.commit();
            return left;
        }
    }

    /**
     * Insert the specified stack into the container and return the remainder
     *
     * @param stack specified stack
     * @param transaction caller's transaction
     * @return theoretical remainder
     */
    long insert(T stack, TransactionContext transaction);

    /**
     * Insert the specified stack into the container and return the remainder, taking effect immediately
     *
     * @param stack specified stack
     * @param sim whether to simulate
     * @return theoretical remainder
     */
    default long insert(T stack, boolean sim)
    {
        try (Transaction transaction = Transaction.openOuter())
        {
            long left = insert(stack, transaction);
            if (!sim) transaction.commit();
            return left;
        }
    }

    /**
     * Extract the specified amount from the specified slot and return the amount extracted
     *
     * @param slot slot index
     * @param amount specified amount
     * @param transaction caller's transaction
     * @return theoretical amount extracted
     */
    long extract(int slot, long amount, TransactionContext transaction);

    /**
     * Extract the specified amount from the specified slot and return the amount extracted, taking effect immediately
     *
     * @param slot slot index
     * @param amount specified amount
     * @param sim whether to simulate
     * @return theoretical amount extracted
     */
    default long extract(int slot, long amount, boolean sim)
    {
        try (Transaction transaction = Transaction.openOuter())
        {
            long taken = extract(slot, amount, transaction);
            if (!sim) transaction.commit();
            return taken;
        }
    }

    /**
     * Extract the specified stack and return the amount extracted
     *
     * @param stack specified stack
     * @param transaction caller's transaction
     * @return theoretical amount extracted
     */
    long extract(T stack, TransactionContext transaction);

    /**
     * Extract the specified stack and return the amount extracted, taking effect immediately
     *
     * @param stack specified stack
     * @param sim whether to simulate
     * @return theoretical amount extracted
     */
    default long extract(T stack, boolean sim)
    {
        try (Transaction transaction = Transaction.openOuter())
        {
            long taken = extract(stack, transaction);
            if (!sim) transaction.commit();
            return taken;
        }
    }
}

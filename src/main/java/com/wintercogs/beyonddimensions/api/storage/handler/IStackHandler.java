package com.wintercogs.beyonddimensions.api.storage.handler;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public interface IStackHandler
{

    /**
     * Get a read-only storage view
     */
    List<KeyAmount> getStorage();

    /**
     * Call when storage contents change
     * <p>
     * Override as needed for your purpose
     */
    void onChange();

    /**
     * Get the number of slots in this container
     */
    default int getSlots()
    {
        return getStorage().size();
    }

    /**
     * Clear the container
     */
    void clearStorage();

    /**
     * Get the stack in the specified slot; do not modify it directly
     *
     * @param slot slot index
     * @return the stack; handle null
     */
    @NotNull KeyAmount getStackBySlot(int slot);

    /**
     * Find an exact match for the supplied stack type (type, contents and NBT, but not current count) and return it. Do not modify it directly.
     * <p>
     * For example, one diamond returns the first diamond stack found, regardless of its count.
     *
     * @param key target stack
     * @return the stack found; handle null
     */
    @NotNull KeyAmount getStackByKey(IStackKey<?> key);

    /**
     * Whether storage contains an exact match for this stack
     */
    boolean hasStack(IStackKey<?> key);

    /**
     * Set a stack directly in a slot; use only when necessary
     */
    void setStackDirectly(int slot, IStackKey<?> key, long amount);

    /**
     * Add a stack at the end of storage; use only when necessary
     */
    void addStackDirectly(IStackKey<?> key, long amount);

    /**
     * Try to insert the specified stack into the specified slot and return the remainder. Do not modify the input stack; use a copy.
     *
     * @param slot     slot index
     * @param key      stack
     * @param simulate if true, only calculate the remainder without changing storage
     * @return remaining stack
     */
    @NotNull KeyAmount insert(int slot, IStackKey<?> key, long amount, boolean simulate);

    /**
     * Try to insert the stack until all container slots are full, then return the remainder. Do not modify the input stack.
     *
     * @param key      stack
     * @param simulate whether to simulate
     * @return remaining stack
     */
    @NotNull KeyAmount insert(IStackKey<?> key, long amount, boolean simulate);

    /**
     * Try to extract the specified amount from a slot and return the extracted stack.
     * <p>
     * An out-of-bounds index returns an empty ItemStackType. Type-sensitive callers must check typeId or whether its instance is empty.
     *
     * @param slot     slot index
     * @param amount   requested amount
     * @param simulate whether to simulate
     * @return stack actually available for extraction
     */
    @NotNull KeyAmount extract(int slot, long amount, boolean simulate);

    /**
     * Extract by stack type and return the extracted stack
     *
     * @param key      stack type
     * @param amount   requested amount
     * @param simulate whether to simulate
     * @param fuzzy    whether to use fuzzy matching
     * @return stack actually available for extraction
     */
    @NotNull KeyAmount extract(IStackKey<?> key, long amount, boolean simulate, boolean fuzzy);

    /**
     * Extract by stack type using exact matching and return the extracted stack
     *
     * @param key      stack type
     * @param amount   requested amount
     * @param simulate whether to simulate
     * @return stack actually available for extraction
     */
    default @NotNull KeyAmount extract(IStackKey<?> key, long amount, boolean simulate)
    {
        return extract(key, amount, simulate, false);
    }

    /**
     * All resources and amounts that fuzzy-match key ({@link IStackKey#isSame}), excluding zero amounts
     */
    default List<KeyAmount> getFuzzyMatches(IStackKey<?> key)
    {
        List<KeyAmount> out = new ArrayList<>();
        if (key == null) return out;
        for (KeyAmount stack : getStorage())
        {
            if (!stack.isEmpty() && stack.key().isSame(key)) out.add(stack);
        }
        return out;
    }

    /**
     * What is the maximum capacity of the specified slot?
     * <p>
     * Implementations normally consider the slot and container state, not the slot contents. To limit capacity by contents, modify insert.
     *
     * @param slot slot index
     * @return maximum capacity
     */
    long getSlotCapacity(int slot);

    /**
     * Can the specified stack be inserted into the specified slot?
     * <p>
     * The result ignores the current container state. It only says whether the slot can generally hold that stack.
     * <p>
     * <ul>
     *     <li>For a vanilla container, inserting one diamond into a slot already holding 64 diamonds should still return true.</li>
     *     <li>For Mekanism chemicals, inserting a radioactive chemical into a basic chemical tank returns false regardless of its state.</li>
     * </ul>
     *
     * @param slot slot index
     * @param key  stack to insert
     * @return whether it can be inserted
     */
    boolean isStackValid(int slot, IStackKey<?> key);

    /**
     * Whether the container contains items
     */
    boolean isEmpty();
}

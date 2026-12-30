package com.wintercogs.beyonddimensions.api.capability.helper.unordered;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.jetbrains.annotations.NotNull;

/**
 * Item view of {@link UnifiedStorage}. {@link #getSlots()} changes live with storage contents, so an index held by a caller may become invalid between calls.
 * Out-of-range indices therefore do not throw: reads return empty and insertions return everything.
 */
public class ItemUnifiedStorageHandler implements IItemHandler
{
    private final UnifiedStorage storage;

    public ItemUnifiedStorageHandler(UnifiedStorage storage)
    {
        this.storage = storage;
    }

    /**
     * Item at the index, or null if out of range
     */
    ItemStackKey keyAt(int slot)
    {
        if (slot < 0) return null;
        IStackKey<?> key = storage.getBucket(ItemStackKey.ID)
                .map(bucket -> slot < bucket.size() ? bucket.get(slot) : null)
                .orElse(null);
        return key instanceof ItemStackKey item ? item : null;
    }

    // Add-ons built for 0.9.1.3 call this signature.
    public ItemUnifiedStorageHandler forHopper(HopperBlockEntity hopper)
    {
        return forHopper((Hopper) hopper);
    }

    public ItemUnifiedStorageHandler forHopper(Hopper hopper)
    {
        var candidates = storage.hopperCandidates(hopper);
        if (candidates == null) return this;
        return new ItemUnifiedStorageHandler(storage)
        {
            @Override
            public int getSlots()
            {
                return candidates.size();
            }

            @Override
            ItemStackKey keyAt(int slot)
            {
                return slot >= 0 && slot < candidates.size() ? candidates.get(slot) : null;
            }
        };
    }

    @Override
    public int getSlots()
    {
        // Always offer an empty slot at the end. Hoppers skip an inventory without one, but a network that takes no new types still accepts more of a stored item and unpacks orbs.
        return storage.getBucket(ItemStackKey.ID).map(UnifiedStorage.TypeBucket::size).orElse(0) + 1;
    }

    // Pipes repeatedly traverse all indices. One item type occupies one index in the network, so change the cached stack count directly instead of copying each time.
    @Override
    public @NotNull ItemStack getStackInSlot(int slot)
    {
        ItemStackKey key = keyAt(slot);
        if (key == null || !(storage.getOutStackByKey(key) instanceof ItemStack stack) || stack.isEmpty()) return ItemStack.EMPTY;
        int amount = BDMath.clampLongToInt(storage.getStackByKey(key).amount());
        if (amount <= 0) return ItemStack.EMPTY;
        stack.setCount(amount);
        return stack;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate)
    {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (slot < 0 || slot >= getSlots()) return stack.copy();
        ItemStackKey key = new ItemStackKey(stack);
        // If remaining space can hold any int amount, accept at any index so pipes need not find the matching one. When space is limited, accept only at its own index,
        // otherwise pipes that simulate each index would count the same remaining space many times.
        if (!ownSlot(slot, key) && storage.insert(key, Integer.MAX_VALUE, true).amount() > 0L)
            return stack.copy();
        long left = storage.insert(key, stack.getCount(), simulate).amount();
        return left <= 0L ? ItemStack.EMPTY : stack.copyWithCount(BDMath.clampLongToInt(left));
    }

    // For an existing item use its index; otherwise use the empty slot at the end.
    private boolean ownSlot(int slot, ItemStackKey key)
    {
        return storage.hasStack(key) ? key.equals(keyAt(slot)) : keyAt(slot) == null;
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate)
    {
        ItemStackKey key = keyAt(slot);
        if (amount <= 0 || key == null) return ItemStack.EMPTY;
        KeyAmount taken = storage.extract(key, Math.min(amount, key.getVanillaMaxStackSize()), simulate, false);
        return taken.isEmpty() ? ItemStack.EMPTY : key.copyStackWithCount(taken.amount());
    }

    // A network can hold far more than one stack of an item; do not cap at the stack limit or pipes will consider it full.
    @Override
    public int getSlotLimit(int slot)
    {
        return BDMath.clampLongToInt(storage.getSlotCapacity(0));
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack)
    {
        return !stack.isEmpty();
    }
}

package com.wintercogs.beyonddimensions.common.menu.widget.slot;

import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import com.wintercogs.beyonddimensions.util.BDMath;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Slot component for IStackKey generics, with click, quick-click and network synchronization handling for quick, generic use in this mod's UIs.
 * <p>Add it only to BDBaseMenu or its subclasses.</p>
 * <p>To add it to a custom menu or UI, modify them to call the click and synchronization functions correctly.</p>
 */
public abstract class AbstractStackTypedSlot extends Slot
{
    /**
     * Middle-click operation for this mod's XP rod. Vanilla slotClicked retains SDL middle button number 2,
     * while AbstractContainerMenu exposes container click constants only for left and right buttons.
     */
    protected static final int CONTAINER_CLICK_MIDDLE = 2;

    /**
     * Empty container used only to satisfy the superclass constructor
     */
    private static final Container empty_inv = new SimpleContainer(0);

    /**
     * Actual storage: the client displays its data and the server operates on it
     */
    protected final IStackHandler storage;

    /**
     * Start of the slots range available for quick item transfers
     * <p>slots refers to the menu slots list, and indices refer to that list.</p>
     * <p>Validate the values before use; invalid values must prevent quickMove calls (implement this separately).</p>
     * <p>The range is inclusive at the start and exclusive at the end.</p>
     */
    protected final int quickMoveSlotStartIndex;

    /**
     * End of the slots range available for quick item transfers
     */
    protected final int quickMoveSlotEndIndex;

    /**
     * Index of this slot's stored content in IStackHandler
     */
    protected int theSlot;

    /**
     * Fake slot / flag slot
     */
    protected boolean fake;

    /**
     * Whether enabled
     */
    protected boolean active = true;

    /**
     * Associated menu, providing context
     */
    protected final BDBaseMenu menu;


    public AbstractStackTypedSlot(BDBaseMenu menu, IStackHandler storage, int slotIndex, int xPosition, int yPosition)
    {
        super(empty_inv, slotIndex, xPosition, yPosition, Section.CONTAINER);
        this.theSlot = slotIndex;
        this.storage = storage;
        this.menu = menu;
        this.quickMoveSlotStartIndex = -1;
        this.quickMoveSlotEndIndex = -1;
    }

    public AbstractStackTypedSlot(BDBaseMenu menu, IStackHandler storage, int slotIndex)
    {
        this(menu, storage, slotIndex, 0, 0);
    }

    public AbstractStackTypedSlot(BDBaseMenu menu, IStackHandler storage, int slotIndex, int quickMoveSlotStartIndex, int quickMoveSlotEndIndex, int xPosition, int yPosition)
    {
        super(empty_inv, slotIndex, xPosition, yPosition, Section.CONTAINER);
        this.theSlot = slotIndex;
        this.storage = storage;
        this.menu = menu;
        this.quickMoveSlotStartIndex = quickMoveSlotStartIndex;
        this.quickMoveSlotEndIndex = quickMoveSlotEndIndex;
    }

    // ---- Custom click and synchronization handling ----
    // Except for loadChange, call these functions only on the server and consider only server logic when overriding
    // The client receives data from the server through loadChange and then processes it

    /**
     * Get the container
     */
    public IStackHandler getStorage()
    {
        return storage;
    }

    /**
     * Whether this is an ordered container slot
     */
    public abstract boolean isOrdered();

    // Clicks and Shift transfers use interactions registered in api.menu.interaction.SlotInteractions

    /**
     * Start of the target slot range for Shift transfer (inclusive), or -1 if absent
     */
    public int quickMoveStart()
    {
        return quickMoveSlotStartIndex;
    }

    /**
     * End of the target slot range for Shift transfer (exclusive), or -1 if absent
     */
    public int quickMoveEnd()
    {
        return quickMoveSlotEndIndex;
    }

    // ---- Other useful slot methods and methods used by slots ----

    // Get slot capacity
    public long getSlotCap()
    {
        return storage.getSlotCapacity(theSlot);
    }

    public KeyAmount getTypedStackFromUnifiedStorage()
    {
        return storage.getStackBySlot(getSlotIndex());
    }

    public ItemStack getItemStackFromUnifiedStorage()
    {
        KeyAmount stackType = storage.getStackBySlot(getSlotIndex());

        if (stackType.key() instanceof ItemStackKey itemStackType)
        {
            return itemStackType.copyStackWithCount(BDMath.clampLongToInt(stackType.amount()));
        }
        else
        {
            return ItemStack.EMPTY;
        }
    }

    // Get a Stack no larger than the vanilla maximum stack size, generally for GUI classes; the Item implementation may be retained
    public KeyAmount getVanillaActualStack()
    {
        KeyAmount stack = getTypedStackFromUnifiedStorage();
        if (stack.isEmpty())
            return stack;
        if (stack.amount() > stack.key().getVanillaMaxStackSize())
        {
            return new KeyAmount(stack.key(), stack.key().getVanillaMaxStackSize());
        }
        else
        {
            return stack;
        }

    }

    // Get a Stack of the vanilla maximum stack size, generally for GUI classes; the Item implementation may be retained
    public KeyAmount getVanillaMaxSizeStack()
    {
        KeyAmount stack = getTypedStackFromUnifiedStorage();
        if (stack.isEmpty())
            return stack;
        return new KeyAmount(stack.key(), stack.key().getVanillaMaxStackSize());
    }

    public @NotNull KeyAmount getStack()
    {
        if (getSlotIndex() < 0 || getSlotIndex() >= storage.getSlots())
        {
            return new KeyAmount(EmptyStackKey.INSTANCE, 0);
        }
        return storage.getStackBySlot(getSlotIndex());
    }

    // These overrides replace the basic slot elements, changing the inventory system from Container-driven to IStackKey-driven
    public void setStackDirectly(IStackKey<?> key, long amount)
    {
        // Set the target slot contents directly, bypassing all restrictions
        // This operation is hard to validate, so the abstract class provides only an empty implementation
        // Override only when needed (such as for flag slots)
        // Overriding for non-flag slots is discouraged because it may cause packet vulnerabilities
        // For direct changes to non-flag slots, use server storage instead of the slot
    }

    // Ordered slots extract only the amount in the current slot; unordered slots extract from all storage
    // Another safeInsert variant for this kind of slot
    // Return the remainder
    public KeyAmount safeInsert(IStackKey<?> key, long amount)
    {
        return safeInsert(key, amount, false);
    }

    // When simulate is true, calculate the remainder without changing storage
    public abstract KeyAmount safeInsert(IStackKey<?> key, long amount, boolean simulate);

    // For ordered slots, extract the specified amount of the stack type from the current slot
    // For unordered slots, extract the specified amount of the stack type from all storage
    // Return the amount extracted
    public abstract KeyAmount safeExtract(IStackKey<?> key, long amount);

    @Override
    public @NotNull ItemStack getItem()
    {
        // Vanilla full-packet synchronization does not carry virtual resources; menu resource synchronization handles them
        if (menu.isVanillaSnapshot())
            return ItemStack.EMPTY;
        if (getSlotIndex() < 0)
        {
            return ItemStack.EMPTY;
        }
        ItemStack itemStack = getItemStackFromUnifiedStorage();
        if (itemStack.isEmpty())
            return ItemStack.EMPTY;
        return itemStack;

    }

    @Override
    public boolean hasItem()
    {
        // Check whether the current slot is empty
        return !storage.getStackBySlot(getSlotIndex()).isEmpty();
    }

    @Override
    public void setChanged()
    {
        // IStackHandler implementations should call onchange after actual changes; do not repeat it here
    }

    @Override
    public int getSlotIndex()
    {
        return this.theSlot;
    }

    @Override
    public boolean isSameInventory(@NotNull Slot other)
    {
        if (other instanceof AbstractStackTypedSlot)
        {
            // Compare whether both are the same reference. Perhaps use a more data-oriented comparison later?
            return this.storage == ((AbstractStackTypedSlot) other).storage;
        }
        return false;
    }

    @Override
    public int getContainerSlot()
    {
        return this.theSlot;
    }

    public void setTheSlotIndex(int index)
    {
        this.theSlot = index;
    }

    public long getItemCount()
    {
        if (getSlotIndex() < 0)
        {
            return -1;
        }
        KeyAmount stack = storage.getStackBySlot(getSlotIndex());
        if (!stack.isEmpty())
        {
            return stack.amount();
        }
        return -1;
    }

    @Override
    public boolean isFake()
    {
        return fake;
    }

    public void setFake(boolean fake)
    {
        this.fake = fake;
    }

    @Override
    public boolean isActive()
    {
        return active;
    }

    public void setActive(boolean active)
    {
        this.active = active;
    }

    // ---- Vanilla slot overrides that are not actually used ----
    // Vanilla methods may need overriding if they are used unexpectedly
    // Most have empty or placeholder implementations to avoid interference from vanilla methods

    @Override
    public void set(@NotNull ItemStack stack)
    {
        // Packet handling calls this method during AbstractContainerMenu initialization
    }

    @Override
    public void setByPlayer(@NotNull ItemStack newStack, @NotNull ItemStack oldStack)
    {
        // What happens when a player clicks this slot while carrying an item
        // Other functions handle clicks, so this is unused
    }

    @Override
    public int getMaxStackSize()
    {
        // Get the maximum number of items the slot can hold
        return Integer.MAX_VALUE;
    }

    @Override
    public int getMaxStackSize(@NotNull ItemStack stack)
    {
        // Get the maximum number of items the slot can hold
        return Integer.MAX_VALUE;
    }

    @Override
    public @NotNull ItemStack remove(int amount)
    {
        // Click handling covers this, so it is unused here
        return ItemStack.EMPTY; // No items were removed
    }

    @Override
    public @NotNull ItemStack safeInsert(@NotNull ItemStack stack, int increment)
    {
        // Unused here
        return stack; // All original items remain, so none were inserted
    }

}

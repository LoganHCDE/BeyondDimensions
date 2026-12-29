package com.wintercogs.beyonddimensions.common.menu.widget.slot;

import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;


import static net.minecraft.world.inventory.AbstractContainerMenu.CONTAINER_CLICK_PRIMARY;
import static net.minecraft.world.inventory.AbstractContainerMenu.CONTAINER_CLICK_SECONDARY;

// AbstractStackTypedSlot implementation for flag slots
// Flag slots must use an ordered container
public class FlagStackTypedSlot extends AbstractStackTypedSlot
{

    public FlagStackTypedSlot(BDBaseMenu menu, IStackHandler storage, int slotIndex, int xPosition, int yPosition)
    {
        super(menu, storage, slotIndex, xPosition, yPosition);
        setFake(true); // Flag slots are fake slots
    }

    public FlagStackTypedSlot(BDBaseMenu menu, IStackHandler storage, int slotIndex)
    {
        this(menu, storage, slotIndex, 0, 0);
    }

    @Override
    public boolean isOrdered()
    {
        return true;
    }

    // The stack is copied internally, so no additional copy is needed
    // Directly written flags must also obey storage resource type restrictions
    @Override
    public void setStackDirectly(IStackKey<?> key, long amount)
    {
        if (key == null || (!key.isEmpty() && amount > 0 && !storage.isStackValid(theSlot, key)))
            return;
        storage.setStackDirectly(theSlot, key, amount);
    }

    @Override
    public KeyAmount safeInsert(IStackKey<?> key, long amount, boolean simulate)
    {
        if (key != null && !simulate)
        {
            setStackDirectly(key, amount);
        }
        return new KeyAmount(EmptyStackKey.INSTANCE, amount);
    }

    @Override
    public KeyAmount safeExtract(IStackKey<?> key, long amount)
    {
        setStackDirectly(ItemStackKey.EMPTY, amount);
        return new KeyAmount(ItemStackKey.EMPTY, amount); // Flag slots always extract empty
    }

}

package com.wintercogs.beyonddimensions.common.menu.interaction;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.menu.interaction.SlotClick;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.common.block.entity.NetedBlockEntity;
import com.wintercogs.beyonddimensions.common.menu.machine.MachineMenu;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ObjLongConsumer;

/**
 * Fills and empties carried containers that hold no whole number of millibuckets, such as bottles.
 * The part below one millibucket goes into the network's {@link FluidRemainders}, so no droplet is gained or lost.
 */
final class DropletTransfer
{
    private DropletTransfer()
    {
    }

    /**
     * Whether the carried container takes the clicked fluid in an amount that only this class can move
     */
    static boolean canFill(SlotClick c, IStackKey<?> key)
    {
        if (!(key instanceof FluidStackKey fluid))
            return false;
        DimensionsNet net = network(c);
        Storage<FluidVariant> tank = new HeldContainer(c.carried()).fluids();
        return net != null && tank != null && insert(tank, fluid, offer(c.clicked().amount(), FluidRemainders.of(net, fluid)), false) > 0L;
    }

    /**
     * Fills the container from the clicked slot
     *
     * @param amount   the most to take from the slot, in mB
     * @param giveBack puts mB back into the slot
     * @return the droplets that went into the container
     */
    static long fill(SlotClick c, HeldContainer held, FluidStackKey fluid, long amount, ObjLongConsumer<IStackKey<?>> giveBack)
    {
        DimensionsNet net = network(c);
        Storage<FluidVariant> tank = held.fluids();
        if (net == null || tank == null)
            return 0L;
        long kept = FluidRemainders.of(net, fluid);
        long wanted = insert(tank, fluid, offer(c.extract(fluid, amount, true).amount(), kept), false);
        if (wanted <= 0L || !keepsComponents(held, fluid, wanted))
            return 0L;
        // Take whole millibuckets, rounded up, for the part that the remainder does not cover
        long needed = Math.ceilDiv(Math.max(0L, wanted - kept), FluidStack.DROPLETS);
        // Storage rules run while the network changes and may move the same fluid, so hold the remainder meanwhile
        FluidRemainders.set(net, fluid, 0L);
        long taken = 0L;
        long[] filled = {0L};
        try
        {
            if (needed == 0L)
                filled[0] = insert(tank, fluid, wanted, true);
            else
                taken = BuiltinSlotInteractions.fillFromSlot(c, fluid, needed,
                        offer -> offer.amount() == needed ? needed : 0L,
                        supplied -> {
                            if (supplied.amount() != needed)
                                return supplied.amount();
                            filled[0] = insert(tank, fluid, wanted, true);
                            long used = Math.ceilDiv(Math.max(0L, filled[0] - kept), FluidStack.DROPLETS);
                            return needed - used;
                        }).amount();
            return filled[0];
        }
        finally
        {
            long left = kept + taken * FluidStack.DROPLETS - filled[0];
            if (left >= FluidStack.DROPLETS)
                giveBack.accept(fluid, left / FluidStack.DROPLETS);
            FluidRemainders.set(net, fluid, FluidRemainders.of(net, fluid) + left % FluidStack.DROPLETS);
        }
    }

    /**
     * Empties the first of the container's fluids that the clicked slot accepts
     *
     * @param all          empties everything instead of at most one vanilla stack
     * @param giveLeftover hands over mB that the slot accepted in the simulation but refused afterwards
     * @return the droplets that left the container
     */
    static long drain(SlotClick c, HeldContainer held, boolean all, ObjLongConsumer<IStackKey<?>> giveLeftover)
    {
        DimensionsNet net = network(c);
        Storage<FluidVariant> tank = held.fluids();
        if (net == null || tank == null)
            return 0L;
        List<FluidVariant> contents = new ArrayList<>();
        for (StorageView<FluidVariant> view : tank.nonEmptyViews())
            contents.add(view.getResource());
        for (FluidVariant variant : contents)
        {
            FluidStackKey fluid = new FluidStackKey(new FluidStack(variant, 1));
            long limit = all ? Integer.MAX_VALUE : fluid.getVanillaMaxStackSize();
            long kept = FluidRemainders.of(net, fluid);
            long offered = extract(tank, variant, limit * FluidStack.DROPLETS, false);
            long whole = (kept + offered) / FluidStack.DROPLETS;
            if (offered <= 0L || whole > 0L && !c.insert(fluid, whole, true).isEmpty())
                continue;
            long drained = extract(tank, variant, offered, true);
            long total = kept + drained;
            // Write the remainder first: storage rules run during the insert and may empty another bottle
            FluidRemainders.set(net, fluid, total % FluidStack.DROPLETS);
            if (total >= FluidStack.DROPLETS)
                giveLeftover.accept(fluid, c.insert(fluid, total / FluidStack.DROPLETS, false).amount());
            return drained;
        }
        return 0L;
    }

    // The network that keeps the remainder: the one on screen, or the one the machine belongs to
    private static @Nullable DimensionsNet network(SlotClick c)
    {
        if (c.storage() instanceof UnifiedStorage storage)
            return storage.getNet();
        return c.menu() instanceof MachineMenu menu && menu.machine() instanceof NetedBlockEntity machine ? machine.getNet() : null;
    }

    private static long offer(long amount, long kept)
    {
        return Math.min(amount, Integer.MAX_VALUE) * FluidStack.DROPLETS + kept;
    }

    // Bottles accept a fluid with components but keep only the plain fluid
    private static boolean keepsComponents(HeldContainer held, FluidStackKey fluid, long droplets)
    {
        FluidVariant variant = fluid.copyStackWithCount(1).getVariant();
        if (!variant.hasComponents())
            return true;
        try (Transaction tx = Transaction.openOuter())
        {
            held.fluids().insert(variant, droplets, tx);
            Storage<FluidVariant> filled = held.fluids();
            if (filled != null)
            {
                for (StorageView<FluidVariant> view : filled.nonEmptyViews())
                {
                    if (view.getResource().equals(variant))
                        return true;
                }
            }
            return false;
        }
    }

    private static long insert(Storage<FluidVariant> tank, FluidStackKey fluid, long droplets, boolean commit)
    {
        FluidVariant variant = fluid.copyStackWithCount(1).getVariant();
        try (Transaction tx = Transaction.openOuter())
        {
            long moved = tank.insert(variant, droplets, tx);
            if (commit)
                tx.commit();
            return moved;
        }
    }

    private static long extract(Storage<FluidVariant> tank, FluidVariant variant, long droplets, boolean commit)
    {
        try (Transaction tx = Transaction.openOuter())
        {
            long moved = tank.extract(variant, droplets, tx);
            if (commit)
                tx.commit();
            return moved;
        }
    }
}

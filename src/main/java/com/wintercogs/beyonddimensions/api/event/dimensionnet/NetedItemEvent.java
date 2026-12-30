package com.wintercogs.beyonddimensions.api.event.dimensionnet;

import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import com.wintercogs.beyonddimensions.common.item.NetedItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Event for changes to the binding between a {@link NetedItem} or subclass and a dimensional network.
 * <p>
 * Items have no reliable, uniform end-of-life signal. This event covers only active binding and unbinding
 * through manual use or crafting.
 * No unbinding event is dispatched when an item is destroyed, cleared, merged or otherwise disappears.
 */
public abstract class NetedItemEvent extends MutableEvent
{
    private final int netId;
    private final @NotNull ServerPlayer player;
    private final @NotNull ItemStack stack;
    private final @NotNull NetedItem item;

    protected NetedItemEvent(int netId, @NotNull ServerPlayer player,
                             @NotNull ItemStack stack, @NotNull NetedItem item)
    {
        this.netId = netId;
        this.player = Objects.requireNonNull(player);
        this.stack = Objects.requireNonNull(stack);
        this.item = Objects.requireNonNull(item);
    }

    public int getNetId()
    {
        return netId;
    }

    /**
     * Get the server player who initiated this active binding or unbinding.
     */
    public @NotNull ServerPlayer getPlayer()
    {
        return player;
    }

    /**
     * Get the bound or unbound stack. A quick craft supplies the result before it merges into the inventory.
     * <p>
     * The stack is already in the binding state described by the event; listeners should not modify it.
     */
    public @NotNull ItemStack getStack()
    {
        return stack;
    }

    public @NotNull NetedItem getItem()
    {
        return item;
    }

    /**
     * Dispatched after an item is actively bound.
     */
    public static final class Bound extends NetedItemEvent
    {
        public static final EventBus<Bound> BUS = EventBus.create(Bound.class);

        public Bound(int netId, @NotNull ServerPlayer player,
                     @NotNull ItemStack stack, @NotNull NetedItem item)
        {
            super(netId, player, stack, item);
        }
    }

    /**
     * Dispatched after an item is actively unbound.
     */
    public static final class Unbound extends NetedItemEvent
    {
        public static final EventBus<Unbound> BUS = EventBus.create(Unbound.class);

        public Unbound(int netId, @NotNull ServerPlayer player,
                       @NotNull ItemStack stack, @NotNull NetedItem item)
        {
            super(netId, player, stack, item);
        }
    }
}

package com.wintercogs.beyonddimensions.common.block.entity;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.IStackHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.StackHandlerWrapperHelper;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.RestrictedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.api.util.CapCtx;
import com.wintercogs.beyonddimensions.api.util.CommonHandler;
import com.wintercogs.beyonddimensions.common.init.BDBlockEntities;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.common.item.MatterCompressionBall;
import com.wintercogs.beyonddimensions.common.machine.MachineSides;
import com.wintercogs.beyonddimensions.common.machine.setting.FuzzyMode;
import com.wintercogs.beyonddimensions.common.machine.setting.PopMode;
import com.wintercogs.beyonddimensions.common.menu.NetInterfaceAccess;
import com.wintercogs.beyonddimensions.common.menu.NetInterfaceBaseMenu;
import com.wintercogs.beyonddimensions.config.ServerConfigRuntime;
import com.wintercogs.beyonddimensions.util.BDSaveData;
import com.wintercogs.beyonddimensions.util.NeighborCapabilityListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class NetInterfaceBlockEntity extends BaseMachineBlockEntity implements MenuProvider, NetInterfaceAccess
{

    // The slot count is determined by the server configuration at creation.
    private final int capacity = ServerConfigRuntime.interfaceCapacity;

    // Slots used to flag items or fluids, controlled only by the UI.
    private final StackHandler fakeStackHandler = new StackHandler(capacity)
    {
        // Only trigger a save of the block itself, without notifying neighbors.
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }
    };

    private final StackHandler stackHandler = new StackHandler(capacity)
    {
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }
    };

    // Use separate views for input-only and output-only sides.
    private final StackHandler inputOnly = new RestrictedStackHandler(stackHandler, true, false);
    private final StackHandler outputOnly = new RestrictedStackHandler(stackHandler, false, true);

    private final Direction[] directions = Direction.values();

    private int redstoneLevel = 0;

    // Cache neighboring block capabilities separately by side.
    // Each side maps typedId to stack handlers using a Multimap, since one typedId can have multiple handlers.
    private final Map<Direction, Multimap<Identifier, Object>> handlerCache = new EnumMap<>(Direction.class);
    private boolean needsCapabilityUpdate = true;
    // The world only holds a weak reference; the block entity holds it.
    private @Nullable NeighborCapabilityListener neighborListener;

    public StackHandler getStackHandler()
    {
        return this.stackHandler;
    }

    public StackHandler getFakeStackHandler()
    {
        return this.fakeStackHandler;
    }

    @Override
    public boolean isMenuValid()
    {
        return !this.isRemoved();
    }

    @Override
    public void onMenuDataChanged()
    {
        if (this.level != null && !this.level.isClientSide())
        {
            this.level.blockEntityChanged(this.getBlockPos());
        }
    }

    public int getRedstoneLevel()
    {
        return redstoneLevel;
    }

    public NetInterfaceBlockEntity(BlockPos pos, BlockState blockState)
    {
        super(BDBlockEntities.NET_INTERFACE_BLOCK_ENTITY.get(), pos, blockState);
    }

    @Override
    public boolean shouldWork()
    {
        if (level == null) return false;

        // Update the redstone signal whether the interface is working or not.
        int empty = stackHandler.getBucket(EmptyStackKey.INSTANCE).map(StackHandler.SlotBucket::size).orElse(stackHandler.getSlots());
        int notEmpty = stackHandler.getSlots() - empty;

        int newRedstoneLevel = Mth.lerpDiscrete((float) notEmpty / stackHandler.getSlots(), 0, 15);
        if (redstoneLevel != newRedstoneLevel)
        {
            redstoneLevel = newRedstoneLevel;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }

        return super.shouldWork(); // The interface block ejects from an internal cache, so getNet need not be checked.
    }

    @Override
    public void workContent()
    {
        super.workContent();

        if (getNet() != null)
        {
            if (ServerConfigRuntime.interfaceReceive)
                transferToNet();
            if (ServerConfigRuntime.interfaceOutput)
                transferFromNet();
        }

        if (ServerConfigRuntime.interfacePushOut)
        {
            // Try to output items to neighbors.
            if (getPopMode() == PopMode.OPEN)
            {
                // Update the cache before using it.
                updateCapabilityCache();
                popStack();
            }
        }
    }

    // Update the capability cache.
    public void updateCapabilityCache()
    {
        if (level == null || !needsCapabilityUpdate) return;

        needsCapabilityUpdate = false;
        handlerCache.clear();

        for (Direction dir : directions)
        {
            BlockPos targetPos = this.getBlockPos().relative(dir);
            BlockEntity neighbor = level.getBlockEntity(targetPos);
            if (!(neighbor instanceof NetedBlockEntity))
            {
                Multimap<Identifier, Object> handlers = ArrayListMultimap.create();
                CapabilityHelper.BlockCapabilityMap.forEach(
                        (resourceLocation, cap) -> {
                            Object handler = level.getCapability(cap, targetPos, dir.getOpposite());
                            if (handler != null)
                            {
                                handlers.put(resourceLocation, handler);
                                // A strict block change can remove a composter or cauldron without invalidating its handler.
                                if (neighbor == null)
                                    needsCapabilityUpdate = true;
                            }
                        }
                );
                handlerCache.put(dir, handlers);
            }
        }
    }

    public void setNeedsCapabilityUpdate()
    {
        needsCapabilityUpdate = true;
    }

    @Override
    public void invalidateCapabilities()
    {
        super.invalidateCapabilities();
        setNeedsCapabilityUpdate();
    }

    @Override
    protected void onSettingsChanged()
    {
        super.onSettingsChanged();
        // Side configuration may have changed, so neighboring blocks must fetch capabilities again.
        invalidateCapabilities();
    }

    // Restrict by side: input-only sides cannot extract, output-only sides cannot insert, and disabled sides have no capability.
    private @Nullable StackHandler storageFor(@Nullable Direction side)
    {
        return switch (MachineSides.mode(this, side))
        {
            case INPUT -> inputOnly;
            case OUTPUT -> outputOnly;
            case BOTH -> stackHandler;
            case NONE -> null;
        };
    }

    // ---- Capability registration (via event) ----
    public static void registerCapability(RegisterCapabilitiesEvent event)
    {

        CapabilityHelper.BlockCapabilityMap.forEach(
                (resourceLocation, directionBlockCapability) -> {
                    CommonHandler handler = CapabilityHelper.CommonHandlerMap.get(resourceLocation);
                    event.registerBlockEntity(
                            (BlockCapability<? super Object, ? extends Direction>) directionBlockCapability,
                            BDBlockEntities.NET_INTERFACE_BLOCK_ENTITY.get(),
                            (be, side) -> {
                                StackHandler storage = be.storageFor(side);
                                if (handler != null && storage != null)
                                {
                                    if (handler.isContextual())
                                        return handler.apply(storage, new CapCtx(be.level, be.getBlockPos(), be));
                                    else
                                        return handler.apply(storage, null);
                                }
                                return null; // No matching handler, or this side is disabled.
                            }
                    );
                }
        );
    }


    public void transferToNet()
    {
        NetInterfaceAccess.transferToNet(getNet(), stackHandler, fakeStackHandler, capacity, getFuzzyMode(), this::isRemoved);
    }

    // Get items from the network and transfer them to slots.
    public void transferFromNet()
    {
        NetInterfaceAccess.transferFromNet(getNet(), stackHandler, fakeStackHandler, capacity, getFuzzyMode(), this::isRemoved);
    }

    public void popStack()
    {
        // Send only to sides that allow output.
        handlerCache.forEach((dir, handlers) -> {
            if (MachineSides.mode(this, dir).allowsOutput())
                popStack(handlers);
        });
    }

    private void popStack(Multimap<Identifier, Object> handlers)
    {
        handlers.forEach(
                (typeId, handler) -> {
                    Function handlerGetter = StackHandlerWrapperHelper.stackWrappers.get(typeId);

                    IStackHandlerWrapper<Object> stackHandlerWrapper = (IStackHandlerWrapper) handlerGetter.apply(handler);

                    for (int i = 0; i < capacity; i++)
                    {
                        if (fakeStackHandler.getStackBySlot(i).key().getTypeId().equals(typeId))
                        {
                            if (getFuzzyMode() == FuzzyMode.ENABLE
                                    && !fakeStackHandler.getStackBySlot(i).key().isSame(stackHandler.getStackBySlot(i).key()))
                            {
                                continue;
                            }
                            if (getFuzzyMode() == FuzzyMode.DISABLE
                                    && !fakeStackHandler.getStackBySlot(i).key().isSameTypeSameComponents(stackHandler.getStackBySlot(i).key()))
                            {
                                continue;
                            }

                            KeyAmount current = stackHandler.getStackBySlot(i);
                            // Simulate how much the recipient can accept first. Leave the slot untouched if it accepts nothing, avoiding repeated dirty marks.
                            long fits = current.isEmpty() ? 0L : current.amount() - stackHandlerWrapper.insert(current.toStack(), true);
                            if (fits <= 0L)
                                continue;
                            // Extract before sending and return unsent items to the original slot. The recipient can extract other resources from the interface, but not the portion being sent.
                            // Leave both sides unchanged if the recipient fails or the items cannot be returned to the original slot.
                            try (Transaction transaction = Transaction.openRoot())
                            {
                                stackHandler.recordSlot(i, transaction);
                                KeyAmount taken = stackHandler.extract(i, fits, false);
                                long left = stackHandlerWrapper.insert(taken.toStack(), transaction);
                                if (left <= 0L || stackHandler.insert(i, taken.key(), left, false).isEmpty())
                                    transaction.commit();
                            }
                        }
                    }
                }
        );

    }

    public void dropContent()
    {
        if (level == null || level.isClientSide()) return;

        List<KeyAmount> dropList = new ArrayList<>();
        List<KeyAmount> contents = new ArrayList<>(stackHandler.getStorage());
        contents.addAll(stackHandler.takeHiddenStacks(level.registryAccess()));
        // A transfer may still be running, so the slots must not keep what drops.
        stackHandler.clearStorage();
        for (KeyAmount stack : contents)
        {
            if (!stack.isEmpty())
            {
                // Eject any matter orb and anything nested too deep directly to avoid nested NBT.
                if (stack.key() instanceof ItemStackKey itemStackKey)
                {
                    if (MatterCompressionBall.staysUnpacked(itemStackKey))
                        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), itemStackKey.copyStackWithCount(stack.amount()));
                    else
                        dropList.add(stack);
                }
                else
                {
                    dropList.add(stack);
                }
            }
        }
        ItemStack ball = new ItemStack(BDItems.MATTER_COMPRESS_BALL.get(), 1);
        if (!dropList.isEmpty())
        {
            ball.set(BDDataComponents.ISTACK_SLOTS, dropList);
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), ball);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state)
    {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel)
        {
            dropContent();
        }
    }

    @Override
    protected void loadAdditional(@NotNull ValueInput input)
    {
        super.loadAdditional(input);
        this.stackHandler.deserializeNBT(input.lookup(), BDSaveData.storage(input, "inventory"));
        this.fakeStackHandler.deserializeNBT(input.lookup(), BDSaveData.storage(input, "flags"));
    }

    @Override
    public void onLoad()
    {
        super.onLoad();
        // Update the cache after loading.
        setNeedsCapabilityUpdate();
        if (level instanceof ServerLevel serverLevel)
            neighborListener = NeighborCapabilityListener.register(serverLevel, this, this::setNeedsCapabilityUpdate);
    }

    @Override
    protected void saveAdditional(@NotNull ValueOutput output)
    {
        super.saveAdditional(output);
        output.store("inventory", CompoundTag.CODEC, stackHandler.serializeNBT(lookupProvider()));
        output.store("flags", CompoundTag.CODEC, fakeStackHandler.serializeNBT(lookupProvider()));
    }

    @Override
    public @NotNull Component getDisplayName()
    {
        return Component.translatable("menu.title.beyonddimensions.net_interface_menu");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, Player player)
    {
        return new NetInterfaceBaseMenu(containerId, player.getInventory(), this);
    }

    @Override
    public int getTicksPerWork()
    {
        return 9;
    }
}

package com.wintercogs.beyonddimensions.common.block.entity;

import net.minecraftforge.common.capabilities.Capability;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.IStackHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.StackHandlerWrapperHelper;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.RestrictedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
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
import com.wintercogs.beyonddimensions.util.ResourceTransfer;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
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
                popStack();
            }
        }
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

    @Override
    protected @Nullable Object createHandler(Capability<?> type, @Nullable Direction side)
    {
        Identifier typeId = CapabilityHelper.typeOf(type);
        CommonHandler handler = typeId == null ? null : CapabilityHelper.CommonHandlerMap.get(typeId);
        StackHandler storage = storageFor(side);
        if (handler == null || storage == null)
            return null; // No matching handler, or this side is disabled.
        return handler.apply(storage, handler.isContextual() ? new CapCtx(level, getBlockPos(), this) : null);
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
        if (level == null) return;

        for (Direction dir : Direction.values())
        {
            // Send only to sides that allow output.
            if (!MachineSides.mode(this, dir).allowsOutput())
                continue;
            Multimap<Identifier, Object> handlers = ArrayListMultimap.create();
            new MachineNeighbor(level, worldPosition.relative(dir), dir.getOpposite()).collect(handlers);
            popStack(handlers);
        }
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
                            if (current.key() instanceof FluidStackKey fluid && !fluid.canRepresentInForge())
                                continue;
                            int slot = i;
                            // Deduct before sending: the recipient may also extract resources from this block while accepting them.
                            ResourceTransfer.move(current.key(), current.amount(),
                                    (key, n, simulate) -> stackHandler.extract(slot, n, simulate),
                                    (key, n) -> giveBack(stackHandler, slot, key, n),
                                    offer -> offer.amount() - stackHandlerWrapper.insert(offer.toStack(), true),
                                    taken -> stackHandlerWrapper.insert(taken.toStack(), false));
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
            ball.set(BDDataComponents.ISTACK_SLOTS.get(), dropList);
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

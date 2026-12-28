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
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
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

    // 槽位数在创建时按服务端配置确定
    private final int capacity = ServerConfigRuntime.interfaceCapacity;

    // 用来标记物品或者流体的槽位，只由UI控制
    private final StackHandler fakeStackHandler = new StackHandler(capacity)
    {
        // 只触发方块自身的保存，但是不向周围发信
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

    // 只许放入、只许取出的面各用一个视图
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

        // 无论接口是否工作，更新红石信号
        int empty = stackHandler.getBucket(EmptyStackKey.INSTANCE).map(StackHandler.SlotBucket::size).orElse(stackHandler.getSlots());
        int notEmpty = stackHandler.getSlots() - empty;

        int newRedstoneLevel = (int) (((float) notEmpty / stackHandler.getSlots()) * 15);
        if (redstoneLevel != newRedstoneLevel)
        {
            redstoneLevel = newRedstoneLevel;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }

        return super.shouldWork(); // 接口方块使用内部缓存进行弹出，因此不需要检测getNet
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
            // 尝试输出物品到周围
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
        // 面配置可能变了，相邻方块要重新取能力
        invalidateCapabilities();
    }

    // 按面限制：只许放入的面取不出，只许取出的面放不进，禁用的面没有能力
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
            return null; // 没有对应的处理器，或者这一面被禁用
        return handler.apply(storage, handler.isContextual() ? new CapCtx(level, getBlockPos(), this) : null);
    }

    public void transferToNet()
    {
        NetInterfaceAccess.transferToNet(getNet(), stackHandler, fakeStackHandler, capacity);
    }

    // 从网络中获取物品，然后转移到槽位
    public void transferFromNet()
    {
        NetInterfaceAccess.transferFromNet(getNet(), stackHandler, fakeStackHandler, capacity, getFuzzyMode());
    }

    public void popStack()
    {
        if (level == null) return;

        for (Direction dir : Direction.values())
        {
            // 只送往允许输出的面
            if (!MachineSides.mode(this, dir).allowsOutput())
                continue;
            BlockEntity neighbor = level.getBlockEntity(worldPosition.relative(dir));
            if (neighbor == null || neighbor instanceof NetedBlockEntity)
                continue;
            Multimap<Identifier, Object> handlers = ArrayListMultimap.create();
            CapabilityHelper.BlockCapabilityMap.forEach((typeId, cap) ->
                    neighbor.getCapability(cap, dir.getOpposite()).ifPresent(handler -> handlers.put(typeId, handler)));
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
                            int slot = i;
                            // 先扣除再送出：对方可能在收下的同时又从本方块取走资源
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
        if (level == null) return;

        List<KeyAmount> dropList = new ArrayList<>();
        for (KeyAmount stack : stackHandler.getStorage())
        {
            if (!stack.isEmpty())
            {
                // 如果内含物质球，直接弹出，防止NBT套娃
                if (stack.key() instanceof ItemStackKey itemStackKey)
                {
                    if (itemStackKey.getSource() instanceof MatterCompressionBall)
                        Block.popResource(level, getBlockPos(), itemStackKey.copyStackWithCount(stack.amount()));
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
            Block.popResource(level, getBlockPos(), ball);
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

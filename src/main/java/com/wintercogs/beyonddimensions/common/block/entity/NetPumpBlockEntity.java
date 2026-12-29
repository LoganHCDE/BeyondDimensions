package com.wintercogs.beyonddimensions.common.block.entity;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.IStackHandlerWrapper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.StackHandlerWrapperHelper;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.StackKeyRegistry;
import com.wintercogs.beyonddimensions.common.init.BDBlockEntities;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.init.BDMachineTypes;
import com.wintercogs.beyonddimensions.common.machine.MachineSides;
import com.wintercogs.beyonddimensions.common.machine.setting.FilterMode;
import com.wintercogs.beyonddimensions.common.machine.setting.FuzzyMode;
import com.wintercogs.beyonddimensions.common.menu.NetPumpMenu;
import com.wintercogs.beyonddimensions.util.NeighborCapabilityListener;
import com.wintercogs.beyonddimensions.util.ResourceTransfer;
import com.wintercogs.beyonddimensions.util.BDSaveData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public class NetPumpBlockEntity extends BaseMachineBlockEntity implements MenuProvider
{
    // Cache neighboring block capabilities.
    // Map typedId to stack handlers using a Multimap because one typedId can correspond to multiple handlers.
    private final Multimap<Identifier, Object> handlerCache = ArrayListMultimap.create();
    private boolean needsCapabilityUpdate = true;
    // The world only holds a weak reference; the block entity holds it.
    private @Nullable NeighborCapabilityListener neighborListener;
    private final Direction[] directions = Direction.values();

    private static final int capacity = 36;
    private final StackHandler filterSlots = new StackHandler(capacity)
    {
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }
    };

    private static final String FILTERS = "filters";

    @Override
    public MachineType machineType()
    {
        return BDMachineTypes.NET_PUMP.get();
    }

    public FilterMode filterMode()
    {
        return setting(BDMachineSettings.FILTER.get());
    }

    /**
     * The configuration card also copies the filter slots
     */
    @Override
    public void exportConfig(CompoundTag config, HolderLookup.Provider registries)
    {
        super.exportConfig(config, registries);
        config.put(FILTERS, filterSlots.serializeNBT(registries));
    }

    @Override
    public void applyConfig(CompoundTag config, HolderLookup.Provider registries)
    {
        super.applyConfig(config, registries);
        if (config.get(FILTERS) instanceof CompoundTag)
            filterSlots.deserializeNBT(registries, config.getCompoundOrEmpty(FILTERS));
        setChanged();
    }

    public NetPumpBlockEntity(BlockPos pos, BlockState blockState)
    {
        super(BDBlockEntities.NET_PUMP_BLOCK_ENTITY.get(), pos, blockState);
    }

    @Override
    public boolean shouldWork()
    {
        return super.shouldWork() && getNet() != null;
    }

    @Override
    public int getTicksPerWork()
    {
        return 10;
    }

    @Override
    public void workStart()
    {
        if (level == null || !needsCapabilityUpdate) return;

        needsCapabilityUpdate = false;
        handlerCache.clear();

        for (Direction dir : directions)
        {
            // Extract only from input sides.
            if (!MachineSides.mode(this, dir).allowsInput())
                continue;
            BlockPos targetPos = this.getBlockPos().relative(dir);
            BlockEntity neighbor = level.getBlockEntity(targetPos);
            if (!(neighbor instanceof NetedBlockEntity))
            {

                CapabilityHelper.BlockCapabilityMap.forEach(
                        (resourceLocation, cap) -> {
                            Object handler = level.getCapability(cap, targetPos, dir.getOpposite());
                            if (handler != null)
                            {
                                handlerCache.put(resourceLocation, handler);
                                // A strict block change can remove a composter or cauldron without invalidating its handler.
                                if (neighbor == null)
                                    needsCapabilityUpdate = true;
                            }
                        }
                );

            }
        }
    }

    @Override
    public void workContent()
    {
        handlerCache.forEach(
                (typeId, handler) -> {
                    Function handlerGetter = StackHandlerWrapperHelper.stackWrappers.get(typeId);

                    IStackHandlerWrapper stackHandlerWrapper = (IStackHandlerWrapper) handlerGetter.apply(handler);

                    for (int slot = 0; slot < stackHandlerWrapper.getSlots(); slot++)
                    {
                        Object stack = stackHandlerWrapper.getStackInSlot(slot);
                        IStackKey<?> typeKey = StackKeyRegistry.getType(typeId);
                        KeyAmount ka = typeKey.fromStackObject(stack);
                        if (ka != null && !ka.key().isEmpty() && matchesFilter(ka.key()))
                        {
                            DimensionsNet net = getNet();
                            if (net != null)
                            {
                                UnifiedStorage storage = net.getUnifiedStorage();
                                int index = slot;
                                // Simulate how much the neighbor can supply and the network can accept, then extract only what fits.
                                ResourceTransfer.move(ka.key(), ka.amount(),
                                        (key, n, simulate) -> new KeyAmount(key, stackHandlerWrapper.extract(index, n, simulate)),
                                        // Containers that only output cannot accept the return item, so drop it in place.
                                        (key, n) -> dropLeftover(key, stackHandlerWrapper.insert(index, new KeyAmount(key, n).toStack(), false)),
                                        offer -> offer.amount() - storage.insert(offer.key(), offer.amount(), true).amount(),
                                        taken -> storage.insert(taken.key(), taken.amount(), false).amount());
                            }
                        }
                    }
                }
        );
    }

    private boolean matchesFilter(IStackKey<?> otherStack)
    {
        boolean fuzzy = setting(BDMachineSettings.FILTER_FUZZY.get()) == FuzzyMode.ENABLE;
        return filterMode().passes(filterSlots.getStorage(), otherStack, fuzzy);
    }

    public void setNeedsCapabilityUpdate()
    {
        needsCapabilityUpdate = true;
    }

    @Override
    protected void onSettingsChanged()
    {
        super.onSettingsChanged();
        setNeedsCapabilityUpdate();
    }

    @Override
    public void invalidateCapabilities()
    {
        super.invalidateCapabilities();
        setNeedsCapabilityUpdate();
    }

    @Override
    protected void loadAdditional(@NotNull ValueInput input)
    {
        super.loadAdditional(input);
        filterSlots.deserializeNBT(input.lookup(), BDSaveData.storage(input, "filter_slots"));
    }

    @Override
    public void onLoad()
    {
        super.onLoad();
        setNeedsCapabilityUpdate();
        if (level instanceof ServerLevel serverLevel)
            neighborListener = NeighborCapabilityListener.register(serverLevel, this, this::setNeedsCapabilityUpdate);
    }

    @Override
    protected void saveAdditional(@NotNull ValueOutput output)
    {
        super.saveAdditional(output);
        output.store("filter_slots", CompoundTag.CODEC, filterSlots.serializeNBT(lookupProvider()));
    }

    @Override
    public @NotNull Component getDisplayName()
    {
        return Component.translatable("menu.title.beyonddimensions.pump_menu");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, @NotNull Player player)
    {
        return new NetPumpMenu(containerId, inventory, filterSlots, this);
    }
}

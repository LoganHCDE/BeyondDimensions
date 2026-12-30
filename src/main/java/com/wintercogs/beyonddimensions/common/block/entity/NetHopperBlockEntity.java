package com.wintercogs.beyonddimensions.common.block.entity;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDBlockEntities;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.init.BDMachineTypes;
import com.wintercogs.beyonddimensions.common.machine.setting.*;
import com.wintercogs.beyonddimensions.common.menu.NetHopperMenu;
import com.wintercogs.beyonddimensions.util.ItemStackHelper;
import com.wintercogs.beyonddimensions.util.BDSaveData;
import com.wintercogs.beyonddimensions.util.WorldPickup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class NetHopperBlockEntity extends BaseMachineBlockEntity implements MenuProvider
{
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
        return BDMachineTypes.NET_HOPPER.get();
    }

    public FilterMode filterMode()
    {
        return setting(BDMachineSettings.FILTER.get());
    }

    public HopperItemMode hopperItemMode()
    {
        return setting(BDMachineSettings.COLLECT_ITEMS.get());
    }

    public HopperFluidMode hopperFluidMode()
    {
        return setting(BDMachineSettings.COLLECT_FLUIDS.get());
    }

    public HopperNBTMode hopperNBTMode()
    {
        return setting(BDMachineSettings.COLLECT_COMPONENTS.get());
    }

    public HopperXpMode hopperXpMode()
    {
        return setting(BDMachineSettings.COLLECT_EXPERIENCE.get());
    }

    public HopperRangeMode hopperRangeMode()
    {
        return setting(BDMachineSettings.RANGE.get());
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

    private List<ItemEntity> itemEntities = new ArrayList<>();
    private List<ExperienceOrb> xpEntities = new ArrayList<>();


    public NetHopperBlockEntity(BlockPos pos, BlockState blockState)
    {
        super(BDBlockEntities.NET_HOPPER_BLOCK_ENTITY.get(), pos, blockState);
    }

    @Override
    public boolean shouldWork()
    {
        return super.shouldWork() && getNet() != null;
    }

    @Override
    public int getTicksPerWork()
    {
        return switch (hopperRangeMode())
        {
            case RADIUS_LOWEST -> 5;
            case RADIUS_LOW -> 10;
            case RADIUS_MID -> 20;
            case RADIUS_HIGH -> 60;
            case RADIUS_HIGHEST -> 100;
            case CHUNK_MODE -> 1200;
        };
    }

    @Override
    public void workStart()
    {
        AABB searchArea = WorldPickup.area(hopperRangeMode(), level, worldPosition);
        if (hopperItemMode() == HopperItemMode.ALLOW)
            refreshItemEntityCache(searchArea);
        if (hopperXpMode() == HopperXpMode.ALLOW)
            refreshXpEntityCache(searchArea);
    }

    @Override
    public void workContent()
    {
        UnifiedStorage storage = getNet().getUnifiedStorage(); // shouldWork already checked getNet for null.

        // Start collecting items.
        if (hopperItemMode() == HopperItemMode.ALLOW)
        {
            for (ItemEntity itemEntity : itemEntities)
            {
                if (!feeds(storage))
                    return;
                if (itemEntity != null && !itemEntity.isRemoved() && !itemEntity.getItem().isEmpty())
                {
                    ItemStack itemStack = itemEntity.getItem();
                    IStackKey<?> itemKey = new ItemStackKey(itemStack);
                    if (matchesFilter(itemKey))
                    {
                        if (storage.insert(itemKey, itemStack.getCount(), true).isEmpty()) // The item can be inserted.
                        {
                            WorldPickup.reserve(itemEntity);
                            int left = (int) storage.insert(itemKey, itemStack.getCount(), false).amount();
                            WorldPickup.release(itemEntity, itemStack, itemStack.copyWithCount(left));
                        }
                    }
                }
            }
        }

        // Start collecting drops.
        if (hopperXpMode() == HopperXpMode.ALLOW)
        {
            for (ExperienceOrb orb : xpEntities)
            {
                if (!feeds(storage))
                    return;
                WorldPickup.storeOrb(storage, orb);
            }
        }

        // Start extracting fluid.
        if (hopperFluidMode() == HopperFluidMode.ALLOW)
        {
            fluidCollect(storage, WorldPickup.area(hopperRangeMode(), level, worldPosition));
        }
    }

    // Storing something runs rules and listeners, and these may break this hopper or bind it to another network
    private boolean feeds(UnifiedStorage storage)
    {
        DimensionsNet net = isRemoved() ? null : getNet();
        return net != null && net.getUnifiedStorage() == storage;
    }

    // Update the dropped item list for the given search area.
    // After refresh, itemEntities contains item entities filtered according to whether NBT is accepted.
    private void refreshItemEntityCache(AABB searchArea)
    {
        this.itemEntities = level.getEntitiesOfClass(
                ItemEntity.class,
                searchArea,
                itemEntity -> {
                    if (WorldPickup.isDisplayOnly(itemEntity))
                        return false;
                    // NBT filtering
                    if (hopperNBTMode() == HopperNBTMode.DENY)
                    {
                        return !ItemStackHelper.hasExtraComponents(itemEntity.getItem());
                    }
                    else
                    {
                        return true;
                    }
                }
        );
    }

    private void refreshXpEntityCache(AABB searchArea)
    {
        this.xpEntities = this.level.getEntitiesOfClass(
                ExperienceOrb.class,
                searchArea,
                orb -> true // No filtering; get all experience orbs in the area.
        );
    }

    // Collect fluid in the area.
    private void fluidCollect(UnifiedStorage storage, AABB searchArea)
    {
        if (level == null || level.isClientSide())
        {
            return;
        }


        int minX = Mth.floor(searchArea.minX);
        int minY = Mth.floor(searchArea.minY);
        int minZ = Mth.floor(searchArea.minZ);
        int maxX = Mth.floor(searchArea.maxX) - 1;
        int maxY = Mth.floor(searchArea.maxY) - 1;
        int maxZ = Mth.floor(searchArea.maxZ) - 1;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = minX; x <= maxX; ++x)
        {
            for (int y = minY; y <= maxY; ++y)
            {
                for (int z = minZ; z <= maxZ; ++z)
                {
                    pos.set(x, y, z);

                    FluidState fluidState = level.getFluidState(pos);
                    if (fluidState.isEmpty()) continue;

                    // Calculate the extraction amount (mB).
                    int amount = fluidState.isSource()
                            ? FluidInstance.BUCKET_VOLUME
                            : 0;

                    // Fluid collection
                    if (!feeds(storage))
                        return;
                    FluidStackKey fluidKey = WorldPickup.fluidOf(fluidState);
                    if (matchesFilter(fluidKey))
                    {
                        if (storage.insert(fluidKey, amount, true).isEmpty() && WorldPickup.takeFluid(level, pos))
                            WorldPickup.storeTaken(storage, fluidKey, amount);
                    }
                }
            }
        }
    }

    private boolean matchesFilter(IStackKey<?> otherStack)
    {
        boolean fuzzy = setting(BDMachineSettings.FILTER_FUZZY.get()) == FuzzyMode.ENABLE;
        return filterMode().passes(filterSlots.getStorage(), otherStack, fuzzy);
    }

    @Override
    protected void loadAdditional(@NotNull ValueInput input)
    {
        super.loadAdditional(input);
        filterSlots.deserializeNBT(input.lookup(), BDSaveData.storage(input, "filter_slots"));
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
        return Component.translatable("menu.title.beyonddimensions.hopper_menu");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, @NotNull Player player)
    {
        return new NetHopperMenu(containerId, inventory, filterSlots, this);
    }
}

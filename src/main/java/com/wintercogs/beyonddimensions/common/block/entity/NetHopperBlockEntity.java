package com.wintercogs.beyonddimensions.common.block.entity;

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
import net.minecraft.core.SectionPos;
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
        AABB searchArea = getSearchArea();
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
                if (itemEntity != null && !itemEntity.isRemoved())
                {
                    ItemStack itemStack = itemEntity.getItem();
                    IStackKey<?> itemKey = new ItemStackKey(itemStack);
                    if (matchesFilter(itemKey))
                    {
                        if (storage.insert(itemKey, itemStack.getCount(), true).isEmpty()) // The item can be inserted.
                        {
                            itemEntity.discard();
                            // shouldWork already checked that net exists before workContent.
                            storage.insert(itemKey, itemStack.getCount(), false);
                        }
                    }
                }
            }
        }

        // Start collecting drops.
        if (hopperXpMode() == HopperXpMode.ALLOW)
        {
            for (ExperienceOrb orb : xpEntities)
                WorldPickup.storeOrb(storage, orb);
        }

        // Start extracting fluid.
        if (hopperFluidMode() == HopperFluidMode.ALLOW)
        {
            fluidCollect(getSearchArea());
        }
    }

    private AABB getSearchArea()
    {
        if (hopperRangeMode() != HopperRangeMode.CHUNK_MODE)
        {
            // Correct the radius.
            int radius = switch (hopperRangeMode())
            {
                case RADIUS_LOWEST -> 2;
                case RADIUS_LOW -> 3;
                case RADIUS_MID -> 5;
                case RADIUS_HIGH -> 7;
                case RADIUS_HIGHEST -> 10;
                default -> 1;
            };
            // Calculate the search area (AABB, axis-aligned bounding box).
            return new AABB(
                    worldPosition.getX() - radius,
                    worldPosition.getY() - radius,
                    worldPosition.getZ() - radius,
                    worldPosition.getX() + radius,
                    worldPosition.getY() + radius,
                    worldPosition.getZ() + radius
            );

        }
        else // Collect across the whole chunk.
        {
            // Get the current chunk coordinates.
            int chunkX = SectionPos.blockToSectionCoord(worldPosition.getX());
            int chunkZ = SectionPos.blockToSectionCoord(worldPosition.getZ());
            // Get the entire chunk area (16x16).
            int minX = chunkX << 4;       // Chunk minimum X = chunk coordinate * 16
            int maxX = minX + 15;         // Chunk maximum X = minimum X + 15
            int minZ = chunkZ << 4;       // Chunk minimum Z
            int maxZ = minZ + 15;         // Chunk maximum Z
            // Get the world's entire Y range.
            int minY = level.getMinY();
            int maxY = level.getMaxY() + 1;
            // Create the chunk bounding box.
            return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    // Update the dropped item list for the given search area.
    // After refresh, itemEntities contains item entities filtered according to whether NBT is accepted.
    private void refreshItemEntityCache(AABB searchArea)
    {
        this.itemEntities = level.getEntitiesOfClass(
                ItemEntity.class,
                searchArea,
                itemEntity -> {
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
    private void fluidCollect(AABB searchArea)
    {
        if (level == null || level.isClientSide())
        {
            return;
        }


        int minX = Mth.floor(searchArea.minX);
        int minY = Mth.floor(searchArea.minY);
        int minZ = Mth.floor(searchArea.minZ);
        int maxX = Mth.floor(searchArea.maxX);
        int maxY = Mth.floor(searchArea.maxY);
        int maxZ = Mth.floor(searchArea.maxZ);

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

                    FluidStack extracted = new FluidStack(fluidState.getType(), amount);

                    // Fluid collection
                    UnifiedStorage storage = getNet().getUnifiedStorage();
                    FluidStackKey fluidKey = new FluidStackKey(extracted);
                    if (matchesFilter(fluidKey))
                    {
                        if (storage.insert(fluidKey, extracted.getAmount(), true).isEmpty() && WorldPickup.takeFluid(level, pos))
                            storage.insert(fluidKey, extracted.getAmount(), false);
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

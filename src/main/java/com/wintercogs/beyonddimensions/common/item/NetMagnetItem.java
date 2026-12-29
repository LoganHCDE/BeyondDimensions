package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.init.BDMachineTypes;
import com.wintercogs.beyonddimensions.common.machine.setting.*;
import com.wintercogs.beyonddimensions.common.menu.NetMagnetMenu;
import com.wintercogs.beyonddimensions.util.ItemStackHelper;
import com.wintercogs.beyonddimensions.util.MenuOpener;
import com.wintercogs.beyonddimensions.util.WorldPickup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class NetMagnetItem extends BaseMachineItem
{
    public static final int FILTER_SLOTS = 36;
    // Exception: send flagged items to the other destination instead of the configured item destination.
    public static final int EXCEPTION_SLOTS = 9;
    public static final int capacity = FILTER_SLOTS + EXCEPTION_SLOTS;

    public NetMagnetItem(Properties properties)
    {
        super(properties.stacksTo(1));
    }

    @Override
    public @NotNull InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        super.use(level, player, usedHand);
        ItemStack itemstack = player.getItemInHand(usedHand);
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
        {
            return InteractionResult.FAIL;
        }

        if (!level.isClientSide())
        {
            MenuOpener.open(player, new SimpleMenuProvider((containerId, inv, ServerPlayer) ->
                            new NetMagnetMenu(containerId, inv, itemstack),
                            Component.translatable("menu.title.beyonddimensions.magnet_menu")),
                    buf -> buf.writeEnum(usedHand));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void checkComponents(ItemStack stack)
    {
        super.checkComponents(stack);
        ensureSlots(stack, capacity);
        List<KeyAmount> slots = stack.get(BDDataComponents.ISTACK_SLOTS);
        // Keep the original 36 filter flags on 0.7.30 magnets and add only exception slots; exception slots accept only items.
        boolean invalidException = slots.stream().skip(FILTER_SLOTS).limit(EXCEPTION_SLOTS)
                .anyMatch(entry -> !entry.key().isEmpty() && !(entry.key() instanceof ItemStackKey));
        if (slots.size() != capacity || invalidException)
        {
            List<KeyAmount> resized = new ArrayList<>(slots.subList(0, Math.min(slots.size(), capacity)));
            while (resized.size() < capacity)
                resized.add(new KeyAmount(ItemStackKey.EMPTY, 0));
            for (int i = FILTER_SLOTS; i < capacity; i++)
                if (!(resized.get(i).key() instanceof ItemStackKey))
                    resized.set(i, new KeyAmount(ItemStackKey.EMPTY, 0));
            stack.set(BDDataComponents.ISTACK_SLOTS, resized);
        }
    }

    @Override
    public MachineType machineType()
    {
        return BDMachineTypes.NET_MAGNET.get();
    }

    @Override
    public boolean shouldWork(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        return super.shouldWork(stack, level, entity, slot)
                && NetedItem.getNet(stack) != null;
    }

    @Override
    public void workContent(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        super.workContent(stack, level, entity, slot);

        FilterMode filterMode = settings(stack).get(BDMachineSettings.FILTER.get());
        // Filter and exception slots share this setting.
        boolean fuzzy = settings(stack).get(BDMachineSettings.FILTER_FUZZY.get()) == FuzzyMode.ENABLE;
        HopperItemMode hopperItemMode = settings(stack).get(BDMachineSettings.COLLECT_ITEMS.get());
        HopperXpMode hopperXpMode = settings(stack).get(BDMachineSettings.COLLECT_EXPERIENCE.get());
        HopperNBTMode hopperNBTMode = settings(stack).get(BDMachineSettings.COLLECT_COMPONENTS.get());
        HopperFluidMode hopperFluidMode = settings(stack).get(BDMachineSettings.COLLECT_FLUIDS.get());
        HopperRangeMode hopperRangeMode = settings(stack).get(BDMachineSettings.RANGE.get());
        List<KeyAmount> slots = stack.getOrDefault(BDDataComponents.ISTACK_SLOTS, List.of());
        List<KeyAmount> filterSlots = slots.subList(0, Math.min(FILTER_SLOTS, slots.size()));
        List<KeyAmount> exceptionSlots = slots.subList(Math.min(FILTER_SLOTS, slots.size()), Math.min(capacity, slots.size()));

        AABB searchArea = getSearchArea(hopperRangeMode, level, entity.getOnPos());

        List<ItemEntity> itemEntities = hopperItemMode == HopperItemMode.ALLOW ? refreshItemEntityCache(hopperNBTMode, level, searchArea) : new ArrayList<>();
        List<ExperienceOrb> xpEntities = hopperXpMode == HopperXpMode.ALLOW ? refreshXpEntityCache(level, searchArea) : new ArrayList<>();

        UnifiedStorage storage = NetedItem.getNet(stack).getUnifiedStorage();

        // Start collecting items.
        if (hopperItemMode == HopperItemMode.ALLOW)
        {
            PickupTarget target = settings(stack).get(BDMachineSettings.PICKUP_TARGET.get());
            Player player = entity instanceof Player p ? p : null;
            for (ItemEntity itemEntity : itemEntities)
            {
                if (itemEntity == null || itemEntity.isRemoved())
                    continue;
                ItemStackKey itemKey = new ItemStackKey(itemEntity.getItem());
                if (filterMode.passes(filterSlots, itemKey, fuzzy))
                {
                    // Swap network and inventory for exception items, retaining the only or first preference.
                    boolean exception = FilterMode.WHITE.passes(exceptionSlots, itemKey, fuzzy);
                    pickUp(itemEntity, storage, player, exception ? target.opposite() : target);
                }
            }
        }
        // Start collecting experience orbs.
        if (hopperXpMode == HopperXpMode.ALLOW)
        {
            for (ExperienceOrb orb : xpEntities)
                WorldPickup.storeOrb(storage, orb);
        }
        // Start extracting fluid.
        if (hopperFluidMode == HopperFluidMode.ALLOW)
        {
            fluidCollect(filterMode, filterSlots, fuzzy, storage, level, searchArea);
        }
    }

    /**
     * Collect drops according to the destination: send to one place only, or send leftovers from the first to the second; leave any excess on the ground.
     * Items can enter the inventory only when held by a player.
     */
    private static void pickUp(ItemEntity itemEntity, UnifiedStorage storage, @Nullable Player player, PickupTarget target)
    {
        ItemStack original = itemEntity.getItem();
        ItemStack left = original.copy();
        // The inventory accepts drops only after their pickup cooldown, so newly dropped items do not immediately return.
        boolean inventoryOpen = player != null && !itemEntity.hasPickUpDelay();
        switch (target)
        {
            case NETWORK_ONLY -> left = intoNetwork(storage, left);
            case NETWORK_FIRST ->
            {
                left = intoNetwork(storage, left);
                if (inventoryOpen)
                    left = intoInventory(player, left);
            }
            case INVENTORY_FIRST ->
            {
                // Wait for the pickup cooldown before collecting newly dropped items, or they would enter the network and could not be dropped.
                if (player != null && !inventoryOpen)
                    return;
                if (inventoryOpen)
                    left = intoInventory(player, left);
                left = intoNetwork(storage, left);
            }
            case INVENTORY_ONLY ->
            {
                if (!inventoryOpen)
                    return;
                left = intoInventory(player, left);
            }
        }

        int taken = original.getCount() - left.getCount();
        if (taken <= 0)
            return;
        ItemStack picked = original.copyWithCount(taken);
        if (left.isEmpty())
            itemEntity.discard();
        else
            itemEntity.setItem(left);
        if (player != null)
        {
            // Use the same events and statistics as vanilla item pickup.
            EventHooks.fireItemPickupPost(itemEntity, player, picked);
            player.awardStat(Stats.ITEM_PICKED_UP.get(picked.getItem()), taken);
            player.onItemPickup(itemEntity);
        }
    }

    // Insert into the player's inventory and return any excess.
    private static ItemStack intoInventory(Player player, ItemStack stack)
    {
        if (stack.isEmpty())
            return stack;
        try (Transaction tx = Transaction.openRoot())
        {
            int inserted = ResourceHandlerUtil.insertStacking(PlayerInventoryWrapper.of(player).getMainSlots(), ItemResource.of(stack), stack.getCount(), tx);
            tx.commit();
            return stack.copyWithCount(stack.getCount() - inserted);
        }
    }

    // Send to the network and return any excess.
    private static ItemStack intoNetwork(UnifiedStorage storage, ItemStack stack)
    {
        if (stack.isEmpty())
            return stack;
        long left = storage.insert(new ItemStackKey(stack), stack.getCount(), false).amount();
        return stack.copyWithCount((int) left);
    }

    @Override
    public int getTicksPerWork(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        HopperRangeMode hopperRangeMode = settings(stack).get(BDMachineSettings.RANGE.get());
        HopperFluidMode hopperFluidMode = settings(stack).get(BDMachineSettings.COLLECT_FLUIDS.get());
        if (hopperFluidMode == HopperFluidMode.ALLOW)
        {
            return switch (hopperRangeMode)
            {
                case RADIUS_LOWEST -> 0;
                case RADIUS_LOW -> 0;
                case RADIUS_MID -> 10;
                case RADIUS_HIGH -> 20;
                case RADIUS_HIGHEST -> 50;
                case CHUNK_MODE -> 1200;
            };
        }
        else
        {
            return switch (hopperRangeMode)
            {
                case RADIUS_LOWEST -> 0;
                case RADIUS_LOW -> 0;
                case RADIUS_MID -> 2;
                case RADIUS_HIGH -> 5;
                case RADIUS_HIGHEST -> 10;
                case CHUNK_MODE -> 1200;
            };
        }
    }

    private AABB getSearchArea(HopperRangeMode hopperRangeMode, Level level, Vec3i pos)
    {
        if (hopperRangeMode != HopperRangeMode.CHUNK_MODE)
        {
            // Correct the radius.
            int radius = switch (hopperRangeMode)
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
                    pos.getX() - radius,
                    pos.getY() - radius,
                    pos.getZ() - radius,
                    pos.getX() + radius,
                    pos.getY() + radius,
                    pos.getZ() + radius
            );

        }
        else // Collect across the whole chunk.
        {
            // Get the current chunk coordinates.
            int chunkX = SectionPos.blockToSectionCoord(pos.getX());
            int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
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
    private List<ItemEntity> refreshItemEntityCache(HopperNBTMode hopperNBTMode, Level level, AABB searchArea)
    {
        return level.getEntitiesOfClass(
                ItemEntity.class,
                searchArea,
                itemEntity -> {
                    // NBT filtering
                    if (hopperNBTMode == HopperNBTMode.DENY)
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

    private List<ExperienceOrb> refreshXpEntityCache(Level level, AABB searchArea)
    {
        return level.getEntitiesOfClass(
                ExperienceOrb.class,
                searchArea,
                orb -> true // No filtering; get all experience orbs in the area.
        );
    }

    // Collect fluid in the area.
    private void fluidCollect(FilterMode filterMode, List<KeyAmount> filterSlots, boolean fuzzy, UnifiedStorage storage, Level level, AABB searchArea)
    {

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

                    // Calculate extraction amount from the original data.
                    FluidState fluidState = level.getFluidState(pos);
                    if (fluidState.isEmpty()) continue;

                    // Calculate the extraction amount (mB).
                    int amount = fluidState.isSource()
                            ? FluidInstance.BUCKET_VOLUME
                            : 0;

                    // Normalize fluid to a 1mb copy before the actual interaction.
                    FluidStack extracted = new FluidStack(fluidState.getType(), 1);

                    // Interact with storage.
                    FluidStackKey fluidKey = new FluidStackKey(extracted);
                    if (filterMode.passes(filterSlots, fluidKey, fuzzy))
                    {
                        if (storage.insert(fluidKey, amount, true).isEmpty() && WorldPickup.takeFluid(level, pos))
                            storage.insert(fluidKey, amount, false);
                    }
                }
            }
        }
    }
}

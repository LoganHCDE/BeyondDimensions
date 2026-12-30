package com.wintercogs.beyonddimensions.common.item;

import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.fluids.FluidType;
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
import com.wintercogs.beyonddimensions.mixin.ItemEntityAccessor;
import com.wintercogs.beyonddimensions.util.ItemStackHelper;
import com.wintercogs.beyonddimensions.util.MenuOpener;
import com.wintercogs.beyonddimensions.util.WorldPickup;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fluids.FluidStack;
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
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
            return super.use(level, player, usedHand);
        ItemStack itemstack = player.getItemInHand(usedHand);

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
        List<KeyAmount> slots = stack.get(BDDataComponents.ISTACK_SLOTS.get());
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
            stack.set(BDDataComponents.ISTACK_SLOTS.get(), resized);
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
        return entity instanceof Player && super.shouldWork(stack, level, entity, slot)
                && NetedItem.getNet(stack) != null;
    }

    @Override
    public void workContent(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        if (!(entity instanceof Player player)) return;
        super.workContent(stack, level, entity, slot);

        FilterMode filterMode = settings(stack).get(BDMachineSettings.FILTER.get());
        // Filter and exception slots share this setting.
        boolean fuzzy = settings(stack).get(BDMachineSettings.FILTER_FUZZY.get()) == FuzzyMode.ENABLE;
        HopperItemMode hopperItemMode = settings(stack).get(BDMachineSettings.COLLECT_ITEMS.get());
        HopperXpMode hopperXpMode = settings(stack).get(BDMachineSettings.COLLECT_EXPERIENCE.get());
        HopperNBTMode hopperNBTMode = settings(stack).get(BDMachineSettings.COLLECT_COMPONENTS.get());
        HopperFluidMode hopperFluidMode = settings(stack).get(BDMachineSettings.COLLECT_FLUIDS.get());
        HopperRangeMode hopperRangeMode = settings(stack).get(BDMachineSettings.RANGE.get());
        List<KeyAmount> slots = stack.getOrDefault(BDDataComponents.ISTACK_SLOTS.get(), List.of());
        List<KeyAmount> filterSlots = slots.subList(0, Math.min(FILTER_SLOTS, slots.size()));
        List<KeyAmount> exceptionSlots = slots.subList(Math.min(FILTER_SLOTS, slots.size()), Math.min(capacity, slots.size()));

        AABB searchArea = WorldPickup.area(hopperRangeMode, level, entity.blockPosition());

        List<ItemEntity> itemEntities = hopperItemMode == HopperItemMode.ALLOW ? refreshItemEntityCache(hopperNBTMode, level, searchArea) : new ArrayList<>();
        List<ExperienceOrb> xpEntities = hopperXpMode == HopperXpMode.ALLOW ? refreshXpEntityCache(level, searchArea) : new ArrayList<>();

        UnifiedStorage storage = NetedItem.getNet(stack).getUnifiedStorage();

        // Start collecting items.
        if (hopperItemMode == HopperItemMode.ALLOW)
        {
            PickupTarget target = settings(stack).get(BDMachineSettings.PICKUP_TARGET.get());
            for (ItemEntity itemEntity : itemEntities)
            {
                if (itemEntity == null || itemEntity.isRemoved() || itemEntity.getItem().isEmpty())
                    continue;
                ItemStackKey itemKey = new ItemStackKey(itemEntity.getItem());
                if (filterMode.passes(filterSlots, itemKey, fuzzy))
                {
                    // Swap network and inventory for exception items, retaining the only or first preference.
                    boolean exception = FilterMode.WHITE.passes(exceptionSlots, itemKey, fuzzy);
                    pickUp(itemEntity, itemKey, storage, player, exception ? target.opposite() : target);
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
            fluidCollect(filterMode, filterSlots, fuzzy, storage, level, searchArea, player);
        }
    }

    /**
     * Collect drops according to the destination: send to one place only, or send leftovers from the first to the second; leave any excess on the ground.
     */
    private static void pickUp(ItemEntity itemEntity, ItemStackKey filteredItem, UnifiedStorage storage, Player player, PickupTarget target)
    {
        if (ForgeEventFactory.onItemPickup(itemEntity, player) != 0
                || itemEntity.isRemoved() || itemEntity.getItem().isEmpty() || WorldPickup.isDisplayOnly(itemEntity)
                || !ItemStack.isSameItemSameComponents(filteredItem.getReadOnlyStack(), itemEntity.getItem()))
            return;
        var owner = ((ItemEntityAccessor) itemEntity).beyonddimensions$getTarget();
        if (owner != null && !owner.equals(player.getUUID()))
            return;
        ItemStack original = itemEntity.getItem();
        ItemStack left = original.copy();
        // The inventory accepts drops only after their pickup cooldown, so newly dropped items do not immediately return.
        boolean inventoryOpen = !itemEntity.hasPickUpDelay();
        // Wait for the pickup cooldown before collecting newly dropped items, or they would enter the network and could not be dropped.
        if (!inventoryOpen && (target == PickupTarget.INVENTORY_ONLY || target == PickupTarget.INVENTORY_FIRST))
            return;
        // Leave a drop that fits nowhere untouched, or its item is sent to all nearby players on every run
        boolean fits = target != PickupTarget.INVENTORY_ONLY && storage.insert(filteredItem, original.getCount(), true).amount() < original.getCount()
                || inventoryOpen && target != PickupTarget.NETWORK_ONLY
                && (player.getInventory().getFreeSlot() >= 0 || player.getInventory().getSlotWithRemainingSpace(original) >= 0);
        if (!fits)
            return;
        WorldPickup.reserve(itemEntity);
        try
        {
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
                    if (inventoryOpen)
                        left = intoInventory(player, left);
                    left = intoNetwork(storage, left);
                }
                case INVENTORY_ONLY -> left = intoInventory(player, left);
            }
        }
        finally
        {
            // A transfer can fail, for example when another transfer is running
            if (!left.isEmpty())
                WorldPickup.release(itemEntity, original, left);
        }
        int taken = original.getCount() - left.getCount();
        if (taken <= 0)
            return;
        // Like vanilla, report the remaining stack before discarding a fully collected drop.
        try
        {
            ForgeEventFactory.firePlayerItemPickupEvent(player, itemEntity, original.copyWithCount(taken));
        }
        finally
        {
            if (left.isEmpty())
                WorldPickup.release(itemEntity, original, left);
        }
        player.awardStat(Stats.ITEM_PICKED_UP.get(original.getItem()), taken);
        player.onItemPickup(itemEntity);
    }

    // Insert into the player's inventory in the order of a vanilla pickup, with the off hand after the selected slot, and return any excess.
    private static ItemStack intoInventory(Player player, ItemStack stack)
    {
        if (stack.isEmpty())
            return stack;
        Inventory inventory = player.getInventory();
        InvWrapper slots = new InvWrapper(inventory);
        for (int slot : new int[]{inventory.getSelectedSlot(), Inventory.SLOT_OFFHAND})
        {
            if (ItemStack.isSameItemSameComponents(inventory.getItem(slot), stack))
                stack = slots.insertItem(slot, stack, false);
        }
        return ItemHandlerHelper.insertItemStacked(new PlayerMainInvWrapper(inventory), stack, false);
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

    // Update the dropped item list for the given search area.
    // After refresh, itemEntities contains item entities filtered according to whether NBT is accepted.
    private List<ItemEntity> refreshItemEntityCache(HopperNBTMode hopperNBTMode, Level level, AABB searchArea)
    {
        return level.getEntitiesOfClass(
                ItemEntity.class,
                searchArea,
                itemEntity -> {
                    if (WorldPickup.isDisplayOnly(itemEntity))
                        return false;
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
    private void fluidCollect(FilterMode filterMode, List<KeyAmount> filterSlots, boolean fuzzy, UnifiedStorage storage, Level level, AABB searchArea, Player player)
    {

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

                    // Calculate extraction amount from the original data.
                    FluidState fluidState = level.getFluidState(pos);
                    if (fluidState.isEmpty()) continue;
                    // As with a bucket, the holder must be allowed to change this block
                    if (!player.mayBuild() || !level.mayInteract(player, pos)) continue;

                    // Calculate the extraction amount (mB).
                    int amount = fluidState.isSource()
                            ? FluidType.BUCKET_VOLUME
                            : 0;

                    // Interact with storage.
                    FluidStackKey fluidKey = WorldPickup.fluidOf(fluidState);
                    if (filterMode.passes(filterSlots, fluidKey, fuzzy))
                    {
                        if (storage.insert(fluidKey, amount, true).isEmpty() && WorldPickup.takeFluid(level, pos))
                            WorldPickup.storeTaken(storage, fluidKey, amount);
                    }
                }
            }
        }
    }
}

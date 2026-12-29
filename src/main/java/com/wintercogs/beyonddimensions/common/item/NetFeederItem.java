package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.init.BDMachineTypes;
import com.wintercogs.beyonddimensions.common.machine.setting.FeederMode;
import com.wintercogs.beyonddimensions.common.machine.setting.FilterMode;
import com.wintercogs.beyonddimensions.common.menu.NetFeederMenu;
import com.wintercogs.beyonddimensions.util.MenuOpener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class NetFeederItem extends BaseMachineItem
{
    public static final int capacity = 36;

    public NetFeederItem(Properties properties)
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
                            new NetFeederMenu(containerId, inv, itemstack),
                            Component.translatable("menu.title.beyonddimensions.feeder_menu")),
                    buf -> buf.writeEnum(usedHand));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void checkComponents(ItemStack stack)
    {
        super.checkComponents(stack);
        ensureSlots(stack, capacity);
    }

    @Override
    public MachineType machineType()
    {
        return BDMachineTypes.NET_FEEDER.get();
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

        if (entity instanceof Player player) // Feed only players (other entities do not have FoodData, lol).
        {
            FeederMode feederMode = settings(stack).get(BDMachineSettings.FEEDING.get());
            List<KeyAmount> filterSlots = stack.getOrDefault(BDDataComponents.ISTACK_SLOTS.get(), new ArrayList<>());

            FoodData playerFoodState = player.getFoodData();

            // feederModeMatch checks hunger to decide whether to proceed.
            if (feederModeMatch(playerFoodState, feederMode))
            {
                UnifiedStorage storage = NetedItem.getNet(stack).getUnifiedStorage();

                // Find the first suitable food in filter slot order.
                ItemStackKey foodKey = null;
                search:
                for (KeyAmount filter : filterSlots)
                {
                    // Only check variants of the same type as the filter entry, supplied by the storage fuzzy matching index.
                    for (KeyAmount storedStack : storage.getFuzzyMatches(filter.key()))
                    {
                        if (storedStack.key() instanceof ItemStackKey itemStackKey
                                && suits(itemStackKey, player, playerFoodState, feederMode))
                        {
                            foodKey = itemStackKey;
                            break search;
                        }
                    }
                }

                if (foodKey != null)
                {
                    ItemStack foodStack = foodKey.copyStackWithCount(1);
                    // Eat only after extraction from the network succeeds.
                    if (!storage.extract(foodKey, 1, false, false).isEmpty())
                    {
                        // ItemStack supplies remainders such as bowls and bottles; the Item method of the same name does not handle them.
                        ItemStack remaining = ForgeEventFactory.onItemUseFinish(player, foodStack.copy(), 0, foodStack.finishUsingItem(level, player));
                        if (!remaining.isEmpty())
                        {
                            // Insert the remaining stack back.
                            KeyAmount remainingAgain = storage.insert(new ItemStackKey(remaining), remaining.getCount(), false);
                            if (!remainingAgain.isEmpty()) // Handle NBT changes to items that can exhaust the available storage types.
                            {
                                player.drop((ItemStack) remainingAgain.toStack(), false, net.minecraft.util.Prediction.SERVER_ONLY);
                            }
                        }
                    }
                }

            }
        }

    }

    private boolean feederModeMatch(FoodData playerFoodState, FeederMode feederMode)
    {
        return switch (feederMode)
        {
            case HUNGER_TO_EAT -> playerFoodState.getFoodLevel() <= 2;
            case NORMAL -> playerFoodState.getFoodLevel() <= 10;
            case SATURATION_KEEP -> playerFoodState.getSaturationLevel() <= 0;
            case CRAZY, NO_WASTE -> playerFoodState.getFoodLevel() < FoodConstants.MAX_FOOD;
        };
    }

    // Keep saturated requires saturation, other modes require hunger recovery; no-waste mode also requires the full amount to fit.
    private static boolean suits(ItemStackKey key, Player player, FoodData playerFoodState, FeederMode feederMode)
    {
        // Food without an edible component cannot be eaten and would keep occupying the selection.
        FoodProperties food = key.getReadOnlyStack().get(DataComponents.FOOD);
        if (food == null || !key.getReadOnlyStack().has(DataComponents.CONSUMABLE))
            return false;
        return switch (feederMode)
        {
            case SATURATION_KEEP -> food.saturation() > 0;
            case NO_WASTE ->
                    food.nutrition() > 0 && playerFoodState.getFoodLevel() + food.nutrition() <= FoodConstants.MAX_FOOD;
            default -> food.nutrition() > 0;
        };
    }

    private boolean matchesFilter(List<KeyAmount> filterSlots, IStackKey<?> otherStack)
    {
        switch (FilterMode.WHITE) // The feeder always uses an allowlist.
        {

            case BLACK ->
            {
                for (KeyAmount stack : filterSlots)
                {
                    if (stack.key().isSame(otherStack))
                        return false;
                }
                return true;
            }
            case WHITE ->
            {
                for (KeyAmount stack : filterSlots)
                {
                    if (stack.key().isSame(otherStack))
                        return true;
                }
                return false;
            }
            case IGNORE ->
            {
                return true;
            }

        }
        return false;
    }

    @Override
    public int getTicksPerWork(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        return 10;
    }
}

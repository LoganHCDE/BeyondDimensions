package com.wintercogs.beyonddimensions.util;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.SlotProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.Vec3;

import net.minecraftforge.event.ForgeEventFactory;

import java.util.Optional;

public class ItemStackHelper
{
    public static int getFuelBurnTime(ItemStack stack, RecipeType<?> recipeType, BlockEntity blockEntity, SlotProvider container)
    {
        return getFuelBurnTime(stack, recipeType, blockEntity, blockEntity.getBlockState().getBlock(), container);
    }

    /**
     * Query the burn duration of an item fuel in the given machine and container context.
     * Uses the same component resolution entry point as vanilla AbstractFurnaceBlockEntity.getBurnDuration,
     * supporting conditional fuels defined by data packs.
     *
     * @param stack fuel stack, retaining its actual count and components
     * @param recipeType machine recipe type, passed to the Forge fuel event as in the vanilla furnace
     * @param blockEntity machine providing block state, position, and server world
     * @param counterpart vanilla block corresponding to the machine
     * @param container slot view for the query; furnace provides 0 ingredient, 1 fuel, 2 output
     * @return burn duration in ticks; 0 on the client, with no world, empty stack, no fuel component, or no value provider
     */
    public static int getFuelBurnTime(ItemStack stack, RecipeType<?> recipeType, BlockEntity blockEntity, Block counterpart, SlotProvider container)
    {
        if (!(blockEntity.getLevel() instanceof ServerLevel serverLevel) || stack.isEmpty())
        {
            return 0;
        }
        LootContext context = fuelContext(serverLevel, stack, blockEntity, counterpart.defaultBlockState(), container);
        int burnTime = ResolvableInt.getFromItem(stack, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
        return ForgeEventFactory.getItemBurnTime(stack, burnTime, recipeType);
    }

    /**
     * Whether it can be used as fuel: it has a fuel component or another mod supplies a burn duration through the Forge fuel event.
     */
    public static boolean isFuel(ItemStack stack, RecipeType<?> recipeType)
    {
        return !stack.isEmpty() && (stack.has(DataComponents.COOKING_FUEL) || ForgeEventFactory.getItemBurnTime(stack, 0, recipeType) > 0);
    }

    /**
     * Query the fuel smelting speed multiplier. Vanilla data determines the double speed of blast furnaces and smokers by block,
     * so query using the corresponding vanilla block and allow data pack changes to apply.
     *
     * @param stack       fuel; energy and lava have no item, so pass an empty stack for the vanilla fuel default multiplier
     * @param counterpart vanilla block corresponding to the machine
     * @return multiplier, always greater than 0
     */
    public static float getFuelSpeed(ItemStack stack, BlockEntity blockEntity, Block counterpart, SlotProvider container)
    {
        if (!(blockEntity.getLevel() instanceof ServerLevel serverLevel))
        {
            return 1.0F;
        }
        LootContext context = fuelContext(serverLevel, stack, blockEntity, counterpart.defaultBlockState(), container);
        float speed = stack.isEmpty()
                ? ResolvableFloat.fromKey(ContextFloatProviders.COOKING_DEFAULT_SPEED_MULTIPLIER).get(context, 1.0F)
                : ResolvableFloat.getFromItem(stack, DataComponents.COOKING_FUEL, CookingFuel::speedMultiplier, context, 1.0F);
        return speed > 0.0F ? speed : 1.0F;
    }

    private static LootContext fuelContext(ServerLevel serverLevel, ItemStack stack, BlockEntity blockEntity, BlockState state, SlotProvider container)
    {
        return new LootContext.Builder(
                new LootParams.Builder(serverLevel)
                        .withParameter(LootContextParams.BLOCK_STATE, state)
                        .withParameter(LootContextParams.BLOCK_ENTITY, blockEntity)
                        .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(blockEntity.getBlockPos()))
                        .withParameter(LootContextParams.CONTAINER, container)
                        .create(LootContextParamSets.CONTAINER_PROCESS))
                .create(Optional.empty());
    }

    /**
     * Check whether this stack has modified components, meaning data beyond default components
     */
    public static boolean hasExtraComponents(ItemStack stack)
    {
        return !stack.getComponentsPatch().isEmpty();
    }
}

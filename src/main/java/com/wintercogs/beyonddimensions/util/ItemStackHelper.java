package com.wintercogs.beyonddimensions.util;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.SlotProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CookingFuel;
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
import net.neoforged.neoforge.common.loot.NeoForgeLootContextParams;

import java.util.Optional;

public class ItemStackHelper
{
    public static int getFuelBurnTime(ItemStack stack, BlockEntity blockEntity, SlotProvider container)
    {
        return getFuelBurnTime(stack, blockEntity, blockEntity.getBlockState().getBlock(), container);
    }

    /**
     * Query an item fuel burn duration in the specified machine and container context.
     * Uses the same component resolution entry point as vanilla AbstractFurnaceBlockEntity.getBurnDuration,
     * supporting data pack conditional fuels and NeoForge QUERIED_STACK parameters.
     *
     * @param stack       fuel stack, retaining its actual count and components
     * @param blockEntity machine providing block state, position and server world
     * @param counterpart vanilla block corresponding to the machine
     * @param container   slot view for the query; furnace slots are 0 ingredient, 1 fuel and 2 output
     * @return burn duration in ticks, or 0 on the client, without a world, for an empty stack, missing fuel component or missing value provider
     */
    public static int getFuelBurnTime(ItemStack stack, BlockEntity blockEntity, Block counterpart, SlotProvider container)
    {
        if (!(blockEntity.getLevel() instanceof ServerLevel serverLevel) || stack.isEmpty())
        {
            return 0;
        }
        LootContext context = fuelContext(serverLevel, stack, blockEntity, counterpart.defaultBlockState(), container);
        return ResolvableInt.getFromItem(stack, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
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
                        .withOptionalParameter(NeoForgeLootContextParams.QUERIED_STACK, stack)
                        .create(LootContextParamSets.CONTAINER_PROCESS))
                .create(Optional.empty());
    }

    /**
     * Check whether this stack has modified components, meaning data beyond default components
     */
    public static boolean hasExtraComponents(ItemStack stack)
    {
        DataComponentMap comps = stack.getComponents();

        if (comps instanceof PatchedDataComponentMap patched)
        {
            return !patched.isPatchEmpty();
        }
        return false;
    }
}

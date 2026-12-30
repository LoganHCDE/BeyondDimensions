package com.wintercogs.beyonddimensions.common.block.entity;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.common.init.BDBlockEntities;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetTerminalMenu;
import com.wintercogs.beyonddimensions.util.BDSaveData;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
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

import java.util.List;

public class NetTerminalBlockEntity extends NetedBlockEntity implements MenuProvider
{
    private static final String CRAFT_ITEMS_VERSION = "craft_items_version";

    // Return crafting grid items stored in a terminal by older versions when the terminal is opened or removed.
    private final NonNullList<ItemStack> craftItems = NonNullList.withSize(9, ItemStack.EMPTY);

    public NetTerminalBlockEntity(BlockPos pos, BlockState blockState)
    {
        super(BDBlockEntities.NET_TERMINAL_BLOCK_ENTITY.get(), pos, blockState);
    }

    @Override
    public @NotNull Component getDisplayName()
    {
        return Component.translatable("menu.title.beyonddimensions.dimensionnetmenu");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, @NotNull Player player)
    {
        DimensionsNet net = getNet();
        if (net != null)
        {
            // Take each stack out of the grid first: a storage rule may open or break this terminal while the stack is moving.
            for (int i = 0; i < craftItems.size() && !player.isSpectator(); i++)
            {
                ItemStack stack = craftItems.set(i, ItemStack.EMPTY);
                if (stack.isEmpty())
                    continue;
                setChanged();
                DimensionsNetTerminalMenu.returnLegacyCraftItems(player, net.getUnifiedStorage(), List.of(stack));
            }
            return new DimensionsNetTerminalMenu(containerId, inventory, net.getUnifiedStorage(), null, this.getBlockPos());
        }
        return null;
    }

    @Override
    protected void loadAdditional(@NotNull ValueInput input)
    {
        super.loadAdditional(input);
        int i = 0;
        List<ItemStack> saved = BDSaveData.stacks(input, "craft_items", input.getIntOr(CRAFT_ITEMS_VERSION, LegacyItemData.VERSION_26_1_2));
        // The key in 1.21.1 is CraftItems.
        if (saved.isEmpty())
            saved = BDSaveData.stacks(input, "CraftItems", LegacyItemData.VERSION_1_21_1);
        for (ItemStack stack : saved)
        {
            if (i >= craftItems.size())
            {
                break;
            }
            craftItems.set(i, stack);
            i++;
        }
        for (; i < craftItems.size(); i++)
        {
            craftItems.set(i, ItemStack.EMPTY);
        }
    }

    @Override
    protected void saveAdditional(@NotNull ValueOutput output)
    {
        super.saveAdditional(output);
        if (craftItems.stream().allMatch(ItemStack::isEmpty))
            return;
        ValueOutput.TypedOutputList<ItemStack> list = output.list("craft_items", BDSaveData.STACK_OR_ERROR);
        output.putInt(CRAFT_ITEMS_VERSION, LegacyItemData.currentVersion());
        for (ItemStack stack : craftItems)
        {
            list.add(stack);
        }
    }

    public void dropContent()
    {
        Containers.dropContents(level, worldPosition, craftItems);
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
}

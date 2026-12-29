package com.wintercogs.beyonddimensions.integration.module.jei.transfer;

import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Fill a type of JEI recipe into a workstation on the storage screen, such as a stonecutting recipe into the stonecutter. Register for each storage and terminal menu.
 *
 * @param <C> storage menu type
 * @param <R> recipe type
 */
public class WorkbenchRecipeTransferHandler<C extends DimensionsNetMenu, R> implements IRecipeTransferHandler<C, R>
{
    private final Class<C> containerClass;
    private final Supplier<MenuType<C>> menuType;
    private final IRecipeType<R> recipeType;
    private final Identifier workbench;
    private final Function<R, @Nullable Identifier> recipeId;

    /**
     * @param recipeId recipe ID when the workstation uses it to select a recipe, such as the stonecutter; return null if unnecessary
     */
    public WorkbenchRecipeTransferHandler(Class<C> containerClass, Supplier<MenuType<C>> menuType, IRecipeType<R> recipeType,
                                          Identifier workbench, Function<R, @Nullable Identifier> recipeId)
    {
        this.containerClass = containerClass;
        this.menuType = menuType;
        this.recipeType = recipeType;
        this.workbench = workbench;
        this.recipeId = recipeId;
    }

    @Override
    public Class<? extends C> getContainerClass()
    {
        return containerClass;
    }

    @Override
    public Optional<MenuType<C>> getMenuType()
    {
        return Optional.of(menuType.get());
    }

    @Override
    public IRecipeType<R> getRecipeType()
    {
        return recipeType;
    }

    @Override
    public @Nullable IRecipeTransferError transferRecipe(IRecipeTransferContext<R, C> context, boolean doTransfer)
    {
        return TransferHelper.transferRecipe(context.getContainer(), workbench, context.getRecipeSlots(), context.isMaxTransfer(), doTransfer,
                false, recipeId.apply(context.getRecipe()));
    }
}

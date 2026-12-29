package com.wintercogs.beyonddimensions.integration.module.jei;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchTypes;
import com.wintercogs.beyonddimensions.client.ui.base.BdInventoryScreen;
import com.wintercogs.beyonddimensions.common.init.BDMenus;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetTerminalMenu;
import com.wintercogs.beyonddimensions.integration.ModPresence;
import com.wintercogs.beyonddimensions.integration.OtherModIds;
import com.wintercogs.beyonddimensions.integration.module.jei.handler.ComposeJeiScreenHandler;
import com.wintercogs.beyonddimensions.integration.module.jei.transfer.MenuUniversalRecipeTransfer;
import com.wintercogs.beyonddimensions.integration.module.jei.transfer.TerminalUniversalRecipeTransfer;
import com.wintercogs.beyonddimensions.integration.module.jei.transfer.WorkbenchRecipeTransferHandler;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.function.Supplier;

@JeiPlugin
public class BDJEIPlugin implements IModPlugin
{
    public static IJeiRuntime jeiRuntime;

    @Override
    public @NotNull Identifier getPluginUid()
    {
        return BeyondDimensions.makeId("jei_plugin");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration)
    {
        if (!ModPresence.isLoaded(OtherModIds.JEI))
        {
            return;
        }
        // Fill crafting, stonecutting, smithing and anvil recipes into their workstations; generic transfer fills other recipes into the crafting grid
        registerWorkbenches(registration, DimensionsNetMenu.class, BDMenus.Dimensions_Net_Menu);
        registerWorkbenches(registration, DimensionsNetTerminalMenu.class, BDMenus.Dimensions_Net_Terminal_Menu);
        registration.addUniversalRecipeTransferHandler(new MenuUniversalRecipeTransfer());
        registration.addUniversalRecipeTransferHandler(new TerminalUniversalRecipeTransfer());
    }

    // JEI finds transfers by concrete menu type, so register one for each storage menu
    private static <C extends DimensionsNetMenu> void registerWorkbenches(IRecipeTransferRegistration registration, Class<C> menu,
                                                                          Supplier<MenuType<C>> type)
    {
        registration.addRecipeTransferHandler(new WorkbenchRecipeTransferHandler<>(menu, type, RecipeTypes.CRAFTING,
                StorageWorkbenchTypes.CRAFTING, recipe -> null), RecipeTypes.CRAFTING);
        registration.addRecipeTransferHandler(new WorkbenchRecipeTransferHandler<>(menu, type, RecipeTypes.STONECUTTING,
                StorageWorkbenchTypes.STONECUTTER, recipe -> recipe.id().identifier()), RecipeTypes.STONECUTTING);
        registration.addRecipeTransferHandler(new WorkbenchRecipeTransferHandler<>(menu, type, RecipeTypes.SMITHING,
                StorageWorkbenchTypes.SMITHING, recipe -> null), RecipeTypes.SMITHING);
        registration.addRecipeTransferHandler(new WorkbenchRecipeTransferHandler<>(menu, type, RecipeTypes.ANVIL,
                StorageWorkbenchTypes.ANVIL, recipe -> null), RecipeTypes.ANVIL);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration)
    {
        if (!ModPresence.isLoaded(OtherModIds.JEI))
        {
            return;
        }
        registration.addGhostIngredientHandler(BdInventoryScreen.class, new NetInterfaceGhostHandler<>());
        registration.addGuiScreenHandler(BdInventoryScreen.class, new ComposeJeiScreenHandler<>());
    }

    @Override
    public void onRuntimeAvailable(@NotNull IJeiRuntime jeiRuntime)
    {
        if (!ModPresence.isLoaded(OtherModIds.JEI))
        {
            return;
        }
        BDJEIPlugin.jeiRuntime = jeiRuntime;
    }

    @Override
    public void onRuntimeUnavailable()
    {
        BDJEIPlugin.jeiRuntime = null;
    }

    public static Optional<IJeiRuntime> runtime()
    {
        return Optional.ofNullable(BDJEIPlugin.jeiRuntime);
    }
}

package com.wintercogs.beyonddimensions.api.menu.widget;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A widget that can be filled with ingredients from a recipe viewer. BD's JEI and EMI plugins use it for crafting tables, anvils, smithing tables and stonecutters.
 * Addon plugins can use {@code BDMenuCommands#recipe} to ask the server to fill their own workstations.
 */
public interface RecipeFillWidget
{
    /**
     * Input slots to fill, in ingredient order; the recipe viewer counts existing items in these slots as available ingredients
     */
    List<Slot> inputSlots();

    /**
     * Fill on the server: clear existing items in the configured return direction, then take each slot's ingredients from inventory first, then storage.
     * Requests come from the client, so implementations must validate them first.
     *
     * @param keys     ingredients for each input slot, in slot order
     * @param amounts  amount to put in each input slot
     * @param compress whether to pack excess ingredients into matter compression orbs; ignored if unsupported
     * @param recipe   recipe ID, for example for selecting a stonecutter recipe; null if absent
     */
    boolean fillRecipe(List<IStackKey<?>> keys, List<Long> amounts, boolean compress, @Nullable Identifier recipe);
}

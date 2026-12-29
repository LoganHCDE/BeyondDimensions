package com.wintercogs.beyonddimensions.integration.module.curios;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

import java.util.List;
import java.util.function.Predicate;

/**
 * Read the curios worn by a player. Check ModPresence for Curios before calling; this class cannot load without it.
 */
public final class CuriosAccess
{
    private CuriosAccess()
    {
    }

    public static @Nullable ItemStack findFirst(Player player, Predicate<ItemStack> filter)
    {
        return CuriosApi.getCuriosInventory(player)
                .flatMap(handler -> handler.findFirstCurio(filter))
                .map(SlotResult::stack)
                .orElse(null);
    }

    public static List<ItemStack> findAll(Player player, Predicate<ItemStack> filter)
    {
        return CuriosApi.getCuriosInventory(player)
                .map(handler -> handler.findCurios(filter).stream().map(SlotResult::stack).toList())
                .orElse(List.of());
    }
}

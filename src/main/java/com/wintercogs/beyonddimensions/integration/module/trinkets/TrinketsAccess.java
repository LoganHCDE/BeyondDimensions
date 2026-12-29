package com.wintercogs.beyonddimensions.integration.module.trinkets;

import eu.pb4.trinkets.api.TrinketAttachment;
import eu.pb4.trinkets.api.TrinketSlotAccess;
import eu.pb4.trinkets.api.TrinketsApi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * 读取玩家佩戴的饰品。调用前先用 ModPresence 确认 Trinkets 已安装，没有安装时不能加载这个类
 */
public final class TrinketsAccess
{
    private TrinketsAccess()
    {
    }

    public static @Nullable ItemStack findFirst(Player player, Predicate<ItemStack> filter)
    {
        TrinketAttachment trinkets = TrinketsApi.getAttachment(player);
        return trinkets == null ? null : trinkets.findFirst(filter).map(TrinketSlotAccess::get).orElse(null);
    }

    public static List<ItemStack> findAll(Player player, Predicate<ItemStack> filter)
    {
        TrinketAttachment trinkets = TrinketsApi.getAttachment(player);
        return trinkets == null ? List.of() : trinkets.equipped(filter, false).stream().map(TrinketSlotAccess::get).toList();
    }
}

package com.wintercogs.beyonddimensions.util;

import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

public class RegistryUtil
{
    // Encapsulate the deprecated code in a wrapper for easier changes later
    public static Holder<Item> holderOf(Item item)
    {
        return item.builtInRegistryHolder();
    }

    public static Holder<Fluid> holderOf(Fluid fluid)
    {
        return fluid.builtInRegistryHolder();
    }
}

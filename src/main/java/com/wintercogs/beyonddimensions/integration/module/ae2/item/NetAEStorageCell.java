package com.wintercogs.beyonddimensions.integration.module.ae2.item;

import com.wintercogs.beyonddimensions.common.item.NetedItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public class NetAEStorageCell extends NetedItem
{
    public NetAEStorageCell(Properties properties)
    {
        super(properties.stacksTo(1));
    }

    @Override
    public @NotNull InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
            return super.use(level, player, usedHand);
        return InteractionResult.PASS;
    }
}

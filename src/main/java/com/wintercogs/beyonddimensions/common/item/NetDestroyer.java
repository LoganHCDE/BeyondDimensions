package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

public class NetDestroyer extends NetedItem
{
    public NetDestroyer(Properties properties)
    {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity)
    {
        return 100; // 5 seconds
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack)
    {
        return ItemUseAnimation.BOW;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
            return super.use(level, player, usedHand);
        // Start using.
        player.startUsingItem(usedHand);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity livingEntity)
    {
        super.finishUsingItem(stack, level, livingEntity);

        if (!(livingEntity instanceof Player player)) return stack;

        if (!level.isClientSide())
        {
            if (stack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1) >= 0)
            {
                DimensionsNet itemNet = DimensionsNet.getNetFromId(stack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1));
                if (itemNet != null)
                {
                    DimensionsNet playerNet = DimensionsNet.getPrimaryNetFromPlayer(player);
                    // Only the network owner can delete their own network.
                    if (playerNet != null && playerNet.getId() == itemNet.getId() && playerNet.isOwner(player))
                    {
                        playerNet.destroySelf();
                        if (!playerNet.deleted) return stack;
                        stack.consume(1, player);
                        player.sendSystemMessage(Component.translatable("msg.beyonddimensions.item_net_destroyed"));
                    }
                    else if (itemNet.isOwner(player))
                    {
                        player.sendSystemMessage(Component.translatable("msg.beyonddimensions.select_network_first", itemNet.getId()));
                    }
                    else
                    {
                        player.sendSystemMessage(Component.translatable("msg.beyonddimensions.cant_delete_net"));
                    }
                }
                else
                {
                    player.sendSystemMessage(Component.translatable("msg.beyonddimensions.error_item_net"));
                }
            }
            else
            {
                player.sendSystemMessage(Component.translatable("msg.beyonddimensions.item_need_bound"));
            }
        }
        return stack;
    }

    @Override
    protected boolean validToReWrite(DimensionsNet net, Player player)
    {
        return net.isOwner(player);
    }
}

package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.util.NetMessages;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

// Network Gifter
public class NetGifter extends NetedItem
{

    public NetGifter(Properties properties)
    {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
            return super.use(level, player, usedHand);
        ItemStack itemstack = player.getItemInHand(usedHand);

        if (!level.isClientSide())
        {

            if (itemstack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1) >= 0)
            {
                DimensionsNet itemNet = DimensionsNet.getNetFromId(itemstack.getOrDefault(BDDataComponents.NET_ID_DATA.get(), -1));
                // Only the owner may give a network away, so a gifter bound by a former owner no longer works
                if (itemNet != null && binderHasRight(itemstack, itemNet::isOwner))
                {
                    DimensionsNet playerNet = DimensionsNet.getPrimaryNetFromPlayer(player);
                    // Only the network owner can merge another player's network.
                    if (playerNet != null && playerNet.getId() != itemNet.getId() && playerNet.isOwner(player))
                    {
                        if (!playerNet.canMerge(itemNet))
                        {
                            player.sendSystemMessage(Component.translatable("msg.beyonddimensions.merge_too_large"));
                            return InteractionResult.SUCCESS;
                        }
                        int id = itemNet.getId();
                        playerNet.mergeOtherNet(itemNet);
                        itemstack.consume(1, player);
                        player.sendSystemMessage(Component.translatable("msg.beyonddimensions.net_gift_done", id));
                    }
                    else if (DimensionsNet.getAllNetFromPlayer(player).isEmpty())
                        player.sendSystemMessage(NetMessages.noPrimaryNetwork(player));
                    else if (playerNet == null || playerNet == itemNet)
                        player.sendSystemMessage(Component.translatable("msg.beyonddimensions.same_network"));
                    else
                        player.sendSystemMessage(Component.translatable("msg.beyonddimensions.cant_merge_net"));
                }
                else
                    player.sendSystemMessage(Component.translatable("msg.beyonddimensions.error_item_net"));
            }
            else
            {
                player.sendSystemMessage(Component.translatable("msg.beyonddimensions.item_need_bound"));
            }

        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onBound(ItemStack stack, Player player)
    {
        rememberBinder(stack, player);
    }

    @Override
    protected boolean validToReWrite(DimensionsNet net, Player player)
    {
        return net.isOwner(player);
    }
}

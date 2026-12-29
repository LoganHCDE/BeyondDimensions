package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class NetManagerInviter extends NetedItem implements IAddNetMemberHandler
{
    public NetManagerInviter(Properties properties)
    {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
            return super.use(level, player, usedHand);
        ItemStack itemstack = player.getItemInHand(usedHand);
        if (!level.isClientSide())
        {
            if (DimensionsNet.getPrimaryNetFromPlayer(player) == null)
            {
                DimensionsNet net = NetedItem.getNet(itemstack);
                if (net == null)
                {
                    player.sendSystemMessage(missingNetworkMessage(itemstack));
                }
                else if (!binderHasRight(itemstack, net::isOwner))
                {
                    player.sendSystemMessage(Component.translatable("msg.beyonddimensions.no_right_to_bound_item"));
                }
                else
                {
                    boolean flag = AddPlayerToNet(net, player);
                    if (flag)
                    {
                        itemstack.consume(1, player);
                    }
                }
            }
            else
            {
                player.sendSystemMessage(Component.translatable("msg.beyonddimensions.already_has_network"));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean validToReWrite(DimensionsNet net, Player player)
    {
        return net.isOwner(player);
    }

    @Override
    protected void onBound(ItemStack stack, Player player)
    {
        rememberBinder(stack, player);
    }

    @Override
    public boolean AddPlayerToNet(DimensionsNet net, Player player)
    {
        if (net != null)
        {
            // Someone who already has this role only gets the network back as the primary one and keeps the item
            boolean changed = !net.isManager(player);
            net.addManager(player.getUUID());
            DimensionsNet.setPrimaryNetForPlayer(player, net);
            return changed;
        }

        return false;
    }
}

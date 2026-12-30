package com.wintercogs.beyonddimensions.common.item;


import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.client.init.BDShortKeys;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public class NetCreater extends Item
{

    public NetCreater(Properties properties)
    {
        super(properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack,
                                @NotNull TooltipContext context,
                                @NotNull TooltipDisplay tooltipDisplay,
                                @NotNull Consumer<Component> tooltipAdder,
                                @NotNull TooltipFlag flag)
    {
        super.appendHoverText(stack, context, tooltipDisplay, tooltipAdder, flag);
        Component key = FMLEnvironment.dist == Dist.CLIENT
                ? BDShortKeys.OPEN_GUI_KEY.getTranslatedKeyMessage()
                : Component.translatable("key.beyonddimensions.open_gui");
        tooltipAdder.accept(Component.translatable("tooltip.beyonddimensions.network_open_key", key)
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        ItemStack itemstack = player.getItemInHand(usedHand);
        if (usedHand != InteractionHand.MAIN_HAND)
        {
            return InteractionResult.FAIL;
        }

        if (!level.isClientSide())
        {
            DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
            if (net != null)
            {
                player.sendSystemMessage(Component.translatable("msg.beyonddimensions.already_has_network"));
                return InteractionResult.FAIL;
            }

            DimensionsNet newNet = DimensionsNet.createNewNetForPlayer(player, Long.MAX_VALUE, Integer.MAX_VALUE);

            itemstack.consume(1, player);

            // Add after successfully creating the network.
            level.playSound(null,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    SoundEvents.BEACON_ACTIVATE, // Beacon sound
                    SoundSource.PLAYERS,
                    0.8F,
                    1.0F);
            // Send a text message.
            player.sendSystemMessage(Component.translatable("msg.beyonddimensions.network_created"));

            // Add some Space-Time Fragments to the new network.
            if (newNet != null)
            {
                ItemStack timeCrystal = new ItemStack(BDItems.SHATTERED_SPACE_TIME_CRYSTALLIZATION.get());
                newNet.getUnifiedStorage().insert(new ItemStackKey(timeCrystal), 64, false);
                NetSaves.onNetUsed(player);
            }
        }

        return InteractionResult.SUCCESS;
    }

}

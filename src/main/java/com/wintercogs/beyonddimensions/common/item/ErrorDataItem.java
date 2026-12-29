package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.storage.key.ErrorData;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

/**
 * Error Data: resources that cannot be parsed from a save are wrapped unchanged in {@link com.wintercogs.beyonddimensions.common.init.BDDataComponents#ERROR_DATA};
 * see {@link ErrorData}
 */
public class ErrorDataItem extends Item
{
    public ErrorDataItem(Properties properties)
    {
        // The largest stack an item can have, so a wrapped stack keeps its whole count
        super(properties.stacksTo(99));
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context, @NotNull TooltipDisplay tooltipDisplay, @NotNull Consumer<Component> tooltipAdder, @NotNull TooltipFlag flag)
    {
        super.appendHoverText(stack, context, tooltipDisplay, tooltipAdder, flag);
        tooltipAdder.accept(Component.translatable("tooltip.beyonddimensions.error_data").withStyle(ChatFormatting.GRAY));
        Tag raw = ErrorData.raw(stack);
        if (raw != null)
        {
            String type = ErrorData.type(raw);
            String source = ErrorData.source(raw);
            if (type != null)
                tooltipAdder.accept(Component.translatable("tooltip.beyonddimensions.error_data.type", type).withStyle(ChatFormatting.DARK_GRAY));
            if (source != null)
                tooltipAdder.accept(Component.translatable("tooltip.beyonddimensions.error_data.content", source).withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltipAdder.accept(Component.translatable("tooltip.beyonddimensions.error_data.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}

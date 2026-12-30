package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SlotWidget.class)
abstract class SlotWidgetMixin
{
    // Vanilla converts the resource to an ItemStack, losing non-items and counts above Integer.MAX_VALUE.
    @Inject(method = "createNarrationContents", at = @At("HEAD"), cancellable = true)
    private void beyonddimensions$narrateResource(CallbackInfoReturnable<Component> ci)
    {
        if (!(((SlotWidget) (Object) this).slot() instanceof AbstractStackTypedSlot slot)) return;
        var resource = slot.getStack();
        var key = resource.key();
        if (key.isEmpty()) return;
        if (slot.isFake())
            ci.setReturnValue(key.getRender().getDisplayName(key));
        else if (key instanceof ItemStackKey item)
        {
            if (resource.amount() != 1)
                ci.setReturnValue(Component.translatable("narration.count_and_item", resource.amount(), item.getReadOnlyStack().getHoverName()));
        }
        else
        {
            var client = Minecraft.getInstance();
            var lines = key.getRender().getTooltipLines(key, resource.amount(), Item.TooltipContext.of(client.level), client.player, TooltipFlag.NORMAL);
            ci.setReturnValue(ComponentUtils.formatList(lines, Component.literal(", ")));
        }
    }
}

package com.wintercogs.beyonddimensions.integration.module.jade;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix3x2fStack;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.IDisplayHelper;

/**
 * A resource in a Jade tooltip: its renderer draws the icon and amount, as in storage screen slots
 */
final class ResourceElement extends Element
{
    private static final int SIZE = 18;
    private static final int SMALL_WIDTH = 10;
    private static final int SMALL_HEIGHT = 9;

    private final KeyAmount stack;
    private final boolean small;

    private ResourceElement(KeyAmount stack, boolean small)
    {
        this.stack = stack;
        this.small = small;
        this.width = small ? SMALL_WIDTH : SIZE;
        this.height = small ? SMALL_HEIGHT : SIZE;
    }

    static Element of(KeyAmount stack)
    {
        return new ResourceElement(stack, false);
    }

    /**
     * Small icon beside the name, without an amount
     */
    static Element small(KeyAmount stack)
    {
        return new ResourceElement(stack, true).narration("");
    }

    static String amountText(KeyAmount stack)
    {
        return stack.key().getRender().getCountText(stack.amount());
    }

    /**
     * Resource name; item display names have square brackets, so use the unbracketed name here
     */
    static Component name(IStackKey<?> key)
    {
        if (key instanceof ItemStackKey itemKey)
            return itemKey.getReadOnlyStack().getHoverName();
        return key.getRender().getDisplayName(key);
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick)
    {
        // Like Jade items, do not draw when the tooltip fades below half opacity
        if (IDisplayHelper.get().opacity() < 0.5F)
            return;
        IStackKey<?> key = stack.key();
        Matrix3x2fStack pose = gui.pose();
        pose.pushMatrix();
        // Move the small icon up one pixel to align with the name
        pose.translate(getX() + 1, small ? getY() : getY() + 1);
        if (small)
            pose.scale(0.5F);
        key.getRender().render(gui, key, 0, 0);
        if (!small && stack.amount() != 1)
            key.getRender().renderAmount(gui, stack.amount(), 0, 0);
        pose.popMatrix();
    }

    @Override
    public @NotNull Component getNarration()
    {
        return Component.literal(stack.amount() + " ").append(name(stack.key()));
    }
}

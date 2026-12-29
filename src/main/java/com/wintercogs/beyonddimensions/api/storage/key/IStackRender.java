package com.wintercogs.beyonddimensions.api.storage.key;

import com.wintercogs.beyonddimensions.util.StringFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;

import java.util.List;
import java.util.Optional;

/**
 * Renderer for StackKey; implementations may generally use a singleton
 */
public interface IStackRender
{
    /**
     * The first tooltip line is the name, with vanilla spacing before the following content
     */
    int TOOLTIP_TITLE_LINES = 1;

    /**
     * UI rendering: draw the current resource icon
     * <p>
     * Must be annotated as client-only
     */
    void render(GuiGraphicsExtractor gui, IStackKey<?> key, int x, int y);

    /**
     * Draw the amount in the lower right of the 16x16 icon at (x, y), formatted as in {@link #getCountText}.
     * The font is 2/3 of vanilla size, with text and shadow inside the icon, matching storage screen slot counts.
     */
    default void renderAmount(GuiGraphicsExtractor gui, long amount, int x, int y)
    {
        String text = getCountText(amount);
        if (text.isEmpty())
            return;
        Font font = Minecraft.getInstance().font;
        float scale = 2f / 3f;
        Matrix3x2fStack pose = gui.pose();
        pose.pushMatrix();
        // Vanilla digits including shadow are 8 pixels high and font.width wide
        pose.translate(x + 16 - font.width(text) * scale, y + 16 - 8 * scale);
        pose.scale(scale, scale);
        gui.text(font, text, 0, 0, 0xFFFFFFFF, true);
        pose.popMatrix();
    }

    /**
     * Slot count formatting, matching the storage screen by default; see {@link StringFormat#formatCompact}
     */
    default String getCountText(long count)
    {
        return count < 0 ? "" : StringFormat.formatCompact(count);
    }

    /**
     * Get the resource name
     */
    Component getDisplayName(IStackKey<?> key);

    /**
     * Get the resource tooltip. A negative amount omits the stored quantity for filter slots.
     */
    List<Component> getTooltipLines(IStackKey<?> key, long amount, Item.TooltipContext tooltipContext, @Nullable Player player, TooltipFlag tooltipFlag);

    /**
     *
     */
    Optional<TooltipComponent> getTooltipImage(IStackKey<?> key);

    /**
     * Draw the tooltip; a negative amount denotes a filter slot. Must be marked client-only.
     */
    void renderTooltip(GuiGraphicsExtractor gui, Font font, IStackKey<?> key, long amount, int mouseX, int mouseY);
}

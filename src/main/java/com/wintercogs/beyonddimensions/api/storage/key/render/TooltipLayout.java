package com.wintercogs.beyonddimensions.api.storage.key.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Arrange tooltip text and images into components vanilla can draw, wrapping wide lines on the side of the cursor with more room.
 */
final class TooltipLayout
{
    private TooltipLayout()
    {
    }

    static List<ClientTooltipComponent> components(List<Component> lines, Optional<TooltipComponent> image, int mouseX, int screenWidth, Font font)
    {
        // Tooltip is 12 from the cursor and at least 4 from the screen edge.
        int width = Math.max(40, Math.max(screenWidth - mouseX - 16, mouseX - 16));
        List<ClientTooltipComponent> components = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++)
        {
            Component line = lines.get(index);
            if (font.width(line) > width)
                font.split(line, width).forEach(part -> components.add(ClientTooltipComponent.create(part)));
            else
                components.add(ClientTooltipComponent.create(line.getVisualOrderText()));
            if (index == 0)
                image.ifPresent(component -> components.add(ClientTooltipComponent.create(component)));
        }
        return components;
    }
}

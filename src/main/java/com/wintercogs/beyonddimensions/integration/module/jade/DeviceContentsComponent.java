package com.wintercogs.beyonddimensions.integration.module.jade;

import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.JadeIds;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.IDisplayHelper;
import snownee.jade.api.ui.JadeUI;
import snownee.jade.api.ui.ScreenDirection;

import java.util.ArrayList;
import java.util.List;

/**
 * Device contents: show one named row per resource type when there are few, or a grid when there are many. Use Jade item storage settings for limits, columns and name threshold.
 */
public enum DeviceContentsComponent implements IBlockComponentProvider
{
    INSTANCE;

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config)
    {
        Tag data = accessor.getServerData().get(DeviceContentsProvider.UID.toString());
        if (data == null)
            return;
        List<KeyAmount> contents = accessor.decodeFromNbt(DeviceContentsProvider.CODEC, data).orElse(List.of());
        int shown = Math.min(contents.size(), config.getInt(accessor.showDetails()
                ? JadeIds.UNIVERSAL_ITEM_STORAGE_DETAILED_AMOUNT
                : JadeIds.UNIVERSAL_ITEM_STORAGE_NORMAL_AMOUNT));
        boolean named = contents.size() < config.getInt(JadeIds.UNIVERSAL_ITEM_STORAGE_SHOW_NAME_AMOUNT);
        int perLine = named ? 1 : config.getInt(JadeIds.UNIVERSAL_ITEM_STORAGE_ITEMS_PER_LINE);

        // Right-align the amount before the name
        Font font = Minecraft.getInstance().font;
        int amountWidth = 0;
        if (named)
        {
            for (int i = 0; i < shown; i++)
                amountWidth = Math.max(amountWidth, font.width(ResourceElement.amountText(contents.get(i))));
        }

        List<Element> line = new ArrayList<>();
        int inLine = 0;
        for (int i = 0; i < shown; i++)
        {
            if (inLine == perLine)
            {
                tooltip.add(line);
                tooltip.setLineMargin(-1, ScreenDirection.DOWN, 0);
                line = new ArrayList<>();
                inLine = 0;
            }
            KeyAmount stack = contents.get(i);
            if (named)
            {
                String amount = ResourceElement.amountText(stack);
                line.add(ResourceElement.small(stack));
                int width = font.width(amount);
                if (width < amountWidth)
                    line.add(JadeUI.spacer(amountWidth - width, 0));
                Component name = IDisplayHelper.get().stripColor(ResourceElement.name(stack.key()));
                line.add(JadeUI.text(Component.literal(amount + "× ").append(name)).narration(""));
            }
            else
            {
                line.add(ResourceElement.of(stack));
            }
            inLine++;
        }
        if (!line.isEmpty())
            tooltip.add(line);
    }

    @Override
    public Identifier getUid()
    {
        return DeviceContentsProvider.UID;
    }

    @Override
    public int getDefaultPriority()
    {
        // Same position as Jade item storage
        return 1000;
    }
}

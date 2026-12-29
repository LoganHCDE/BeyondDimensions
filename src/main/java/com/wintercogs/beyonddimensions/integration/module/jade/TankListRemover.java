package com.wintercogs.beyonddimensions.integration.module.jade;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import java.util.List;

/**
 * Remove other mods' individual tank listings: BD capabilities count empty slots as tanks, so a Network Interface would list a column of empty tanks.
 * {@link DeviceContentsComponent} displays the device resources.
 */
public enum TankListRemover implements IBlockComponentProvider
{
    INSTANCE;

    private static final Identifier UID =
            Identifier.fromNamespaceAndPath(BDConstants.MODID, "tank_list_remover");
    // Mekanism lists individual tanks for blocks exposing chemical, fluid or energy capabilities
    private static final List<Identifier> TANK_LISTS = List.of(
            Identifier.fromNamespaceAndPath("mekanism", "chemical"),
            Identifier.fromNamespaceAndPath("mekanism", "fluid"),
            Identifier.fromNamespaceAndPath("mekanism", "energy")
    );

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config)
    {
        TANK_LISTS.forEach(tooltip::remove);
    }

    @Override
    public Identifier getUid()
    {
        return UID;
    }

    @Override
    public boolean isRequired()
    {
        return true;
    }

    @Override
    public int getDefaultPriority()
    {
        // Place after Mekanism's display
        return 100;
    }
}

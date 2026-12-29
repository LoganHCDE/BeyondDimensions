package com.wintercogs.beyonddimensions.client.init;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;

/**
 * Fluid texture and color, loaded only on the client
 */
public final class BDFluidModels
{
    private BDFluidModels()
    {
    }

    public static void register()
    {
        for (var fluid : BDFluids.ALL)
        {
            int tint = fluid.argbTint();
            FluidRenderingRegistry.register(fluid.source().get(), new FluidModel.Unbaked(
                    new Material(BeyondDimensions.makeId("block/" + fluid.name() + "_still")),
                    new Material(BeyondDimensions.makeId("block/" + fluid.name() + "_flow")),
                    null,
                    state -> tint
            ));
        }
    }
}

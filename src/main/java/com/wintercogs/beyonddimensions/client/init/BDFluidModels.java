package com.wintercogs.beyonddimensions.client.init;

import net.minecraftforge.client.event.ModelEvent;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Fluid texture and color, loaded only on the client
 */
@Mod.EventBusSubscriber(modid = BDConstants.MODID, value = Dist.CLIENT)
public final class BDFluidModels
{
    private BDFluidModels()
    {
    }

    @SubscribeEvent
    public static void onBakeFluidModels(ModelEvent.BakeFluidModels event)
    {
        for (var fluid : BDFluids.ALL)
        {
            int tint = fluid.argbTint();
            event.register(fluid.source().get(), new FluidModel.Unbaked(
                    new Material(BeyondDimensions.makeId("block/" + fluid.name() + "_still")),
                    new Material(BeyondDimensions.makeId("block/" + fluid.name() + "_flow")),
                    null,
                    state -> tint
            ).bake(event.materials(), () -> BDConstants.MODID + ":" + fluid.name()));
        }
    }
}

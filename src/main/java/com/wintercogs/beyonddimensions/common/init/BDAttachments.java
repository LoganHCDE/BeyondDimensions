package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

public class BDAttachments
{
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, BDConstants.MODID);

    // Items and preferences left in the workstation persist with the player after death. Originally only the crafting grid was stored under this ID.
    public static final Supplier<AttachmentType<PlayerWorkbenches>> WORKBENCHES = ATTACHMENT_TYPES.register(
            "crafting_grid", () -> AttachmentType.serializable(PlayerWorkbenches::new).copyOnDeath().build()
    );

    public static void register(IEventBus eventBus)
    {
        ATTACHMENT_TYPES.register(eventBus);
    }

    /** Import workstation items only when the player has no native save, even an empty one. */
    public static void readOtherLoaders(ServerPlayer player, ValueInput input)
    {
        String key = BDConstants.MODID + ":crafting_grid";
        if (input.child("neoforge:attachments").flatMap(data -> data.child(key)).isPresent())
            return;
        for (String loader : List.of("ForgeCaps", "fabric:attachments"))
        {
            Optional<ValueInput> saved = input.child(loader).flatMap(data -> data.child(key));
            if (saved.isPresent())
            {
                PlayerWorkbenches.of(player).deserialize(saved.get());
                return;
            }
        }
    }
}

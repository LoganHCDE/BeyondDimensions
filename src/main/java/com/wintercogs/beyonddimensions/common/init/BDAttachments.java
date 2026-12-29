package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;

import java.util.List;
import java.util.Optional;

public final class BDAttachments
{
    // Items and preferences left in the workstation persist with the player after death. Originally only the crafting grid was stored under this ID.
    public static final AttachmentType<PlayerWorkbenches> WORKBENCHES = AttachmentRegistry.create(
            BeyondDimensions.makeId("crafting_grid"),
            builder -> builder.persistent(PlayerWorkbenches.CODEC).initializer(PlayerWorkbenches::new).copyOnDeath()
    );

    private BDAttachments()
    {
    }

    /**
     * If Fabric data has no workstation yet, read it from data saved by NeoForge or Forge.
     */
    public static void readOtherLoaders(ServerPlayer player, ValueInput input)
    {
        if (player.hasAttached(WORKBENCHES))
            return;
        for (String loader : List.of("neoforge:attachments", "ForgeCaps"))
        {
            Optional<ValueInput> saved = input.child(loader).flatMap(data -> data.child(WORKBENCHES.identifier().toString()));
            if (saved.isPresent())
            {
                player.getAttachedOrCreate(WORKBENCHES).deserialize(saved.get());
                return;
            }
        }
    }

    /**
     * Loading this class completes registration.
     */
    public static void init()
    {
    }
}

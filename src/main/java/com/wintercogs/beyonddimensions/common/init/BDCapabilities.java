package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.List;
import java.util.Optional;

/**
 * Data attached to the player
 */
public final class BDCapabilities
{
    private static final Logger LOGGER = LogUtils.getLogger();

    // Items left in workstations and workstation preferences persist with the player after death. The save ID matches other loaders.
    public static final Capability<PlayerWorkbenches> WORKBENCHES = CapabilityManager.get(new CapabilityToken<>()
    {
    });
    private static final Identifier WORKBENCHES_ID = Identifier.fromNamespaceAndPath(BDConstants.MODID, "crafting_grid");

    private BDCapabilities()
    {
    }

    public static void register()
    {
        AttachCapabilitiesEvent.Entities.BUS.addListener(event -> {
            if (event.getObject() instanceof Player)
                event.addCapability(WORKBENCHES_ID, new WorkbenchesProvider());
        });
        PlayerEvent.Clone.BUS.addListener(event ->
                workbenches(event.getEntity()).copyFrom(workbenches(event.getOriginal())));
    }

    private static void read(PlayerWorkbenches workbenches, HolderLookup.Provider registries, CompoundTag tag)
    {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(() -> WORKBENCHES_ID.toString(), LOGGER))
        {
            workbenches.deserialize(TagValueInput.create(reporter, registries, tag));
        }
    }

    /**
     * The loader disables entity capabilities when a player dies or leaves. Closing the screen still needs this data, so temporarily re-enable them.
     */
    public static PlayerWorkbenches workbenches(Player player)
    {
        LazyOptional<PlayerWorkbenches> data = player.getCapability(WORKBENCHES);
        if (!data.isPresent())
        {
            player.reviveCaps();
            data = player.getCapability(WORKBENCHES);
            player.invalidateCaps();
        }
        return data.orElseThrow(() -> new IllegalStateException("Workbench data is missing on player " + player.getScoreboardName()));
    }

    private static final class WorkbenchesProvider implements ICapabilitySerializable<CompoundTag>
    {
        private final PlayerWorkbenches value = new PlayerWorkbenches();
        private final LazyOptional<PlayerWorkbenches> holder = LazyOptional.of(() -> value);

        @Override
        public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> capability, @Nullable Direction side)
        {
            return WORKBENCHES.orEmpty(capability, holder);
        }

        @Override
        public CompoundTag serializeNBT(HolderLookup.Provider registries)
        {
            try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(() -> WORKBENCHES_ID.toString(), LOGGER))
            {
                TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
                value.serialize(output);
                return output.buildResult();
            }
        }

        @Override
        public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag)
        {
            read(value, registries, tag);
        }
    }

    /** Import workstation items only when the player has no native save, even an empty one. */
    public static void readOtherLoaders(ServerPlayer player, ValueInput input)
    {
        String key = WORKBENCHES_ID.toString();
        if (input.child("ForgeCaps").flatMap(data -> data.child(key)).isPresent())
            return;
        for (String loader : List.of("neoforge:attachments", "fabric:attachments"))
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

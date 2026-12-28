package com.wintercogs.beyonddimensions.common.init;

import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * 挂在玩家身上的数据
 */
public final class BDCapabilities
{
    private static final Logger LOGGER = LogUtils.getLogger();

    // 玩家留在工作台里的物品与工作台的偏好，死亡后随玩家保留。存档里的 ID 与其他加载器相同
    public static final Capability<PlayerWorkbenches> WORKBENCHES = CapabilityManager.get(new CapabilityToken<>()
    {
    });
    private static final Identifier WORKBENCHES_ID = Identifier.fromNamespaceAndPath(BDConstants.MODID, "crafting_grid");
    private static final String NEOFORGE_ATTACHMENTS = "neoforge:attachments";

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
        PlayerEvent.LoadFromFile.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player)
                readNeoForgeData(player, event.getPlayerDirectory().toPath());
        });
    }

    /**
     * 世界以前在 NeoForge 上打开过时，工作台里的物品在玩家存档的 neoforge:attachments 里，Forge 不会读它。
     * 玩家还没有在 Forge 上保存过时从那里读一次
     */
    private static void readNeoForgeData(ServerPlayer player, Path directory)
    {
        PlayerWorkbenches workbenches = workbenches(player);
        if (workbenches.loaded())
            return;
        MinecraftServer server = player.level().getServer();
        UUID owner = server.getWorldData().getSinglePlayerUUID();
        UUID id = owner != null && server.isSingleplayerOwner(player.nameAndId()) ? owner : player.getUUID();
        Path file = directory.resolve(id + ".dat");
        if (!Files.isRegularFile(file))
            return;
        try
        {
            CompoundTag data = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap())
                    .getCompoundOrEmpty(NEOFORGE_ATTACHMENTS).getCompoundOrEmpty(WORKBENCHES_ID.toString());
            if (!data.isEmpty())
                read(workbenches, player.registryAccess(), data);
        }
        catch (IOException e)
        {
            LOGGER.error("Could not read the workbench items NeoForge saved for {}", player.getScoreboardName(), e);
        }
    }

    private static void read(PlayerWorkbenches workbenches, HolderLookup.Provider registries, CompoundTag tag)
    {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(() -> WORKBENCHES_ID.toString(), LOGGER))
        {
            workbenches.deserialize(TagValueInput.create(reporter, registries, tag));
        }
    }

    /**
     * 玩家死亡或离开后加载器会停用实体的能力，这时关闭界面仍要读写这份数据，所以暂时重新启用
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
}

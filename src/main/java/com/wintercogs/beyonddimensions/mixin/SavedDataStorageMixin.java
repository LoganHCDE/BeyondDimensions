package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.util.SafeNbtFile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

/**
 * Minecraft writes saved data straight into the final file, so a crash during a save would destroy a whole network. NeoForge already replaces the file in one step
 */
@Mixin(SavedDataStorage.class)
public abstract class SavedDataStorageMixin
{
    @Shadow
    @Final
    private Map<SavedDataType<?>, Optional<SavedData>> cache;

    @Shadow
    private Path getDataFile(Identifier id)
    {
        throw new AssertionError();
    }

    @Inject(method = "tryWrite", at = @At("HEAD"), cancellable = true)
    private void beyonddimensions$replaceInOneStep(SavedDataType<?> type, CompoundTag tag, CallbackInfo ci)
    {
        if (!type.id().getNamespace().equals(BDConstants.MODID))
            return;
        Path file = getDataFile(type.id());
        try
        {
            SafeNbtFile.write(tag, file);
        }
        catch (IOException exception)
        {
            BeyondDimensions.LOGGER.error("Could not save data to {}, the next save tries again", file, exception);
            // Minecraft already counts the data as saved. This runs on another thread, so mark it as changed again on the server thread.
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null && !server.isStopped())
                server.execute(() -> cache.getOrDefault(type, Optional.empty()).ifPresent(SavedData::setDirty));
        }
        ci.cancel();
    }
}

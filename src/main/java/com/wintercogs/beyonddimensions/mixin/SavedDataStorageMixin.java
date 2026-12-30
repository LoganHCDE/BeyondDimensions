package com.wintercogs.beyonddimensions.mixin;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Minecraft writes all saved data at the same time and straight into the final files. A crash during a save could destroy a whole network,
 * or delete a merged network before the other one has its contents. {@link NetSaves} writes the files of this mod in a safe order instead.
 */
@Mixin(SavedDataStorage.class)
public abstract class SavedDataStorageMixin implements NetSaves.Storage
{
    @Shadow
    @Final
    private Map<SavedDataType<?>, Optional<SavedData>> cache;

    @Shadow
    @Final
    private HolderGetter.Provider registries;

    @Shadow
    private CompletableFuture<?> pendingWriteFuture;

    @Shadow
    private boolean closed;

    @Shadow
    private Path getDataFile(Identifier id)
    {
        throw new AssertionError();
    }

    @Shadow
    private <T extends SavedData> CompoundTag encodeUnchecked(SavedDataType<T> type, SavedData data, RegistryOps<Tag> ops)
    {
        throw new AssertionError();
    }

    @Inject(method = "scheduleSave", at = @At("HEAD"))
    private void beyonddimensions$saveInOrder(CallbackInfoReturnable<CompletableFuture<?>> cir)
    {
        if (!closed)
            beyonddimensions$saveChanged();
    }

    // Minecraft returns a finished future if none of its own data changed, but callers wait for the files of this mod too
    @Inject(method = "scheduleSave", at = @At("RETURN"), cancellable = true)
    private void beyonddimensions$includeRunningWrites(CallbackInfoReturnable<CompletableFuture<?>> cir)
    {
        if (beyonddimensions$isWriting())
            cir.setReturnValue(pendingWriteFuture);
    }

    // Only for another mod that calls this itself
    @Inject(method = "tryWrite", at = @At("HEAD"), cancellable = true)
    private void beyonddimensions$replaceInOneStep(SavedDataType<?> type, CompoundTag tag, CallbackInfo ci)
    {
        if (!type.id().getNamespace().equals(BDConstants.MODID))
            return;
        cache.getOrDefault(type, Optional.empty()).ifPresent(data -> new NetSaves.Write(data, tag, getDataFile(type.id())).run());
        ci.cancel();
    }

    @Override
    public boolean beyonddimensions$isWriting()
    {
        return !pendingWriteFuture.isDone();
    }

    @Override
    public boolean beyonddimensions$saveChanged()
    {
        List<NetSaves.Write> writes = new ArrayList<>();
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        cache.forEach((type, entry) -> entry.filter(SavedData::isDirty).ifPresent(data -> {
            if (!type.id().getNamespace().equals(BDConstants.MODID))
                return;
            CompoundTag tag;
            try
            {
                tag = encodeUnchecked(type, data, ops);
            }
            catch (RuntimeException exception)
            {
                if (NetSaves.shouldLogProblem(getDataFile(type.id())))
                    BeyondDimensions.LOGGER.error("Could not encode {}. Trying again with every save", type.id(), exception);
                return;
            }
            data.setDirty(false);
            writes.add(new NetSaves.Write(data, tag, getDataFile(type.id())));
        }));
        if (writes.isEmpty())
            return false;
        pendingWriteFuture = pendingWriteFuture.handle((result, error) -> null).thenCompose(ignored -> NetSaves.writeAll(writes));
        return true;
    }

    @Override
    public <T extends SavedData> void beyonddimensions$writeNew(SavedDataType<T> type, T data)
    {
        CompoundTag tag = encodeUnchecked(type, data, registries.createSerializationContext(NbtOps.INSTANCE));
        new NetSaves.Write(data, tag, getDataFile(type.id())).run();
    }
}

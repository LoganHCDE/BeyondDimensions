package com.wintercogs.beyonddimensions.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.compixel.sync.action.RequestWindow;
import dev.compixel.sync.action.RequestWindow.Admission;
import dev.compixel.sync.session.ServerSyncSessions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

@Mixin(value = ServerSyncSessions.class, remap = false)
abstract class ServerSyncSessionsMixin
{
    // Compixel handles the normal 16 requests per tick. Allow 24 more clicks after a stall,
    // replenishing one per tick. A closed session must not keep its window alive.
    @Unique
    private final Map<RequestWindow, Long> beyonddimensions$refilledAt = new WeakHashMap<>();

    @WrapOperation(method = "admit", at = @At(value = "INVOKE",
            target = "Ldev/compixel/sync/action/RequestWindow;admit(Ljava/util/UUID;JJ)Ldev/compixel/sync/action/RequestWindow$Admission;"))
    private Admission beyonddimensions$admitClick(RequestWindow window, UUID token, long sequence, long tick,
                                                 Operation<Admission> original, @Coerce Object session, long request, String action)
    {
        Admission result = original.call(window, token, sequence, tick);
        if (result != Admission.THROTTLED || !"bd_click".equals(action))
            return result;

        long refilledAt = Math.max(tick, beyonddimensions$refilledAt.getOrDefault(window, tick));
        if (refilledAt - tick >= 24)
            return result;
        beyonddimensions$refilledAt.put(window, refilledAt + 1);
        return Admission.ACCEPT;
    }
}

package dev.compixel.forge.sync;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** The client's receivers of the menu synchronization channels; Fabric runs them on the client thread. */
public final class MenuSyncClientNetworking {
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
                SyncPayloads.Bootstrap.TYPE, (payload, context) -> ClientMenuSync.receive(payload.message()));
        ClientPlayNetworking.registerGlobalReceiver(
                SyncPayloads.Data.TYPE, (payload, context) -> ClientMenuSync.receive(payload.message()));
        ClientPlayNetworking.registerGlobalReceiver(
                SyncPayloads.ActionReply.TYPE, (payload, context) -> ClientMenuSync.receive(payload.message()));
        ClientPlayNetworking.registerGlobalReceiver(
                SyncPayloads.ActionProgress.TYPE, (payload, context) -> ClientMenuSync.receive(payload.message()));
    }

    private MenuSyncClientNetworking() {}
}

package com.wintercogs.beyonddimensions.client.event.listener;

import com.wintercogs.beyonddimensions.api.machine.Machine;
import com.wintercogs.beyonddimensions.api.machine.MachineItem;
import com.wintercogs.beyonddimensions.common.item.MachineConfigCardItem;
import com.wintercogs.beyonddimensions.network.packet.c2s.ConfigCardPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Configuration card keys and hints: hold Ctrl while pointing at a machine block to outline all machines affected by pasting
 */
public class ConfigCardListener
{
    private static @Nullable BlockPos outlinedFrom;
    private static long outlinedTick;
    private static List<BlockPos> outlined = List.of();

    public static boolean onUse()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || player.isSpectator())
            return false;
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof MachineConfigCardItem)
        {
            BlockPos pos = targetMachine(minecraft);
            if (pos == null)
                return false;
            ConfigCardPacket.Operation operation = minecraft.hasControlDown() ? ConfigCardPacket.Operation.PASTE_CONNECTED
                    : player.isShiftKeyDown() ? ConfigCardPacket.Operation.PASTE
                    : ConfigCardPacket.Operation.COPY;
            ClientPlayNetworking.send(ConfigCardPacket.block(operation, pos));
        }
        else if (main.getItem() instanceof MachineItem && player.getOffhandItem().getItem() instanceof MachineConfigCardItem)
        {
            ClientPlayNetworking.send(ConfigCardPacket.item(player.isShiftKeyDown()));
        }
        else
        {
            return false;
        }
        return true;
    }

    public static void onClientTick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.gui.screen() != null || !minecraft.hasControlDown())
            return;
        ItemStack card = player.getMainHandItem();
        if (!(card.getItem() instanceof MachineConfigCardItem))
            return;
        BlockPos target = targetMachine(minecraft);
        if (target == null || !(player.level().getBlockEntity(target) instanceof Machine machine))
            return;

        List<BlockPos> machines = connected(player.level(), target);
        // Green if the card configuration can be pasted to this machine type, red otherwise
        boolean fits = MachineConfigCardItem.fits(card, machine.machineType());
        int color = fits ? 0xFF59FF59 : 0xFFFF5959;

        // Submit once per tick; it is drawn every frame until the next tick.
        for (BlockPos pos : machines)
            Gizmos.cuboid(new AABB(pos).inflate(0.004), GizmoStyle.stroke(color));
    }

    private static @Nullable BlockPos targetMachine(Minecraft minecraft)
    {
        if (minecraft.level == null || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK)
            return null;
        return minecraft.level.getBlockEntity(hit.getBlockPos()) instanceof Machine ? hit.getBlockPos() : null;
    }

    // Find connected machines at most once per tick
    private static List<BlockPos> connected(Level level, BlockPos from)
    {
        long tick = level.getGameTime();
        if (!from.equals(outlinedFrom) || tick != outlinedTick)
        {
            outlined = MachineConfigCardItem.connected(level, from);
            outlinedFrom = from;
            outlinedTick = tick;
        }
        return outlined;
    }
}

package com.wintercogs.beyonddimensions.network.packet.c2s;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.machine.Machine;
import com.wintercogs.beyonddimensions.api.machine.MachineItem;
import com.wintercogs.beyonddimensions.common.item.MachineConfigCardItem;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Request to use a configuration card: if pos is null, act on the main-hand item machine (card in offhand); otherwise act on the block machine at pos (card in main hand)
 */
public record ConfigCardPacket(Operation operation, Optional<BlockPos> pos) implements CustomPacketPayload
{
    public enum Operation
    {
        COPY,
        PASTE,
        /**
         * Paste to this block machine and all connected machines of the same type
         */
        PASTE_CONNECTED
    }

    public static final Type<ConfigCardPacket> TYPE = new Type<>(BeyondDimensions.makeId("config_card"));

    public static final StreamCodec<ByteBuf, ConfigCardPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(index -> Operation.values()[index], Operation::ordinal), ConfigCardPacket::operation,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), ConfigCardPacket::pos,
            ConfigCardPacket::new);

    public static ConfigCardPacket block(Operation operation, BlockPos pos)
    {
        return new ConfigCardPacket(operation, Optional.of(pos));
    }

    public static ConfigCardPacket item(boolean paste)
    {
        return new ConfigCardPacket(paste ? Operation.PASTE : Operation.COPY, Optional.empty());
    }

    public static void handle(ConfigCardPacket packet, IPayloadContext context)
    {
        context.enqueueWork(() -> packet.handleInServer(context.player()));
    }

    private void handleInServer(Player player)
    {
        if (player.isSpectator())
            return;
        if (pos.isEmpty())
            useOnItem(player);
        else
            useOnBlock(player, pos.get());
    }

    private void useOnItem(Player player)
    {
        ItemStack card = player.getItemInHand(InteractionHand.OFF_HAND);
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!(card.getItem() instanceof MachineConfigCardItem) || !(stack.getItem() instanceof MachineItem item))
            return;
        Machine machine = item.machine(stack);
        if (operation == Operation.COPY)
            MachineConfigCardItem.copy(player, machine, card);
        else if (operation == Operation.PASTE)
            MachineConfigCardItem.paste(player, List.of(machine), card);
    }

    /**
     * Ask other mods, such as land claims, as for any other right-click on this block: this packet replaces the vanilla one
     */
    private static boolean allowed(Player player, BlockPos target)
    {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
        PlayerInteractEvent.RightClickBlock event = CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, target, hit);
        return !event.isCanceled() && !event.getUseItem().isFalse();
    }

    private void useOnBlock(Player player, BlockPos target)
    {
        ItemStack card = player.getItemInHand(InteractionHand.MAIN_HAND);
        Level level = player.level();
        if (!(card.getItem() instanceof MachineConfigCardItem)
                || !level.isLoaded(target) || !player.isWithinBlockInteractionRange(target, 1.0) || !level.mayInteract(player, target)
                || !(level.getBlockEntity(target) instanceof Machine machine) || !allowed(player, target))
            return;
        switch (operation)
        {
            case COPY -> MachineConfigCardItem.copy(player, machine, card);
            case PASTE -> MachineConfigCardItem.paste(player, List.of(machine), card);
            case PASTE_CONNECTED ->
            {
                List<Machine> machines = new ArrayList<>();
                for (BlockPos pos : MachineConfigCardItem.connected(level, target))
                    if (level.mayInteract(player, pos) && level.getBlockEntity(pos) instanceof Machine connected
                            && (pos.equals(target) || allowed(player, pos)))
                        machines.add(connected);
                MachineConfigCardItem.paste(player, machines, card);
            }
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}

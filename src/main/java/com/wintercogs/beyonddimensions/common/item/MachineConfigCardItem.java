package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.machine.Machine;
import com.wintercogs.beyonddimensions.api.machine.MachineSettings;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.machine.SettingEditor;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import com.wintercogs.beyonddimensions.common.component.MachineConfigCardContents;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Consumer;

/**
 * Machine configuration card: copy exported settings from one machine and paste them onto a machine of the same type.
 * <p>
 * Block machines: right-click with the card to copy, Shift right-click to paste, Ctrl right-click to paste to all connected machines of the same type.
 * Item machines: hold the card in the offhand and the machine in the main hand; right-click to copy and Shift right-click to paste.
 */
public class MachineConfigCardItem extends Item
{
    /**
     * Maximum number of connected machines handled in one paste
     */
    public static final int CONNECTED_LIMIT = 256;

    /**
     * Maximum size of the card's configuration, estimated by NBT memory usage. If exceeded, copy nothing:
     * an oversized card cannot be read over the network and disconnects its holder and nearby players.
     */
    public static final int MAX_CONFIG_BYTES = 256 * 1024;

    public MachineConfigCardItem(Properties properties)
    {
        super(properties);
    }

    public static @Nullable MachineConfigCardContents contents(ItemStack card)
    {
        return card.get(BDDataComponents.MACHINE_CONFIG_CARD.get());
    }

    /**
     * Whether the card's configuration can be pasted onto this machine type
     */
    public static boolean fits(ItemStack card, MachineType type)
    {
        MachineConfigCardContents contents = contents(card);
        return contents != null && contents.type() == type;
    }

    public static void copy(Player player, Machine machine, ItemStack card)
    {
        Identifier id = BDRegistries.MACHINE_TYPES.get().getKey(machine.machineType());
        if (id == null)
            return;
        CompoundTag config = new CompoundTag();
        machine.exportConfig(config, player.registryAccess());
        int size = config.sizeInBytes();
        if (size > MAX_CONFIG_BYTES)
        {
            feedback(player, Component.translatable("msg.beyonddimensions.machine_config_card.too_large", size / 1024, MAX_CONFIG_BYTES / 1024));
            return;
        }
        card.set(BDDataComponents.MACHINE_CONFIG_CARD.get(), new MachineConfigCardContents(id, config));
        feedback(player, Component.translatable("msg.beyonddimensions.machine_config_card.copied", machine.machineType().displayName()));
    }

    /**
     * Paste the card configuration to machines; notify the player and return false if the card is empty or belongs to another machine type
     */
    public static boolean paste(Player player, List<? extends Machine> machines, ItemStack card)
    {
        if (machines.isEmpty())
            return false;
        MachineType type = machines.getFirst().machineType();
        MachineConfigCardContents contents = contents(card);
        if (contents == null)
        {
            feedback(player, Component.translatable("msg.beyonddimensions.machine_config_card.empty"));
            return false;
        }
        if (contents.type() != type)
        {
            feedback(player, Component.translatable("msg.beyonddimensions.machine_config_card.mismatch", cardMachineName(contents), type.displayName()));
            return false;
        }
        CompoundTag config = contents.config();
        // The caller's list may hold other machine types; the configuration only fits its own.
        List<? extends Machine> matching = machines.stream().filter(machine -> machine.machineType() == type).toList();
        for (Machine machine : matching)
            machine.applyConfig(config.copy(), player.registryAccess());
        feedback(player, matching.size() == 1
                ? Component.translatable("msg.beyonddimensions.machine_config_card.pasted", type.displayName())
                : Component.translatable("msg.beyonddimensions.machine_config_card.pasted_connected", matching.size(), type.displayName()));
        return true;
    }

    /**
     * Block machines connected from start through six adjacent sides and of the same type, including start, up to {@link #CONNECTED_LIMIT}
     */
    public static List<BlockPos> connected(Level level, BlockPos start)
    {
        if (!(level.getBlockEntity(start) instanceof Machine first))
            return List.of();
        MachineType type = first.machineType();
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty() && found.size() < CONNECTED_LIMIT)
        {
            BlockPos pos = queue.poll();
            found.add(pos);
            for (Direction direction : Direction.values())
            {
                BlockPos next = pos.relative(direction);
                if (seen.add(next) && level.isLoaded(next)
                        && level.getBlockEntity(next) instanceof Machine machine && machine.machineType() == type)
                    queue.add(next);
            }
        }
        return found;
    }

    private static Component cardMachineName(MachineConfigCardContents contents)
    {
        MachineType type = contents.type();
        return type != null ? type.displayName() : Component.literal(contents.machineType().toString());
    }

    private static void feedback(Player player, Component message)
    {
        player.sendOverlayMessage(message);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.3F, 1.0F);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context, @NotNull TooltipDisplay display, @NotNull Consumer<Component> tooltip, @NotNull TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, tooltip, flag);
        MachineConfigCardContents contents = contents(stack);
        if (contents == null)
        {
            tooltip.accept(Component.translatable("tooltip.beyonddimensions.machine_config_card.empty").withStyle(ChatFormatting.GRAY));
        }
        else
        {
            tooltip.accept(Component.translatable("tooltip.beyonddimensions.machine_config_card.machine", cardMachineName(contents)).withStyle(ChatFormatting.AQUA));
            MachineType type = contents.type();
            CompoundTag config = contents.config();
            if (type != null && config.get(Machine.SETTINGS) instanceof CompoundTag)
            {
                MachineSettings settings = MachineSettings.fromTag(config.getCompoundOrEmpty(Machine.SETTINGS));
                for (MachineType.Entry<?> entry : type.settings())
                    tooltip.accept(settingLine(entry, settings));
            }
        }
        tooltip.accept(Component.translatable("tooltip.beyonddimensions.machine_config_card.block").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(Component.translatable("tooltip.beyonddimensions.machine_config_card.connected").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(Component.translatable("tooltip.beyonddimensions.machine_config_card.item").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static <T> Component settingLine(MachineType.Entry<T> entry, MachineSettings settings)
    {
        T value = entry.valueIn(settings);
        Component shown = switch (entry.editor())
        {
            case SettingEditor.Choice<T> choice -> Component.translatable(choice.optionLabel().apply(value));
            case SettingEditor.OnOff<T> onOff -> Component.translatable(value.equals(onOff.on())
                    ? "tooltip.beyonddimensions.machine_config_card.on"
                    : "tooltip.beyonddimensions.machine_config_card.off");
            case SettingEditor.NumberField<T> number ->
                    Component.literal(Long.toString(number.toLong().applyAsLong(value)));
        };
        return Component.translatable("tooltip.beyonddimensions.machine_config_card.setting", Component.translatable(entry.labelKey()), shown)
                .withStyle(ChatFormatting.GRAY);
    }
}

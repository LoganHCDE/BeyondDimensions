package com.wintercogs.beyonddimensions.client.init;

import com.mojang.blaze3d.platform.InputConstants;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.client.gui.MagnetToggleType;
import com.wintercogs.beyonddimensions.client.gui.NetMenuType;
import com.wintercogs.beyonddimensions.config.ClientConfigRuntime;
import com.wintercogs.beyonddimensions.network.packet.c2s.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;


import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = BDConstants.MODID, value = Dist.CLIENT)
public class BDShortKeys
{
    private record KeyMappingHandler(KeyMapping keyMapping, Runnable runnable)
    {
    }

    private static final List<KeyMappingHandler> KEY_MAPPINGS_WITH_CALLBACK = new ArrayList<>();
    private static final List<KeyMapping> KEY_MAPPINGS = new ArrayList<>();
    public static final KeyMapping.Category BDShortCutKeyCategory = new KeyMapping.Category(Identifier.fromNamespaceAndPath(BDConstants.MODID, "short_keys"));

    private static boolean bindingPress;

    public static void consumeBindingPress()
    {
        bindingPress = true;
        var use = Minecraft.getInstance().options.keyUse;
        use.setDown(false);
        // In toggle mode only a second press releases the key.
        if (use.isDown())
            use.setDown(true);
    }

    public static boolean ignoreBindingRepeat(KeyEvent event)
    {
        var client = Minecraft.getInstance();
        if (!bindingPress || !client.options.keyUse.matches(event))
            return false;
        if (!event.repeat())
            bindingPress = false;
        return bindingPress && client.gui.screen() == null;
    }

    public static final KeyMapping OPEN_GUI_KEY = new KeyMapping(
            "key.beyonddimensions.open_gui", // Key binding description
            InputConstants.KEY_Y,                 // Default key "Y"
            BDShortCutKeyCategory
    );

    public static final KeyMapping OPEN_TERMINAL_QUICK_KEY = new KeyMapping(
            "key.beyonddimensions.open_terminal_quick_key",
            InputConstants.UNKNOWN.getValue(),
            BDShortCutKeyCategory
    );

    public static final KeyMapping MAIN_HAND_ITEM_TRANSFER_KEY = new KeyMapping(
            "key.beyonddimensions.main_hand_item_transfer_key",
            InputConstants.Type.MOUSE,
            InputConstants.MOUSE_BUTTON_MIDDLE,
            BDShortCutKeyCategory
    );

    public static final KeyMapping TOGGLE_MAGNET_KEY = new KeyMapping(
            "key.beyonddimensions.toggle_magnet_key",
            InputConstants.KEY_LBRACKET, // Corresponds to [
            BDShortCutKeyCategory
    );

    public static final KeyMapping TOGGLE_MAGNET_ITEM_KEY = new KeyMapping(
            "key.beyonddimensions.toggle_magnet_item_key",
            InputConstants.UNKNOWN.getValue(),
            BDShortCutKeyCategory
    );

    public static final KeyMapping TOGGLE_MAGNET_FLUID_KEY = new KeyMapping(
            "key.beyonddimensions.toggle_magnet_fluid_key",
            InputConstants.UNKNOWN.getValue(),
            BDShortCutKeyCategory
    );

    public static final KeyMapping OPEN_MAGNET_GUI_KEY = new KeyMapping(
            "key.beyonddimensions.open_magnet_gui_key",
            InputConstants.UNKNOWN.getValue(),
            BDShortCutKeyCategory
    );

    public static final KeyMapping OPEN_PRIMARY_NET_SWITCHER_KEY = new KeyMapping(
            "key.beyonddimensions.open_primary_net_switcher_key",
            InputConstants.KEY_U,
            BDShortCutKeyCategory
    );

    public static final KeyMapping CYCLE_PRIMARY_NET_KEY = new KeyMapping(
            "key.beyonddimensions.cycle_primary_net_key",
            InputConstants.KEY_RBRACKET,
            BDShortCutKeyCategory
    );

    // Vanilla pick can switch hotbar slots before our end-of-tick key handler runs.
    public static boolean consumeSneakStore()
    {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null || !player.isAlive() || player.isCreative() || player.isSpectator()
                || !player.isShiftKeyDown() || player.getMainHandItem().isEmpty()
                || !MAIN_HAND_ITEM_TRANSFER_KEY.same(client.options.keyPickItem) || !MAIN_HAND_ITEM_TRANSFER_KEY.consumeClick())
            return false;

        ClientPacketDistributor.sendToServer(new PutHandItemToNetPacket(player, client.hitResult));
        return true;
    }

    public static void processKeyInput()
    {
        for (KeyMappingHandler handler : KEY_MAPPINGS_WITH_CALLBACK)
        {
            while (handler.keyMapping().consumeClick())
            {
                handler.runnable().run();
            }
        }
    }

    public static void registerKey(KeyMapping keyMapping)
    {
        KEY_MAPPINGS.add(keyMapping);
    }

    public static void registerKey(KeyMapping keyMapping, Runnable runnable)
    {
        KEY_MAPPINGS.add(keyMapping);
        KEY_MAPPINGS_WITH_CALLBACK.add(new KeyMappingHandler(keyMapping, runnable));
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event)
    {
        BDShortKeys.registerKey(OPEN_GUI_KEY, () -> {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player == null)
            {
                return;
            }

            ClientPacketDistributor.sendToServer(new OpenNetGuiPacket(player.getStringUUID(), NetMenuType.NET_MENU));
        });
        BDShortKeys.registerKey(OPEN_TERMINAL_QUICK_KEY, () -> {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player == null)
            {
                return;
            }

            ClientPacketDistributor.sendToServer(new OpenNetGuiPacket(player.getStringUUID(), NetMenuType.NET_TERMINAL));
        });
        BDShortKeys.registerKey(MAIN_HAND_ITEM_TRANSFER_KEY, () -> {
            Player player = Minecraft.getInstance().player;
            if (player == null || player.isCreative())
            {
                return;
            }

            if (!player.getMainHandItem().isEmpty())
            {
                if (player.isShiftKeyDown())
                {
                    ClientPacketDistributor.sendToServer(new PutHandItemToNetPacket(player, null));
                }
                return;
            }

            HitResult hit = Minecraft.getInstance().hitResult;
            if (hit == null || hit.getType() != HitResult.Type.BLOCK)
            {
                return;
            }

            var pos = ((BlockHitResult) hit).getBlockPos();
            ItemStack targetStack = player.level().getBlockState(pos).getCloneItemStack(pos, player.level(), false, player);
            if (!targetStack.isEmpty())
                ClientPacketDistributor.sendToServer(new PickBlockFromNetPacket(targetStack));
        });
        BDShortKeys.registerKey(TOGGLE_MAGNET_KEY, () -> {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player == null)
            {
                return;
            }

            ClientPacketDistributor.sendToServer(new ToggleMagnetPacket(MagnetToggleType.ALL));
        });
        BDShortKeys.registerKey(TOGGLE_MAGNET_ITEM_KEY, () -> {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player == null)
            {
                return;
            }

            ClientPacketDistributor.sendToServer(new ToggleMagnetPacket(MagnetToggleType.ITEM));
        });
        BDShortKeys.registerKey(TOGGLE_MAGNET_FLUID_KEY, () -> {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player == null)
            {
                return;
            }

            ClientPacketDistributor.sendToServer(new ToggleMagnetPacket(MagnetToggleType.FLUID));
        });
        BDShortKeys.registerKey(OPEN_MAGNET_GUI_KEY, () -> {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player == null)
            {
                return;
            }

            ClientPacketDistributor.sendToServer(new OpenMagnetGuiPacket());
        });
        BDShortKeys.registerKey(OPEN_PRIMARY_NET_SWITCHER_KEY, () -> {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player == null)
            {
                return;
            }
            if (preventMultiNetworkSwitching(player)) return;

            ClientPacketDistributor.sendToServer(new OpenPrimaryNetSwitcherPacket());
        });
        BDShortKeys.registerKey(CYCLE_PRIMARY_NET_KEY, () -> {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player == null)
            {
                return;
            }
            if (preventMultiNetworkSwitching(player)) return;

            ClientPacketDistributor.sendToServer(new PrimaryNetSwitchActionPacket(com.wintercogs.beyonddimensions.api.dimensionnet.PrimaryNetSwitchAction.CYCLE_NEXT, -1));
        });
        // Unregistered categories have no fixed position in key settings
        event.registerCategory(BDShortCutKeyCategory);
        for (KeyMapping keyMapping : KEY_MAPPINGS)
        {
            event.register(keyMapping);
        }
    }

    // ---- Helpers ----

    private static boolean preventMultiNetworkSwitching(LocalPlayer player)
    {
        if (!ClientConfigRuntime.disableMultiNetworkSwitching)
        {
            return false;
        }

        player.sendSystemMessage(
                Component.translatable("msg.beyonddimensions.primary_net.switch.disabled_by_client_config")
        );
        return true;
    }
}

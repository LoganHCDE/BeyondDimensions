package com.wintercogs.beyonddimensions.common.menu;

import com.wintercogs.beyonddimensions.api.menu.BdMenuActions;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.item.XpExchangeSettings;
import dev.compixel.forge.sync.MenuAction;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.sync.state.SyncCodecs;
import dev.compixel.sync.state.SyncSchema;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import static com.wintercogs.beyonddimensions.common.init.BDMenus.Xp_Exchange_Menu;

/**
 * Experience exchange: one switch and one target level, validated separately.
 */
public class XpExchangeMenu extends BDBaseMenu
{
    public final ItemStack menuStack;

    // The following fields are client mirrors written by sync schema setters.
    private boolean clientKeep;
    private boolean keepEditable;
    private int clientTarget;
    private boolean targetEditable;

    private final PendingValue<Boolean> requestedKeep = new PendingValue<>();
    private final PendingValue<Integer> requestedTarget = new PendingValue<>();

    private static final SyncSchema<XpExchangeMenu> SCHEMA = SyncSchema.<XpExchangeMenu>builder("beyonddimensions:xp_exchange", 1)
            .field("value_keep", SyncCodecs.BOOLEAN,
                    m -> m.player.level().isClientSide() ? m.clientKeep : m.menuStack.getOrDefault(BDDataComponents.XP_NET_KEEP_MODE.get(), false),
                    (m, value) -> m.clientKeep = value)
            .field("editable_keep", SyncCodecs.BOOLEAN,
                    m -> m.player.level().isClientSide() ? m.keepEditable : editable(m),
                    (m, value) -> m.keepEditable = value)
            .field("value_target", SyncCodecs.INT,
                    m -> m.player.level().isClientSide() ? m.clientTarget : XpExchangeSettings.getTargetLevel(m.menuStack),
                    (m, value) -> m.clientTarget = value)
            .field("editable_target", SyncCodecs.BOOLEAN,
                    m -> m.player.level().isClientSide() ? m.targetEditable : editable(m),
                    (m, value) -> m.targetEditable = value)
            .build();

    private static final MenuAction<XpExchangeMenu, Boolean> SET_KEEP = MenuAction.of("set_keep",
            SyncCodecs.BOOLEAN, (m, player, value) -> {
                if (!editable(m)) return false;
                if (m.menuStack.getOrDefault(BDDataComponents.XP_NET_KEEP_MODE.get(), false) != value)
                {
                    m.menuStack.set(BDDataComponents.XP_NET_KEEP_MODE.get(), value);
                    m.markItemChanged();
                }
                return true;
            });

    private static final MenuAction<XpExchangeMenu, Integer> SET_TARGET = MenuAction.of("set_target",
            SyncCodecs.INT, (m, player, value) -> {
                if (!editable(m) || value < 0 || value > XpExchangeSettings.MAX_TARGET_LEVEL) return false;
                if (XpExchangeSettings.getTargetLevel(m.menuStack) != value)
                {
                    XpExchangeSettings.setTargetLevel(m.menuStack, value);
                    m.markItemChanged();
                }
                return true;
            });

    private final MenuSync<XpExchangeMenu> synchronization;

    @Override
    public MenuSync<XpExchangeMenu> menuSync()
    {
        return synchronization;
    }

    public XpExchangeMenu(int id, Inventory playerInventory, FriendlyByteBuf data)
    {
        this(id, playerInventory, playerInventory.player.getItemInHand(data.readEnum(InteractionHand.class)));
    }

    public XpExchangeMenu(int containerId, Inventory playerInventory, ItemStack menuStack)
    {
        super(Xp_Exchange_Menu.get(), containerId, playerInventory);
        this.menuStack = menuStack;
        if (!player.level().isClientSide()) XpExchangeSettings.ensureComponents(this.menuStack);
        addPlayerInv(playerInventory);
        synchronization = BdMenuActions.attach(this, commands().inventory(MenuSync.bind(this, SCHEMA)).action(SET_KEEP).action(SET_TARGET)
                .onActionResult(result -> requestedKeep.answered(result, clientKeep)).onActionResult(result -> requestedTarget.answered(result, clientTarget)));
    }

    private static boolean editable(XpExchangeMenu menu)
    {
        return !menu.player.isSpectator();
    }

    private void markItemChanged()
    {
        player.getInventory().setChanged();
    }

    // Client read interface: this page exposes only its own switch and target level.

    public boolean keep()
    {
        return requestedKeep.current(clientKeep);
    }

    public boolean keepEditable()
    {
        return keepEditable;
    }

    public int target()
    {
        return requestedTarget.current(clientTarget);
    }

    public boolean targetEditable()
    {
        return targetEditable;
    }

    public boolean requestKeep(boolean value)
    {
        return keepEditable && requestedKeep.requested(value, synchronization.request(SET_KEEP, value));
    }

    public boolean requestTarget(int value)
    {
        return targetEditable && value >= 0 && value <= XpExchangeSettings.MAX_TARGET_LEVEL
                && requestedTarget.requested(value, synchronization.request(SET_TARGET, value));
    }

    private void addPlayerInv(Inventory playerInventory)
    {
        inventoryStartIndex = slots.size();
        for (int row = 0; row < 3; ++row)
        {
            for (int col = 0; col < 9; ++col)
            {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 0, 0, Slot.Section.INVENTORY));
            }
        }
        for (int col = 0; col < 9; ++col)
        {
            this.addSlot(new Slot(playerInventory, col, 0, 0, Slot.Section.HOTBAR));
        }
        inventoryEndIndex = slots.size();
    }

    @Override
    public boolean stillValid(@NotNull Player player)
    {
        return player.level().isClientSide() || com.wintercogs.beyonddimensions.util.InventoryHelper.containsExactStack(player, menuStack);
    }
}

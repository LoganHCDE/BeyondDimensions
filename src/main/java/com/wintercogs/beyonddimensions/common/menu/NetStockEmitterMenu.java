package com.wintercogs.beyonddimensions.common.menu;

import com.wintercogs.beyonddimensions.api.machine.Machine;
import com.wintercogs.beyonddimensions.api.menu.BdMenuActions;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.common.block.entity.NetStockEmitterBlockEntity;
import com.wintercogs.beyonddimensions.common.menu.machine.MachineMenu;
import com.wintercogs.beyonddimensions.common.menu.machine.MachineSettingsSync;
import com.wintercogs.beyonddimensions.common.menu.sync.BDMenuResources;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.FlagStackTypedSlot;
import dev.compixel.forge.sync.MenuAction;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.sync.state.SyncCodecs;
import dev.compixel.sync.state.SyncSchema;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static com.wintercogs.beyonddimensions.common.init.BDMenus.Net_Stock_Emitter_Menu;

/**
 * Stock Emitter: one flag slot and player inventory; synchronizes threshold, network amount, and signal state
 */
public class NetStockEmitterMenu extends BDBaseMenu implements MachineMenu
{
    private final IStackHandler storage;

    public final NetStockEmitterBlockEntity be;

    // Values received by the client; the server reads the block entity directly.
    private long threshold;
    private long amount;
    private boolean emitting;

    private static final SyncSchema<NetStockEmitterMenu> SCHEMA =
            MachineSettingsSync.field(SyncSchema.<NetStockEmitterMenu>builder("beyonddimensions:stock_emitter", 1))
                    .field("value_threshold", SyncCodecs.LONG,
                            m -> m.player.level().isClientSide() ? m.threshold : m.be.getThreshold(),
                            (m, value) -> m.threshold = value)
                    .field("value_amount", SyncCodecs.LONG,
                            m -> m.player.level().isClientSide() ? m.amount : m.be.amount(),
                            (m, value) -> m.amount = value)
                    .field("value_emitting", SyncCodecs.BOOLEAN,
                            m -> m.player.level().isClientSide() ? m.emitting : m.be.shouldEmit(),
                            (m, value) -> m.emitting = value)
                    .build();

    private static final MenuAction<NetStockEmitterMenu, MachineSettingsSync.Change> SET_SETTING = MachineSettingsSync.action();

    private static final MenuAction<NetStockEmitterMenu, Long> SET_THRESHOLD = MenuAction.of("set_threshold",
            SyncCodecs.LONG, (m, player, value) -> {
                if (player.isSpectator() || value < 0)
                    return false;
                m.be.setThreshold(value);
                return true;
            });

    private final PendingValue<Long> requestedThreshold = new PendingValue<>();

    private final MachineSettingsSync.Mirror machineSettings = new MachineSettingsSync.Mirror();

    private final MenuSync<NetStockEmitterMenu> synchronization;

    @Override
    public MenuSync<NetStockEmitterMenu> menuSync()
    {
        return synchronization;
    }

    @Override
    public @Nullable Machine machine()
    {
        return be == null || be.isRemoved() ? null : be;
    }

    @Override
    public MachineSettingsSync.Mirror machineSettings()
    {
        return machineSettings;
    }

    public NetStockEmitterMenu(int id, Inventory playerInventory, FriendlyByteBuf data)
    {
        this(id, playerInventory, new StackHandler(1), (NetStockEmitterBlockEntity) playerInventory.player.level().getBlockEntity(data.readBlockPos()));
    }

    public NetStockEmitterMenu(int containerId, Inventory playerInventory, IStackHandler storage, NetStockEmitterBlockEntity be)
    {
        super(Net_Stock_Emitter_Menu.get(), containerId, playerInventory);

        this.be = be;
        this.storage = playerInventory.player.level().isClientSide() ? new StackHandler(1) : storage;

        addPlayerInv(playerInventory);
        this.addSlot(new FlagStackTypedSlot(this, this.storage, 0));
        synchronization = BdMenuActions.attach(this,
                commands().inventory(BDMenuResources.bind(this, SCHEMA)).action(SET_SETTING).action(SET_THRESHOLD).onActionResult(result -> requestedThreshold.answered(result, threshold)));
    }

    /**
     * Client: change a setting using the value supplied by the control, see {@link MachineSettingsSync#valueAt}
     */
    public boolean requestSetting(Identifier setting, long pick)
    {
        return MachineSettingsSync.request(this, synchronization, SET_SETTING, setting, pick);
    }

    /**
     * Client: change the threshold
     */
    public boolean requestThreshold(long value)
    {
        return value >= 0 && requestedThreshold.requested(value, synchronization.request(SET_THRESHOLD, value));
    }

    public long threshold()
    {
        return requestedThreshold.current(threshold);
    }

    /**
     * Amount of the flagged resource in the network
     */
    public long amount()
    {
        return amount;
    }

    public boolean emitting()
    {
        return emitting;
    }

    private void addPlayerInv(Inventory playerInventory)
    {
        // Add inventory and hotbar.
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
        return canReach(player, be);
    }
}

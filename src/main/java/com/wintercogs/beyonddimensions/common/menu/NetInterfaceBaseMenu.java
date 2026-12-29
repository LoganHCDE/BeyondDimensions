package com.wintercogs.beyonddimensions.common.menu;

import com.wintercogs.beyonddimensions.api.machine.Machine;
import com.wintercogs.beyonddimensions.api.machine.MachineSettings;
import com.wintercogs.beyonddimensions.api.menu.BdMenuActions;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.common.menu.machine.MachineMenu;
import com.wintercogs.beyonddimensions.common.menu.machine.MachineSettingsSync;
import com.wintercogs.beyonddimensions.common.menu.sync.BDMenuResources;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.FlagStackTypedSlot;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.OrderedStackTypedSlot;
import dev.compixel.forge.sync.MenuAction;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.slots.SlotTransferRoutes;
import dev.compixel.sync.state.SyncSchema;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static com.wintercogs.beyonddimensions.common.init.BDMenus.Net_Interface_Menu;

// Network Interface UI
// Manages a group of virtual slots and a group of flag slots.
public class NetInterfaceBaseMenu extends BDBaseMenu implements MachineMenu
{
    private static final SyncSchema<NetInterfaceBaseMenu> SYNC_SCHEMA =
            MachineSettingsSync.field(SyncSchema.<NetInterfaceBaseMenu>builder("beyonddimensions:interface", 2)).build();

    private static final MenuAction<NetInterfaceBaseMenu, MachineSettingsSync.Change> SET_SETTING = MachineSettingsSync.action();

    private final MachineSettingsSync.Mirror machineSettings = new MachineSettingsSync.Mirror();

    private final MenuSync<NetInterfaceBaseMenu> synchronization = BdMenuActions.attach(this, commands().inventory(BDMenuResources.bind(this, SYNC_SCHEMA)).action(SET_SETTING));

    @Override
    public MenuSync<NetInterfaceBaseMenu> menuSync()
    {
        return synchronization;
    }

    @Override
    public @Nullable Machine machine()
    {
        return player.level().isClientSide() || access instanceof ClientAccess ? null : access;
    }

    @Override
    public MachineSettingsSync.Mirror machineSettings()
    {
        return machineSettings;
    }

    /**
     * Client: change a setting using the value supplied by the control, see {@link MachineSettingsSync#valueAt}
     */
    public boolean requestSetting(Identifier setting, long pick)
    {
        return MachineSettingsSync.request(this, synchronization, SET_SETTING, setting, pick);
    }

    @Override
    protected SlotTransferRoutes createQuickMoveRoutes()
    {
        return SlotTransferRoutes.builder(slots.size())
                .group("player", inventoryStartIndex, inventoryEndIndex)
                .group("storage", vanillaQuickMoveStartIndex, vanillaQuickMoveEndIndex)
                .route("player", "storage")
                .route("storage", "player")
                .build();
    }


    public final StackHandler storage;
    public final StackHandler flagStorage;

    private final NetInterfaceAccess access;

    /**
     * Client constructor
     *
     * @param playerInventory player inventory
     */
    public NetInterfaceBaseMenu(int id, Inventory playerInventory, FriendlyByteBuf data)
    {
        this(id, playerInventory, data.readBlockPos());
    }

    public static NetInterfaceBaseMenu fromNetwork(int id, Inventory playerInventory, FriendlyByteBuf data)
    {
        if (data.readableBytes() == Long.BYTES)
        {
            return new NetInterfaceBaseMenu(id, playerInventory, data.readBlockPos());
        }

        if (data.readBoolean())
        {
            return NetInterfaceBaseMenu.mounted(id, playerInventory, data);
        }
        return new NetInterfaceBaseMenu(id, playerInventory, data.readBlockPos());
    }

    public static NetInterfaceBaseMenu mounted(int id, Inventory playerInventory, FriendlyByteBuf data)
    {
        return new NetInterfaceBaseMenu(id, playerInventory, new ClientAccess(data));
    }

    // Opening data contains only slot structure; the menu synchronizes resources and settings.
    public static void writeMountedOpeningData(FriendlyByteBuf data, NetInterfaceAccess access)
    {
        data.writeBoolean(true);
        data.writeVarInt(access.getStackHandler().getSlots());
        data.writeVarInt(access.getFakeStackHandler().getSlots());
    }

    public NetInterfaceBaseMenu(int id, Inventory playerInventory, BlockPos pos)
    {
        this(id, playerInventory, (NetInterfaceAccess) playerInventory.player.level().getBlockEntity(pos));
    }

    /**
     * Server constructor
     *
     * @param playerInventory player inventory
     */
    public NetInterfaceBaseMenu(int id, Inventory playerInventory, NetInterfaceAccess access)
    {
        super(Net_Interface_Menu.get(), id, playerInventory);

        // Initialize the flag container (slots handle synchronization).
        this.storage = access.getStackHandler();
        this.flagStorage = access.getFakeStackHandler();

        this.access = access;

        addPlayerInv(playerInventory);
        addStorageSlots();
        addFlagSlots();

    }

    public NetInterfaceAccess getAccess()
    {
        return this.access;
    }

    private void addStorageSlots()
    {
        // Dynamically add storage slots.
        vanillaQuickMoveStartIndex = this.slots.size();

        final int slotCount = storage.getSlots();
        for (int i = 0; i < slotCount; i++)
        {
            this.addSlot(new OrderedStackTypedSlot(this, storage, i, inventoryStartIndex, inventoryEndIndex, 0, 0));
        }

        vanillaQuickMoveEndIndex = this.slots.size();
    }

    private void addFlagSlots()
    {
        // Dynamically add flag slots.
        final int slotCount = flagStorage.getSlots();
        for (int i = 0; i < slotCount; i++)
        {
            this.addSlot(new FlagStackTypedSlot(this, flagStorage, i));
        }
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
        // An interface in a moving structure is not a block entity and checks this itself
        return access != null && access.isMenuValid() && (!(access instanceof BlockEntity be) || canReach(player, be));
    }

    // Client placeholder when opening an interface in a moving structure; the menu synchronizes settings.
    private static final class ClientAccess implements NetInterfaceAccess
    {
        private final StackHandler stackHandler;
        private final StackHandler fakeStackHandler;

        private ClientAccess(FriendlyByteBuf data)
        {
            // Slot count comes from the server-configured interface capacity; flag and resource slots correspond one to one.
            int slots = data.readVarInt();
            int flags = data.readVarInt();
            if (slots < 1 || slots > 27 || flags != slots)
                throw new IllegalArgumentException("Invalid interface slot structure");
            this.stackHandler = new StackHandler(slots);
            this.fakeStackHandler = new StackHandler(flags);
        }

        @Override
        public StackHandler getStackHandler()
        {
            return this.stackHandler;
        }

        @Override
        public StackHandler getFakeStackHandler()
        {
            return this.fakeStackHandler;
        }

        @Override
        public MachineSettings settings()
        {
            return MachineSettings.EMPTY;
        }

        @Override
        public void setSettings(MachineSettings settings)
        {
        }

        @Override
        public boolean canConfigureSides()
        {
            return false;
        }

        @Override
        public boolean isMenuValid()
        {
            return true;
        }

        @Override
        public void onMenuDataChanged()
        {
        }

    }

}

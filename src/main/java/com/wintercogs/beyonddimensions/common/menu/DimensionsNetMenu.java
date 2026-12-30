package com.wintercogs.beyonddimensions.common.menu;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.menu.BdMenuActions;
import com.wintercogs.beyonddimensions.api.menu.widget.MenuWidget;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchType;
import com.wintercogs.beyonddimensions.api.menu.workbench.StorageWorkbenchTypes;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.AbstractUnorderedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.UnorderedStackHandlerRemoveZero;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.common.menu.sync.BDMenuResources;
import com.wintercogs.beyonddimensions.common.menu.widget.ClientNetStorage;
import com.wintercogs.beyonddimensions.common.menu.widget.CraftingWidget;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedSlotGroupSync;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedStackTypedSlot;
import com.wintercogs.beyonddimensions.config.ClientConfigRuntime;
import com.wintercogs.beyonddimensions.util.MenuOpener;
import com.wintercogs.beyonddimensions.util.TooltipHelper;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.slots.SlotTransferRoutes;
import dev.compixel.sync.state.SyncCodecs;
import dev.compixel.sync.state.SyncSchema;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static com.wintercogs.beyonddimensions.common.init.BDMenus.Dimensions_Net_Menu;

/**
 * Menu used to open a dimensional network, handling synchronization and clicks
 */
public class DimensionsNetMenu extends BDBaseMenu
{
    private final MenuSync<DimensionsNetMenu> synchronization;

    @Override
    public MenuSync<DimensionsNetMenu> menuSync()
    {
        return synchronization;
    }

    @Override
    protected SlotTransferRoutes createQuickMoveRoutes()
    {
        var routes = SlotTransferRoutes.builder(slots.size())
                .group("player", inventoryStartIndex, inventoryEndIndex)
                .group("storage", storageStartIndex, storageEndIndex)
                .route("player", "storage")
                .route("storage", "player");
        for (MenuWidget widget : widgets())
            widget.addQuickMoveRoutes(routes);
        return routes.build();
    }

    /// Client data
    public int maxLines = 6; // Default size
    private int columns = 9;
    public int lineData = 0;// First row to render
    public int maxLineData = 0;// Maximum renderable row offset, the first row of the current page when scrolled to the end
    private String searchText = ""; // Client search input managed by the GUI; it must already be lowercase when passed in.
    public AbstractUnorderedStackHandler storage; // Both client and server use the RemoveZero version as actual storage.
    public @Nullable ClientNetStorage clientNetStorage;

    public boolean hasShiftDown = false;

    // Client mirror: owning network, written by the sync schema.
    private int clientNetworkId = DimensionsNet.NO_PRIMARY_NET_ID;
    private String clientNetworkName = "";

    private static final SyncSchema<DimensionsNetMenu> VIEW_SCHEMA = SyncSchema.<DimensionsNetMenu>builder("beyonddimensions:storage_view", 2)
            .field("network_id", SyncCodecs.INT,
                    m -> m.player.level().isClientSide() ? m.clientNetworkId : m.serverNet() == null ? DimensionsNet.NO_PRIMARY_NET_ID : m.serverNet().getId(),
                    (m, value) -> m.clientNetworkId = value)
            .field("network_name", SyncCodecs.STRING,
                    m -> m.player.level().isClientSide() ? m.clientNetworkName : m.serverNet() == null ? "" : m.serverNet().getCustomName(),
                    (m, value) -> m.clientNetworkName = value)
            .build();

    protected int storageStartIndex;
    protected int storageEndIndex;

    private static final StreamCodec<ByteBuf, List<Identifier>> WORKBENCH_IDS = Identifier.STREAM_CODEC.apply(ByteBufCodecs.list());

    // open constructs the menu on the server, where available workstations are determined for the player.
    private static final ThreadLocal<Boolean> OPENING = ThreadLocal.withInitial(() -> false);

    // Available workstations for this opening and their menu widgets for workstations with slots.
    private final List<Identifier> workbenches;
    private final Map<Identifier, MenuWidget> workbenchWidgets = new LinkedHashMap<>();


    /**
     * Client constructor
     *
     * @param playerInventory player inventory
     * @param data            opening data: available workstations determined by the server, see {@link #open}
     */
    public DimensionsNetMenu(int id, Inventory playerInventory, @Nullable FriendlyByteBuf data)
    {
        // Client function, so use a temporary Net.
        this(Dimensions_Net_Menu.get(), id, playerInventory, new UnorderedStackHandlerRemoveZero(AbstractUnorderedStackHandler.UiTimestampPolicy.NONE), readWorkbenches(data));
    }

    /**
     * Server constructor
     *
     * @param playerInventory player inventory
     * @param data            storage information
     */
    public DimensionsNetMenu(MenuType<?> menuType, int id, Inventory playerInventory, AbstractUnorderedStackHandler data)
    {
        this(menuType, id, playerInventory, data, null);
    }

    /**
     * @param workbenches available workstations read by the client from opening data; null on the server, where they are determined for the player
     */
    protected DimensionsNetMenu(MenuType<?> menuType, int id, Inventory playerInventory, AbstractUnorderedStackHandler data,
                                @Nullable List<Identifier> workbenches)
    {
        super(menuType, id, playerInventory);

        // Initialize the search scheme.
        if (player.level().isClientSide())
        {
            this.maxLines = ClientConfigRuntime.storageRows;
            this.searchText = ClientConfigRuntime.storageSearch;
        }

        // Initialize the dimensional network container.
        storage = data;
        if (player.level().isClientSide())
        {
            clientNetStorage = new ClientNetStorage(storage);
        }
        else
        {
            if (!player.isSpectator())
                PlayerWorkbenches.of(player).setGuest(!DimensionsNet.hasAnyNet(player));
            clientNetStorage = null;
        }

        addSlotGroupSync(new DisorderedSlotGroupSync(this, slotGroupSyncs.size(), storage)
        {
            @Override
            public void loadChange(List<Change> changes)
            {
                if (clientNetStorage != null)
                    clientNetStorage.checkSortTimes(changes);
                super.loadChange(changes);
            }

            @Override
            public void afterLoadChange(List<IStackKey<?>> changedKeys)
            {
                if (clientNetStorage != null)
                    clientNetStorage.sourceChanged(changedKeys);
                updateViewerStorage(hasShiftDown);
                var changedStacks = changedKeys.stream().map(storage::getStackByKey).filter(value -> !value.isEmpty()).toList();
                TooltipHelper.readAsCache(changedStacks, player, TooltipFlag.Default.NORMAL);
                TooltipHelper.readAsCache(changedStacks, player, TooltipFlag.Default.ADVANCED);
            }
        });

        // Add the player inventory and hotbar.
        addPlayerInv(playerInventory);

        // Add storage slots.
        addStorageSlots();
        synchronization = BdMenuActions.attach(this, commands().inventory(BDMenuResources.bind(this, VIEW_SCHEMA)));
        // Determine available workstations once on server open; the client builds the same widgets from opening data so slots correspond.
        // When opened without open, the client receives no result, so both sides attach all workstations.
        this.workbenches = workbenches != null ? workbenches
                : player instanceof ServerPlayer serverPlayer && OPENING.get() ? availableWorkbenches(serverPlayer)
                : StorageWorkbenchTypes.ids();
        for (Identifier workbench : this.workbenches)
        {
            StorageWorkbenchType type = Objects.requireNonNull(StorageWorkbenchTypes.get(workbench),
                    () -> "Storage workbench " + workbench + " is not registered on this side");
            MenuWidget widget = type.createWidget(this);
            if (widget != null)
                workbenchWidgets.put(workbench, addWidget(widget));
        }
        commands().workbenches(synchronization);
        for (MenuWidget widget : widgets())
            widget.addActions(synchronization);
    }

    /**
     * Open the storage menu: the server determines available workstations and sends them in opening data so both sides build the same widgets.
     * All storage menus must open here; menus opened another way skip this check and attach all workstations.
     */
    public static void open(Player player, MenuProvider provider)
    {
        MenuOpener.open(player, new MenuProvider()
        {
            @Override
            public @Nullable AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, @NotNull Player player)
            {
                OPENING.set(true);
                try
                {
                    return provider.createMenu(containerId, inventory, player);
                }
                finally
                {
                    OPENING.set(false);
                }
            }

            @Override
            public @NotNull Component getDisplayName()
            {
                return provider.getDisplayName();
            }

            @Override
            public boolean shouldTriggerClientSideContainerClosingOnOpen()
            {
                return provider.shouldTriggerClientSideContainerClosingOnOpen();
            }
        }, (menu, buf) -> WORKBENCH_IDS.encode(buf, menu instanceof DimensionsNetMenu storage ? storage.workbenches : List.of()));
    }

    // Opening or closing a workstation can move saved inputs even without a click.
    private static List<Identifier> availableWorkbenches(ServerPlayer player)
    {
        return player.isSpectator() ? List.of() : StorageWorkbenchTypes.availableFor(player);
    }

    // Available workstations in opening data; if not opened through open, data is empty and all registered workstations are used.
    protected static List<Identifier> readWorkbenches(@Nullable FriendlyByteBuf data)
    {
        if (data == null || !data.isReadable())
            return StorageWorkbenchTypes.ids();
        return List.copyOf(WORKBENCH_IDS.decode(data));
    }

    /**
     * Workstations available to the player for this opening, in dropdown order
     */
    public List<Identifier> workbenches()
    {
        return workbenches;
    }

    /**
     * Menu widget for {@code workbench}, or null if unavailable or without slots
     */
    public @Nullable MenuWidget workbenchWidget(Identifier workbench)
    {
        return workbenchWidgets.get(workbench);
    }

    /**
     * Crafting table: always included in the storage menu, even when the work area is collapsed
     */
    public CraftingWidget crafting()
    {
        return Objects.requireNonNull(widget(CraftingWidget.class), "The storage menu has no crafting widget");
    }

    // Add storage slots.
    protected void addStorageSlots()
    {
        // Add 99 rows by default and deactivate the rows that are not shown, so the number of rows can grow and shrink
        storageStartIndex = slots.size();
        vanillaQuickMoveStartIndex = storageStartIndex;
        if (player.level().isClientSide())
        {
            for (int row = 0; row < 99; ++row)
            {
                for (int col = 0; col < 9; ++col)
                {
                    DisorderedStackTypedSlot newSlot = new DisorderedStackTypedSlot(this, clientNetStorage, -1, inventoryStartIndex, inventoryEndIndex, 0, 0);
                    if (row >= getLines())
                        newSlot.setActive(false);
                    this.addSlot(newSlot);
                }
            }
        }
        else
        {
            for (int row = 0; row < 99; ++row)
            {
                for (int col = 0; col < 9; ++col)
                {
                    DisorderedStackTypedSlot newSlot = new DisorderedStackTypedSlot(this, storage, -1, inventoryStartIndex, inventoryEndIndex, 0, 0);
                    if (row >= getLines())
                        newSlot.setActive(false);
                    this.addSlot(newSlot);
                }
            }
        }
        storageEndIndex = slots.size();
        vanillaQuickMoveEndIndex = storageEndIndex;


    }

    // Add the player inventory.
    protected void addPlayerInv(Inventory playerInventory)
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

    // Function for scaling the UI, used to recalculate active slots; the screen layout determines slot positions.
    public void rebuildSlots()
    {
        int sSlotNum = 0;
        for (Slot slot : slots)
        {
            if (slot instanceof AbstractStackTypedSlot sSlot)
            {
                // Activate only slots that should currently be displayed.
                sSlot.setActive(sSlotNum < columns * getLines());
                sSlotNum++; // Process before incrementing to avoid a problem with the last slot.
            }
        }
    }


    // Indicate the maximum renderable rows.
    // Allows subclasses to override.
    public int getLines()
    {
        return maxLines;
    }

    public void setLines(int lines)
    {
        this.maxLines = Math.max(1, Math.min(lines, 891 / columns));
    }

    // Server: dimensional network owning the storage; returns null for temporary or networkless storage.
    protected @Nullable DimensionsNet serverNet()
    {
        return storage instanceof UnifiedStorage unified ? unified.getNet() : null;
    }

    // Client read interface

    /**
     * Starting index of storage slots in the menu (891 total)
     */
    public int getStorageStartIndex()
    {
        return storageStartIndex;
    }

    public int getStorageEndIndex()
    {
        return storageEndIndex;
    }

    /**
     * Owning network ID, or {@link DimensionsNet#NO_PRIMARY_NET_ID} if unknown
     */
    public int networkId()
    {
        return clientNetworkId;
    }

    /**
     * Display name of the owning network (custom or default name)
     */
    public Component networkName()
    {
        return DimensionsNet.getNetworkName(clientNetworkId, clientNetworkName);
    }

    /**
     * Synchronized raw custom name without the default title or network ID.
     */
    public String networkCustomName()
    {
        return clientNetworkName;
    }

    public int getColumns()
    {
        return columns;
    }

    /**
     * Client viewport: changes only displayed columns and rows; the 891 resource slots and their protocol indices remain unchanged
     */
    public void setViewport(int columns, int rows)
    {
        if (!player.level().isClientSide()) return;
        int fittedColumns = Math.max(1, Math.min(columns, 99));
        int fittedRows = Math.max(1, Math.min(rows, 891 / fittedColumns));
        if (this.columns == fittedColumns && getLines() == fittedRows) return;
        int firstVisible = lineData * this.columns;
        this.columns = fittedColumns;
        setLines(fittedRows);
        lineData = firstVisible / fittedColumns;
        rebuildSlots();
        buildIndexList();
    }

    /**
     * Client-only function, do not call on the server<br>
     * Update visual storage from the current client storage, then rebuild indices to refresh the display.
     * More expensive than buildIndexList; call only when actual storage is known to have changed.
     */
    public void updateViewerStorage(boolean onlyAmountUpdate)
    {
        if (clientNetStorage == null) return;

        clientNetStorage.resolvePendingOrAllUpdate(onlyAmountUpdate);
        if (!onlyAmountUpdate) buildIndexList();
    }


    /**
     * Call when actual storage cannot change but sorting may have changed
     */
    public void buildIndexList()
    {
        if (!this.player.level().isClientSide() || clientNetStorage == null)
        {
            return;
        }
        // 1. Build correct index data.
        List<Integer> indexes = clientNetStorage.buildSortedIndex(
                ClientConfigRuntime.storageSort,
                ClientConfigRuntime.storageUseSecondarySort ? ClientConfigRuntime.storageSecondarySort : null,
                ClientConfigRuntime.storageReverse);

        // 2. Build linedata.
        updateScrollLineData(indexes.size());
        // 3. Fill the index table: slots rotate by row, so scrolling one row changes only the outgoing and incoming rows.
        int lines = getLines();
        ArrayList<Integer> indexList = new ArrayList<>();
        for (int i = 0; i < lines * columns; i++)
        {
            int position = (lineData + displayRow(i / columns, lineData, lines)) * columns + i % columns;
            // Passing a nonexistent index makes the corresponding slot empty.
            indexList.add(position < indexes.size() ? indexes.get(position) : -1);
        }
        // Load the index table.
        loadIndexList(indexList);
    }

    /**
     * With lineData as the first row, the grid row where storage slot row slotRow appears.
     * The visible resource row lineData + k occupies slot row (lineData + k) % lines.
     */
    public static int displayRow(int slotRow, int lineData, int lines)
    {
        return Math.floorMod(slotRow - lineData, lines);
    }

    // Function on both sides, builds indices from the supplied list.
    // This function is not actually safe: all storage slots must have been added first.
    public void loadIndexList(ArrayList<Integer> list)
    {
        int listIndex = 0;
        for (int slotIndex = storageStartIndex; listIndex < list.size() && slotIndex < storageEndIndex; slotIndex++)
        {
            ((AbstractStackTypedSlot) slots.get(slotIndex)).setTheSlotIndex(list.get(listIndex));
            listIndex++;
        }
    }

    /**
     * Set this menu's searchText, converting it to lowercase using English locale conventions
     *
     * @param text input text
     */
    public void loadSearchText(String text)
    {
        if (clientNetStorage == null) return;

        this.searchText = text.toLowerCase(Locale.ENGLISH);
        this.clientNetStorage.setSearchText(searchText);
    }

    public void markForceAllUpdateClientView()
    {
        if (clientNetStorage == null) return;

        this.clientNetStorage.markForceAllUpdate();
    }

    /**
     * Switch category tabs (client only)
     */
    public void setCategory(ClientNetStorage.CategoryFilter filter)
    {
        if (clientNetStorage == null)
            return;

        this.clientNetStorage.setCategory(filter);
    }

    public void updateScrollLineData(int dataSize)
    {
        maxLineData = dataSize / columns;
        if (dataSize % columns != 0) // A nonzero remainder means another row is needed; add 1.
        {
            maxLineData++;
        }
        maxLineData -= getLines();
        maxLineData = Math.max(maxLineData, 0);
        lineData = Math.max(lineData, 0);
        lineData = Math.min(lineData, maxLineData);
    }


    /**
     * Server: the storage's network still exists and has not been deleted or merged away
     */
    protected boolean networkExists()
    {
        DimensionsNet net = serverNet();
        return net != null && !net.deleted;
    }

    /**
     * A page opened by shortcut is for network members only; deletion or loss of membership invalidates and closes it
     */
    @Override
    public boolean stillValid(@NotNull Player player)
    {
        if (player.level().isClientSide())
            return true;
        return networkExists() && serverNet().getPlayers().contains(player.getUUID());
    }

    @Override
    public void removed(@NotNull Player player)
    {
        super.removed(player);
        if (clientNetStorage != null)
            clientNetStorage.close();
    }
}


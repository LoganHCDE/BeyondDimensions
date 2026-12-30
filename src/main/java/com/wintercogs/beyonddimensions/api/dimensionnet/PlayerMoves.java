package com.wintercogs.beyonddimensions.api.dimensionnet;

import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Players who moved items into or out of another block. A hopper may connect that block to a network, and {@link NetSaves} saves networks
 * long before Minecraft saves the players. After a crash, the items would be in both files or in neither.
 */
@ApiStatus.Internal
public final class PlayerMoves
{
    // Minecraft needs up to ten seconds to save the chunk with the other block. A player file that is newer could lose the items.
    private static final long QUIET_TIME = TimeUnit.SECONDS.toNanos(10);
    private static final long LONGEST_WAIT = TimeUnit.SECONDS.toNanos(30);

    private static final Map<UUID, Moves> WAITING_PLAYERS = new LinkedHashMap<>();
    // Minecraft saves entities only together with all players. A newer file of someone who gave an item to one could lose that item.
    private static final Set<UUID> PLAYERS_LEFT_TO_AUTOSAVE = new HashSet<>();
    private static final Map<UUID, UUID> SINGLE_DROPS = new HashMap<>();

    private PlayerMoves()
    {
    }

    public static void onMenuOpened(ServerPlayer player, AbstractContainerMenu menu)
    {
        Consumer<ServerPlayer> action = actionForMoves(menu);
        if (action != null)
            menu.addSlotListener(new MoveListener(player, action));
    }

    /**
     * The item on the cursor returns to the inventory without a change in the closed screen
     */
    public static void onMenuClosing(ServerPlayer player, AbstractContainerMenu menu)
    {
        Consumer<ServerPlayer> action = menu.getCarried().isEmpty() ? null : actionForMoves(menu);
        if (action != null)
            action.accept(player);
    }

    /**
     * An item of this player went to an entity, or to a place that this mod does not know
     */
    public static void onItemGivenAway(ServerPlayer player)
    {
        WAITING_PLAYERS.remove(player.getUUID());
        SINGLE_DROPS.remove(player.getUUID());
        PLAYERS_LEFT_TO_AUTOSAVE.add(player.getUUID());
    }

    public static void onDrop(ServerPlayer player, ItemEntity drop)
    {
        UUID id = player.getUUID();
        boolean first = !PLAYERS_LEFT_TO_AUTOSAVE.contains(id);
        onItemGivenAway(player);
        if (first)
            SINGLE_DROPS.put(id, drop.getUUID());
    }

    // Only a block hopper saves its contents with the chunk. Keep waiting for the autosave if another
    // entity received an item too, or if the hopper did not take the entire stack.
    public static void onHopperPickup(ItemEntity drop)
    {
        if (SINGLE_DROPS.isEmpty() || !(drop.getOwner() instanceof ServerPlayer player))
            return;
        UUID id = player.getUUID();
        if (SINGLE_DROPS.remove(id, drop.getUUID()))
        {
            PLAYERS_LEFT_TO_AUTOSAVE.remove(id);
            onItemsMoved(player);
        }
    }

    public static void onAllPlayersSaved()
    {
        clear();
        NetSaves.onAllPlayersSaved();
    }

    static void onPlayerSaved(ServerPlayer player)
    {
        WAITING_PLAYERS.remove(player.getUUID());
    }

    static void onLogout(ServerPlayer player)
    {
        WAITING_PLAYERS.remove(player.getUUID());
        SINGLE_DROPS.remove(player.getUUID());
        PLAYERS_LEFT_TO_AUTOSAVE.remove(player.getUUID());
    }

    static void clear()
    {
        WAITING_PLAYERS.clear();
        SINGLE_DROPS.clear();
        PLAYERS_LEFT_TO_AUTOSAVE.clear();
    }

    /**
     * The player who has waited longest and can be saved now
     */
    static @Nullable ServerPlayer next(MinecraftServer server)
    {
        long now = System.nanoTime();
        for (Iterator<Map.Entry<UUID, Moves>> entries = WAITING_PLAYERS.entrySet().iterator(); entries.hasNext(); )
        {
            Map.Entry<UUID, Moves> entry = entries.next();
            if (!entry.getValue().isDue(now))
                continue;
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null)
                entries.remove();
            else if (!hasUnsavedItems(player))
                return player;
        }
        return null;
    }

    /**
     * Whether the player file would lack the item on the cursor, or items in a crafting grid or an anvil
     */
    static boolean hasUnsavedItems(ServerPlayer player)
    {
        AbstractContainerMenu menu = player.containerMenu;
        if (!menu.getCarried().isEmpty())
            return true;
        return !(menu instanceof BDBaseMenu) && menu.slots.stream().anyMatch(slot -> slot.hasItem()
                && slot.container != player.getInventory()
                && !(slot.container instanceof PlayerEnderChestContainer)
                && !(slot.container instanceof ResultContainer)
                && !isBlock(slot.container));
    }

    private static void onItemsMoved(ServerPlayer player)
    {
        if (PLAYERS_LEFT_TO_AUTOSAVE.contains(player.getUUID()))
            return;
        long now = System.nanoTime();
        WAITING_PLAYERS.merge(player.getUUID(), new Moves(now, now), (moves, move) -> new Moves(moves.first, now));
    }

    private static @Nullable Consumer<ServerPlayer> actionForMoves(AbstractContainerMenu menu)
    {
        // Include the player's retained workbench slots. Storage contents use a separate sync path.
        if (menu instanceof BDBaseMenu)
            return NetSaves::onNetUsed;
        if (menu.slots.stream().anyMatch(slot -> isBlock(slot.container)))
            return PlayerMoves::onItemsMoved;
        return isSavedWithPlayer(menu) ? null : PlayerMoves::onItemGivenAway;
    }

    private static boolean isBlock(Container container)
    {
        return container instanceof BlockEntity || container instanceof CompoundContainer;
    }

    // Ender chests are part of the player file, and the others return their items when they close
    private static boolean isSavedWithPlayer(AbstractContainerMenu menu)
    {
        return menu instanceof AbstractCraftingMenu || menu instanceof ItemCombinerMenu || menu instanceof StonecutterMenu
                || menu instanceof EnchantmentMenu || menu instanceof GrindstoneMenu || menu instanceof LoomMenu
                || menu instanceof CartographyTableMenu || menu instanceof MerchantMenu || menu instanceof BeaconMenu
                || menu.slots.stream().anyMatch(slot -> slot.container instanceof PlayerEnderChestContainer);
    }

    private record Moves(long first, long last)
    {
        private boolean isDue(long now)
        {
            return now - last >= QUIET_TIME || now - first >= LONGEST_WAIT;
        }
    }

    private record MoveListener(ServerPlayer player, Consumer<ServerPlayer> action) implements ContainerListener
    {
        @Override
        public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack stack)
        {
            if (menu instanceof BDBaseMenu || menu.getSlot(slot).container == player.getInventory())
                action.accept(player);
        }

        @Override
        public void dataChanged(AbstractContainerMenu menu, int id, int value)
        {
        }
    }
}

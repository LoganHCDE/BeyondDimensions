package com.wintercogs.beyonddimensions.common.menu.interaction;

import com.wintercogs.beyonddimensions.api.capability.helper.CapabilityHelper;
import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.IStackHandlerWrapper;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.menu.interaction.SlotClick;
import com.wintercogs.beyonddimensions.api.menu.interaction.SlotClick.Kind;
import com.wintercogs.beyonddimensions.api.menu.interaction.SlotInteractions;
import com.wintercogs.beyonddimensions.api.menu.widget.BatchCraftWidget;
import com.wintercogs.beyonddimensions.api.menu.widget.MenuWidget;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.StackKeyRegistry;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import com.wintercogs.beyonddimensions.common.init.BDTags;
import com.wintercogs.beyonddimensions.common.item.MatterCompressionBall;
import com.wintercogs.beyonddimensions.common.item.XpExchangeItem;
import com.wintercogs.beyonddimensions.common.menu.NetInterfaceBaseMenu;
import com.wintercogs.beyonddimensions.common.menu.widget.CraftingWidget;
import com.wintercogs.beyonddimensions.common.menu.widget.WorkstationWidget;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedStackTypedSlot;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.ItemCapInteractionBlackList;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import com.wintercogs.beyonddimensions.util.BDMath;
import com.wintercogs.beyonddimensions.util.ResourceTransfer;
import com.wintercogs.beyonddimensions.util.XpUtil;
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;

import java.util.*;
import java.util.function.ToLongFunction;
import java.util.stream.IntStream;

/**
 * Built-in BD slot interactions, registered in attempt order. Shift-click only transfers except on flag slots or when carrying a container.
 */
public final class BuiltinSlotInteractions
{
    private BuiltinSlotInteractions()
    {
    }

    /**
     * Called by {@link SlotInteractions} on first use; BD interactions are already registered when integration mods register theirs
     */
    public static void register()
    {
        add("flag_clear", c -> !c.drop() && c.kind() == Kind.FLAG && !c.clicked().isEmpty(), BuiltinSlotInteractions::clearFlag);
        add("flag_contents", c -> c.kind() == Kind.FLAG && c.clicked().isEmpty() && !c.carried().isEmpty() && c.isRight(),
                BuiltinSlotInteractions::flagContents);
        add("flag_item", c -> c.kind() == Kind.FLAG && c.clicked().isEmpty() && !c.carried().isEmpty() && c.isLeft(),
                BuiltinSlotInteractions::flagItem);
        // Space-left-click: all items in inventory (excluding hotbar) or hotbar, clicked resource type in storage, or all resources in this ordered storage.
        add("move_all_vanilla", c -> c.space() && c.isLeft() && inPlayerInventory(c), BuiltinSlotInteractions::moveAllVanilla);
        add("move_all_stored", c -> c.space() && c.isLeft() && c.kind() == Kind.STORAGE && !c.clicked().isEmpty(),
                BuiltinSlotInteractions::moveAll);
        add("move_all_ordered", c -> c.space() && c.isLeft() && c.kind() == Kind.ORDERED, BuiltinSlotInteractions::moveAllOrdered);
        // Space-left-click the output of a workstation that supports continuous crafting (crafting table or stonecutter): craft until inventory is full or ingredients run out.
        // Click its ingredient slot to clear ingredients and return items according to player preference.
        add("craft_all", c -> c.space() && c.isLeft() && isCraftResult(c), BuiltinSlotInteractions::craftAll);
        add("craft_grid_clear", c -> c.space() && c.isLeft() && isCraftInput(c), BuiltinSlotInteractions::clearCraftInputs);
        // Merge matching items in ordered slots first; the same applies to buckets, XP rods, and containers.
        add("ordered_merge", c -> click(c) && c.kind() == Kind.ORDERED && !c.clicked().isEmpty() && !c.carried().isEmpty()
                        && (c.isLeft() || c.isRight())
                        && c.clicked().key().isSameTypeSameComponents(new ItemStackKey(c.carried())),
                c -> c.slot().mayPlace(c.carried()) ? insertCarried(c) : take(c));
        // XP rod: right-click to deposit XP, left-click XP fluid to withdraw; left-click other resources to insert as usual.
        add("xp_rod", c -> click(c) && c.carried().getItem() instanceof XpExchangeItem
                        && (c.isRight() || c.isLeft() && isXp(c.clicked().key())),
                BuiltinSlotInteractions::xpRod);
        // Carrying a container (bucket, tank, battery, backpack and so on): left-click to fill it with the clicked resource, right-click to drain it into storage.
        // A normal click transfers one vanilla stack; Shift transfers until full, empty, or storage stops accepting.
        add("container_fill", c -> holdsContainer(c) && c.isLeft() && !c.clicked().isEmpty() && fillable(c),
                BuiltinSlotInteractions::fillContainer);
        add("container_empty", c -> holdsContainer(c) && c.isRight() && drainable(c),
                BuiltinSlotInteractions::emptyContainer);
        // Shift-double-left-click: all resources identical to the first clicked one in the inventory (including hotbar) or this ordered storage.
        add("quick_move_same_vanilla", c -> c.shift() && c.doubleClick() && c.isLeft() && inPlayerInventory(c),
                BuiltinSlotInteractions::quickMoveSameVanilla);
        add("quick_move_same_ordered", c -> c.shift() && c.doubleClick() && c.isLeft() && c.kind() == Kind.ORDERED,
                BuiltinSlotInteractions::quickMoveSameOrdered);
        add("drop", c -> c.drop() && c.kind() == Kind.STORAGE && c.carried().isEmpty()
                        && !c.clicked().isEmpty() && c.clicked().key() instanceof ItemStackKey && c.slot().mayPickup(c.player()),
                BuiltinSlotInteractions::drop);
        add("take", c -> click(c) && c.carried().isEmpty() && (c.isLeft() || c.isRight())
                        && c.clicked().key() instanceof ItemStackKey && c.slot().mayPickup(c.player()),
                BuiltinSlotInteractions::take);
        add("ordered_swap", c -> click(c) && c.kind() == Kind.ORDERED && c.isLeft() && !c.carried().isEmpty()
                        && c.clicked().key() instanceof ItemStackKey,
                BuiltinSlotInteractions::swap);
        // Storage grids always accept insertion; ordered slots accept it only when empty, with merge and swap handling populated slots.
        add("insert", c -> click(c) && !c.carried().isEmpty() && (c.isLeft() || c.isRight())
                        && (c.kind() == Kind.STORAGE || c.clicked().isEmpty())
                        && c.slot().mayPlace(c.carried()),
                BuiltinSlotInteractions::insertCarried);
        add("quick_move", c -> !c.drop() && c.isResource() && c.shift() && !c.clicked().isEmpty(), BuiltinSlotInteractions::quickMove);
        add("craft_stack", c -> !c.drop() && c.shift() && isCraftResult(c), BuiltinSlotInteractions::craftStack);
        // Shift-click output of other workstations (anvil, smithing table): repeatedly take output as in vanilla.
        add("workstation_result", c -> !c.drop() && c.shift() && isWorkstationResult(c), BuiltinSlotInteractions::takeResults);
        add("quick_move_vanilla", c -> !c.drop() && c.kind() == Kind.VANILLA && c.shift(), BuiltinSlotInteractions::quickMoveVanilla);
    }

    private interface Rule
    {
        boolean test(SlotClick click);
    }

    private interface Action
    {
        boolean run(SlotClick click);
    }

    private static void add(String name, Rule rule, Action action)
    {
        SlotInteractions.register(Identifier.fromNamespaceAndPath(BDConstants.MODID, name), new SlotInteractions.Interaction()
        {
            @Override
            public boolean applies(SlotClick click)
            {
                return rule.test(click);
            }

            @Override
            public boolean perform(SlotClick click)
            {
                return action.run(click);
            }
        }, SlotInteractions.last());
    }

    // Normal click without Shift on a resource slot.
    private static boolean click(SlotClick c)
    {
        return c.isResource() && !c.shift() && !c.drop();
    }

    // Holding an item not on the denylist over a resource slot; filling and draining each decide whether it can be used as a container.
    private static boolean holdsContainer(SlotClick c)
    {
        return c.isResource() && !c.carried().isEmpty() && !ItemCapInteractionBlackList.isInBlackList(c.carried().getItem());
    }

    // ---- Flag slots ----

    private static boolean clearFlag(SlotClick c)
    {
        c.typedSlot().setStackDirectly(ItemStackKey.EMPTY, 0);
        return true;
    }

    // An XP rod flags XP fluid, another container flags its first content; otherwise do nothing.
    private static boolean flagContents(SlotClick c)
    {
        IStackKey<?> contents = ResourceContents.of(c.carried());
        if (contents != null)
            c.typedSlot().setStackDirectly(contents, 1);
        return true;
    }

    private static boolean flagItem(SlotClick c)
    {
        c.typedSlot().setStackDirectly(new ItemStackKey(c.carried()), 1);
        return true;
    }

    // ---- XP rod: right-click to deposit, left-click XP fluid to withdraw levels ----

    private static boolean xpRod(SlotClick c)
    {
        IStackKey<?> clicked = c.clicked().key();
        boolean xp = isXp(clicked);
        // XP can move without changing an inventory slot.
        NetSaves.onNetUsed(c.player());
        int levels = XpExchangeItem.getXpLevelPerAction(c.carried());
        if (c.isRight())
        {
            // Deposit into the clicked XP fluid, or into BD's XP fluid when clicking an empty slot or another resource in the storage grid.
            if (xp)
                depositXp(c, clicked, levels);
            else if (c.clicked().isEmpty() || c.kind() == Kind.STORAGE)
                depositXp(c, xpFluid(), levels);
        }
        else if (xp)
        {
            int maxXp = XpUtil.xpToGiveForLevels(c.player(), levels);
            int given = XpExchangeItem.extractExperience(c.storage(), (FluidStackKey) clicked, c.storageSlot(), maxXp);
            if (given > 0)
                XpUtil.changeExperience(c.player(), given);
        }
        return true;
    }

    // Fluids tagged c:experience.
    private static boolean isXp(IStackKey<?> key)
    {
        return key instanceof FluidStackKey fluid && fluid.hasTag(BDTags.C_EXPERIENCE);
    }

    private static void depositXp(SlotClick c, IStackKey<?> fluid, int levels)
    {
        int xp = XpUtil.xpToTakeForLevels(c.player(), levels);
        XpExchangeItem.storeExperience(c.player(), (amount, simulate) -> c.insert(fluid, amount, simulate).amount(), rest -> restore(c, fluid, rest), xp);
    }

    private static FluidStackKey xpFluid()
    {
        return new FluidStackKey(new FluidStack(BDFluids.XP_FLUID.source().get(), 1));
    }

    // ---- Carried container ----

    // Maximum transfer rounds per Shift-click; even inexhaustible containers (such as creative tanks) stop here.
    private static final int MAX_CONTAINER_ROUNDS = 256;

    // Whether the carried container can hold the clicked resource.
    private static boolean fillable(SlotClick c)
    {
        IStackKey<?> key = c.clicked().key();
        IStackHandlerWrapper<Object> handler = new HeldContainer(c.carried()).wrapper(key.getTypeId());
        long amount = bundleLimit(c.carried(), key, roundLimit(key.getVanillaMaxStackSize()));
        // Ignore slot count: an empty bundle has no slots but can accept items.
        return amount > 0L && handler != null && handler.insert(key.copyStackWithCount(amount), true) < amount
                || DropletTransfer.canFill(c, key);
    }

    // Whether the carried container has contents.
    private static boolean drainable(SlotClick c)
    {
        HeldContainer held = new HeldContainer(c.carried());
        for (Identifier typeId : CapabilityHelper.ItemCapabilityMap.keySet())
        {
            IStackHandlerWrapper<Object> handler = held.wrapper(typeId);
            if (handler == null)
                continue;
            for (int index = 0; index < handler.getSlots(); index++)
            {
                KeyAmount contents = StackKeyRegistry.getType(typeId).fromStackObject(handler.getStackInSlot(index));
                if (contents != null && !contents.isEmpty())
                    return true;
            }
        }
        return false;
    }

    // Left-click: fill the carried container with the clicked resource.
    private static boolean fillContainer(SlotClick c)
    {
        IStackKey<?> key = c.clicked().key();
        // Consume the click without depositing the empty bucket or stripping fluid components.
        if (key instanceof FluidStackKey fluid && c.carried().is(Items.BUCKET) && bucketOf(fluid).isEmpty())
            return true;
        long amount = roundLimit(c.shift() ? Long.MAX_VALUE : key.getVanillaMaxStackSize());
        for (int round = 0; round < rounds(c); round++)
            if (useOneContainer(c, held -> fillRound(c, held, key, amount)) <= 0)
                break;
        return true;
    }

    // Right-click: drain the carried container into the clicked storage.
    private static boolean emptyContainer(SlotClick c)
    {
        for (int round = 0; round < rounds(c); round++)
            if (useOneContainer(c, held -> drainRound(c, held, c.shift())) <= 0)
                break;
        return true;
    }

    private static int rounds(SlotClick c)
    {
        return c.shift() ? MAX_CONTAINER_ROUNDS : 1;
    }

    // Amounts in stack objects are mostly int, so one round cannot exceed that range.
    private static long roundLimit(long amount)
    {
        return Math.min(amount, Integer.MAX_VALUE);
    }

    // For a stack of containers, process one per round. Return the processed container to the cursor, or inventory if others remain. Return the transferred amount.
    private static long useOneContainer(SlotClick c, ToLongFunction<HeldContainer> round)
    {
        // Read the current carried item from the menu each round, since the previous round may have changed it.
        ItemStack carried = c.menu().getCarried();
        if (carried.isEmpty())
            return 0L;
        HeldContainer held = new HeldContainer(carried);
        // Take the container off the cursor first: a storage rule may close the menu, which returns whatever the cursor holds
        ItemStack rest = carried.copyWithCount(carried.getCount() - 1);
        c.setCarried(rest);
        long moved;
        try
        {
            moved = round.applyAsLong(held);
        }
        catch (RuntimeException | Error failure)
        {
            carry(c, carried.copyWithCount(1));
            throw failure;
        }
        if (moved <= 0L)
        {
            carry(c, carried.copyWithCount(1));
            return 0L;
        }
        if (rest.isEmpty())
            carry(c, held.stack().copy());
        else
            CraftingWidget.giveTo(c.player(), held.stack().copy());
        return moved;
    }

    // A bundle stores each insertion as one stack or merges it with the same type, regardless of stack limits, and oversized stacks cannot be extracted.
    // Limit each round to the stack limit; non-stackable items do not merge, so insert one per round. Other containers are unrestricted.
    private static long bundleLimit(ItemStack container, IStackKey<?> key, long amount)
    {
        BundleContents bundle = container.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle == null || !(key instanceof ItemStackKey item))
            return amount;
        ItemStack stack = item.copyStackWithCount(1);
        long held = 0L;
        if (stack.isStackable())
            for (ItemStackTemplate content : bundle.items())
                if (ItemStack.isSameItemSameComponents(content.create(), stack))
                    held = Math.max(held, content.count());
        return Math.clamp(stack.getMaxStackSize() - held, 0L, amount);
    }

    // Simulate how much storage can provide and the container can accept, then extract only what fits.
    private static long fillRound(SlotClick c, HeldContainer held, IStackKey<?> key, long amount)
    {
        IStackHandlerWrapper<Object> handler = held.wrapper(key.getTypeId());
        if (handler == null)
            return 0L;
        KeyAmount moved = fillFromSlot(c, key, bundleLimit(held.stack(), key, amount),
                offer -> offer.amount() - handler.insert(offer.key().copyStackWithCount(offer.amount()), true),
                taken -> handler.insert(taken.key().copyStackWithCount(taken.amount()), false));
        if (moved.isEmpty() && key instanceof FluidStackKey fluid)
            return DropletTransfer.fill(c, held, fluid, amount, (k, n) -> restore(c, k, n));
        return moved.amount();
    }

    // The handler works on a private copy. On failure discard that copy and refund the entire offer.
    static KeyAmount fillFromSlot(SlotClick c, IStackKey<?> key, long amount,
                                  ToLongFunction<KeyAmount> accepts, ToLongFunction<KeyAmount> place)
    {
        Throwable[] error = {null};
        KeyAmount moved = extractInto(c, key, amount, accepts, taken -> {
            try
            {
                return place.applyAsLong(taken);
            }
            catch (RuntimeException | Error failure)
            {
                error[0] = failure;
                return taken.amount();
            }
        });
        if (error[0] instanceof RuntimeException failure)
            throw failure;
        if (error[0] instanceof Error failure)
            throw failure;
        return moved;
    }

    // Drain the first container content storage can accept: simulate both sides, then drain only what fits.
    private static long drainRound(SlotClick c, HeldContainer held, boolean all)
    {
        for (Identifier typeId : CapabilityHelper.ItemCapabilityMap.keySet())
        {
            IStackHandlerWrapper<Object> handler = held.wrapper(typeId);
            if (handler == null)
                continue;
            for (int index = 0; index < handler.getSlots(); index++)
            {
                KeyAmount contents = StackKeyRegistry.getType(typeId).fromStackObject(handler.getStackInSlot(index));
                if (contents == null || contents.isEmpty())
                    continue;
                long amount = roundLimit(all ? Long.MAX_VALUE : Math.min(contents.amount(), contents.key().getVanillaMaxStackSize()));
                int slot = index;
                long[] given = {0L}; // Amount neither side can accept and given to the player; it has left the container and counts as drained.
                KeyAmount moved = ResourceTransfer.move(contents.key(), amount,
                        (key, n, simulate) -> new KeyAmount(key, handler.extract(slot, n, simulate)),
                        (key, n) ->
                        {
                            given[0] = handler.insert(slot, key.copyStackWithCount(n), false);
                            giveLeftover(c, key, given[0]);
                        },
                        offer -> offer.amount() - c.insert(offer.key(), offer.amount(), true).amount(),
                        taken -> c.insert(taken.key(), taken.amount(), false).amount());
                if (moved.amount() + given[0] > 0L)
                    return moved.amount() + given[0];
            }
        }
        return DropletTransfer.drain(c, held, all, (key, n) -> giveLeftover(c, key, n));
    }

    // ---- Drop, extract, insert, swap ----

    // Drop key: drop one from storage, or one stack with Ctrl, up to one vanilla stack.
    private static boolean drop(SlotClick c)
    {
        if (!(c.player() instanceof ServerPlayer player) || player.hasDisconnected())
            return true;
        ItemStackKey key = (ItemStackKey) c.clicked().key();
        long limit = c.ctrl() ? key.getVanillaMaxStackSize() : 1;
        extractInto(c, key, limit, KeyAmount::amount, taken -> {
            var dropped = player.drop(key.copyStackWithCount(taken.amount()), true, Prediction.SERVER_ONLY);
            if (dropped == null)
                return taken.amount();
            // A listener can collect and discard the drop before drop() returns.
            // The entity manager also knows about drops in chunks that are still loading.
            if (dropped.isRemoved() || player.level().getEntityManager().isLoaded(dropped.getUUID()))
                return 0L;
            return dropped.getItem().getCount();
        });
        return true;
    }

    // Left-click takes a stack, right-click half, and the right-click menu a specified amount, up to one vanilla stack.
    private static boolean take(SlotClick c)
    {
        ItemStackKey key = (ItemStackKey) c.clicked().key();
        int stack = BDMath.clampLongToInt(Math.min(c.clicked().amount(), key.getVanillaMaxStackSize()));
        int amount = c.requested() > 0 ? (int) Math.min(c.requested(), stack) : c.isLeft() ? stack : stack / 2 + (stack & 1);
        if (!c.carried().isEmpty())
        {
            if (!c.slot().mayPickup(c.player())) return true;
            amount = Math.min(stack, c.carried().getMaxStackSize() - c.carried().getCount());
            if (amount <= 0) return true;
        }
        KeyAmount taken = c.extract(key, amount, false);
        if (!taken.isEmpty() && taken.toStack() instanceof ItemStack item)
        {
            carry(c, item);
            c.slot().onTake(c.player(), item);
        }
        return true;
    }

    // Left-click inserts the whole stack; right-click inserts one.
    private static boolean insertCarried(SlotClick c)
    {
        ItemStack carried = c.carried();
        int count = c.isLeft() ? carried.getCount() : 1;
        // Take the items off the cursor first: a storage rule may close the menu, which returns whatever the cursor holds
        c.setCarried(carried.copyWithCount(carried.getCount() - count));
        carry(c, insertFromCursor(c, carried, count));
        return true;
    }

    private static ItemStack insertFromCursor(SlotClick c, ItemStack carried, int count)
    {
        try
        {
            return carried.copyWithCount((int) c.insert(new ItemStackKey(carried), count, false).amount());
        }
        catch (RuntimeException | Error failure)
        {
            carry(c, carried.copyWithCount(count));
            throw failure;
        }
    }

    // Put a stack on the cursor. Give it to the player instead if the menu has closed or the cursor holds something else by now.
    private static void carry(SlotClick c, ItemStack stack)
    {
        if (stack.isEmpty())
            return;
        ItemStack held = c.menu().getCarried();
        int limit = Math.max(stack.getMaxStackSize(), c.carried().getCount());
        if (c.player().containerMenu == c.menu() && (held.isEmpty()
                || ItemStack.isSameItemSameComponents(held, stack) && held.getCount() + stack.getCount() <= limit))
            c.setCarried(stack.copyWithCount(held.getCount() + stack.getCount()));
        else
            CraftingWidget.giveTo(c.player(), stack);
    }

    // Swap the carried item with a different item in an ordered slot only if both fit in full.
    private static boolean swap(SlotClick c)
    {
        ItemStack carried = c.carried();
        KeyAmount inSlot = c.clicked();
        if (carried.getCount() > c.typedSlot().getSlotCap() || inSlot.amount() > inSlot.key().getVanillaMaxStackSize())
            return true;
        // Leave the slot untouched if it rejects the carried item: its contents may also no longer be allowed and could not be returned after extraction.
        if (!c.storage().isStackValid(c.storageSlot(), new ItemStackKey(carried)))
            return true;
        KeyAmount taken = c.extract(inSlot.key(), inSlot.amount(), false);
        if (c.insert(new ItemStackKey(carried), carried.getCount(), true).isEmpty() && taken.key() instanceof ItemStackKey item)
        {
            c.setCarried(ItemStack.EMPTY);
            ItemStack left;
            try
            {
                left = insertFromCursor(c, carried, carried.getCount());
            }
            finally
            {
                carry(c, item.copyStackWithCount(taken.amount()));
            }
            carry(c, left);
        }
        else
        {
            restore(c, taken.key(), taken.amount());
        }
        return true;
    }

    // ---- Shift transfer ----

    // Move resource slot contents to target slots along menu routes; fluids enter vanilla slots as buckets, at most one per transfer.
    private static boolean quickMove(SlotClick c)
    {
        move(c, new KeyAmount(c.clicked().key(), Math.min(c.sent().amount(), c.clicked().amount())));
        return true;
    }

    private static void move(SlotClick c, KeyAmount moving)
    {
        List<Integer> targets = quickMoveTargets(c);
        if (targets.isEmpty())
            return;
        for (int targetIndex : matchingFirst(c, moving.key(), targets))
        {
            if (moving.isEmpty())
                break;
            Slot target = c.menu().slots.get(targetIndex);
            KeyAmount moved;
            if (target instanceof AbstractStackTypedSlot typed)
            {
                moved = extractInto(c, moving.key(), moving.amount(),
                        offer -> offer.amount() - typed.safeInsert(offer.key(), offer.amount(), true).amount(),
                        taken -> typed.safeInsert(taken.key(), taken.amount(), false).amount());
            }
            else if (moving.key() instanceof ItemStackKey)
            {
                moved = extractInto(c, moving.key(), moving.amount(),
                        offer -> offer.toStack() instanceof ItemStack stack ? accepts(target, stack) : 0L,
                        taken -> taken.toStack() instanceof ItemStack stack ? target.safeInsert(stack).getCount() : taken.amount());
            }
            else if (moving.key() instanceof FluidStackKey fluid && !bucketOf(fluid).isEmpty())
            {
                if (fillBucketInto(c, fluid, target))
                    break;
                continue;
            }
            else
            {
                continue;
            }
            moving = new KeyAmount(moving.key(), moving.amount() - moved.amount());
        }
        c.typedSlot().setChanged();
    }

    // Extract from the clicked resource slot for transfer: simulate supply and acceptance, then extract only what fits.
    private static KeyAmount extractInto(SlotClick c, IStackKey<?> key, long amount, ToLongFunction<KeyAmount> accepts, ToLongFunction<KeyAmount> place)
    {
        if (c.kind() == Kind.STORAGE && c.storage() instanceof UnifiedStorage storage)
            return storage.extractInto(key, amount, false, accepts, place);
        KeyAmount moved = ResourceTransfer.move(key, amount, c::extract, (k, n) -> restore(c, k, n), accepts, place);
        if (!moved.isEmpty() && key instanceof ItemStackKey item)
            c.slot().onTake(c.player(), item.copyStackWithCount(moved.amount()));
        return moved;
    }

    // Return resources the recipient did not accept to the clicked resource slot.
    private static void restore(SlotClick c, IStackKey<?> key, long amount)
    {
        if (c.typedSlot().getStorage() instanceof UnifiedStorage storage)
            storage.putBack(key, amount);
        else if (c.kind() == Kind.ORDERED)
        {
            // A refund can go back to an output slot even though the player cannot insert there.
            giveLeftover(c, key, c.typedSlot().getStorage().insert(c.storageSlot(), key, amount, false).amount());
        }
        else
            giveLeftover(c, key, c.insert(key, amount, false).amount());
    }

    // Wrap resources neither side can accept in a matter orb and give it to the player; do not discard them.
    private static void giveLeftover(SlotClick c, IStackKey<?> key, long amount)
    {
        if (amount > 0L)
            CraftingWidget.giveTo(c.player(), MatterCompressionBall.holding(key, amount));
    }

    // Vanilla slots cannot simulate insertion: check whether the slot permits it, then simulate using the container's item handler and return the accepted amount.
    // The slot can have a lower limit than its container. Read it first, as the simulation changes the container until it ends.
    private static long accepts(Slot slot, ItemStack stack)
    {
        if (stack.isEmpty() || !slot.mayPlace(stack))
            return 0L;
        int room = Math.min(stack.getCount(), slot.getMaxStackSize(stack) - slot.getItem().getCount());
        if (room <= 0)
            return 0L;
        try (Transaction tx = Transaction.openOuter())
        {
            return ContainerStorage.of(slot.container, null).getSlot(slot.getContainerSlot()).insert(ItemVariant.of(stack), room, tx);
        }
    }

    // Bucket containing this fluid, or empty if there is no corresponding bucket. A bucket cannot hold the fluid's extra components.
    private static ItemStack bucketOf(FluidStackKey fluid)
    {
        if (!fluid.equals(new FluidStackKey(new FluidStack(fluid.getSource(), 1))))
            return ItemStack.EMPTY;
        return BuiltInRegistries.ITEM.getOptional(fluid.getSource().getBucket()).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    // Extract an empty bucket and a bucket of fluid from storage and put the filled bucket in the target slot; change nothing if any of the three fails. Return whether filling succeeded.
    private static boolean fillBucketInto(SlotClick c, FluidStackKey fluid, Slot target)
    {
        ItemStackKey bucket = new ItemStackKey(new ItemStack(Items.BUCKET));
        ItemStack filled = bucketOf(fluid);
        if (accepts(target, filled) < 1)
            return false;
        if (c.storage() instanceof UnifiedStorage storage)
        {
            if (!storage.extractAll(List.of(new KeyAmount(fluid, 1000), new KeyAmount(bucket, 1))))
                return false;
        }
        else
        {
            // The slots of a Network Interface have no rules, so what the simulation offers is there
            if (c.extract(fluid, 1000, true).amount() < 1000 || c.storage().extract(bucket, 1, true, false).isEmpty())
                return false;
            c.extract(fluid, 1000, false);
            c.storage().extract(bucket, 1, false, false);
        }
        ItemStack left = target.safeInsert(filled);
        if (!left.isEmpty())
            CraftingWidget.giveTo(c.player(), left);
        return true;
    }

    private static List<Integer> quickMoveTargets(SlotClick c)
    {
        AbstractStackTypedSlot slot = c.typedSlot();
        // Storage grids and Network Interfaces transfer along routes declared by the menu; other ordered slots use their own target ranges.
        if (c.kind() == Kind.STORAGE || c.menu() instanceof NetInterfaceBaseMenu)
            return c.menu().quickMoveRoutes().targets(slot.index);
        int start = slot.quickMoveStart(), end = slot.quickMoveEnd();
        return start >= 0 && start < end ? IntStream.range(start, end).boxed().toList() : List.of();
    }

    // Shift transfer from vanilla slots (inventory, crafting grid, etc.) uses the server slot item, not the client item.
    // Other mods may have changed client data, such as Apotheosis adding gem socket UUIDs for tooltips.
    private static boolean quickMoveVanilla(SlotClick c)
    {
        moveVanilla(c, c.slot().index);
        return true;
    }

    // Send items from one vanilla slot to the next stop on its Shift route, extracting only what fits.
    private static void moveVanilla(SlotClick c, int index)
    {
        Slot slot = c.menu().slots.get(index);
        List<Integer> targets = c.menu().quickMoveRoutes().targets(index);
        ItemStack stack = slot.getItem();
        int fits = stack.getCount() - insertInto(c, stack, targets, true).getCount();
        if (fits > 0)
            putAway(c, slot.safeTake(fits, Integer.MAX_VALUE, c.player()), targets);
    }

    // As in vanilla, fill stacks of the same item before empty slots. Reorder only neighbouring slots of one container, so the order of the containers stays.
    private static List<Integer> matchingFirst(SlotClick c, IStackKey<?> key, List<Integer> targets)
    {
        if (!(key instanceof ItemStackKey item))
            return targets;
        List<Integer> ordered = new ArrayList<>(targets.size());
        List<Integer> others = new ArrayList<>();
        Object container = null;
        for (int index : targets)
        {
            Slot slot = c.menu().slots.get(index);
            Object current = slot instanceof AbstractStackTypedSlot typed ? typed.getStorage() : slot.container;
            if (current != container)
            {
                ordered.addAll(others);
                others.clear();
                container = current;
            }
            boolean same = !(slot instanceof AbstractStackTypedSlot) && ItemStack.isSameItemSameComponents(slot.getItem(), item.getReadOnlyStack());
            (same ? ordered : others).add(index);
        }
        ordered.addAll(others);
        return ordered;
    }

    // Insert into targets in order and return the excess; simulate only calculates. Insert once for unordered slots sharing storage.
    private static ItemStack insertInto(SlotClick c, ItemStack stack, List<Integer> targets, boolean simulate)
    {
        ItemStack remaining = stack.copy();
        Set<Object> storages = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int index : matchingFirst(c, new ItemStackKey(stack), targets))
        {
            if (remaining.isEmpty())
                break;
            Slot target = c.menu().slots.get(index);
            if (target instanceof AbstractStackTypedSlot typed)
            {
                // A storage rule can end access while a click runs, so ask before each stack
                if (typed.getStorage() instanceof UnifiedStorage && !c.menu().mayReturnToStorage(c.player()))
                    continue;
                if (typed.isOrdered() || storages.add(typed.getStorage()))
                    remaining.setCount((int) typed.safeInsert(new ItemStackKey(remaining), remaining.getCount(), simulate).amount());
            }
            else if (simulate)
                remaining.shrink((int) accepts(target, remaining));
            else
                remaining = target.safeInsert(remaining);
        }
        return remaining;
    }

    // Insert into targets; give the player any excess caused by a mismatch between simulation and actual insertion.
    private static void putAway(SlotClick c, ItemStack stack, List<Integer> targets)
    {
        ItemStack left = insertInto(c, stack, targets, false);
        if (!left.isEmpty())
            CraftingWidget.giveTo(c.player(), left);
    }

    private static List<Integer> inventorySlots(SlotClick c)
    {
        return IntStream.range(c.menu().inventoryStartIndex, c.menu().inventoryEndIndex).boxed().toList();
    }

    // ---- Continuous crafting ----

    // The continuous crafting workstation containing the clicked slot, or null if it belongs to none.
    private static BatchCraftWidget batchCraft(SlotClick c)
    {
        for (MenuWidget widget : c.menu().widgets())
        {
            if (widget instanceof BatchCraftWidget batch && (batch.isResultSlot(c.slot().index) || batch.inputSlots().contains(c.slot())))
                return batch;
        }
        return null;
    }

    private static boolean isCraftResult(SlotClick c)
    {
        return batchCraft(c) instanceof BatchCraftWidget batch && batch.isResultSlot(c.slot().index);
    }

    private static boolean isCraftInput(SlotClick c)
    {
        return batchCraft(c) instanceof BatchCraftWidget batch && !batch.isResultSlot(c.slot().index);
    }

    // Shift-click output to craft one stack: insert into inventory first, then send excess along the Shift route.
    private static boolean craftStack(SlotClick c)
    {
        if (batchCraft(c) instanceof BatchCraftWidget batch && !c.clicked().isEmpty())
        {
            ItemStack product = c.slot().getItem();
            List<Integer> targets = new ArrayList<>(inventorySlots(c));
            targets.addAll(c.menu().quickMoveRoutes().targets(c.slot().index));
            craft(c, batch, product.getMaxStackSize() / product.getCount(), targets);
        }
        return true;
    }

    // Space-left-click output to craft continuously into inventory until full, ingredients run out, or the recipe changes.
    private static boolean craftAll(SlotClick c)
    {
        if (batchCraft(c) instanceof BatchCraftWidget batch && !c.clicked().isEmpty())
        {
            ItemStack product = c.slot().getItem();
            craft(c, batch, inventorySlots(c).size() * product.getMaxStackSize() / product.getCount(), inventorySlots(c));
        }
        return true;
    }

    // Craft up to times times from the output slot: take and craft one output only if it fits entirely in targets; stop if it changes or does not fit.
    private static void craft(SlotClick c, BatchCraftWidget batch, int times, List<Integer> targets)
    {
        Slot result = c.slot();
        ItemStack first = result.getItem().copy();
        batch.craftBatch(() -> {
            for (int i = 0; i < times; i++)
            {
                ItemStack product = result.getItem();
                if (!ItemStack.isSameItemSameComponents(product, first) || !insertInto(c, product, targets, true).isEmpty())
                    return;
                ItemStack crafted = result.safeTake(product.getCount(), Integer.MAX_VALUE, c.player());
                if (crafted.isEmpty())
                    return;
                putAway(c, crafted, targets);
                if (!c.menu().stillValid(c.player()))
                    return;
            }
        });
    }

    private static boolean clearCraftInputs(SlotClick c)
    {
        if (batchCraft(c) instanceof BatchCraftWidget batch)
            batch.clearItems(PlayerWorkbenches.of(c.player()).returnToStorage());
        return true;
    }

    // ---- Workstation ----

    private static boolean isWorkstationResult(SlotClick c)
    {
        for (MenuWidget widget : c.menu().widgets())
        {
            if (widget instanceof WorkstationWidget<?> station && station.isResultSlot(c.slot().index))
                return true;
        }
        return false;
    }

    // Repeatedly take output along its Shift route, consuming ingredients as in vanilla each time; stop if output changes, does not fit, or reaches a stack.
    private static boolean takeResults(SlotClick c)
    {
        if (c.clicked().isEmpty())
            return true;
        Slot result = c.slot();
        ItemStack first = result.getItem().copy();
        List<Integer> targets = c.menu().quickMoveRoutes().targets(result.index);
        int times = Math.max(1, first.getMaxStackSize() / first.getCount());
        for (int i = 0; i < times; i++)
        {
            ItemStack product = result.getItem();
            if (product.isEmpty() || !ItemStack.isSameItemSameComponents(product, first) || !insertInto(c, product, targets, true).isEmpty())
                break;
            ItemStack taken = result.safeTake(product.getCount(), Integer.MAX_VALUE, c.player());
            if (taken.isEmpty())
                break;
            putAway(c, taken, targets);
            if (!c.menu().stillValid(c.player()))
                break;
        }
        return true;
    }

    // ---- Batch transfer: send each slot to the next stop on its own Shift route ----

    private static boolean inPlayerInventory(SlotClick c)
    {
        int index = c.slot().index;
        return c.kind() == Kind.VANILLA && index >= c.menu().inventoryStartIndex && index < c.menu().inventoryEndIndex;
    }

    private static boolean inHotbar(Slot slot)
    {
        return slot.container instanceof Inventory && Inventory.isHotbarSlot(slot.getContainerSlot());
    }

    // Clicking the hotbar transfers the entire hotbar; clicking the rest of inventory transfers that part.
    private static boolean moveAllVanilla(SlotClick c)
    {
        boolean hotbar = inHotbar(c.slot());
        for (int index = c.menu().inventoryStartIndex; index < c.menu().inventoryEndIndex; index++)
            if (inHotbar(c.menu().slots.get(index)) == hotbar)
                moveVanilla(c, index);
        return true;
    }

    // Every stack in inventory and hotbar identical to the first clicked item. The first click already emptied its slot, so use the client-provided item to find matches.
    // If another mod changed its data, no identical stacks are found and only the first stack transfers.
    private static boolean quickMoveSameVanilla(SlotClick c)
    {
        IStackKey<?> key = c.sent().key();
        if (key.isEmpty())
            return false;
        for (int index = c.menu().inventoryStartIndex; index < c.menu().inventoryEndIndex; index++)
            if (key.equals(new ItemStackKey(c.menu().slots.get(index).getItem())))
                moveVanilla(c, index);
        return true;
    }

    // Repeatedly transfer this slot's resource until empty or the next stop cannot accept more.
    private static boolean moveAll(SlotClick c)
    {
        IStackKey<?> key = c.clicked().key();
        for (long before = available(c, key); before > 0; )
        {
            move(c, new KeyAmount(key, Math.min(before, key.getVanillaMaxStackSize())));
            long after = available(c, key);
            if (after >= before)
                break;
            before = after;
        }
        return true;
    }

    private static long available(SlotClick c, IStackKey<?> key)
    {
        if (c.kind() == Kind.STORAGE)
            return c.storage().getStackByKey(key).amount();
        KeyAmount inSlot = c.typedSlot().getStack();
        return key.equals(inSlot.key()) ? inSlot.amount() : 0;
    }

    private static boolean moveAllOrdered(SlotClick c)
    {
        for (AbstractStackTypedSlot slot : orderedStorageSlots(c))
            moveAll(at(c, slot));
        return true;
    }

    // Every slot in this ordered storage with a resource identical to the first clicked one; the first click may have emptied that slot.
    private static boolean quickMoveSameOrdered(SlotClick c)
    {
        IStackKey<?> key = c.sent().key().isEmpty() ? c.clicked().key() : c.sent().key();
        if (key.isEmpty())
            return false;
        for (AbstractStackTypedSlot slot : orderedStorageSlots(c))
            if (key.equals(slot.getStack().key()))
                moveAll(at(c, slot));
        return true;
    }

    // All slots in the same ordered storage as the clicked ordered slot.
    private static List<AbstractStackTypedSlot> orderedStorageSlots(SlotClick c)
    {
        List<AbstractStackTypedSlot> slots = new ArrayList<>();
        for (Slot slot : c.menu().slots)
            if (slot instanceof AbstractStackTypedSlot typed && !typed.isFake() && !(typed instanceof DisorderedStackTypedSlot)
                    && typed.getStorage() == c.storage())
                slots.add(typed);
        return slots;
    }

    // The same click lands on another slot.
    private static SlotClick at(SlotClick c, AbstractStackTypedSlot slot)
    {
        return SlotClick.of(c.menu(), c.player(), slot, slot.getStack(), c.button(), c.modifiers(), -1);
    }
}

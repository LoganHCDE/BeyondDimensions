package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.dimensionnet.rule.InsertPlan;
import com.wintercogs.beyonddimensions.api.dimensionnet.rule.UnifiedStorageRules;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.util.InventoryHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ContainerComponent;
import net.minecraft.world.item.component.DamageResistant;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MatterCompressionBall extends Item
{
    private static final Identifier UNCOMPRESS_RULE_ID = BeyondDimensions.makeId("uncompress_matter_ball");

    // Damage that does not destroy a matter orb lying on the ground, as it can hold everything a machine contained.
    private static final TagKey<DamageType> RESISTED_DAMAGE = TagKey.create(Registries.DAMAGE_TYPE, BeyondDimensions.makeId("matter_orb_resists"));

    /**
     * Maximum nesting depth of matter orbs, shulker boxes, bundles and other item containers; a container without another one inside counts as one layer. Saves with deeper nesting cannot be read.
     */
    public static final int MAX_NESTING = 16;

    public MatterCompressionBall(Properties properties)
    {
        super(properties.stacksTo(1).delayedComponent(DataComponents.DAMAGE_RESISTANT, MatterCompressionBall::resistance));
    }

    // A server with an older version of the mod does not send the tag, and joining it must still work.
    private static DamageResistant resistance(HolderLookup.Provider context)
    {
        HolderSet<DamageType> resisted = context.lookupOrThrow(Registries.DAMAGE_TYPE).get(RESISTED_DAMAGE).orElse(null);
        return new DamageResistant(resisted != null ? resisted : context.getOrThrow(DamageTypeTags.IS_FIRE));
    }

    /**
     * A matter orb containing one resource; a resource that {@link #staysUnpacked} is returned directly without wrapping it
     */
    public static ItemStack holding(IStackKey<?> key, long amount)
    {
        if (key instanceof ItemStackKey item && staysUnpacked(key))
            return item.copyStackWithCount(amount);
        ItemStack ball = new ItemStack(BDItems.MATTER_COMPRESS_BALL.get());
        ball.set(BDDataComponents.ISTACK_SLOTS.get(), List.of(new KeyAmount(key, amount)));
        return ball;
    }

    /**
     * Unpack matter orbs entering the dimensional network, including nested orbs; consume empty orbs directly
     */
    public static void registerStorageRule()
    {
        UnifiedStorageRules.insertMatching(UNCOMPRESS_RULE_ID, MatterCompressionBall::isBall, request -> {
            Map<IStackKey<?>, Long> contents = new LinkedHashMap<>();
            try
            {
                collectContents((ItemStackKey) request.key(), 1L, contents);
            }
            catch (ArithmeticException overflow)
            {
                return InsertPlan.reject();
            }
            InsertPlan plan = InsertPlan.convert(1L);
            contents.forEach(plan::add);
            return plan;
        });
    }

    // Check whether this is a matter orb.
    private static boolean isBall(IStackKey<?> key)
    {
        return key instanceof ItemStackKey itemKey && itemKey.getSource() instanceof MatterCompressionBall;
    }

    /**
     * Whether this resource can fit in a matter orb: an item already nested {@link #MAX_NESTING} layers cannot be wrapped again
     */
    public static boolean canBePacked(IStackKey<?> key)
    {
        return !(key instanceof ItemStackKey item) || nesting(item.getReadOnlyStack(), MAX_NESTING) < MAX_NESTING;
    }

    /**
     * Whether this resource leaves a machine as itself instead of inside a new matter orb: another matter orb, or an item nested too deep
     */
    public static boolean staysUnpacked(IStackKey<?> key)
    {
        return isBall(key) || !canBePacked(key);
    }

    // Count the layers of matter orbs and other item containers in this stack, or 0 if it holds nothing, up to limit.
    private static int nesting(ItemStack stack, int limit)
    {
        if (limit <= 0)
            return 0;
        int layers = stack.getItem() instanceof MatterCompressionBall ? 1 : 0;
        for (KeyAmount entry : stack.getOrDefault(BDDataComponents.ISTACK_SLOTS.get(), List.<KeyAmount>of()))
        {
            if (entry != null && entry.key() instanceof ItemStackKey item && !entry.isEmpty())
                layers = Math.max(layers, 1 + nesting(item.getReadOnlyStack(), limit - 1));
        }
        for (TypedDataComponent<?> component : stack.getComponents())
        {
            if (!(component.value() instanceof ContainerComponent<?> container))
                continue;
            for (ItemStack content : container.itemCopies().toList())
            {
                if (!content.isEmpty())
                    layers = Math.max(layers, 1 + nesting(content, limit - 1));
            }
        }
        return layers;
    }

    // Recursively collect matter orb contents.
    private static void collectContents(ItemStackKey ball, long count, Map<IStackKey<?>, Long> out)
    {
        List<KeyAmount> entries = ball.getReadOnlyStack().getOrDefault(BDDataComponents.ISTACK_SLOTS.get(), List.of());
        for (KeyAmount entry : entries)
        {
            if (entry == null || entry.isEmpty())
                continue;
            long amount = Math.multiplyExact(entry.amount(), count);
            if (isBall(entry.key()))
                collectContents((ItemStackKey) entry.key(), amount, out);
            else
                out.merge(entry.key(), amount, Math::addExact);
        }
    }

    @Override
    public @NotNull InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        ItemStack ballStack = player.getItemInHand(usedHand);
        List<KeyAmount> contents = ballStack.getOrDefault(BDDataComponents.ISTACK_SLOTS.get(), List.of());
        if (contents.isEmpty())
        {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide())
        {
            boolean transferToNetwork = player.isShiftKeyDown();
            DimensionsNet primaryNet = transferToNetwork ? DimensionsNet.getPrimaryNetFromPlayer(player) : null;
            UnifiedStorage networkStorage = primaryNet == null ? null : primaryNet.getUnifiedStorage();
            List<KeyAmount> remainingContents = new ArrayList<>();
            for (KeyAmount content : contents)
            {
                if (content == null || content.isEmpty()) continue;
                long remaining = content.key() instanceof ItemStackKey itemKey
                        ? transferItemToInventory(player, itemKey, content.amount()) : content.amount();
                if (remaining > 0L)
                    remainingContents.add(new KeyAmount(content.key(), remaining));
            }

            // Take the orb out of the hand while the network accepts its contents, as storage rules may move what the player holds.
            ItemStack ball = ballStack.split(1);
            NetSaves.onNetUsed(player);
            try
            {
                if (networkStorage != null)
                    remainingContents.replaceAll(content -> networkStorage.insert(content.key(), content.amount(), false));
            }
            finally
            {
                remainingContents.removeIf(KeyAmount::isEmpty);
                if (!remainingContents.isEmpty())
                {
                    ball.set(BDDataComponents.ISTACK_SLOTS.get(), remainingContents);
                    if (player.getItemInHand(usedHand).isEmpty())
                        player.setItemInHand(usedHand, ball);
                    else
                        player.getInventory().placeItemBackInInventory(ball, Prediction.SERVER_ONLY);
                }
            }
        }

        // Name the stack now in the hand, or the game clears the hand because the orb it held before is gone.
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER.heldItemTransformedTo(player.getItemInHand(usedHand));
    }

    private static long transferItemToInventory(Player player, ItemStackKey key, long amount)
    {
        long remaining = Math.max(0L, amount);
        while (remaining > 0L)
        {
            int request = (int) Math.min(Integer.MAX_VALUE, remaining);
            ItemStack leftover = InventoryHelper.transferToPlayerInventory(
                    player,
                    key.copyStackWithCount(request)
            );
            remaining = remaining - request + leftover.getCount();
            if (!leftover.isEmpty()) break;
        }
        return remaining;
    }
}

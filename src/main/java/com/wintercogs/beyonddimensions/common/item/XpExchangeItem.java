package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.NetSaves;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import com.wintercogs.beyonddimensions.common.machine.setting.XpTransferSpeedMode;
import com.wintercogs.beyonddimensions.common.menu.XpExchangeMenu;
import com.wintercogs.beyonddimensions.platform.FluidStack;
import com.wintercogs.beyonddimensions.util.BDMath;
import com.wintercogs.beyonddimensions.util.MenuOpener;
import com.wintercogs.beyonddimensions.util.XpUtil;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalFluidTags;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.ToLongBiFunction;

// XP Rod
public class XpExchangeItem extends NetedItem
{
    public static List<Fluid> xpFluids = new ArrayList<>();

    public XpExchangeItem(Properties properties)
    {
        super(properties.stacksTo(1)
                .component(BDDataComponents.XP_TRANSFER_SPEED_MODE, XpTransferSpeedMode.SLOW)
                .component(BDDataComponents.XP_TARGET_LEVEL, XpExchangeSettings.DEFAULT_TARGET_LEVEL)
                .component(BDDataComponents.XP_NET_KEEP_MODE, false));
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot)
    {
        super.inventoryTick(stack, level, entity, slot);
        XpExchangeSettings.ensureComponents(stack);
        if (xpFluids.isEmpty())
            xpFluids = getExperienceFluids(level);
        if (entity instanceof Player player && player.isAlive() && !player.isSpectator() && !level.isClientSide() && stack.getOrDefault(BDDataComponents.XP_NET_KEEP_MODE, false))
            keepXpLevel(stack, player, level);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay, Consumer<Component> tooltipAdder, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, tooltipDisplay, tooltipAdder, flag);
        String[] tooltipLines = Component.translatable("tooltip.beyonddimensions.item.xp_exchange").getString().split("\\n");
        for (String tooltipLine : tooltipLines)
        {
            tooltipAdder.accept(Component.literal(tooltipLine));
        }
    }

    // How many mb of experience fluid can one experience point produce?
    public static int getConversionRate()
    {
        return 20;
    }

    /**
     * Extract experience fluid in whole XP points. Extract by key when slot is -1, otherwise extract from the specified slot.
     * maxXp must already be limited by the player's remaining capacity; the return value will not exceed that budget.
     */
    public static int extractExperience(IStackHandler storage, FluidStackKey key, int slot, int maxXp)
    {
        if (maxXp <= 0)
            return 0;

        int conversionRate = getConversionRate();
        KeyAmount available = slot >= 0 ? storage.getStackBySlot(slot) : storage.getStackByKey(key);
        if (available.isEmpty())
            return 0;

        // Simulate extraction first, then extract only whole XP points, leaving any fraction below 1 XP in storage.
        long requestedXp = Math.min((long) maxXp, available.amount() / conversionRate);
        if (requestedXp <= 0)
            return 0;
        // A rule may allow less for the rounded amount than for the full one, so repeat until it gives out all of it.
        long gainedXp = requestedXp;
        for (int tries = 1; gainedXp > 0; tries++)
        {
            long offered = extract(storage, key, slot, gainedXp * conversionRate, true).amount() / conversionRate;
            if (offered >= gainedXp)
                break;
            // Halve the amount after some tries, or a rule that always gives a little less would need one try per point
            gainedXp = tries < 16 ? offered : Math.min(offered, gainedXp / 2);
        }
        if (gainedXp <= 0)
            return 0;
        KeyAmount extracted = extract(storage, key, slot, gainedXp * conversionRate, false);
        return (int) Math.min(gainedXp, extracted.amount() / conversionRate);
    }

    /**
     * Store XP of the player as fluid in whole points. A point that fits only in part stays with the player.
     *
     * @param insert inserts this much XP fluid, simulated or not, and returns what did not fit
     * @param putBack stores XP fluid regardless of rules and limits
     */
    public static void storeExperience(Player player, ToLongBiFunction<Long, Boolean> insert, LongConsumer putBack, int xp)
    {
        if (xp <= 0)
            return;
        long rate = getConversionRate();
        long points = (xp * rate - insert.applyAsLong(xp * rate, true)) / rate;
        // Rules may accept only fixed multiples, so check again after rounding
        if (points <= 0 || insert.applyAsLong(points * rate, true) > 0)
            return;
        // Take the points first: a storage rule may use the rod again while the network accepts the fluid.
        XpUtil.changeExperience(player, (int) -points);
        long left = insert.applyAsLong(points * rate, false);
        // A rule that depends on the player may now accept part of a point, which cannot go back to the player
        if (left % rate > 0)
            putBack.accept(left % rate);
        XpUtil.changeExperience(player, (int) (left / rate));
    }

    private static KeyAmount extract(IStackHandler storage, FluidStackKey key, int slot, long amount, boolean simulate)
    {
        return slot >= 0 ? storage.extract(slot, amount, simulate) : storage.extract(key, amount, simulate, false);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
            return super.use(level, player, usedHand);
        ItemStack itemstack = player.getItemInHand(usedHand);

        XpExchangeSettings.ensureComponents(itemstack);
        if (!level.isClientSide())
        {
            MenuOpener.open(player, new SimpleMenuProvider((containerId, inv, serverPlayer) ->
                            new XpExchangeMenu(containerId, inv, itemstack),
                            Component.translatable("menu.title.beyonddimensions.xp_exchange_menu")),
                    buf -> buf.writeEnum(usedHand));
        }

        return InteractionResult.SUCCESS;
    }

    private void keepXpLevel(ItemStack stack, Player player, Level level)
    {
        if (level.isClientSide()) return;

        DimensionsNet net = NetedItem.getNet(stack);
        if (net == null) return;

        final int targetLevel = getXpLevelPerAction(stack);
        final UnifiedStorage storage = net.getUnifiedStorage();

        // Experience fluid candidates: own XP fluid first, then all other fluids tagged C_EXPERIENCE.
        final Fluid canonicalXp = BDFluids.XP_FLUID.source().get();

        long needRemoveXp = XpUtil.xpAbove(player, targetLevel);
        long needAddXp = XpUtil.xpBelow(player, targetLevel);
        if (needRemoveXp > 0 || needAddXp > 0)
            NetSaves.onNetUsed(player);
        if (needRemoveXp > 0)
        {
            // Store excess XP as XP fluid.
            FluidStackKey xpFluid = new FluidStackKey(new FluidStack(canonicalXp, 1));
            storeExperience(player, (amount, simulate) -> storage.insert(xpFluid, amount, simulate).amount(), rest -> storage.putBack(xpFluid, rest), BDMath.clampLongToInt(needRemoveXp));
        }
        else if (needAddXp > 0)
        {
            // Extract from any experience fluid to bring the player as close to the target level as possible.
            int remainingXp = XpUtil.clampXpToGive(player, needAddXp);
            int gainedXpTotal = 0;

            for (Fluid f : xpFluids)
            {
                if (remainingXp <= 0) break;

                int gainedXp = extractExperience(storage, new FluidStackKey(new FluidStack(f, 1)), -1, remainingXp);

                gainedXpTotal += gainedXp;
                remainingXp -= gainedXp;
            }

            if (gainedXpTotal > 0)
            {
                XpUtil.changeExperience(player, gainedXpTotal);
            }
            // If storage lacks enough experience fluid, bring the player as close as possible and retry later.
        }
    }

    /**
     * Get experience fluid candidates: canonical first, then other tagged fluids without duplicates.
     */
    private List<Fluid> getExperienceFluids(Level level)
    {
        final Registry<Fluid> reg = level.registryAccess().lookupOrThrow(Registries.FLUID);
        final LinkedHashSet<Fluid> set = new LinkedHashSet<>();
        // Append all fluids tagged C_EXPERIENCE.
        reg.getTagOrEmpty(ConventionalFluidTags.EXPERIENCE).forEach(fluidHolder -> {
            set.add(fluidHolder.value());
        });

        return new ArrayList<>(set);
    }

    // Get the maximum experience level for this operation.
    public static int getXpLevelPerAction(ItemStack stack)
    {
        if (stack.getItem() instanceof XpExchangeItem)
        {
            XpExchangeSettings.ensureComponents(stack);
            return XpExchangeSettings.getTargetLevel(stack);
        }
        return 0;
    }
}

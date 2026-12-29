package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.capability.helper.wrapper.ItemHandlerWrapper;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.init.BDMachineTypes;
import com.wintercogs.beyonddimensions.common.machine.setting.FuzzyMode;
import com.wintercogs.beyonddimensions.common.machine.setting.ReceiveMode;
import com.wintercogs.beyonddimensions.common.menu.NetRestockerMenu;
import com.wintercogs.beyonddimensions.util.BDMath;
import com.wintercogs.beyonddimensions.util.MenuOpener;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class NetRestockerItem extends BaseMachineItem
{
    public static final int capacity = 41;

    public NetRestockerItem(Properties properties)
    {
        super(properties.stacksTo(1));
    }

    @Override
    public @NotNull InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        super.use(level, player, usedHand);
        ItemStack itemstack = player.getItemInHand(usedHand);
        if (usedHand != InteractionHand.MAIN_HAND || player.isShiftKeyDown())
        {
            return InteractionResult.FAIL;
        }

        if (!level.isClientSide())
        {
            MenuOpener.open(player, new SimpleMenuProvider((containerId, inv, serverPlayer) ->
                            new NetRestockerMenu(containerId, inv, itemstack),
                            Component.translatable("menu.title.beyonddimensions.restocker_menu")),
                    buf -> buf.writeEnum(usedHand));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void checkComponents(ItemStack stack)
    {
        super.checkComponents(stack);
        ensureSlots(stack, capacity);
    }

    @Override
    public MachineType machineType()
    {
        return BDMachineTypes.NET_RESTOCKER.get();
    }

    @Override
    public boolean shouldWork(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        return super.shouldWork(stack, level, entity, slot)
                && NetedItem.getNet(stack) != null;
    }

    @Override
    public void workContent(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        super.workContent(stack, level, entity, slot);

        UnifiedStorage storage = NetedItem.getNet(stack).getUnifiedStorage();
        List<KeyAmount> templates = stack.getOrDefault(BDDataComponents.ISTACK_SLOTS, new ArrayList<>());

        FuzzyMode fuzzyMode = settings(stack).get(BDMachineSettings.FUZZY.get());
        ReceiveMode receiveMode = settings(stack).get(BDMachineSettings.RECEIVE.get());

        if (entity instanceof Player player)
        {
            Inventory inventory = player.getInventory();
            boolean inventoryChanged = false;

            for (int templateSlot = 0; templateSlot < capacity && templateSlot < templates.size(); templateSlot++)
            {
                KeyAmount template = templates.get(templateSlot);

                ItemStack currentStack = getPlayerSlotStack(player, templateSlot);

                if (receiveMode == ReceiveMode.OPEN
                        && !currentStack.isEmpty()
                        && canRecycle(currentStack)
                        && !isBoundToWearer(player, templateSlot, currentStack)
                        && !slotMatchesTemplate(currentStack, template, fuzzyMode))
                {
                    ItemStackKey currentKey = new ItemStackKey(currentStack);
                    int accepted = currentStack.getCount() - BDMath.clampLongToInt(storage.insert(currentKey, currentStack.getCount(), true).amount());
                    if (accepted > 0)
                    {
                        // Take the items out first: storage rules may change the inventory while the network accepts them.
                        // Shrink the stack itself, as an armor slot refuses to be set to nothing.
                        currentStack.shrink(accepted);
                        setPlayerSlotStack(player, templateSlot, currentStack.isEmpty() ? ItemStack.EMPTY : currentStack);
                        long left = storage.insert(currentKey, accepted, false).amount();
                        if (left > 0L)
                            left = placeInPlayerSlot(player, templateSlot, new KeyAmount(currentKey, left));
                        if (left > 0L)
                            inventory.placeItemBackInInventory(currentKey.copyStackWithCount(left), Prediction.SERVER_ONLY);
                        inventoryChanged = true;
                        currentStack = getPlayerSlotStack(player, templateSlot);
                    }
                }

                if (!(template.key() instanceof ItemStackKey targetKey) || template.isEmpty())
                    continue;

                if (currentStack.isEmpty() && !canPlaceInPlayerTemplateSlot(player, templateSlot, targetKey.getReadOnlyStack()))
                    continue;

                // With fuzzy matching, a populated slot is topped up with the variant it already holds.
                if (!currentStack.isEmpty() && !slotMatchesTemplate(currentStack, template, fuzzyMode))
                    continue;
                ItemStackKey wanted = currentStack.isEmpty() ? targetKey : new ItemStackKey(currentStack);
                long missing = playerSlotLimit(templateSlot, wanted) - currentStack.getCount();
                if (missing <= 0L)
                    continue;

                int target = templateSlot;
                // A populated slot only receives the same item; choose variants by fuzzy matching only for an empty slot.
                KeyAmount moved = storage.extractInto(wanted, missing, currentStack.isEmpty() && fuzzyMode == FuzzyMode.ENABLE,
                        offer -> playerSlotAccepts(player, target, offer),
                        taken -> placeInPlayerSlot(player, target, taken));
                if (!moved.isEmpty())
                    inventoryChanged = true;
            }

            if (inventoryChanged)
            {
                inventory.setChanged();
            }
            return;
        }

        if (!(entity instanceof LivingEntity living))
            return;

        ResourceHandler<@NotNull ItemResource> handler = living.getCapability(Capabilities.Item.ENTITY);
        if (handler == null)
            handler = living.getCapability(Capabilities.Item.ENTITY_AUTOMATION, null);
        if (handler == null)
            return;

        ItemHandlerWrapper wrappedHandler = new ItemHandlerWrapper(handler);

        for (int templateSlot = 0; templateSlot < Math.min(capacity, Math.min(templates.size(), wrappedHandler.getSlots())); templateSlot++)
        {
            KeyAmount template = templates.get(templateSlot);
            ItemStack currentStack = wrappedHandler.getStackInSlot(templateSlot);

            if (receiveMode == ReceiveMode.OPEN
                    && !currentStack.isEmpty()
                    && canRecycle(currentStack)
                    && !slotMatchesTemplate(currentStack, template, fuzzyMode))
            {
                long simulatedExtractAmount = wrappedHandler.extract(templateSlot, currentStack.getCount(), true);
                if (simulatedExtractAmount > 0)
                {
                    int simulatedCount = BDMath.clampLongToInt(simulatedExtractAmount);
                    ItemStack simulatedExtract = currentStack.copyWithCount(simulatedCount);
                    ItemStackKey currentKey = new ItemStackKey(simulatedExtract);
                    KeyAmount remainder = storage.insert(currentKey, simulatedExtract.getCount(), true);
                    int accepted = simulatedExtract.getCount() - BDMath.clampLongToInt(remainder.amount());
                    if (accepted > 0)
                    {
                        long extracted = wrappedHandler.extract(templateSlot, accepted, false);
                        if (extracted > 0)
                        {
                            long left = storage.insert(currentKey, extracted, false).amount();
                            if (left > 0L)
                                left = wrappedHandler.insert(templateSlot, currentKey.copyStackWithCount(left), false);
                            if (left > 0L && living.level() instanceof ServerLevel serverLevel)
                                living.spawnAtLocation(serverLevel, currentKey.copyStackWithCount(left));
                            currentStack = wrappedHandler.getStackInSlot(templateSlot);
                        }
                    }
                }
            }

            if (!(template.key() instanceof ItemStackKey targetKey) || template.isEmpty())
                continue;

            if (!currentStack.isEmpty() && !slotMatchesTemplate(currentStack, template, fuzzyMode))
                continue;
            ItemStackKey wanted = currentStack.isEmpty() ? targetKey : new ItemStackKey(currentStack);
            long missing = wanted.getVanillaMaxStackSize() - currentStack.getCount();
            if (missing <= 0L)
                continue;

            int target = templateSlot;
            // A populated slot only receives the same item; choose variants by fuzzy matching only for an empty slot.
            storage.extractInto(wanted, missing, currentStack.isEmpty() && fuzzyMode == FuzzyMode.ENABLE,
                    offer -> offer.key() instanceof ItemStackKey key
                            ? offer.amount() - wrappedHandler.insert(target, key.copyStackWithCount(offer.amount()), true) : 0L,
                    taken -> wrappedHandler.insert(target, ((ItemStackKey) taken.key()).copyStackWithCount(taken.amount()), false));
        }
    }

    // Amount a player slot accepts: an empty slot must accept the item; a populated slot accepts only the same item, up to one stack.
    private long playerSlotAccepts(Player player, int templateSlot, KeyAmount offer)
    {
        if (!(offer.key() instanceof ItemStackKey key))
            return 0L;
        ItemStack stack = key.getReadOnlyStack();
        ItemStack existing = getPlayerSlotStack(player, templateSlot);
        if (existing.isEmpty() ? !canPlaceInPlayerTemplateSlot(player, templateSlot, stack) : !ItemStack.isSameItemSameComponents(existing, stack))
            return 0L;
        return Math.clamp(playerSlotLimit(templateSlot, key) - existing.getCount(), 0L, offer.amount());
    }

    // An armor slot holds one item
    private static long playerSlotLimit(int templateSlot, ItemStackKey key)
    {
        return templateSlot >= 36 && templateSlot <= 39 ? 1L : key.getVanillaMaxStackSize();
    }

    // Add to what the slot holds now, which storage rules may have changed since the check; returns the amount that did not fit
    private long placeInPlayerSlot(Player player, int templateSlot, KeyAmount taken)
    {
        long fits = playerSlotAccepts(player, templateSlot, taken);
        if (fits <= 0L)
            return taken.amount();
        ItemStack filled = ((ItemStackKey) taken.key()).copyStackWithCount(getPlayerSlotStack(player, templateSlot).getCount() + fits);
        return setPlayerSlotStack(player, templateSlot, filled) ? taken.amount() - fits : taken.amount();
    }

    private boolean slotMatchesTemplate(ItemStack stackInSlot, KeyAmount template, FuzzyMode fuzzyMode)
    {
        if (stackInSlot.isEmpty() || template.isEmpty() || !(template.key() instanceof ItemStackKey templateKey))
            return false;

        if (fuzzyMode == FuzzyMode.ENABLE)
            return templateKey.isSame(new ItemStackKey(stackInSlot));

        return ItemStack.isSameItemSameComponents(stackInSlot, templateKey.getReadOnlyStack());
    }

    // As in a vanilla armor slot, a cursed piece stays on outside creative mode
    private static boolean isBoundToWearer(Player player, int templateSlot, ItemStack stack)
    {
        return templateSlot >= 36 && templateSlot <= 39 && !player.isCreative()
                && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
    }

    private boolean canRecycle(ItemStack stack)
    {
        return !(stack.getItem() instanceof NetRestockerItem);
    }

    private ItemStack getPlayerSlotStack(Player player, int templateSlot)
    {
        Inventory inventory = player.getInventory();
        if (templateSlot < 27)
            return inventory.getItem(templateSlot + 9);
        if (templateSlot < 36)
            return inventory.getItem(templateSlot - 27);

        return switch (templateSlot)
        {
            case 36 -> player.getItemBySlot(EquipmentSlot.HEAD);
            case 37 -> player.getItemBySlot(EquipmentSlot.CHEST);
            case 38 -> player.getItemBySlot(EquipmentSlot.LEGS);
            case 39 -> player.getItemBySlot(EquipmentSlot.FEET);
            case 40 -> player.getItemBySlot(EquipmentSlot.OFFHAND);
            default -> ItemStack.EMPTY;
        };
    }

    private boolean setPlayerSlotStack(Player player, int templateSlot, ItemStack stack)
    {
        Inventory inventory = player.getInventory();
        if (templateSlot < 27)
        {
            inventory.setItem(templateSlot + 9, stack);
            return true;
        }
        if (templateSlot < 36)
        {
            inventory.setItem(templateSlot - 27, stack);
            return true;
        }

        EquipmentSlot equipmentSlot = switch (templateSlot)
        {
            case 36 -> EquipmentSlot.HEAD;
            case 37 -> EquipmentSlot.CHEST;
            case 38 -> EquipmentSlot.LEGS;
            case 39 -> EquipmentSlot.FEET;
            case 40 -> EquipmentSlot.OFFHAND;
            default -> null;
        };

        if (equipmentSlot == null)
            return false;

        if (!canPlaceInPlayerTemplateSlot(player, templateSlot, stack))
            return false;

        player.setItemSlot(equipmentSlot, stack);
        return true;
    }

    private boolean canPlaceInPlayerTemplateSlot(Player player, int templateSlot, ItemStack stack)
    {
        if (templateSlot < 36)
            return true;

        if (stack.isEmpty())
            return true;

        return switch (templateSlot)
        {
            case 36 -> stack.canEquip(EquipmentSlot.HEAD, player);
            case 37 -> stack.canEquip(EquipmentSlot.CHEST, player);
            case 38 -> stack.canEquip(EquipmentSlot.LEGS, player);
            case 39 -> stack.canEquip(EquipmentSlot.FEET, player);
            case 40 -> true;
            default -> false;
        };
    }

    @Override
    public int getTicksPerWork(@NotNull ItemStack stack, @NotNull ServerLevel level, @NotNull Entity entity, @Nullable EquipmentSlot slot)
    {
        return 10;
    }
}

package com.wintercogs.beyonddimensions.common.block.entity;

import com.mojang.serialization.Codec;
import com.wintercogs.beyonddimensions.api.capability.helper.ordered.ItemStackTypedHandler;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.RestrictedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EmptyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.EnergyStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.block.BaseNetFurnaceBlock;
import com.wintercogs.beyonddimensions.common.init.BDDataComponents;
import com.wintercogs.beyonddimensions.common.init.BDFluids;
import com.wintercogs.beyonddimensions.common.init.BDItems;
import com.wintercogs.beyonddimensions.common.init.BDMachineSettings;
import com.wintercogs.beyonddimensions.common.item.MatterCompressionBall;
import com.wintercogs.beyonddimensions.common.item.XpExchangeItem;
import com.wintercogs.beyonddimensions.common.machine.MachineSides;
import com.wintercogs.beyonddimensions.common.machine.setting.AutoSortMode;
import com.wintercogs.beyonddimensions.common.machine.setting.PopMode;
import com.wintercogs.beyonddimensions.common.machine.setting.ReceiveMode;
import com.wintercogs.beyonddimensions.common.machine.setting.SideMode;
import com.wintercogs.beyonddimensions.common.menu.NetFurnaceMenu;
import com.wintercogs.beyonddimensions.mixin.ExperienceOrbInvoker;
import com.wintercogs.beyonddimensions.util.BDSaveData;
import com.wintercogs.beyonddimensions.util.ItemStackHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.Containers;
import net.neoforged.neoforge.event.EventHooks;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.CombinedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;

public abstract class BaseNetFurnaceBlockEntity<R extends AbstractCookingRecipe> extends BaseMachineBlockEntity implements MenuProvider
{
    /**
     * Number of task slots processed at once
     */
    private static final int capacity = 9;

    public int getCapacity()
    {
        return capacity;
    }

    /**
     * Number of flag slots usable at once
     */
    private static final int filterCapacity = 8;

    public int getFilterCapacity()
    {
        return filterCapacity;
    }

    /**
     * Number of fuel slots
     */
    private static final int fuelCapacity = 1;

    public int getFuelCapacity()
    {
        return fuelCapacity;
    }

    private static final String INPUT_FILTERS = "input_filters";
    private static final String FUEL_FILTERS = "fuel_filters";

    /**
     * Whether to eject output
     */
    public PopMode popMode()
    {
        return setting(BDMachineSettings.POP.get());
    }

    /**
     * Whether to return output to the network
     */
    public ReceiveMode receiveMode()
    {
        return setting(BDMachineSettings.RECEIVE.get());
    }

    /**
     * Automatically sort contents
     */
    public AutoSortMode sortMode()
    {
        return setting(BDMachineSettings.SORT.get());
    }

    /**
     * The configuration card also copies the input and fuel filter slots
     */
    @Override
    public void exportConfig(CompoundTag config, HolderLookup.Provider registries)
    {
        super.exportConfig(config, registries);
        config.put(INPUT_FILTERS, inputFilterSlots.serializeNBT(registries));
        config.put(FUEL_FILTERS, fuelFilterSlots.serializeNBT(registries));
    }

    @Override
    public void applyConfig(CompoundTag config, HolderLookup.Provider registries)
    {
        super.applyConfig(config, registries);
        if (config.get(INPUT_FILTERS) instanceof CompoundTag)
            inputFilterSlots.deserializeNBT(registries, config.getCompoundOrEmpty(INPUT_FILTERS));
        if (config.get(FUEL_FILTERS) instanceof CompoundTag)
            fuelFilterSlots.deserializeNBT(registries, config.getCompoundOrEmpty(FUEL_FILTERS));
        setChanged();
    }

    private final RecipeType<R> recipeType;
    private final Component displayName;
    private final List<RecipeManager.CachedCheck<SingleRecipeInput, R>> quickChecks;

    /**
     * Smelting experience not yet stored in the network or given to the player
     */
    private double storedExperience = 0.0D;
    private final Set<ResourceKey<Recipe<?>>> recipesUsed = new LinkedHashSet<>();

    public double getStoredExperience()
    {
        return storedExperience;
    }

    /**
     * Remaining burn ticks for the slot
     */
    private List<Integer> litTime = new ArrayList<>(Collections.nCopies(capacity, 0));

    public List<Integer> getLitTime()
    {
        return litTime;
    }

    /**
     * Total fuel ticks for the slot
     */
    private List<Integer> litDuration = new ArrayList<>(Collections.nCopies(capacity, 0));

    public List<Integer> getLitDuration()
    {
        return litDuration;
    }

    /**
     * Ticks the slot has burned for this recipe
     */
    private List<Integer> cookTime = new ArrayList<>(Collections.nCopies(capacity, 0));

    // The item associated with each slot's progress. Not saved; read from the input slot on load.
    private final List<IStackKey<?>> cookingItems = new ArrayList<>(Collections.nCopies(capacity, EmptyStackKey.INSTANCE));

    public List<Integer> getCookTime()
    {
        return cookTime;
    }

    /**
     * Ticks required for the slot's recipe
     */
    private List<Integer> cookTimeTotal = new ArrayList<>(Collections.nCopies(capacity, 0));

    /**
     * Speed multiplier of each slot's current fuel; 0 means unknown. Use {@link #fuelSpeed(int)} to read it.
     */
    private final List<Float> fuelSpeed = new ArrayList<>(Collections.nCopies(capacity, 0.0F));

    /**
     * Vanilla block corresponding to this machine, used to look up burn time and cooking speed
     */
    protected abstract Block vanillaCounterpart();

    public List<Integer> getCookTimeTotal()
    {
        return cookTimeTotal;
    }

    /**
     * Input flags
     */
    private final StackHandler inputFilterSlots = new StackHandler(filterCapacity)
    {
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }

        @Override
        public boolean isStackValid(int slot, IStackKey<?> key)
        {
            // Only accept items that can be smelted.
            return key instanceof ItemStackKey itemKey && level instanceof ServerLevel serverLevel && quickChecks.get(slot).getRecipeFor(new SingleRecipeInput(itemKey.getReadOnlyStack()), serverLevel).isPresent();
        }
    };

    /** The client knows the recipe input sets, but only the server can match a full recipe. */
    public boolean acceptsInputPreview(IStackKey<?> key)
    {
        if (!(key instanceof ItemStackKey item) || level == null)
            return false;
        var inputs = recipeType == RecipeType.BLASTING ? RecipePropertySet.BLAST_FURNACE_INPUT
                : recipeType == RecipeType.SMOKING ? RecipePropertySet.SMOKER_INPUT : RecipePropertySet.FURNACE_INPUT;
        return level.recipeAccess().propertySet(inputs).test(item.getReadOnlyStack());
    }

    public StackHandler getInputFilterSlots()
    {
        return inputFilterSlots;
    }


    /**
     * Fuel flags
     */
    private final StackHandler fuelFilterSlots = new StackHandler(filterCapacity)
    {
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }

        @Override
        public boolean isStackValid(int slot, IStackKey<?> key)
        {
            // Energy or burnable items can be used as fuel flags.
            return (key instanceof EnergyStackKey)
                    || (key instanceof FluidStackKey fluidKey && fluidKey.getSource() == Fluids.LAVA)
                    || (key instanceof ItemStackKey itemKey && itemKey.getReadOnlyStack().has(DataComponents.COOKING_FUEL));
        }

    };

    public StackHandler getFuelFilterSlots()
    {
        return fuelFilterSlots;
    }


    /**
     * Input storage
     */
    private final StackHandler inputStorageSlots = new StackHandler(capacity)
    {
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }

        // The furnace only accepts items as input.
        @Override
        public boolean isStackValid(int slot, IStackKey<?> key)
        {
            // Only accept items that can be smelted.
            return key instanceof ItemStackKey itemKey && level instanceof ServerLevel serverLevel && quickChecks.get(slot).getRecipeFor(new SingleRecipeInput(itemKey.getReadOnlyStack()), serverLevel).isPresent();
        }
    };

    public StackHandler getInputStorageSlots()
    {
        return inputStorageSlots;
    }

    /**
     * Output storage
     */
    private final StackHandler outputStorageSlots = new StackHandler(capacity)
    {
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }

    };

    public StackHandler getOutputStorageSlots()
    {
        return outputStorageSlots;
    }

    /**
     * Fuel storage
     */
    private final StackHandler fuelStorageSlots = new StackHandler(fuelCapacity)
    {
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }

        @Override
        public boolean isStackValid(int slot, IStackKey<?> key)
        {
            // Energy or burnable items can be used as fuel flags.
            return (key instanceof EnergyStackKey)
                    || (key instanceof FluidStackKey fluidKey && fluidKey.getSource() == Fluids.LAVA)
                    || (key instanceof ItemStackKey itemKey && itemKey.getReadOnlyStack().has(DataComponents.COOKING_FUEL));
        }
    };

    public StackHandler getFuelStorageSlots()
    {
        return fuelStorageSlots;
    }

    /**
     * Fuel remainder storage
     */
    private final StackHandler fuelReturnSlots = new StackHandler(fuelCapacity)
    {
        @Override
        public void onChange()
        {
            if (level != null && !level.isClientSide())
                level.blockEntityChanged(worldPosition);
        }
    };

    public StackHandler getFuelReturnSlots()
    {
        return fuelReturnSlots;
    }

    public BaseNetFurnaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState, RecipeType<R> recipeType, Component displayName)
    {
        super(type, pos, blockState);
        this.recipeType = recipeType;
        this.displayName = displayName;
        this.quickChecks = new ArrayList<>(capacity);
        for (int i = 0; i < capacity; i++)
        {
            this.quickChecks.add(RecipeManager.createCheck(recipeType));
        }
    }

    public static <T extends BaseNetFurnaceBlockEntity<?>> void registerItemHandlerCapability(RegisterCapabilitiesEvent event, Supplier<BlockEntityType<T>> blockEntityType)
    {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                blockEntityType.get(),
                (be, side) -> be.itemHandlerFor(side)
        );
    }

    // Restrict by side: input sides expose ingredients and fuel, output sides expose products and returned containers, and disabled sides have no capability.
    protected @Nullable ResourceHandler<@NotNull ItemResource> itemHandlerFor(@Nullable Direction side)
    {
        SideMode mode = MachineSides.mode(this, side);
        List<ResourceHandler<@NotNull ItemResource>> parts = new ArrayList<>(4);
        if (mode.allowsInput())
        {
            parts.add(insertOnly(inputStorageSlots));
            parts.add(insertOnly(fuelStorageSlots));
        }
        if (mode.allowsOutput())
        {
            parts.add(extractOnly(outputStorageSlots));
            parts.add(extractOnly(fuelReturnSlots));
        }
        return parts.isEmpty() ? null : new CombinedResourceHandler<>(parts);
    }

    private static ResourceHandler<@NotNull ItemResource> insertOnly(StackHandler slots)
    {
        return new ItemStackTypedHandler(new RestrictedStackHandler(slots, true, false));
    }

    private static ResourceHandler<@NotNull ItemResource> extractOnly(StackHandler slots)
    {
        return new ItemStackTypedHandler(new RestrictedStackHandler(slots, false, true));
    }

    // Side configuration may have changed, so neighboring blocks must fetch capabilities again.
    @Override
    protected void onSettingsChanged()
    {
        super.onSettingsChanged();
        invalidateCapabilities();
    }

    @Override
    public int getTicksPerWork()
    {
        return 1;
    }

    @Override
    public boolean shouldWork()
    {
        if (level == null) return false;
        restartChangedLanes();

        // Always decrement fuel duration first, whether working or not. Timers change only while burning, so save the chunk; slots and settings mark their own changes.
        if (litTime.stream().anyMatch(t -> t > 0))
        {
            litTime.replaceAll(i -> Math.max(0, i - 1));
            level.blockEntityChanged(worldPosition);
        }
        // If the input and flag slots are empty, there is no intent to work.
        // Include output and fuelreturn so the eject and storage settings work correctly.
        boolean works = super.shouldWork() &&
                (!inputStorageSlots.isEmpty() || !inputFilterSlots.isEmpty() || !outputStorageSlots.isEmpty() || !fuelReturnSlots.isEmpty() || !fuelStorageSlots.isEmpty() || !fuelFilterSlots.isEmpty()
                        || hasExperienceToSend());
        // A working furnace updates the block state after refueling, so that it does not go out for a tick in between.
        if (!works)
            updateLit();
        return works;
    }

    private void updateLit()
    {
        if (!isRemoved())
            setLit(litTime.stream().anyMatch(t -> t > 0));
    }

    @Override
    public void workStart()
    {
        super.workStart();

        var net = getNet();
        UnifiedStorage storage = net == null ? null : net.getUnifiedStorage();
        if (storage != null)
        {
            // 1. Try to extract ingredients from the network according to the flag slots.
            for (int inputSlot = 0; inputSlot < capacity; inputSlot++)
            {
                if (!inputStorageSlots.getStackBySlot(inputSlot).isEmpty()) continue;

                for (KeyAmount filterStack : inputFilterSlots.getStorage())
                {
                    if (!inputStorageSlots.getStackBySlot(inputSlot).isEmpty()) break; // Skip if already inserted.
                    if (!(filterStack.key() instanceof ItemStackKey filterItem) || filterItem.isEmpty()) continue;

                    int slot = inputSlot;
                    storage.extractInto(filterItem, filterItem.getVanillaMaxStackSize(), false,
                            offer -> isRemoved() ? 0L : offer.amount() - inputStorageSlots.insert(slot, offer.key(), offer.amount(), true).amount(),
                            // A storage rule may break the machine while the network hands out the resource; it then goes back to the network.
                            taken -> isRemoved() ? taken.amount() : inputStorageSlots.insert(slot, taken.key(), taken.amount(), false).amount());
                }
            }
        }
        // 2. If automatic sorting is enabled, perform a quick sort every tick. This needs no network.
        if (sortMode() == AutoSortMode.OPEN)
        {
            long[] amounts = new long[capacity]; // Amount by type
            Map<IStackKey<?>, List<Integer>> groupSlots = new HashMap<>(); // Slots by type
            Map<IStackKey<?>, Long> groupTotal = new HashMap<>(); // Total per type
            List<Integer> emptySlots = new ArrayList<>(); // Available empty slots

            for (int i = 0; i < capacity; i++)
            {
                KeyAmount stack = inputStorageSlots.getStackBySlot(i);
                if (stack.isEmpty())
                {
                    emptySlots.add(i);
                    continue;
                }

                IStackKey<?> key = stack.key();
                long amount = stack.amount();
                amounts[i] = amount;
                groupSlots.computeIfAbsent(key, k -> new ArrayList<>()).add(i);
                groupTotal.put(key, groupTotal.getOrDefault(key, 0L) + amount);
            }

            // Distribute each item type as evenly as possible among existing and available empty slots. Expand the target list, then move surplus with two pointers.
            for (Map.Entry<IStackKey<?>, List<Integer>> entry : groupSlots.entrySet())
            {
                List<Integer> typedSlots = entry.getValue();
                // After a recipe is removed, items left in slots cannot be reinserted after removal, so exclude them from sorting.
                if (!inputStorageSlots.isStackValid(typedSlots.getFirst(), entry.getKey()))
                    continue;
                long total = groupTotal.get(entry.getKey());

                int k = (int) Math.min(total, typedSlots.size() + emptySlots.size());

                while (typedSlots.size() < k && !emptySlots.isEmpty())
                {
                    int idx = emptySlots.remove(emptySlots.size() - 1);
                    typedSlots.add(idx);
                }

                long base = total / k;
                int extra = (int) (total % k);

                int surplusPtr = 0, deficitPtr = 0;
                while (true)
                {
                    while (surplusPtr < k)
                    {
                        int idx = typedSlots.get(surplusPtr);
                        long target = base + (surplusPtr < extra ? 1 : 0);
                        if (amounts[idx] > target) break;
                        surplusPtr++;
                    }

                    while (deficitPtr < k)
                    {
                        int idx = typedSlots.get(deficitPtr);
                        long target = base + (deficitPtr < extra ? 1 : 0);
                        if (amounts[idx] < target) break;
                        deficitPtr++;
                    }

                    if (surplusPtr >= k || deficitPtr >= k) break;

                    int from = typedSlots.get(surplusPtr);
                    int to = typedSlots.get(deficitPtr);

                    long surplus = amounts[from] - (base + (surplusPtr < extra ? 1 : 0));
                    long deficit = (base + (deficitPtr < extra ? 1 : 0)) - amounts[to];
                    long move = Math.min(surplus, deficit);

                    KeyAmount moved = inputStorageSlots.extract(from, move, false);
                    KeyAmount leftover = inputStorageSlots.insert(to, moved.key(), moved.amount(), false);
                    if (!leftover.isEmpty())
                    {
                        // Roll back this move if insertion fails to avoid losing items.
                        inputStorageSlots.insert(from, leftover.key(), leftover.amount(), false);
                        break;
                    }

                    amounts[from] -= move;
                    amounts[to] += move;
                }
            }
        }
        if (storage != null)
        {
            // 3. Extract fuel according to fuel flags. There is only one fuel slot now, but this method allows later changes.
            for (int fuelSlot = 0; fuelSlot < fuelCapacity; fuelSlot++)
            {
                if (!fuelStorageSlots.getStackBySlot(fuelSlot).isEmpty()) continue;

                for (KeyAmount filterStack : fuelFilterSlots.getStorage())
                {
                    if (filterStack.isEmpty()) continue;
                    if (!fuelStorageSlots.getStackBySlot(fuelSlot).isEmpty()) break; // Skip if already inserted.

                    int slot = fuelSlot;
                    storage.extractInto(filterStack.key(), filterStack.key().getVanillaMaxStackSize(), false,
                            offer -> isRemoved() ? 0L : offer.amount() - fuelStorageSlots.insert(slot, offer.key(), offer.amount(), true).amount(),
                            taken -> isRemoved() ? taken.amount() : fuelStorageSlots.insert(slot, taken.key(), taken.amount(), false).amount());
                }
            }
        }
        // 4. Try to allocate fuel to burn time.
        for (int litSlot = 0; litSlot < capacity; litSlot++)
        {
            // Fuel has run out and the slot still has items to smelt. As in vanilla, do not ignite if output cannot fit, to avoid wasting fuel.
            if (litTime.get(litSlot) > 0 || inputStorageSlots.getStackBySlot(litSlot).isEmpty()) continue;
            if (fuelStorageSlots.isEmpty() || !canSmelt(litSlot)) continue;

            for (KeyAmount fuelStack : fuelStorageSlots.getStorage())
            {
                if (fuelStack.isEmpty()) continue;

                IStackKey<?> fuelKey = fuelStack.key();
                if (fuelKey instanceof EnergyStackKey)
                {
                    // Each fe corresponds to 1 burn tick.
                    int burnTime = (int) Math.min(fuelStack.amount(), 20000);
                    if (burnTime <= 0) continue;

                    fuelStorageSlots.extract(fuelKey, burnTime, false, false);
                    ignite(litSlot, burnTime, ItemStack.EMPTY, new SimpleContainer(3));
                }
                else if (fuelKey instanceof FluidStackKey fuelFluid && fuelFluid.getSource() == Fluids.LAVA)
                {
                    // Each mb of lava corresponds to 20 burn ticks.
                    int burnNum = (int) Math.min(fuelStack.amount(), 1000);
                    int burnTime = burnNum * 20;
                    if (burnTime <= 0) continue;

                    fuelStorageSlots.extract(fuelFluid, burnNum, false, false);
                    ignite(litSlot, burnTime, ItemStack.EMPTY, new SimpleContainer(3));
                }
                else if (fuelKey instanceof ItemStackKey fuelItem)
                {
                    ItemStack fuel = fuelItem.copyStackWithCount(fuelStack.amount());
                    ItemStack ingredient = inputStorageSlots.getStackBySlot(litSlot).toStack() instanceof ItemStack inputItem
                            ? inputItem : ItemStack.EMPTY;
                    ItemStack result = outputStorageSlots.getStackBySlot(litSlot).toStack() instanceof ItemStack outputItem
                            ? outputItem : ItemStack.EMPTY;
                    SimpleContainer slots = new SimpleContainer(ingredient, fuel, result);
                    int burnTime = ItemStackHelper.getFuelBurnTime(fuel, this, vanillaCounterpart(), slots);
                    if (burnTime <= 0) continue;

                    ItemStackTemplate returnTemplate = fuelItem.getReadOnlyStack().getCraftingRemainder();
                    if (returnTemplate == null)
                    {
                        ignite(litSlot, burnTime, fuel, slots);
                        fuelStorageSlots.extract(fuelItem, 1, false, false);
                        continue;
                    }

                    // Try inserting returnItem first, then consume fuel if it fits.
                    ItemStack returnItem = returnTemplate.create();
                    IStackKey<?> returnKey = new ItemStackKey(returnItem);
                    int returnCount = returnItem.getCount();
                    if (!fuelReturnSlots.insert(returnKey, returnCount, true).isEmpty())
                    {
                        // If fuel cannot be replenished, set both times to 0.
                        litTime.set(litSlot, 0);
                        litDuration.set(litSlot, 0);
                        continue;
                    }

                    fuelReturnSlots.insert(returnKey, returnCount, false);
                    ignite(litSlot, burnTime, fuel, slots);
                    fuelStorageSlots.extract(fuelItem, 1, false, false);
                }
            }
        }
        updateLit();
    }

    /**
     * The item in the slot has a recipe and its output fits completely in the output slot
     */
    private boolean canSmelt(int slot)
    {
        if (!(level instanceof ServerLevel serverLevel)
                || !(inputStorageSlots.getStackBySlot(slot).key() instanceof ItemStackKey input))
            return false;
        // Do not look up recipes every tick when the output slot is full.
        KeyAmount output = outputStorageSlots.getStackBySlot(slot);
        if (!output.isEmpty() && output.amount() >= output.key().getVanillaMaxStackSize())
            return false;

        SingleRecipeInput recipeInput = new SingleRecipeInput(input.getReadOnlyStack());
        RecipeHolder<R> recipe = quickChecks.get(slot).getRecipeFor(recipeInput, serverLevel).orElse(null);
        if (recipe == null) return false;

        ItemStack result = recipe.value().assemble(recipeInput);
        return outputStorageSlots.insert(slot, new ItemStackKey(result), result.getCount(), true).isEmpty();
    }

    /**
     * Ignite a slot; if the new fuel has a different speed, scale the existing progress accordingly
     */
    private void ignite(int slot, int burnTime, ItemStack fuel, SimpleContainer slots)
    {
        float speed = ItemStackHelper.getFuelSpeed(fuel, this, vanillaCounterpart(), slots);
        float previous = fuelSpeed(slot);
        if (speed != previous)
            cookTime.set(slot, (int) Math.ceil(cookTime.get(slot) * previous / speed));
        fuelSpeed.set(slot, speed);
        litTime.set(slot, burnTime);
        litDuration.set(slot, burnTime);
    }

    // Restart smelting when the item changes, as in a vanilla furnace, including changes while unlit or stopped.
    // Checked once per tick: a transaction may put an item in only to try and take it out again.
    private void restartChangedLanes()
    {
        for (int slot = 0; slot < capacity; slot++)
        {
            IStackKey<?> key = inputStorageSlots.getStackBySlot(slot).key();
            if (!key.isEmpty() && !key.equals(cookingItems.set(slot, key)))
                cookTime.set(slot, 0);
        }
    }

    // Old saves did not record the multiplier, so use the default fuel multiplier.
    private float fuelSpeed(int slot)
    {
        if (fuelSpeed.get(slot) <= 0.0F)
            fuelSpeed.set(slot, ItemStackHelper.getFuelSpeed(ItemStack.EMPTY, this, vanillaCounterpart(), new SimpleContainer(3)));
        return fuelSpeed.get(slot);
    }

    @Override
    public void workContent()
    {
        super.workContent();
        if (!(level instanceof ServerLevel serverLevel)) return;
        // Automatic sorting and the network may have changed the inputs since the tick began
        restartChangedLanes();

        // Start smelting.
        for (int inputSlot = 0; inputSlot < capacity; inputSlot++)
        {
            if (litTime.get(inputSlot) <= 0) continue;

            KeyAmount inputStack = inputStorageSlots.getStackBySlot(inputSlot);
            if (!(inputStack.key() instanceof ItemStackKey inputItem) || inputItem.isEmpty())
            {
                // Reset the time to 0 if the item is invalid.
                cookTime.set(inputSlot, 0);
                cookTimeTotal.set(inputSlot, 0);
                continue;
            }

            SingleRecipeInput recipeInput = new SingleRecipeInput(inputItem.getReadOnlyStack());
            RecipeHolder<R> recipeHolder = quickChecks.get(inputSlot).getRecipeFor(recipeInput, serverLevel).orElse(null);
            if (recipeHolder == null)
            {
                // Reset the time to 0 if there is no recipe.
                cookTime.set(inputSlot, 0);
                cookTimeTotal.set(inputSlot, 0);
                continue;
            }

            int totalCookTime = Math.max(1, (int) Math.ceil(recipeHolder.value().cookingTime() / fuelSpeed(inputSlot)));
            cookTimeTotal.set(inputSlot, totalCookTime); // Always reset the total time once a recipe is found to avoid passing it by mistake.
            if (cookTime.get(inputSlot) < totalCookTime)
                cookTime.set(inputSlot, cookTime.get(inputSlot) + 1);
            // Produce output as soon as progress is complete, as in a vanilla furnace.
            if (cookTime.get(inputSlot) < totalCookTime) continue;

            ItemStack resultItem = recipeHolder.value().assemble(recipeInput);
            ItemStackKey resultKey = new ItemStackKey(resultItem);
            int resultCount = resultItem.getCount();

            // If the entire output fits, output it and reset the smelting time.
            if (!outputStorageSlots.insert(inputSlot, resultKey, resultCount, true).isEmpty()) continue;

            outputStorageSlots.insert(inputSlot, resultKey, resultCount, false);
            inputStorageSlots.extract(inputSlot, 1, false);
            if (inputItem.getSource() == Items.WET_SPONGE)
            {
                KeyAmount remainder = fuelReturnSlots.getStackBySlot(0);
                if (remainder.amount() == 1 && remainder.key() instanceof ItemStackKey bucket && bucket.getSource() == Items.BUCKET)
                    fuelReturnSlots.setStackDirectly(0, new ItemStackKey(new ItemStack(Items.WATER_BUCKET)), 1);
            }
            recipesUsed.add(recipeHolder.id());
            storedExperience = Math.clamp(recipeHolder.value().experience() + storedExperience, 0.0D, Integer.MAX_VALUE);
            cookTime.set(inputSlot, 0);
            cookTimeTotal.set(inputSlot, totalCookTime);
        }
    }

    @Override
    public void workEnd()
    {
        super.workEnd();
        if (level == null || level.isClientSide()) return;

        // Apply transfer and eject mode settings.
        // Eject first, then transfer.

        List<ResourceHandler<@NotNull ItemResource>> neighbors = new ArrayList<>();
        if (popMode() == PopMode.OPEN)
        {
            for (Direction dir : Direction.values())
            {
                // Send only to sides that allow output.
                if (!MachineSides.mode(this, dir).allowsOutput()) continue;
                BlockPos targetPos = this.getBlockPos().relative(dir);
                BlockEntity neighbor = level.getBlockEntity(targetPos);
                if (neighbor instanceof NetedBlockEntity) continue; // Composters have no block entity

                ResourceHandler<@NotNull ItemResource> otherStorage = level.getCapability(Capabilities.Item.BLOCK, targetPos, dir.getOpposite());
                if (otherStorage != null) neighbors.add(otherStorage);
            }
        }

        // net is used to store items in the network below. If receive mode is off, set net to null and skip network storage.
        var net = receiveMode() == ReceiveMode.OPEN ? getNet() : null;
        UnifiedStorage storage = net == null ? null : net.getUnifiedStorage();

        for (StackHandler slots : List.of(outputStorageSlots, fuelReturnSlots))
        {
            // Extract and insert in the same transaction. Items stay in place if they do not fit or the recipient fails.
            for (ResourceHandler<@NotNull ItemResource> neighbor : neighbors)
                ResourceHandlerUtil.move(extractOnly(slots), neighbor, resource -> true, Integer.MAX_VALUE, null);
            if (storage != null)
                moveToNetwork(slots, storage, key -> true);
        }

        // When automatic collection is on, return unflagged energy, fluids, and other hard-to-access fuel to the network to avoid blocking the fuel port.
        if (storage != null)
        {
            moveToNetwork(fuelStorageSlots, storage, key ->
                    (key instanceof EnergyStackKey || key instanceof FluidStackKey) && !fuelFilterSlots.hasStack(key));
        }

        // When automatic collection is on, convert recipe experience to experience fluid using the XP rod rules.
        // Experience the network cannot accept remains in the block entity until the next collection phase.
        if (storage != null)
        {
            transferStoredExperienceToNetwork(storage);
        }
    }

    // Store matching stacks in the network, leaving any excess in its original slot.
    private void moveToNetwork(StackHandler slots, UnifiedStorage storage, Predicate<IStackKey<?>> filter)
    {
        for (int slot = 0; slot < slots.getSlots(); slot++)
        {
            KeyAmount stack = slots.getStackBySlot(slot);
            if (stack.isEmpty() || !filter.test(stack.key())) continue;

            KeyAmount extracted = slots.extract(slot, stack.amount(), false);
            KeyAmount remaining = storage.insert(extracted.key(), extracted.amount(), false);
            if (!remaining.isEmpty())
                storage.putBack(remaining.key(), isRemoved() ? remaining.amount() : slots.insert(slot, remaining.key(), remaining.amount(), false).amount());
        }
    }

    // Experience the network had no room for waits here until it has
    private boolean hasExperienceToSend()
    {
        return receiveMode() == ReceiveMode.OPEN && storedExperienceFluid() > 0L && getNet() != null;
    }

    // Whole millibuckets of the stored experience. The rest waits for the next items; the margin covers rounding errors of recipe values such as 0.7.
    private long storedExperienceFluid()
    {
        return (long) Math.floor(storedExperience * XpExchangeItem.getConversionRate() + 1.0E-3D);
    }

    private void transferStoredExperienceToNetwork(UnifiedStorage storage)
    {
        if (storedExperience <= 0.0D) return;

        int conversionRate = XpExchangeItem.getConversionRate();
        if (conversionRate <= 0) return;

        long fluidAmount = storedExperienceFluid();
        if (fluidAmount <= 0L) return;

        FluidStackKey xpFluidKey = new FluidStackKey(new FluidStack(BDFluids.XP_FLUID.source().get(), 1));
        fluidAmount -= storage.insert(xpFluidKey, fluidAmount, true).amount();
        if (fluidAmount <= 0L) return;

        // Take the experience out first, as a storage rule may break the machine while the network accepts it.
        storedExperience = Math.max(0.0D, storedExperience - fluidAmount / (double) conversionRate);
        long left = storage.insert(xpFluidKey, fluidAmount, false).amount();
        if (left > 0L && isRemoved())
            storage.putBack(xpFluidKey, left);
        else if (left > 0L)
            storedExperience += left / (double) conversionRate;
        setChanged();
    }

    public void takeResult(Player player, ItemStack result)
    {
        if (!(player instanceof ServerPlayer serverPlayer)) return;

        result.onCraftedBy(player, result.getCount());
        EventHooks.firePlayerSmeltedEvent(player, result, result.getCount());
        awardStoredExperience(player);
        if (recipesUsed.isEmpty()) return;

        var recipes = recipesUsed.stream().map(serverPlayer.level().recipeAccess()::byKey)
                .flatMap(Optional::stream).filter(recipe -> recipe.value().getType() == recipeType).toList();
        recipesUsed.clear();
        setChanged();
        serverPlayer.awardRecipes(recipes);
        List<ItemStack> inputs = new ArrayList<>();
        for (KeyAmount input : inputStorageSlots.getStorage())
            if (input.toStack() instanceof ItemStack stack) inputs.add(stack);
        for (var recipe : recipes)
            serverPlayer.triggerRecipeCrafted(recipe, inputs);
    }

    private void awardStoredExperience(Player player)
    {
        if (level == null || level.isClientSide() || receiveMode() == ReceiveMode.OPEN || storedExperience <= 0.0D)
            return;

        int experience = takeStoredExperience(level);
        if (experience > 0)
        {
            player.giveExperiencePoints(player instanceof ServerPlayer serverPlayer ? repairItems(serverPlayer, experience) : experience);
        }
    }

    // As when picking up orbs, repair items with Mending first. The orb never enters the world, so nothing else can collect it.
    private static int repairItems(ServerPlayer player, int experience)
    {
        ExperienceOrb orb = new ExperienceOrb(player.level(), player.getX(), player.getY(), player.getZ(), 0);
        int left = 0;
        while (experience > 0 && EnchantmentHelper.getRandomItemWith(EnchantmentEffectComponents.REPAIR_WITH_XP, player, ItemStack::isDamaged).isPresent())
        {
            int value = ExperienceOrb.getExperienceValue(experience);
            experience -= value;
            left += ((ExperienceOrbInvoker) orb).beyonddimensions$repairPlayerItems(player, value);
        }
        return left + experience;
    }

    // Take all experience. As in a vanilla furnace, round the fractional part of total experience up probabilistically.
    private int takeStoredExperience(Level level)
    {
        int experience = (int) Math.floor(storedExperience);
        double fraction = storedExperience - experience;
        if (fraction > 0.0D && level.getRandom().nextDouble() < fraction)
        {
            experience++;
        }

        storedExperience = 0.0D;
        setChanged();
        return experience;
    }

    public void dropContent()
    {
        if (level == null || level.isClientSide()) return;

        List<KeyAmount> dropList = new ArrayList<>();
        StackHandler[] handlers = {inputStorageSlots, outputStorageSlots, fuelStorageSlots, fuelReturnSlots};
        for (StackHandler handler : handlers)
        {
            for (KeyAmount stack : handler.getStorage())
            {
                if (stack.isEmpty()) continue;

                if (stack.key() instanceof ItemStackKey itemKey && MatterCompressionBall.staysUnpacked(itemKey))
                {
                    // Eject any matter orb and anything nested too deep directly to avoid nested NBT.
                    Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), itemKey.copyStackWithCount(stack.amount()));
                    continue;
                }

                dropList.add(stack);
            }
        }
        // A transfer may still be running, so the slots must not keep what drops.
        for (StackHandler handler : handlers)
            handler.clearStorage();

        if (dropList.isEmpty()) return;

        ItemStack ball = new ItemStack(BDItems.MATTER_COMPRESS_BALL.get());
        ball.set(BDDataComponents.ISTACK_SLOTS, dropList);
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), ball);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state)
    {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel serverLevel)
        {
            dropContent();
            // As in a vanilla furnace, unclaimed experience drops with the block.
            ExperienceOrb.award(serverLevel, Vec3.atCenterOf(pos), takeStoredExperience(serverLevel));
        }
    }


    @Override
    protected void loadAdditional(@NotNull ValueInput input)
    {
        super.loadAdditional(input);
        this.inputFilterSlots.deserializeNBT(input.lookup(), BDSaveData.storage(input, "input_filter_slots"));
        this.fuelFilterSlots.deserializeNBT(input.lookup(), BDSaveData.storage(input, "fuel_filter_slots"));
        this.inputStorageSlots.deserializeNBT(input.lookup(), BDSaveData.storage(input, "input_storage_slots"));
        this.outputStorageSlots.deserializeNBT(input.lookup(), BDSaveData.storage(input, "output_storage_slots"));
        this.fuelStorageSlots.deserializeNBT(input.lookup(), BDSaveData.storage(input, "fuel_storage_slots"));
        this.fuelReturnSlots.deserializeNBT(input.lookup(), BDSaveData.storage(input, "fuel_return_slots"));
        this.litTime = readTimes(input, "lit_time");
        this.litDuration = readTimes(input, "lit_duration");
        this.cookTime = readTimes(input, "cook_time");
        for (int i = 0; i < capacity; i++)
            cookingItems.set(i, inputStorageSlots.getStackBySlot(i).key());
        this.cookTimeTotal = readTimes(input, "cook_time_total");
        List<Float> speeds = input.read("fuel_speed", Codec.FLOAT.listOf()).orElse(List.of());
        for (int i = 0; i < capacity; i++)
            fuelSpeed.set(i, i < speeds.size() ? speeds.get(i) : 0.0F);
        recipesUsed.clear();
        recipesUsed.addAll(input.read("recipes_used", Recipe.KEY_CODEC.listOf()).orElse(List.of()));
        double loadedExperience = input.getDoubleOr("stored_experience", 0.0D);
        this.storedExperience = Double.isFinite(loadedExperience) && loadedExperience > 0.0D ? loadedExperience : 0.0D;
    }

    @Override
    protected void saveAdditional(@NotNull ValueOutput output)
    {
        super.saveAdditional(output);
        output.store("input_filter_slots", CompoundTag.CODEC, this.inputFilterSlots.serializeNBT(lookupProvider()));
        output.store("fuel_filter_slots", CompoundTag.CODEC, this.fuelFilterSlots.serializeNBT(lookupProvider()));
        output.store("input_storage_slots", CompoundTag.CODEC, this.inputStorageSlots.serializeNBT(lookupProvider()));
        output.store("output_storage_slots", CompoundTag.CODEC, this.outputStorageSlots.serializeNBT(lookupProvider()));
        output.store("fuel_storage_slots", CompoundTag.CODEC, this.fuelStorageSlots.serializeNBT(lookupProvider()));
        output.store("fuel_return_slots", CompoundTag.CODEC, this.fuelReturnSlots.serializeNBT(lookupProvider()));
        output.putIntArray("lit_time", toIntArray(litTime));
        output.putIntArray("lit_duration", toIntArray(litDuration));
        // An input swapped since the last tick must not be saved with the progress of the old one. Leave the running timers alone: a transaction may still put the old one back.
        int[] progress = toIntArray(cookTime);
        for (int slot = 0; slot < capacity; slot++)
        {
            IStackKey<?> key = inputStorageSlots.getStackBySlot(slot).key();
            if (!key.isEmpty() && !key.equals(cookingItems.get(slot)))
                progress[slot] = 0;
        }
        output.putIntArray("cook_time", progress);
        output.putIntArray("cook_time_total", toIntArray(cookTimeTotal));
        output.store("fuel_speed", Codec.FLOAT.listOf(), fuelSpeed);
        if (!recipesUsed.isEmpty())
            output.store("recipes_used", Recipe.KEY_CODEC.listOf(), List.copyOf(recipesUsed));
        output.putDouble("stored_experience", this.storedExperience);
    }

    private static int[] toIntArray(List<Integer> values)
    {
        return values.stream().mapToInt(Integer::intValue).toArray();
    }

    // One entry per task slot; missing entries in the save default to 0.
    private static List<Integer> readTimes(ValueInput input, String key)
    {
        int[] source = input.getIntArray(key).orElseGet(() -> new int[0]);
        List<Integer> times = new ArrayList<>(capacity);
        for (int i = 0; i < capacity; i++)
            times.add(i < source.length ? source[i] : 0);
        return times;
    }

    public void setLit(boolean lit)
    {
        if (level == null || level.isClientSide()) return;

        BlockState state = this.getBlockState();
        if (state.getValue(BaseNetFurnaceBlock.LIT) != lit)
        {
            level.setBlock(
                    worldPosition,
                    state.setValue(BaseNetFurnaceBlock.LIT, lit),
                    Block.UPDATE_CLIENTS
            );
            setChanged(level, worldPosition, state);
        }
    }


    @Override
    public @NotNull Component getDisplayName()
    {
        return displayName;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player)
    {
        return new NetFurnaceMenu(containerId, inventory, this);
    }

}

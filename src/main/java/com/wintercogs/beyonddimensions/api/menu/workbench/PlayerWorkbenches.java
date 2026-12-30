package com.wintercogs.beyonddimensions.api.menu.workbench;

import com.mojang.serialization.Codec;
import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.common.init.BDAttachments;
import com.wintercogs.beyonddimensions.util.BDSaveData;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import com.wintercogs.beyonddimensions.util.RegistryAccessResolver;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Items left in workstations and workstation preferences, shared by all storage screens and saved in server player data across death.
 * Items live here only, not on the client, block or terminal item.
 * Workstations with slots keep items in {@link #items}; on closing, if {@link #keep()} is false, return them according to {@link #returnToStorage()}.
 */
public final class PlayerWorkbenches
{
    private static final String WORKBENCHES = "workbenches";
    private static final String DATA_VERSION = "data_version";

    /**
     * Saved with player data as the NBT written by {@link #serialize}
     */
    public static final Codec<PlayerWorkbenches> CODEC = CompoundTag.CODEC.xmap(PlayerWorkbenches::load, PlayerWorkbenches::save);

    private final Map<Identifier, NonNullList<ItemStack>> items = new LinkedHashMap<>();
    private boolean keep;
    private boolean guest;
    private boolean returnToStorage;

    public static PlayerWorkbenches of(Player player)
    {
        return player.getAttachedOrCreate(BDAttachments.WORKBENCHES);
    }

    /**
     * Items retained by workstation {@code workbench}, in {@code size} slots; usable directly as its container contents while the menu is open
     */
    public NonNullList<ItemStack> items(Identifier workbench, int size)
    {
        NonNullList<ItemStack> list = items.get(workbench);
        if (list == null || list.size() < size)
        {
            NonNullList<ItemStack> resized = NonNullList.withSize(size, ItemStack.EMPTY);
            for (int i = 0; list != null && i < list.size(); i++)
                resized.set(i, list.get(i));
            items.put(workbench, resized);
            return resized;
        }
        // If the workstation is smaller than the save, expose only the first slots; extra items remain in the save
        return list.size() == size ? list : new NonNullList<>(list.subList(0, size), ItemStack.EMPTY)
        {
        };
    }

    /**
     * Take all saved inputs, including extra slots from older workstations. Close the menu first.
     */
    public List<ItemStack> takeAll()
    {
        List<ItemStack> stacks = items.values().stream().flatMap(List::stream).filter(stack -> !stack.isEmpty()).toList();
        items.values().forEach(List::clear);
        return stacks;
    }

    /**
     * Keep workstation items when the screen closes
     */
    public boolean keep()
    {
        return keep;
    }

    /**
     * When a workstation is cleared (closing without keeping items or filling a recipe), return items to storage first, otherwise inventory first
     */
    public boolean returnToStorage()
    {
        return returnToStorage;
    }

    // Public terminals can keep inputs for players who never joined a network.
    public boolean isGuest()
    {
        return guest;
    }

    public void setGuest(boolean guest)
    {
        this.guest = guest;
    }

    public void setPreference(boolean returnToStorage, boolean keep)
    {
        this.returnToStorage = returnToStorage;
        this.keep = keep;
    }

    public void serialize(@NotNull ValueOutput output)
    {
        ValueOutput workbenches = output.child(WORKBENCHES);
        for (var entry : items.entrySet())
        {
            if (entry.getValue().stream().allMatch(ItemStack::isEmpty))
                continue;
            var stacks = workbenches.list(entry.getKey().toString(), BDSaveData.STACK_OR_ERROR);
            entry.getValue().forEach(stacks::add);
        }
        output.putInt(DATA_VERSION, LegacyItemData.currentVersion());
        output.putBoolean("keep", keep);
        if (guest) output.putBoolean("guest", true);
        output.putBoolean("return_to_storage", returnToStorage);
    }

    public void deserialize(@NotNull ValueInput input)
    {
        items.clear();
        ValueInput workbenches = input.childOrEmpty(WORKBENCHES);
        int version = input.getIntOr(DATA_VERSION, LegacyItemData.unrecordedVersion());
        for (String key : BDSaveData.compound(input, WORKBENCHES).keySet())
        {
            Identifier id = Identifier.tryParse(key);
            if (id != null)
                items.put(id, load(workbenches, key, version));
        }
        // Before 0.8.2 there was only a crafting grid, with items stored directly in items
        if (!items.containsKey(StorageWorkbenchTypes.CRAFTING))
        {
            NonNullList<ItemStack> grid = load(input, "items", version);
            if (!grid.isEmpty())
                items.put(StorageWorkbenchTypes.CRAFTING, grid);
        }
        keep = input.getBooleanOr("keep", false);
        guest = input.getBooleanOr("guest", false);
        returnToStorage = input.getBooleanOr("return_to_storage", false);
    }

    private static PlayerWorkbenches load(CompoundTag tag)
    {
        PlayerWorkbenches loaded = new PlayerWorkbenches();
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(BeyondDimensions.LOGGER))
        {
            loaded.deserialize(TagValueInput.create(reporter, RegistryAccessResolver.resolve(), tag));
        }
        return loaded;
    }

    private CompoundTag save()
    {
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(BeyondDimensions.LOGGER))
        {
            TagValueOutput output = TagValueOutput.createWithContext(reporter, RegistryAccessResolver.resolve());
            serialize(output);
            return output.buildResult();
        }
    }

    private static NonNullList<ItemStack> load(ValueInput input, String key, int version)
    {
        List<ItemStack> stacks = BDSaveData.stacks(input, key, version);
        NonNullList<ItemStack> out = NonNullList.withSize(stacks.size(), ItemStack.EMPTY);
        for (int i = 0; i < stacks.size(); i++)
            out.set(i, stacks.get(i));
        return out;
    }
}

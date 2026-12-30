package com.wintercogs.beyonddimensions.common.menu.widget;

import com.wintercogs.beyonddimensions.api.storage.handler.impl.AbstractUnorderedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedSlotGroupSync;
import com.wintercogs.beyonddimensions.util.TooltipHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.client.CreativeModeTabSearchRegistry;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * IStackKey client storage for the dimensional network UI. It synchronizes from a specified source and applies search and sorting.
 * <p>
 * This client-only storage view is separate from the real storage to provide a stable view for a time
 * and avoid frequent flickering as real storage changes between the server and client.
 */
public class ClientNetStorage extends AbstractUnorderedStackHandler implements AutoCloseable
{
    private static final int CREATIVE_SORT_LAST = Integer.MAX_VALUE;

    /**
     * The original storage, which is authoritative for the client
     */
    private final AbstractUnorderedStackHandler sourceStorage;

    private final Set<IStackKey<?>> pendingCache = new HashSet<>();

    private boolean mustUpdateAllFromSource = true;

    private final AutoCloseable anySubscriber;
    private final AutoCloseable deltaSubscriber;

    private final ClientNetStorageSearchHelper searchHelper = new ClientNetStorageSearchHelper();

    private final Map<Item, CreativeRank> creativeRankCache = new IdentityHashMap<>();
    private boolean creativeRankCacheBuilt = false;

    private @Nullable List<Integer> cacheIndexes = null;

    // Tooltip cache generation and advanced tooltips setting; a change to either invalidates derived caches such as names and tooltips
    private long cacheEpoch = -1;
    private boolean advancedTooltips;
    private @Nullable ClientLevel cacheLevel;

    // Currently open category tab
    private CategoryFilter category = CategoryFilter.ALL;

    /**
     * Discard derived caches and rebuild the view after a tag, language, resource pack or advanced tooltips change
     *
     * @return whether the cache was reset
     */
    public boolean refreshContext()
    {
        long epoch = TooltipHelper.epoch();
        boolean advanced = Minecraft.getInstance().options.advancedItemTooltips;
        var level = Minecraft.getInstance().level;
        if (epoch == cacheEpoch && advanced == advancedTooltips && cacheLevel == level)
            return false;
        cacheLevel = level;
        cacheEpoch = epoch;
        advancedTooltips = advanced;
        searchHelper.clearDerivedCaches();
        creativeRankCache.clear();
        creativeRankCacheBuilt = false;
        mustUpdateAllFromSource = true;
        cacheIndexes = null;
        return true;
    }

    /**
     * These resources changed in the source storage
     */
    public void sourceChanged(List<IStackKey<?>> keys)
    {
        for (IStackKey<?> key : keys)
        {
            if (!sourceStorage.hasStack(key))
                searchHelper.forget(key);
            if (!mustUpdateAllFromSource)
                pendingCache.add(key);
        }
    }

    // A removal and reinsertion can arrive as one update. Compare times before overwriting them.
    public void checkSortTimes(List<DisorderedSlotGroupSync.Change> changes)
    {
        if (cacheIndexes == null)
            return;
        boolean inserted = sortsBy(StorageSort.INSERTED_TIME);
        boolean modified = sortsBy(StorageSort.MODIFIED_TIME);
        if (!inserted && !modified)
            return;

        for (var change : changes)
        {
            if (inserted && sourceStorage.getCreationTimeMap().getOrDefault(change.key(), 0L) != change.inserted()
                    || modified && sourceStorage.getLastModifiedTimeMap().getOrDefault(change.key(), 0L) != change.modified())
            {
                cacheIndexes = null;
                return;
            }
        }
    }

    private boolean sortsBy(StorageSort policy)
    {
        return lastSortProperties.primarySortPolicy() == policy || lastSortProperties.secondarySortPolicy() == policy;
    }

    /**
     * The filter of a category tab: resources that match the search rule or are among its extra resources. A category with neither shows everything
     */
    public record CategoryFilter(ClientNetStorageSearchHelper.Query query, Set<IStackKey<?>> keys)
    {
        public static final CategoryFilter ALL = new CategoryFilter(ClientNetStorageSearchHelper.Query.EMPTY, Set.of());

        boolean matches(ClientNetStorageSearchHelper helper, IStackKey<?> key)
        {
            if (query.isEmpty() && keys.isEmpty())
                return true;
            return keys.contains(key) || !query.isEmpty() && helper.matches(query, key);
        }
    }

    /**
     * Switch category tabs; do nothing if the category is unchanged
     */
    public void setCategory(CategoryFilter filter)
    {
        if (category.equals(filter))
            return;
        category = filter;
        mustUpdateAllFromSource = true;
        cacheIndexes = null;
    }

    /**
     * Number of resource types in storage matching the category, regardless of the search box
     */
    public int count(CategoryFilter filter)
    {
        refreshContext();
        int count = 0;
        for (KeyAmount ka : sourceStorage.getStorage())
        {
            if (ka != null && !ka.isEmpty() && filter.matches(searchHelper, ka.key()))
                count++;
        }
        return count;
    }


    // Placeholder before the first sort
    private SortProperties lastSortProperties = new SortProperties(StorageSort.NAME, null, false);

    public ClientNetStorage(@NotNull AbstractUnorderedStackHandler sourceStorage)
    {
        // Initialize to KEEP_ZERO here, but set it manually when needed in later calls
        super(ZeroPolicy.KEEP_ZERO, UiTimestampPolicy.NONE);

        this.sourceStorage = sourceStorage;

        this.anySubscriber = this.sourceStorage.subscribeAnyWeak(this, ClientNetStorage::markForceAllUpdate);
        this.deltaSubscriber = this.sourceStorage.subscribeDeltaWeak(this, ClientNetStorage::loadFromDeltaSubscription);
    }

    public void markForceAllUpdate()
    {
        this.mustUpdateAllFromSource = true;
    }

    public void setSearchText(@NotNull String newSearchText)
    {
        Objects.requireNonNull(newSearchText);
        this.searchHelper.loadTexts(newSearchText);
    }

    private void loadFromDeltaSubscription(IStackKey<?> key, long delta, boolean insert)
    {
        if (mustUpdateAllFromSource)
        {
            pendingCache.clear();
            return;
        }

        if (delta != 0)
        {
            pendingCache.add(key);
        }
    }

    public void resolvePendingOrAllUpdate(boolean onlyAmountUpdate)
    {
        refreshContext();
        boolean amountsChanged = false, membershipChanged = false;
        if (mustUpdateAllFromSource)
        {
            pendingCache.clear();
            updateViewFromStorage(onlyAmountUpdate);
            this.mustUpdateAllFromSource = false;
            membershipChanged = true;
        }
        else
        {
            Iterator<IStackKey<?>> it = pendingCache.iterator();
            while (it.hasNext())
            {
                IStackKey<?> key = it.next();
                if (key.isEmpty())
                {
                    it.remove();
                    continue;
                }

                long newAmount = sourceStorage.getStackByKey(key).amount();
                long oldAmount = this.getStackByKey(key).amount();
                if (this.hasStack(key))
                {
                    // A key already in the view matches the filter, so set its amount directly
                    amountsChanged |= oldAmount != newAmount;
                    this.setAmountByKey(key, newAmount);
                }
                else if (!onlyAmountUpdate && matchFilter(key))
                {
                    // Otherwise, add a new key only if it matches the filter and this is not an amount-only update
                    amountsChanged |= oldAmount != newAmount;
                    this.setAmountByKey(key, newAmount);
                }
                membershipChanged |= (oldAmount > 0) != (this.getStackByKey(key).amount() > 0);

                it.remove();
            }
        }

        // If only amounts changed, sorting is needed only when sorting by quantity
        if (membershipChanged || amountsChanged && sortsBy(StorageSort.QUANTITY))
        {
            this.cacheIndexes = null;
        }
    }

    /**
     * Update the view state from the real storage
     */
    private void updateViewFromStorage(boolean onlyAmountUpdate)
    {
        // Update amounts for existing keys in the view only; do not synchronize new keys
        if (onlyAmountUpdate)
        {
            for (IStackKey<?> key : this.storage.keySet())
            {
                // Storage returns 0 internally for a missing key, which is what we want
                long amount = sourceStorage.getStackByKey(key).amount();
                this.setAmountByKey(key, amount);
            }
        }
        // Update the entire state
        else
        {
            this.clearStorage();
            for (KeyAmount ka : this.sourceStorage.getStorage())
            {
                if (ka == null || !matchFilter(ka.key())) continue;

                this.setAmountByKey(ka.key(), ka.amount());
            }
        }
    }

    /**
     * Return an index array for Storage based on the current storage state and sorting policies
     */
    public List<Integer> buildSortedIndex(@NotNull StorageSort primarySortPolicy, @Nullable StorageSort secondarySortPolicy, boolean reverse)
    {
        if (refreshContext())
            resolvePendingOrAllUpdate(false);
        if (cacheIndexes != null
                && primarySortPolicy == lastSortProperties.primarySortPolicy()
                && secondarySortPolicy == lastSortProperties.secondarySortPolicy()
                && reverse == lastSortProperties.reverse())
            return cacheIndexes;

        final boolean useSecondary = (secondarySortPolicy != null && secondarySortPolicy != primarySortPolicy);

        final boolean needNameSort = (primarySortPolicy == StorageSort.NAME) || (useSecondary && secondarySortPolicy == StorageSort.NAME);
        final boolean needModIdSort = (primarySortPolicy == StorageSort.MODID) || (useSecondary && secondarySortPolicy == StorageSort.MODID);
        final boolean needQuantitySort = (primarySortPolicy == StorageSort.QUANTITY) || (useSecondary && secondarySortPolicy == StorageSort.QUANTITY);
        final boolean needMaxStackSort = (primarySortPolicy == StorageSort.MAX_STACK) || (useSecondary && secondarySortPolicy == StorageSort.MAX_STACK);
        final boolean needCreationTimeSort = (primarySortPolicy == StorageSort.INSERTED_TIME) || (useSecondary && secondarySortPolicy == StorageSort.INSERTED_TIME);
        final boolean needModificationTimeSort = (primarySortPolicy == StorageSort.MODIFIED_TIME) || (useSecondary && secondarySortPolicy == StorageSort.MODIFIED_TIME);
        final boolean needCreativeTabSort = (primarySortPolicy == StorageSort.CREATIVE_TAB) || (useSecondary && secondarySortPolicy == StorageSort.CREATIVE_TAB);

        if (needCreativeTabSort)
        {
            ensureCreativeRankCache();
        }

        final @Nullable Map<IStackKey<?>, Long> creationTimeMap = needCreationTimeSort ? sourceStorage.getCreationTimeMap() : null;
        final @Nullable Map<IStackKey<?>, Long> modificationTimeMap = needModificationTimeSort ? sourceStorage.getLastModifiedTimeMap() : null;

        final ArrayList<Row> rows = new ArrayList<>(this.getStorage().size());

        for (int i = 0; i < this.getStorage().size(); i++)
        {
            KeyAmount ka = this.getStorage().get(i);
            if (ka == null || ka.isEmpty()) continue;

            IStackKey<?> key = ka.key();

            String displayName = null;
            String modIdSort = null;

            if (needNameSort)
            {
                displayName = key.getRender().getDisplayName(key).getString();
            }
            if (needModIdSort)
            {
                modIdSort = key.getModId();
            }

            long amt = needQuantitySort ? ka.amount() : 0L;
            long maxStack = needMaxStackSort ? key.getVanillaMaxStackSize() : 0L;
            long ctime = (needCreationTimeSort && creationTimeMap != null) ? creationTimeMap.getOrDefault(key, 0L) : 0L;
            long mtime = (needModificationTimeSort && modificationTimeMap != null) ? modificationTimeMap.getOrDefault(key, 0L) : 0L;
            int creativeTabOrder = CREATIVE_SORT_LAST;
            int creativeItemOrder = CREATIVE_SORT_LAST;
            if (needCreativeTabSort)
            {
                CreativeRank rank = getCreativeRank(key);
                if (rank != null)
                {
                    creativeTabOrder = rank.tabOrder;
                    creativeItemOrder = rank.itemOrder;
                }
            }

            rows.add(new Row(i, displayName, modIdSort, amt, maxStack, ctime, mtime, creativeTabOrder, creativeItemOrder));
        }

        if (!rows.isEmpty())
        {
            final Comparator<Row> primary = buildRowComparator(primarySortPolicy);
            if (useSecondary)
            {
                final Comparator<Row> secondary = buildRowComparator(secondarySortPolicy);
                rows.sort(primary.thenComparing(secondary));
            }
            else
            {
                rows.sort(primary);
            }
            if (reverse)
            {
                Collections.reverse(rows);
            }
        }

        ArrayList<Integer> result = new ArrayList<>(rows.size());
        for (Row row : rows)
        {
            result.add(row.idx);
        }
        this.cacheIndexes = Collections.unmodifiableList(result);
        this.lastSortProperties = new SortProperties(primarySortPolicy, secondarySortPolicy, reverse);
        return this.cacheIndexes;
    }

    /**
     * Category and search filtering
     */
    private boolean matchFilter(IStackKey<?> key)
    {
        return category.matches(searchHelper, key) && searchHelper.matches(key);
    }

    /**
     * Compare the prepared fields in Row
     */
    private Comparator<Row> buildRowComparator(@NotNull StorageSort sort)
    {
        return switch (sort)
        {
            case CREATIVE_TAB -> Comparator
                    .comparingInt((Row r) -> r.creativeTabOrder)
                    .thenComparingInt(r -> r.creativeItemOrder);
            case QUANTITY -> Comparator.comparingLong((Row r) -> r.amount);
            case MAX_STACK -> Comparator.comparingLong((Row r) -> r.maxStack);
            case NAME -> Comparator.comparing((Row r) -> r.name, String::compareTo);
            case MODID -> Comparator.comparing((Row r) -> r.modIdSort, String::compareTo);
            case INSERTED_TIME -> Comparator.comparingLong((Row r) -> r.ctime);
            case MODIFIED_TIME -> Comparator.comparingLong((Row r) -> r.mtime);
        };
    }

    /**
     * @param idx               index into the visual storage
     * @param name              display name (non-null only when needed)
     * @param modIdSort         mod ID (original string for sorting; non-null only when needed)
     * @param amount            amount (meaningful only when needed)
     * @param maxStack          maximum stack size (meaningful only when needed)
     * @param ctime             insertion time (meaningful only when needed)
     * @param mtime             modification time (meaningful only when needed)
     * @param creativeTabOrder  creative mode tab order (meaningful only when needed)
     * @param creativeItemOrder order within the creative mode tab (meaningful only when needed)
     */
    private record Row(int idx, @Nullable String name, @Nullable String modIdSort, long amount, long maxStack,
                       long ctime, long mtime, int creativeTabOrder, int creativeItemOrder)
    {
    }

    private void ensureCreativeRankCache()
    {
        if (creativeRankCacheBuilt || cacheLevel == null) return;

        // Survival players may never have opened the creative inventory.
        var connection = Minecraft.getInstance().getConnection();
        if (CreativeModeTabs.tryRebuildTabContents(cacheLevel.enabledFeatures(), false, cacheLevel.registryAccess()) && connection != null)
        {
            // The creative inventory skips its search index update if the tabs are already current.
            for (CreativeModeTab tab : CreativeModeTabs.allTabs())
            {
                if (!tab.hasSearchBar()) continue;
                List<ItemStack> items = List.copyOf(tab.getDisplayItems());
                connection.searchTrees().updateCreativeTooltips(cacheLevel.registryAccess(), items, CreativeModeTabSearchRegistry.getNameSearchKey(tab));
                connection.searchTrees().updateCreativeTags(items, CreativeModeTabSearchRegistry.getTagSearchKey(tab));
            }
        }

        creativeRankCache.clear();
        int tabOrder = 0;
        for (CreativeModeTab tab : getCreativeTabsInOrder())
        {
            if (!tab.getType().equals(CreativeModeTab.Type.CATEGORY))
            {
                continue;
            }

            int itemOrder = 0;
            for (ItemStack stack : tab.getDisplayItems())
            {
                if (stack == null || stack.isEmpty())
                {
                    continue;
                }

                Item item = stack.getItem();
                creativeRankCache.putIfAbsent(item, new CreativeRank(tabOrder, itemOrder));
                itemOrder++;
            }

            tabOrder++;
        }

        creativeRankCacheBuilt = true;
    }

    private @Nullable CreativeRank getCreativeRank(@NotNull IStackKey<?> key)
    {
        if (!(key instanceof ItemStackKey itemStackKey))
        {
            return null;
        }

        return creativeRankCache.get(itemStackKey.getSource());
    }

    private List<CreativeModeTab> getCreativeTabsInOrder()
    {
        List<CreativeModeTab> orderedTabs = CreativeModeTabRegistry.getSortedCreativeModeTabs();
        if (!orderedTabs.isEmpty())
        {
            return orderedTabs;
        }

        return BuiltInRegistries.CREATIVE_MODE_TAB.stream()
                .sorted(Comparator.comparing(tab -> String.valueOf(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab))))
                .toList();
    }

    private record CreativeRank(int tabOrder, int itemOrder)
    {
    }

    private record SortProperties(StorageSort primarySortPolicy, @Nullable StorageSort secondarySortPolicy,
                                  boolean reverse)
    {
    }

    /**
     * Unsubscribe from the source storage and clear the view
     */
    @Override
    public void close()
    {
        closeQuietly(anySubscriber);
        closeQuietly(deltaSubscriber);
        pendingCache.clear();
        cacheIndexes = null;
        searchHelper.clearDerivedCaches();
        creativeRankCache.clear();
        clearStorage();
    }

    private static void closeQuietly(AutoCloseable subscriber)
    {
        try
        {
            subscriber.close();
        }
        catch (Exception ignored)
        {
            // The subscription holds only a weak reference, so failure to close does not affect the view
        }
    }
}

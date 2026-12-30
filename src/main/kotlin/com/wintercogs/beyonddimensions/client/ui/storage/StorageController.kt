package com.wintercogs.beyonddimensions.client.ui.storage

import com.wintercogs.beyonddimensions.Config
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey
import com.wintercogs.beyonddimensions.client.ui.base.resourceIcon
import com.wintercogs.beyonddimensions.client.ui.storage.extension.StorageWorkbenchHost
import com.wintercogs.beyonddimensions.client.ui.storage.extension.sendWorkbenchPreference
import com.wintercogs.beyonddimensions.client.ui.storage.section.bottomHeight
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu
import com.wintercogs.beyonddimensions.common.menu.interaction.ResourceContents
import com.wintercogs.beyonddimensions.common.menu.widget.ClientNetStorage
import com.wintercogs.beyonddimensions.common.menu.widget.ClientNetStorageSearchHelper
import com.wintercogs.beyonddimensions.common.menu.widget.StorageSort
import com.wintercogs.beyonddimensions.common.menu.widget.slot.DisorderedStackTypedSlot
import com.wintercogs.beyonddimensions.config.ClientConfigRuntime
import com.wintercogs.beyonddimensions.integration.RecipeViewerSearch
import com.wintercogs.beyonddimensions.network.packet.c2s.OpenPrimaryNetSwitcherPacket
import com.wintercogs.beyonddimensions.util.UIDataHelper
import dev.compixel.forge.item.ItemIcon
import net.minecraft.util.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.resources.language.I18n
import net.minecraft.locale.Language
import net.neoforged.neoforge.client.network.ClientPacketDistributor

/** Appearance of a category tab in the UI: name and icon */
data class CategoryTab(val name: String, val icon: ItemIcon?)

/** One of the extra resources in the category editor */
data class CategoryKey(val icon: ItemIcon, val name: String)

/** The category editor, editing category [index]. [inspected] is the selected extra resource, and [chips] are the search terms that match it */
data class CategoryEditor(
    val index: Int,
    val name: String,
    val icon: ItemIcon?,
    val search: String,
    val matches: Int,
    val keys: List<CategoryKey>,
    val inspected: Int,
    val chips: List<String>,
)

/**
 * Storage slot context menu. [serial] differs each time it opens; [slot] is the menu slot it belongs to; [takeable] is the maximum amount that can be taken, or 0 for non-items.
 * [categories] are the names of the tabs it can add to, each with its index among all tabs.
 */
data class SlotMenu(val serial: Int, val slot: Int, val takeable: Int, val categories: List<IndexedValue<String>>)

/** How long to wait after category edits stop before writing the file */
private const val SAVE_DELAY_MILLIS = 1000L

/**
 * Storage screen controller, running on the game thread.
 */
class StorageController(
    private val menu: DimensionsNetMenu,
    private val workbenches: StorageWorkbenchHost,
    private val sidePanelWidth: () -> Int = { 0 },
    private val onOpenCategoryEditor: () -> Unit = {},
    private val onCloseCategoryEditor: () -> Unit = {},
) {
    private var pendingSearch: String? = null
    private var lastSearch = ClientConfigRuntime.storageSearch
    private val player = menu.player.uuid
    private val registries = menu.player.registryAccess()
    private var categories = StorageCategories.load(player, registries)
    private var selected =
        StorageCategories.selected[player]?.takeIf { it in categories.indices } ?: if (categories.isEmpty()) -1 else 0
    private var editing = -1
    private var inspected = -1

    // Slot rows and columns depend on whether the work area is open; rearrange when a recipe viewer opens it elsewhere.
    private var fittedShown = false

    // Always use the same query object for the same search expression so category matches can be cached.
    private val queries = HashMap<String, ClientNetStorageSearchHelper.Query>()
    private val icons = HashMap<IStackKey<*>, ItemIcon>()
    private var matches = 0
    private var countedEditing = -1
    private var countedVersion = -1
    private var countedStored = -1
    private var countedAt = 0L

    // Increment on each category change to recalculate the number of matching types in the editor.
    private var version = 0
    private var menuTarget: MenuTarget? = null
    private var menuSerial = 0

    // Reuse the last tab list while categories remain unchanged to avoid rebuilding it every tick.
    private var tabsVersion = -1
    private var tabsLanguage: Language? = null
    private var cachedTabs: List<CategoryTab> = emptyList()

    // Time of the last category change not yet written to the file; 0 means all changes are saved.
    private var unsavedSince = 0L

    /** Resource targeted by the context menu */
    private class MenuTarget(val slot: Int, val key: IStackKey<*>, val amount: Long, val firstRow: Int)

    init {
        menu.loadSearchText(lastSearch)
        menu.setCategory(filterOf(categories.getOrNull(selected)))
        // The saved scroll row depends on the actual column count, so set the columns before restoring it.
        fitViewport()
        restoreTransferContext()
        sendWorkbenchPreference(menu)
    }

    val networkName: String
        get() = menu.networkName().string

    internal val networkCustomName: String
        get() = menu.networkCustomName()

    val networkId: Int
        get() = menu.networkId()

    val columns: Int
        get() = menu.columns

    val rows: Int
        get() = menu.lines

    val firstRow: Int
        get() = menu.lineData

    val totalRows: Int
        get() = menu.maxLineData + menu.lines

    val searchText: String
        get() = lastSearch

    /** Open category tab, or -1 if none */
    val selectedCategory: Int
        get() = selected

    val categoryTabs: List<CategoryTab>
        get() {
            if (tabsVersion != version || tabsLanguage !== Language.getInstance()) {
                tabsLanguage = Language.getInstance()
                tabsVersion = version
                cachedTabs = categories.map { CategoryTab(it.displayName, it.icon?.let(::iconOf)) }
            }
            return cachedTabs
        }

    val sort: StorageSort
        get() = ClientConfigRuntime.storageSort

    val secondarySort: StorageSort?
        get() = ClientConfigRuntime.storageSecondarySort.takeIf { ClientConfigRuntime.storageUseSecondarySort }

    val reverse: Boolean
        get() = ClientConfigRuntime.storageReverse

    val preferredColumns: Int
        get() = ClientConfigRuntime.storageColumns

    val preferredRows: Int
        get() = ClientConfigRuntime.storageRows

    val uiScale: Int
        get() = ClientConfigRuntime.storageUiScale

    val screenTransitions: Boolean
        get() = ClientConfigRuntime.screenTransitions

    val autoMinRows: Int
        get() = ClientConfigRuntime.storageAutoMinRows

    val maxUiScale: Int
        get() {
            val window = Minecraft.getInstance().window
            return maxOf(window.guiScale.toInt().coerceAtLeast(1), maxWindowScale(window.width, window.height))
                .coerceAtMost(StorageUiScale.MAX_FIXED)
        }

    /** Open a menu when right-clicking a resource with an empty hand; otherwise take half. */
    val rightClickMenu: Boolean
        get() = ClientConfigRuntime.storageRightClickMenu

    val dropKey: Boolean
        get() = ClientConfigRuntime.storageDropKey

    val keepSearch: Boolean
        get() = ClientConfigRuntime.storageKeepSearch

    val syncSearch: Boolean
        get() = ClientConfigRuntime.recipeViewerSyncSearch

    /** Keep items in the workstation after closing the screen. */
    val keepCrafting: Boolean
        get() = ClientConfigRuntime.craftingKeepGrid

    /** When clearing a workstation, prefer returning items to storage, or to the inventory otherwise. */
    val returnToStorage: Boolean
        get() = ClientConfigRuntime.craftingReturnToStorage

    /** Workstation displayed in the work area */
    val workbench: String
        get() = workbenches.resolve(ClientConfigRuntime.storageWorkbench)

    /** Whether the work area is open */
    val workbenchShown: Boolean
        get() = fittedShown

    fun search(text: String) {
        pendingSearch = text
    }

    // Minecraft delivers each code point of one text input separately. Scan storage only for the final text.
    fun flushSearch() {
        val text = pendingSearch ?: return
        pendingSearch = null
        if (ClientConfigRuntime.recipeViewerSyncSearch) {
            RecipeViewerSearch.set(text)
            applySearch(RecipeViewerSearch.get() ?: text)
        } else applySearch(text)
    }

    fun scrollBy(rows: Int) = scrollTo(menu.lineData + rows)

    fun scrollTo(row: Int) {
        val target = row.coerceIn(0, menu.maxLineData)
        if (target == menu.lineData) return
        menu.lineData = target
        menu.buildIndexList()
    }

    /** Player-selected preferred rows and columns, written to config */
    fun setPreferredSize(columns: Int, rows: Int) {
        ClientConfigRuntime.storageColumns = columns
        ClientConfigRuntime.storageRows = rows
        Config.INSTANCE.clientConfig.STORAGE_COLUMNS.set(columns)
        Config.INSTANCE.clientConfig.STORAGE_ROWS.set(rows)
        Config.INSTANCE.clientConfig.STORAGE_ROWS.save()
        fitViewport()
    }

    /** Player-selected storage screen scale (0 automatic, -1 follow game, positive integer fixed scale), written to config */
    fun setUiScale(scale: Int) {
        val clamped = scale.coerceIn(StorageUiScale.FOLLOW_GAME, StorageUiScale.MAX_FIXED)
        ClientConfigRuntime.storageUiScale = clamped
        Config.INSTANCE.clientConfig.STORAGE_UI_SCALE.set(clamped)
        Config.INSTANCE.clientConfig.STORAGE_UI_SCALE.save()
        fitViewport()
    }

    fun setScreenTransitions(enabled: Boolean) {
        ClientConfigRuntime.screenTransitions = enabled
        Config.INSTANCE.clientConfig.SCREEN_TRANSITIONS.set(enabled)
        Config.INSTANCE.clientConfig.SCREEN_TRANSITIONS.save()
    }

    /** Minimum rows to try to display in the worst case under automatic scaling (at least 2), written to config */
    fun setAutoMinRows(rows: Int) {
        val clamped = rows.coerceIn(2, 99)
        ClientConfigRuntime.storageAutoMinRows = clamped
        Config.INSTANCE.clientConfig.STORAGE_AUTO_MIN_ROWS.set(clamped)
        Config.INSTANCE.clientConfig.STORAGE_AUTO_MIN_ROWS.save()
        fitViewport()
    }

    fun selectCategory(index: Int) = select(index)

    /** Create a category and open the editor. */
    fun addCategory() {
        categories = categories + StorageCategory(I18n.get("ui.beyonddimensions.storage.category.new"))
        save()
        openEditor(categories.lastIndex)
        onOpenCategoryEditor()
        fitViewport()
    }

    fun editCategory(index: Int) {
        openEditor(index)
        onOpenCategoryEditor()
        fitViewport()
    }

    fun closeEditor() {
        clearEditorSelection()
        onCloseCategoryEditor()
        fitViewport()
    }

    /** Clear the category being edited when the side panel closes or switches to another panel. */
    internal fun clearEditorSelection() {
        editing = -1
        inspected = -1
    }

    fun deleteCategory(index: Int) {
        val closed = editing == index
        delete(index)
        if (closed) onCloseCategoryEditor()
        fitViewport()
    }

    fun moveCategory(from: Int, to: Int) = move(from, to)

    fun renameCategory(name: String) = edit { it.copy(name = name, defaultName = false) }

    fun setCategorySearch(text: String) = edit { it.copy(search = text) }

    /** Left-click to set the carried item as the icon; right-click to clear it. */
    fun clickCategoryIcon(right: Boolean) {
        val carried = menu.carried
        if (right) edit { it.copy(icon = null) }
        else if (!carried.isEmpty) edit { it.copy(icon = ItemStackKey(carried)) }
    }

    /** Click extra resource [index]: left-click lists its search terms, right-click removes it. Clicking the empty slot at the end adds the carried item or what the carried container holds */
    fun clickCategoryKey(index: Int, right: Boolean) = clickKey(index, right)

    /** Add a form to the search expression: holding Shift requires it and existing conditions to match; otherwise either can match. */
    fun appendToSearch(text: String) = edit { category ->
        val search = category.search.trimEnd()
        category.copy(
            search = when {
                search.isEmpty() -> text
                Minecraft.getInstance().hasShiftDown() -> "$search $text"
                else -> ClientNetStorageSearchHelper.Query.addAlternative(category.search, text)
            }
        )
    }

    fun takeFromMenu(amount: Int) {
        currentTarget()?.let { menu.commands().take(it.slot, it.key, amount.toLong()) }
        menuTarget = null
    }

    fun addToCategory(index: Int) {
        val key = currentTarget()?.key
        menuTarget = null
        if (key != null && index in categories.indices) {
            update(index) { if (key in it.keys) it else it.copy(keys = it.keys + key) }
        }
    }

    fun closeSlotMenu() {
        menuTarget = null
    }

    fun setSort(policy: StorageSort) {
        ClientConfigRuntime.storageSort = policy
        Config.INSTANCE.clientConfig.STORAGE_SORT.set(policy)
        Config.INSTANCE.clientConfig.STORAGE_SORT.save()
        menu.buildIndexList()
    }

    fun setSecondarySort(policy: StorageSort?) {
        // Selecting "none" only turns off the switch; the previous secondary sort remains in config.
        ClientConfigRuntime.storageUseSecondarySort = policy != null
        Config.INSTANCE.clientConfig.STORAGE_USE_SECONDARY_SORT.set(policy != null)
        if (policy != null) {
            ClientConfigRuntime.storageSecondarySort = policy
            Config.INSTANCE.clientConfig.STORAGE_SECONDARY_SORT.set(policy)
        }
        Config.INSTANCE.clientConfig.STORAGE_SECONDARY_SORT.save()
        menu.buildIndexList()
    }

    fun setReverse(enabled: Boolean) {
        ClientConfigRuntime.storageReverse = enabled
        Config.INSTANCE.clientConfig.STORAGE_REVERSE.set(enabled)
        Config.INSTANCE.clientConfig.STORAGE_REVERSE.save()
        menu.buildIndexList()
    }

    fun setKeepSearch(enabled: Boolean) {
        ClientConfigRuntime.storageKeepSearch = enabled
        Config.INSTANCE.clientConfig.STORAGE_KEEP_SEARCH.set(enabled)
        Config.INSTANCE.clientConfig.STORAGE_KEEP_SEARCH.save()
    }

    fun setSyncSearch(enabled: Boolean) {
        ClientConfigRuntime.recipeViewerSyncSearch = enabled
        Config.INSTANCE.clientConfig.RECIPE_VIEWER_SYNC_SEARCH.set(enabled)
        Config.INSTANCE.clientConfig.RECIPE_VIEWER_SYNC_SEARCH.save()
        if (enabled) RecipeViewerSearch.set(lastSearch)
    }

    fun setRightClickMenu(enabled: Boolean) {
        ClientConfigRuntime.storageRightClickMenu = enabled
        Config.INSTANCE.clientConfig.STORAGE_RIGHT_CLICK_MENU.set(enabled)
        Config.INSTANCE.clientConfig.STORAGE_RIGHT_CLICK_MENU.save()
    }

    fun setDropKey(enabled: Boolean) {
        ClientConfigRuntime.storageDropKey = enabled
        Config.INSTANCE.clientConfig.STORAGE_DROP_KEY.set(enabled)
        Config.INSTANCE.clientConfig.STORAGE_DROP_KEY.save()
    }

    fun openSwitcher() {
        saveTransferContext()
        ClientPacketDistributor.sendToServer(OpenPrimaryNetSwitcherPacket())
    }

    fun setKeepCrafting(enabled: Boolean) {
        ClientConfigRuntime.craftingKeepGrid = enabled
        Config.INSTANCE.clientConfig.CRAFTING_KEEP_GRID.set(enabled)
        Config.INSTANCE.clientConfig.CRAFTING_KEEP_GRID.save()
        sendWorkbenchPreference(menu)
    }

    /** Set where items return when a workstation is cleared. Shared by all workstations and written to config. */
    fun setReturnToStorage(enabled: Boolean) {
        ClientConfigRuntime.craftingReturnToStorage = enabled
        Config.INSTANCE.clientConfig.CRAFTING_RETURN_TO_STORAGE.set(enabled)
        Config.INSTANCE.clientConfig.CRAFTING_RETURN_TO_STORAGE.save()
        sendWorkbenchPreference(menu)
    }

    /** Open or close the work area and write the setting to config. */
    fun setShowWorkbench(shown: Boolean) {
        StorageWorkbenchChoice.show(shown)
        fitViewport()
    }

    /** Select the workstation displayed in the work area and write the setting to config. */
    fun selectWorkbench(id: String) {
        StorageWorkbenchChoice.select(id)
        fitViewport()
    }

    /** Calculate the integer scale for the storage screen with the current framebuffer and vanilla [guiScale]. */
    fun effectiveScale(framebufferWidth: Int, framebufferHeight: Int, guiScale: Int): Int =
        storageUiScale(
            framebufferWidth = framebufferWidth,
            framebufferHeight = framebufferHeight,
            guiScale = guiScale,
            configuredScale = ClientConfigRuntime.storageUiScale,
            autoMinRows = ClientConfigRuntime.storageAutoMinRows,
            sidePanelWidth = sidePanelWidth(),
            preferredColumns = ClientConfigRuntime.storageColumns,
            preferredRows = ClientConfigRuntime.storageRows,
            bottomHeight = { width -> bottomHeight(width, workbenches, shown = !workbenches.isEmpty) },
        )

    /** Set the actual slot rows and columns on the menu according to screen size and the work area. */
    fun fitViewport() {
        val window = Minecraft.getInstance().window
        val scale = effectiveScale(window.width, window.height, window.guiScale.toInt()).toFloat()
        val shown = workbenchShown()
        fittedShown = shown
        val (columns, rows) = fittedGridSize(
            screenWidth = (window.width / scale).toInt(),
            screenHeight = (window.height / scale).toInt(),
            sidePanelWidth = sidePanelWidth(),
            preferredColumns = ClientConfigRuntime.storageColumns,
            preferredRows = ClientConfigRuntime.storageRows,
            bottomHeight = { width -> bottomHeight(width, workbenches, shown) },
        )
        menu.setViewport(columns, rows)
    }

    // The work area cannot open when no workstation is available.
    private fun workbenchShown() = ClientConfigRuntime.storageWorkbenchShown && !workbenches.isEmpty

    private fun applySearch(text: String) {
        if (text == lastSearch) return
        lastSearch = text
        ClientConfigRuntime.storageSearch = text
        menu.loadSearchText(text)
        menu.lineData = 0
        menu.markForceAllUpdateClientView()
        menu.updateViewerStorage(false)
    }

    /** Sync changes to the recipe viewer search box to this screen. */
    private fun followViewerSearch() {
        val viewer = RecipeViewerSearch.get() ?: return
        if (viewer != lastSearch) applySearch(viewer)
    }

    /** Storage slot context menu: when enabled in config, right-clicking a nonempty slot with an empty hand opens it. Returns whether it opened. */
    fun openSlotMenu(slotId: Int): Boolean {
        if (!ClientConfigRuntime.storageRightClickMenu) return false
        val resource = (menu.slots.getOrNull(slotId) as? DisorderedStackTypedSlot)?.stack ?: return false
        val key = resource.key()
        if (key.isEmpty || (key !is ItemStackKey && menuCategories().isEmpty())) return false
        menuTarget = MenuTarget(slotId, key, resource.amount(), firstRow)
        menuSerial++
        return true
    }

    // The untouched All tab already shows everything; an entry of its own would hide all the rest.
    private fun menuCategories() = categories.withIndex()
        .filterNot { (_, tab) -> tab.defaultName && tab.search.isBlank() && tab.keys.isEmpty() }
        .map { (index, tab) -> IndexedValue(index, tab.displayName) }

    // A sort or scroll can put a different resource under the popup while it is open, and a smaller window can hide the slot.
    private fun currentTarget(): MenuTarget? {
        val target = menuTarget ?: return null
        val slot = menu.slots.getOrNull(target.slot) as? DisorderedStackTypedSlot
        val visible = target.slot - menu.storageStartIndex < columns * rows
        if (visible && target.firstRow == firstRow && slot?.stack?.key() == target.key) return target
        closeSlotMenu()
        return null
    }

    fun slotMenuState(): SlotMenu? {
        val target = currentTarget() ?: return null
        val key = target.key
        // The amount is as of menu opening; the server takes items according to actual stock.
        val takeable =
            if (key is ItemStackKey) minOf(
                target.amount,
                key.vanillaMaxStackSize,
                Int.MAX_VALUE.toLong()
            ).toInt() else 0
        val tabs = menuCategories()
        if (takeable <= 0 && tabs.isEmpty()) return null
        return SlotMenu(menuSerial, target.slot, takeable, tabs)
    }

    /** Editor: the category being edited is independent of the open category. Recount matching types on category or storage type count changes, otherwise at most once per second. */
    fun editorState(): CategoryEditor? {
        val category = categories.getOrNull(editing) ?: return null
        val stored = menu.storage.storage.size
        val now = Util.getMillis()
        val changed = countedEditing != editing || countedVersion != version || countedStored != stored
        if (changed || now - countedAt >= 1000) {
            countedEditing = editing
            countedVersion = version
            countedStored = stored
            countedAt = now
            matches = menu.clientNetStorage?.count(filterOf(category)) ?: 0
        }
        val inspectedKey = category.keys.getOrNull(inspected) ?: category.icon
        return CategoryEditor(
            index = editing,
            name = category.displayName,
            icon = category.icon?.let(::iconOf),
            search = category.search,
            matches = matches,
            keys = category.keys.map { CategoryKey(iconOf(it), nameOf(it)) },
            inspected = if (inspected in category.keys.indices) inspected else -1,
            chips = inspectedKey?.let(::chipsOf).orEmpty(),
        )
    }

    /** Search expression conditions for a resource: mod, resource type, ID, tags, durability, and extra components */
    private fun chipsOf(key: IStackKey<*>): List<String> {
        val chips = ArrayList<String>()
        chips += "@" + key.modId.lowercase()
        chips += "~" + key.typeId.path.substringAfterLast('/')
        // Resource IDs such as energy are the same as their type IDs, so do not list them twice.
        if (key.sourceId != key.typeId) chips += "*" + key.sourceId.path
        key.tags.map { "#" + it.location() }.sorted().forEach { chips += it }
        val stack = (key as? ItemStackKey)?.readOnlyStack
        if (stack != null && stack.isDamageableItem) chips += "%"
        val patch =
            when (key) {
                is ItemStackKey -> key.readOnlyStack.componentsPatch
                is FluidStackKey -> key.readOnlyStack.componentsPatch
                else -> null
            }
        if (patch != null && !patch.isEmpty) chips += "&"
        return chips
    }

    // Item display names have square brackets; use the name without brackets in the UI.
    private fun nameOf(key: IStackKey<*>): String =
        if (key is ItemStackKey) key.readOnlyStack.hoverName.string else key.render.getDisplayName(key).string

    private fun iconOf(key: IStackKey<*>) = icons.getOrPut(key) { resourceIcon(key) }

    private fun filterOf(category: StorageCategory?): ClientNetStorage.CategoryFilter {
        if (category == null) return ClientNetStorage.CategoryFilter.ALL
        val query = queries.getOrPut(category.search) { ClientNetStorageSearchHelper.Query.parse(category.search) }
        return ClientNetStorage.CategoryFilter(query, category.keys.toSet())
    }

    private fun select(index: Int) {
        val target = if (index in categories.indices) index else -1
        // Do not reapply an already open category when selected, preserving the scroll position.
        if (target == selected) return
        selected = target
        if (target >= 0) StorageCategories.selected[player] = target else StorageCategories.selected.remove(player)
        applyCategory()
    }

    private fun applyCategory() {
        val filter = filterOf(categories.getOrNull(selected))
        menu.setCategory(filter)
        menu.lineData = 0
        menu.updateViewerStorage(false)
    }

    /** Open category [index] in the editor without switching the currently open category. */
    private fun openEditor(index: Int) {
        if (index !in categories.indices) return
        if (index != editing) inspected = -1
        editing = index
    }

    /** Modify the category in the editor. */
    private fun edit(change: (StorageCategory) -> StorageCategory) {
        if (editing in categories.indices) update(editing, change)
    }

    private fun update(index: Int, change: (StorageCategory) -> StorageCategory) {
        val before = categories[index]
        val after = change(before)
        if (after == before) return
        categories = categories.toMutableList().also { it[index] = after }
        save()
        if (index == selected && (after.search != before.search || after.keys != before.keys)) applyCategory()
    }

    private fun clickKey(index: Int, right: Boolean) {
        val category = categories.getOrNull(editing) ?: return
        if (index in category.keys.indices) {
            if (!right) {
                inspected = if (inspected == index) -1 else index
                return
            }
            if (inspected == index) inspected = -1 else if (inspected > index) inspected--
            edit { it.copy(keys = it.keys.filterIndexed { i, _ -> i != index }) }
            return
        }
        val carried = menu.carried
        if (carried.isEmpty) return
        val key = if (right) ResourceContents.of(carried) else ItemStackKey(carried.copyWithCount(1))
        if (key == null || key in category.keys) return
        edit { it.copy(keys = it.keys + key) }
    }

    private fun delete(index: Int) {
        if (index !in categories.indices) return
        categories = categories.filterIndexed { i, _ -> i != index }
        save()
        if (editing == index) inspected = -1
        editing =
            when {
                editing == index -> -1
                editing > index -> editing - 1
                else -> editing
            }
        selected =
            when {
                selected == index -> minOf(index, categories.lastIndex)
                selected > index -> selected - 1
                else -> selected
            }
        if (selected >= 0) StorageCategories.selected[player] = selected else StorageCategories.selected.remove(player)
        applyCategory()
    }

    private fun move(from: Int, to: Int) {
        if (from !in categories.indices || to !in categories.indices || from == to) return
        val list = categories.toMutableList()
        list.add(to, list.removeAt(from))
        categories = list
        save()
        fun moved(index: Int) =
            when {
                index == from -> to
                from < to && index in from + 1..to -> index - 1
                from > to && index in to until from -> index + 1
                else -> index
            }
        selected = moved(selected)
        editing = if (editing >= 0) moved(editing) else -1
        if (selected >= 0) StorageCategories.selected[player] = selected
    }

    /** Sync recipe viewer search and externally opened work area every tick. Write categories after edits stop for a while, not on every character. */
    fun tick() {
        flushSearch()
        if (ClientConfigRuntime.recipeViewerSyncSearch) followViewerSearch()
        if (workbenchShown() != fittedShown) fitViewport()
        if (unsavedSince != 0L && Util.getMillis() - unsavedSince >= SAVE_DELAY_MILLIS) saveNow()
    }

    /** Immediately write unsaved categories to the file; called when the menu closes. */
    fun saveNow() {
        if (unsavedSince == 0L) return
        unsavedSince = 0L
        StorageCategories.save(player, registries)
    }

    private fun save() {
        version++
        StorageCategories.update(player, categories)
        unsavedSince = Util.getMillis()
        // Every keystroke while editing a search parses a query; retain only those still in use.
        val searches = categories.mapTo(HashSet()) { it.search }
        queries.keys.retainAll(searches)
    }

    // The server switches menus directly (see SwitchMenuProvider). The cursor stays in place, so only save the scroll position.
    private fun saveTransferContext() {
        UIDataHelper.currentPage = menu.lineData
        UIDataHelper.isTransfer = true
    }

    private fun restoreTransferContext() {
        if (!UIDataHelper.isTransfer) return
        UIDataHelper.isTransfer = false
        menu.lineData = UIDataHelper.currentPage
    }

    /** Keep or clear search text on menu close according to preference. */
    fun saveSearch() {
        flushSearch()
        val keep = ClientConfigRuntime.storageKeepSearch && lastSearch.isNotEmpty()
        val saved = if (keep) lastSearch else ""
        ClientConfigRuntime.storageSearch = saved
        Config.INSTANCE.clientConfig.STORAGE_SEARCH.set(saved)
        Config.INSTANCE.clientConfig.STORAGE_SEARCH.save()
    }
}

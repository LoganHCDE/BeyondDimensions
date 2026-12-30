package com.wintercogs.beyonddimensions.client.ui.storage

import net.fabricmc.loader.api.FabricLoader
import com.google.gson.*
import com.mojang.logging.LogUtils
import com.mojang.serialization.JsonOps
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey
import net.minecraft.client.resources.language.I18n
import net.minecraft.core.HolderLookup
import net.minecraft.resources.RegistryOps
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.*

/** A category tab in the storage screen: resources matching [search] or in [keys] belong to it; if neither is present, it contains all resources. */
data class StorageCategory @JvmOverloads constructor(
    val name: String,
    val icon: IStackKey<*>? = null,
    val search: String = "",
    val keys: List<IStackKey<*>> = emptyList(),
    val defaultName: Boolean = false,
) {
    val displayName: String
        get() = if (defaultName) I18n.get("ui.beyonddimensions.storage.all") else name
}

/**
 * Category tabs are saved on the client, one set per player, and are available when opening storage on any network.
 * The file is config/beyonddimensions/storage_categories.json; read and write it on the game thread.
 */
object StorageCategories {
    private const val FORMAT = 1
    // Older clients saved the translated label of the first, unfiltered tab as a literal name.
    private val legacyNames = setOf("All", "Alle", "Todo", "Tout", "Tudo", "Все", "すべて", "전체", "全部")
    private val logger = LogUtils.getLogger()
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    private val file
        get() = FabricLoader.getInstance().configDir.resolve("beyonddimensions/storage_categories.json")

    // Keys refer to the registries of one connection and cannot be compared or saved with those of another
    private class Loaded(val registries: HolderLookup.Provider?, val categories: List<StorageCategory>)

    private val loaded = HashMap<UUID, Loaded>()

    /** Last category tab opened by each player in this game session */
    val selected = HashMap<UUID, Int>()

    /** Player category tabs; only one "All" tab if none exist yet */
    fun load(player: UUID, registries: HolderLookup.Provider): List<StorageCategory> =
        loaded[player]?.takeIf { it.registries === registries }?.categories ?: run {
            val saved = read()?.getAsJsonObject("players")?.get(player.toString())
            if (saved is JsonArray) saved.mapIndexedNotNull { index, tab -> decode(tab, registries, index == 0) }
            else listOf(StorageCategory("", defaultName = true))
        }.also { loaded[player] = Loaded(registries, it) }

    /** Change a player's categories; call [save] separately to write them to the file. */
    fun update(player: UUID, categories: List<StorageCategory>) {
        loaded[player] = Loaded(loaded[player]?.registries, categories)
    }

    /** Write the player's current categories to the file, leaving other players' sections unchanged. */
    fun save(player: UUID, registries: HolderLookup.Provider) {
        val categories = loaded[player]?.categories ?: return
        val saved = read()
        if (saved == null) keepUnreadable()
        val document = saved ?: JsonObject().apply { addProperty("format", FORMAT) }
        val players = document.getAsJsonObject("players") ?: JsonObject().also { document.add("players", it) }
        players.add(player.toString(), JsonArray().apply { categories.forEach { add(encode(it, registries)) } })
        try {
            val path = file
            Files.createDirectories(path.parent)
            val temporary = path.resolveSibling("${path.fileName}.tmp")
            Files.writeString(temporary, gson.toJson(document))
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (error: Exception) {
            logger.warn("Cannot save storage categories", error)
        }
    }

    // Move a file that cannot be read aside, so that the player can repair it instead of losing every tab in it
    private fun keepUnreadable() {
        val path = file
        if (!Files.exists(path)) return
        try {
            val kept = path.resolveSibling("${path.fileName}.broken")
            Files.move(path, kept, StandardCopyOption.REPLACE_EXISTING)
            logger.warn("Moved the unreadable storage categories to {}", kept)
        } catch (error: Exception) {
            logger.warn("Cannot keep a copy of the unreadable storage categories", error)
        }
    }

    private fun read(): JsonObject? {
        val path = file
        if (!Files.exists(path)) return null
        return try {
            val root = Files.newBufferedReader(path).use(JsonParser::parseReader)
            val document = root as? JsonObject ?: return null
            val format = document.get("format") as? JsonPrimitive ?: return null
            val players = document.get("players")
            document.takeIf {
                format.isNumber && format.asString == FORMAT.toString() &&
                    (players == null || players is JsonObject && players.entrySet().all { it.value is JsonArray })
            }
        } catch (error: Exception) {
            logger.warn("Cannot read storage categories", error)
            null
        }
    }

    private fun encode(category: StorageCategory, registries: HolderLookup.Provider) =
        JsonObject().apply {
            addProperty("name", category.displayName)
            if (category.defaultName || category.name.isEmpty() || category.name in legacyNames) addProperty("default_name", category.defaultName)
            category.icon?.let { icon -> encodeKey(icon, registries)?.let { add("icon", it) } }
            addProperty("search", category.search)
            add("keys", JsonArray().apply { category.keys.forEach { key -> encodeKey(key, registries)?.let(::add) } })
        }

    private fun decode(element: JsonElement, registries: HolderLookup.Provider, first: Boolean): StorageCategory? {
        val json = element as? JsonObject ?: return null
        fun text(field: String) = (json.get(field) as? JsonPrimitive)?.takeIf { it.isString }?.asString
        val name = text("name") ?: return null
        val defaultName = (json.get("default_name") as? JsonPrimitive)?.takeIf { it.isBoolean }?.asBoolean
            ?: (first && (name.isEmpty() || name in legacyNames) && !json.has("icon") && text("search").isNullOrEmpty() &&
                    (json.get("keys") as? JsonArray)?.size() == 0)
        return StorageCategory(
            name = if (defaultName) "" else name,
            defaultName = defaultName,
            icon = json.get("icon")?.let { decodeKey(it, registries) },
            search = text("search").orEmpty(),
            keys = (json.get("keys") as? JsonArray)?.mapNotNull { decodeKey(it, registries) }.orEmpty(),
        )
    }

    private fun encodeKey(key: IStackKey<*>, registries: HolderLookup.Provider): JsonElement? =
        IStackKey.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), key).result().orElse(null)

    // Wrap unreadable resources (such as those from a removed mod) as error data and restore them when the mod is reinstalled.
    private fun decodeKey(json: JsonElement, registries: HolderLookup.Provider): IStackKey<*>? =
        try {
            IStackKey.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), json).result().orElse(null)?.takeUnless { it.isEmpty }
        } catch (error: RuntimeException) {
            logger.warn("Cannot read a storage category resource", error)
            null
        }
}

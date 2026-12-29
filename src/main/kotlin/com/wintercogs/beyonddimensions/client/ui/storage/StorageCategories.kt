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
data class StorageCategory(
    val name: String,
    val icon: IStackKey<*>? = null,
    val search: String = "",
    val keys: List<IStackKey<*>> = emptyList(),
)

/**
 * Category tabs are saved on the client, one set per player, and are available when opening storage on any network.
 * The file is config/beyonddimensions/storage_categories.json; read and write it on the game thread.
 */
object StorageCategories {
    private const val FORMAT = 1
    private val logger = LogUtils.getLogger()
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    private val file
        get() = FabricLoader.getInstance().configDir.resolve("beyonddimensions/storage_categories.json")

    private val loaded = HashMap<UUID, List<StorageCategory>>()

    /** Last category tab opened by each player in this game session */
    val selected = HashMap<UUID, Int>()

    /** Player category tabs; only one "All" tab if none exist yet */
    fun load(player: UUID, registries: HolderLookup.Provider): List<StorageCategory> =
        loaded.getOrPut(player) {
            val saved = read()?.getAsJsonObject("players")?.get(player.toString())
            if (saved is JsonArray) saved.mapNotNull { decode(it, registries) }
            else listOf(StorageCategory(I18n.get("ui.beyonddimensions.storage.all")))
        }

    /** Change a player's categories; call [save] separately to write them to the file. */
    fun update(player: UUID, categories: List<StorageCategory>) {
        loaded[player] = categories
    }

    /** Write the player's current categories to the file, leaving other players' sections unchanged. */
    fun save(player: UUID, registries: HolderLookup.Provider) {
        val categories = loaded[player] ?: return
        val document = read() ?: JsonObject().apply { addProperty("format", FORMAT) }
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

    private fun read(): JsonObject? {
        val path = file
        if (!Files.exists(path)) return null
        return try {
            val root = Files.newBufferedReader(path).use(JsonParser::parseReader)
            root.asJsonObject.takeIf { it.get("format")?.asInt == FORMAT }
        } catch (error: Exception) {
            logger.warn("Cannot read storage categories", error)
            null
        }
    }

    private fun encode(category: StorageCategory, registries: HolderLookup.Provider) =
        JsonObject().apply {
            addProperty("name", category.name)
            category.icon?.let { icon -> encodeKey(icon, registries)?.let { add("icon", it) } }
            addProperty("search", category.search)
            add("keys", JsonArray().apply { category.keys.forEach { key -> encodeKey(key, registries)?.let(::add) } })
        }

    private fun decode(element: JsonElement, registries: HolderLookup.Provider): StorageCategory? {
        val json = element as? JsonObject ?: return null
        return StorageCategory(
            name = json.get("name")?.asString ?: return null,
            icon = json.get("icon")?.let { decodeKey(it, registries) },
            search = json.get("search")?.asString.orEmpty(),
            keys = (json.get("keys") as? JsonArray)?.mapNotNull { decodeKey(it, registries) }.orEmpty(),
        )
    }

    private fun encodeKey(key: IStackKey<*>, registries: HolderLookup.Provider): JsonElement? =
        IStackKey.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), key).result().orElse(null)

    // Wrap unreadable resources (such as those from a removed mod) as error data and restore them when the mod is reinstalled.
    private fun decodeKey(json: JsonElement, registries: HolderLookup.Provider): IStackKey<*>? =
        IStackKey.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), json).result().orElse(null)
            ?.takeUnless { it.isEmpty }
}

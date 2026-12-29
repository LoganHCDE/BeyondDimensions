package dev.compixel.forge.resources

import net.fabricmc.loader.api.FabricLoader
import net.minecraft.server.packs.repository.RepositorySource
import dev.compixel.ui.ore.internal.CompixelFont
import dev.compixel.ui.ore.internal.CompixelIcons
import java.nio.file.Files
import java.util.Optional
import java.util.stream.Stream
import net.minecraft.SharedConstants
import net.minecraft.network.chat.Component
import net.minecraft.server.packs.PackLocationInfo
import net.minecraft.server.packs.PackMetadataResources
import net.minecraft.server.packs.PackResources
import net.minecraft.server.packs.PackSelectionConfig
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.PathPackResources
import net.minecraft.server.packs.repository.Pack
import net.minecraft.server.packs.repository.PackSource

/** Supplies the unpacked pixel font and SVG icons through Minecraft's ordinary resource-pack stack. */
internal object BuiltinResources {
    fun source(): RepositorySource {
        val directory = FabricLoader.getInstance().gameDir.resolve(".cache/compixel/resources")
        CompixelFont.unpackTo(directory)
        CompixelIcons.unpackTo(directory)
        val format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES)
        Files.writeString(
            directory.resolve("pack.mcmeta"),
            """{"pack":{"description":"CompixelUI default resources","min_format":[${format.major()},${format.minor()}],"max_format":[${format.major()},${format.minor()}]}}""",
        )
        fun open(location: PackLocationInfo) = PathPackResources(location, directory)
        val supplier =
            object : Pack.ResourcesSupplier {
                override fun openMetadata(location: PackLocationInfo): PackMetadataResources = open(location)

                override fun openResources(location: PackLocationInfo, metadata: Pack.Metadata): Stream<PackResources> =
                    Stream.of<PackResources>(open(location))
            }
        val location =
            PackLocationInfo(
                "compixel:defaults",
                Component.literal("CompixelUI defaults"),
                PackSource.BUILT_IN,
                Optional.empty(),
            )
        val pack =
            checkNotNull(
                Pack.readMetaAndCreate(
                    location,
                    supplier,
                    PackType.CLIENT_RESOURCES,
                    PackSelectionConfig(true, Pack.Position.BOTTOM, true),
                )
            )
        return RepositorySource { output -> output.accept(pack) }
    }
}

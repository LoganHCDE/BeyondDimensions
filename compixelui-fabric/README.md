# CompixelUI for Fabric 26.4 (unofficial)

An unofficial Fabric 26.4.1 port of [CompixelUI](https://github.com/Frostbite-time/CompixelUI) 0.3.4 by Frostbite-time, the
library Beyond Dimensions' screens are built with. The official version supports NeoForge on Minecraft 26.4, but not Fabric.

- `src` has the loader-specific part, adapted from CompixelUI's NeoForge 26.4 source. The package is still called
  `dev.compixel.forge`, so that mods written for the other loaders compile against it.
- The build takes everything else unchanged from the official NeoForge jar on the wintercogs Maven repository, and embeds
  the Compose runtime. Kotlin comes from Fabric Language Kotlin.

`./gradlew build` in the repository's root builds this too; the jar is in `build/libs`. Players put it in the `mods` folder.
Please don't report problems with it to CompixelUI.

CompixelUI is released under the [MIT License](LICENSE). The notices of the third-party software in the jar are in its
`META-INF/compixel-third-party` folder.

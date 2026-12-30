<div align="center">

<img src="docs/images/blocks.png" alt="Beyond Dimensions machines under cherry trees" width="100%">

# Beyond Dimensions

A storage mod for Minecraft. Store everything and access it from anywhere.

[![CurseForge downloads](https://img.shields.io/curseforge/dt/1222890?logo=curseforge&label=CurseForge&color=F16436)](https://www.curseforge.com/projects/1222890)
[![Discord](https://img.shields.io/badge/Discord-join-5865F2?logo=discord&logoColor=white)](https://discord.gg/AgnbJXeEXK)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

</div>

> [!IMPORTANT]
> This is an **unofficial Minecraft 26.4 port** by [LoganHCDE](https://github.com/LoganHCDE), made with the help of AI. It is
> a beta and is not affiliated with the original author. The mod is made by [Frostbite-time](https://github.com/Frostbite-time/BeyondDimensions);
> get the official versions from that repository and from [CurseForge](https://www.curseforge.com/projects/1222890).
> Please don't report problems with this port to the original author. Back up your worlds before using it.

## About

Beyond Dimensions adds the **Dimensional Network**: a storage system you can open anywhere with a hotkey, without keeping
any chunks loaded. Share it with friends and connect it to pipes, machines and other logistics mods.

## Features

<img src="docs/images/en/terminal.png" align="right" width="320" alt="The crafting terminal holding energy, fluids, chemicals, mana, source and items">

<sub>The pictures were taken on Minecraft 1.21.1. Chemicals, mana and source are not available on Fabric.</sub>

### One network for everything

- Items, fluids and energy. The energy is the Team Reborn Energy that Fabric tech mods use, and 1 E counts as 1 FE.
  Chemicals, mana, source and warden souls need Mekanism, Botania, Ars Nouveau or Industrial Foregoing Souls, which have no
  Fabric version for Minecraft 26.4.
- Room for more than two billion kinds of resources and up to 2⁶³−1 of each.
- Left-click a stored fluid with a bucket, tank or other container to fill it. Right-click a storage slot to empty it.

### A terminal for large collections

- Press <kbd>Y</kbd> anywhere to open your network.
- Search by name or pinyin, or by mod `@`, tag `#`, tooltip `$` excluding the stored amount, resource ID `*`, resource type `~`, durability `%<50`
  and extra data `&`. Leave things out with `-` and allow alternatives with `|`.
- Make your own category tabs with icons, search rules and hand-picked resources.
- Sort by name, amount, mod, creative tab, stack size, first stored or last changed.
- Craft in the built-in grid, with recipe transfer from JEI.
- In survival, middle-click a block with an empty hand to take a stack of it from the network; sneak and middle-click
  to put the stack in your hand into the network.

<br clear="right">

### Machines

<p align="center">
  <img src="docs/images/en/machines.png" alt="A Network Furnace mid-smelt and the Energy Network screen" width="100%">
</p>

| Block | What it does |
| --- | --- |
| Dimensional Network Pathway | Opens the whole network to pipes, hoppers and other mods' storage |
| Dimensional Network Energy Pathway | Does the same for energy, with a live flow graph, and can push energy out |
| Network Interface | Pulls resources out of the network, or takes them in from outside |
| Network Pump | Pulls resources from neighboring containers into the network |
| Network Hopper | Collects dropped items, XP orbs and fluids |
| Network Furnace, Blast Furnace and Smoker | Mark inputs on the left and fuel on the right. The furnace takes both from the network. |
| Stock Emitter | Emits a redstone signal while a resource in the network is above or below a threshold |
| Network Terminal | Opens the network with a crafting grid |
| Network Controller | Manages a network's members and permissions |

Machines have filters, per-side input and output settings and redstone control. The **Machine Configuration Talisman**
copies and pastes their settings in a few clicks.

### Tools

The portable terminal shortcut starts unbound on new installations. Minecraft saves default keys too, so an upgrade
from 0.9.1.2 may keep P, which also opens Social Interactions. You can change the shortcut in Controls.

Xaero's maps also use Y, U and `]` by default. These keys open your network, open the primary network switcher and
cycle networks. JourneyMap also uses `[` for the minimap, which conflicts with the magnet toggle. Reassign either
mod's shortcuts in Controls to avoid conflicts.

| Item | What it does |
| --- | --- |
| Portable Network Terminal | Your terminal, in the inventory or a Trinkets slot |
| Network Magnet | Collects dropped items, XP orbs and fluids |
| Network Feeder | Mark food to eat from the network. An empty filter allows no food. |
| Network Restocker | Restocks your inventory automatically |
| XP Rod | Stores and returns experience, or keeps you at a set level |
| Network Gifter | The receiving owner right-clicks to merge the bound network into their primary network. The original network disappears and its machines lose their binding. |
| Network Destructor Charm | The owner holds right-click for five seconds to delete the bound network and everything in it. It must be their primary network. |

### Shared networks

Select your primary network with U. Owners and managers can bind machines by placing them. Sneak and right-click a
placed machine with an empty hand or use the same gesture while holding a network tool to bind it. On a bound block
or tool this removes the binding instead. Check the tooltip first, since crafting can bind a tool automatically.
Only the owner can bind a Manager Connector, Network Gifter or Network Destructor Charm.

Each network has an owner, managers and members. Bind a **Member Connector** or **Manager Connector** to your network
and give it to another player. They can join without changing their primary network. Use the network switcher to
choose a different primary network.

### Color schemes

<p align="center">
  <img src="docs/images/en/schemes.png" alt="The terminal in Beyond Dimensions Casing, Dark and Light" width="100%">
</p>

The default scheme is Beyond Dimensions Casing. Use the palette button in the top right of the window to switch
to Dark or Light, or to adjust individual colors. Resource packs can add more schemes.

## Getting started

1. Craft an **Unstable Space-Time Fragment** from a Nether Star, four Diamonds and four TNT.
2. Keep it in your inventory. After about an hour it becomes a **Stable Space-Time Fragment**.
3. Craft a **Dimensional Network Generator** and use it to create your network.
4. Press <kbd>Y</kbd> to open the network.
5. Every ten minutes the network produces a **Shattered Space-Time Crystal**. Smelt crystals into **Space-Time Ingots**
   and craft them into **Stable Space-Time Frames**, which the mod's blocks and tools are made from.

## Compatibility

On Fabric 26.4 the mod works with [Trinkets Updated](https://modrinth.com/mod/trinkets-updated), JEI, Jade and Mod Menu.
None of the mods in this table has a Fabric version for Minecraft 26.4; they work on the versions and loaders they support.

Update Beyond Dimensions on both the client and server to 0.9.1.4. The held-item shortcut uses a new message format since 0.9.1.3.
Fabric rejects connections between Beyond Dimensions 0.9.1.3 or newer and older versions.

Back up your world first. For Minecraft 1.21.1 with Beyond Dimensions 0.9, open a copy of that backup directly on 26.4.
Worlds saved before Beyond Dimensions 0.7.9 have neither network index. The importer warns and uses the highest
network file number to choose the next one. If a newer world gives that warning, stop and restore a complete backup
before playing. Missing network numbers could be reused.
Saving a 1.21.1 world with the original mod on 26.1 through 26.3 can erase machines and their contents in loaded chunks.
If the world already has 26.x networks, the old networks stay separate. Rebind surviving machines and items with
Shift + right-click. Rebinding cannot recover deleted contents.

If the network registry `data/beyonddimensions/bd_net_registry_index.dat` is lost, the player list
`bd_player_net_index.dat` beside it tells the mod where the networks came from and which numbers are taken. This version
writes both when the world first starts. If both are lost, the mod compares the networks with the old files. It unbinds items
and machines from 1.21.1 if a file is missing or a network has a new owner. The number of a lost network can then go to
a new one, and machines already saved on 26.4 would open that one. Restore one of the two files from a backup if you can.

Keep the complete backup, including the network registry. Large imports can take several minutes, even while
singleplayer shows only "Loading terrain...". Check the log
for progress and for any skipped networks. Repair a fresh copy of the original backup to retry.

If Minecraft reports `FailedCleanupFileFixException` on Windows, stop the server and keep both the original folder
and the folder ending in ` upgraded`. Starting again with the same world name can create an empty world.
Check both folders for `level.dat`, player saves and region files. Close the program that locked the file,
then upgrade a fresh copy of the complete backup.

Worlds saved on NeoForge or Forge can be opened on Fabric too;
chemicals in them are kept as Error Data items. The [changelog](docs/CHANGELOG.md) has the details.

All four work areas keep their items and settings when you switch loaders. Before leaving NeoForge, put any
Dimensional ME Storage Cells in network storage. Fabric and Forge keep them there as Error Data, but Minecraft
can discard them in inventories, chests and item frames.

| Mod | What Beyond Dimensions adds |
| --- | --- |
| Applied Energistics 2 | The Dimensional ME Storage Cell puts a network into an ME system, with far better performance than a storage bus |
| Refined Storage | The RS Dimensional Pathway connects a network to an RS system |
| Mekanism | Chemical storage |
| Create | The Schematic Interface supplies Schematicannons from the network |
| Botania | Mana storage |
| Ars Nouveau | Source storage |
| Industrial Foregoing Souls | Warden soul storage |
| Just Enough Characters | Search uses its pinyin matching when it is installed |

## Installation

This port is not on CurseForge. Download `beyonddimensions-26.4.1-fabric-0.9.1.4.jar` from the [releases page](https://github.com/LoganHCDE/BeyondDimensions/releases), put it in the `mods` folder, and also install:

- [Fabric API](https://modrinth.com/mod/fabric-api) 0.170.1 and
  [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) 1.14.4, or newer versions for 26.4;
- CompixelUI, the library its screens are built with. It has no official Fabric version, so this branch contains a port in
  [`compixelui-fabric`](compixelui-fabric), and the releases page has it as
  `compixel-fabric-26.4-0.3.4.jar`.

This is a native Fabric version. It doesn't need Kilt.

To build it yourself, install Java 25 and run `./gradlew build`. The jar is in `build/libs`, and the CompixelUI one
in `compixelui-fabric/build/libs`.

### Supported versions

| Minecraft | Loader | Branch | Status |
| --- | --- | --- | --- |
| 26.4 | NeoForge | [`26.4-neoforge`](https://github.com/LoganHCDE/BeyondDimensions/tree/26.4-neoforge) | Beta (unofficial) |
| 26.4 | Forge | [`26.4-forge`](https://github.com/LoganHCDE/BeyondDimensions/tree/26.4-forge) | Beta (unofficial) |
| 26.4 | Fabric | this branch | Beta (unofficial) |
| 26.3 | NeoForge | [`26.3`](https://github.com/Frostbite-time/BeyondDimensions/tree/26.3) | Active |
| 26.2 | NeoForge | [`26.2`](https://github.com/Frostbite-time/BeyondDimensions/tree/26.2) | Active |
| 26.1 | NeoForge | [`26.1`](https://github.com/Frostbite-time/BeyondDimensions/tree/26.1) | Active |
| 1.21.11 | NeoForge | [`1.21.11`](https://github.com/Frostbite-time/BeyondDimensions/tree/1.21.11) | No longer updated |
| 1.21.1 | NeoForge | [`1.21.1`](https://github.com/Frostbite-time/BeyondDimensions/tree/1.21.1) | Active |
| 1.20.1 | Forge | [`1.20.1`](https://github.com/Frostbite-time/BeyondDimensions/tree/1.20.1) | Fix backports only |
| 1.12.2 | Forge | [`1.12.2`](https://github.com/Frostbite-time/BeyondDimensions/tree/1.12.2) | No longer updated |

## Guides

For modpacks and servers:

- [KubeJS](docs/en/kubejs.md): limit networks, add starting contents and build upgrade progressions with scripts
  (KubeJS has no 26.4 version yet)
- [Storage rules](docs/en/storage-rules.md): refuse, convert and otherwise handle resources as they enter or leave a
  network
- [Color schemes](docs/en/color-schemes.md): customize the screens' colors and export them as a resource pack
- [Commands and configuration](docs/en/commands.md)

For add-on developers:

- [Networks and storage](docs/en/networks.md): find networks, store and take resources, listen to events and keep
  custom data on a network
- [Resource types](docs/en/resource-types.md): store a new kind of resource
- [Machine settings](docs/en/machines.md): settings that save, sync and work with the Machine Configuration Talisman
- [Screens](docs/en/screens.md): pages and storage side panels on Beyond Dimensions' screens, server actions and slot clicks

## For developers

This port is not published to a Maven repository. Run `./gradlew publishToMavenLocal` to install it locally as
`com.wintercogs.beyonddimensions:beyonddimensions-26.4.1-fabric:0.9.1.4`. The [original repository](https://github.com/Frostbite-time/BeyondDimensions) explains how
to depend on the official versions.

The files in `src/generated/resources` come from the data generators on the [`26.4-neoforge`](https://github.com/LoganHCDE/BeyondDimensions/tree/26.4-neoforge) branch. Change
them there and copy them over.

## Contributing

Report bugs of the mod itself in the [original issue tracker](https://github.com/Frostbite-time/BeyondDimensions/issues), after checking that they
also happen in an official version. Please read [CONTRIBUTING.md](docs/CONTRIBUTING.md) before contributing.

## License

Beyond Dimensions is released under the [MIT License](LICENSE). Third-party notices are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

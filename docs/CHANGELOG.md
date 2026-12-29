# Changelog

## 0.9.1.1 for Minecraft 26.4

- Glass bottles can be filled from a network and water bottles emptied into it. A bottle is a third of a bucket, which is not a whole number of millibuckets, so the network keeps the rest and three bottles make exactly one bucket.
- The options on the settings screen in Mod Menu have names in every language. They showed their raw config keys before.
- The comments in the config files are in English, and so are the source code comments and all documentation. The game itself keeps its ten languages.

## 0.9.1 for Minecraft 26.4

0.9.1 for Minecraft 26.4 is the first Fabric version. It has every feature of 0.8 and 0.9, except integrations with mods that have no Fabric version for 26.4. It needs CompixelUI, Fabric API and Fabric Language Kotlin; read "Upgrading" at the end before updating.

### Interface

- Every screen is rebuilt on [CompixelUI](https://www.curseforge.com/projects/1715758): a window with a tab rail on the left and main and settings pages.
- Color schemes, with an editor for every color behind the palette button. Resource packs can add schemes.
- The Energy Network screen shows the average flow and bar charts of the stored energy and of input and output.

### Storage

- Create your own category tabs with an icon, a name, a search rule and hand-picked resources.
- New search syntax: `~` matches resource types, `%` matches durability and `&` matches extra components.
- The work area below the grid shows one workbench at a time: Crafting Table, Anvil, Smithing Table or Stonecutter. Each player has their own, and JEI fills recipes into the matching one.
- Space + left-click moves everything at once, and a held container is filled with left-click and emptied with right-click.
- The grid can be wider than nine columns.

### Machines

- New **Machine Configuration Talisman**: copies a machine's settings and pastes them to other machines.
- New block: **Stock Emitter**. It emits a redstone signal while the network holds at least, or less than, a set amount of a resource.
- Side configuration for the Network Interface, Network Furnace, Blast Furnace and Smoker, Dimensional Network Energy Pathway and Network Pump.
- Fuzzy matching for filters, item destinations for the Network Magnet and a "No waste" mode for the Network Feeder.

### Fixes

- Resources that can't be read for now are kept as Error Data items and restored once their mod is back. Stored resources are saved one by one, so when one cannot be saved, the rest still save.
- A transfer that another mod cancels now restores the contents of networks and machines exactly.
- The Portable Network Terminal and the Network Magnet can be worn in the belt and necklace slots of Trinkets.
- Deleted networks no longer accept resources.
- The Energy Network screen no longer cuts off its tab labels and an unlimited capacity in most languages.
- Network furnaces finish an item on the tick its progress completes, like a vanilla furnace, instead of one tick later. They no longer burn fuel while the output is full, and swapping the input starts the new item from zero, even while the furnace is out of fuel. Breaking one drops the experience it still holds.
- The Network Feeder checks for food twice a second instead of every tick.
- A damaged owner or player entry in the save no longer hides a whole network, and unreadable items left in a workbench are kept as Error Data items.
- Fixed duplicating items by filling or emptying containers on machine slots, and an exploit that took items out of virtual slots through vanilla click packets.
- Fixed duplicated items when a block takes items from a Network Interface at the moment the interface pushes items into it.
- The Network Hopper and Network Magnet collect the full value of merged experience orbs. Before, they took one orb's worth and deleted the rest.
- Network furnaces keep items whose recipe no longer exists. Before, sorting or swapping them deleted items.

### Compatibility

- Works with Trinkets Updated, JEI, Jade and Mod Menu, and with storage, fluid and energy mods that use the Fabric Transfer API or Team Reborn Energy.
- Fabric counts fluids in droplets, 81 to a millibucket. Networks store whole millibuckets, so an amount smaller than that stays in the other tank.
- Applied Energistics 2, Mekanism, Curios, Refined Storage, Create, Botania, Ars Nouveau, Industrial Foregoing Souls, Just Enough Characters, Polymorph, EMI and KubeJS have no Fabric version for 26.4 that this port supports, so their integrations are left out.

### Upgrading

- Requires **CompixelUI 0.3.4 or newer** (`>=0.3.4 <0.4`), Fabric API and Fabric Language Kotlin.
- Back up your world first, because it can't go back to an older version afterwards. Networks from the 26.x versions are converted when they load.
- Worlds from Minecraft 1.21.1 last saved with 0.9 can be opened too: networks, members, primary networks, machines and bound items keep their contents and settings, and the items in them are converted to the 26.4 format. Resources from mods that are missing, such as Mekanism's chemicals, become Error Data items.
- Worlds saved on NeoForge 26.4 or Forge 26.4 can be opened on Fabric too, including the items left in a player's workbench.
- The import runs when such a world first starts on 26.4. The world doesn't start if a file can't be accessed, the networks can't be written to disk, the old list of network numbers is damaged or incomplete, or another file has the name of an imported network. The error says what to do, and the next start tries again.
- Nothing is imported if the world was opened on another 26.x version before, and the log says so. In such a world the same number can stand for an old and a new network, so machines from 1.21.1 and all items bound before 26.4 are unbound. They keep their contents and settings; bind them again with Shift + right-click, machines with an empty hand. To keep the old networks, use a backup made on 1.21.1 instead.
- The default key to open the network is <kbd>Y</kbd> on 26.2 and later, because Minecraft uses <kbd>O</kbd>, the key on 1.21.1, for its friends list.
- The old network files are only read, never changed. A damaged network is skipped and named in the log, and no new network gets its number. To try again, repair the file on a backup made on 1.21.1 and start that backup on 26.4.
- The configuration was reorganized, and moved or renamed options return to their defaults. The storage screen settings are now in `beyonddimensions-client.toml`, and the Network Interface options are in the server config.
- Network Interfaces, Dimensional Network Energy Pathways and Network Pumps placed on 26.3 or older 26.x versions had no direction, so they now face north. All their sides stay open for input and output, as before.
- Resource packs: full blocks now use one texture per face (`textures/block/<block>/<face>.png`), and the old screen textures are gone.
- Add-ons: each event has its own `EVENT`, capabilities are Fabric API lookups, and integration modules are listed under `custom` in `fabric.mod.json`.

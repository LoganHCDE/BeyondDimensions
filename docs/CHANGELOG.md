# Changelog

## 0.9.1.4 for Minecraft 26.4

- If your primary network merges into another network you already belong to, the merged network becomes your primary one instead of an unrelated one.
- The Network Hopper and Network Magnet no longer lose a fluid or experience they just took if an add-on's storage rule changes its answer at that moment.
- Auto balance now also works in a Network Furnace, Smoker or Blast Furnace without a network.
- The right-click menu in the storage screen no longer offers the untouched All tab. Choosing it hid everything except that one item.
- The right-click menu in the storage screen stays on its item when the window changes size.
- If you cleared your primary network, messages now ask you to choose one and name the key instead of telling you to join a network.
- The Network Gifter tells players without a network to create or join one first.
- The Network Magnet now reaches as far up as down from the block at your feet. On a full block it used to reach one block lower, so it no longer drains that lowest layer.
- If an add-on ends your access to a network while you fill or clear the work area, your items come back to you instead of going into that network.
- A Network Terminal block whose network is gone now speaks of the block instead of an item.
- If the mod has to rebuild its network list while the file of a network is damaged, that network stays in the list. Its members get it back once you restore the file.
- The number of a network whose file is missing no longer goes to a new network if a player still has it as their primary network, and the log names the missing network.
- If a network cannot be loaded, players use another of their networks for the time being and return to their chosen one once you restore the file. A cleared primary network stays cleared.
- Network Interfaces no longer put water with extra data, such as a custom name, into cauldrons, and glass bottles no longer take it. Both kept only the plain water.
- If the network list of a world from Minecraft 1.21.1 gets lost, the mod now checks where the saved networks came from. If it can tell that they were imported, your machines, terminals and other bound items stay connected. If it cannot, it unbinds the old ones, so none of them opens the network of another player. In a world that never ran this version, that also happens if a network got a new owner after the upgrade.
- Shift-clicking an item out of storage, the crafting grid, a stonecutter or a machine now fills your matching stacks before it uses an empty slot.
- A hopper minecart with no empty slot no longer slows the game down below a Network Pathway of a large network.
- Experience from a Network Furnace, Blast Furnace or Smoker now repairs your items with Mending first, like experience orbs do.
- If an add-on ends your access to a network while you craft, crafting takes nothing more from that network. The items you crafted and leftovers such as empty buckets come to you instead of going into it.
- Items left in the crafting grid of an old Network Terminal are no longer doubled if an add-on opens or breaks the terminal while they return. Spectators no longer empty the grid of an old portable terminal.
- Flowing water or lava that an older version kept in a network turns into normal water or lava instead of Error Data.
- Quick clicks on "+", "-", switches and mode buttons of machines and the XP Rod all count on a slow connection.
- If the network list and all network files of such a world are lost, the mod no longer imports the old networks a second time. That brought back resources players had already taken out.
- Holding Space while crafting no longer puts more items into an inventory slot than its own limit allows. Such slots come from other mods.
- Fire, lava, lightning, explosions and cacti no longer destroy a Compressed Matter Orb lying on the ground.
- When a machine breaks, an item that already has 16 orbs, shulker boxes, bundles or other containers inside each other drops as itself. It no longer goes into one more orb.
- An item with extremely many orbs and containers inside each other no longer makes a whole network, chunk or player file unreadable.
- The command `/bdtools network deleteNet` can now take a network that cannot be loaded off the list. Its file stays as it is.
- After a server crash, a network is no longer up to five minutes behind the chests and players around it, which lost or duplicated items. What you moved in the last ten seconds or so can still be lost or doubled. With very large networks or many active players, it can be longer. This also covers items that you move through a chest or another block connected to the network by a hopper. Items that you throw, put into a minecart or move in a terminal of another mod can still differ from your inventory for longer, because Minecraft saves players and entities less often than chests.
- A crash right after two networks were merged no longer deletes the contents of the merged network. After such a crash, start the world with this version first: version 0.9.1.3 can show the contents in both networks.
- After a crash, the number of a new network no longer goes to someone else, whose storage your terminals would then open.
- The mod now keeps the next free network number in two files. If the network list is lost, the number of a network that is gone no longer goes to a new one.

## 0.9.1.3 for Minecraft 26.4

### Upgrading worlds

- Networks with missing storage, stack lists or amounts, including energy amounts in old saves, stay untouched.
- The log names missing networks and explains how to recover them from your backup.
- Worlds saved before Beyond Dimensions 0.7.9 can start without either network index, with a warning in the log.
- A damaged old network registry or a missing registry beside an existing player index stops the import with repair instructions.
- The log warns when a missing or damaged player list changes how the game picks primary networks.
- A network file with the wrong number can no longer send your deposits to another network.
- If the list of active networks is missing or malformed, the game rebuilds it from the network files.
- A damaged 26.x network registry no longer gets replaced with a new one.
- Update Beyond Dimensions on both the client and server to 0.9.1.3 or the game will refuse the connection.
- On Windows, keep both world folders if Minecraft reports `FailedCleanupFileFixException`. Restarting with the same world name can create an empty world. See the recovery steps in the README.
- Large imports now run before the server starts timing ticks and report their progress in the log.
- If two stored variants become identical, any excess stays in Error Data until you make room and reload.
- Named fluids keep their names and match exact requests after an upgrade.
- Exact requests now find devices that lost their old network binding during an upgrade.
- Stored maps and item sounds now upgrade the same way as items in chests.
- Machine Configuration Talismans from 1.21.1 now paste named filters without adding quotation marks.
- Named items in old work areas and machine filters also keep their names if you skipped loading them on 26.1 through 26.3.
- New talismans copied from handheld machines record their data version, so older copies with the same settings can appear separately and miss exact matches.

### Machines and items

- Shift-click works again in the Energy Pathway and XP Rod screens.
- The Stock Emitter shows its signal status in full in German.
- The Network Feeder and network furnaces explain which items to mark before they can run.
- Placing a machine tells you why it could not bind to your network.
- Network tools show their binding, and the Gifter and Destructor Charm explain what using them will do.
- The Gifter and Destructor Charm tell owners when they need to select another primary network.
- The Network Feeder skips food that is still on cooldown.
- Other mods can read the Dimensional Network Generator tooltip on a dedicated server.
- Breaking a Network Interface, a network furnace or an older Network Terminal drops its contents even when block drops are off.
- Shift-clicking a crafted network item in another mod's standard crafting menu now binds it once and keeps any existing binding.
- Large stacks of Unstable Space-Time Fragments split into normal stacks when they stabilize.
- The Network Magnet leaves drops reserved for other players alone.
- Mobs and armor stands can no longer use a Network Restocker or Network Magnet.
- A comparator now detects even one occupied slot in a Network Interface.
- You can collect furnace output while holding more of the same item on the cursor.
- Network Furnaces, Blast Furnaces and Smokers give stored XP to the player who takes the result.
- Taking a furnace result unlocks recipes and counts toward crafting statistics.
- Furnace output slots no longer accept items you put there yourself.
- Network Blast Furnaces and Smokers burn each item fuel for the same time as their vanilla counterparts.
- Network blocks now show up on maps.
- The Network Terminal block now looks the right size in your hand and on the ground.
- A Network Pathway reuses its list of resources when a hopper checks it again and the list has not changed.
- The Network Restocker now shows templates in the same order as the slots they fill.
- A Stock Emitter in fuzzy mode stops counting as soon as it reaches the threshold.
- The Stock Emitter shows the full threshold and stored amount even for very large numbers.
- You keep your bucket or tank if another mod fails while filling or emptying it, even if that mod targets a different version.
- Drying a wet sponge in a Network Furnace fills the empty bucket if it is still alone in the fuel return slot.
- Binding or unbinding an item no longer uses the item in your other hand.
- Holding Shift and right-click now changes the binding only once per press, even with Use Item set to Toggle or bound to a keyboard key.

### Storage transfers

- If another mod blocks a drop from storage, only the items it did not take go back into the network.
- A drop request that arrives after you disconnect leaves your items in storage.
- Separate deposits now respect the limit on resource types even if another transfer rolls back.
- A failed bottle fill no longer charges energy or reports a successful transfer.
- A vanilla hopper with every slot occupied can skip items that would never fit when pulling from a Network Pathway.
- Saving a large network takes less server time.
- Dropping items or loading a creative hotbar after closing a long-open chest now shows the correct counts.
- Mouse Tweaks wheel transfers are disabled in terminals because they could move the wrong stack.
- The server confirms how many items remain after you close a terminal and drop items.
- Opening the creative inventory right after closing a terminal no longer loses or duplicates a stack.
- When the two shortcuts share a key, sneaking stores the stack you hold before Pick Block can switch slots.
- Picking a potted flower with an empty hand now takes the flower from storage.
- Storing the held stack no longer duplicates it or deletes another item when an add-on switches hotbar slots.
- Picking a block from storage keeps any item an add-on puts in your hand during the transfer.
- Filling a bucket on the cursor no longer strips extra data from a fluid.
- Reloading data packs removes disabled recipes from open work areas and keeps the selected stonecutting recipe if it still exists.
- Deleting a network no longer lets add-ons collect its contents twice.
- Refused transfers now respect both the amount per resource and the number of kinds the network can hold.
- You cannot delete a network while a transfer is in progress.
- Canceling an add-on transfer no longer loses a separate deposit or lets you take items that never arrived.
- Merging networks during a transfer can no longer copy items that an add-on only offered.
- Closing a terminal right after moving items now shows the correct inventory counts.
- The terminal accepts a short burst of clicks after a lag spike.
- If you lose access to a network, the work area returns your items to you or drops them at your feet.
- Clicks and recipe transfers can still identify a resource that just ran out.
- Storage rules only charge for the amount the destination actually accepts.
- The network saves changes and updates open terminals even if the destination throws an error.

### Access

- Spectators can inspect network blocks they have permission to open without moving items.
- Opening a terminal as a spectator no longer shows a rejected action in chat.
- Spectators can no longer rename networks.
- When you lose your last network, you get your saved work area items back right away or the next time you log in.
- Connectors tell you when you join a network or become a manager.
- The delete-by-player command now tells you when a player has no primary network.
- Command blocks and `execute store success` now recognize failed `/bdtools` commands.
- The configuration guide now points to `config/beyonddimensions-synced.toml`.
- Member and Manager Connectors let you join another network without changing your primary one.
- An item with thousands of nested bundles in a filter slot is refused and can no longer stop the server.
- The controller, generator, connectors and terminals now explain when a network is missing, gone or already set.
- A placed Network Terminal tells you if its network was deleted.
- Binding without a network now tells you to create or join one first.
- The Network Controller clears the selection when a member disappears, so clicking Remove twice cannot make you leave.
- The controller closes when you move out of reach or the block disappears.
- Offline members with no cached name show the last eight digits of their UUID, with the full UUID on hover.

### Interface

- Open machine and network screens now update their labels and item names when you reload language files.
- The Energy Pathway updates its peak reading when you change languages, even if no energy is moving.
- The narrator reads focused machine settings, sides, tabs and storage controls.
- The narrator identifies the network search field and rename button, each setting choice and the plus and minus buttons.
- A focused switch announces its new state even if the server takes time to reply.
- Integration settings now warn when turning one off can hide content in existing worlds.
- The French integration settings now explain which mods they enable.
- Terminals keep their current order when only amounts change and the sort order stays the same.
- Tag searches and categories in an open terminal update when the server reloads tags.
- The terminal palette accepts six-digit colors as opaque.
- The Network Controller no longer cuts off the label for your own account in French.
- The narrator uses the same name for the Network Controller as the block.
- Configuration help now uses your language and fits above the Network Interface settings.
- The German feeder hint and the French, Japanese and Korean binding instructions now match the names used in the game.
- The network switcher centers the message for players without a network, even when it wraps.
- The network switcher tells new players to create or join a network.
- The screen guide now uses the current controls for pages and side panels.
- The storage guide now shows how to register rules without crashing at startup.
- The guide explains which mouse button fills a container and which one empties it.
- The README lists shortcut conflicts with Xaero's maps and JourneyMap.
- The Fabric installation guide now lists the right dependencies and compatible mods.
- The XP Rod window uses the shorter item name, and you can hover over a window title to read it in full.
- The primary network switcher gives the current network name its own line.
- Hover over a member in the Network Controller list or Manage panel to see their full name and UUID.
- Stored items keep their custom tooltip frames.
- The add-on guides now show where to register add-ons on Fabric.
- Placing a stack before the server answers a storage click no longer leaves a copy on the cursor.
- Hover over a suggested search term in the category editor to read the full tag.
- The default All tab follows language changes even after you save your own categories.
- The All tab keeps its name if you go back to 0.9.1.2 and save your tabs there.
- The German drop key hint now says Strg.
- Clicking Done without editing a network name no longer undoes another player's rename.
- The name editor closes if you lose permission to rename the network.
- Tab now moves keyboard focus and narration together to the terminal search box.
- The terminal no longer cuts an emoji in half at the JEI search limit.
- The storage scale menu makes room for the full name of each option.
- Machine settings use a dropdown when translated choices would be too wide for separate buttons.
- The Network Hopper and Magnet leave room for the check box beside each collection option.
- Two quick presses of Shift and Enter now move matching stacks together like a Shift-double-click.
- The Take menu closes if a different resource moves into its slot.
- Creative tab sorting works in survival before you open the creative inventory.
- Q and Ctrl+Q now use the keyboard selection when the mouse rests on another slot.
- The narrator reads stored energy, fluids and item counts above two billion.
- Hover over a Stock Emitter status or Network Controller action to read its full label.
- New installations leave the portable terminal shortcut unbound, but upgrades from 0.9.1.2 may keep P, the Social Interactions key.
- The terminal searches once when an input method enters several characters together.
- The network switcher keeps Clear and Open terminal visible even with a long list.
- Renaming a network no longer cuts an emoji in half at the 48-character limit.
- The Network Interface, Magnet and Restocker show the whole hotbar at 320 by 240.
- Filter tooltips no longer claim that a sample is in storage.
- JEI highlights furnace filters that match the dragged ingredient.
- The scale menu stops at the largest setting you can save.
- Shift double-click moves matching stacks together even when you hold an item on the cursor.
- The terminal resumes showing new resources when you release Shift in the color editor.
- A damaged categories file no longer disconnects you when you open storage.
- Long setting names now fit in Mod Menu.
- Tooltip searches ignore the stored amount instead of matching a count of one.
- Clicking a category suggestion adds an alternative to the whole rule, even with empty quotes or a stray vertical bar.
- Durability searches now work on tools with very high maximum durability.
- Long setting names wrap in the Network Hopper and Network Magnet.
- The category editor fits beside the storage grid in narrow windows.
- The hotbar stays visible with the work area open at 320 by 240.
- An open terminal refreshes its labels, clear buttons and search results when you reload resources or change language.

### Add-on compatibility

- The new `ItemStackHelper.getFuelBurnTime` overload accepts the corresponding vanilla block. The old overload still uses the machine block.
- Recompile Kotlin add-ons that use `StorageCategory.copy` or its default constructor arguments.
- `PutHandItemToNetPacket` now identifies the slot, item and pick target. Update callers that passed or read an `InteractionHand`.

## 0.9.1.2 for Minecraft 26.4

This version fixes bugs found in a test of all three loaders. Some of them already existed in earlier versions.

### Lost or duplicated resources

- A crash or power loss while the world is being saved no longer destroys a network. The mod now replaces its save files in one step, as NeoForge already does.
- A network that could not be saved, for example because the server may not write to the folder, is saved again at the next save.
- Storage rules and listeners of other mods can no longer duplicate or lose items by closing the screen or moving items while the crafting grid is cleared, the cursor stack is stored, a stack is taken or a bucket is emptied. A withdrawal of several resources is written in full before anyone is told about it.
- A failed bucket fill no longer costs energy, and an item drop that another mod cancels goes back into the network without a new deposit fee.
- The stack on the cursor drops when the player dies with a portable terminal or a device screen open. It was lost.
- Breaking a Network Interface or Network Furnace from a storage rule while it exchanges items or experience no longer loses or duplicates them.
- The Network Restocker no longer overwrites items that a storage rule puts into the slot it is filling, and it stores exactly what it takes out of a slot.
- A storage rule that charges a fee per item no longer takes the fee for items that did not reach their place in the inventory.
- Automatic refill of the crafting grid and the stonecutter pays for every ingredient, also when a storage rule closes the screen during the craft, and filling a recipe no longer overwrites items that a rule placed in the grid.
- A Compressed Matter Orb that is moved out of the hand while the network accepts its contents no longer keeps them.
- Buckets are not filled with fluids that have extra components, such as a custom name, because a bucket cannot hold them.
- Lowering the slot capacity of the Network Interface in the config no longer deletes the items in the removed slots. They drop when the block is broken and come back when the capacity is raised.
- A failed transfer no longer empties a network that holds close to the maximum amount.
- Merging two networks is refused when together they would hold more of a resource than one network can store. The excess used to be deleted. A listener can no longer take items from both networks during the merge or start a second one.
- Emptying a bottle while a rule closes the screen no longer loses the rest of the droplets.
- A deleted network refuses items even when a discard rule matches them.
- Crafting recipes that return several items keep all of them.
- Filling a recipe with a full inventory and a full network uses the ingredients already in the grid instead of dropping them.
- Error Data items stack to 99, so an unreadable stack keeps its whole count.
- The XP rod moves whole points and exact amounts. It lost part of a point when the network was almost full, and it created or destroyed points at very high levels.
- The XP rod no longer loses points when a storage rule limits the amount, and no longer stores them twice when a rule triggers the rod again.
- Network furnaces no longer create experience from recipes that give a fraction of a point.
- Ctrl + Q on a crafting or stonecutting result drops at most one stack instead of using up everything in the network.
- The Network Hopper and the Network Magnet drop kelp and seagrass when they take the water, leave blocks with built-in fluid alone, and no longer pick up the display item of `/give`.
- A magnet and a hopper can no longer collect the same dropped items twice, and items that a rule refuses at the last moment stay on the ground.

### Access

- A Network Gifter or connector stops working when the player who bound it loses the right to give it out. A former owner could take over a whole network with an old gifter. Items bound before this version keep working until they are bound again.
- Screens of blocks close when the player is too far away, like vanilla containers. The terminal screen also closes when the terminal is unbound, bound to another network, or no longer carried.
- Pasting settings with the Machine Configuration Talisman respects land claims.
- Spectators and dead players can no longer move items with the pick and store keys. The magnet ignores spectators and drains fluids only where its holder may build.
- A malformed screen action can no longer stop the server.
- Merging two networks keeps the primary network of members who had chosen another one.

### Machines and items

- The Network Hopper and the Network Magnet cover the same distance on every side, and the whole-chunk range covers the whole chunk.
- Filters of the hopper also apply to flowing fluid. The hopper removed flowing water that was on its denylist.
- The Network Interface, Network Pump and Network Furnace work with composters, cauldrons and other blocks without a block entity.
- The Network Interface no longer moves items in and out again when fuzzy matching is on.
- Network furnaces keep their progress when a pipe only tests whether an item would fit, also when the world is saved at that moment.
- An empty furnace still delivers experience that the network had no room for.
- Conversion rules that feed another rule accept every full unit.
- A chain of conversion rules with a storage limit stores everything that fits, and checking it no longer takes minutes for large amounts.
- The Network Hopper stops when it is broken or bound to another network while it collects. This stopped the server.
- Worn devices no longer work for a dead player. The Network Restocker filled the inventory of a player waiting to respawn, and those items were lost.
- Sides set to input or output stay on the correct side when a structure is placed mirrored.
- The virtual anvil no longer damages a real anvil at the place where the screen was opened.
- The Network Restocker puts one item in an armor slot, leaves armor with Curse of Binding on, and keeps topping up a stack that it chose by fuzzy matching.
- The Network Feeder feeds below half and below 10%, as its hints say, and tries the next food when a rule reserves the first one.
- The timer of an Unstable Space-Time Fragment starts when it is first carried and ends on time. Its tooltip counts the last, shorter cycle.
- A connector is not used up by someone who already belongs to the network. It makes the network their primary one again.
- Network furnaces show their fire when they receive just enough energy for each tick, and no longer flicker when they refuel.

### Interface

- Category tabs keep hand-picked items with enchantments after reconnecting, and a damaged category file is kept as `storage_categories.json.broken` instead of being overwritten.
- `/bdtools network` works in chat. The client command of the same name is now `/bdtoolsclient`.
- `/bdtools network removePlayer` and `removeManager` report an error when there is nothing to remove.
- Shift-crafting stops when the result changes, and Space-crafting continues while ingredients free inventory slots.
- Recipe viewers find a valid set of ingredients for recipes with different counts per slot.
- The maximum transfer of a recipe viewer finds the largest number of crafts that the ingredients allow.
- Double-click no longer collects items from a workbench that is not shown.
- Fluids can be dragged from JEI to filter slots. This used to clear the slot.
- The terminal key skips terminals without a network, the magnet keys find a magnet in the off hand, and both work for players without a network of their own.
- Right-clicking a filter with a container copies its first item, even when the first slot is empty.
- Search ignores a `|` with nothing beside it, the network switcher finds networks by the number it shows, renaming without a change keeps the name, and 999,999 is no longer shown as 1000K.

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
- The import runs when such a world first starts on 26.4. The world doesn't start if a file can't be accessed, the networks can't be written to disk, the old list of network numbers is damaged or incomplete, or another file has the name of an imported network. Follow the instructions for the mod's import error before restarting. If Minecraft failed to move the upgraded world, follow the recovery steps in the README first.
- Upgrade a copy of your 1.21.1 backup directly to 26.4. Saving with the original mod on 26.1 through 26.3 can erase machines and their contents in loaded chunks. Rebinding cannot recover them.
- If the world already has 26.x networks, the log explains why the old networks cannot be imported. Network numbers may have been reused. Bind surviving machines and items again with Shift + right-click, using an empty hand for machines.
- The default key to open the network is <kbd>Y</kbd> on 26.2 and later, because Minecraft uses <kbd>O</kbd>, the key on 1.21.1, for its friends list.
- The old network files are only read, never changed. A damaged network is skipped and named in the log, and no new network gets its number. To try again, repair the file on a backup made on 1.21.1 and start that backup on 26.4.
- The configuration was reorganized, and moved or renamed options return to their defaults. The storage screen settings are now in `beyonddimensions-client.toml`, and the Network Interface options are in the server config.
- Network Interfaces, Dimensional Network Energy Pathways and Network Pumps placed on 26.3 or older 26.x versions had no direction, so they now face north. All their sides stay open for input and output, as before.
- Resource packs: full blocks now use one texture per face (`textures/block/<block>/<face>.png`), and the old screen textures are gone.
- Add-ons: each event has its own `EVENT`, capabilities are Fabric API lookups, and integration modules are listed under `custom` in `fabric.mod.json`.

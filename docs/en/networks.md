# Networks and storage

[All guides](../../README.md#guides)

The API under `com.wintercogs.beyonddimensions.api` lets other mods reach networks, store and take resources, follow
network events and keep their own data on a network. Everything on this page runs on the server.

## Find a network

| Method on `DimensionsNet` | Returns |
| --- | --- |
| `getPrimaryNetFromPlayer(player)` | The player's primary network, or `null` if unset, unavailable or the player is no longer a member |
| `getAllNetFromPlayer(player)` | Every network the player belongs to |
| `getNetFromId(id)` | The network with this ID, or `null` if missing, deleted or saved under the wrong number |
| `hasAnyNet(player)`, `hasPrimaryNet(player)` | Whether the player belongs to a network, or has a primary one |
| `createNewNetForPlayer(player, capacity, kinds)` | A new network owned by the player that holds `kinds` kinds of resources and up to `capacity` of each; the player's primary network if they already have one |

A network knows its ID (`getId()`), name (`getNetworkName()`, `setCustomName(name)`), owner (`getOwner()`), managers
(`getManagers()`) and members (`getPlayers()`), and changes membership with `addPlayer`, `addManager`, `removeManager`,
`removePlayer` and `setOwner`, all by UUID.

## Store and take

`net.getUnifiedStorage()` is the network's storage. Inserts and extracts pass through the
[storage rules](storage-rules.md).

| Method | Does |
| --- | --- |
| `insert(key, amount, simulate)` | Stores up to `amount`; returns the rest, as the same resource |
| `extract(key, amount, simulate)` | Takes up to `amount`; returns what was taken |
| `extract(key, amount, simulate, true)` | The same, ignoring components: takes the variant the network holds most of |
| `extractInto(key, amount, fuzzy, accepts, place)` | Reserves space for the refund and returns the amount the destination kept |
| `getStackByKey(key)` | How much of `key` the network holds |
| `getStorage()` | Everything the network holds |
| `setSlotCapacity(amount)`, `setSlotMaxSize(kinds)` | The limits; `slotCapacity` and `slotMaxSize` read them |

Resources are named by keys, and amounts travel with them as `KeyAmount(key, amount)`:

```java
DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
if (net != null)
{
    UnifiedStorage storage = net.getUnifiedStorage();
    KeyAmount rest = storage.insert(new ItemStackKey(new ItemStack(Items.DIAMOND)), 64, false);
    KeyAmount water = storage.extract(new FluidStackKey(new FluidStack(Fluids.WATER, 1)), 4000, false);
    KeyAmount energy = storage.extract(EnergyStackKey.INSTANCE, 100_000, false);
}
```

## Events

Posted on `NeoForge.EVENT_BUS`, on the server:

| Event | When |
| --- | --- |
| `DimensionsNetEvent.Created` | A network was created; set its limits or fill it here |
| `DimensionsNetEvent.Destroyed` | A network was destroyed; carries its ID, name, contents, members and data |
| `DimensionsNetEvent.OwnerChanged` | A network got a new owner |
| `DimensionsNetEvent.MemberChanged` | A player joined, left, was removed, promoted or demoted (`getChangeState()`) |
| `NetedBlockEvent.Bound`, `Unbound` | A Beyond Dimensions block was bound to or unbound from a network |
| `NetedItemEvent.Bound`, `Unbound` | A player bound an item to a network, or unbound it |

Taking a crafted item keeps any existing binding. In menus that use vanilla click handling and result slots,
a new binding posts `NetedItemEvent.Bound` once per result, including on Shift-click. A failed Shift-click leaves
the preview unbound.

Merging two networks destroys the one merged in, so it posts `Destroyed`.
Members who had it as their primary network get the surviving network instead. Everyone else keeps their choice. Only players without a primary network who were not yet in the surviving network get it as their primary one.
Wait until a transfer finishes before deleting or merging either network. During delivery,
`canMerge` returns false and `destroySelf` leaves the network intact. The same applies while
a transaction has uncommitted changes. Independent transfers cannot take a pending deposit
or fill the space needed to undo a withdrawal. This includes slots needed to restore resource
types if a nested transfer rolls back.

## Keep data on a network

A `NetDataType` stores a value of your own with each network: saved with it, merged when networks merge and passed to
`Destroyed`. Register it in `BDRegistries.NET_DATA_TYPE_KEY`:

```java
public static final DeferredRegister<NetDataType<?>> NET_DATA =
        DeferredRegister.create(BDRegistries.NET_DATA_TYPE_KEY, "examplemod");

public static final Supplier<NetDataType<Integer>> UPGRADES = NET_DATA.register("upgrades",
        () -> NetDataType.builder(() -> 0)
                .codec(Codec.INT)
                .merge(Integer::sum)
                .build());

int upgrades = net.getOrCreateData(UPGRADES.get());
net.updateData(UPGRADES.get(), count -> count + 1);
```

`getExistingData`, `setData` and `removeData` work the same way. Keep values immutable and change them through `setData`
or `updateData`, which mark the network for saving. The server normally saves changed networks every ten seconds.
Large saves can extend the interval to 30 seconds. An unfinished write can delay the next save further.
The server attempts to write a new network immediately, even after `save-off`.

After saving a network, the server saves at most one queued player per tick. It also tracks inventory changes
in block containers because a hopper may connect them to a network. These changes have a lower priority and
can take minutes to reach disk on a busy server. The server waits if a player holds an item on the cursor.
Transfers involving entities or a screen supplied by another mod may wait for Minecraft's autosave.
Network, player and chunk files are separate. A crash can still lose or duplicate recent transfers.

Data stays on the server. Send what the client needs yourself. When you remove your mod, the world retains its
data until you install the mod again.

Leave out `codec` to keep the data in memory only: it is not saved, and changing it does not mark the network for
saving. This suits caches and recent records.

## Run code every tick

`NetTickTasks.register` runs a task for every loaded network at the start of each server tick, in registration order,
so you need neither your own tick event nor a list of networks. Deleted and temporary networks are skipped. Register
during mod construction; this one makes upgraded networks use 10 FE per tick:

```java
NetTickTasks.register(Identifier.fromNamespaceAndPath("examplemod", "upkeep"), net -> {
    if (net.getOrCreateData(UPGRADES.get()) > 0)
        net.getUnifiedStorage().extract(EnergyStackKey.INSTANCE, 10, false, false);
});
```

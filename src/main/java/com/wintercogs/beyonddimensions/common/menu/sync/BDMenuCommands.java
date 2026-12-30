package com.wintercogs.beyonddimensions.common.menu.sync;

import com.wintercogs.beyonddimensions.api.menu.interaction.SlotClick;
import com.wintercogs.beyonddimensions.api.menu.widget.ClearableWidget;
import com.wintercogs.beyonddimensions.api.menu.widget.RecipeFillWidget;
import com.wintercogs.beyonddimensions.api.menu.workbench.PlayerWorkbenches;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu;
import com.wintercogs.beyonddimensions.common.menu.machine.MachineMenu;
import com.wintercogs.beyonddimensions.common.menu.widget.slot.AbstractStackTypedSlot;
import dev.compixel.forge.sync.MenuAction;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.forge.sync.MinecraftSyncCodecs;
import dev.compixel.sync.action.ActionResult;
import dev.compixel.sync.action.ActionStatus;
import dev.compixel.sync.state.SyncCodec;
import dev.compixel.sync.state.SyncCodecs;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.DataInput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Resource menu action requests, all validated by the server before execution.
 * Resources are preferably referenced by a menu-local handle; resources supplied by external recipe viewers may carry a resource key directly.
 */
public final class BDMenuCommands
{
    /**
     * Use the resource key carried by literal when the handle is -1
     */
    public record Key(long handle, IStackKey<?> literal)
    {
    }

    /**
     * @param modifiers held modifier keys and click flags, see {@link SlotClick#SHIFT} and others
     */
    public record Click(int slot, Key key, long amount, int button, int modifiers)
    {
    }

    /**
     * "Take x" in the right-click menu
     */
    public record Take(int slot, Key key, long amount)
    {
    }

    public record Ghost(int slot, IStackKey<?> key, long amount)
    {
    }

    /**
     * Fill workstation {@code workbench} with ingredients from a recipe viewer; {@code recipe} is the recipe ID, or null if absent
     */
    public record Recipe(Identifier workbench, List<Key> keys, List<Long> amounts, boolean compress,
                         @Nullable Identifier recipe)
    {
        public Recipe
        {
            keys = List.copyOf(keys);
            amounts = List.copyOf(amounts);
        }
    }

    private static final long LITERAL = -1;
    private static final int MAX_RECIPE_KEYS = 4096;
    private static final int FEEDBACK_INTERVAL_TICKS = 20;

    /**
     * Return items in workstation {@code workbench} to the player; when {@code toStorage} is set, return them to storage first
     */
    public record WorkbenchClear(Identifier workbench, boolean toStorage)
    {
    }

    private static final SyncCodec<WorkbenchClear> WORKBENCH_CLEAR_CODEC = SyncCodec.of("beyonddimensions:workbench_clear/1",
            (out, value) -> {
                SyncCodecs.STRING.write(out, value.workbench().toString());
                out.writeBoolean(value.toStorage());
            },
            in -> new WorkbenchClear(readId(in), in.readBoolean()));

    public static final MenuAction<BDBaseMenu, WorkbenchClear> WORKBENCH_CLEAR = MenuAction.of("bd_workbench_clear", WORKBENCH_CLEAR_CODEC,
            (menu, player, request) -> {
                if (!(menu instanceof DimensionsNetMenu storage) || !(storage.workbenchWidget(request.workbench()) instanceof ClearableWidget widget))
                    return false;
                widget.clearItems(request.toStorage());
                return true;
            });

    /**
     * Workstation preferences: return to storage or inventory first when cleared, and whether to keep items on close. Stored on the player and applied by the server on menu close.
     */
    public record WorkbenchPreference(boolean toStorage, boolean keep)
    {
    }

    private static final SyncCodec<WorkbenchPreference> WORKBENCH_PREFERENCE_CODEC = SyncCodec.of("beyonddimensions:workbench_preference/1",
            (out, value) -> {
                out.writeBoolean(value.toStorage());
                out.writeBoolean(value.keep());
            },
            in -> new WorkbenchPreference(in.readBoolean(), in.readBoolean()));

    public static final MenuAction<BDBaseMenu, WorkbenchPreference> WORKBENCH_PREFERENCE = MenuAction.of("bd_workbench_preference",
            WORKBENCH_PREFERENCE_CODEC, (menu, player, preference) -> {
                if (!(menu instanceof DimensionsNetMenu))
                    return false;
                PlayerWorkbenches.of(player).setPreference(preference.toStorage(), preference.keep());
                return true;
            });

    /**
     * Bundles inside bundles without end overflow the stack while they are read. That error would stop the server, an exception only refuses the action.
     */
    private static IStackKey<?> readKey(SyncCodec<IStackKey<?>> codec, DataInput in) throws IOException
    {
        try
        {
            return codec.read(in);
        }
        catch (StackOverflowError e)
        {
            throw new IOException("The resource contains too many nested items");
        }
    }

    // Resource key codecs depend on this menu's registry context, so create the following actions per menu instance.
    public final MenuAction<BDBaseMenu, Click> CLICK;
    public final MenuAction<BDBaseMenu, Take> TAKE;
    public final MenuAction<BDBaseMenu, Ghost> GHOST;
    public final MenuAction<BDBaseMenu, Recipe> RECIPE;

    private final BDBaseMenu menu;
    private WorkbenchPreference pendingPreference;
    private long lastFeedbackTick = Long.MIN_VALUE;

    public BDMenuCommands(BDBaseMenu menu)
    {
        this.menu = menu;
        var nativeKey = MinecraftSyncCodecs.registry("beyonddimensions:stack_key/1", IStackKey.STREAM_CODEC);

        var keyCodec = SyncCodec.<Key>of("beyonddimensions:command_key/1:" + nativeKey.id(),
                (out, value) -> {
                    out.writeLong(value.handle());
                    if (value.handle() == LITERAL)
                        nativeKey.write(out, Objects.requireNonNull(value.literal()));
                },
                in -> {
                    long handle = in.readLong();
                    return new Key(handle, handle == LITERAL ? readKey(nativeKey, in) : null);
                });

        var clickCodec = SyncCodec.<Click>of("beyonddimensions:click/2:" + keyCodec.id(),
                (out, value) -> {
                    out.writeInt(value.slot());
                    keyCodec.write(out, value.key());
                    out.writeLong(value.amount());
                    out.writeInt(value.button());
                    out.writeByte(value.modifiers());
                },
                in -> new Click(in.readInt(), keyCodec.read(in), in.readLong(), in.readInt(), in.readUnsignedByte()));
        CLICK = MenuAction.of("bd_click", clickCodec, BDMenuResources.MAX_ACTION_BYTES, (m, player, click) -> {
            IStackKey<?> key = m.commands().resolve(click.key());
            if (key == null || click.slot() < 0 || click.slot() >= m.slots.size()
                    || !SlotClick.isValidInput(click.button(), click.modifiers())
                    || click.amount() < 0)
                return false;
            long amount = Math.min(click.amount(), Math.max(0L, key.getVanillaMaxStackSize()));
            m.customClickHandler(click.slot(), new KeyAmount(key, amount), click.button(), click.modifiers());
            m.broadcastChanges();
            return true;
        });

        var takeCodec = SyncCodec.<Take>of("beyonddimensions:take/1:" + keyCodec.id(),
                (out, value) -> {
                    out.writeInt(value.slot());
                    keyCodec.write(out, value.key());
                    out.writeLong(value.amount());
                },
                in -> new Take(in.readInt(), keyCodec.read(in), in.readLong()));
        TAKE = MenuAction.of("bd_take", takeCodec, BDMenuResources.MAX_ACTION_BYTES, (m, player, take) -> {
            IStackKey<?> key = m.commands().resolve(take.key());
            if (key == null || take.slot() < 0 || take.slot() >= m.slots.size() || take.amount() < 1)
                return false;
            long amount = Math.min(take.amount(), key.getVanillaMaxStackSize());
            if (amount < 1)
                return false;
            m.customClickHandler(take.slot(), new KeyAmount(key, amount), 0, 0, amount);
            m.broadcastChanges();
            return true;
        });

        var ghostCodec = SyncCodec.<Ghost>of("beyonddimensions:ghost/1:" + nativeKey.id(),
                (out, value) -> {
                    out.writeInt(value.slot());
                    nativeKey.write(out, value.key());
                    out.writeLong(value.amount());
                },
                in -> new Ghost(in.readInt(), readKey(nativeKey, in), in.readLong()));
        GHOST = MenuAction.of("bd_ghost", ghostCodec, BDMenuResources.MAX_ACTION_BYTES, (m, player, ghost) -> {
            // Flag slots accept only 0 or 1 resources as a template.
            if (ghost.slot() < 0 || ghost.slot() >= m.slots.size() || ghost.amount() < 0 || ghost.amount() > 1
                    || !(m.slots.get(ghost.slot()) instanceof AbstractStackTypedSlot slot) || !slot.isFake())
                return false;
            if (!ghost.key().isEmpty() && ghost.amount() > 0 && !slot.getStorage().isStackValid(slot.getSlotIndex(), ghost.key()))
                return false;
            slot.setStackDirectly(ghost.key(), ghost.amount());
            m.broadcastChanges();
            return true;
        });

        var recipeCodec = SyncCodec.<Recipe>of("beyonddimensions:recipe/2:" + keyCodec.id(),
                (out, value) -> {
                    if (value.keys().size() > MAX_RECIPE_KEYS || value.keys().size() != value.amounts().size())
                        throw new IOException("Invalid recipe size");
                    SyncCodecs.STRING.write(out, value.workbench().toString());
                    out.writeInt(value.keys().size());
                    for (int i = 0; i < value.keys().size(); i++)
                    {
                        keyCodec.write(out, value.keys().get(i));
                        out.writeLong(value.amounts().get(i));
                    }
                    out.writeBoolean(value.compress());
                    SyncCodecs.STRING.write(out, value.recipe() == null ? "" : value.recipe().toString());
                },
                in -> {
                    Identifier workbench = readId(in);
                    int count = in.readInt();
                    if (count < 0 || count > MAX_RECIPE_KEYS)
                        throw new IOException("Invalid recipe size");
                    List<Key> keys = new ArrayList<>(count);
                    List<Long> amounts = new ArrayList<>(count);
                    for (int i = 0; i < count; i++)
                    {
                        keys.add(keyCodec.read(in));
                        amounts.add(in.readLong());
                    }
                    boolean compress = SyncCodecs.BOOLEAN.read(in);
                    String recipe = SyncCodecs.STRING.read(in);
                    return new Recipe(workbench, keys, amounts, compress, recipe.isEmpty() ? null : parseId(recipe));
                });
        RECIPE = MenuAction.of("bd_recipe", recipeCodec, BDMenuResources.MAX_ACTION_BYTES, (m, player, recipe) -> {
            if (!(m instanceof DimensionsNetMenu storage) || !(storage.workbenchWidget(recipe.workbench()) instanceof RecipeFillWidget widget))
                return false;
            List<IStackKey<?>> keys = new ArrayList<>(recipe.keys().size());
            for (Key reference : recipe.keys())
            {
                IStackKey<?> key = m.commands().resolve(reference);
                if (key == null)
                    return false;
                keys.add(key);
            }
            return widget.fillRecipe(keys, recipe.amounts(), recipe.compress(), recipe.recipe());
        });
    }

    /**
     * Register slot clicks and flags, and notify the client of failed requests
     */
    public <M extends BDBaseMenu> MenuSync<M> inventory(MenuSync<M> sync)
    {
        if (menu instanceof MachineMenu machine)
            sync.onActionResult(result -> machine.machineSettings().answered(result));
        return sync.action(CLICK).action(TAKE).action(GHOST).onActionResult(this::reportFailure);
    }

    /**
     * Register recipe filling, clearing, and preferences for the work area; called by the storage menu
     */
    public <M extends BDBaseMenu> MenuSync<M> workbenches(MenuSync<M> sync)
    {
        return sync.action(RECIPE).action(WORKBENCH_CLEAR).action(WORKBENCH_PREFERENCE);
    }

    private static Identifier readId(DataInput in) throws IOException
    {
        return parseId(SyncCodecs.STRING.read(in));
    }

    private static Identifier parseId(String text) throws IOException
    {
        Identifier id = Identifier.tryParse(text);
        if (id == null)
            throw new IOException("Invalid id " + text);
        return id;
    }

    private void reportFailure(ActionResult result)
    {
        if (!menu.player.level().isClientSide() || result.status() == ActionStatus.APPLIED)
            return;
        long tick = menu.player.level().getGameTime();
        if (lastFeedbackTick != Long.MIN_VALUE && tick - lastFeedbackTick < FEEDBACK_INTERVAL_TICKS)
            return;
        lastFeedbackTick = tick;
        String reason = switch (result.failure())
        {
            case BODY_BYTES -> "large";
            case NOT_READY -> "waiting";
            case THROTTLED -> "rate";
            case CODEC, MALFORMED -> "data";
            default -> "rejected";
        };
        menu.player.sendSystemMessage(Component.translatable("message.beyonddimensions.menu_action." + reason));
    }

    private IStackKey<?> resolve(Key key)
    {
        if (key.handle() == LITERAL)
            return key.literal();
        return key.handle() < 0 ? null : menu.resources().resolve(key.handle());
    }

    /**
     * Reference resources with existing handles by handle; otherwise carry the resource key directly
     */
    public Key reference(IStackKey<?> key)
    {
        long id = menu.resources().idOf(key);
        if (id == 0 && !key.isEmpty())
            return new Key(LITERAL, key);
        return new Key(id, null);
    }

    /**
     * @param modifiers held modifier keys, see {@link SlotClick#SHIFT} and others
     */
    public boolean click(int slot, KeyAmount key, int button, int modifiers)
    {
        return menu.menuSync().request(CLICK, new Click(slot, reference(key.key()), key.amount(), button, modifiers)).queued();
    }

    public boolean take(int slot, IStackKey<?> key, long amount)
    {
        return menu.menuSync().request(TAKE, new Take(slot, reference(key), amount)).queued();
    }

    public boolean ghost(int slot, KeyAmount value)
    {
        return menu.menuSync().request(GHOST, new Ghost(slot, value.key(), value.amount())).queued();
    }

    /**
     * Ask the server to fill workstation {@code workbench} with ingredients, see {@link RecipeFillWidget}; {@code recipe} is the recipe ID, or null if absent
     */
    public boolean recipe(Identifier workbench, List<IStackKey<?>> keys, List<Long> amounts, boolean compress,
                          @Nullable Identifier recipe)
    {
        if (keys.size() != amounts.size() || keys.size() > MAX_RECIPE_KEYS)
            return false;
        List<Key> references = keys.stream().map(this::reference).toList();
        return menu.menuSync().request(RECIPE, new Recipe(workbench, references, amounts, compress, recipe)).queued();
    }

    /**
     * Ask the server to return items in workstation {@code workbench} to the player; when {@code toStorage} is set, return them to storage first
     */
    public boolean clearWorkbench(Identifier workbench, boolean toStorage)
    {
        return menu.menuSync().request(WORKBENCH_CLEAR, new WorkbenchClear(workbench, toStorage)).queued();
    }

    /**
     * Workstation preferences can be sent only after the first snapshot arrives; earlier settings are held temporarily
     */
    public void preference(boolean toStorage, boolean keep)
    {
        pendingPreference = new WorkbenchPreference(toStorage, keep);
        flushPreference();
    }

    public void flushPreference()
    {
        if (pendingPreference != null && !menu.player.isSpectator() && menu.menuSync().hasSnapshot()
                && menu.menuSync().request(WORKBENCH_PREFERENCE, pendingPreference).queued())
            pendingPreference = null;
    }
}

package com.wintercogs.beyonddimensions.common.menu.machine;

import com.wintercogs.beyonddimensions.api.machine.*;
import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import com.wintercogs.beyonddimensions.common.menu.BDBaseMenu;
import com.wintercogs.beyonddimensions.common.menu.PendingValue;
import dev.compixel.forge.sync.MenuAction;
import dev.compixel.forge.sync.MenuSync;
import dev.compixel.sync.action.ActionResult;
import dev.compixel.sync.action.ActionSubmission;
import dev.compixel.sync.state.SyncCodec;
import dev.compixel.sync.state.SyncSchema;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Synchronizing and modifying machine settings in a menu: one synchronized field carries the machine type, values, and currently locked settings;
 * one action submits a single change, which the server validates according to its editing method.
 */
public final class MachineSettingsSync
{
    private static final int MAX_NBT_BYTES = 1 << 16;
    private static final int MAX_SETTINGS = 256;
    private static final Identifier NO_MACHINE = Identifier.fromNamespaceAndPath("beyonddimensions", "none");

    /**
     * Settings synchronized in the menu
     *
     * @param locked settings that cannot currently be changed
     */
    public record Snapshot(Identifier type, MachineSettings settings, Set<Identifier> locked)
    {
        public Snapshot
        {
            locked = Set.copyOf(locked);
        }

        public @Nullable MachineType machineType()
        {
            return BDRegistries.MACHINE_TYPES.get().getValue(type);
        }

        public boolean isLocked(MachineSetting<?> setting)
        {
            Identifier id = BDRegistries.MACHINE_SETTINGS.get().getKey(setting);
            return id == null || locked.contains(id);
        }
    }

    public static final Snapshot EMPTY = new Snapshot(NO_MACHINE, MachineSettings.EMPTY, Set.of());

    /**
     * Single change submitted by the client
     */
    public record Change(Identifier setting, Tag value)
    {
    }

    public static final SyncCodec<Snapshot> SNAPSHOT_CODEC = SyncCodec.of("beyonddimensions:machine_settings/1",
            (out, value) -> {
                out.writeUTF(value.type().toString());
                NbtIo.write(value.settings().toTag(), out);
                out.writeInt(value.locked().size());
                for (Identifier id : value.locked())
                    out.writeUTF(id.toString());
            },
            in -> {
                Identifier type = parse(in.readUTF());
                MachineSettings settings = MachineSettings.fromTag(NbtIo.read(in, NbtAccounter.create(MAX_NBT_BYTES)));
                int count = in.readInt();
                if (count < 0 || count > MAX_SETTINGS)
                    throw new IOException("Too many locked machine settings: " + count);
                Set<Identifier> locked = new LinkedHashSet<>();
                for (int i = 0; i < count; i++)
                    locked.add(parse(in.readUTF()));
                return new Snapshot(type, settings, locked);
            });

    public static final SyncCodec<Change> CHANGE_CODEC = SyncCodec.of("beyonddimensions:machine_setting_change/1",
            (out, value) -> {
                out.writeUTF(value.setting().toString());
                CompoundTag holder = new CompoundTag();
                holder.put("value", value.value());
                NbtIo.write(holder, out);
            },
            in -> {
                Identifier setting = parse(in.readUTF());
                Tag value = NbtIo.read(in, NbtAccounter.create(MAX_NBT_BYTES)).get("value");
                if (value == null)
                    throw new IOException("Machine setting change without a value");
                return new Change(setting, value);
            });

    private MachineSettingsSync()
    {
    }

    private static Identifier parse(String text) throws IOException
    {
        Identifier id = Identifier.tryParse(text);
        if (id == null)
            throw new IOException("Invalid id: " + text);
        return id;
    }

    /**
     * Add the settings field to the menu's synchronization schema
     */
    public static <M extends BDBaseMenu & MachineMenu> SyncSchema.Builder<M> field(SyncSchema.Builder<M> builder)
    {
        return builder.field("machine_settings", SNAPSHOT_CODEC,
                m -> m.player.level().isClientSide() ? m.machineSettings().synced() : snapshot(m.machine(), m.player.isSpectator()),
                (m, value) -> m.machineSettings().set(value));
    }

    /**
     * Action to change one setting; each machine menu declares one and attaches it to its own synchronization
     */
    public static <M extends BDBaseMenu & MachineMenu> MenuAction<M, Change> action()
    {
        return MenuAction.of("machine_setting", CHANGE_CODEC, (menu, player, change) -> apply(menu.machine(), player, change));
    }

    /**
     * Server: a machine's current settings; observers cannot change any settings
     */
    public static Snapshot snapshot(@Nullable Machine machine, boolean spectator)
    {
        if (machine == null)
            return EMPTY;
        MachineType type = machine.machineType();
        Identifier typeId = BDRegistries.MACHINE_TYPES.get().getKey(type);
        if (typeId == null)
            return EMPTY;
        Set<Identifier> locked = new LinkedHashSet<>();
        for (MachineType.Entry<?> entry : type.settings())
        {
            MachineSetting<?> setting = entry.setting();
            if (spectator || !machine.isSettingAvailable(setting))
                locked.add(BDRegistries.MACHINE_SETTINGS.get().getKey(setting));
        }
        return new Snapshot(typeId, machine.settings(), locked);
    }

    private static boolean apply(@Nullable Machine machine, ServerPlayer player, Change change)
    {
        if (machine == null || player.isSpectator())
            return false;
        MachineSetting<?> setting = BDRegistries.MACHINE_SETTINGS.get().getValue(change.setting());
        MachineType.Entry<?> entry = setting == null ? null : machine.machineType().entry(setting);
        if (entry == null || !machine.isSettingAvailable(setting))
            return false;
        return applyEntry(entry, machine, change.value());
    }

    private static <T> boolean applyEntry(MachineType.Entry<T> entry, Machine machine, Tag raw)
    {
        Optional<T> value = entry.setting().codec().parse(NbtOps.INSTANCE, raw).result();
        if (value.isEmpty() || !entry.accepts(value.get()))
            return false;
        machine.setSetting(entry.setting(), value.get());
        return true;
    }

    /**
     * Client: change a setting using the control's value, see {@link #valueAt}
     */
    public static <M extends BDBaseMenu & MachineMenu> boolean request(M menu, MenuSync<M> sync, MenuAction<M, Change> action,
                                                                       Identifier settingId, long pick)
    {
        Snapshot snapshot = menu.machineSettings().snapshot();
        MachineType type = snapshot.machineType();
        MachineSetting<?> setting = BDRegistries.MACHINE_SETTINGS.get().getValue(settingId);
        MachineType.Entry<?> entry = type == null || setting == null ? null : type.entry(setting);
        return entry != null && !snapshot.isLocked(setting) && request(menu, sync, action, settingId, entry, pick);
    }

    private static <M extends BDBaseMenu & MachineMenu, T> boolean request(M menu, MenuSync<M> sync, MenuAction<M, Change> action,
                                                                           Identifier settingId, MachineType.Entry<T> entry, long pick)
    {
        T value = valueAt(entry.editor(), pick);
        Tag tag = value == null ? null : entry.setting().codec().encodeStart(NbtOps.INSTANCE, value).result().orElse(null);
        return tag != null && menu.machineSettings().requested(entry, value, sync.request(action, new Change(settingId, tag)));
    }

    /**
     * Setting value corresponding to a control value: selection controls provide an index, switches and short buttons use 0 for on and 1 for off, number fields provide their number;
     * null if out of range
     */
    public static <T> @Nullable T valueAt(SettingEditor<T> editor, long pick)
    {
        return switch (editor)
        {
            case SettingEditor.Choice<T> choice ->
                    pick >= 0 && pick < choice.options().size() ? choice.options().get((int) pick) : null;
            case SettingEditor.OnOff<T> onOff -> pick == 0 ? onOff.on() : pick == 1 ? onOff.off() : null;
            case SettingEditor.NumberField<T> number ->
                    pick >= number.min() && pick <= number.max() ? number.fromLong().apply(pick) : null;
        };
    }

    /**
     * Client settings mirror, written by synchronization, with the changes the player just requested
     */
    public static final class Mirror
    {
        private record Requested<T>(MachineType.Entry<T> entry, PendingValue<T> value)
        {
            MachineSettings addTo(MachineSettings settings)
            {
                T synced = entry.valueIn(settings);
                T current = value.current(synced);
                return current.equals(synced) ? settings : settings.with(entry.setting(), current);
            }

            void answered(ActionResult result, MachineSettings settings)
            {
                value.answered(result, entry.valueIn(settings));
            }
        }

        private final Map<MachineSetting<?>, Requested<?>> requests = new LinkedHashMap<>();
        private volatile Snapshot snapshot = EMPTY;

        /**
         * Settings to show, on the game thread
         */
        public Snapshot snapshot()
        {
            Snapshot synced = snapshot;
            if (requests.isEmpty())
                return synced;
            MachineSettings settings = synced.settings();
            for (Requested<?> request : requests.values())
                settings = request.addTo(settings);
            requests.values().removeIf(request -> !request.value().isPending());
            return settings == synced.settings() ? synced : new Snapshot(synced.type(), settings, synced.locked());
        }

        Snapshot synced()
        {
            return snapshot;
        }

        <T> boolean requested(MachineType.Entry<T> entry, T value, ActionSubmission submission)
        {
            PendingValue<T> pending = new PendingValue<>();
            if (!pending.requested(value, submission))
                return false;
            requests.put(entry.setting(), new Requested<>(entry, pending));
            return true;
        }

        public void answered(ActionResult result)
        {
            requests.values().forEach(request -> request.answered(result, snapshot.settings()));
        }

        void set(Snapshot snapshot)
        {
            this.snapshot = snapshot;
        }
    }
}

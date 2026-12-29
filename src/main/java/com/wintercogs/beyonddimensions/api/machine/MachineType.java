package com.wintercogs.beyonddimensions.api.machine;

import com.wintercogs.beyonddimensions.api.registry.BDRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * A machine type registered in {@link BDRegistries#MACHINE_TYPE_KEY}. Its settings page follows the listed order; {@link Builder#section} groups settings.
 * A configuration card records the copied machine type and can only paste onto machines of the same type.
 * <pre>{@code
 * MachineType.builder(MyBlocks.PRESS)
 *         .setting(BDMachineSettings.REDSTONE)
 *         .setting(MySettings.SPEED, entry -> entry.hint("ui.myaddon.press.speed.hint"))
 *         .build();
 * }</pre>
 */
public final class MachineType
{
    private final Supplier<? extends ItemLike> icon;
    private final List<Entry<?>> entries;

    private MachineType(Supplier<? extends ItemLike> icon, List<Entry<?>> entries)
    {
        this.icon = icon;
        this.entries = List.copyOf(entries);
    }

    /**
     * @param icon item representing this machine type, used for its name and icon
     */
    public static Builder builder(Supplier<? extends ItemLike> icon)
    {
        return new Builder(Objects.requireNonNull(icon));
    }

    /**
     * All settings for this machine type, in settings page order
     */
    public List<Entry<?>> settings()
    {
        return entries;
    }

    @SuppressWarnings("unchecked")
    public <T> @Nullable Entry<T> entry(MachineSetting<T> setting)
    {
        for (Entry<?> entry : entries)
            if (entry.setting() == setting)
                return (Entry<T>) entry;
        return null;
    }

    public boolean has(MachineSetting<?> setting)
    {
        return entry(setting) != null;
    }

    public ItemLike icon()
    {
        return icon.get();
    }

    public Component displayName()
    {
        return new ItemStack(icon.get()).getHoverName();
    }

    @Override
    public String toString()
    {
        return "MachineType[" + BDRegistries.MACHINE_TYPES.get().getKey(this) + "]";
    }

    /**
     * A setting in a machine type; its text, editor and default can be overridden
     */
    public static final class Entry<T>
    {
        private final Supplier<? extends MachineSetting<T>> setting;
        private final @Nullable String labelKey;
        private final @Nullable String hintKey;
        private final @Nullable String lockedHintKey;
        private final @Nullable String sectionKey;
        private final @Nullable UnaryOperator<SettingEditor<T>> editorOverride;
        private final @Nullable T defaultValue;
        private volatile @Nullable SettingEditor<T> editor;

        private Entry(EntryBuilder<T> builder, @Nullable String sectionKey)
        {
            this.setting = builder.setting;
            this.labelKey = builder.labelKey;
            this.hintKey = builder.hintKey;
            this.lockedHintKey = builder.lockedHintKey;
            this.editorOverride = builder.editorOverride;
            this.defaultValue = builder.defaultValue;
            this.sectionKey = sectionKey;
        }

        public MachineSetting<T> setting()
        {
            return setting.get();
        }

        public String labelKey()
        {
            return labelKey != null ? labelKey : setting().labelKey();
        }

        public @Nullable String hintKey()
        {
            return hintKey != null ? hintKey : setting().hintKey();
        }

        /**
         * Description shown when this setting cannot be changed on a machine; falls back to {@link #hintKey()} if absent
         */
        public @Nullable String lockedHintKey()
        {
            return lockedHintKey;
        }

        /**
         * Title of the containing section, see {@link Builder#section}; empty if ungrouped
         */
        public @Nullable String sectionKey()
        {
            return sectionKey;
        }

        public SettingEditor<T> editor()
        {
            SettingEditor<T> resolved = editor;
            if (resolved == null)
            {
                resolved = editorOverride == null ? setting().editor() : editorOverride.apply(setting().editor());
                editor = resolved;
            }
            return resolved;
        }

        public boolean accepts(T value)
        {
            return editor().accepts(value);
        }

        /**
         * Value used when this setting has never been stored on this machine type
         */
        public T defaultValue()
        {
            return defaultValue != null ? defaultValue : setting().defaultValue();
        }

        /**
         * Value of this setting in settings, or {@link #defaultValue()} if never stored
         */
        public T valueIn(MachineSettings settings)
        {
            return settings.has(setting()) ? settings.get(setting()) : defaultValue();
        }
    }

    public static final class EntryBuilder<T>
    {
        private final Supplier<? extends MachineSetting<T>> setting;
        private @Nullable String labelKey;
        private @Nullable String hintKey;
        private @Nullable String lockedHintKey;
        private @Nullable UnaryOperator<SettingEditor<T>> editorOverride;
        private @Nullable T defaultValue;

        private EntryBuilder(Supplier<? extends MachineSetting<T>> setting)
        {
            this.setting = setting;
        }

        public EntryBuilder<T> label(String labelKey)
        {
            this.labelKey = labelKey;
            return this;
        }

        public EntryBuilder<T> hint(String hintKey)
        {
            this.hintKey = hintKey;
            return this;
        }

        public EntryBuilder<T> lockedHint(String lockedHintKey)
        {
            this.lockedHintKey = lockedHintKey;
            return this;
        }

        /**
         * Override the editor, for example replacing a toggle with a chip
         */
        public EntryBuilder<T> editor(SettingEditor<T> editor)
        {
            this.editorOverride = base -> editor;
            return this;
        }

        /**
         * Modify the default editor, for example to restrict options; called only on first use
         */
        public EntryBuilder<T> editor(UnaryOperator<SettingEditor<T>> override)
        {
            this.editorOverride = override;
            return this;
        }

        /**
         * Override the default value for this machine type only
         */
        public EntryBuilder<T> defaultValue(T value)
        {
            this.defaultValue = Objects.requireNonNull(value);
            return this;
        }
    }

    public static final class Builder
    {
        private final Supplier<? extends ItemLike> icon;
        private final List<Entry<?>> entries = new ArrayList<>();
        private @Nullable String section;

        private Builder(Supplier<? extends ItemLike> icon)
        {
            this.icon = icon;
        }

        /**
         * Group subsequent settings: the settings page shows the labelKey title before the group and separators between groups
         */
        public Builder section(String labelKey)
        {
            this.section = Objects.requireNonNull(labelKey);
            return this;
        }

        public <T> Builder setting(Supplier<? extends MachineSetting<T>> setting)
        {
            return setting(setting, UnaryOperator.identity());
        }

        public <T> Builder setting(Supplier<? extends MachineSetting<T>> setting, UnaryOperator<EntryBuilder<T>> customize)
        {
            entries.add(new Entry<>(customize.apply(new EntryBuilder<>(Objects.requireNonNull(setting))), section));
            return this;
        }

        public MachineType build()
        {
            return new MachineType(icon, entries);
        }
    }
}

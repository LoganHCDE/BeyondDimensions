package com.wintercogs.beyonddimensions.api.machine;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;

/**
 * The control used to edit a setting and its valid values, which the server also validates. Each control has a factory method:
 * <ul>
 *     <li>{@link #buttons}: segmented buttons with all options side by side, suitable for two to four short options</li>
 *     <li>{@link #cycle}: cycles through one option at a time with arrows on either side, for ordered or more numerous options</li>
 *     <li>{@link #dropdown}: a dropdown listing all options, for many unordered options</li>
 *     <li>{@link #toggle}: a switch on the right side of the setting name row</li>
 *     <li>{@link #chip}: a short button; adjacent chips in a group share a row and show the name and description on hover</li>
 *     <li>{@link #number}: a number field with minus, editable number and plus</li>
 * </ul>
 * Choice controls can use {@link Choice#withHints} to add descriptions for each option; the settings page shows the selected description
 */
public sealed interface SettingEditor<T> permits SettingEditor.Choice, SettingEditor.OnOff, SettingEditor.NumberField
{
    /**
     * Whether this value can be selected on the settings page; the server rejects invalid values
     */
    boolean accepts(T value);

    /**
     * Select one of several options: segmented buttons, a cycle button or a dropdown
     */
    sealed interface Choice<T> extends SettingEditor<T> permits Buttons, Cycle, Dropdown
    {
        List<T> options();

        /**
         * Translation key for the option name
         */
        Function<T, String> optionLabel();

        /**
         * Translation key for the description below the selected option; null shows the setting description
         */
        @Nullable Function<T, String> optionHint();

        /**
         * The same control with a separate description for each option
         */
        Choice<T> withHints(Function<T, String> optionHint);

        /**
         * The same control with only a subset of options available
         */
        Choice<T> withOptions(List<T> options);

        @Override
        default boolean accepts(T value)
        {
            return options().contains(value);
        }
    }

    /**
     * Segmented buttons
     */
    record Buttons<T>(List<T> options, Function<T, String> optionLabel,
                      @Nullable Function<T, String> optionHint) implements Choice<T>
    {
        public Buttons
        {
            options = List.copyOf(options);
            Objects.requireNonNull(optionLabel);
        }

        @Override
        public Buttons<T> withHints(Function<T, String> optionHint)
        {
            return new Buttons<>(options, optionLabel, Objects.requireNonNull(optionHint));
        }

        @Override
        public Buttons<T> withOptions(List<T> options)
        {
            return new Buttons<>(options, optionLabel, optionHint);
        }
    }

    /**
     * Cycle button
     */
    record Cycle<T>(List<T> options, Function<T, String> optionLabel,
                    @Nullable Function<T, String> optionHint) implements Choice<T>
    {
        public Cycle
        {
            options = List.copyOf(options);
            Objects.requireNonNull(optionLabel);
        }

        @Override
        public Cycle<T> withHints(Function<T, String> optionHint)
        {
            return new Cycle<>(options, optionLabel, Objects.requireNonNull(optionHint));
        }

        @Override
        public Cycle<T> withOptions(List<T> options)
        {
            return new Cycle<>(options, optionLabel, optionHint);
        }
    }

    /**
     * Dropdown menu
     */
    record Dropdown<T>(List<T> options, Function<T, String> optionLabel,
                       @Nullable Function<T, String> optionHint) implements Choice<T>
    {
        public Dropdown
        {
            options = List.copyOf(options);
            Objects.requireNonNull(optionLabel);
        }

        @Override
        public Dropdown<T> withHints(Function<T, String> optionHint)
        {
            return new Dropdown<>(options, optionLabel, Objects.requireNonNull(optionHint));
        }

        @Override
        public Dropdown<T> withOptions(List<T> options)
        {
            return new Dropdown<>(options, optionLabel, optionHint);
        }
    }

    /**
     * On or off: a toggle or chip
     */
    sealed interface OnOff<T> extends SettingEditor<T> permits Toggle, Chip
    {
        T on();

        T off();

        @Override
        default boolean accepts(T value)
        {
            return on().equals(value) || off().equals(value);
        }
    }

    /**
     * Toggle
     */
    record Toggle<T>(T on, T off) implements OnOff<T>
    {
        public Toggle
        {
            Objects.requireNonNull(on);
            Objects.requireNonNull(off);
        }
    }

    /**
     * Chip
     *
     * @param labelKey translation key for the button text, which should be short; the tooltip shows the full setting name
     */
    record Chip<T>(T on, T off, String labelKey) implements OnOff<T>
    {
        public Chip
        {
            Objects.requireNonNull(on);
            Objects.requireNonNull(off);
            Objects.requireNonNull(labelKey);
        }
    }

    /**
     * Number field: an integer between min and max
     *
     * @param toLong   converts the setting value to the number in the field
     * @param fromLong converts the number in the field to the setting value
     */
    record NumberField<T>(long min, long max, ToLongFunction<T> toLong,
                          LongFunction<T> fromLong) implements SettingEditor<T>
    {
        public NumberField
        {
            if (min > max)
                throw new IllegalArgumentException("Number field minimum " + min + " is above its maximum " + max);
            Objects.requireNonNull(toLong);
            Objects.requireNonNull(fromLong);
        }

        @Override
        public boolean accepts(T value)
        {
            long number = toLong.applyAsLong(value);
            return number >= min && number <= max;
        }
    }

    static <T> Buttons<T> buttons(List<T> options, Function<T, String> optionLabel)
    {
        return new Buttons<>(options, optionLabel, null);
    }

    static <T> Cycle<T> cycle(List<T> options, Function<T, String> optionLabel)
    {
        return new Cycle<>(options, optionLabel, null);
    }

    static <T> Dropdown<T> dropdown(List<T> options, Function<T, String> optionLabel)
    {
        return new Dropdown<>(options, optionLabel, null);
    }

    /**
     * @param on  value when on
     * @param off value when off
     */
    static <T> Toggle<T> toggle(T on, T off)
    {
        return new Toggle<>(on, off);
    }

    /**
     * @param labelKey translation key for the button text, which should be short
     */
    static <T> Chip<T> chip(T on, T off, String labelKey)
    {
        return new Chip<>(on, off, labelKey);
    }

    /**
     * A number stored as int
     */
    static NumberField<Integer> number(int min, int max)
    {
        return new NumberField<>(min, max, Integer::longValue, number -> (int) number);
    }

    /**
     * A number stored as long
     */
    static NumberField<Long> number(long min, long max)
    {
        return new NumberField<>(min, max, Long::longValue, number -> number);
    }
}

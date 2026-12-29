package com.wintercogs.beyonddimensions.util;

public class StringFormat
{
    private static final String[] UNITS = {"K", "M", "G", "T", "P", "E"};
    private static final double[] SCALES = {1e3, 1e6, 1e9, 1e12, 1e15, 1e18};

    /**
     * Amount in a slot: at most four characters, such as 999, 1.2K, 86K, 1.3M
     */
    public static String formatCompact(long amount)
    {
        if (amount < 1_000)
            return Long.toString(amount);
        int unit = SCALES.length - 1;
        while (amount < SCALES[unit])
            unit--;
        double value = amount / SCALES[unit];
        if (value < 10)
        {
            // Truncate instead of rounding to avoid showing 9.99K as 10.0K
            long tenths = (long) (value * 10);
            return tenths % 10 == 0 ? tenths / 10 + UNITS[unit] : tenths / 10 + "." + tenths % 10 + UNITS[unit];
        }
        return (long) value + UNITS[unit];
    }

    /**
     * Convert fluids and chemicals to buckets first, then use the slot amount abbreviation rules; show {@code <1} for less than one bucket.
     */
    public static String formatBucket(long amount)
    {
        if (amount < 1_000)
            return "<1";
        return formatCompact(amount / 1_000);
    }
}

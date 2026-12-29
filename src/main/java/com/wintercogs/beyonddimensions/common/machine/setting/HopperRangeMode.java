package com.wintercogs.beyonddimensions.common.machine.setting;

public enum HopperRangeMode
{
    RADIUS_LOWEST, // Radius of 1 block
    RADIUS_LOW,    // Radius of 3 blocks
    RADIUS_MID,    // Radius of 5 blocks
    RADIUS_HIGH,   // Radius of 7 blocks
    RADIUS_HIGHEST,// Radius of 10 blocks
    CHUNK_MODE     // Current chunk; reduce polling frequency when this mode is enabled.
}

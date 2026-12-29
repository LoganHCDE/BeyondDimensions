package com.wintercogs.beyonddimensions.common.machine.setting;

public enum XpTransferSpeedMode
{
    SLOW, // Level 1
    MID,  // Level 10
    HIGH, // Level 30
    HIGHEST, // Level 100
    OVER_HIGHEST; // Level 150

    public XpTransferSpeedMode next()
    {
        XpTransferSpeedMode[] v = values();
        return v[(this.ordinal() + 1) % v.length];
    }
}

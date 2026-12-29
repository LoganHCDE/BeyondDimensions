package com.wintercogs.beyonddimensions.common.machine.setting;

public enum FeederMode
{
    SATURATION_KEEP, // Always keep the player saturated.
    CRAZY, // Feed as soon as hunger drops.
    NO_WASTE, // Feed only when the food's full hunger restoration fits.
    NORMAL, // Feed only below half hunger.
    HUNGER_TO_EAT // Feed only below 10% hunger.
}

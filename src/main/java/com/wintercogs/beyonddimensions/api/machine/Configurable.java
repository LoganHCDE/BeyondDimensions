package com.wintercogs.beyonddimensions.api.machine;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/**
 * Configuration that can be written to and read from a configuration card. Machines with more settings override both methods and call the default implementation first
 */
public interface Configurable
{
    /**
     * Write configuration to config; the configuration card saves it with the machine type
     */
    void exportConfig(CompoundTag config, HolderLookup.Provider registries);

    /**
     * Apply configuration from a configuration card, skipping unreadable or invalid parts
     */
    void applyConfig(CompoundTag config, HolderLookup.Provider registries);
}

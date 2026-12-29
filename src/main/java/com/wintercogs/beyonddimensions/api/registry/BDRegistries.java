package com.wintercogs.beyonddimensions.api.registry;

import com.wintercogs.beyonddimensions.api.dimensionnet.data.NetDataType;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.machine.MachineSetting;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;

/**
 * Registries BD provides for addons
 */
public final class BDRegistries
{
    /**
     * Data types attached to a dimensional network, see {@link NetDataType}
     */
    public static final ResourceKey<Registry<NetDataType<?>>> NET_DATA_TYPE_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "net_data_type"));

    public static final Registry<NetDataType<?>> NET_DATA_TYPES = new RegistryBuilder<>(NET_DATA_TYPE_KEY).create();

    /**
     * Machine settings, see {@link MachineSetting}
     */
    public static final ResourceKey<Registry<MachineSetting<?>>> MACHINE_SETTING_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "machine_setting"));

    public static final Registry<MachineSetting<?>> MACHINE_SETTINGS = new RegistryBuilder<>(MACHINE_SETTING_KEY).create();

    /**
     * Machine types, see {@link MachineType}
     */
    public static final ResourceKey<Registry<MachineType>> MACHINE_TYPE_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "machine_type"));

    public static final Registry<MachineType> MACHINE_TYPES = new RegistryBuilder<>(MACHINE_TYPE_KEY).create();

    private BDRegistries()
    {
    }

    /**
     * Called by BD on the mod bus
     */
    public static void register(NewRegistryEvent event)
    {
        event.register(NET_DATA_TYPES);
        event.register(MACHINE_SETTINGS);
        event.register(MACHINE_TYPES);
    }
}

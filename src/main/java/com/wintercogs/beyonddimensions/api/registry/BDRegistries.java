package com.wintercogs.beyonddimensions.api.registry;

import com.wintercogs.beyonddimensions.api.dimensionnet.data.NetDataType;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.machine.MachineSetting;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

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

    public static final Registry<NetDataType<?>> NET_DATA_TYPES = FabricRegistryBuilder.create(NET_DATA_TYPE_KEY).buildAndRegister();

    /**
     * Machine settings, see {@link MachineSetting}
     */
    public static final ResourceKey<Registry<MachineSetting<?>>> MACHINE_SETTING_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "machine_setting"));

    public static final Registry<MachineSetting<?>> MACHINE_SETTINGS = FabricRegistryBuilder.create(MACHINE_SETTING_KEY).buildAndRegister();

    /**
     * Machine types, see {@link MachineType}
     */
    public static final ResourceKey<Registry<MachineType>> MACHINE_TYPE_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "machine_type"));

    public static final Registry<MachineType> MACHINE_TYPES = FabricRegistryBuilder.create(MACHINE_TYPE_KEY).buildAndRegister();

    private BDRegistries()
    {
    }

    /**
     * Called by BD before content registration to create the registries above.
     */
    public static void init()
    {
    }
}

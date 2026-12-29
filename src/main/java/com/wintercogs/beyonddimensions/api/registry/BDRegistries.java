package com.wintercogs.beyonddimensions.api.registry;

import java.util.function.Supplier;
import net.minecraftforge.registries.RegistryBuilder;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import com.wintercogs.beyonddimensions.api.dimensionnet.data.NetDataType;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.machine.MachineSetting;
import com.wintercogs.beyonddimensions.api.machine.MachineType;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;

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

    private static final DeferredRegister<NetDataType<?>> NET_DATA_TYPE_REGISTRY = DeferredRegister.create(NET_DATA_TYPE_KEY, BDConstants.MODID);
    public static final Supplier<IForgeRegistry<NetDataType<?>>> NET_DATA_TYPES = NET_DATA_TYPE_REGISTRY.makeRegistry(BDRegistries::builder);

    /**
     * Machine settings, see {@link MachineSetting}
     */
    public static final ResourceKey<Registry<MachineSetting<?>>> MACHINE_SETTING_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "machine_setting"));

    private static final DeferredRegister<MachineSetting<?>> MACHINE_SETTING_REGISTRY = DeferredRegister.create(MACHINE_SETTING_KEY, BDConstants.MODID);
    public static final Supplier<IForgeRegistry<MachineSetting<?>>> MACHINE_SETTINGS = MACHINE_SETTING_REGISTRY.makeRegistry(BDRegistries::builder);

    /**
     * Machine types, see {@link MachineType}
     */
    public static final ResourceKey<Registry<MachineType>> MACHINE_TYPE_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "machine_type"));

    private static final DeferredRegister<MachineType> MACHINE_TYPE_REGISTRY = DeferredRegister.create(MACHINE_TYPE_KEY, BDConstants.MODID);
    public static final Supplier<IForgeRegistry<MachineType>> MACHINE_TYPES = MACHINE_TYPE_REGISTRY.makeRegistry(BDRegistries::builder);

    private BDRegistries()
    {
    }

    // Saves and data packs store entries by ID, so numeric IDs need not be saved or synced.
    private static <T> RegistryBuilder<T> builder()
    {
        return new RegistryBuilder<T>().disableSaving().disableSync();
    }

    /**
     * Called by BD during construction.
     */
    public static void register(BusGroup modBus)
    {
        NET_DATA_TYPE_REGISTRY.register(modBus);
        MACHINE_SETTING_REGISTRY.register(modBus);
        MACHINE_TYPE_REGISTRY.register(modBus);
    }
}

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
 * BD 提供给附属的注册表
 */
public final class BDRegistries
{
    /**
     * 挂接在维度网络上的数据类型，见 {@link NetDataType}
     */
    public static final ResourceKey<Registry<NetDataType<?>>> NET_DATA_TYPE_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "net_data_type"));

    public static final Registry<NetDataType<?>> NET_DATA_TYPES = FabricRegistryBuilder.create(NET_DATA_TYPE_KEY).buildAndRegister();

    /**
     * 机器的设置，见 {@link MachineSetting}
     */
    public static final ResourceKey<Registry<MachineSetting<?>>> MACHINE_SETTING_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "machine_setting"));

    public static final Registry<MachineSetting<?>> MACHINE_SETTINGS = FabricRegistryBuilder.create(MACHINE_SETTING_KEY).buildAndRegister();

    /**
     * 机器类型，见 {@link MachineType}
     */
    public static final ResourceKey<Registry<MachineType>> MACHINE_TYPE_KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(BDConstants.MODID, "machine_type"));

    public static final Registry<MachineType> MACHINE_TYPES = FabricRegistryBuilder.create(MACHINE_TYPE_KEY).buildAndRegister();

    private BDRegistries()
    {
    }

    /**
     * 由 BD 在注册内容之前调用，让上面的注册表先建立
     */
    public static void init()
    {
    }
}

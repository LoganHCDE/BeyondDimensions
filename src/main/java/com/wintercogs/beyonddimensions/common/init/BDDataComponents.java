package com.wintercogs.beyonddimensions.common.init;

import com.mojang.serialization.Codec;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.machine.MachineSettings;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.common.component.ItemStackContents;
import com.wintercogs.beyonddimensions.common.component.MachineConfigCardContents;
import com.wintercogs.beyonddimensions.common.machine.setting.*;
import com.wintercogs.beyonddimensions.util.LegacyItemData;
import com.wintercogs.beyonddimensions.util.SaveOrigin;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

public class BDDataComponents
{

    public static DeferredRegister<DataComponentType<?>> DATA_COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, BDConstants.MODID);

    // Store dimension ID.
    public static final RegistryObject<@NotNull DataComponentType<Integer>> NET_ID_DATA = register(
            "net_id", builder -> builder.persistent(SaveOrigin.BOUND_NET_ID).networkSynchronized(ByteBufCodecs.INT)
    );

    // The player who bound a Network Gifter or a connector; it stops working once that player loses the right to give it out.
    public static final RegistryObject<@NotNull DataComponentType<java.util.UUID>> NET_BINDER = register(
            "net_binder", builder -> builder.persistent(net.minecraft.core.UUIDUtil.CODEC).networkSynchronized(net.minecraft.core.UUIDUtil.STREAM_CODEC)
    );

    // Store the Unstable Space-Time Fragment countdown.
    public static final RegistryObject<@NotNull DataComponentType<Long>> LONG_DATA = register(
            "long_data", builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG)
    );

    public static final RegistryObject<@NotNull DataComponentType<Long>> TIME_LINE = register(
            "time_line", builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG)
    );

    // Item machine settings, see MachineItem. Older versions saved each setting as a separate component below; migrate on load.
    public static final RegistryObject<@NotNull DataComponentType<MachineSettings>> MACHINE_SETTINGS = register(
            "machine_settings", builder -> builder.persistent(MachineSettings.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(MachineSettings.CODEC, NbtAccounter::defaultQuota))
    );

    // Machine type and configuration recorded by the machine configuration card.
    public static final RegistryObject<@NotNull DataComponentType<MachineConfigCardContents>> MACHINE_CONFIG_CARD = register(
            "machine_config_card", builder -> builder.persistent(MachineConfigCardContents.CODEC).networkSynchronized(MachineConfigCardContents.STREAM_CODEC)
    );

    // Original save content wrapped by Error Data: {raw: unchanged NBT}
    public static final RegistryObject<@NotNull DataComponentType<CompoundTag>> ERROR_DATA = register(
            "error_data", builder -> builder.persistent(CompoundTag.CODEC).networkSynchronized(ByteBufCodecs.COMPOUND_TAG)
    );

    public static final RegistryObject<@NotNull DataComponentType<ItemStackContents>> CRAFT_SLOTS = register(
            "craft_slots", builder -> builder.persistent(
                    ItemStackContents.CODEC
            ).networkSynchronized(
                    ItemStackContents.STREAM_CODEC
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<List<KeyAmount>>> ISTACK_SLOTS = register(
            "istack_slots", builder -> builder.persistent(
                    LegacyItemData.SLOTS
            ).networkSynchronized(
                    ByteBufCodecs.collection(
                            ArrayList::new,
                            KeyAmount.STREAM_CODEC
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<RedStoneControlMode>> CONTROL_MODE = register(
            "control_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            RedStoneControlMode::valueOf,
                            RedStoneControlMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            RedStoneControlMode::valueOf,
                            RedStoneControlMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<FilterMode>> FILTER_MODE = register(
            "filter_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            FilterMode::valueOf,
                            FilterMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            FilterMode::valueOf,
                            FilterMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<FuzzyMode>> FUZZY_MODE = register(
            "fuzzy_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            FuzzyMode::valueOf,
                            FuzzyMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            FuzzyMode::valueOf,
                            FuzzyMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<ReceiveMode>> RECEIVE_MODE = register(
            "receive_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            ReceiveMode::valueOf,
                            ReceiveMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            ReceiveMode::valueOf,
                            ReceiveMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<HopperNBTMode>> HOPPER_NBT_MODE = register(
            "hopper_nbt_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            HopperNBTMode::valueOf,
                            HopperNBTMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            HopperNBTMode::valueOf,
                            HopperNBTMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<HopperFluidMode>> HOPPER_FLUID_MODE = register(
            "hopper_fluid_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            HopperFluidMode::valueOf,
                            HopperFluidMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            HopperFluidMode::valueOf,
                            HopperFluidMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<HopperRangeMode>> HOPPER_RANGE_MODE = register(
            "hopper_range_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            HopperRangeMode::valueOf,
                            HopperRangeMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            HopperRangeMode::valueOf,
                            HopperRangeMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<FeederMode>> FEEDER_MODE = register(
            "feeder_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            FeederMode::valueOf,
                            FeederMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            FeederMode::valueOf,
                            FeederMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<HopperItemMode>> HOPPER_ITEM_MODE = register(
            "hopper_item_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            HopperItemMode::valueOf,
                            HopperItemMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            HopperItemMode::valueOf,
                            HopperItemMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<HopperXpMode>> HOPPER_XP_MODE = register(
            "hopper_xp_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            HopperXpMode::valueOf,
                            HopperXpMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            HopperXpMode::valueOf,
                            HopperXpMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<XpTransferSpeedMode>> XP_TRANSFER_SPEED_MODE = register(
            "xp_transfer_speed_mode", builder -> builder.persistent(
                    Codec.STRING.xmap(
                            XpTransferSpeedMode::valueOf,
                            XpTransferSpeedMode::name
                    )
            ).networkSynchronized(
                    ByteBufCodecs.STRING_UTF8.map(
                            XpTransferSpeedMode::valueOf,
                            XpTransferSpeedMode::name
                    )
            )
    );

    public static final RegistryObject<@NotNull DataComponentType<Integer>> XP_TARGET_LEVEL = register(
            "xp_target_level", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT)
    );

    public static final RegistryObject<@NotNull DataComponentType<Boolean>> XP_NET_KEEP_MODE = register(
            "xp_net_keep_mode", builder -> builder
                    .persistent(Codec.BOOL)
                    .networkSynchronized(ByteBufCodecs.BOOL)
    );

    private static <T> RegistryObject<@NotNull DataComponentType<T>> register(String name, UnaryOperator<DataComponentType.Builder<T>> builder)
    {
        return DATA_COMPONENTS.register(name, () -> builder.apply(DataComponentType.builder()).build());
    }


    public static void register(BusGroup eventBus)
    {
        DATA_COMPONENTS.register(eventBus);
    }
}

package com.wintercogs.beyonddimensions.api.capability.helper;

import org.jetbrains.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.Capability;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.util.CapCtx;
import com.wintercogs.beyonddimensions.api.util.CommonHandler;
import com.wintercogs.beyonddimensions.api.util.USHandler;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/***
 * Lists all available capabilities for dynamically registering capabilities on dimensional blocks
 * <p>
 * Registering in BlockCapabilityMap and ItemCapabilityMap tells Beyond Dimensions that it can work with the capability, and that other mods can use its Network Interfaces and Dimensional Network Pathways through it
 * <p>
 * Also register USHandlerMap and CommonHandlerMap to wrap UnifiedStorage and StackTypedHandler in interfaces for dynamic block capabilities
 * <p>
 * USHandlerMap is for UnifiedStorage, an unordered container. Write all wrappers on that basis
 * <p>
 * CommonHandlerMap is for StackTypedHandler, an ordered container like a chest. Write wrappers on that basis
 */
public class CapabilityHelper
{
    // Maintain type safety

    /**
     * Storage type -> block capability
     */
    public static final Map<Identifier, Capability<?>> BlockCapabilityMap = new HashMap<>();

    /**
     * Storage type -> item capability
     */
    public static final Map<Identifier, Capability<?>> ItemCapabilityMap = new HashMap<>();

    /**
     * Storage type -> typed wrapper
     */
    public static final Map<Identifier, USHandler> USHandlerMap = new HashMap<>();

    /**
     * Storage type -> typed wrapper
     */
    public static final Map<Identifier, CommonHandler> CommonHandlerMap = new HashMap<>();

    /**
     * Capability provided by the block on this side, or null if absent
     */
    public static <T> @Nullable T find(Level level, BlockPos pos, Capability<T> capability, @Nullable Direction side)
    {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity == null ? null : blockEntity.getCapability(capability, side).orElse(null);
    }

    /**
     * Storage type corresponding to this capability, or null if unregistered
     */
    public static @Nullable Identifier typeOf(Capability<?> capability)
    {
        for (Map.Entry<Identifier, Capability<?>> entry : BlockCapabilityMap.entrySet())
            if (entry.getValue() == capability)
                return entry.getKey();
        return null;
    }

    public static <T> void registerUSHandler(IStackKey<?> type, Function<UnifiedStorage, T> handler)
    {
        if (USHandlerMap.containsKey(type.getTypeId()))
            throw new RuntimeException("A unified storage handler is already registered for type: " + type.getTypeId());
        USHandlerMap.put(type.getTypeId(), USHandler.contextless(handler));
    }

    public static <T> void registerUSHandler(IStackKey<?> type, BiFunction<UnifiedStorage, CapCtx, T> handler)
    {
        if (USHandlerMap.containsKey(type.getTypeId()))
            throw new RuntimeException("A unified storage handler is already registered for type: " + type.getTypeId());
        USHandlerMap.put(type.getTypeId(), USHandler.contextual(handler));
    }

    public static <T> void registerStackTypedHandler(IStackKey<?> type, Function<StackHandler, T> handler)
    {
        if (CommonHandlerMap.containsKey(type.getTypeId()))
            throw new RuntimeException("A stack handler is already registered for type: " + type.getTypeId());
        CommonHandlerMap.put(type.getTypeId(), CommonHandler.contextless(handler));
    }

    public static <T> void registerStackTypedHandler(IStackKey<?> type, BiFunction<StackHandler, CapCtx, T> handler)
    {
        if (CommonHandlerMap.containsKey(type.getTypeId()))
            throw new RuntimeException("A stack handler is already registered for type: " + type.getTypeId());
        CommonHandlerMap.put(type.getTypeId(), CommonHandler.contextual(handler));
    }

}

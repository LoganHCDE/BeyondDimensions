package com.wintercogs.beyonddimensions.api.capability.helper;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.StackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.util.CapCtx;
import com.wintercogs.beyonddimensions.api.util.CommonHandler;
import com.wintercogs.beyonddimensions.api.util.USHandler;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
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
    public static final Map<Identifier, BlockApiLookup<?, Direction>> BlockCapabilityMap = new HashMap<>();

    /**
     * Storage type -> item capability
     */
    public static final Map<Identifier, ItemApiLookup<?, ContainerItemContext>> ItemCapabilityMap = new HashMap<>();

    /**
     * Storage type -> typed wrapper
     */
    public static final Map<Identifier, USHandler> USHandlerMap = new HashMap<>();

    /**
     * Storage type -> typed wrapper
     */
    public static final Map<Identifier, CommonHandler> CommonHandlerMap = new HashMap<>();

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

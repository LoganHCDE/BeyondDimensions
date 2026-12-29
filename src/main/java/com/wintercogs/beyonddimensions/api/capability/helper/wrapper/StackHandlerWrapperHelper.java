package com.wintercogs.beyonddimensions.api.capability.helper.wrapper;

import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * stackWrappers wraps external interfaces of different types as IStackHandlerWrapper so Beyond Dimensions can treat external containers uniformly and interact with other mods more easily
 */
public class StackHandlerWrapperHelper
{
    // Resource type -> wrapper
    public static final Map<Identifier, Function<?, IStackHandlerWrapper<?>>> stackWrappers = new HashMap<>();
}

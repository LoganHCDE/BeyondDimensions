package com.wintercogs.beyonddimensions.api.util;

import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;
import java.util.function.Function;

@FunctionalInterface
public interface USHandler
{
    Object apply(UnifiedStorage us, @Nullable CapCtx ctx);

    // Whether this is the context-aware version
    default boolean isContextual()
    {
        return true;
    }

    // Construct the context-aware version
    static USHandler contextual(BiFunction<UnifiedStorage, CapCtx, ?> f)
    {
        return (us, ctx) -> f.apply(us, ctx);
    }

    // Version without context
    static USHandler contextless(Function<UnifiedStorage, ?> f)
    {
        return new USHandler()
        {
            @Override
            public Object apply(UnifiedStorage us, CapCtx ctx)
            {
                return f.apply(us);
            }

            @Override
            public boolean isContextual()
            {
                return false;
            }
        };
    }
}

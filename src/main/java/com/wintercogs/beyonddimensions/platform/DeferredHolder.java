package com.wintercogs.beyonddimensions.platform;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Content registered later; accessing it before registration throws an error.
 */
public class DeferredHolder<R, T extends R> implements Supplier<T>
{
    private final Identifier id;
    private T value;
    private Holder<R> holder;

    DeferredHolder(Identifier id)
    {
        this.id = id;
    }

    final void register(Registry<R> registry, T value)
    {
        holder = Registry.registerForHolder(registry, ResourceKey.create(registry.key(), id), value);
        this.value = value;
    }

    @Override
    public final T get()
    {
        return Objects.requireNonNull(value, () -> id + " is not registered yet");
    }

    /**
     * Holder in the registry
     */
    public final Holder<R> holder()
    {
        return Objects.requireNonNull(holder, () -> id + " is not registered yet");
    }

    public final Identifier getId()
    {
        return id;
    }
}

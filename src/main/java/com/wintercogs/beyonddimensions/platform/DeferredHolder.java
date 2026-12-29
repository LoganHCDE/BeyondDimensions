package com.wintercogs.beyonddimensions.platform;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * 稍后注册的内容；注册之前取值会报错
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
     * 注册表里的持有者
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

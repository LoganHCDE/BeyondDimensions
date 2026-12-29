package com.wintercogs.beyonddimensions.platform;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Collect registry content first, then register it together on {@link #register()}. Content can be declared in static fields and references resolved in registry registration order.
 */
public class DeferredRegister<R>
{
    private final ResourceKey<? extends Registry<R>> registryKey;
    private final String namespace;
    private final List<DeferredHolder<R, ? extends R>> entries = new ArrayList<>();
    private final List<Runnable> pending = new ArrayList<>();
    private final Map<Identifier, Identifier> aliases = new LinkedHashMap<>();

    private DeferredRegister(ResourceKey<? extends Registry<R>> registryKey, String namespace)
    {
        this.registryKey = registryKey;
        this.namespace = namespace;
    }

    public static <R> DeferredRegister<R> create(ResourceKey<? extends Registry<R>> registryKey, String namespace)
    {
        return new DeferredRegister<>(registryKey, namespace);
    }

    public static Blocks createBlocks(String namespace)
    {
        return new Blocks(namespace);
    }

    public static Items createItems(String namespace)
    {
        return new Items(namespace);
    }

    public <T extends R> DeferredHolder<R, T> register(String name, Supplier<? extends T> factory)
    {
        return register(name, id -> factory.get());
    }

    public <T extends R> DeferredHolder<R, T> register(String name, Function<Identifier, ? extends T> factory)
    {
        return add(new DeferredHolder<>(id(name)), factory);
    }

    protected final <T extends R, H extends DeferredHolder<R, T>> H add(H holder, Function<Identifier, ? extends T> factory)
    {
        entries.add(holder);
        pending.add(() -> holder.register(registry(), factory.apply(holder.getId())));
        return holder;
    }

    protected final Identifier id(String name)
    {
        return Identifier.fromNamespaceAndPath(namespace, name);
    }

    protected final <T> ResourceKey<T> key(ResourceKey<? extends Registry<T>> registry, Identifier id)
    {
        return ResourceKey.create(registry, id);
    }

    /**
     * Read from in old saves as to.
     */
    public void addAlias(Identifier from, Identifier to)
    {
        aliases.put(from, to);
    }

    public Collection<DeferredHolder<R, ? extends R>> getEntries()
    {
        return Collections.unmodifiableList(entries);
    }

    @SuppressWarnings("unchecked")
    private Registry<R> registry()
    {
        return (Registry<R>) Objects.requireNonNull(BuiltInRegistries.REGISTRY.getValue(registryKey.identifier()));
    }

    public void register()
    {
        pending.forEach(Runnable::run);
        pending.clear();
        // Register the content aliases point to first.
        aliases.forEach(registry()::addAlias);
    }

    public static final class Blocks extends DeferredRegister<Block>
    {
        private Blocks(String namespace)
        {
            super(Registries.BLOCK, namespace);
        }

        public <T extends Block> DeferredBlock<T> registerBlock(String name, Function<BlockBehaviour.Properties, ? extends T> factory,
                                                                Supplier<BlockBehaviour.Properties> properties)
        {
            return add(new DeferredBlock<>(id(name)), id -> factory.apply(properties.get().setId(key(Registries.BLOCK, id))));
        }
    }

    public static final class Items extends DeferredRegister<Item>
    {
        private Items(String namespace)
        {
            super(Registries.ITEM, namespace);
        }

        public <T extends Item> DeferredItem<T> registerItem(String name, Function<Item.Properties, ? extends T> factory)
        {
            return add(new DeferredItem<>(id(name)), id -> factory.apply(new Item.Properties().setId(key(Registries.ITEM, id))));
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(String name, Supplier<? extends Block> block)
        {
            return registerItem(name, properties -> new BlockItem(block.get(), properties.useBlockDescriptionPrefix()));
        }
    }
}

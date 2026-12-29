package com.wintercogs.beyonddimensions.api.storage.key.impl;

import com.wintercogs.beyonddimensions.api.longtype.LongType;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

public abstract class LongStackKey<T extends LongType<T>> implements IStackKey<T>
{
    private static final long CUSTOM_MAX_STACK_SIZE = Long.MAX_VALUE; // Custom stack size

    public abstract Identifier getTypeID();

    protected T stack;

    protected int hashCodeCache = 0; // Cached hash code

    @Override
    public Identifier getTypeId()
    {
        return getTypeID();
    }

    @Override
    public T getReadOnlyStack()
    {
        this.stack.setStackCount(1);
        return this.stack;
    }

    @Override
    public @NotNull T getRenderStack()
    {
        this.stack.setStackCount(1);
        return this.stack;
    }

    @Override
    public Class<T> getStackClass()
    {
        return (Class<T>) stack.getClass();
    }

    @Override
    public Class<?> getSourceClass()
    {
        return stack.getClass();
    }

    /**
     * Cannot be an empty key
     */
    @Override
    public boolean isEmpty()
    {
        return false;
    }

    @Override
    public T copyStack()
    {
        return copyStackWithCount(1L);
    }

    @Override
    public T copyStackWithCount(long count)
    {
        return (T) stack.copyWithAmount(count);
    }

    @Override
    public long getVanillaMaxStackSize()
    {
        return Long.MAX_VALUE; // Determines the maximum amount per operation in the interface block
    }

    @Override
    public long getCustomMaxStackSize()
    {
        return CUSTOM_MAX_STACK_SIZE;
    }

    @Override
    public boolean isSame(IStackKey<?> other)
    {
        return other != null && Objects.equals(other.getTypeId(), this.getTypeId());
    }

    /**
     * Numeric resources of the same type fuzzy-match each other
     */
    @Override
    public Object fuzzyGroup()
    {
        return getTypeId();
    }

    @Override
    public boolean isSameTypeSameComponents(IStackKey<?> other)
    {
        // LongType Key has no components, so semantics match isSame
        return isSame(other);
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o) return true;
        if (!(o instanceof IStackKey<?> k)) return false;
        return Objects.equals(k.getTypeId(), this.getTypeId());
    }

    @Override
    public int hashCode()
    {
        // Generate hash code from item type and components
        if (hashCodeCache == 0)
        {
            hashCodeCache = 31 + Objects.hashCode(getTypeId());
        }
        return hashCodeCache;
    }
}

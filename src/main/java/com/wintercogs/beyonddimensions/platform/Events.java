package com.wintercogs.beyonddimensions.platform;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

import java.util.function.Consumer;

/**
 * This mod's events: listeners receive the same event object in registration order.
 */
public final class Events
{
    private Events()
    {
    }

    @SuppressWarnings("unchecked")
    public static <T> Event<Consumer<T>> create()
    {
        return EventFactory.createArrayBacked(Consumer.class, listeners -> event -> {
            for (Consumer<T> listener : listeners)
                listener.accept(event);
        });
    }
}

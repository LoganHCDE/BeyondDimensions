package com.wintercogs.beyonddimensions.platform;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

import java.util.function.Consumer;

/**
 * 本模组自己的事件：监听者按注册顺序收到同一个事件对象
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

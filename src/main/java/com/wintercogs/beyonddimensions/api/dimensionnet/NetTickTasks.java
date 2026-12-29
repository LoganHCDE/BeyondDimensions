package com.wintercogs.beyonddimensions.api.dimensionnet;

import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Dimensional network tick tasks run once per loaded network in registration order at the start of each server tick; deleted and temporary networks are skipped.
 * Addons register during mod construction without subscribing to tick events or iterating over networks:
 * <pre>{@code
 * NetTickTasks.register(Identifier.fromNamespaceAndPath("myaddon", "upkeep"), net -> {
 *     Upkeep upkeep = net.getOrCreateData(UPKEEP.get());
 *     upkeep.tick(net);
 * });
 * }</pre>
 * Tasks run on the server thread; exceptions propagate as they do in tick events
 */
public final class NetTickTasks
{
    @FunctionalInterface
    public interface Task
    {
        void tick(DimensionsNet net);
    }

    private static final Map<Identifier, Task> TASKS = new LinkedHashMap<>();

    // Snapshot read each tick by the server thread, replaced on registration or removal
    private static volatile Task[] running = new Task[0];

    private NetTickTasks()
    {
    }

    /**
     * @throws IllegalStateException id is already registered
     */
    public static synchronized void register(Identifier id, Task task)
    {
        Objects.requireNonNull(id);
        Objects.requireNonNull(task);
        if (TASKS.containsKey(id))
            throw new IllegalStateException("Network tick task " + id + " is already registered");
        TASKS.put(id, task);
        running = TASKS.values().toArray(Task[]::new);
    }

    /**
     * @return whether this task exists
     */
    public static synchronized boolean remove(Identifier id)
    {
        if (TASKS.remove(id) == null)
            return false;
        running = TASKS.values().toArray(Task[]::new);
        return true;
    }

    /**
     * Registered tasks in execution order
     */
    public static synchronized List<Identifier> ids()
    {
        return List.copyOf(TASKS.keySet());
    }

    static void run(DimensionsNet net)
    {
        for (Task task : running)
            task.tick(net);
    }
}

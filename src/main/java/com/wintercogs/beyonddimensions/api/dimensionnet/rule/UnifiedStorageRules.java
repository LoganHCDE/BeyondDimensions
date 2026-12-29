package com.wintercogs.beyonddimensions.api.dimensionnet.rule;

import com.mojang.logging.LogUtils;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.*;
import java.util.function.Predicate;

/**
 * Insertion and extraction rules for dimensional network unified storage.
 * <p>
 * When resources enter or leave the network, find the first matching rule that provides a plan, in table order. Resources added or deducted by the plan go through rules again,
 * but each rule applies at most once per conversion chain. Rules treat screen, automation and other mod operations alike.
 * <p>
 * Insertion and extraction have separate tables; ids are unique within each
 */
public final class UnifiedStorageRules
{
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Position of a new rule in the table
     */
    public sealed interface Placement
    {
    }

    private record First() implements Placement
    {
    }

    private record Last() implements Placement
    {
    }

    private record Before(Identifier id) implements Placement
    {
    }

    private record After(Identifier id) implements Placement
    {
    }

    public static Placement first()
    {
        return new First();
    }

    public static Placement last()
    {
        return new Last();
    }

    public static Placement before(Identifier id)
    {
        return new Before(Objects.requireNonNull(id));
    }

    public static Placement after(Identifier id)
    {
        return new After(Objects.requireNonNull(id));
    }

    private static final class Registration<R>
    {
        final Identifier id;
        final @Nullable IStackKey<?> key;
        final @Nullable Predicate<IStackKey<?>> matcher;
        final R rule;
        volatile boolean reported;

        Registration(Identifier id, @Nullable IStackKey<?> key, @Nullable Predicate<IStackKey<?>> matcher, R rule)
        {
            this.id = Objects.requireNonNull(id);
            this.key = key;
            this.matcher = matcher;
            this.rule = Objects.requireNonNull(rule);
        }
    }

    /**
     * A rule in the table
     */
    public static final class Entry<R>
    {
        private final Registration<R> registration;
        private final int order;

        private Entry(Registration<R> registration, int order)
        {
            this.registration = registration;
            this.order = order;
        }

        public Identifier id()
        {
            return registration.id;
        }

        public R rule()
        {
            return registration.rule;
        }

        private boolean matches(IStackKey<?> key)
        {
            try
            {
                return registration.matcher.test(key);
            }
            catch (RuntimeException failure)
            {
                report("matching " + key, failure);
                return false;
            }
        }

        /**
         * Log rule errors only the first time for each rule
         */
        public void report(String stage, Throwable failure)
        {
            if (registration.reported)
                return;
            registration.reported = true;
            LOGGER.error("Storage rule {} failed while {}; later failures of this rule are not logged", registration.id, stage, failure);
        }
    }

    /**
     * Rule table snapshot: exact resource matches are grouped by resource; other rules are tested individually
     */
    public static final class Table<R>
    {
        private final List<Entry<R>> conditional = new ArrayList<>();
        private final Map<IStackKey<?>, List<Entry<R>>> exact = new HashMap<>();

        private Table(List<Registration<R>> registrations)
        {
            for (int i = 0; i < registrations.size(); i++)
            {
                Registration<R> registration = registrations.get(i);
                Entry<R> entry = new Entry<>(registration, i);
                if (registration.key != null)
                    exact.computeIfAbsent(registration.key, key -> new ArrayList<>()).add(entry);
                else
                    conditional.add(entry);
            }
        }

        /**
         * First rule matching key after previous; start at the beginning if previous is null
         */
        public @Nullable Entry<R> next(IStackKey<?> key, @Nullable Entry<R> previous)
        {
            int after = previous == null ? -1 : previous.order;
            Entry<R> found = null;
            List<Entry<R>> byKey = exact.isEmpty() ? null : exact.get(key);
            if (byKey != null)
            {
                for (Entry<R> entry : byKey)
                {
                    if (entry.order > after)
                    {
                        found = entry;
                        break;
                    }
                }
            }
            for (int i = 0; i < conditional.size(); i++)
            {
                Entry<R> entry = conditional.get(i);
                if (entry.order <= after)
                    continue;
                if (found != null && entry.order > found.order)
                    break;
                if (entry.matches(key))
                    return entry;
            }
            return found;
        }
    }

    private static final class Rules<R>
    {
        private final String kind;
        // Storage is read on the server thread; registration may come from mod loading or script reload threads, so replace the table on each change
        private volatile List<Registration<R>> registrations = List.of();
        private volatile Table<R> table = new Table<>(List.of());

        Rules(String kind)
        {
            this.kind = kind;
        }

        synchronized void register(Registration<R> registration, Placement placement)
        {
            Objects.requireNonNull(placement);
            List<Registration<R>> next = new ArrayList<>(registrations);
            if (indexOf(next, registration.id) >= 0)
                throw new IllegalStateException("Storage " + kind + " rule " + registration.id + " is already registered");
            int index = switch (placement)
            {
                case First first -> 0;
                case Last last -> next.size();
                case Before before -> require(next, registration.id, before.id(), "before");
                case After after -> require(next, registration.id, after.id(), "after") + 1;
            };
            next.add(index, registration);
            update(next);
        }

        synchronized boolean remove(Identifier id)
        {
            List<Registration<R>> next = new ArrayList<>(registrations);
            int index = indexOf(next, id);
            if (index < 0)
                return false;
            next.remove(index);
            update(next);
            return true;
        }

        private void update(List<Registration<R>> next)
        {
            registrations = List.copyOf(next);
            table = new Table<>(registrations);
        }

        private int require(List<Registration<R>> list, Identifier id, Identifier anchor, String relation)
        {
            int index = indexOf(list, anchor);
            if (index < 0)
                throw new IllegalStateException("Cannot register storage " + kind + " rule " + id + " " + relation + " " + anchor
                        + ": no such rule is registered. Registered, in order: " + ids());
            return index;
        }

        private static int indexOf(List<? extends Registration<?>> list, Identifier id)
        {
            for (int i = 0; i < list.size(); i++)
                if (list.get(i).id.equals(id)) return i;
            return -1;
        }

        List<Identifier> ids()
        {
            return registrations.stream().map(registration -> registration.id).toList();
        }
    }

    private static final Rules<InsertRule> INSERT = new Rules<>("insert");
    private static final Rules<ExtractRule> EXTRACT = new Rules<>("extract");

    private UnifiedStorageRules()
    {
    }

    /**
     * Register an insertion rule for key only at the end of the table
     */
    public static void insert(Identifier id, IStackKey<?> key, InsertRule rule)
    {
        insert(id, key, rule, last());
    }

    /**
     * Register an insertion rule for key only.
     *
     * @throws IllegalStateException id is already registered, or the rule referenced by {@code placement} does not exist
     */
    public static void insert(Identifier id, IStackKey<?> key, InsertRule rule, Placement placement)
    {
        INSERT.register(new Registration<>(id, Objects.requireNonNull(key), null, rule), placement);
    }

    /**
     * Register a predicate-matching insertion rule at the end of the table
     */
    public static void insertMatching(Identifier id, Predicate<IStackKey<?>> matcher, InsertRule rule)
    {
        insertMatching(id, matcher, rule, last());
    }

    /**
     * Register a predicate-matching insertion rule. The predicate runs on every insertion and should be cheap
     *
     * @throws IllegalStateException id is already registered, or the rule referenced by {@code placement} does not exist
     */
    public static void insertMatching(Identifier id, Predicate<IStackKey<?>> matcher, InsertRule rule, Placement placement)
    {
        INSERT.register(new Registration<>(id, null, Objects.requireNonNull(matcher), rule), placement);
    }

    /**
     * Remove an insertion rule and return whether it existed
     */
    public static boolean removeInsert(Identifier id)
    {
        return INSERT.remove(id);
    }

    /**
     * Register an extraction rule for key only at the end of the table
     */
    public static void extract(Identifier id, IStackKey<?> key, ExtractRule rule)
    {
        extract(id, key, rule, last());
    }

    /**
     * Register an extraction rule for key only.
     *
     * @throws IllegalStateException id is already registered, or the rule referenced by {@code placement} does not exist
     */
    public static void extract(Identifier id, IStackKey<?> key, ExtractRule rule, Placement placement)
    {
        EXTRACT.register(new Registration<>(id, Objects.requireNonNull(key), null, rule), placement);
    }

    /**
     * Register a predicate-matching extraction rule at the end of the table
     */
    public static void extractMatching(Identifier id, Predicate<IStackKey<?>> matcher, ExtractRule rule)
    {
        extractMatching(id, matcher, rule, last());
    }

    /**
     * Register a predicate-matching extraction rule. The predicate runs on every extraction and should be cheap
     *
     * @throws IllegalStateException id is already registered, or the rule referenced by {@code placement} does not exist
     */
    public static void extractMatching(Identifier id, Predicate<IStackKey<?>> matcher, ExtractRule rule, Placement placement)
    {
        EXTRACT.register(new Registration<>(id, null, Objects.requireNonNull(matcher), rule), placement);
    }

    /**
     * Remove an extraction rule and return whether it existed
     */
    public static boolean removeExtract(Identifier id)
    {
        return EXTRACT.remove(id);
    }

    /**
     * Current insertion rule ids in lookup order
     */
    public static List<Identifier> insertIds()
    {
        return INSERT.ids();
    }

    /**
     * Current extraction rule ids in lookup order
     */
    public static List<Identifier> extractIds()
    {
        return EXTRACT.ids();
    }

    /**
     * Current insertion rule table
     */
    public static Table<InsertRule> insertTable()
    {
        return INSERT.table;
    }

    /**
     * Current extraction rule table
     */
    public static Table<ExtractRule> extractTable()
    {
        return EXTRACT.table;
    }
}

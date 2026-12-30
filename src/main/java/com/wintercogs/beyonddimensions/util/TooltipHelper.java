package com.wintercogs.beyonddimensions.util;

import com.wintercogs.beyonddimensions.BeyondDimensions;
import com.wintercogs.beyonddimensions.api.ids.BDConstants;
import com.wintercogs.beyonddimensions.api.storage.handler.impl.AbstractUnorderedStackHandler;
import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Resource tooltip cache for search (client only). The entire cache enters a new generation when the world, player or language changes or resources reload.
 */
@EventBusSubscriber(modid = BDConstants.MODID, value = Dist.CLIENT)
public final class TooltipHelper
{
    public static final int MAX_CACHED = 2048;
    public static final int MAX_PENDING = 256;
    private static final int PREFETCH_PER_TICK = 5;

    private record Key(IStackKey<?> resource, long amount, boolean advanced)
    {
    }

    private static final AtomicLong REQUESTED_EPOCH = new AtomicLong();
    private static final LinkedHashMap<Key, List<Component>> CACHE = new LinkedHashMap<>(256, 0.75f, true);
    private static final LinkedHashMap<Key, KeyAmount> PENDING = new LinkedHashMap<>();
    private static long observedEpoch = -1;
    private static int observedTags;
    private static WeakReference<Level> world = new WeakReference<>(null);
    private static WeakReference<Player> player = new WeakReference<>(null);
    private static Language language;

    private TooltipHelper()
    {
    }

    private static void ensureContext()
    {
        Minecraft mc = Minecraft.getInstance();
        Language currentLanguage = Language.getInstance();
        int tags = AbstractUnorderedStackHandler.tagGeneration();
        if (observedEpoch == REQUESTED_EPOCH.get() && tags == observedTags
                && world.get() == mc.level && player.get() == mc.player && language == currentLanguage)
            return;
        CACHE.clear();
        PENDING.clear();
        world = new WeakReference<>(mc.level);
        player = new WeakReference<>(mc.player);
        language = currentLanguage;
        observedTags = tags;
        observedEpoch = REQUESTED_EPOCH.incrementAndGet();
    }

    /**
     * Current cache generation; a change means previously obtained tooltip text is invalid
     */
    public static long epoch()
    {
        ensureContext();
        return observedEpoch;
    }

    // Higher priority than default NORMAL so prewarming runs before mods such as GuideME reset per-tick hover state
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onClientTick(ClientTickEvent.Post event)
    {
        ensureContext();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null)
            return;
        for (int count = 0; count < PREFETCH_PER_TICK && !PENDING.isEmpty(); count++)
        {
            Iterator<Map.Entry<Key, KeyAmount>> iterator = PENDING.entrySet().iterator();
            Map.Entry<Key, KeyAmount> next = iterator.next();
            iterator.remove();
            TooltipFlag flag = next.getKey().advanced() ? TooltipFlag.Default.ADVANCED : TooltipFlag.Default.NORMAL;
            getTooltipLines(next.getValue(), Item.TooltipContext.of(mc.level), mc.player, flag);
        }
    }

    public static List<Component> getTooltipLines(KeyAmount stack, Item.TooltipContext context, @Nullable Player currentPlayer, TooltipFlag flag)
    {
        ensureContext();
        Key key = new Key(stack.key(), stack.amount(), flag.isAdvanced());
        PENDING.remove(key);
        List<Component> cached = CACHE.get(key);
        if (cached != null)
            return cached;

        List<Component> result;
        try
        {
            result = List.copyOf(stack.key().getRender().getTooltipLines(stack.key(), stack.amount(), context, currentPlayer, flag));
        }
        catch (RuntimeException failure)
        {
            BeyondDimensions.LOGGER.warn("Could not load tooltip for resource type {}", stack.key().getTypeId(), failure);
            result = List.of();
        }
        CACHE.put(key, result);
        while (CACHE.size() > MAX_CACHED)
        {
            removeOldest(CACHE);
        }
        return result;
    }

    /**
     * Prefetch tooltips for these resources. Search matches a single amount; discard the oldest request when the queue is full.
     */
    public static void readAsCache(List<KeyAmount> stacks, @Nullable Player currentPlayer, TooltipFlag flag)
    {
        ensureContext();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player != currentPlayer)
            return;
        for (KeyAmount stack : stacks)
        {
            if (stack.isEmpty())
                continue;
            Key key = new Key(stack.key(), 1, flag.isAdvanced());
            if (CACHE.containsKey(key))
                continue;
            PENDING.putIfAbsent(key, new KeyAmount(stack.key(), 1));
            while (PENDING.size() > MAX_PENDING)
            {
                removeOldest(PENDING);
            }
        }
    }

    public static void clearCache()
    {
        REQUESTED_EPOCH.incrementAndGet();
        if (Minecraft.getInstance().isSameThread())
            ensureContext();
    }

    private static void removeOldest(LinkedHashMap<Key, ?> map)
    {
        Iterator<Key> oldest = map.keySet().iterator();
        oldest.next();
        oldest.remove();
    }

    @EventBusSubscriber(modid = BDConstants.MODID, value = Dist.CLIENT)
    public static final class Reloads
    {
        @SubscribeEvent
        public static void register(AddClientReloadListenersEvent event)
        {
            event.addListener(Identifier.fromNamespaceAndPath(BDConstants.MODID, "tooltip_cache"), (ResourceManagerReloadListener) manager -> REQUESTED_EPOCH.incrementAndGet());
        }
    }
}



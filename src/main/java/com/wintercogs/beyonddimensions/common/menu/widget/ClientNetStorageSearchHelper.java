package com.wintercogs.beyonddimensions.common.menu.widget;

import com.wintercogs.beyonddimensions.api.storage.key.IStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.KeyAmount;
import com.wintercogs.beyonddimensions.api.storage.key.impl.FluidStackKey;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import com.wintercogs.beyonddimensions.util.TinyPinyinUtils;
import com.wintercogs.beyonddimensions.util.TooltipHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Search methods and fields dedicated to ClientNetStorage.
 * <p>
 * The search box and category tabs share syntax: {@link Query} is a parsed query, and derived data is cached per resource and shared by all queries.
 */
public class ClientNetStorageSearchHelper
{
    /**
     * A parsed query. Space-separated terms are combined with AND; | separates alternatives combined with OR.
     */
    public static final class Query
    {
        public static final Query EMPTY = new Query("", List.of());

        private final String text;
        // Each term contains parts separated by |
        private final List<List<Part>> terms;
        // Match results for this query and each resource are invalidated when derived caches are cleared
        private final Map<IStackKey<?>, Boolean> matchCache = new HashMap<>();
        private long generation = -1;

        private Query(String text, List<List<Part>> terms)
        {
            this.text = text;
            this.terms = terms;
        }

        public String text()
        {
            return text;
        }

        /**
         * No conditions: show everything when the search box is empty
         */
        public boolean isEmpty()
        {
            return terms.isEmpty();
        }

        public static Query parse(@NotNull String text)
        {
            Objects.requireNonNull(text, "searchText cannot be null");
            if (text.isBlank())
                return text.isEmpty() ? EMPTY : new Query(text, List.of());
            List<List<Part>> terms = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            // Positions escaped by backslashes in current: these characters are not treated as |, - or prefixes
            BitSet escaped = new BitSet();
            boolean inQuotes = false;
            boolean escaping = false;

            for (int i = 0; i < text.length(); i++)
            {
                char c = text.charAt(i);

                // If the previous character was a backslash, add the current character literally
                if (escaping)
                {
                    escaped.set(current.length());
                    current.append(c);
                    escaping = false;
                    continue;
                }

                // A backslash escapes the next character
                if (c == '\\')
                {
                    escaping = true;
                    continue;
                }

                // An unescaped double quote toggles quote state; the quote itself is not included
                if (c == '"')
                {
                    inQuotes = !inQuotes;
                    continue;
                }

                // Whitespace separates terms only outside quotes
                if (Character.isWhitespace(c) && !inQuotes)
                {
                    addTerm(terms, current, escaped);
                    continue;
                }

                current.append(c);
            }

            // Preserve a lone trailing backslash
            if (escaping)
            {
                escaped.set(current.length());
                current.append('\\');
            }
            addTerm(terms, current, escaped);
            return new Query(text, List.copyOf(terms));
        }

        /** OR binds more tightly than spaces, so an alternative to the whole rule must appear in every term. */
        public static String addAlternative(String rule, String alternative)
        {
            StringBuilder result = new StringBuilder();
            boolean quoted = false;
            boolean trailingEscape = false;
            int start = 0;
            for (int i = 0; i < rule.length(); i++)
            {
                char c = rule.charAt(i);
                if (c == '\\')
                {
                    i++;
                    trailingEscape = i == rule.length();
                }
                else if (c == '"')
                    quoted = !quoted;
                else if (!quoted && Character.isWhitespace(c))
                {
                    if (i > start && !parse(rule.substring(start, i)).isEmpty())
                        result.append(rule, start, i).append('|').append(alternative);
                    result.append(c);
                    start = i + 1;
                }
            }
            if (parse(rule.substring(start)).isEmpty())
            {
                String expanded = result.toString();
                return expanded.isBlank() ? alternative : expanded;
            }
            result.append(rule, start, rule.length());
            if (trailingEscape)
                result.append('\\');
            if (quoted)
                result.append('"');
            return result.append('|').append(alternative).toString();
        }

        // Split current into parts at unescaped | characters as one term, then clear it
        private static void addTerm(List<List<Part>> terms, StringBuilder current, BitSet escaped)
        {
            if (current.isEmpty())
                return;
            List<Part> parts = new ArrayList<>();
            int start = 0;
            for (int i = 0; i <= current.length(); i++)
            {
                if (i < current.length() && (current.charAt(i) != '|' || escaped.get(i)))
                    continue;
                if (i > start)
                    parts.add(Part.of(current, escaped, start, i));
                start = i + 1;
            }
            // A | with nothing beside it has no effect
            if (!parts.isEmpty())
                terms.add(List.copyOf(parts));
            current.setLength(0);
            escaped.clear();
        }
    }

    /**
     * One | separated part: an optional - negates it, then @ / $ / # / * / ~ / % / & selects the match scope; no prefix matches names
     */
    private record Part(boolean negated, char prefix, String needle)
    {
        private static final char NAME = 0;
        private static final String PREFIXES = "@$#*~%&";

        static Part of(CharSequence text, BitSet escaped, int start, int end)
        {
            boolean negated = text.charAt(start) == '-' && !escaped.get(start);
            if (negated)
                start++;
            // For example, a lone "-" is treated as an empty search and has no filtering effect
            if (start == end)
                return new Part(false, NAME, "");
            char prefix = NAME;
            if (PREFIXES.indexOf(text.charAt(start)) >= 0 && !escaped.get(start))
                prefix = text.charAt(start++);
            return new Part(negated, prefix, text.subSequence(start, end).toString().toLowerCase(Locale.ENGLISH));
        }
    }

    private @NotNull Query query = Query.EMPTY;

    // Increment whenever derived caches are cleared so queries can discard their match results
    private long generation = 0;

    /**
     * The following caches do not depend on search conditions and are shared by all queries
     */
    private final Map<IStackKey<?>, String> nameCache = new HashMap<>();
    private final Map<IStackKey<?>, String> modidCache = new HashMap<>();
    private final Map<IStackKey<?>, List<String>> tooltipCache = new HashMap<>();
    private final Map<IStackKey<?>, List<String>> tagCache = new HashMap<>();
    private final Map<IStackKey<?>, String> sourceIdCache = new HashMap<>();
    private final Map<IStackKey<?>, String> typeIdCache = new HashMap<>();
    private final Map<IStackKey<?>, Integer> durabilityCache = new HashMap<>();
    private final Map<IStackKey<?>, List<String>> componentCache = new HashMap<>();

    /**
     * Set the search box query
     */
    public void loadTexts(@NotNull String text)
    {
        Objects.requireNonNull(text, "searchText cannot be null");
        if (!query.text().equals(text))
            query = Query.parse(text);
    }

    /**
     * Whether the resource matches the search box query
     */
    public boolean matches(@NotNull IStackKey<?> key)
    {
        return matches(query, key);
    }

    /**
     * Whether the resource matches the given query; a query with no conditions matches everything
     */
    public boolean matches(@NotNull Query query, @NotNull IStackKey<?> key)
    {
        Objects.requireNonNull(key, "key cannot be null");
        if (query.isEmpty())
            return true;
        if (query.generation != generation)
        {
            query.matchCache.clear();
            query.generation = generation;
        }
        Boolean cached = query.matchCache.get(key);
        if (cached != null)
            return cached;

        boolean result = true;
        // Combine terms with AND
        for (List<Part> term : query.terms)
        {
            if (!matchesTerm(new KeyAmount(key, 1), term))
            {
                result = false;
                break;
            }
        }
        query.matchCache.put(key, result);
        return result;
    }

    /**
     * A single term: combine | separated parts with OR
     */
    private boolean matchesTerm(@NotNull KeyAmount keyAmount, @NotNull List<Part> term)
    {
        for (Part part : term)
        {
            if (matchesPart(keyAmount, part))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Match one or branch: select the match scope by prefix, then apply negation
     */
    private boolean matchesPart(@NotNull KeyAmount keyAmount, @NotNull Part part)
    {
        String needle = part.needle();
        boolean matched = switch (part.prefix())
        {
            case '@' -> needle.isEmpty() || matchesModId(keyAmount, needle);
            case '$' -> needle.isEmpty() || matchesTooltip(keyAmount, needle);
            case '#' -> needle.isEmpty() || matchesTag(keyAmount, needle);
            case '*' -> needle.isEmpty() || matchesSourceId(keyAmount, needle);
            case '~' -> needle.isEmpty() || matchesTypeId(keyAmount, needle);
            case '%' -> matchesDurability(keyAmount.key(), needle);
            case '&' -> matchesComponents(keyAmount.key(), needle);
            default -> needle.isEmpty() || matchesName(keyAmount, needle);
        };

        return part.negated() ? !matched : matched;
    }

    private boolean matchesModId(@NotNull KeyAmount keyAmount, @NotNull String needle)
    {
        return checkTextMatches(getModId(keyAmount.key()), needle);
    }

    private boolean matchesTooltip(@NotNull KeyAmount keyAmount, @NotNull String needle)
    {
        for (String line : getTooltips(keyAmount))
        {
            if (checkTextMatches(line, needle))
            {
                return true;
            }
        }
        return false;
    }

    private boolean matchesTag(@NotNull KeyAmount keyAmount, @NotNull String needle)
    {
        for (String tag : getTags(keyAmount.key()))
        {
            if (checkTextMatches(tag, needle))
            {
                return true;
            }
        }
        return false;
    }

    private boolean matchesSourceId(@NotNull KeyAmount keyAmount, @NotNull String needle)
    {
        return checkTextMatches(getSourceId(keyAmount.key()), needle);
    }

    private boolean matchesTypeId(@NotNull KeyAmount keyAmount, @NotNull String needle)
    {
        return checkTextMatches(getTypeId(keyAmount.key()), needle);
    }

    private boolean matchesName(@NotNull KeyAmount keyAmount, @NotNull String needle)
    {
        return checkTextMatches(getName(keyAmount.key()), needle);
    }

    /**
     * Durability: % alone matches durable items; a comparison and remaining percentage may follow, such as %<50, %>=90 or %100 (new)
     */
    private boolean matchesDurability(@NotNull IStackKey<?> key, @NotNull String spec)
    {
        int percent = getDurability(key);
        if (percent < 0)
            return false;
        if (spec.isEmpty())
            return true;
        int digits = 0;
        while (digits < spec.length() && "<>=".indexOf(spec.charAt(digits)) >= 0)
            digits++;
        String operator = spec.substring(0, digits);
        int value;
        try
        {
            value = Integer.parseInt(spec.substring(digits));
        }
        catch (NumberFormatException e)
        {
            return false;
        }
        return switch (operator)
        {
            case "<" -> percent < value;
            case "<=" -> percent <= value;
            case ">" -> percent > value;
            case ">=" -> percent >= value;
            case "", "=" -> percent == value;
            default -> false;
        };
    }

    /**
     * Extra components: & alone matches components beyond vanilla defaults; following text matches their ID, such as &enchant
     */
    private boolean matchesComponents(@NotNull IStackKey<?> key, @NotNull String needle)
    {
        List<String> components = getComponents(key);
        if (components.isEmpty())
            return false;
        if (needle.isEmpty())
            return true;
        for (String component : components)
        {
            if (component.contains(needle))
                return true;
        }
        return false;
    }

    /**
     * Check whether the text matches the name
     */
    private boolean checkTextMatches(String srcText, String inputText)
    {
        // All call paths in this class already pass lowercase text, so no further processing is needed
        // Keep this commented out as a reminder
        // srcText = srcText.toLowerCase(Locale.ENGLISH);
        // inputText = inputText.toLowerCase(Locale.ENGLISH);

        boolean matchText = srcText.contains(inputText);

        boolean matchPinyin;

        if (!Minecraft.getInstance().options.languageCode.startsWith("zh"))
        {
            matchPinyin = false; // No matching by default outside Chinese locales
        }
//        else if (ModPresence.isLoaded(OtherModIds.JE_CHARACTERS))
//        {
//            matchPinyin = PinInMatches.contains(srcText, inputText);
//        }
        else
        {
            String allPinyin = TinyPinyinUtils.getAllPinyin(srcText, false).toLowerCase(Locale.ENGLISH);
            String firstPinyin = TinyPinyinUtils.getFirstPinYin(srcText).toLowerCase(Locale.ENGLISH);
            matchPinyin = allPinyin.contains(inputText) || firstPinyin.contains(inputText);
        }

        return matchText || matchPinyin;
    }

    private @NotNull String getName(@NotNull IStackKey<?> key)
    {
        return this.nameCache.computeIfAbsent(key,
                k -> k.getRender().getDisplayName(k).getString().toLowerCase(Locale.ENGLISH));
    }

    private @NotNull String getModId(@NotNull IStackKey<?> key)
    {
        return this.modidCache.computeIfAbsent(key,
                k -> k.getModId().toLowerCase(Locale.ENGLISH));
    }

    private @NotNull String getSourceId(@NotNull IStackKey<?> key)
    {
        return this.sourceIdCache.computeIfAbsent(key,
                k -> k.getSourceId().toString().toLowerCase(Locale.ENGLISH));
    }

    private @NotNull String getTypeId(@NotNull IStackKey<?> key)
    {
        return this.typeIdCache.computeIfAbsent(key,
                k -> k.getTypeId().toString().toLowerCase(Locale.ENGLISH));
    }

    private @NotNull List<String> getTags(@NotNull IStackKey<?> key)
    {
        return this.tagCache.computeIfAbsent(key,
                k -> k.getTags()
                        .map(tagKey -> tagKey.location().toString().toLowerCase(Locale.ENGLISH))
                        .toList());
    }

    // Remaining durability percentage (rounded down), or -1 if there is no durability
    private int getDurability(@NotNull IStackKey<?> key)
    {
        return this.durabilityCache.computeIfAbsent(key, k -> {
            if (!(k instanceof ItemStackKey item))
                return -1;
            ItemStack stack = item.getReadOnlyStack();
            int maxDamage = stack.getMaxDamage();
            if (!stack.isDamageableItem() || maxDamage <= 0)
                return -1;
            return (int) ((maxDamage - stack.getDamageValue()) * 100L / maxDamage);
        });
    }

    // IDs of components beyond vanilla defaults; empty when there are no extra components
    private @NotNull List<String> getComponents(@NotNull IStackKey<?> key)
    {
        return this.componentCache.computeIfAbsent(key, k -> {
            DataComponentPatch patch;
            if (k instanceof ItemStackKey item)
                patch = item.getReadOnlyStack().getComponentsPatch();
            else if (k instanceof FluidStackKey fluid)
                patch = fluid.getReadOnlyStack().getComponentsPatch();
            else
                return List.of();
            DataComponentPatch.SplitResult split = patch.split();
            return Stream.concat(split.added().keySet().stream(), split.removed().stream())
                    .map(type -> String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type)).toLowerCase(Locale.ENGLISH))
                    .toList();
        });
    }

    private @NotNull List<String> getTooltips(@NotNull KeyAmount keyAmount)
    {
        return this.tooltipCache.computeIfAbsent(keyAmount.key(), k -> {
            Minecraft mc = Minecraft.getInstance();
            Player player = mc.player;
            Objects.requireNonNull(player, "cannot run text matches when player is null");

            List<Component> tooltips = TooltipHelper.getTooltipLines(
                    keyAmount,
                    Item.TooltipContext.of(player.level()),
                    player,
                    mc.options.advancedItemTooltips ? TooltipFlag.Default.ADVANCED : TooltipFlag.Default.NORMAL
            );

            return tooltips.stream()
                    .filter(line -> !(line.getContents() instanceof TranslatableContents text
                            && text.getKey().startsWith("istack.beyonddimensions.storage_num.")))
                    .map(component -> component.getString().toLowerCase(Locale.ENGLISH))
                    .collect(Collectors.toList());
        });
    }

    /**
     * If the display name, tooltip or tag of some keys can change at runtime,
     * call this at an appropriate time to clear the caches.
     */
    public void clearDerivedCaches()
    {
        this.generation++;
        this.nameCache.clear();
        this.modidCache.clear();
        this.sourceIdCache.clear();
        this.typeIdCache.clear();
        this.tooltipCache.clear();
        this.tagCache.clear();
        this.durabilityCache.clear();
        this.componentCache.clear();
    }

    // Discard derived caches for a removed resource
    public void forget(IStackKey<?> key)
    {
        this.query.matchCache.remove(key);
        this.nameCache.remove(key);
        this.modidCache.remove(key);
        this.sourceIdCache.remove(key);
        this.typeIdCache.remove(key);
        this.tooltipCache.remove(key);
        this.tagCache.remove(key);
        this.durabilityCache.remove(key);
        this.componentCache.remove(key);
    }
}

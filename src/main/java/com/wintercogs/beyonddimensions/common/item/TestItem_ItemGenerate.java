package com.wintercogs.beyonddimensions.common.item;

import com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet;
import com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage;
import com.wintercogs.beyonddimensions.api.storage.key.impl.ItemStackKey;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;


/**
 * Add 100 distinct random items to the holder's network
 */
public class TestItem_ItemGenerate extends Item
{
    public TestItem_ItemGenerate(Properties properties)
    {
        super(properties);
    }


    @Override
    public InteractionResult use(Level level, Player player, InteractionHand usedHand)
    {
        if (!level.isClientSide())
        {
            DimensionsNet net = DimensionsNet.getPrimaryNetFromPlayer(player);
            if (net != null)
            {
                UnifiedStorage storage = net.getUnifiedStorage();
                // Get all non-air items from the registry.
                List<Item> allItems = BuiltInRegistries.ITEM.stream()
                        .filter(item -> item != Items.AIR)
                        .collect(Collectors.toList());

                // Create a random number generator.
                Random random = new Random();

                // Shuffle the item list for randomness.
                Collections.shuffle(allItems, random);

                // Generate 100 random item types.
                int count = Math.min(100, allItems.size());

                for (int i = 0; i < count; i++)
                {
                    Item item = allItems.get(i);
                    int amount = 100 + random.nextInt(201); // Generate a random amount between 100 and 300.

                    ItemStackKey stack = new ItemStackKey(new ItemStack(item, 1));

                    storage.insert(stack, amount, false);
                }
            }
        }


        return InteractionResult.SUCCESS;
    }
}

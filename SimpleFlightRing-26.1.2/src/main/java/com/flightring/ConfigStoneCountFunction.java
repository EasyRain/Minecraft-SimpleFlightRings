package com.flightring;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;

/**
 * {@code simpleflightring:config_stone_count}: sets a reforge stone stack's count to a random integer in
 * [{@code reforgeStoneMinCount}, {@code reforgeStoneMaxCount}] read live from {@link FlightRingLootConfig}.
 * Count &le; 0 removes the stack from the loot result (returning {@code ItemStack.EMPTY}).
 */
public final class ConfigStoneCountFunction implements LootItemFunction {

    public static final ConfigStoneCountFunction INSTANCE = new ConfigStoneCountFunction();
    public static final MapCodec<ConfigStoneCountFunction> CODEC = MapCodec.unit(INSTANCE);

    private ConfigStoneCountFunction() {
    }

    @Override
    public MapCodec<? extends LootItemFunction> codec() {
        return CODEC;
    }

    @Override
    public ItemStack apply(ItemStack stack, LootContext context) {
        int min = FlightRingLootConfig.REFORGE_STONE_MIN_COUNT.get();
        int max = FlightRingLootConfig.REFORGE_STONE_MAX_COUNT.get();
        if (max < min) {
            max = min;
        }
        RandomSource random = context.getRandom();
        int count = min == max ? min : min + random.nextInt(max - min + 1);
        if (count <= 0 || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        stack.setCount(count);
        return stack;
    }
}

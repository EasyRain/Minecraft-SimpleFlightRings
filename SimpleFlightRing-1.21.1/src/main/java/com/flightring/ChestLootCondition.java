package com.flightring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

/**
 * {@code simpleflightring:chest_loot}: matches chest/barrel loot tables ({@code chests/...}, excluding
 * vault/spawner reward tables), or with {@code require_diamond: true} only valuable chests (gold / diamond /
 * netherite materials and their equipment, see {@link LootTableRules}). Never matches block drops.
 */
public final class ChestLootCondition implements LootItemCondition {

    public static final MapCodec<ChestLootCondition> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("require_diamond", false).forGetter(condition -> condition.requireDiamond)
    ).apply(instance, ChestLootCondition::new));

    private final boolean requireDiamond;

    private ChestLootCondition(boolean requireDiamond) {
        this.requireDiamond = requireDiamond;
    }

    /** Whether this condition only accepts valuable chests (gold / diamond / netherite loot). */
    public boolean requireDiamond() {
        return requireDiamond;
    }

    @Override
    public LootItemConditionType getType() {
        return ModLootConditions.CHEST_LOOT.get();
    }

    @Override
    public boolean test(LootContext context) {
        return LootTableRules.matches(context, requireDiamond);
    }
}

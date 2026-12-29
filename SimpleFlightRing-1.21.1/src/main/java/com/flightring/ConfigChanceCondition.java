package com.flightring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

/**
 * {@code simpleflightring:config_chance}: a loot pool condition whose probability is read live from
 * {@link FlightRingServerConfig} (by {@code key}: {@code reforge_stone}, {@code directed_stone},
 * {@code ring_loot}), so editing the config screen changes chest drops without touching datapack JSONs.
 */
public final class ConfigChanceCondition implements LootItemCondition {

    public static final MapCodec<ConfigChanceCondition> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("key").forGetter(ConfigChanceCondition::key)
    ).apply(instance, ConfigChanceCondition::new));

    private final String key;

    public ConfigChanceCondition(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    @Override
    public LootItemConditionType getType() {
        return ModLootConditions.CONFIG_CHANCE.get();
    }

    @Override
    public boolean test(LootContext context) {
        double chance = FlightRingServerConfig.chanceForKey(key);
        if (chance <= 0.0D) {
            return false;
        }
        return chance >= 1.0D || context.getRandom().nextFloat() < chance;
    }
}

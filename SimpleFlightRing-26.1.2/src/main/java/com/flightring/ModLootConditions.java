package com.flightring;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Loot conditions added by this mod (see {@link ChestLootCondition}).
 * <p>
 * 26.x registers the {@code MapCodec} itself: {@code Registries.LOOT_CONDITION_TYPE} is a
 * {@code Registry<MapCodec<? extends LootItemCondition>>} and the old {@code LootItemConditionType} wrapper no
 * longer exists ({@code LootItemCondition#getType()} became {@code #codec()}). 1.21.1 keeps the wrapper, so
 * this class differs between the two versions on purpose.
 */
public final class ModLootConditions {

    public static final DeferredRegister<MapCodec<? extends LootItemCondition>> LOOT_CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, FlightRingMod.MODID);

    public static final DeferredHolder<MapCodec<? extends LootItemCondition>, MapCodec<ChestLootCondition>> CHEST_LOOT =
            LOOT_CONDITIONS.register("chest_loot", () -> ChestLootCondition.CODEC);

    public static final DeferredHolder<MapCodec<? extends LootItemCondition>, MapCodec<ConfigChanceCondition>> CONFIG_CHANCE =
            LOOT_CONDITIONS.register("config_chance", () -> ConfigChanceCondition.CODEC);

    private ModLootConditions() {
    }
}

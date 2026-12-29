package com.flightring;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Loot conditions added by this mod (see {@link ChestLootCondition}). */
public final class ModLootConditions {

    public static final DeferredRegister<LootItemConditionType> LOOT_CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, FlightRingMod.MODID);

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> CHEST_LOOT =
            LOOT_CONDITIONS.register("chest_loot", () -> new LootItemConditionType(ChestLootCondition.CODEC));

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> CONFIG_CHANCE =
            LOOT_CONDITIONS.register("config_chance", () -> new LootItemConditionType(ConfigChanceCondition.CODEC));

    private ModLootConditions() {
    }
}

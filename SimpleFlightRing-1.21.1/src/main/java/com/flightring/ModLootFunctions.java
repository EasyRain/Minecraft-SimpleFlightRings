package com.flightring;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Loot functions added by this mod. The affix chest loot uses {@link RollAffixFunction} to put a random
 * affix on the ring it drops.
 */
public class ModLootFunctions {

    public static final DeferredRegister<LootItemFunctionType<?>> LOOT_FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, FlightRingMod.MODID);

    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<RollAffixFunction>> ROLL_AFFIX =
            LOOT_FUNCTIONS.register("roll_affix", () -> new LootItemFunctionType<>(RollAffixFunction.CODEC));

    /** Hands out this world's single directed reforge stone (see {@link DirectedStoneFunction}). */
    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<DirectedStoneFunction>> DIRECTED_STONE =
            LOOT_FUNCTIONS.register("directed_stone", () -> new LootItemFunctionType<>(DirectedStoneFunction.CODEC));

    /** Sets reforge stone stack size from the global min/max count config ({@link ConfigStoneCountFunction}). */
    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<ConfigStoneCountFunction>> CONFIG_STONE_COUNT =
            LOOT_FUNCTIONS.register("config_stone_count", () -> new LootItemFunctionType<>(ConfigStoneCountFunction.CODEC));
}

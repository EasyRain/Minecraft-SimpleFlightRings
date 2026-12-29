package com.flightring;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Global loot &amp; reforge configuration, registered as {@code ModConfig.Type.COMMON} under
 * {@code config/simpleflightring-common.toml}.
 * <p>
 * Why COMMON rather than SERVER: COMMON is loaded from the global {@code config/} folder at startup (not
 * per world in {@code serverconfig/}), so NeoForge's in-game Config screen lets the player edit it from
 * the main menu and in-game without needing a loaded world, and all singleplayer worlds share one setting.
 * <p>
 * GUI labels and tooltips come from lang keys ({@code simpleflightring.config.loot.*}); comments here are
 * English-only for the generated TOML file and serve as fallback tooltip text.
 */
public class FlightRingLootConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue REFORGE_STONE_CHANCE;
    public static final ModConfigSpec.IntValue REFORGE_STONE_MIN_COUNT;
    public static final ModConfigSpec.IntValue REFORGE_STONE_MAX_COUNT;
    public static final ModConfigSpec.DoubleValue DIRECTED_STONE_CHANCE;
    public static final ModConfigSpec.DoubleValue RING_LOOT_CHANCE;
    /** Chance (0..1) that a flight ring dropped by ring_loot has a random affix. Default 0.2 (= 1 in 5). */
    public static final ModConfigSpec.DoubleValue AFFIX_RING_CHANCE;
    /** Whether chest-dropped affix rings can roll SACRED rarity (default false = off, max Legendary). */
    public static final ModConfigSpec.BooleanValue CHEST_SACRED_ALLOWED;

    /** Reforge rarity weights (Common, Rare, Epic, Legendary, Sacred); relative weights, 0 = never rolled. */
    public static final ModConfigSpec.IntValue REFORGE_RARITY_COMMON;
    public static final ModConfigSpec.IntValue REFORGE_RARITY_RARE;
    public static final ModConfigSpec.IntValue REFORGE_RARITY_EPIC;
    public static final ModConfigSpec.IntValue REFORGE_RARITY_LEGENDARY;
    public static final ModConfigSpec.IntValue REFORGE_RARITY_SACRED;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.translation("simpleflightring.config.section.loot")
                .comment("Chest loot and reforge settings (probabilities are 0.0 to 1.0, where 0.1 is 10%).")
                .push("loot");
        REFORGE_STONE_CHANCE = builder
                .translation("simpleflightring.config.loot.reforgeStoneChance")
                .comment("Chance to get extra reforge stones when opening a loot chest or barrel (once per loot table roll). 0 disables it, 1 guarantees a drop.")
                .defineInRange("reforgeStoneChance", 0.1D, 0.0D, 1.0D);
        REFORGE_STONE_MIN_COUNT = builder
                .translation("simpleflightring.config.loot.reforgeStoneMinCount")
                .comment("Minimum number of reforge stones dropped when the reforge stone drop triggers (default 1). Set min = max for a fixed amount.")
                .defineInRange("reforgeStoneMinCount", 1, 0, 64);
        REFORGE_STONE_MAX_COUNT = builder
                .translation("simpleflightring.config.loot.reforgeStoneMaxCount")
                .comment("Maximum number of reforge stones dropped when the reforge stone drop triggers (default 5). Values below minimum are treated as minimum; min = max = 0 drops none.")
                .defineInRange("reforgeStoneMaxCount", 5, 0, 64);
        DIRECTED_STONE_CHANCE = builder
                .translation("simpleflightring.config.loot.directedStoneChance")
                .comment("Chance for a valuable chest (containing gold/diamond/netherite loot) to also roll a directed reforge stone.")
                .defineInRange("directedStoneChance", 0.01D, 0.0D, 1.0D);
        RING_LOOT_CHANCE = builder
                .translation("simpleflightring.config.loot.ringLootChance")
                .comment("Chance for a valuable chest (containing gold/diamond/netherite loot) to also drop a flight ring.")
                .defineInRange("ringLootChance", 0.05D, 0.0D, 1.0D);
        AFFIX_RING_CHANCE = builder
                .translation("simpleflightring.config.loot.affixRingChance")
                .comment("Fraction of flight rings dropped from chests by ring_loot that have a random affix. 1.0 = 100% affix rings, 0.0 = all plain rings. Default 0.2 (= 20%).")
                .defineInRange("affixRingChance", 0.2D, 0.0D, 1.0D);
        CHEST_SACRED_ALLOWED = builder
                .translation("simpleflightring.config.loot.chestSacredAllowed")
                .comment("Allow SACRED rarity on chest-dropped affix rings (default false = off). When enabled, Sacred rolls with weight 2 alongside chest weights 57/25/10/5 (about 2% of chest affixes).")
                .define("chestSacredAllowed", false);
        REFORGE_RARITY_COMMON = rarity(builder, "reforgeRarityCommon", 57);
        REFORGE_RARITY_RARE = rarity(builder, "reforgeRarityRare", 25);
        REFORGE_RARITY_EPIC = rarity(builder, "reforgeRarityEpic", 10);
        REFORGE_RARITY_LEGENDARY = rarity(builder, "reforgeRarityLegendary", 5);
        REFORGE_RARITY_SACRED = rarity(builder, "reforgeRaritySacred", 2);
        builder.pop();
        SPEC = builder.build();
    }

    private static ModConfigSpec.IntValue rarity(ModConfigSpec.Builder builder, String name, int def) {
        return builder
                .translation("simpleflightring.config.loot." + name)
                .comment("Relative rarity weight for reforging (anvil & reforge hammer); weights are normalized by their total. 0 = never rolled. Default weights: 57 / 25 / 10 / 5 / 2.")
                .defineInRange(name, def, 0, 100000);
    }

    private FlightRingLootConfig() {
    }

    /** Resolves a {@code simpleflightring:config_chance} condition key to its configured probability. */
    public static double chanceForKey(String key) {
        return switch (key) {
            case "reforge_stone" -> REFORGE_STONE_CHANCE.get();
            case "directed_stone" -> DIRECTED_STONE_CHANCE.get();
            case "ring_loot" -> RING_LOOT_CHANCE.get();
            default -> 0.0D;
        };
    }

    /** The five reforge rarity weights in {@link RingAffix.Rarity#values()} order (non-negative). */
    public static int[] reforgeRarityWeights() {
        return new int[] {
                Math.max(0, REFORGE_RARITY_COMMON.get()),
                Math.max(0, REFORGE_RARITY_RARE.get()),
                Math.max(0, REFORGE_RARITY_EPIC.get()),
                Math.max(0, REFORGE_RARITY_LEGENDARY.get()),
                Math.max(0, REFORGE_RARITY_SACRED.get())
        };
    }
}

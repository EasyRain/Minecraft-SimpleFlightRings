package com.flightring;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Global loot probability configuration, registered as {@code ModConfig.Type.COMMON} under
 * {@code config/simpleflightring-common.toml}.
 * <p>
 * Why COMMON rather than SERVER: COMMON is loaded from the global {@code config/} folder at startup (not
 * per world in {@code serverconfig/}), so NeoForge's in-game Config screen lets the player edit it from
 * the main menu and in-game without needing a loaded world, and all singleplayer worlds share one setting.
 * (A leftover abandoned island config once used the same file name; it has been deleted with user's OK.)
 * <p>
 * Labels and tooltips shown in the Config GUI come from lang keys (see {@code translation(...)} below and
 * the {@code simpleflightring.config.loot.*} entries in zh_cn/en_us); comments here are English-only for the
 * generated TOML file and serve as fallback tooltip text.
 */
public class FlightRingLootConfig {

    public static final ModConfigSpec SPEC;

    /** Extra reforge stone (1-5) drop chance per chest/barrel loot roll. Default 0.10 = 10%. */
    public static final ModConfigSpec.DoubleValue REFORGE_STONE_CHANCE;

    /** Directed reforge stone drop chance in valuable chests. Default 0.01 = 1%. */
    public static final ModConfigSpec.DoubleValue DIRECTED_STONE_CHANCE;

    /** Flight ring drop chance in valuable chests. Default 0.05 = 5%. */
    public static final ModConfigSpec.DoubleValue RING_LOOT_CHANCE;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.translation("simpleflightring.config.section.loot")
                .comment("Chest and barrel loot probability settings (values from 0.0 to 1.0, where 0.1 is 10%).")
                .push("loot");
        REFORGE_STONE_CHANCE = builder
                .translation("simpleflightring.config.loot.reforgeStoneChance")
                .comment("Chance to get 1-5 extra reforge stones when opening a loot chest or barrel (once per loot table roll). 0 disables it, 1 guarantees a drop.")
                .defineInRange("reforgeStoneChance", 0.1D, 0.0D, 1.0D);
        DIRECTED_STONE_CHANCE = builder
                .translation("simpleflightring.config.loot.directedStoneChance")
                .comment("Chance for a valuable chest (containing gold/diamond/netherite loot) to also roll a directed reforge stone.")
                .defineInRange("directedStoneChance", 0.01D, 0.0D, 1.0D);
        RING_LOOT_CHANCE = builder
                .translation("simpleflightring.config.loot.ringLootChance")
                .comment("Chance for a valuable chest (containing gold/diamond/netherite loot) to also drop a flight ring (about 1 in 5 rolled rings has an affix).")
                .defineInRange("ringLootChance", 0.05D, 0.0D, 1.0D);
        builder.pop();
        SPEC = builder.build();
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
}

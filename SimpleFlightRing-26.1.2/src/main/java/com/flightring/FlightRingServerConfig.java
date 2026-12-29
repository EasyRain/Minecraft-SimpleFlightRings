package com.flightring;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server-side configuration (world serverconfig/simpleflightring-server.toml), for values used when
 * rolling loot on the server. Exposed in NeoForge's Mod List -> Config screen (editable in singleplayer
 * while inside a world; read-only for clients on a remote server).
 */
public class FlightRingServerConfig {

    public static final ModConfigSpec SPEC;

    /** Extra reforge stone (1-5) drop chance per chest/barrel loot roll. Default 0.10 = 10%. */
    public static final ModConfigSpec.DoubleValue REFORGE_STONE_CHANCE;

    /** Directed reforge stone drop chance in valuable chests. Default 0.01 = 1%. */
    public static final ModConfigSpec.DoubleValue DIRECTED_STONE_CHANCE;

    /** Flight ring drop chance in valuable chests. Default 0.05 = 5%. */
    public static final ModConfigSpec.DoubleValue RING_LOOT_CHANCE;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Loot probability settings (server-side) / 战利品掉落概率设置（服务端生效，0~1 小数，0.1 即 10%）")
                .push("loot");
        REFORGE_STONE_CHANCE = builder
                .comment("Chance to get 1-5 extra reforge stones when opening a loot chest or barrel (once per loot table roll).",
                        "开启战利品箱子/桶时，额外获得 1~5 个重铸石的概率（每次开宝箱战利品判定一次）。",
                        "Range / 范围: 0.0 - 1.0. Default: 0.1 (= 10%)")
                .defineInRange("reforgeStoneChance", 0.1D, 0.0D, 1.0D);
        DIRECTED_STONE_CHANCE = builder
                .comment("Chance for a valuable chest (containing gold/diamond/netherite loot) to also roll a directed reforge stone.",
                        "高价值箱子（战利品含金锭/钻石/下界合金类物品）额外开出定向重铸石的概率。",
                        "Range / 范围: 0.0 - 1.0. Default: 0.01 (= 1%)")
                .defineInRange("directedStoneChance", 0.01D, 0.0D, 1.0D);
        RING_LOOT_CHANCE = builder
                .comment("Chance for a valuable chest (containing gold/diamond/netherite loot) to also drop a flight ring (20% of rolled rings have an affix).",
                        "高价值箱子额外掉落一枚飞行戒指的概率（掉出的戒指中约 1/5 带随机词缀）。",
                        "Range / 范围: 0.0 - 1.0. Default: 0.05 (= 5%)")
                .defineInRange("ringLootChance", 0.05D, 0.0D, 1.0D);
        builder.pop();
        SPEC = builder.build();
    }

    private FlightRingServerConfig() {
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

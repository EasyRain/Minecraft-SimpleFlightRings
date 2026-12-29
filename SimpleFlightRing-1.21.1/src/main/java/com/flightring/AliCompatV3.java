package com.flightring;

import com.yanny.aci.api.NumberExpr;
import com.yanny.aci.tooltip.TooltipBuilder;
import com.yanny.ali.api.IServerRegistry;
import com.yanny.ali.api.IServerUtils;
import com.yanny.ali.api.Prob;
import java.util.Locale;

/**
 * ALI 3.0.0+ registration code, kept in a separate class so it is only loaded after
 * {@link AliCompatPlugin} has verified that the new API is present. Old ALI 2.x versions never
 * touch this class, avoiding NoSuchMethodError / NoClassDefFoundError on their classpath.
 */
final class AliCompatV3 {

    private AliCompatV3() {
    }

    static void register(IServerRegistry registry) {
        registry.registerConditionTooltip(ConfigChanceCondition.class, AliCompatV3::configChanceTooltip);
        registry.registerConditionTooltip(ChestLootCondition.class, AliCompatV3::chestLootTooltip);
        registry.registerFunctionTooltip(ConfigStoneCountFunction.class, AliCompatV3::stoneCountTooltip);
        registry.registerFunctionTooltip(RollAffixFunction.class, AliCompatV3::rollAffixTooltip);
        registry.registerFunctionTooltip(DirectedStoneFunction.class, AliCompatV3::directedStoneTooltip);

        // ALI 3.x: the chance condition's probability comes from the live global config value.
        registry.registerConditionProbability(ConfigChanceCondition.class,
                (utils, condition) -> Prob.chance(NumberExpr.constant(
                        FlightRingLootConfig.chanceForKey(condition.key()))));
        // The stone-count function replaces the stack count with the configured min..max range.
        registry.registerCountModifier(ConfigStoneCountFunction.class,
                (utils, function, count, tooltips) -> stoneCountExpr());
    }

    private static TooltipBuilder configChanceTooltip(IServerUtils utils, ConfigChanceCondition condition) {
        String key = condition.key();
        String label = switch (key) {
            case "reforge_stone", "directed_stone", "ring_loot" -> TooltipBuilder.translate("simpleflightring.ali.key." + key);
            default -> key;
        };
        return TooltipBuilder.value(percent(FlightRingLootConfig.chanceForKey(key)), label)
                .key("simpleflightring.ali.condition.config_chance");
    }

    private static TooltipBuilder chestLootTooltip(IServerUtils utils, ChestLootCondition condition) {
        String label = TooltipBuilder.translate(condition.requireDiamond()
                ? "simpleflightring.ali.chest_loot.valuable"
                : "simpleflightring.ali.chest_loot.any");
        return TooltipBuilder.value(label).key("simpleflightring.ali.condition.chest_loot");
    }

    private static TooltipBuilder stoneCountTooltip(IServerUtils utils, ConfigStoneCountFunction function) {
        int min = Math.max(0, FlightRingLootConfig.REFORGE_STONE_MIN_COUNT.get());
        int max = Math.max(min, Math.max(0, FlightRingLootConfig.REFORGE_STONE_MAX_COUNT.get()));
        String text;
        if (max <= 0) {
            text = TooltipBuilder.translate("simpleflightring.ali.function.stone_count.none");
        } else if (min == max) {
            text = String.valueOf(min);
        } else {
            text = min + "~" + max;
        }
        return TooltipBuilder.value(text).key("simpleflightring.ali.function.stone_count");
    }

    private static TooltipBuilder rollAffixTooltip(IServerUtils utils, RollAffixFunction function) {
        return TooltipBuilder.value(percent(FlightRingLootConfig.AFFIX_RING_CHANCE.get()))
                .key("simpleflightring.ali.function.roll_affix");
    }

    private static TooltipBuilder directedStoneTooltip(IServerUtils utils, DirectedStoneFunction function) {
        return TooltipBuilder.keyOnly("simpleflightring.ali.function.directed_stone");
    }

    private static NumberExpr stoneCountExpr() {
        int min = Math.max(0, FlightRingLootConfig.REFORGE_STONE_MIN_COUNT.get());
        int max = Math.max(min, Math.max(0, FlightRingLootConfig.REFORGE_STONE_MAX_COUNT.get()));
        if (max <= 0) {
            return NumberExpr.constant(0);
        }
        return min == max ? NumberExpr.constant(min) : NumberExpr.uniformInt(min, max);
    }

    private static String percent(double chance) {
        double pct = Math.max(0.0D, Math.min(1.0D, chance)) * 100.0D;
        if (Math.abs(pct - Math.rint(pct)) < 0.005D) {
            return String.format(Locale.ROOT, "%.0f%%", pct);
        }
        return String.format(Locale.ROOT, "%.1f%%", pct);
    }
}

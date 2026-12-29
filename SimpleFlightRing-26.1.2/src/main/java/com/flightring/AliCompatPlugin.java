package com.flightring;

import com.yanny.aci.api.NumberExpr;
import com.yanny.aci.tooltip.TooltipBuilder;
import com.yanny.ali.api.AliEntrypoint;
import com.yanny.ali.api.IPlugin;
import com.yanny.ali.api.IServerRegistry;
import com.yanny.ali.api.IServerUtils;
import com.yanny.ali.api.Prob;
import java.util.Locale;

/**
 * Optional Advanced Loot Info (ALI) 3.x integration, discovered by ALI through {@link AliEntrypoint}.
 * <p>
 * Nothing else in this mod references this class and ALI itself is not a dependency, so the mod runs
 * unchanged when ALI is not installed (the class is never loaded). When ALI is present it registers
 * readable tooltips for our custom loot conditions/functions and tells ALI how to evaluate
 * {@link ConfigChanceCondition} and {@link ConfigStoneCountFunction}:
 * <ul>
 *   <li>{@code registerConditionProbability}: ALI 3.x probes our {@code chest_loot} / {@code config_chance}
 *       conditions per loot table dynamically (no hard-coded chest table list is needed), and this
 *       callback supplies the configurable drop probability as a {@link Prob};</li>
 *   <li>{@code registerCountModifier}: the reforge stone count range 1..5 is supplied as a
 *       {@link NumberExpr} so ALI displays it on the item stack.</li>
 * </ul>
 */
@AliEntrypoint
public final class AliCompatPlugin implements IPlugin {

    @Override
    public String getModId() {
        return FlightRingMod.MODID;
    }

    @Override
    public void registerServer(IServerRegistry registry) {
        registry.registerConditionTooltip(ConfigChanceCondition.class, AliCompatPlugin::configChanceTooltip);
        registry.registerConditionTooltip(ChestLootCondition.class, AliCompatPlugin::chestLootTooltip);
        registry.registerFunctionTooltip(ConfigStoneCountFunction.class, AliCompatPlugin::stoneCountTooltip);
        registry.registerFunctionTooltip(RollAffixFunction.class, AliCompatPlugin::rollAffixTooltip);
        registry.registerFunctionTooltip(DirectedStoneFunction.class, AliCompatPlugin::directedStoneTooltip);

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

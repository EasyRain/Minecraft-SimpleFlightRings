package com.flightring;

import com.yanny.ali.api.AliEntrypoint;
import com.yanny.ali.api.IPlugin;
import com.yanny.ali.api.IServerRegistry;
import java.lang.reflect.Method;

/**
 * Optional Advanced Loot Info (ALI) integration entrypoint, discovered by ALI through
 * {@link AliEntrypoint}. Nothing else in this mod references this class and ALI is not a
 * dependency, so the mod runs unchanged when ALI is absent (the class is never loaded).
 * <p>
 * Version safety: our enhanced tooltips/probability integration targets ALI 3.0.0+ (which exposes
 * {@code Prob} and {@code registerConditionProbability}). Those calls live in the separate
 * {@link AliCompatV3} class, which is only touched after this class has verified the API exists.
 * Older ALI 2.x versions therefore skip the integration cleanly with one log line; they never load
 * classes or call methods missing from their classpath. Any unexpected linkage or runtime error
 * during registration is also caught, so an optional viewer mod can never break mod loading/game start.
 */
@AliEntrypoint
public final class AliCompatPlugin implements IPlugin {

    @Override
    public String getModId() {
        return FlightRingMod.MODID;
    }

    @Override
    public void registerServer(IServerRegistry registry) {
        if (!hasAli3Api()) {
            FlightRingMod.LOGGER.info("[FlightRing] Advanced Loot Info 3.0.0+ not detected - optional ALI tooltips skipped");
            return;
        }
        try {
            AliCompatV3.register(registry);
            FlightRingMod.LOGGER.info("[FlightRing] Advanced Loot Info 3.x tooltips and probability integration registered");
        } catch (Throwable t) {
            FlightRingMod.LOGGER.warn("[FlightRing] Advanced Loot Info integration could not be registered; continuing without it: {}", t.toString());
        }
    }

    /** Checks for the ALI 3.x-only API by reflection, without loading any ALI 3.x-only type. */
    private static boolean hasAli3Api() {
        try {
            Class.forName("com.yanny.ali.api.Prob");
            Class.forName("com.yanny.ali.api.NumberModifier");
            Class.forName("com.yanny.aci.api.NumberExpr");
            for (Method method : IServerRegistry.class.getMethods()) {
                if ("registerConditionProbability".equals(method.getName())) {
                    return true;
                }
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }
}

package com.flightring;

import net.minecraft.util.Util;

/**
 * Client-side cache of the server-authoritative total flight time.
 * <p>
 * Updated by the network handler every 0.5 seconds while the player is in a world;
 * the HUD trusts the pushed value while it is fresh and falls back to a local
 * calculation otherwise.
 */
public final class ClientFlightTime {

    private static volatile int seconds;
    private static volatile int cloudstridePercent;
    private static volatile int updraftPercent;
    private static volatile int efficiencyPercent;
    private static volatile long lastUpdateMillis;

    private ClientFlightTime() {
    }

    public static void update(int totalSeconds, int cloudstridePercent, int updraftPercent,
                              int efficiencyPercent) {
        seconds = totalSeconds;
        ClientFlightTime.cloudstridePercent = cloudstridePercent;
        ClientFlightTime.updraftPercent = updraftPercent;
        ClientFlightTime.efficiencyPercent = efficiencyPercent;
        lastUpdateMillis = Util.getMillis();
    }

    /** True while the pushed value is recent enough to trust (3 seconds). */
    public static boolean isFresh() {
        return Util.getMillis() - lastUpdateMillis < 3000;
    }

    public static int getSeconds() {
        return seconds;
    }

    /** Server-synced horizontal flight speed bonus from the active Cloudstride ring (0 if no ring). */
    public static float getCloudstrideBonus() {
        return isFresh() ? Math.max(0, cloudstridePercent) / 100.0F : 0.0F;
    }

    /** Server-synced vertical flight input bonus from the active Updraft ring (0 if no ring). */
    public static float getUpdraftBonus() {
        return isFresh() ? Math.max(0, updraftPercent) / 100.0F : 0.0F;
    }

    /** Server-synced Efficiency bonus on horizontal flight only (applied while sprint-flying). */
    public static float getEfficiencyBonus() {
        return isFresh() ? Math.max(0, efficiencyPercent) / 100.0F : 0.0F;
    }
}

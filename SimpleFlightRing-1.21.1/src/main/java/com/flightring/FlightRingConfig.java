package com.flightring;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Client-side configuration (config/simpleflightring-client.toml).
 * <p>
 * The HUD flight timer can be toggled here and its position adjusted; the same
 * options are exposed in-game from the mod list's Config screen (NeoForge's own).
 * GUI labels/tooltips come from lang keys ({@code simpleflightring.config.hud.*}) so each language
 * shows its own text; the English comments below are written to the TOML file.
 */
public class FlightRingConfig {

    public static final ModConfigSpec SPEC;

    /** Whether the flight time countdown is drawn on the HUD. */
    public static final ModConfigSpec.BooleanValue SHOW_FLIGHT_TIMER;

    /** Whether the countdown hides while the chat screen is open. */
    public static final ModConfigSpec.BooleanValue HIDE_WHILE_CHAT_OPEN;

    /**
     * Horizontal HUD position: percentage of the screen width, measured from the left edge.
     * <p>
     * A percentage instead of pixels, so the countdown and the energy bar keep their place when the player
     * changes the resolution or the GUI scale (pixel values only looked right at the resolution they were
     * tuned on).
     */
    public static final ModConfigSpec.IntValue HUD_X_PERCENT;

    /** Vertical HUD position: percentage of the screen height, measured from the bottom edge. */
    public static final ModConfigSpec.IntValue HUD_Y_PERCENT;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.translation("simpleflightring.config.section.hud")
                .comment("Flight timer HUD settings")
                .push("hud");
        SHOW_FLIGHT_TIMER = builder
                .translation("simpleflightring.config.hud.showFlightTimer")
                .comment("Show the remaining flight time countdown on the HUD.")
                .define("showFlightTimer", true);
        HIDE_WHILE_CHAT_OPEN = builder
                .translation("simpleflightring.config.hud.hideWhileChatOpen")
                .comment("Hide the countdown while the chat input is open (default position overlaps the chat box).")
                .define("hideWhileChatOpen", true);
        HUD_X_PERCENT = builder
                .translation("simpleflightring.config.hud.hudXPercent")
                .comment("Horizontal position of the countdown and the energy bar: whole percent of the screen width, from the left edge (slider, 0-100).")
                .defineInRange("hudXPercent", 1, 0, 100);
        HUD_Y_PERCENT = builder
                .translation("simpleflightring.config.hud.hudYPercent")
                .comment("Vertical position of the countdown and the energy bar: whole percent of the screen height, from the bottom edge (slider, 0-100).")
                .defineInRange("hudYPercent", 2, 0, 100);
        builder.pop();
        SPEC = builder.build();
    }

    private FlightRingConfig() {
    }
}

package com.flightring;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-only screen registrations (kept out of FlightRingMod so the server never loads screen classes). */
public final class ClientScreens {

    private ClientScreens() {
    }

    public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.REFORGE_HAMMER.get(), ReforgeHammerScreen::new);
    }
}

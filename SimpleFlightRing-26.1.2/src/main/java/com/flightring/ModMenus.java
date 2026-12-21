package com.flightring;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Container menu types of this mod. */
public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, FlightRingMod.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<ReforgeHammerMenu>> REFORGE_HAMMER =
            MENUS.register("reforge_hammer",
                    () -> IMenuTypeExtension.create((id, inventory, data) -> new ReforgeHammerMenu(id, inventory)));

    private ModMenus() {
    }
}

package com.flightring.mixin;

import com.flightring.ClientFlightTime;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Updraft (乘云): scales only the vertical flight input acceleration, both ascending (space) and
 * descending (shift). It deliberately leaves horizontal flight speed and the ring's abilities alone.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {

    @Redirect(
            method = "aiStep()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"
            )
    )
    private float simpleflightring$updraftVerticalSpeed(Abilities abilities) {
        float bonus = ClientFlightTime.getUpdraftBonus();
        float speed = abilities.getFlyingSpeed();
        return bonus > 0.0F ? speed * (1.0F + bonus) : speed;
    }
}

package com.flightring.mixin;

import com.flightring.ClientFlightTime;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Horizontal flight speed only: Cloudstride (all flight) is added on top of the ring's base
 * speed, and Efficiency (server-synced, sprint-flight only) is added to that same base as well.
 * Neither is multiplied by the other, and vertical flight input is untouched here.
 */
@Mixin(Player.class)
public abstract class PlayerFlyingSpeedMixin {

    @Inject(method = "getFlyingSpeed()F", at = @At("RETURN"), cancellable = true)
    private void simpleflightring$cloudstrideHorizontalSpeed(CallbackInfoReturnable<Float> cir) {
        Player self = (Player) (Object) this;
        if (!self.getAbilities().flying || self.isPassenger()) {
            return;
        }
        float bonus = ClientFlightTime.getCloudstrideBonus();
        float efficiency = self.isSprinting() ? ClientFlightTime.getEfficiencyBonus() : 0.0F;
        float factor = 1.0F + bonus + efficiency;
        if (factor != 1.0F) {
            cir.setReturnValue(cir.getReturnValueF() * factor);
        }
    }
}

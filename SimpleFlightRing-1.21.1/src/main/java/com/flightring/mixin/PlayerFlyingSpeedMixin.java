package com.flightring.mixin;

import com.flightring.ClientFlightTime;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cloudstride (云行): multiplies horizontal flight speed while flying by (1 + value), on top of
 * existing flight speed / Efficiency / sprint bonuses. Vertical flight input is untouched here.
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
        if (bonus > 0.0F) {
            cir.setReturnValue(cir.getReturnValueF() * (1.0F + bonus));
        }
    }
}

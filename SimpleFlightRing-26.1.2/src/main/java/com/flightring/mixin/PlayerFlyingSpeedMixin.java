package com.flightring.mixin;

import com.flightring.ClientFlightTime;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cloudstride (云行): adds its bonus to the ring's base horizontal flight speed only; the
 * Efficiency factor already baked into the abilities speed is kept as-is and never multiplied by
 * Cloudstride. Vertical flight input is untouched here.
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
        float abilitySpeed = self.getAbilities().getFlyingSpeed();
        if (bonus > 0.0F && abilitySpeed > 0.0F) {
            // abilities speed = 0.05 * efficiencyFactor, so this adds bonus * 0.05 on top of the
            // base before the sprint double applies (affix boosts the ring, not the enchantment).
            float factor = 1.0F + bonus * 0.05F / abilitySpeed;
            cir.setReturnValue(cir.getReturnValueF() * factor);
        }
    }
}

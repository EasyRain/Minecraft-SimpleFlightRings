package com.flightring.mixin;

import com.flightring.ClientFlightTime;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Updraft (乘云): adds its vertical flight input bonus right after vanilla's own vertical input,
 * both ascending (space) and descending (shift). Efficiency is horizontal-only and is never part
 * of this path. Uses an injection before the super {@code aiStep} call rather than redirecting the
 * shared {@code Abilities.getFlyingSpeed()} call, so other mods redirecting that call still work.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {

    @Shadow
    protected abstract boolean isControlledCamera();

    @Inject(
            method = "aiStep()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/AbstractClientPlayer;aiStep()V",
                    shift = At.Shift.BEFORE
            )
    )
    private void simpleflightring$updraftVerticalSpeed(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        float bonus = ClientFlightTime.getUpdraftBonus();
        if (bonus <= 0.0F) {
            return;
        }
        var abilities = self.getAbilities();
        if (!abilities.flying || !this.isControlledCamera()) {
            return;
        }
        int input = 0;
        if (self.input.keyPresses.shift()) {
            input--;
        }
        if (self.input.keyPresses.jump()) {
            input++;
        }
        if (input == 0) {
            return;
        }
        double extra = (double) ((float) input * abilities.getFlyingSpeed() * 3.0F * bonus);
        if (extra != 0.0D) {
            self.setDeltaMovement(self.getDeltaMovement().add(0.0D, extra, 0.0D));
        }
    }
}

package com.flightring.mixin;

import com.flightring.FrostboundHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 霜冻: keeps vanilla's "is in powder snow" state on for a target marked by a full-charge hit.
 * <p>
 * 1.21.1's {@code LivingEntity.aiStep()} itself does
 * {@code if (isInPowderSnow && canFreeze()) setTicksFrozen(min(required, ticks + 1)); else ticks -= 2}
 * and then applies the frost speed modifier / freeze damage. The dispatch order in
 * {@code LivingEntity.tick()} is {@code super.tick()} (Entity.tick resets isInPowderSnow to false
 * and detects real powder snow) followed by {@code aiStep()}. Setting the flag at the head of
 * {@code aiStep()} therefore makes vanilla count the tick and, after the timer ends, lets the
 * normal -2/tick thaw run without clearing anybody else's state. We never write false and never
 * touch ticksFrozen ourselves on this version.
 */
@Mixin(LivingEntity.class)
public abstract class FrostboundMixin implements FrostboundHandler.State {

    @Unique
    private long simpleflightring$frostUntil;

    @Override
    public long simpleflightring$frostUntil() {
        return this.simpleflightring$frostUntil;
    }

    @Override
    public void simpleflightring$setFrostUntil(long until) {
        this.simpleflightring$frostUntil = until;
    }

    @Inject(method = "aiStep()V", at = @At("HEAD"))
    private void simpleflightring$applyFrostbound(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() && FrostboundHandler.isAffecting(self)) {
            self.setIsInPowderSnow(true);
        }
    }
}

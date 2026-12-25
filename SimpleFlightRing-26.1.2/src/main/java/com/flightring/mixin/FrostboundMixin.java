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
 * 26.1.2 moved the +1 frozen tick into {@code InsideBlockEffectType.FREEZE}, applied by
 * {@code Entity.applyEffectsFromBlocks()} inside {@code LivingEntity.aiStep()}. Its freezing block
 * only does {@code if (!isInPowderSnow || !canFreeze()) ticks -= 2}. So at the head of aiStep we
 * set {@code isInPowderSnow = true} (vanilla then skips the thaw and still takes care of the
 * frost speed modifier, shake, overlay and every-40-tick freeze damage), remember the tick count,
 * and at the end of aiStep add the one tick vanilla would have added from a powder-snow block if
 * the target was not actually standing in one. Real powder snow increments via FREEZE during
 * applyEffectsFromBlocks, which this check sees as the tick count having changed - so no double
 * speed while actually in snow. When the timer ends we simply stop setting the flag and vanilla's
 * normal -2/tick thaw resumes.
 */
@Mixin(LivingEntity.class)
public abstract class FrostboundMixin implements FrostboundHandler.State {

    @Unique
    private long simpleflightring$frostUntil;

    /** Frozen ticks at the start of this tick's aiStep, or -1 when frostbound is not being applied. */
    @Unique
    private int simpleflightring$frostTicksBeforeAiStep;

    @Override
    public long simpleflightring$frostUntil() {
        return this.simpleflightring$frostUntil;
    }

    @Override
    public void simpleflightring$setFrostUntil(long until) {
        this.simpleflightring$frostUntil = until;
    }

    @Inject(method = "aiStep()V", at = @At("HEAD"))
    private void simpleflightring$startFrostbound(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        this.simpleflightring$frostTicksBeforeAiStep = -1;
        if (!self.level().isClientSide() && FrostboundHandler.isAffecting(self)) {
            this.simpleflightring$frostTicksBeforeAiStep = self.getTicksFrozen();
            self.setIsInPowderSnow(true);
        }
    }

    @Inject(method = "aiStep()V", at = @At("RETURN"))
    private void simpleflightring$advanceFrostbound(CallbackInfo ci) {
        int before = this.simpleflightring$frostTicksBeforeAiStep;
        this.simpleflightring$frostTicksBeforeAiStep = -1;
        if (before < 0) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() && FrostboundHandler.isAffecting(self)) {
            int now = self.getTicksFrozen();
            int required = self.getTicksRequiredToFreeze();
            // Avoid double-counting if vanilla's FREEZE effect already ran via a real powder snow block.
            if (now == before && now < required) {
                self.setTicksFrozen(Math.min(required, now + 1));
            }
        }
    }
}

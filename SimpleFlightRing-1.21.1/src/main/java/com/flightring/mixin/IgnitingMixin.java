package com.flightring.mixin;

import com.flightring.IgnitingHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 燃烧: carries the per-entity game-time deadline used by {@link IgnitingHandler}. The actual
 * ticking/re-ignition is done by the NeoForge {@code EntityTickEvent.Post} listener, which runs
 * at the tail of the living entity tick (after vanilla's water/rain extinguish on both versions).
 * The field is intentionally in-memory only, like the frostbound deadline.
 */
@Mixin(LivingEntity.class)
public abstract class IgnitingMixin implements IgnitingHandler.State {

    @Unique
    private long simpleflightring$igniteUntil;

    @Override
    public long simpleflightring$igniteUntil() {
        return this.simpleflightring$igniteUntil;
    }

    @Override
    public void simpleflightring$setIgniteUntil(long until) {
        this.simpleflightring$igniteUntil = until;
    }
}

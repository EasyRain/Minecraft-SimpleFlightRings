package com.flightring;

import net.minecraft.world.entity.LivingEntity;

/**
 * 霜冻 (Frostbound): a full-charge hit marks the victim as "in powder snow" for a number of seconds.
 * <p>
 * Instead of adding our own slow/freeze status, the mark only keeps vanilla's own powder-snow
 * state alive; {@code FrostboundMixin} writes the flag before {@code LivingEntity.aiStep}'s
 * freezing block. Vanilla therefore does all the work: +1 frozen tick per tick up to
 * {@code getTicksRequiredToFreeze()}, the -5% per full freeze speed modifier, the frozen shake /
 * frost overlay, and 1 freeze damage every 40 ticks while fully frozen. When the timer ends the
 * normal vanilla thaw (-2 ticks per tick) takes over. Being really inside powder snow just keeps
 * the same vanilla path alive.
 * <p>
 * The 26.1.2 vanilla code increments frozen ticks from {@code InsideBlockEffectType.FREEZE}
 * during {@code applyEffectsFromBlocks()} instead of directly in {@code aiStep}, so the 26.1.2
 * mixin adds the one vanilla-equivalent tick itself when the target was not actually in powder
 * snow that tick.
 * <p>
 * The deadline is an in-memory per-entity field (see {@link State}) - a short-lived combat
 * debuff, like the other on-hit effects, so it is intentionally not persisted through a chunk
 * unload. {@link #isAffecting} also asks vanilla {@link LivingEntity#canFreeze()}: freeze-immune
 * creatures, spectators and players wearing any freeze-immune armour piece are left alone.
 */
public final class FrostboundHandler {

    private FrostboundHandler() {
    }

    /**
     * Implemented by the {@code FrostboundMixin} that is merged into {@code LivingEntity}. The
     * deadline is stored in game time, so only ticks while {@code gameTime < deadline} count.
     */
    public interface State {
        long simpleflightring$frostUntil();

        void simpleflightring$setFrostUntil(long until);
    }

    /** Marks {@code target} as being in powder snow for the next {@code seconds} seconds (refresh, never stacks). */
    public static void applyFrostbound(LivingEntity target, int seconds) {
        if (seconds <= 0) {
            return;
        }
        long until = target.level().getGameTime() + seconds * 20L;
        State state = (State) target;
        if (until > state.simpleflightring$frostUntil()) {
            state.simpleflightring$setFrostUntil(until);
        }
    }

    /**
     * Whether the timer is running and vanilla still allows this entity to freeze. The freeze
     * immunity check goes through {@link LivingEntity#canFreeze()} on purpose, so leather boots
     * and vanilla freeze-immune mobs keep working exactly as they do in real powder snow.
     */
    public static boolean isAffecting(LivingEntity entity) {
        State state = (State) entity;
        if (state.simpleflightring$frostUntil() <= entity.level().getGameTime()) {
            return false;
        }
        return entity.canFreeze();
    }
}

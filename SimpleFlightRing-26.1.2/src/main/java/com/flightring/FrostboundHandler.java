package com.flightring;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * 霜冻 (Frostbound): a full-charge hit immediately sets the victim's vanilla frozen ticks to the
 * freeze threshold (skipping the usual 140-tick buildup), keeps it counting as "in powder snow"
 * for a number of seconds, and applies vanilla Slowness.
 * <p>
 * Freeze visuals, the up-to-5% freeze speed modifier and 1 freeze damage every 40 ticks are still
 * vanilla's: {@code FrostboundMixin} just keeps the target's powder-snow state alive for the whole
 * timer. Once the timer ends the mixin stops writing that state and vanilla's normal -2 ticks/tick
 * thaw takes over until frozen ticks reach zero. Being really inside powder snow only keeps the
 * same vanilla path alive.
 * <p>
 * 26.1.2 increments frozen ticks from {@code InsideBlockEffectType.FREEZE} during
 * {@code applyEffectsFromBlocks()} instead of directly in {@code aiStep}; the 26.1.2 mixin adds
 * that one vanilla-equivalent tick only when the target was not actually in powder snow and is
 * below the threshold. Starting at the threshold, so this is just the steady state until the
 * timer ends (and there is no double speed while actually in real snow).
 * <p>
 * {@link #isAffecting} asks vanilla {@link LivingEntity#canFreeze()}: freeze-immune creatures,
 * spectators and players wearing any freeze-immune armour piece are not frozen (no instant frozen
 * ticks, no powder-snow state). They still get the Slowness effect - the frost damage is small, so
 * the fallback slow is what keeps those targets affected at all.
 * <p>
 * The deadline is an in-memory per-entity field (see {@link State}) - a short-lived combat
 * debuff, like the other on-hit effects, so it is intentionally not persisted through a chunk
 * unload.
 */
public final class FrostboundHandler {

    /** Slowness amplifier by rarity: I / I / II / II / III (amplifiers 0 / 0 / 1 / 1 / 2). */
    private static final int[] SLOW_AMPLIFIERS = {0, 0, 1, 1, 2};

    /** Roman labels for the supported Slowness levels, matching vanilla's effect name. */
    private static final String[] SLOW_LEVEL_LABELS = {"I", "II", "III", "IV", "V"};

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

    /** Slowness amplifier this rarity applies with Frostbound. */
    public static int slownessAmplifier(RingAffix.Rarity rarity) {
        return SLOW_AMPLIFIERS[rarity.ordinal()];
    }

    /** Slowness level label ("I" .. "III") shown in the ring tooltip. */
    public static String slownessLevelLabel(RingAffix.Rarity rarity) {
        return SLOW_LEVEL_LABELS[slownessAmplifier(rarity)];
    }

    /**
     * Full-charge hit: refresh the powder-snow deadline (so the freeze holds for {@code seconds}
     * more after this hit), jump frozen ticks straight to the vanilla freeze threshold when the
     * target can freeze, and apply Slowness for the same duration. Freeze-immune targets skip the
     * frozen ticks/state but still receive Slowness.
     */
    public static void applyFrostbound(LivingEntity target, RingAffix.Rarity rarity, int seconds) {
        if (seconds <= 0) {
            return;
        }
        long until = target.level().getGameTime() + seconds * 20L;
        State state = (State) target;
        if (until > state.simpleflightring$frostUntil()) {
            state.simpleflightring$setFrostUntil(until);
        }
        if (target.canFreeze()) {
            target.setTicksFrozen(target.getTicksRequiredToFreeze());
        }
        // 26.1.2 renamed the field from MOVEMENT_SLOWDOWN to SLOWNESS (same vanilla effect).
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, seconds * 20,
                slownessAmplifier(rarity)));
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

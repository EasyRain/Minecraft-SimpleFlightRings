package com.flightring;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 燃烧 (Igniting): a full-charge hit sets the target on fire exactly the way Fire Aspect does
 * ({@link LivingEntity#igniteForSeconds(float)}), for 3 / 5 / 8 / 11 / 15 seconds by rarity.
 * <p>
 * Unlike a one-off ignite, the affix also keeps a per-entity deadline and, after each living
 * entity tick, tops the remaining fire ticks back up to the time left in that deadline. So if
 * something puts the target out while the window is still open (a mod's cleanse, a splash, ...)
 * it starts burning again on the next tick. The top-up only ever restores the <b>time left</b>
 * (never the full initial duration), so when the window ends the fire also ends naturally for
 * good. It also never shortens a longer fire from another source (e.g. Fire Aspect II or lava) -
 * the longer effect simply wins.
 * <p>
 * While the target is in water/rain or powder snow we neither light it nor top it up: vanilla
 * would extinguish it again in the same tick (and play the extinguish sound every tick). It stays
 * out there (a hit while already submerged only arms the window) and is re-lit as soon as it
 * leaves such an environment, provided the window is still open. That keeps "even if it gets put
 * out, it burns again" without an underwater hiss loop, and lets a target dodge the fire by
 * staying submerged until the window runs out.
 * <p>
 * 26.1.2's water extinguishing happens in {@code applyEffectsFromBlocks} during {@code aiStep};
 * the NeoForge {@link EntityTickEvent.Post} used here fires at the tail of {@code LivingEntity.tick},
 * after that, so the same re-ignite timing works on both versions.
 * <p>
 * Fire-immune entities (the ones where {@link LivingEntity#fireImmune()} is true, such as blazes)
 * are skipped both on hit and on tick, just like vanilla fire. The deadline is an in-memory
 * per-entity field (see {@link State}) added by {@code IgnitingMixin}; remaining vanilla fire
 * ticks are still saved by the entity itself, but the re-ignite window is not persisted through
 * a chunk unload.
 */
public final class IgnitingHandler {

    private IgnitingHandler() {
    }

    /**
     * Implemented by the {@code IgnitingMixin} merged into {@code LivingEntity}. The deadline is in
     * game time; the window is open while {@code gameTime < deadline}.
     */
    public interface State {
        long simpleflightring$igniteUntil();

        void simpleflightring$setIgniteUntil(long until);
    }

    /** Marks a full-charge hit: refresh the burning window and light the target with vanilla fire. */
    public static void applyIgniting(LivingEntity target, int seconds) {
        if (seconds <= 0 || target.fireImmune()) {
            return;
        }
        long until = target.level().getGameTime() + seconds * 20L;
        State state = (State) target;
        if (until > state.simpleflightring$igniteUntil()) {
            state.simpleflightring$setIgniteUntil(until);
        }
        if (isExtinguishingEnvironment(target)) {
            return; // only the window is armed; it lights up when it leaves the water/rain/powder snow
        }
        // Same call the vanilla Fire Aspect enchantment effect uses (igniteForSeconds -> igniteForTicks).
        target.igniteForSeconds(seconds);
    }

    /** Water/rain/powder snow: vanilla extinguishes fire here every tick, so keep the fire out. */
    private static boolean isExtinguishingEnvironment(LivingEntity target) {
        return target.isInWaterOrRain() || target.isInPowderSnow;
    }

    /**
     * After each server-side living tick: if the window is open and fire ticks are below the time
     * left, restore them to exactly the time left. Running after the entity's own tick matters:
     * vanilla's extinguish has already happened by then, so a target that something put out is
     * re-lit for the next tick while the window remains open. On the final tick no top-up happens,
     * letting the fire run out naturally. Targets continuously standing in water/rain or powder
     * snow are the exception: they stay out until they leave that environment, then re-light.
     */
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (target.level().isClientSide() || target.fireImmune()) {
            return;
        }
        State state = (State) target;
        long now = target.level().getGameTime();
        long until = state.simpleflightring$igniteUntil();
        if (until <= now) {
            return;
        }
        long remaining = until - now;
        // Tolerate a one-tick difference: if the target's tick ran after the hit in the same game
        // time, its fire ticks have already gone down by one; topping that up would replay a damage
        // tick (and shorten the damage rhythm), so only refill once more than that is missing.
        if (target.getRemainingFireTicks() >= remaining - 1L) {
            return;
        }
        // Vanilla extinguishes again in the same tick while wet; topping up here would just replay the
        // hiss sound every tick. Leave it out until it leaves the water/rain/powder snow, then relight.
        if (isExtinguishingEnvironment(target)) {
            return;
        }
        target.igniteForTicks((int) Math.min(Integer.MAX_VALUE, remaining));
    }
}

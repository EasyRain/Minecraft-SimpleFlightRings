package com.flightring;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 敛息 (Hushed): while flying or elytra-gliding with a Hushed ring in the flight Curios slot, mobs'
 * detection range <b>against that player</b> is reduced by the {@code mob_detection_reduction}
 * attribute value, but never to zero.
 * <p>
 * Why not shrink the mob's {@code FOLLOW_RANGE} attribute itself: that attribute is shared by all
 * targets, so flying past a zombie fighting another player would also blind it to its current victim.
 * Instead we hook NeoForge's {@link LivingChangeTargetEvent}, which fires for both goal-driven target
 * switches ({@code Mob.setTarget}) and Brain AI acquisition ({@code StartAttacking} with
 * {@code BEHAVIOR_TARGET}), and reject a candidate beyond the player's personal reduced range.
 * Vanilla's {@code TargetGoal.canContinueToUse} also re-calls {@code mob.setTarget(target)} every
 * tick it keeps chasing, so flying out of the reduced range breaks an existing lock on that very tick.
 * A twice-per-second sweep additionally clears brain-only / custom-AI targets that bypass
 * {@code setTarget} in their continuation check.
 */
public final class HushedHandler {

    /** Hard cap on reduction so perception can never be reduced to zero, whatever stacks it. */
    private static final double MAX_REDUCTION = 0.90D;

    private HushedHandler() {
    }

    /** 敛息: reject mob target acquisition/retention of a hushed flying player outside reduced range. */
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.isCanceled()) {
            return;
        }
        if (!(event.getNewAboutToBeSetTarget() instanceof ServerPlayer player)
                || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        double reduction = reductionOf(player);
        if (reduction <= 0.0D) {
            return;
        }
        double range = effectiveRange(mob, reduction);
        if (mob.distanceToSqr(player) > range * range) {
            // Setting the candidate to null (rather than only cancelling) also makes Brain's
            // StartAttacking skip writing MemoryModuleType.ATTACK_TARGET.
            event.setNewAboutToBeSetTarget(null);
        }
    }

    /** Periodic backstop for Brain memory / custom goals, run for flying players with Hushed. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) {
            return;
        }
        double reduction = reductionOf(player);
        if (reduction <= 0.0D) {
            return;
        }
        AABB area = player.getBoundingBox().inflate(48.0D);
        for (Mob mob : player.level().getEntitiesOfClass(Mob.class, area, Mob::isAlive)) {
            double range = effectiveRange(mob, reduction);
            if (mob.distanceToSqr(player) <= range * range) {
                continue;
            }
            if (player == mob.getTarget()) {
                mob.setTarget(null);
            }
            // Plain goal-AI mobs have a Brain that never registered ATTACK_TARGET: getMemory() would
            // throw "Unregistered memory fetched", whereas getMemoryInternal() returns null for it.
            var brainTarget = mob.getBrain().getMemoryInternal(MemoryModuleType.ATTACK_TARGET);
            if (brainTarget != null && brainTarget.orElse(null) == player) {
                mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
            }
        }
    }

    /** Active Hushed reduction for this player, or 0 when not flying / not wearing the affix. */
    public static double reductionOf(ServerPlayer player) {
        if ((!player.getAbilities().flying && !player.isFallFlying()) || player.isSpectator()) {
            return 0.0D;
        }
        ItemStack ring = CuriosCompat.findRingInSlot(player);
        RingAffix affix = ring.get(ModDataComponents.RING_AFFIX.get());
        if (affix == null || affix.prefix() != RingAffix.Prefix.HUSHED) {
            return 0.0D;
        }
        double value = player.getAttributeValue(ModAttributes.MOB_DETECTION_REDUCTION);
        if (value <= 0.0D) {
            return 0.0D;
        }
        return Math.min(MAX_REDUCTION, value);
    }

    /** Mob's follow range scaled by (1 - reduction), with a 2-block floor as a final safeguard. */
    private static double effectiveRange(Mob mob, double reduction) {
        return Math.max(2.0D, mob.getAttributeValue(Attributes.FOLLOW_RANGE) * (1.0D - reduction));
    }
}

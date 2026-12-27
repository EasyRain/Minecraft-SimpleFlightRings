package com.flightring.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 贪婪 (Greedy) needs to roll a dead mob's loot table a second time, just like Apotheosis'
 * Scavenger enchantment does. 1.21.1's {@code dropFromLootTable(DamageSource, boolean)} is
 * protected, so this accessor invoker exposes it to RingAffixHandler without reflection.
 * (26.1.2 has a public overload taking a Consumer, so it does not need this mixin.)
 */
@Mixin(LivingEntity.class)
public interface LivingEntityDropInvoker {

    @Invoker("dropFromLootTable")
    void callDropFromLootTable(DamageSource source, boolean recentlyHit);
}

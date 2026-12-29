package com.flightring;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * The event-driven halves of the affix prefixes, batch 1: 精准 (projectile damage), 凋零 / 荼毒 (on-hit
 * effects) and 荆棘 (reflect).
 * <p>
 * One damage event serves both sides. On the <b>attacker</b> side we look at the attacker's worn ring: 精准
 * scales projectile damage, and 凋零 / 荼毒 apply their effect - but only on a <b>fully charged</b> melee hit,
 * so an auto-clicker cannot spam them (see the plan). On the <b>victim</b> side we look at the victim's ring:
 * 荆棘 reflects a share of the <b>attacker's own attack power</b>, which is the only reading that keeps
 * scaling against modded bosses with huge attack values.
 * <p>
 * 26.x difference: dealing damage is {@code hurtServer(level, source, amount)} instead of
 * {@code hurt(source, amount)}, which is the only thing that separates this file from the 1.21.1 one.
 */
public final class RingAffixHandler {

    /**
     * Re-entrancy guard for the damage we deal ourselves (荆棘 reflects damage from inside this handler, which
     * can land on another ring wearer and come straight back). Apotheosis guards its own damage handler exactly
     * this way with a {@code ThreadLocal<AtomicBoolean>}.
     */
    private static final ThreadLocal<Boolean> REENTRANT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Fractional leech healing carried between hits so small shares still add up to whole points. */
    private static final java.util.Map<java.util.UUID, Double> LEECH_CREDIT = new java.util.HashMap<>();

    /** Game-time tick of the next Purging cleanse for each wearer (empty until first equipped). */
    private static final java.util.Map<java.util.UUID, Long> PURGE_NEXT_TICK =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** How long (in game ticks) the anvil detection window stays open after the last tick with it open. */
    private static final long ANVIL_WINDOW_TICKS = 20L;

    /**
     * Per-player deadline (game time) until which pending rings are still looked for. Set while an anvil screen is
     * open and kept for {@link #ANVIL_WINDOW_TICKS} after it closes - closing also happens when the anvil block
     * breaks, and vanilla then returns the cursor stack to the inventory. Entries are dropped once expired, so the
     * map only ever holds players who touched an anvil in the last second.
     */
    private static final java.util.Map<java.util.UUID, Long> ANVIL_WINDOW = new java.util.concurrent.ConcurrentHashMap<>();

    private RingAffixHandler() {
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (REENTRANT.get()) {
            return;
        }
        REENTRANT.set(Boolean.TRUE);
        try {
            attackerSide(event);
            victimSide(event);
        } finally {
            REENTRANT.set(Boolean.FALSE);
        }
    }

    /** 学者: scale the experience dropped by mobs killed by a player wearing this affix. */
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        if (event.isCanceled() || !(event.getAttackingPlayer() instanceof ServerPlayer player)) {
            return;
        }
        double bonus = player.getAttributeValue(ModAttributes.EXPERIENCE_GAIN);
        if (bonus <= 0.0D) {
            return;
        }
        event.setDroppedExperience((int) Math.round(event.getDroppedExperience() * (1.0D + bonus)));
    }

    /**
     * 吸血: heal a share of the health damage actually dealt. Read from the post-damage event so
     * armour, resistance, absorption and overkill are already accounted for. The fractional part
     * is carried between hits so ordinary weapons still add up to real healing; the total healed
     * never exceeds healthDamage * share and no free point is created. THORNS (our own reflected
     * damage received) must not heal us. The attack-cooldown gate matches the other on-hit affixes.
     */
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim == attacker || event.getSource().is(DamageTypes.THORNS) || !isFullCharge(attacker)) {
            return;
        }
        double fraction = attacker.getAttributeValue(ModAttributes.LIFE_STEAL);
        if (fraction <= 0.0D || !attacker.isAlive() || attacker.getHealth() >= attacker.getMaxHealth()) {
            return;
        }
        double pooled = LEECH_CREDIT.getOrDefault(attacker.getUUID(), 0.0D)
                + event.getHealthDamage() * fraction;
        int heal = (int) Math.floor(pooled);
        double remainder = pooled - heal;
        if (remainder < 1.0E-9D) {
            LEECH_CREDIT.remove(attacker.getUUID());
        } else {
            LEECH_CREDIT.put(attacker.getUUID(), remainder);
        }
        if (heal >= 1) {
            attacker.heal(heal);
        }
    }

    /** 贪婪: one independent reroll of the loot table per kill (same idea as Apotheosis' Scavenger). */
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        double chance = player.getAttributeValue(ModAttributes.EXTRA_DROP_CHANCE);
        LivingEntity victim = event.getEntity();
        if (chance <= 0.0D || victim.getRandom().nextFloat() >= chance) {
            return;
        }
        rerollDrops(victim, event.getSource(), event.getDrops());
    }

    /**
     * Rolls the victim's loot table one more time and adds the freshly generated drops to the
     * event. Re-running the table (instead of copying existing stacks) means every random roll is
     * made anew - for example Apotheosis items get independent affixes, not two identical copies.
     * 26.1.2's public consumer overload collects the new ItemStacks directly, so no capture list or
     * reflection is needed on this version.
     */
    private static void rerollDrops(LivingEntity victim, DamageSource source, Collection<ItemEntity> drops) {
        if (!(victim.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        java.util.Optional<net.minecraft.resources.ResourceKey<
                net.minecraft.world.level.storage.loot.LootTable>> table = victim.getLootTable();
        if (table.isEmpty()) {
            return;
        }
        victim.dropFromLootTable(level, source, true, table.get(), stack -> {
            if (stack.isEmpty()) {
                return;
            }
            ItemEntity drop = new ItemEntity(level, victim.getX(), victim.getY(), victim.getZ(), stack);
            drop.setDefaultPickUpDelay();
            drops.add(drop);
        });
    }

    /** 精准 (projectile share) and 凋零 / 荼毒 (full-charge on-hit) - read from the attacker's ring. */
    private static void attackerSide(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) {
            return;
        }
        RingAffix affix = affixOf(attacker);
        if (affix == null) {
            return;
        }
        RingAffix.Prefix prefix = affix.prefix();
        double value = prefix.value(affix.rarity());
        if (prefix == RingAffix.Prefix.PRECISE) {
            // Only projectile damage (arrows, tridents, thrown potions, modded projectiles that use the tag).
            if (event.getSource().is(DamageTypeTags.IS_PROJECTILE)) {
                double bonus = attacker.getAttributeValue(ModAttributes.RANGED_DAMAGE);
                event.setAmount((float) (event.getAmount() * (1.0 + bonus)));
            }
            return;
        }
        if (prefix == RingAffix.Prefix.SKYBORNE) {
            // 凌空: full-charge hit while actually flying - ability flight (ring/creative) or elytra.
            // Requires not resting on a block, so landing with the flight toggle on does not count.
            boolean flying = !attacker.onGround()
                    && (attacker.getAbilities().flying || attacker.isFallFlying());
            if (isFullCharge(attacker) && flying) {
                double bonus = attacker.getAttributeValue(ModAttributes.SKYBORNE_DAMAGE);
                event.setAmount((float) (event.getAmount() * (1.0 + bonus)));
            }
            return;
        }
        if (prefix == RingAffix.Prefix.BONECRUSHER) {
            // 灭骸: full-charge bonus against the undead entity tag (same gate as the other on-hit affixes).
            if (isFullCharge(attacker) && isInTag(event.getEntity(), EntityTypeTags.UNDEAD)) {
                double bonus = attacker.getAttributeValue(ModAttributes.UNDEAD_DAMAGE);
                event.setAmount((float) (event.getAmount() * (1.0 + bonus)));
            }
            return;
        }
        if (prefix == RingAffix.Prefix.SHELLBREAKER) {
            // 碎壳: full-charge bonus against the arthropod entity tag; the counterpart of 灭骸.
            if (isFullCharge(attacker) && isInTag(event.getEntity(), EntityTypeTags.ARTHROPOD)) {
                double bonus = attacker.getAttributeValue(ModAttributes.ARTHROPOD_DAMAGE);
                event.setAmount((float) (event.getAmount() * (1.0 + bonus)));
            }
            return;
        }
        if (prefix == RingAffix.Prefix.FROSTBOUND) {
            // 霜冻: remember a deadline; the mixin keeps vanilla's powder-snow state alive until then,
            // after the hit itself has already set frozen ticks to the threshold and applied Slowness.
            if (isFullCharge(attacker)) {
                FrostboundHandler.applyFrostbound(event.getEntity(), affix.rarity(), (int) value);
            }
            return;
        }
        if (prefix == RingAffix.Prefix.IGNITING) {
            // 燃烧: vanilla Fire Aspect ignite + a deadline that IgnitingHandler tops the fire up to.
            if (isFullCharge(attacker)) {
                IgnitingHandler.applyIgniting(event.getEntity(), (int) value);
            }
            return;
        }
        if (prefix != RingAffix.Prefix.WITHERING && prefix != RingAffix.Prefix.VENOMOUS) {
            if (prefix == RingAffix.Prefix.SUNDERING || prefix == RingAffix.Prefix.BRITTLE) {
                shred(event, attacker, prefix, value);
            }
            return;
        }
        // Both effects share one predicate: a fully charged melee hit, so a clicker gets nothing.
        if (!isFullCharge(attacker)) {
            return;
        }
        // MobEffects.* are Holders, not MobEffect instances.
        net.minecraft.core.Holder<MobEffect> effect = prefix == RingAffix.Prefix.WITHERING
                ? MobEffects.WITHER
                : MobEffects.POISON;
        event.getEntity().addEffect(new MobEffectInstance(
                effect, prefix.durationSeconds(affix.rarity()) * 20, (int) value));
    }

    /**
     * 穿透 / 脆弱: shred a share of the target's <b>current</b> armour / max health. Both are computed from the
     * live value ({@code floor(current * pct)}), so they fade as the target wears down - strong at the start of a
     * boss fight, weaker later, exactly as specified.
     * <p>
     * 脆弱 note: the weapon damage lands on the target's <b>current</b> health in the same hit, while the max
     * health also drops, so the two compound. That is why the "max health can no longer support the current
     * health" check below can kill a target sooner than the shred alone would suggest - by design.
     */
    private static void shred(LivingIncomingDamageEvent event, ServerPlayer attacker, RingAffix.Prefix prefix,
                              double value) {
        if (!isFullCharge(attacker)) {
            return; // same anti-clicker gate as the on-hit effects
        }
        LivingEntity victim = event.getEntity();
        if (victim == attacker) {
            return;
        }
        if (prefix == RingAffix.Prefix.SUNDERING) {
            double armour = victim.getAttributeValue(Attributes.ARMOR);
            double loss = Math.floor(armour * value);
            if (loss <= 0.0) {
                return;
            }
            addStackingModifier(victim, Attributes.ARMOR, "shred_armour", -Math.min(loss, Math.max(0.0, armour)));
            // The effect is the timer: while it lasts the shredded armour stays off, and clearing it (milk, another
            // mod's cleanse) restores the armour. Players therefore have a real recovery path.
            victim.addEffect(new MobEffectInstance(ModMobEffects.SUNDERED, SunderedEffect.DURATION, 0));
            return;
        }
        // 脆弱 (user 2026-11-04): damage proportional to the target's CURRENT health instead of touching its
        // max-health attribute - simpler, immune to other mods re-setting attributes, and the "cannot hold its
        // health any more" death falls out by itself.
        float loss = (float) Math.floor(victim.getHealth() * value);
        if (loss < 1.0F) {
            return;
        }
        // 26.x: hurtServer(level, source, amount).
        victim.hurtServer((net.minecraft.server.level.ServerLevel) victim.level(),
                victim.damageSources().magic(), loss);
    }

    /**
     * Adds (or grows) one transient modifier, so repeated hits keep shrinking the same attribute instead of piling
     * up modifiers. Transient modifiers are not saved with the entity - a reload gives the target its stats back,
     * which is the behaviour we want for a per-fight debuff.
     */
    private static void addStackingModifier(LivingEntity entity, net.minecraft.core.Holder<
            net.minecraft.world.entity.ai.attributes.Attribute> attribute, String name, double delta) {
        var instance = entity.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        // 26.x: Identifier instead of ResourceLocation.
        net.minecraft.resources.Identifier id =
                net.minecraft.resources.Identifier.fromNamespaceAndPath(FlightRingMod.MODID, name);
        net.minecraft.world.entity.ai.attributes.AttributeModifier existing = instance.getModifier(id);
        double total = delta + (existing == null ? 0.0 : existing.amount());
        if (existing != null) {
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                id, total, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
    }

    /** 荆棘: reflects a share of the attacker's attack power back at them. */
    private static void victimSide(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) {
            return;
        }
        // Thorns damage itself must not reflect again, or two ring wearers would ping-pong forever.
        if (event.getSource().is(DamageTypes.THORNS)) {
            return;
        }
        RingAffix affix = affixOf(victim);
        if (affix == null || affix.prefix() != RingAffix.Prefix.THORNED) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == victim) {
            return;
        }
        double reflect = victim.getAttributeValue(ModAttributes.THORNS_DAMAGE)
                * attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (reflect <= 0.0) {
            return;
        }
        // 26.x: ServerPlayer#serverLevel() is gone; level() is already the ServerLevel on the server.
        attacker.hurtServer((net.minecraft.server.level.ServerLevel) victim.level(),
                victim.damageSources().thorns(victim), (float) reflect);
    }

    /**
     * Settles a pending ring that appears on the player's <b>cursor</b>.
     * <p>
     * A normal left click in the anvil hands the result to the cursor, and it is not in any inventory slot while
     * the take event runs - so the take-time scan cannot see it and the ring would stay plain. Checking the
     * carried stack once per tick covers that, and also covers dropping it out of the GUI (by then it is already
     * rolled, so the pickup fallback does not roll a second time).
     */
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long now = player.level().getGameTime();
        tickPurging(player, now);
        // Fallback, once a second: the primary cleanup is SunderedEffect#removeAttributeModifiers (fired once when
        // the debuff ends, no cost while it lasts). If some mod removed the effect in a way that skipped it, this
        // drops the shredded armour anyway. One effect lookup per second per player.
        if (player.tickCount % 20 == 0 && !player.hasEffect(ModMobEffects.SUNDERED)) {
            var armour = player.getAttribute(Attributes.ARMOR);
            if (armour != null) {
                armour.removeModifier(SunderedEffect.SHRED_ARMOUR_ID);
            }
        }
        net.minecraft.world.inventory.AbstractContainerMenu menu = player.containerMenu;
        if (menu instanceof net.minecraft.world.inventory.AnvilMenu) {
            // Inside the anvil: settle every tick, so taking the result feels instant. The 1s window below is
            // armed here so that leaving (including the anvil block breaking, which closes the GUI) still gets a
            // short detection window.
            ANVIL_WINDOW.put(player.getUUID(), now + ANVIL_WINDOW_TICKS);
            settleCarried(player);
            return;
        }
        Long until = ANVIL_WINDOW.get(player.getUUID());
        if (until == null || now > until) {
            ANVIL_WINDOW.remove(player.getUUID());
            return; // no anvil activity recently: no scanning at all
        }
        settleCarried(player);
        settleInventory(player);
    }

    /**
     * 净化: while a Purging ring sits in the flight Curios slot (no flight required), remove one
     * random HARMFUL potion effect every interval seconds. Beneficial and neutral effects are left
     * untouched. The timer starts a full interval after equipping and also resets on empty procs,
     * so it neither bursts on equip nor spams scans every tick.
     */
    private static void tickPurging(ServerPlayer player, long now) {
        RingAffix affix = affixOf(player);
        if (affix == null || affix.prefix() != RingAffix.Prefix.PURGING) {
            PURGE_NEXT_TICK.remove(player.getUUID());
            return;
        }
        long intervalTicks = Math.round(affix.prefix().value(affix.rarity()) * 20L);
        Long next = PURGE_NEXT_TICK.get(player.getUUID());
        if (next == null) {
            PURGE_NEXT_TICK.put(player.getUUID(), now + intervalTicks);
            return;
        }
        if (now < next) {
            return;
        }
        PURGE_NEXT_TICK.put(player.getUUID(), now + intervalTicks);
        List<net.minecraft.core.Holder<MobEffect>> harmful = new ArrayList<>();
        for (MobEffectInstance instance : player.getActiveEffects()) {
            if (instance.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                harmful.add(instance.getEffect());
            }
        }
        if (!harmful.isEmpty()) {
            player.removeEffect(harmful.get(player.getRandom().nextInt(harmful.size())));
        }
    }

    private static void settleCarried(ServerPlayer player) {
        ItemStack carried = player.containerMenu.getCarried();
        if (!carried.isEmpty() && carried.has(ModDataComponents.PENDING_REFORGE.get())) {
            RingAnvilHandler.rollIfPending(carried, player);
        }
    }

    private static void settleInventory(ServerPlayer player) {
        // 26.x: Inventory#items is private; getNonEquipmentItems() is the main inventory.
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (RingAnvilHandler.rollIfPending(stack, player)) {
                return;
            }
        }
    }

    /**
     * 破甲: drop the accumulated armour shred when the debuff really goes away. Two events are needed because
     * NeoForge splits them: {@code Expired} for running out, {@code Remove} for a manual removal (milk, another
     * mod's cleanse). Both are global, so mobs and players are treated exactly alike.
     * <p>
     * Deliberately <b>not</b> {@code MobEffect#removeAttributeModifiers}: vanilla calls that whenever an existing
     * effect is refreshed, which happens on every hit and wiped the shred immediately.
     */
    public static void onEffectExpired(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Expired event) {
        clearSundered(event.getEntity(), event.getEffectInstance());
    }

    public static void onEffectRemoved(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Remove event) {
        clearSundered(event.getEntity(), event.getEffectInstance());
    }

    private static void clearSundered(LivingEntity entity,
                                      net.minecraft.world.effect.MobEffectInstance instance) {
        if (instance == null || !instance.is(ModMobEffects.SUNDERED)) {
            return;
        }
        var armour = entity.getAttributes().getInstance(Attributes.ARMOR);
        if (armour != null) {
            armour.removeModifier(SunderedEffect.SHRED_ARMOUR_ID);
        }
    }

    /** The affix of the ring the player has equipped, or {@code null}. */
    private static RingAffix affixOf(ServerPlayer player) {
        ItemStack ring = CuriosCompat.findRingInSlot(player);
        return ring.get(ModDataComponents.RING_AFFIX.get());
    }

    /** Whether the vanilla attack cooldown is full - the "no auto-clicker" rule. */
    private static boolean isFullCharge(ServerPlayer player) {
        return player.getAttackStrengthScale(0.5F) >= 1.0F;
    }

    /** Entity-type tag test: 26.1.2's Entity implements TypedInstance and has is(tag) directly. */
    private static boolean isInTag(LivingEntity entity,
                                   net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> tag) {
        return entity.is(tag);
    }
}

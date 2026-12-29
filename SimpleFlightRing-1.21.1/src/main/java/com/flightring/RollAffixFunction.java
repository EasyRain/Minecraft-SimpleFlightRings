package com.flightring;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;

/**
 * Rolls a random affix onto a ring taken from a structure chest with a configurable chance
 * ({@code affixRingChance} in the global loot config, default 20%), and randomises the durability of
 * <b>every</b> dropped ring - affixed or plain. Rings that fail the affix chance stay plain (no affix
 * component) but still receive random durability; they do not stay at full durability.
 * <p>
 * The prefix is uniform over all entries; the rarity uses the <b>chest</b> weights, so it is capped at
 * {@code LEGENDARY} ({@code SACRED} can only be rolled at an anvil). Durability lands anywhere from "almost
 * broken" to full - {@code damage in [0, maxDamage - 1]} - which is what makes a good find worth repairing
 * and keeps a max-durability roll possible. Rings with the {@code INDESTRUCTIBLE} component are left alone
 * (they have no durability bar at all).
 * <p>
 * Referenced from the loot table as {@code simpleflightring:roll_affix}.
 */
public final class RollAffixFunction implements LootItemFunction {

    public static final RollAffixFunction INSTANCE = new RollAffixFunction();
    public static final MapCodec<RollAffixFunction> CODEC = MapCodec.unit(INSTANCE);

    private RollAffixFunction() {
    }

    @Override
    public net.minecraft.world.level.storage.loot.functions.LootItemFunctionType<? extends LootItemFunction> getType() {
        return ModLootFunctions.ROLL_AFFIX.get();
    }

    @Override
    public ItemStack apply(ItemStack stack, LootContext lootContext) {
        if (!(stack.getItem() instanceof FlightRingItem)) {
            return stack;
        }
        RandomSource random = lootContext.getRandom();
        double affixChance = FlightRingLootConfig.AFFIX_RING_CHANCE.get();
        boolean withAffix = affixChance >= 1.0D
                || (affixChance > 0.0D && random.nextFloat() < affixChance);
        if (withAffix) {
            RingAffix.Prefix[] prefixes = RingAffix.Prefix.values();
            RingAffix.Prefix prefix = prefixes[random.nextInt(prefixes.length)];
            RingAffix.Rarity rarity = RingAffix.rollRarity(random, false);
            stack.set(ModDataComponents.RING_AFFIX.get(), new RingAffix(prefix, rarity));
        }
        // Durability is randomised for every dropped ring, whether or not it got an affix.
        int maxDamage = stack.getMaxDamage();
        if (maxDamage > 1 && !stack.has(ModDataComponents.INDESTRUCTIBLE.get())) {
            stack.setDamageValue(random.nextInt(maxDamage));
        }
        return stack;
    }
}

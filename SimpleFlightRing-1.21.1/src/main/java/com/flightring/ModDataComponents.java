package com.flightring;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Data components added by this mod. {@link #INDESTRUCTIBLE} marks a flight
 * ring forged with the Indestructible Core: it never loses durability, its
 * tooltip shows infinite flight time and the HUD countdown is hidden.
 * {@link #INTRINSIC_ENCHANTMENTS} holds the special rings' built-in enchantments:
 * they are kept outside the vanilla enchantments component, so they cannot be
 * removed (grindstone, ...) - see {@code EnchantmentHelperMixin}.
 * {@link #RING_ENERGY} is the energy pool of the linked rings (Magic Lining) and
 * is absent while that pool is full - see {@link RingEnergy}.
 */
public class ModDataComponents {

    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, FlightRingMod.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> INDESTRUCTIBLE =
            COMPONENTS.registerComponentType("indestructible", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<IntrinsicEnchants>> INTRINSIC_ENCHANTMENTS =
            COMPONENTS.registerComponentType("intrinsic_enchantments", builder -> builder
                    .persistent(IntrinsicEnchants.CODEC)
                    .networkSynchronized(IntrinsicEnchants.STREAM_CODEC));

    /** Remaining energy of a linked ring; the component is absent while the pool is full. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> RING_ENERGY =
            COMPONENTS.registerComponentType("ring_energy", builder -> builder
                    .persistent(Codec.FLOAT)
                    .networkSynchronized(ByteBufCodecs.FLOAT));

    /**
     * The random affix of a ring found in loot or reforged at an anvil: {@code {prefix, rarity}} only -
     * the numbers are derived from {@link RingAffix}'s tables, so rebalancing them also rebalances
     * rings players already own, and an upgrade only has to copy this component.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RingAffix>> RING_AFFIX =
            COMPONENTS.registerComponentType("ring_affix", builder -> builder
                    .persistent(RingAffix.CODEC)
                    .networkSynchronized(RingAffix.STREAM_CODEC));

    /**
     * Marks a ring the anvil is about to reforge: the preview shows a plain ring with this marker, and the
     * affix is rolled only once the player takes the result (see {@link RingAnvilHandler}). It also carries the
     * roll mode and the affix the ring had, so a directed reforge stone can keep the half it does not reroll.
     * Never survives a reforge, so it is not meant to be stored anywhere else.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PendingReforge>> PENDING_REFORGE =
            COMPONENTS.registerComponentType("pending_reforge", builder -> builder
                    .persistent(PendingReforge.CODEC)
                    .networkSynchronized(PendingReforge.STREAM_CODEC));

    /**
     * Which half a reforge stone rerolls (see {@link ReforgeMode}). Absent on a stone means
     * {@link ReforgeMode#BOTH}, i.e. the classic behaviour, so ordinary stones need no component at all.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ReforgeMode>> REFORGE_MODE =
            COMPONENTS.registerComponentType("reforge_mode", builder -> builder
                    .persistent(ReforgeMode.CODEC)
                    .networkSynchronized(ReforgeMode.STREAM_CODEC));

    /**
     * Ticks until the wearer of this ring can be saved again by 重生. Absent = ready. Kept as plain ticks (the
     * server decrements it once per tick) so the client can draw the charge bar without needing a time source.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> REBIRTH_CHARGE =
            COMPONENTS.registerComponentType("rebirth_charge", builder -> builder
                    .persistent(Codec.LONG)
                    .networkSynchronized(ByteBufCodecs.VAR_LONG));

    /**
     * Sculk relic ring quest step: the damaged sculk ring has absorbed a Warden's soul,
     * so it glints and can finally be forged into the working ring (see
     * {@link SculkRingQuest} and the {@code sculk_flight_ring} recipe). Absent means the
     * ring is still hungry, i.e. the first step of the quest.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> WARDEN_SOUL =
            COMPONENTS.registerComponentType("warden_soul", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    /**
     * Miner relic ring quest step: the damaged miner ring was thrown into a blast and got
     * reforged by it (see {@link MinerRingQuest}), so only the missing material has to be
     * added now (8 iron ingots, the {@code miner_flight_ring} recipe). Absent means the ring
     * is still waiting for its explosion.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> BLAST_FORGED =
            COMPONENTS.registerComponentType("blast_forged", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    /**
     * Emerald relic ring quest step: the damaged emerald ring was carried through a won raid
     * (see {@link EmeraldRingQuest}), so it remembers the old hero's light and only the new
     * vessel is missing (8 emeralds around it, the {@code emerald_flight_ring} recipe).
     * Absent means the ring is still asleep.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> HERO_CHARGED =
            COMPONENTS.registerComponentType("hero_charged", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    /**
     * Hero of the Village strength of an emerald ring: 1..5, exactly the level of the raid the
     * ring was carried through (the same 1..5 an ominous bottle / bad omen gives). It lives on
     * the damaged ring while it waits for its vessel and on the working ring afterwards, where
     * {@link EmeraldHeroAbility} turns it into the buff's amplifier. Absent means level 1.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> HERO_LEVEL =
            COMPONENTS.registerComponentType("hero_level", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * Ocean relic ring quest step: the damaged ocean ring was carried while an Elder Guardian
     * was slain (see {@link OceanRingQuest}), so the sleeping guardian acknowledged it and only the new
     * vessel is missing (a heart of the sea, prismarine shards and a nautilus shell - see the
     * {@code ocean_flight_ring} recipe). Absent means the ring is still waiting for the deep.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> GUARDIAN_ACKNOWLEDGED =
            COMPONENTS.registerComponentType("guardian_acknowledged", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    /**
     * Raid relic ring quest step: the damaged raid ring was carried through the illager will's
     * trial - three iron golems inside sixty seconds (see {@link RaidRingQuest}) - so only the
     * totem is missing now (the {@code repair_damaged_raid_flight_ring} recipe). Absent means the
     * will is still weighing the wearer up.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> ILLAGER_ACKNOWLEDGED =
            COMPONENTS.registerComponentType("illager_acknowledged", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    /**
     * Infernal relic ring quest step: the damaged infernal ring was carried while a Wither died
     * (see {@link InfernalRingQuest}), so it has swallowed the Wither's death flame and only the
     * quench is missing now: thrown into lava it is forged into the working ring. Absent means the
     * ring is still asleep.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> WITHER_CHARGED =
            COMPONENTS.registerComponentType("wither_charged", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    /**
     * Totem charges of a raid ring: 0..{@link RaidCharges#MAX}, up to
     * {@link RaidCharges#PER_TOTEM} per totem of undying crafted into it. One charge is spent
     * every time the ring saves the wearer's life, exactly like a totem of undying would have
     * been. Absent means empty.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RAID_CHARGES =
            COMPONENTS.registerComponentType("raid_charges", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * Ender relic ring quest step: the damaged ender ring was carried while the Ender Dragon died
     * (see {@link EnderRingQuest}), so it has taken the dragon's own place and only the new vessel
     * is missing: ender pearls above, below and to both sides, shulker shells in the corners (the
     * {@code ender_flight_ring} recipe). Absent means the ring is still waiting for the dragon.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> DRAGON_CHARGED =
            COMPONENTS.registerComponentType("dragon_charged", builder -> builder
                    .persistent(Unit.CODEC)
                    .networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));

    private ModDataComponents() {
    }
}

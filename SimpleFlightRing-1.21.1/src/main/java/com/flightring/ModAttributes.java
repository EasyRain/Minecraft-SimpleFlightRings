package com.flightring;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.PercentageAttribute;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The mod's own attributes. Besides {@link #DODGE_CHANCE} (the fallback when ApothicAttributes'
 * dodge attribute is absent), these expose the non-vanilla stat bonuses of random affixes as real
 * player attributes, plus the maximum energy of the worn Allthemodium linked ring.
 * ApothicAttributes' Attributes GUI iterates every registered attribute and shows each one on the
 * player, so simply registering them and putting the ring's modifiers on the player (through
 * Curios for the worn-ring damage stats, through {@link FlightHandler} for the carried-anywhere
 * flight stats, through {@link MagicLiningHandler} for the linked rings' energy) makes them
 * visible there with the right formatting. The mod still has no compile-time or runtime dependency
 * on ApothicAttributes.
 * <p>
 * A registered attribute only exists on an entity if that entity's attribute supplier has it,
 * so every attribute must also be added to the player (see {@link #onEntityAttributeModification}).
 */
public final class ModAttributes {

    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, FlightRingMod.MODID);

    /**
     * "Dodge Chance", registered as {@code simpleflightring:dodge_chance}: a NeoForge
     * {@code PercentageAttribute} (0..1, so +0.25 reads as "+25%") with exactly the range the
     * mythic one uses, so the two are interchangeable. Its translation key is the plain
     * attribute id (like every non-vanilla attribute), see the lang files.
     */
    public static final DeferredHolder<Attribute, Attribute> DODGE_CHANCE = ATTRIBUTES.register(
            "dodge_chance",
            () -> new PercentageAttribute("simpleflightring:dodge_chance", 0.0D, 0.0D, 1.0D).setSyncable(true));

    /** 精准: projectile damage bonus (0.27 = +27%), applied by RingAffixHandler. */
    public static final DeferredHolder<Attribute, Attribute> RANGED_DAMAGE = ATTRIBUTES.register(
            "ranged_damage",
            () -> new PercentageAttribute("simpleflightring:ranged_damage", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 荆棘: share of the attacker's attack damage reflected back (0.45 = 45%). */
    public static final DeferredHolder<Attribute, Attribute> THORNS_DAMAGE = ATTRIBUTES.register(
            "thorns_damage",
            () -> new PercentageAttribute("simpleflightring:thorns_damage", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 凌空: damage bonus while actually flying or elytra-gliding (0.35 = +35%). */
    public static final DeferredHolder<Attribute, Attribute> SKYBORNE_DAMAGE = ATTRIBUTES.register(
            "skyborne_damage",
            () -> new PercentageAttribute("simpleflightring:skyborne_damage", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 灭骸: extra damage against the undead tag (0.50 = +50%). */
    public static final DeferredHolder<Attribute, Attribute> UNDEAD_DAMAGE = ATTRIBUTES.register(
            "undead_damage",
            () -> new PercentageAttribute("simpleflightring:undead_damage", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 碎壳: extra damage against the arthropod tag (0.50 = +50%). */
    public static final DeferredHolder<Attribute, Attribute> ARTHROPOD_DAMAGE = ATTRIBUTES.register(
            "arthropod_damage",
            () -> new PercentageAttribute("simpleflightring:arthropod_damage", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 学者: extra experience from mobs killed by the wearer (0.75 = +75%). */
    public static final DeferredHolder<Attribute, Attribute> EXPERIENCE_GAIN = ATTRIBUTES.register(
            "experience_gain",
            () -> new PercentageAttribute("simpleflightring:experience_gain", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 吸血: share of actual health damage dealt that is healed back (0.05 = 5%). */
    public static final DeferredHolder<Attribute, Attribute> LIFE_STEAL = ATTRIBUTES.register(
            "life_steal",
            () -> new PercentageAttribute("simpleflightring:life_steal", 0.0D, 0.0D, 1.0D).setSyncable(true));

    /** 贪婪: chance that a kill's drops are rolled one extra time (0.75 = 75%). */
    public static final DeferredHolder<Attribute, Attribute> EXTRA_DROP_CHANCE = ATTRIBUTES.register(
            "extra_drop_chance",
            () -> new PercentageAttribute("simpleflightring:extra_drop_chance", 0.0D, 0.0D, 1.0D).setSyncable(true));

    /** 敛息: mob detection range reduction while flying (0.60 = -60%; capped below 1 so never zero). */
    public static final DeferredHolder<Attribute, Attribute> MOB_DETECTION_REDUCTION = ATTRIBUTES.register(
            "mob_detection_reduction",
            () -> new PercentageAttribute("simpleflightring:mob_detection_reduction", 0.0D, 0.0D, 0.9D).setSyncable(true));

    /** 云行: horizontal flight speed bonus (0.45 = +45%); mirrored from the active ring every tick. */
    public static final DeferredHolder<Attribute, Attribute> FLIGHT_SPEED = ATTRIBUTES.register(
            "flight_speed",
            () -> new PercentageAttribute("simpleflightring:flight_speed", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 乘云: vertical flight speed bonus (2.0 = +200%); mirrored from the active ring every tick. */
    public static final DeferredHolder<Attribute, Attribute> VERTICAL_FLIGHT_SPEED = ATTRIBUTES.register(
            "vertical_flight_speed",
            () -> new PercentageAttribute("simpleflightring:vertical_flight_speed", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 续航: share of continuous-flight durability use saved (0.72 = 72%); mirrored every tick. */
    public static final DeferredHolder<Attribute, Attribute> FLIGHT_ENDURANCE = ATTRIBUTES.register(
            "flight_endurance",
            () -> new PercentageAttribute("simpleflightring:flight_endurance", 0.0D, 0.0D, 1.0D).setSyncable(true));

    /** Energy pool size of the worn linked ring, after Arcane Amplification (flat number). */
    public static final DeferredHolder<Attribute, Attribute> RING_ENERGY_MAX = ATTRIBUTES.register(
            "ring_energy_max",
            () -> new RangedAttribute("simpleflightring:ring_energy_max", 0.0D, 0.0D, 1000000.0D).setSyncable(true));

    private ModAttributes() {
    }

    /** Attributes have to be part of an entity type's supplier to be applied to it. */
    public static void onEntityAttributeModification(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, DODGE_CHANCE);
        event.add(EntityType.PLAYER, RANGED_DAMAGE);
        event.add(EntityType.PLAYER, THORNS_DAMAGE);
        event.add(EntityType.PLAYER, SKYBORNE_DAMAGE);
        event.add(EntityType.PLAYER, UNDEAD_DAMAGE);
        event.add(EntityType.PLAYER, ARTHROPOD_DAMAGE);
        event.add(EntityType.PLAYER, EXPERIENCE_GAIN);
        event.add(EntityType.PLAYER, LIFE_STEAL);
        event.add(EntityType.PLAYER, EXTRA_DROP_CHANCE);
        event.add(EntityType.PLAYER, MOB_DETECTION_REDUCTION);
        event.add(EntityType.PLAYER, FLIGHT_SPEED);
        event.add(EntityType.PLAYER, VERTICAL_FLIGHT_SPEED);
        event.add(EntityType.PLAYER, FLIGHT_ENDURANCE);
        event.add(EntityType.PLAYER, RING_ENERGY_MAX);
    }

    /**
     * Mirror one affix-driven flight stat onto the player's attribute map with a transient,
     * id-stable modifier (so it stays in sync with the active ring wherever that ring is carried
     * and shows up in attribute UIs). Does nothing while the amount is unchanged; removing the
     * ring (amount &lt;= 0) removes our modifier again.
     */
    public static void syncTransientBonus(Player player, Holder<Attribute> attribute, String idPath, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(FlightRingMod.MODID, idPath);
        AttributeModifier existing = instance.getModifier(id);
        if (amount <= 0.0D) {
            if (existing != null) {
                instance.removeModifier(id);
            }
            return;
        }
        if (existing != null && Math.abs(existing.amount() - amount) < 1.0E-9D) {
            return;
        }
        if (existing != null) {
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
    }
}

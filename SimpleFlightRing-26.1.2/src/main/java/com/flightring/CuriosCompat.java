package com.flightring;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import top.theillusivec4.curios.api.CurioAttributeModifiers;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/**
 * Optional Curios API integration.
 * <p>
 * This class must only be touched when Curios is actually loaded (see {@link #isLoaded()}),
 * so that the mod keeps working without the dependency.
 */
public final class CuriosCompat {

    /** Identifier of the extra "flight ring" slot type. */
    public static final String SLOT_ID = "flight_ring";

    private static boolean registered = false;

    private CuriosCompat() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded("curios");
    }

    /** Registers the curio behavior (right-click equipping) for every ring. */
    public static void register() {
        if (registered) {
            return;
        }
        for (var ring : ModItems.ALL) {
            CuriosApi.registerCurio(ring.get(), new ICurioItem() {
                /**
                 * Curios defaults this to {@code false} ({@code ICurio#canEquipFromUse}), and its
                 * right-click handler ({@code CuriosCommonEvents#curioRightClick}) only equips a
                 * stack when this returns true - so without the override a ring could only be put
                 * into the slot through the Curios menu, never by right-clicking it.
                 * <p>
                 * Unconditional on purpose: right-clicking with a ring equips it, just like any other
                 * curio, whether the player aims at air or at a block.
                 */
                @Override
                public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
                    return true;
                }

                @Override
                public void onEquipFromUse(SlotContext slotContext, ItemStack stack) {
                    // Curios 15.x plays the equip sound whenever the slot content is
                    // synchronized (e.g. while the Curios menu is open). The flight ring's
                    // durability changes every second while flying, which would trigger the
                    // sound once per second. Suppress it here.
                }

                @Override
                public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
                    // Only play the equip sound when a different item is actually put into
                    // the slot; pure data changes (durability drain) stay silent.
                    if (!ItemStack.isSameItem(prevStack, stack)) {
                        ICurioItem.super.onEquip(slotContext, prevStack, stack);
                    }
                }

                /**
                 * Attribute bonuses granted while the ring is worn.
                 * <p>
                 * Curios 15 collects curio attributes through the STATIC
                 * {@code ICurioItem#forEachModifier(stack, slotContext, consumer)}, which only
                 * looks at the {@code curios:attribute_modifiers} component and - when that
                 * component is absent - at this method. Overriding the legacy instance
                 * {@code getAttributeModifiers(SlotContext, Identifier, ItemStack)} does
                 * nothing here: both the per-tick attribute application and the tooltip use
                 * the static path, so the bonuses must come from this method.
                 * <p>
                 * Three kinds of rings have something to hand over:
                 * <ul>
                 *   <li><b>linked rings</b> (the AllTheModium chain): armour, toughness, attack
                 *       damage and reach, see {@link RingBonuses};</li>
                 *   <li><b>relic rings</b>: their own mix of armour, toughness, damage, attack
                 *       speed, movement speed, max health, reach, luck and dodge, see
                 *       {@link RelicBonuses}. The dodge goes to the mythic
                 *       {@code apothic_attributes:dodge_chance} when that mod is installed and to
                 *       our own {@link ModAttributes#DODGE_CHANCE} otherwise (see
                 *       {@link ApothicAttributesCompat#dodgeTarget()}) - either way Curios lists
                 *       it on the tooltip and exactly one handler rolls it;</li>
                 *   <li><b>ocean</b>: the submerged mining speed (vanilla multiplies the mining
                 *       speed by 0.2 whenever the eyes are in water, so +0.8 brings it back to
                 *       1.0 - no slowdown underwater).</li>
                 * </ul>
                 */
                @Override
                public CurioAttributeModifiers getDefaultCurioAttributeModifiers(ItemStack stack) {
                    FlightRingItem item = stack.getItem() instanceof FlightRingItem ringItem ? ringItem : null;
                    boolean usable = item != null && item.isUsable(stack);
                    RingBonuses bonuses = usable ? item.getBonuses() : null;
                    RelicBonuses relicBonuses = usable ? item.getRelicBonuses() : null;
                    boolean underwaterMining = usable && item.hasAbility(RingAbility.OCEAN_FAVORED);
                    // Random affix (loot / reforged rings): only the plain attribute prefixes give
                    // anything here, the event-driven ones are handled by their own hooks.
                    RingAffix affix = usable ? stack.get(ModDataComponents.RING_AFFIX.get()) : null;
                    if (bonuses == null && relicBonuses == null && !underwaterMining && affix == null) {
                        return CurioAttributeModifiers.EMPTY;
                    }
                    CurioAttributeModifiers.Builder builder = CurioAttributeModifiers.builder();
                    if (bonuses != null) {
                        bonuses.attributeModifiers()
                                .forEach((attribute, modifier) -> builder.addModifier(attribute, modifier, SLOT_ID));
                    }
                    if (relicBonuses != null) {
                        relicBonuses.attributeModifiers(ApothicAttributesCompat.dodgeTarget())
                                .forEach((attribute, modifier) -> builder.addModifier(attribute, modifier, SLOT_ID));
                    }
                    if (affix != null) {
                        for (RingAffix.Change change : affix.attributeChanges()) {
                            builder.addModifier(change.attribute(), new AttributeModifier(
                                    Identifier.fromNamespaceAndPath(FlightRingMod.MODID, change.id()),
                                    change.amount(), change.operation()), SLOT_ID);
                        }
                    }
                    if (underwaterMining) {
                        builder.addModifier(Attributes.SUBMERGED_MINING_SPEED, new AttributeModifier(
                                Identifier.fromNamespaceAndPath(FlightRingMod.MODID, "ocean_submerged_mining"),
                                OceanFavoredAbility.submergedMiningBonus(), AttributeModifier.Operation.ADD_VALUE), SLOT_ID);
                    }
                    return builder.build().withTooltip(true);
                }
            });
        }
        registered = true;
    }

    /** Returns the ring equipped in the flight ring slot, or {@link ItemStack#EMPTY}. */
    public static ItemStack findRingInSlot(Player player) {
        return CuriosApi.getCuriosInventory(player)
                .flatMap(handler -> handler.findCurio(SLOT_ID, 0))
                .map(SlotResult::stack)
                .orElse(ItemStack.EMPTY);
    }
}

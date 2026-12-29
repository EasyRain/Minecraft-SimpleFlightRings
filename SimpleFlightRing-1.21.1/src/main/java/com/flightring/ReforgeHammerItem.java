package com.flightring;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;

/**
 * The Reforge Hammer: right-click in the air (or on anything) opens our own two-slot reforge menu. The menu
 * consumes one reforge stone from its lower slot and charges the same 10 levels as the anvil reforge.
 * <p>
 * Also doubles as a mining tool with <b>wooden tool mining tier</b> and <b>Silk Touch</b>:
 * <ul>
 *   <li>The {@code TOOL} component mirrors vanilla's wooden pickaxe rules (mines &amp; drops
 *       {@code #minecraft:mineable/pickaxe}, denies drops on {@code #minecraft:incorrect_for_wooden_tool}
 *       such as iron/diamond ore, speed 2.0 on pickaxe blocks, 1.0 default), with {@code damagePerBlock = 0}
 *       so mining never wears the hammer.</li>
 *   <li>Silk Touch is kept as a real enchantment on the stack (level 1): vanilla block loot tables test
 *       {@code minecraft:match_tool} for enchantments on {@code LootContextParams.TOOL}, so Silk Touch block
 *       drops (and its zero-experience behaviour) work automatically with no custom drop code.</li>
 * </ul>
 */
public class ReforgeHammerItem extends Item {

    private static final Tool WOOD_MINING_TOOL = createWoodMiningTool();

    public ReforgeHammerItem(Properties properties) {
        super(properties.component(DataComponents.TOOL, WOOD_MINING_TOOL)
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false));
    }

    private static Tool createWoodMiningTool() {
        Tool wooden = Tiers.WOOD.createToolProperties(BlockTags.MINEABLE_WITH_PICKAXE);
        return new Tool(wooden.rules(), wooden.defaultMiningSpeed(), 0);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (!level.isClientSide()) {
            ensureSilkTouch(stack, level);
        }
    }

    /** Keeps Silk Touch functional for match_tool loot, but hides both its glint and its tooltip line. */
    private static void ensureSilkTouch(ItemStack stack, Level level) {
        Holder.Reference<Enchantment> silkTouch = level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SILK_TOUCH);
        if (stack.getEnchantments().getLevel(silkTouch) < 1) {
            stack.enchant(silkTouch, 1);
        }
        ItemEnchantments current = stack.getEnchantments();
        ItemEnchantments hidden = current.withTooltip(false);
        if (!hidden.equals(current)) {
            stack.set(DataComponents.ENCHANTMENTS, hidden);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.simpleflightring.reforge_hammer.tooltip.1")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.simpleflightring.reforge_hammer.tooltip.2")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new SimpleMenuProvider(
                    (id, inventory, p) -> new ReforgeHammerMenu(id, inventory),
                    Component.translatable("container.simpleflightring.reforge_hammer")));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}

package com.flightring;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

/**
 * The Reforge Hammer: right-click in the air (or on anything) opens our own two-slot reforge menu. The menu
 * consumes one reforge stone from its lower slot and charges the same 10 levels as the anvil reforge.
 * <p>
 * Also doubles as a mining tool with <b>wooden tool mining tier</b> and <b>Silk Touch</b>:
 * <ul>
 *   <li>The {@code TOOL} component mirrors vanilla's wooden tool rules (mines &amp; drops
 *       {@code #minecraft:mineable/pickaxe}, denies drops on {@code #minecraft:incorrect_for_wooden_tool}
 *       such as iron/diamond ore, speed 2.0 on pickaxe blocks, 1.0 default), with {@code damagePerBlock = 0}
 *       so mining never wears the hammer, and {@code canDestroyBlocksInCreative = true}.</li>
 *   <li>Silk Touch is kept as a real enchantment on the stack (level 1): vanilla block loot tables test
 *       {@code minecraft:match_tool} for enchantments on {@code LootContextParams.TOOL}, so Silk Touch block
 *       drops (and its zero-experience behaviour) work automatically with no custom drop code.</li>
 * </ul>
 */
public class ReforgeHammerItem extends Item {

    private static final Tool WOOD_MINING_TOOL = createWoodMiningTool();

    public ReforgeHammerItem(Properties properties) {
        super(properties.component(DataComponents.TOOL, WOOD_MINING_TOOL)
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false)
                .component(DataComponents.TOOLTIP_DISPLAY,
                        TooltipDisplay.DEFAULT.withHidden(DataComponents.ENCHANTMENTS, true)));
    }

    private static Tool createWoodMiningTool() {
        var lookup = BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.BLOCK);
        return new Tool(
                java.util.List.of(
                        Tool.Rule.deniesDrops(lookup.getOrThrow(ToolMaterial.WOOD.incorrectBlocksForDrops())),
                        Tool.Rule.minesAndDrops(lookup.getOrThrow(BlockTags.MINEABLE_WITH_PICKAXE),
                                ToolMaterial.WOOD.speed())),
                1.0F, 0, true);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        super.inventoryTick(stack, level, entity, slot);
        ensureSilkTouch(stack, level);
    }

    private static void ensureSilkTouch(ItemStack stack, Level level) {
        Holder.Reference<Enchantment> silkTouch = level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SILK_TOUCH);
        if (stack.getEnchantments().getLevel(silkTouch) < 1) {
            stack.enchant(silkTouch, 1);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                net.minecraft.world.item.component.TooltipDisplay tooltipDisplay,
                                java.util.function.Consumer<Component> tooltipAdder,
                                net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltipDisplay, tooltipAdder, flag);
        tooltipAdder.accept(Component.translatable("item.simpleflightring.reforge_hammer.tooltip.1")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("item.simpleflightring.reforge_hammer.tooltip.2")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new SimpleMenuProvider(
                    (id, inventory, p) -> new ReforgeHammerMenu(id, inventory),
                    Component.translatable("container.simpleflightring.reforge_hammer")));
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }
}

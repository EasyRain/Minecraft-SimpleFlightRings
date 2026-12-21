package com.flightring;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The Reforge Hammer: right-click in the air (or on anything) opens our own two-slot reforge menu. The menu
 * consumes one reforge stone from its lower slot and charges the same 10 levels as the anvil reforge.
 */
public class ReforgeHammerItem extends Item {

    public ReforgeHammerItem(Properties properties) {
        super(properties);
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

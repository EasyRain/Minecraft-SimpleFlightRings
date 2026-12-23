package com.flightring;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Two reforge slots and one server-validated button. Never previews the roll: the affix is rolled only when
 * the button is pressed. Closing the menu returns both slots to the player (or drops them if the inventory is
 * full). The anvil path stays untouched; both call {@link RingAnvilHandler#rollAffix}.
 */
public class ReforgeHammerMenu extends AbstractContainerMenu {

    public static final int BUTTON_REFORGE = 0;
    public static final int SLOT_RING = 0;
    public static final int SLOT_STONE = 1;
    /** Screen geometry shared with {@link ReforgeHammerScreen} and the GUI texture (176x198 visible panel). */
    public static final int IMAGE_WIDTH = 176;
    public static final int IMAGE_HEIGHT = 198;
    public static final int TITLE_LABEL_Y = 5;
    public static final int INVENTORY_LABEL_Y = 103;
    public static final int SLOT_X = 79;
    public static final int SLOT_RING_Y = 24;
    public static final int SLOT_STONE_Y = 52;
    public static final int BUTTON_X = 55;
    public static final int BUTTON_Y = 74;
    public static final int BUTTON_WIDTH = 66;
    public static final int BUTTON_HEIGHT = 20;
    private static final int PLAYER_INV_Y = 116;
    private static final int HOTBAR_Y = 174;
    private static final int PLAYER_SLOT_START = 2;
    private static final int PLAYER_INV_END = 38;
    /** Menu data slots: a result version counter and the packed (prefix, rarity) that was rolled. */
    public static final int DATA_RESULT_VERSION = 0;
    public static final int DATA_RESULT_AFFIX = 1;
    public static final int NO_RESULT = -1;

    private final Container container;
    private int resultVersion;
    private int resultAffix = NO_RESULT;
    private final ContainerData resultData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case DATA_RESULT_VERSION -> resultVersion;
                case DATA_RESULT_AFFIX -> resultAffix;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case DATA_RESULT_VERSION -> resultVersion = value;
                case DATA_RESULT_AFFIX -> resultAffix = value;
                default -> {
                }
            }
        }

        @Override
        public int getCount() {
            return 2;
        }
    };

    public ReforgeHammerMenu(int containerId, Inventory inventory) {
        super(ModMenus.REFORGE_HAMMER.get(), containerId);
        this.container = new SimpleContainer(2);
        this.addDataSlots(this.resultData);

        this.addSlot(new Slot(this.container, SLOT_RING, SLOT_X, SLOT_RING_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof FlightRingItem;
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }

            @Override
            public int getMaxStackSize(ItemStack stack) {
                return 1;
            }
        });
        this.addSlot(new Slot(this.container, SLOT_STONE, SLOT_X, SLOT_STONE_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return RingAnvilHandler.isReforgeStone(stack);
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, PLAYER_INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack moved = ItemStack.EMPTY;
        Slot slot = this.getSlot(index);
        if (slot == null || !slot.hasItem()) {
            return moved;
        }
        ItemStack stack = slot.getItem();
        moved = stack.copy();
        if (index < PLAYER_SLOT_START) {
            if (!this.moveItemStackTo(stack, PLAYER_SLOT_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.getItem() instanceof FlightRingItem) {
            if (!this.moveItemStackTo(stack, SLOT_RING, SLOT_RING + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (RingAnvilHandler.isReforgeStone(stack)) {
            if (!this.moveItemStackTo(stack, SLOT_STONE, SLOT_STONE + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == moved.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return moved;
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (buttonId != BUTTON_REFORGE || !(player instanceof ServerPlayer)) {
            return false;
        }
        ItemStack ringStack = this.getSlot(SLOT_RING).getItem();
        if (!(ringStack.getItem() instanceof FlightRingItem)) {
            return false;
        }
        ItemStack stoneStack = this.getSlot(SLOT_STONE).getItem();
        if (!RingAnvilHandler.isReforgeStone(stoneStack)) {
            return false;
        }
        if (!player.hasInfiniteMaterials() && player.experienceLevel < RingAnvilHandler.REFORGE_LEVEL_COST) {
            player.displayClientMessage(Component.translatable("simpleflightring.reforge_hammer.not_enough_levels",
                    RingAnvilHandler.REFORGE_LEVEL_COST), true);
            return false;
        }

        ReforgeMode mode = ReforgeMode.of(stoneStack);
        RingAffix oldAffix = ringStack.get(ModDataComponents.RING_AFFIX.get());
        RingAffix newAffix = RingAnvilHandler.rollAffix(player, mode, oldAffix);
        ringStack.set(ModDataComponents.RING_AFFIX.get(), newAffix);

        stoneStack.shrink(1);
        this.getSlot(SLOT_RING).setChanged();
        this.getSlot(SLOT_STONE).setChanged();
        if (!player.hasInfiniteMaterials()) {
            player.giveExperienceLevels(-RingAnvilHandler.REFORGE_LEVEL_COST);
        }
        // Play the anvil strike only for a successful reforge, never for a disabled/failed click.
        // (Level sound with null "except": Player.playSound would exclude the acting player themselves.)
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_USE,
                SoundSource.BLOCKS, 1.0F, 0.9F + player.getRandom().nextFloat() * 0.1F);
        // The result is shown as an in-GUI popup instead of a chat message; the data slots sync it to the screen.
        this.resultAffix = newAffix.prefix().ordinal() * RingAffix.Rarity.values().length
                + newAffix.rarity().ordinal();
        this.resultVersion++;
        this.broadcastChanges();
        return true;
    }

    /** Monotonic per-menu counter: the client screen starts a popup whenever this changes. */
    public int getResultVersion() {
        return this.resultVersion;
    }

    /** Last affix rolled in this menu, or {@code null} before the first successful reforge. */
    public RingAffix getResultAffix() {
        int code = this.resultAffix;
        int rarities = RingAffix.Rarity.values().length;
        if (code < 0 || code >= RingAffix.Prefix.values().length * rarities) {
            return null;
        }
        return new RingAffix(RingAffix.Prefix.values()[code / rarities], RingAffix.Rarity.values()[code % rarities]);
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) {
            for (int i = 0; i < this.container.getContainerSize(); i++) {
                ItemStack stack = this.container.getItem(i);
                if (!stack.isEmpty()) {
                    this.container.setItem(i, ItemStack.EMPTY);
                    if (!player.getInventory().add(stack)) {
                        player.drop(stack, false);
                    }
                }
            }
        }
    }
}

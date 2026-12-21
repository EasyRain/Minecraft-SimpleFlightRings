package com.flightring;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** Client screen of the Reforge Hammer: ring on top, stone below, one Reforge button. */
public class ReforgeHammerScreen extends AbstractContainerScreen<ReforgeHammerMenu> {

    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(FlightRingMod.MODID, "textures/gui/reforge_hammer.png");
    private Button reforgeButton;

    public ReforgeHammerScreen(ReforgeHammerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, ReforgeHammerMenu.IMAGE_WIDTH, ReforgeHammerMenu.IMAGE_HEIGHT);
        this.titleLabelY = ReforgeHammerMenu.TITLE_LABEL_Y;
        this.inventoryLabelY = ReforgeHammerMenu.INVENTORY_LABEL_Y;
    }

    @Override
    protected void init() {
        super.init();
        this.reforgeButton = this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.simpleflightring.reforge_hammer.button"),
                        button -> this.sendReforge())
                .bounds(this.leftPos + ReforgeHammerMenu.BUTTON_X, this.topPos + ReforgeHammerMenu.BUTTON_Y,
                        ReforgeHammerMenu.BUTTON_WIDTH, ReforgeHammerMenu.BUTTON_HEIGHT)
                .build());
        this.updateButton();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        this.updateButton();
    }

    private void updateButton() {
        if (this.reforgeButton != null) {
            this.reforgeButton.active = this.menu.getSlot(ReforgeHammerMenu.SLOT_RING).hasItem()
                    && this.menu.getSlot(ReforgeHammerMenu.SLOT_STONE).hasItem();
        }
    }

    private void sendReforge() {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId,
                    ReforgeHammerMenu.BUTTON_REFORGE);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.leftPos, this.topPos, 0.0F, 0.0F,
                this.imageWidth, this.imageHeight, 256, 256);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot != null && !this.hoveredSlot.hasItem()) {
            if (this.hoveredSlot == this.menu.getSlot(ReforgeHammerMenu.SLOT_RING)) {
                graphics.setTooltipForNextFrame(this.font,
                        Component.translatable("gui.simpleflightring.reforge_hammer.ring"), mouseX, mouseY);
                return;
            }
            if (this.hoveredSlot == this.menu.getSlot(ReforgeHammerMenu.SLOT_STONE)) {
                graphics.setTooltipForNextFrame(this.font,
                        Component.translatable("gui.simpleflightring.reforge_hammer.stone"), mouseX, mouseY);
                return;
            }
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }
}

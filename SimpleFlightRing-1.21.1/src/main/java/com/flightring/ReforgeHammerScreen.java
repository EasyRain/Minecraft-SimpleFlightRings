package com.flightring;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Client screen of the Reforge Hammer: ring on top, stone below, one Reforge button. */
public class ReforgeHammerScreen extends AbstractContainerScreen<ReforgeHammerMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FlightRingMod.MODID, "textures/gui/reforge_hammer.png");
    private static final int LABEL_COLOR = 4210752;
    private Button reforgeButton;

    public ReforgeHammerScreen(ReforgeHammerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        this.reforgeButton = this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.simpleflightring.reforge_hammer.button"),
                        button -> this.sendReforge())
                .bounds(this.leftPos + 102, this.topPos + 22, 66, 20)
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
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        Component ringLabel = Component.translatable("gui.simpleflightring.reforge_hammer.ring");
        Component stoneLabel = Component.translatable("gui.simpleflightring.reforge_hammer.stone");
        graphics.drawString(this.font, ringLabel, 74 - this.font.width(ringLabel), 24, LABEL_COLOR, false);
        graphics.drawString(this.font, stoneLabel, 74 - this.font.width(stoneLabel), 54, LABEL_COLOR, false);
    }
}

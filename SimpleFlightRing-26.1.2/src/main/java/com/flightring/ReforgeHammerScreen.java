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
    // 26.x's GuiGraphicsExtractor.text honors the alpha channel, so the label colour needs opaque alpha.
    private static final int LABEL_COLOR = 0xFF404040;
    private Button reforgeButton;

    public ReforgeHammerScreen(ReforgeHammerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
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
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.leftPos, this.topPos, 0.0F, 0.0F,
                this.imageWidth, this.imageHeight, 256, 256);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractLabels(graphics, mouseX, mouseY);
        Component ringLabel = Component.translatable("gui.simpleflightring.reforge_hammer.ring");
        Component stoneLabel = Component.translatable("gui.simpleflightring.reforge_hammer.stone");
        graphics.text(this.font, ringLabel, 74 - this.font.width(ringLabel), 24, LABEL_COLOR, false);
        graphics.text(this.font, stoneLabel, 74 - this.font.width(stoneLabel), 54, LABEL_COLOR, false);
    }
}

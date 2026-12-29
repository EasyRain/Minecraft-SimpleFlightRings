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
    private static final ResourceLocation ORB_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FlightRingMod.MODID, "textures/gui/xp_orb.png");
    private static final Component REFORGE_LABEL =
            Component.translatable("gui.simpleflightring.reforge_hammer.button");
    /** Native 7x7 orb in vanilla's tint colours - matches the 7x7 digit glyph body (excluding shadow). */
    private static final int ORB_SIZE = 7;
    private static final long POPUP_DURATION_MS = 1950L;
    private static final long POPUP_FADE_START_MS = 1350L;
    private static final long POPUP_IN_MS = 150L;
    private static final int POPUP_TEXT_HEIGHT = 9;
    private Button reforgeButton;
    private int lastResultVersion;
    private RingAffix popupAffix;
    private long popupStartMillis;

    public ReforgeHammerScreen(ReforgeHammerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = ReforgeHammerMenu.IMAGE_WIDTH;
        this.imageHeight = ReforgeHammerMenu.IMAGE_HEIGHT;
        this.titleLabelY = ReforgeHammerMenu.TITLE_LABEL_Y;
        this.inventoryLabelY = ReforgeHammerMenu.INVENTORY_LABEL_Y;
        this.lastResultVersion = this.menu.getResultVersion();
    }

    @Override
    protected void init() {
        super.init();
        this.reforgeButton = this.addRenderableWidget(Button.builder(
                        REFORGE_LABEL,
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
        this.updateResultPopup();
    }

    private void updateButton() {
        if (this.reforgeButton != null) {
            this.reforgeButton.active = this.menu.getSlot(ReforgeHammerMenu.SLOT_RING).hasItem()
                    && this.menu.getSlot(ReforgeHammerMenu.SLOT_STONE).hasItem()
                    && this.hasEnoughLevels();
        }
    }

    /** Creative (infinite materials) bypasses the level cost on the server, so mirror that here. */
    private boolean hasEnoughLevels() {
        var player = this.minecraft.player;
        return player != null && (player.hasInfiniteMaterials()
                || player.experienceLevel >= RingAnvilHandler.REFORGE_LEVEL_COST);
    }

    private boolean isMouseOverButton(int mouseX, int mouseY) {
        int bx = this.leftPos + ReforgeHammerMenu.BUTTON_X;
        int by = this.topPos + ReforgeHammerMenu.BUTTON_Y;
        return mouseX >= bx && mouseX < bx + ReforgeHammerMenu.BUTTON_WIDTH
                && mouseY >= by && mouseY < by + ReforgeHammerMenu.BUTTON_HEIGHT;
    }

    /** Hovered state shows the XP cost (orb icon + level number) instead of the word "重铸". */
    private void renderCost(GuiGraphics graphics) {
        String cost = Integer.toString(RingAnvilHandler.REFORGE_LEVEL_COST);
        int totalWidth = ORB_SIZE + 3 + this.font.width(cost);
        int startX = this.leftPos + ReforgeHammerMenu.BUTTON_X
                + (ReforgeHammerMenu.BUTTON_WIDTH - totalWidth) / 2;
        int by = this.topPos + ReforgeHammerMenu.BUTTON_Y;
        // Align 7x7 icon top with textY = by + 6 (user-verified position relative to the glyph + shadow).
        int iconY = by + 6;
        graphics.blit(ORB_TEXTURE, startX, iconY, 0.0F, 0.0F, ORB_SIZE, ORB_SIZE, ORB_SIZE, ORB_SIZE);
        // Always include an opaque alpha byte: 26's text() skips colors with alpha == 0.
        int color = this.hasEnoughLevels() ? 0xFF80FF20 : 0xFFFF5555;
        graphics.drawString(this.font, cost, startX + ORB_SIZE + 3, by + 6, color, true);
    }

    private void sendReforge() {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId,
                    ReforgeHammerMenu.BUTTON_REFORGE);
        }
    }

    /** A new server-rolled result starts the in-GUI popup; no chat message is sent for the hammer. */
    private void updateResultPopup() {
        int version = this.menu.getResultVersion();
        if (version != this.lastResultVersion) {
            this.lastResultVersion = version;
            RingAffix affix = this.menu.getResultAffix();
            if (affix != null) {
                this.popupAffix = affix;
                this.popupStartMillis = System.currentTimeMillis();
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.updateButton();
        boolean showCost = this.reforgeButton != null && this.isMouseOverButton(mouseX, mouseY);
        if (showCost) {
            this.reforgeButton.setMessage(Component.empty());
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        if (showCost) {
            this.reforgeButton.setMessage(REFORGE_LABEL);
            this.renderCost(graphics);
        }
        this.renderResultPopup(graphics);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    /**
     * Terraria-style reforge popup: the newly rolled affix pops, bounces and shakes over the button, then
     * fades. The whole plaque scales together, so it also shrinks to fit long English affix names.
     */
    private void renderResultPopup(GuiGraphics graphics) {
        if (this.popupAffix == null) {
            return;
        }
        long elapsed = System.currentTimeMillis() - this.popupStartMillis;
        if (elapsed < 0L) {
            return;
        }
        if (elapsed >= POPUP_DURATION_MS) {
            this.popupAffix = null;
            return;
        }
        float t = (float) elapsed;
        float popScale;
        if (t < POPUP_IN_MS) {
            float p = t / (float) POPUP_IN_MS;
            float s = 1.70158F;
            float c3 = s + 1.0F;
            popScale = 1.0F + c3 * (p - 1.0F) * (p - 1.0F) * (p - 1.0F)
                    + s * (p - 1.0F) * (p - 1.0F);
        } else if (t < 430.0F) {
            float p = (t - POPUP_IN_MS) / (430.0F - POPUP_IN_MS);
            popScale = 1.0F + 0.10F * (float) (Math.sin(p * Math.PI * 2.0) * (1.0F - p));
        } else {
            popScale = 1.0F + 0.018F * (float) Math.sin((t - 430.0F) / 125.0F);
        }
        // Keep the plaque over the button instead of leaving the button label peeking out underneath.
        float rise = 0.8F * (1.0F - (float) Math.exp(-t / 110.0F));
        float bob = t > 240.0F
                ? 0.5F * (float) Math.sin((t - 240.0F) / 165.0F) * (float) Math.exp(-(t - 240.0F) / 900.0F)
                : 0.0F;
        float shake = t < 320.0F
                ? (float) Math.sin(t * 0.085F) * 2.2F * (float) Math.exp(-t / 110.0F)
                : 0.0F;
        float alpha = 1.0F;
        if (t > POPUP_FADE_START_MS) {
            float p = Math.max(0.0F, Math.min(1.0F,
                    (t - POPUP_FADE_START_MS) / (float) (POPUP_DURATION_MS - POPUP_FADE_START_MS)));
            alpha = 1.0F - p * p * (3.0F - 2.0F * p);
        }

        String label = Component.translatable("gui.simpleflightring.reforge_hammer.result_prefix").getString();
        String affixText = this.popupAffix.prefix().displayName().getString()
                + " " + this.popupAffix.rarity().displayName().getString();
        int labelWidth = this.font.width(label);
        int affixWidth = this.font.width(affixText);
        int fullWidth = labelWidth + affixWidth;
        float fitScale = Math.min(1.0F, 146.0F / Math.max(1, fullWidth));
        float scale = popScale * fitScale;
        int rarityRgb = this.popupAffix.rarity().color() & 0xFFFFFF;
        int alphaByte = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        // Font.adjustColor (1.21.1) forces any text whose top six colour bits are zero to opaque.
        // Skip the final invisible sliver instead of letting the text flash back for one frame.
        if (alphaByte < 4) {
            return;
        }
        int borderColor = (alphaByte << 24) | rarityRgb;
        int backgroundColor = (alphaByte << 24) | 0x160F22;
        int labelColor = (alphaByte << 24) | 0xFFE39A;
        int affixColor = (alphaByte << 24) | rarityRgb;

        float centerX = this.leftPos + ReforgeHammerMenu.IMAGE_WIDTH / 2.0F;
        float centerY = this.topPos + ReforgeHammerMenu.BUTTON_Y + ReforgeHammerMenu.BUTTON_HEIGHT / 2.0F
                - rise + bob;
        int halfWidth = (fullWidth + 12) / 2;
        int halfHeight = POPUP_TEXT_HEIGHT / 2 + 5;
        int textX = -(fullWidth / 2);
        int textY = -(POPUP_TEXT_HEIGHT / 2);

        // Flush everything drawn so far (notably the earlier button label) before the raised popup layer.
        graphics.flush();
        graphics.pose().pushPose();
        // Draw above the button label and its depth: a later fill at the same z leaves earlier text
        // pixels untouched in 1.21.1 (tooltips use z=400, so 300 stays below real tooltips).
        graphics.pose().translate(centerX + shake, centerY, 300.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.fill(-halfWidth - 1, -halfHeight - 1, halfWidth + 1, halfHeight + 1, borderColor);
        graphics.fill(-halfWidth, -halfHeight, halfWidth, halfHeight, backgroundColor);
        graphics.drawString(this.font, label, textX, textY, labelColor, true);
        graphics.drawString(this.font, affixText, textX + labelWidth, textY, affixColor, true);
        graphics.pose().popPose();
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot != null && !this.hoveredSlot.hasItem()) {
            if (this.hoveredSlot == this.menu.getSlot(ReforgeHammerMenu.SLOT_RING)) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.simpleflightring.reforge_hammer.ring"), mouseX, mouseY);
                return;
            }
            if (this.hoveredSlot == this.menu.getSlot(ReforgeHammerMenu.SLOT_STONE)) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.simpleflightring.reforge_hammer.stone"), mouseX, mouseY);
                return;
            }
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }
}

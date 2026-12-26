package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.item.FlashlightMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** The battery compartment, drawn as a big opened flashlight. */
public class FlashlightScreen extends AbstractContainerScreen<FlashlightMenu> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(HorrorMod.ID, "textures/gui/flashlight_menu.png");

    public FlashlightScreen(FlashlightMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 180;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partial);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        float charge = menu.charge();
        int width = Math.round(98 * charge);
        if (width > 0) graphics.blit(TEXTURE, leftPos + 30, topPos + 60, 0, 184, width, 5, 256, 256);
        if (charge > 0) { // the lamp comes on
            graphics.blit(TEXTURE, leftPos + 150, topPos + 14, 180, 14, 26, 62, 256, 256);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, "Фонарик", 30, 8, 0xFFFFD25A, false);
        String percent = Math.round(menu.charge() * 100) + "%";
        graphics.drawString(font, percent, 128 - font.width(percent), 8, 0xFFE6E9F0, false);
    }
}

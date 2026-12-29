package com.horrormod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.horrormod.HorrorMod;
import com.horrormod.item.FlashlightMenu;
import com.horrormod.compat.GuiGraphics;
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
    public void render(PoseStack pose, int mouseX, int mouseY, float partial) {
        renderBackground(pose);
        super.render(pose, mouseX, mouseY, partial);
        renderTooltip(pose, mouseX, mouseY);
    }

    @Override
    protected void renderBg(PoseStack pose, float partial, int mouseX, int mouseY) {
        GuiGraphics graphics = new GuiGraphics(pose);
        graphics.blit(TEXTURE, leftPos, topPos, imageWidth, imageHeight, 0, 0, 352, 360, 512, 512);
        float charge = menu.charge();
        int width = Math.round(98 * charge);
        if (width > 0) graphics.blit(TEXTURE, leftPos + 30, topPos + 60, width, 5, 0, 368, width * 2, 10, 512, 512);
        if (charge > 0) { // the lamp comes on
            graphics.blit(TEXTURE, leftPos + 150, topPos + 14, 26, 62, 360, 0, 52, 124, 512, 512);
        }
    }

    @Override
    protected void renderLabels(PoseStack pose, int mouseX, int mouseY) {
        GuiGraphics graphics = new GuiGraphics(pose);
        graphics.drawString(font, com.horrormod.compat.Text.translatable("item.horrormod.flashlight"), 4, -10, 0xFFD9CBA5, true);
        String percent = Math.round(menu.charge() * 100) + "%";
        graphics.drawString(font, percent, 172 - font.width(percent), -10, 0xFFE6E9F0, true);
    }
}

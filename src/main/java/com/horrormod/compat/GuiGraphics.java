package com.horrormod.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** The few drawing calls the newer game keeps in one object, for 1.19.2. */
public final class GuiGraphics {
    private final PoseStack pose;

    public GuiGraphics(PoseStack pose) {
        this.pose = pose;
    }

    public PoseStack pose() {
        return pose;
    }

    public void fill(int x1, int y1, int x2, int y2, int colour) {
        GuiComponent.fill(pose, x1, y1, x2, y2, colour);
    }

    private static void bind(ResourceLocation texture) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
    }

    public void blit(ResourceLocation texture, int x, int y, int u, int v, int width, int height) {
        bind(texture);
        GuiComponent.blit(pose, x, y, u, v, width, height, 256, 256);
    }

    public void blit(ResourceLocation texture, int x, int y, float u, float v, int width, int height,
                     int texWidth, int texHeight) {
        bind(texture);
        GuiComponent.blit(pose, x, y, u, v, width, height, texWidth, texHeight);
    }

    public void blit(ResourceLocation texture, int x, int y, int width, int height, float u, float v,
                     int uWidth, int vHeight, int texWidth, int texHeight) {
        bind(texture);
        GuiComponent.blit(pose, x, y, width, height, u, v, uWidth, vHeight, texWidth, texHeight);
    }

    public void setColor(float r, float g, float b, float a) {
        RenderSystem.setShaderColor(r, g, b, a);
    }

    public void drawString(Font font, String text, int x, int y, int colour) {
        font.drawShadow(pose, text, x, y, colour);
    }

    public void drawString(Font font, Component text, int x, int y, int colour) {
        font.drawShadow(pose, text, x, y, colour);
    }

    public void drawString(Font font, String text, int x, int y, int colour, boolean shadow) {
        if (shadow) font.drawShadow(pose, text, x, y, colour);
        else font.draw(pose, text, x, y, colour);
    }

    public void drawString(Font font, Component text, int x, int y, int colour, boolean shadow) {
        if (shadow) font.drawShadow(pose, text, x, y, colour);
        else font.draw(pose, text, x, y, colour);
    }

    public void drawString(Font font, FormattedCharSequence text, int x, int y, int colour, boolean shadow) {
        if (shadow) font.drawShadow(pose, text, x, y, colour);
        else font.draw(pose, text, x, y, colour);
    }

    public void drawCenteredString(Font font, String text, int x, int y, int colour) {
        GuiComponent.drawCenteredString(pose, font, text, x, y, colour);
    }

    public void drawCenteredString(Font font, Component text, int x, int y, int colour) {
        GuiComponent.drawCenteredString(pose, font, text, x, y, colour);
    }

    public void renderItem(ItemStack stack, int x, int y) {
        Minecraft.getInstance().getItemRenderer().renderAndDecorateFakeItem(stack, x, y);
    }

    public void renderItemDecorations(Font font, ItemStack stack, int x, int y) {
        Minecraft.getInstance().getItemRenderer().renderGuiItemDecorations(font, stack, x, y);
    }

    public void renderTooltip(Font font, Component text, int x, int y) {
        if (Minecraft.getInstance().screen != null) Minecraft.getInstance().screen.renderTooltip(pose, text, x, y);
    }

    public void renderTooltip(Font font, ItemStack stack, int x, int y) {
        if (Minecraft.getInstance().screen != null) {
            Minecraft.getInstance().screen.renderTooltip(pose,
                    Minecraft.getInstance().screen.getTooltipFromItem(stack), stack.getTooltipImage(), x, y);
        }
    }

    public void flush() {
        // 1.19.2 draws at once, there is nothing waiting
    }

    public void enableScissor(int x1, int y1, int x2, int y2) {
        Window window = Minecraft.getInstance().getWindow();
        double s = window.getGuiScale();
        RenderSystem.enableScissor((int) (x1 * s), (int) (window.getHeight() - y2 * s),
                Math.max(0, (int) ((x2 - x1) * s)), Math.max(0, (int) ((y2 - y1) * s)));
    }

    public void disableScissor() {
        RenderSystem.disableScissor();
    }
}

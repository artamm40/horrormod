package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/**
 * Blurred, darkened screen. The finished picture is shrunk three times and stretched back, which is
 * very cheap and happens after any shader pack has done its work. The HUD stays sharp.
 */
public class MorokClient {
    private static final ResourceLocation VIGNETTE = new ResourceLocation(HorrorMod.ID, "textures/gui/morok_vignette.png");
    private static final TextureTarget[] SMALL = new TextureTarget[3]; // 1/2, 1/4, 1/8

    /** 0..1, fading out during the last second. */
    private static float strength() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        MobEffectInstance effect = mc.player.getEffect(HorrorMod.MOROK.get());
        return effect == null ? 0 : Math.min(1.0F, effect.getDuration() / 20.0F);
    }

    @Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Overlay {
        @SubscribeEvent
        public static void register(RegisterGuiOverlaysEvent event) {
            event.registerBelowAll("morok", (gui, graphics, partialTick, width, height) -> {
                float k = strength();
                if (k <= 0) return;
                graphics.flush();
                shrink();
                RenderSystem.colorMask(true, true, true, false);
                RenderSystem.enableBlend();
                stretch(graphics, SMALL[1], width, height, 0.0F, k);             // blur
                stretch(graphics, SMALL[2], width, height, 0.04F, 0.45F * k);    // double vision
                RenderSystem.colorMask(true, true, true, true);
                RenderSystem.defaultBlendFunc();
                graphics.setColor(1.0F, 1.0F, 1.0F, k);
                graphics.blit(VIGNETTE, 0, 0, width, height, 0.0F, 0.0F, 256, 256, 256, 256);
                graphics.flush();
                graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            });
        }
    }

    private static void shrink() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        RenderTarget from = main;
        for (int i = 0; i < SMALL.length; i++) {
            int w = Math.max(1, main.width >> (i + 1)), h = Math.max(1, main.height >> (i + 1));
            if (SMALL[i] == null || SMALL[i].width != w || SMALL[i].height != h) {
                if (SMALL[i] != null) SMALL[i].destroyBuffers();
                SMALL[i] = new TextureTarget(w, h, false, Minecraft.ON_OSX);
                SMALL[i].setFilterMode(GL11.GL_LINEAR);
            }
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, SMALL[i].frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, w, h,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            from = SMALL[i];
        }
        main.bindWrite(true);
    }

    /** Draws a small copy over the whole screen with a fixed opacity, ignoring its alpha channel. */
    private static void stretch(GuiGraphics graphics, RenderTarget source, int width, int height, float zoom, float alpha) {
        GL14.glBlendColor(0, 0, 0, alpha);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.CONSTANT_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_CONSTANT_ALPHA);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, source.getColorTextureId());
        float dx = width * zoom / 2, dy = height * zoom / 2;
        Matrix4f m = graphics.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(m, -dx, height + dy, 0).uv(0, 0).endVertex();
        buffer.vertex(m, width + dx, height + dy, 0).uv(1, 0).endVertex();
        buffer.vertex(m, width + dx, -dy, 0).uv(1, 1).endVertex();
        buffer.vertex(m, -dx, -dy, 0).uv(0, 1).endVertex();
        BufferUploader.drawWithShader(buffer.end());
    }

    /** Black fog on top of that. Shader packs may ignore it; the overlay still darkens the screen. */
    @Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
    public static class Fog {
        @SubscribeEvent
        public static void distance(ViewportEvent.RenderFog event) {
            if (strength() <= 0) return;
            event.setNearPlaneDistance(2.0F);
            event.setFarPlaneDistance(7.0F);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void color(ViewportEvent.ComputeFogColor event) {
            if (strength() <= 0) return;
            event.setRed(0.01F);
            event.setGreen(0.0F);
            event.setBlue(0.015F);
        }
    }
}

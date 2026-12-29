package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Blurred, darkened screen. The finished picture is shrunk step by step and stretched back with plain
 * framebuffer copies: no shader and no blending, so nothing can make the blur invisible. It happens
 * after any shader pack has done its work. The HUD stays sharp.
 */
public class MorokClient {
    private static final ResourceLocation VIGNETTE = new ResourceLocation(HorrorMod.ID, "textures/gui/morok_vignette.png");
    private static final TextureTarget[] SMALL = new TextureTarget[4]; // 1/2, 1/4, 1/8, 1/16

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
        public static void register(FMLClientSetupEvent event) {
            net.minecraftforge.client.gui.OverlayRegistry.registerOverlayBottom("morok", (gui, pose_, partialTick, width, height) -> {
            com.horrormod.compat.GuiGraphics graphics = new com.horrormod.compat.GuiGraphics(pose_);
                float k = strength();
                if (k <= 0) return;
                graphics.flush();
                blur(Mth.ceil(k * SMALL.length)); // sharpens step by step as the effect ends
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                graphics.setColor(1.0F, 1.0F, 1.0F, k);
                graphics.blit(VIGNETTE, 0, 0, width, height, 0.0F, 0.0F, 256, 256, 256, 256);
                graphics.flush();
                graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            });
        }
    }

    private static void blur(int levels) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        RenderTarget from = main;
        for (int i = 0; i < levels; i++) {
            int w = Math.max(1, main.width >> (i + 1)), h = Math.max(1, main.height >> (i + 1));
            if (SMALL[i] == null || SMALL[i].width != w || SMALL[i].height != h) {
                if (SMALL[i] != null) SMALL[i].destroyBuffers();
                SMALL[i] = new TextureTarget(w, h, false, Minecraft.ON_OSX);
                SMALL[i].setFilterMode(GL11.GL_LINEAR);
            }
            copy(from, SMALL[i]);
            from = SMALL[i];
        }
        for (int i = levels - 2; i >= 0; i--) { // back up one step at a time, so no blocks show
            copy(from, SMALL[i]);
            from = SMALL[i];
        }
        copy(from, main);
        main.bindWrite(true);
    }

    private static void copy(RenderTarget from, RenderTarget to) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
    }

    /** Black fog on top of that. Shader packs may ignore it; the overlay still darkens the screen. */
    @Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
    public static class Fog {
        @SubscribeEvent
        public static void distance(EntityViewRenderEvent.RenderFogEvent event) {
            if (strength() <= 0) return;
            event.setNearPlaneDistance(2.0F);
            event.setFarPlaneDistance(7.0F);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void color(EntityViewRenderEvent.FogColors event) {
            if (strength() <= 0) return;
            event.setRed(0.01F);
            event.setGreen(0.0F);
            event.setBlue(0.015F);
        }
    }
}

package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.FOVModifierEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Dread: red at the edges, beating like a heart. */
public class DreadClient {
    private static final ResourceLocation EDGES = new ResourceLocation(HorrorMod.ID, "textures/gui/dread_vignette.png");

    private static float strength() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        MobEffectInstance effect = mc.player.getEffect(HorrorMod.DREAD.get());
        return effect == null ? 0 : Math.min(1.0F, effect.getDuration() / 20.0F);
    }

    /** 0..1: a double knock a little more than once a second. */
    private static float beat() {
        double t = (System.currentTimeMillis() % 850) / 850.0;
        return (float) Math.max(Math.exp(-Math.pow((t - 0.1) / 0.06, 2)), 0.7 * Math.exp(-Math.pow((t - 0.32) / 0.07, 2)));
    }

    @Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class DreadOverlay {
        @SubscribeEvent
        public static void register(FMLClientSetupEvent event) {
            net.minecraftforge.client.gui.OverlayRegistry.registerOverlayBottom("dread", (gui, pose_, partialTick, width, height) -> {
            com.horrormod.compat.GuiGraphics graphics = new com.horrormod.compat.GuiGraphics(pose_);
                float k = strength();
                if (k <= 0) return;
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                graphics.setColor(0.45F, 0.0F, 0.0F, k * (0.55F + 0.45F * beat()));
                graphics.blit(EDGES, 0, 0, width, height, 0.0F, 0.0F, 256, 256, 256, 256);
                graphics.flush();
                graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
    public static class View {
        @SubscribeEvent
        public static void fov(FOVModifierEvent event) {
            float k = strength();
            if (k > 0) event.setNewfov(event.getNewfov() * (1.0F - 0.1F * k * beat()));
        }
    }
}

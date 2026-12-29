package com.horrormod.client;


import com.horrormod.HorrorMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** Dread: red at the edges, beating like a heart. */
public class DreadClient {
    private static final ResourceLocation EDGES = ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "textures/gui/dread_vignette.png");

    private static float strength() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        MobEffectInstance effect = mc.player.getEffect(HorrorMod.DREAD);
        return effect == null ? 0 : Math.min(1.0F, effect.getDuration() / 20.0F);
    }

    /** 0..1: a double knock a little more than once a second. */
    private static float beat() {
        double t = (System.currentTimeMillis() % 850) / 850.0;
        return (float) Math.max(Math.exp(-Math.pow((t - 0.1) / 0.06, 2)), 0.7 * Math.exp(-Math.pow((t - 0.32) / 0.07, 2)));
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
    public static class DreadOverlay {
        @SubscribeEvent
        public static void register(RegisterGuiLayersEvent event) {
            event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "dread"), (graphics, delta) -> {
                int width = graphics.guiWidth(), height = graphics.guiHeight();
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

    @net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
    public static class View {
        @SubscribeEvent
        public static void fov(ComputeFovModifierEvent event) {
            float k = strength();
            if (k > 0) event.setNewFovModifier(event.getNewFovModifier() * (1.0F - 0.1F * k * beat()));
        }
    }
}

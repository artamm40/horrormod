package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Screen blur (own post shader) and black fog that leaves only a few blocks of sight. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class MorokClient {
    private static final ResourceLocation BLUR = new ResourceLocation(HorrorMod.ID, "shaders/post/morok.json");

    private static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.hasEffect(HorrorMod.MOROK.get());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        PostChain current = mc.gameRenderer.currentEffect();
        boolean ours = current != null && current.getName().equals(BLUR.toString());
        if (active() && !ours) {
            mc.gameRenderer.loadEffect(BLUR);
        } else if (!active() && ours) {
            mc.gameRenderer.shutdownEffect();
        }
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog event) {
        if (!active()) return;
        event.setNearPlaneDistance(2.0F);
        event.setFarPlaneDistance(7.0F);
        event.setCanceled(true); // needed for the new distances to apply
    }

    @SubscribeEvent
    public static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (!active()) return;
        event.setRed(0.01F);
        event.setGreen(0.0F);
        event.setBlue(0.015F);
    }
}

package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class FogClient {
    private static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        MobEffectInstance fog = mc.player.getEffect(HorrorMod.FOG);
        return fog != null;
    }

    @SubscribeEvent
    public static void distance(ViewportEvent.RenderFog event) {
        if (!active()) return;
        event.setNearPlaneDistance(1.0F);
        event.setFarPlaneDistance(16.0F);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void color(ViewportEvent.ComputeFogColor event) {
        if (!active()) return;
        event.setRed(0.22F);
        event.setGreen(0.23F);
        event.setBlue(0.25F);
    }
}

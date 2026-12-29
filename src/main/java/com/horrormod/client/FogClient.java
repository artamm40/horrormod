package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class FogClient {
    private static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        MobEffectInstance fog = mc.player.getEffect(HorrorMod.FOG.get());
        return fog != null;
    }

    @SubscribeEvent
    public static void distance(EntityViewRenderEvent.RenderFogEvent event) {
        if (!active()) return;
        event.setNearPlaneDistance(1.0F);
        event.setFarPlaneDistance(16.0F);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void color(EntityViewRenderEvent.FogColors event) {
        if (!active()) return;
        event.setRed(0.22F);
        event.setGreen(0.23F);
        event.setBlue(0.25F);
    }
}

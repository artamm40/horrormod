package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class DiagServer {
    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        DiagShot.serverTick(event.getServer());
    }
}

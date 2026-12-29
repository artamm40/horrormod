package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class SilenceClient {
    private static boolean silent;

    private static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.hasEffect(HorrorMod.SILENCE);
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        boolean now = active();
        if (now && !silent) Minecraft.getInstance().getSoundManager().stop(); // cut off what already plays
        silent = now;
    }

    @SubscribeEvent
    public static void play(PlaySoundEvent event) {
        if (active() && event.getSound() != null
                && !event.getSound().getLocation().getNamespace().equals(HorrorMod.ID)) {
            event.setSound(null);
        }
    }
}

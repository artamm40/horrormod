package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class SilenceClient {
    private static boolean silent;

    private static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.hasEffect(HorrorMod.SILENCE.get());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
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

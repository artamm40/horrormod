package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Puts our menu where the game's own would open. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class WendigoMenu {
    private static boolean introduced;

    @SubscribeEvent
    public static void wendigoTitle(ScreenEvent.Opening event) {
        if (event.getNewScreen() == null || event.getNewScreen().getClass() != TitleScreen.class) return;
        event.setNewScreen(introduced ? new WendigoMenuScreen() : new WendigoIntroScreen());
        introduced = true;
    }
}

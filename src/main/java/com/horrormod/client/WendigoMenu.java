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

    /** Every screen outside a world gets the same forest behind it. */
    private static boolean ours(net.minecraft.client.gui.screens.Screen screen) {
        return net.minecraft.client.Minecraft.getInstance().level == null
                && !(screen instanceof WendigoMenuScreen) && !(screen instanceof WendigoIntroScreen);
    }

    @SubscribeEvent
    public static void wendigoBehind(ScreenEvent.Render.Pre event) {
        var screen = event.getScreen();
        if (ours(screen)) MenuScene.draw(event.getGuiGraphics(), screen.width, screen.height, false);
    }

    @SubscribeEvent
    public static void wendigoOverDirt(ScreenEvent.BackgroundRendered event) {
        var screen = event.getScreen();
        if (ours(screen)) MenuScene.draw(event.getGuiGraphics(), screen.width, screen.height, false);
    }

    @SubscribeEvent
    public static void wendigoLists(ScreenEvent.Init.Post event) {
        if (!ours(event.getScreen())) return;
        for (var child : event.getScreen().children()) { // lists paint their own dirt: not any more
            if (child instanceof net.minecraft.client.gui.components.AbstractSelectionList<?> list) {
                list.setRenderBackground(false);
                list.setRenderTopAndBottom(false);
            }
        }
    }
}

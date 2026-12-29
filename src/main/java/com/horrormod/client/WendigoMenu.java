package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.client.gui.components.Widget;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Puts our menu where the game's own would open. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class WendigoMenu {
    private static boolean introduced;

    @SubscribeEvent
    public static void wendigoTitle(net.minecraftforge.client.event.ScreenOpenEvent event) {
        if (event.getScreen() == null || event.getScreen().getClass() != TitleScreen.class) return;
        event.setScreen(introduced ? new WendigoMenuScreen() : new WendigoIntroScreen());
        introduced = true;
    }

    /** Every screen outside a world gets the same forest behind it. */
    private static boolean ours(net.minecraft.client.gui.screens.Screen screen) {
        return net.minecraft.client.Minecraft.getInstance().level == null
                && !(screen instanceof WendigoMenuScreen) && !(screen instanceof WendigoIntroScreen);
    }

    @SubscribeEvent
    public static void wendigoBehind(ScreenEvent.DrawScreenEvent.Pre event) {
        var screen = event.getScreen();
        if (ours(screen)) MenuScene.draw(new com.horrormod.compat.GuiGraphics(event.getPoseStack()), screen.width, screen.height, false);
    }

    @SubscribeEvent
    public static void wendigoOverDirt(ScreenEvent.BackgroundDrawnEvent event) {
        var screen = event.getScreen();
        if (ours(screen)) MenuScene.draw(new com.horrormod.compat.GuiGraphics(event.getPoseStack()), screen.width, screen.height, false);
    }

    /**
     * The new world screen paints its dirt without telling anyone, so it is drawn by us: our forest, then
     * its own widgets on top.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void wendigoNewWorld(ScreenEvent.DrawScreenEvent.Pre event) {
        var screen = event.getScreen();
        if (!ours(screen) || !(screen instanceof CreateWorldScreen)) return;
        event.setCanceled(true);
        var pose = event.getPoseStack();
        MenuScene.draw(new com.horrormod.compat.GuiGraphics(pose), screen.width, screen.height, false);
        for (var child : screen.children()) {
            if (child instanceof Widget widget) {
                widget.render(pose, event.getMouseX(), event.getMouseY(), event.getPartialTicks());
            }
        }
    }

    @SubscribeEvent
    public static void wendigoLists(ScreenEvent.InitScreenEvent.Post event) {
        if (!ours(event.getScreen())) return;
        for (var child : event.getScreen().children()) { // lists paint their own dirt: not any more
            if (child instanceof net.minecraft.client.gui.components.AbstractSelectionList<?> list) {
                list.setRenderBackground(false);
                list.setRenderTopAndBottom(false);
            }
        }
    }
}

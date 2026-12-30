package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT)
public class DiagShot {
    private static final int FRAMES = 80;
    private static int frame = 0, wait = 100, drawn;

    /** The level over the preview: silence, creeping, walking, running, a scream, fading. */
    private static int levelAt(int f) {
        if (f < 8) return 0;
        if (f < 16) return 1;
        if (f < 26) return 3;
        if (f < 36) return 6;
        if (f < 38) return 2;
        if (f < 56) return 10;
        return 0;
    }

    private static final class Preview extends Screen {
        private int played = -1;
        private Preview() { super(Component.literal("preview")); }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            g.fill(0, 0, width, height, 0xFF1C1E22);
            while (played < frame) { // replay the clock up to this frame, 70 ms apiece
                played++;
                NoiseHud.set(levelAt(played));
                if (played < frame) NoiseHud.draw(g, -500, 100_000 + played * 70L);
            }
            g.fill(0, 0, width, height, 0xFF1C1E22);
            NoiseHud.draw(g, height, 100_000 + frame * 70L);
            drawn++;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        if (wait > 0) { wait--; return; }
        if (!(mc.screen instanceof Preview)) {
            if (mc.screen instanceof TitleScreen) { mc.setScreen(new Preview()); wait = 40; drawn = 0; }
            else wait = 20;
            return;
        }
        if (drawn < 3) return;
        Screenshot.grab(mc.gameDirectory, String.format("f%03d.png", frame), mc.getMainRenderTarget(), c -> {});
        frame++;
        drawn = 0;
        wait = 2;
        if (frame >= FRAMES) { System.out.println("DIAGDONE"); mc.stop(); }
    }
}

package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The noise meter in the bottom left corner: an ear and ten rising bars. */
public final class NoiseHud {
    private static int level;

    public static void set(int value) {
        level = value;
    }

    public static int level() {
        return level;
    }

    // '#' skin, 'o' the dark inside of the ear
    private static final String[] EAR = {
            "..#####..",
            ".##ooo##.",
            "##o...o##",
            "#o..##.o#",
            "#o.#oo.o#",
            "#o..#o.##",
            "##o.o.##.",
            ".##o.##..",
            "..#o.#...",
            "..##.#...",
            "...###...",
    };

    private static void draw(GuiGraphics g, int height) {
        int x = 5, base = height - 5;
        boolean loud = level >= 8;
        // loud noise makes the whole meter tremble
        if (loud) x += (int) ((System.currentTimeMillis() / 45) % 2);

        g.fill(x - 2, base - 17, x + 63, base + 2, 0x90101210);
        for (int row = 0; row < EAR.length; row++) {
            for (int col = 0; col < EAR[row].length(); col++) {
                char c = EAR[row].charAt(col);
                if (c == '.') continue;
                int color = c == 'o' ? 0xFF4A3634 : loud ? 0xFFD8685C : 0xFFB9AAA0;
                g.fill(x + col, base - 13 + row, x + col + 1, base - 12 + row, color);
            }
        }
        for (int i = 0; i < 10; i++) {
            int bx = x + 12 + i * 5, h = 4 + i;
            boolean on = i < level;
            int color = !on ? 0xFF2A2D2A : i < 3 ? 0xFF6F9A4E : i < 7 ? 0xFFC99A3A : 0xFFB83A30;
            g.fill(bx, base - h, bx + 4, base, 0xFF0B0C0B);
            g.fill(bx, base - h, bx + 3, base - 1, color);
            if (on) g.fill(bx, base - h, bx + 3, base - h + 1, 0x50FFFFFF);
        }
    }

    @Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Register {
        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("noise", (gui, graphics, partial, width, height) -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
                draw(graphics, height);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT)
    public static final class Reset {
        @SubscribeEvent
        public static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
            level = 0;
        }
    }
}

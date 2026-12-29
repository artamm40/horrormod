package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The moving picture behind the menus: a still forest, the beast breathing in it (84 frames cut from a
 * recording made in the game), and over them fog, drifting spores, a red heartbeat and now and then a fault.
 */
public final class MenuScene {
    private static final ResourceLocation SCENE = art("scene"), BEAST = art("beast"), FOG = art("fog"),
            VIGNETTE = art("vignette"), MOSS = art("moss");
    private static final int W = 1122, H = 580, BX = 682, BY = 71, BW = 296, BH = 476, FRAMES = 84, COLUMNS = 12, ROWS = 7;

    private MenuScene() {
    }

    private static ResourceLocation art(String name) {
        return ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "textures/gui/menu/" + name + ".png");
    }

    /** @param main the main menu shows it in full; behind the other screens it is calmer and darker */
    static void draw(GuiGraphics g, int width, int height, boolean main) {
        long now = System.currentTimeMillis() % 3_600_000L;
        float t = now / 1000F;
        g.fill(0, 0, width, height, 0xFF000000);
        picture(g, width, height, t, 0);
        float fault = t % 11.3F;
        if (main && fault > 11.1F) { // strips of the picture slip sideways for a blink
            for (int i = 0; i < 6; i++) {
                int y = Math.floorMod((int) (t * 37) * 31 + i * 47, height), tall = 3 + i * 7 % 9;
                g.enableScissor(0, y, width, Math.min(height, y + tall));
                picture(g, width, height, t, (i % 2 == 0 ? 1 : -1) * (4 + i * 2));
                g.disableScissor();
            }
        }
        RenderSystem.enableBlend();
        int band = height * 2 / 5;
        for (int layer = 0; layer < 2; layer++) {
            int drift = (int) (t * (7 + layer * 6)) % width, y = height - band + layer * band / 5;
            g.setColor(1, 1, 1, 0.55F - layer * 0.15F);
            for (int i = -1; i <= 0; i++) g.blit(FOG, drift + i * width, y, width, band, 0, 0, 512, 128, 512, 128);
        }
        g.setColor(1, 1, 1, 1);
        spores(g, width, height, t);
        // two beats close together, then quiet
        float beat = t % 4.6F;
        float pulse = Math.max(bump(beat, 0.15F), bump(beat, 0.55F) * 0.7F);
        RenderSystem.enableBlend();
        g.setColor(0, 0, 0, 1);
        g.blit(VIGNETTE, 0, 0, width, height, 0, 0, 480, 270, 480, 270);
        g.setColor(0.6F, 0.02F, 0.02F, pulse * (main ? 0.55F : 0.25F));
        g.blit(VIGNETTE, 0, 0, width, height, 0, 0, 480, 270, 480, 270);
        g.setColor(1, 1, 1, 1);
        if (main) { // calm ground under the buttons
            int reach = width * 2 / 5;
            for (int x = 0; x < reach; x += 2) {
                g.fill(x, 0, x + 2, height, (int) (150 * (1 - x / (float) reach)) << 24);
            }
        } else {
            g.fill(0, 0, width, height, 0x8C000000);
        }
        RenderSystem.enableBlend();
        g.blit(MOSS, 0, 0, width, height, 0, 0, 1600, 900, 1600, 900);
    }

    private static float bump(float t, float at) {
        float d = (t - at) / 0.16F;
        return Math.max(0, 1 - d * d);
    }

    private static void picture(GuiGraphics g, int width, int height, float t, int slip) {
        float scale = Math.max(width / (float) W, height / (float) H) * (1.045F + 0.02F * Mth.sin(t * 0.31F));
        // the beast stays in the right third whatever the shape of the window
        float left = Mth.clamp(width * 0.70F - (BX + BW / 2F) * scale, width - W * scale, 0);
        float up = (height - H * scale) / 2F;
        g.pose().pushPose();
        g.pose().translate(left + slip + Mth.sin(t * 0.23F) * width * 0.006F, up + Mth.cos(t * 0.29F) * height * 0.006F, 0);
        g.pose().scale(scale, scale, 1);
        g.blit(SCENE, 0, 0, 0, 0, W, H, W, H);
        RenderSystem.enableBlend();
        int frame = (int) (t * 12) % FRAMES;
        g.blit(BEAST, BX, BY, frame % COLUMNS * BW, frame / COLUMNS * BH, BW, BH, COLUMNS * BW, ROWS * BH);
        g.pose().popPose();
    }

    private static void spores(GuiGraphics g, int width, int height, float t) {
        for (int i = 0; i < 46; i++) {
            float seed = i * 0.6180339F % 1, other = i * 0.7548776F % 1;
            float x = (seed * width + Mth.sin(t * (0.3F + other) + i) * 14 + t * (3 + other * 5)) % width;
            float y = height - (other * height + t * (5 + seed * 11)) % height;
            int alpha = (int) (60 + 130 * Math.abs(Mth.sin(t * (0.6F + seed) + i * 2)));
            int colour = i % 9 == 0 ? 0xD86820 : i % 3 == 0 ? 0x8CA860 : 0xB8C4A8; // a few are embers
            int size = i % 7 == 0 ? 2 : 1;
            g.fill((int) x, (int) y, (int) x + size, (int) y + size, alpha << 24 | colour);
        }
    }
}

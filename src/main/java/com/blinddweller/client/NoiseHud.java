package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.gui.OverlayRegistry;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The noise meter in the bottom left corner: a mossy stone plate with an ear and ten rising bars.
 * The bars dance and sink, sound ripples into the ear, and when it gets too loud the stone cracks.
 */
public final class NoiseHud {
    private static final ResourceLocation PANEL = gui("panel"), CRACKS = gui("cracks"), EAR = gui("ear");
    private static final int W = 84, H = 30;

    private static int level;
    /** What the meter is showing: it chases the real level smoothly. */
    private static float shown, peak;
    private static long lastFrame, peakAt, hitAt = -10_000;

    private static ResourceLocation gui(String name) {
        return new ResourceLocation(BlindDweller.ID, "textures/gui/" + name + ".png");
    }

    public static void set(int value) {
        if (value > level) hitAt = System.currentTimeMillis();
        level = value;
    }

    public static int level() {
        return level;
    }

    private static void advance(long now) {
        float dt = Math.min(0.1f, Math.max(0, (now - lastFrame) / 1000f));
        lastFrame = now;
        if (shown < level) shown = Math.min(level, shown + dt * 55);
        else shown = Math.max(level, shown - dt * 9);
        if (shown >= peak) {
            peak = shown;
            peakAt = now;
        } else if (now - peakAt > 650) {
            peak = Math.max(shown, peak - dt * 11);
        }
    }

    private static int zone(int bar, int bright) {
        int rgb = bar < 3 ? 0x74A64C : bar < 7 ? 0xD6A23A : 0xC63C32;
        int r = Math.max(0, Math.min(255, (rgb >> 16 & 255) + bright));
        int g = Math.max(0, Math.min(255, (rgb >> 8 & 255) + bright));
        int b = Math.max(0, Math.min(255, (rgb & 255) + bright));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static void draw(PoseStack g, int screenHeight, long now) {
        advance(now);
        boolean danger = shown >= 7.5f;
        long sinceHit = now - hitAt;
        int x = 3, y = screenHeight - H - 3;
        if (danger) { // the whole plate trembles
            x += (int) (now / 40 % 3) - 1;
            y += (int) (now / 55 % 2);
        }
        Draw.blit(g, PANEL, x, y, 0, 0, W, H, W, H);

        // a red glow breathing around the plate
        if (danger) {
            int a = (int) (110 + 100 * Math.sin(now / 90.0));
            int red = a << 24 | 0xD03024;
            GuiComponent.fill(g, x + 2, y - 1, x + W - 2, y, red);
            GuiComponent.fill(g, x + 2, y + H, x + W - 2, y + H + 1, red);
            GuiComponent.fill(g, x - 1, y + 2, x, y + H - 2, red);
            GuiComponent.fill(g, x + W, y + 2, x + W + 1, y + H - 2, red);
        }

        // the ear twitches when a new sound reaches it
        boolean twitch = sinceHit < 220 && (sinceHit / 55) % 2 == 0;
        int ex = x + 5 + (twitch ? 1 : 0), ey = y + 7 - (twitch ? 1 : 0);
        float warm = Math.min(1, shown / 10f);
        RenderSystem.setShaderColor(1f, 1f - warm * 0.55f, 1f - warm * 0.6f, 1f);
        Draw.blit(g, EAR, ex, ey, 0, 0, 13, 16, 13, 16);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        // ripples travelling towards the ear, more and faster as the noise grows
        if (shown > 0.3f) {
            int waves = shown < 3 ? 1 : shown < 7 ? 2 : 3;
            long step = danger ? 70 : 120;
            for (int w = 0; w < waves; w++) {
                int phase = (int) ((now / step + w * 2) % 6);
                if (phase > 3) continue;
                int wx = x + 26 - phase * 2, half = 6 - phase, mid = y + 15;
                int color = (230 - phase * 45) << 24 | (zone((int) Math.min(9, shown), 40) & 0xFFFFFF);
                GuiComponent.fill(g, wx, mid - half + 1, wx + 1, mid + half, color);
                GuiComponent.fill(g, wx - 1, mid - half, wx, mid - half + 1, color);
                GuiComponent.fill(g, wx - 1, mid + half, wx, mid + half + 1, color);
            }
        }

        // the bars
        int base = y + H - 5;
        int sweep = (int) (now / 90 % 34); // a faint glint that wanders over a silent meter
        for (int i = 0; i < 10; i++) {
            int bx = x + 29 + i * 5, full = 7 + i + i / 3;
            float fill = Math.max(0, Math.min(1, shown - i));
            int slot = shown < 0.1f && (sweep == i || sweep == i + 1) ? 0xFF4A4F55 : 0xFF303338;
            GuiComponent.fill(g, bx, base - full, bx + 4, base, slot);
            GuiComponent.fill(g, bx, base - full, bx + 4, base - full + 1, 0xFF17181B);
            if (fill <= 0) continue;
            // lit bars bounce like a needle that cannot keep still
            double dance = Math.sin(now / 75.0 + i * 1.7) + Math.sin(now / 131.0 + i * 0.9);
            int jump = (int) Math.round(dance * (0.35 + shown / 14.0));
            int h = Math.max(2, Math.min(full + 1, Math.round(full * fill) + jump));
            GuiComponent.fill(g, bx, base - h, bx + 4, base, zone(i, 0));
            GuiComponent.fill(g, bx, base - h, bx + 1, base, zone(i, 45));
            GuiComponent.fill(g, bx + 3, base - h, bx + 4, base, zone(i, -55));
            GuiComponent.fill(g, bx, base - h, bx + 4, base - h + 1, zone(i, 85));
            for (int notch = base - 4; notch > base - h; notch -= 4) GuiComponent.fill(g, bx, notch, bx + 4, notch + 1, zone(i, -40));
        }
        // the loudest moment lingers, then drops
        if (peak > 0.6f) {
            int i = Math.min(9, (int) Math.ceil(peak) - 1), bx = x + 29 + i * 5;
            int py = base - (7 + i + i / 3) - 2;
            GuiComponent.fill(g, bx, py, bx + 4, py + 1, zone(i, 110));
        }

        if (danger) {
            Draw.blit(g, CRACKS, x, y, 0, 0, W, H, W, H);
            // grit shaken loose from the stone
            for (int p = 0; p < 7; p++) {
                long t = (now + p * 137L) % 600;
                int px = x + 6 + (p * 29 + (int) ((now + p * 137L) / 600) * 17) % 72;
                int py = y - 1 - (int) (t / 60) + (int) (t * t / 30000);
                GuiComponent.fill(g, px, py, px + 1, py + 1, p % 2 == 0 ? 0xFFB0A89C : 0xFF77726A);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Register {
        @SubscribeEvent
        public static void overlays(FMLClientSetupEvent event) {
            OverlayRegistry.registerOverlayTop("noise", (gui, graphics, partial, width, height) -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
                draw(graphics, height, System.currentTimeMillis());
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT)
    public static final class Reset {
        @SubscribeEvent
        public static void leave(ClientPlayerNetworkEvent.LoggedOutEvent event) {
            level = 0;
            shown = peak = 0;
        }
    }
}

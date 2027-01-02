package com.doctordweller;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The flask in the gap between hearts and hunger, filling with violet as the disease grows. */
@Mod.EventBusSubscriber(modid = DoctorDweller.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class Flask {
    private static final ResourceLocation EMPTY = tex("flask"), LIQUID = tex("flask_liquid"), SHINE = tex("flask_shine");
    private static final int W = 12, H = 22;
    /** The rows of the texture that hold liquid. */
    private static final int TOP = 4, BOTTOM = 20;

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(DoctorDweller.ID, "textures/gui/" + name + ".png");
    }

    @SubscribeEvent
    public static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(), "flask", Flask::draw);
    }

    private static void draw(ForgeGui gui, GuiGraphics graphics, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !gui.shouldDrawSurvivalElements()) return;
        // just above the experience level number
        int x = width / 2 - W / 2, y = height - 36 - H;
        RenderSystem.enableBlend();
        graphics.blit(EMPTY, x, y, 0, 0, W, H, W, H);

        float fill = Math.min(1F, Disease.shown / (float) Disease.MAX);
        int rows = Math.round(fill * (BOTTOM - TOP));
        if (rows > 0) {
            int from = BOTTOM - rows;
            graphics.blit(LIQUID, x, y + from, 0, from, W, rows, W, H);
            // a lighter, slowly rocking surface and a bubble rising through it
            long time = mc.level == null ? 0 : mc.level.getGameTime();
            int left = from < 6 ? 5 : from == 6 || from == 19 ? 4 : 3;
            int right = W - left;
            graphics.fill(x + left, y + from, x + right, y + from + 1, 0xFFD796FF);
            int crest = left + (int) ((time / 6) % (right - left - 1));
            graphics.fill(x + crest, y + from, x + crest + 2, y + from + 1, 0xFFF0D0FF);
            if (rows > 3) {
                int up = (int) ((time / 5) % (rows - 1));
                graphics.fill(x + 6, y + BOTTOM - 1 - up, x + 7, y + BOTTOM - up, 0xB0F0D0FF);
            }
        }
        RenderSystem.enableBlend();   // the fills above switch it off
        graphics.blit(SHINE, x, y, 0, 0, W, H, W, H);
        RenderSystem.disableBlend();
        // keep the name of the held item from being written across the stopper
        gui.leftHeight = Math.max(gui.leftHeight, 36 + H + 10);
    }
}

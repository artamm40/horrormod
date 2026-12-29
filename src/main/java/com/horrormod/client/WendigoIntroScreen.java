package com.horrormod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import com.horrormod.compat.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Once per launch: the line is written letter by letter in a flowing hand, the letters of another name light up
 * in it, the rest fall away, those walk together and become the name itself.
 */
public class WendigoIntroScreen extends Screen {
    private static final ResourceLocation LETTERS = art("intro_letters"), GLOW = art("intro_glow"), LOGO = art("logo");

    private long start;
    private boolean beat, roared;

    public WendigoIntroScreen() {
        super(com.horrormod.compat.Text.literal("When the Dying Go"));
    }

    private static ResourceLocation art(String name) {
        return new ResourceLocation(HorrorMod.ID, "textures/gui/menu/" + name + ".png");
    }

    private static float ease(float t, float from, float to) {
        float x = Mth.clamp((t - from) / (to - from), 0, 1);
        return x * x * (3 - 2 * x);
    }

    private void sound(SoundEvent event, float pitch, float volume) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    private void done() {
        WendigoMenuScreen.fadeIn();
        minecraft.setScreen(new WendigoMenuScreen());
    }

    @Override
    public void render(PoseStack pose, int mouseX, int mouseY, float partial) {
        GuiGraphics g = new GuiGraphics(pose);
        g.fill(0, 0, width, height, 0xFF000000);
        if (minecraft.getOverlay() != null) return; // still loading: the clock has not started
        if (start == 0) start = System.currentTimeMillis();
        float t = (System.currentTimeMillis() - start) / 1000F;
        if (t > 10.2F) {
            done();
            return;
        }
        if (t > 3.6F && !beat) {
            beat = true;
            sound(SoundEvents.NOTE_BLOCK_BASEDRUM, 0.8F, 1.0F);
        }
        if (t > 6.6F && !roared) {
            roared = true;
            sound(ModSounds.ROAR.get(), 0.85F, 0.8F);
        }
        float scale = Math.min(width * 0.8F, 380F) / IntroLetters.WIDTH;
        float left = width / 2F - IntroLetters.WIDTH * scale / 2, joined = width / 2F - IntroLetters.JOINED * scale / 2;
        float top = height / 2F - IntroLetters.MIDDLE * scale;
        float walk = ease(t, 5.2F, 6.5F), becomes = ease(t, 6.5F, 7.2F), out = 1 - ease(t, 9.4F, 10.2F);
        RenderSystem.enableBlend();
        for (int[] l : IntroLetters.LETTERS) {
            int place = l[0], kept = l[8];
            float written = ease(t, 0.5F + place * 0.12F, 1.2F + place * 0.12F);
            float x = left + l[5] * scale, y = top + l[6] * scale + (1 - written) * 7;
            if (kept < 0) { // sinks and is gone, like ash
                float gone = ease(t, 4.3F + place * 0.03F, 5.2F + place * 0.03F);
                letter(g, LETTERS, l, x, y + gone * 14, scale, 0.90F, 0.86F, 0.78F, written * (1 - gone));
                continue;
            }
            float lit = ease(t, 3.6F + kept * 0.14F, 4.1F + kept * 0.14F);
            x = Mth.lerp(walk, x, joined + l[7] * scale);
            float here = written * (1 - becomes);
            // while it is being written it shines a little; once chosen, red
            letter(g, GLOW, l, x, y, scale, 0.75F, 0.05F, 0.03F, lit * here);
            letter(g, GLOW, l, x, y, scale, 0.9F, 0.85F, 0.7F, (1 - lit) * written * (1 - ease(t, 1.3F + place * 0.12F, 2.4F + place * 0.12F)) * 0.6F);
            letter(g, LETTERS, l, x, y, scale, Mth.lerp(lit, 0.90F, 0.86F), Mth.lerp(lit, 0.86F, 0.14F),
                    Mth.lerp(lit, 0.78F, 0.10F), here);
        }
        if (becomes > 0) name(g, t, becomes * out);
        g.setColor(1, 1, 1, 1);
    }

    /** The name in its own letters, swelling slowly, a red flash as it arrives. */
    private void name(GuiGraphics g, float t, float alpha) {
        float flash = Math.max(0, 1 - Math.abs(t - 6.9F) / 0.5F);
        if (flash > 0) g.fill(0, 0, width, height, (int) (flash * 70) << 24 | 0x6A0000);
        float wide = Math.min(width * 0.82F, 360F) * (0.94F + 0.1F * ease(t, 6.5F, 10.2F));
        float shake = flash * 2.5F * Mth.sin(t * 90);
        g.pose().pushPose();
        g.pose().translate(width / 2F - wide / 2 + shake, height / 2F - wide * 280 / 1100 * 0.45F, 0);
        g.pose().scale(wide / 1100, wide / 1100, 1);
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.blit(LOGO, 0, 0, 0, 0, 1100, 280, 1100, 280);
        g.pose().popPose();
    }

    private static void letter(GuiGraphics g, ResourceLocation sheet, int[] l, float x, float y, float scale,
                               float red, float green, float blue, float alpha) {
        if (alpha <= 0.01F) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        RenderSystem.enableBlend();
        g.setColor(red, green, blue, Math.min(1, alpha));
        g.blit(sheet, 0, 0, l[1], l[2], l[3], l[4], IntroLetters.ATLAS_W, IntroLetters.ATLAS_H);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (start != 0) done();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (start != 0) done();
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}

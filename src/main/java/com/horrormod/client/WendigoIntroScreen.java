package com.horrormod.client;

import com.horrormod.ModSounds;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Once per launch: the name comes up white on black, and what is hidden in it walks together. */
public class WendigoIntroScreen extends Screen {
    private static final String NAME = "WHEN THE DYING GO";
    /** Where the letters of the other name sit inside this one. */
    private static final int[] KEPT = {0, 2, 3, 9, 11, 15, 16};

    private long start;
    private boolean beat, roared;

    public WendigoIntroScreen() {
        super(Component.literal("When the Dying Go"));
    }

    private static float ease(float t, float from, float to) {
        float x = Mth.clamp((t - from) / (to - from), 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static int mix(int a, int b, float f) {
        int r = (int) Mth.lerp(f, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(f, a >> 8 & 255, b >> 8 & 255);
        return r << 16 | g << 8 | (int) Mth.lerp(f, a & 255, b & 255);
    }

    private void sound(SoundEvent event, float pitch, float volume) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    private void done() {
        WendigoMenuScreen.fadeIn();
        minecraft.setScreen(new WendigoMenuScreen());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xFF000000);
        if (minecraft.getOverlay() != null) return; // still loading: the clock has not started
        if (start == 0) start = System.currentTimeMillis();
        float t = (System.currentTimeMillis() - start) / 1000F;
        if (t > 9.4F) {
            done();
            return;
        }
        if (t > 3.4F && !beat) {
            beat = true;
            sound(SoundEvents.WARDEN_HEARTBEAT, 0.8F, 1.0F);
        }
        if (t > 6.4F && !roared) {
            roared = true;
            sound(ModSounds.ROAR.get(), 0.85F, 0.8F);
        }
        float scale = Math.min(3F, (width - 24F) / font.width(NAME));
        float grown = scale * (1 + 0.45F * ease(t, 5.2F, 7.0F));
        int word = 0;
        for (int i : KEPT) word += font.width(NAME.substring(i, i + 1));
        float white = ease(t, 0.6F, 2.1F), others = 1 - ease(t, 4.4F, 5.2F), walk = ease(t, 5.2F, 6.4F);
        float red = ease(t, 6.4F, 7.0F), out = 1 - ease(t, 8.6F, 9.4F);
        float left = width / 2F - font.width(NAME) * scale / 2, joined = width / 2F - word * grown / 2;
        int next = 0;
        float along = 0;
        for (int i = 0; i < NAME.length(); i++) {
            String letter = NAME.substring(i, i + 1);
            boolean kept = next < KEPT.length && KEPT[next] == i;
            float x = left + font.width(NAME.substring(0, i)) * scale, size = scale, alpha = white * out;
            int colour = 0xFFFFFF;
            if (kept) {
                float lit = ease(t, 3.4F + next * 0.13F, 3.75F + next * 0.13F);
                x = Mth.lerp(walk, x, joined + along * grown);
                size = Mth.lerp(walk, scale, grown);
                colour = mix(mix(0xFFFFFF, 0xFFD0C8, lit), 0xC4201A, red);
                if (lit > 0) { // a red light behind it
                    for (int d = 0; d < 4; d++) {
                        draw(g, letter, x + (d < 2 ? d * 2 - 1 : 0) * size * 0.8F,
                                height / 2F + (d >= 2 ? d * 2 - 5 : 0) * size * 0.8F, size, 0x8A0E08, 0.45F * lit * out);
                    }
                }
                along += font.width(letter);
                next++;
            } else {
                alpha *= others;
            }
            draw(g, letter, x, height / 2F, size, colour, alpha);
        }
    }

    private void draw(GuiGraphics g, String letter, float x, float y, float scale, int colour, float alpha) {
        int a = (int) (Mth.clamp(alpha, 0, 1) * 255);
        if (a < 8) return; // the font draws nearly-clear text as solid
        g.pose().pushPose();
        g.pose().translate(x, y - 4 * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, letter, 0, 0, a << 24 | colour, false);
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

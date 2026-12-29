package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.gui.ModListScreen;

import java.util.Random;

/**
 * The main menu: black. Words that wake when pointed at, claws across the one pressed, ash drifting and, now
 * and then, two eyes somewhere in the dark.
 */
public class WendigoMenuScreen extends Screen {
    private static final ResourceLocation LOGO = art("logo"), SUBTITLE = art("subtitle");
    private static final long STRIKE = 320;
    private static long fadeFrom;

    private long opened, pressedAt;
    private Runnable pending;

    private static ResourceLocation art(String name) {
        return ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "textures/gui/menu/" + name + ".png");
    }

    static void fadeIn() {
        fadeFrom = System.currentTimeMillis();
    }

    public WendigoMenuScreen() {
        super(Component.literal("Wendigo"));
    }

    private int logoWidth() {
        return Math.min(230, Math.min((int) (width * 0.6F), (int) (height * 0.9F)));
    }

    private int logoTop() {
        return Math.max(6, height / 14);
    }

    private int top() {
        return logoTop() + logoWidth() * 56 / 220 + logoWidth() * 3 / 20 + 6;
    }

    @Override
    protected void init() {
        if (opened == 0) opened = System.currentTimeMillis();
        pending = null;
        int gap = Mth.clamp((height - top() - 16) / 5, 20, 27), y = top();
        add(y, 0, "menu.singleplayer", () -> minecraft.setScreen(new SelectWorldScreen(this)));
        add(y + gap, 1, "menu.multiplayer", () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning
                ? new JoinMultiplayerScreen(this) : new SafetyScreen(this))).active = minecraft.allowsMultiplayer();
        add(y + gap * 2, 2, "fml.menu.mods", () -> minecraft.setScreen(new ModListScreen(this)));
        add(y + gap * 3, 3, "menu.options", () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)));
        add(y + gap * 4, 4, "menu.quit", () -> minecraft.stop());
    }

    private Button add(int y, int order, String key, Runnable action) {
        int w = 170;
        return addRenderableWidget(new Word((width - w) / 2, y, w, order, Component.translatable(key), action));
    }

    @Override
    public void tick() {
        if (pending != null && System.currentTimeMillis() - pressedAt >= STRIKE) {
            Runnable action = pending;
            pending = null;
            action.run();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // the whole picture is ours: no panorama and no blur over it
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        long now = System.currentTimeMillis();
        g.fill(0, 0, width, height, 0xFF000000);
        ash(g, now);
        eyes(g, now);
        RenderSystem.enableBlend();
        int lw = logoWidth(), y = logoTop();
        float breathe = 0.92F + Mth.sin(now / 900F) * 0.08F;
        RenderSystem.setShaderColor(breathe, breathe, breathe, 1);
        g.blit(LOGO, (width - lw) / 2, y, lw, lw * 56 / 220, 0, 0, 1100, 280, 1100, 280);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        int sw = lw * 3 / 4;
        g.blit(SUBTITLE, (width - sw) / 2, y + lw * 56 / 220 - 3, sw, sw / 5, 0, 0, 880, 176, 880, 176);
        g.drawString(font, "Minecraft " + SharedConstants.getCurrentVersion().getName(), 4, height - 11, 0x4A4A44);
        String owner = "Copyright Mojang AB. Do not distribute!";
        g.drawString(font, owner, width - font.width(owner) - 4, height - 11, 0x4A4A44);
        super.render(g, mouseX, mouseY, partial);
        float fade = 1 - (now - fadeFrom) / 1200F;
        if (fade > 0.03F) g.fill(0, 0, width, height, (int) (Math.min(1, fade) * 255) << 24);
    }

    /** A few grey flecks rising. */
    private void ash(GuiGraphics g, long now) {
        Random r = new Random(7);
        for (int i = 0; i < 45; i++) {
            float speed = 4 + r.nextFloat() * 9, phase = r.nextFloat() * 6.28F, x = r.nextFloat() * width;
            float y = height - (r.nextFloat() * height + now / 1000F * speed) % height;
            int light = 30 + r.nextInt(55);
            int px = (int) (x + Mth.sin(now / 1400F + phase) * 5);
            g.fill(px, (int) y, px + 1, (int) y + 1, 0xFF000000 | light * 0x010101);
        }
    }

    /** Every few seconds it looks out from one side or the other, blinks, and is gone. */
    private void eyes(GuiGraphics g, long now) {
        long since = now - opened, turn = since / 7000, t = since % 7000;
        if (t < 2600 || t > 5600 || width < 360) return;
        Random r = new Random(turn * 31 + 5);
        int x = r.nextBoolean() ? width / 10 + r.nextInt(width / 10) : width - width / 10 - r.nextInt(width / 10) - 16;
        int y = height / 4 + r.nextInt(height / 2);
        float seen = Math.min(1, Math.min(t - 2600, 5600 - t) / 700F);
        if (t > 4300 && t < 4420) return; // a blink
        int alpha = (int) (seen * 220);
        for (int eye = 0; eye < 2; eye++) {
            int ex = x + eye * 13;
            g.fill(ex - 2, y - 1, ex + 5, y + 4, (alpha / 7) << 24 | 0xFF6010);
            g.fill(ex, y, ex + 3, y + 2, alpha << 24 | 0xFFC060);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private class Word extends Button {
        private final int order;
        private float glow;
        private long last;

        Word(int x, int y, int w, int order, Component label, Runnable action) {
            super(x, y, w, 20, label, b -> {
                if (pending == null) {
                    pending = action;
                    pressedAt = System.currentTimeMillis();
                }
            }, DEFAULT_NARRATION);
            this.order = order;
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 0.7F));
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.0F));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            long now = System.currentTimeMillis();
            boolean over = isHoveredOrFocused() && active;
            if (over && glow == 0) {
                Minecraft.getInstance().getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.SOUL_ESCAPE.value(), 0.6F, 0.6F));
            }
            float step = last == 0 ? 0 : (now - last) / 180F;
            last = now;
            glow = Mth.clamp(glow + (over ? step : -step), 0, 1);
            if (over && glow == 0) glow = 0.01F;

            float in = Mth.clamp((now - Math.max(opened, fadeFrom) - 250 - order * 130) / 450F, 0, 1);
            in = 1 - (1 - in) * (1 - in);
            if (in < 0.05F) return;
            int cx = getX() + getWidth() / 2, cy = getY() + 10;
            var font = Minecraft.getInstance().font;
            String text = getMessage().getString();
            int half = font.width(text) / 2;

            g.pose().pushPose();
            float shake = over && now % 1700 < 90 ? (now % 30 < 15 ? 1 : -1) : 0; // a twitch now and then
            g.pose().translate(cx + shake, cy + (1 - in) * 10, 0);
            float size = 1 + glow * 0.22F;
            g.pose().scale(size, size, 1);
            int alpha = (int) (in * 255) << 24;
            if (glow > 0.05F) { // a red ghost to either side
                int ghost = (int) (glow * 120) << 24 | 0xB01010;
                g.drawString(font, text, -half - 1, -4, ghost, false);
                g.drawString(font, text, -half + 1, -3, ghost, false);
            }
            int colour = !active ? 0x45453F : mix(0x8C897E, 0xFFE4D0, glow);
            g.drawString(font, text, -half, -4, alpha | colour, false);
            g.pose().popPose();

            // a scratch opens under the word
            int reach = (int) ((half + 14) * glow);
            for (int i = -reach; i < reach; i += 2) {
                int jag = Math.floorMod(i * 7 + order * 3, 5) / 3;
                g.fill(cx + i, cy + 8 + jag, cx + i + 2, cy + 9 + jag, 0xFFA01414);
            }
            // and fangs of it close in from both ends
            if (glow > 0.05F) {
                int away = (int) (half * size + 12 + (1 - glow) * 30 + Mth.sin(now / 220F) * 2);
                int ink = (int) (glow * 255) << 24 | 0xC01818;
                for (int k = 0; k < 6; k++) {
                    g.fill(cx - away - k, cy - k / 2 - 1, cx - away - k + 1, cy + k / 2 + 1, ink);
                    g.fill(cx + away + k, cy - k / 2 - 1, cx + away + k + 1, cy + k / 2 + 1, ink);
                }
            }
            if (pending != null && isHoveredOrFocused()) claws(g, cx, cy, (now - pressedAt) / (float) STRIKE);
        }

        /** Three strokes torn across it. */
        private void claws(GuiGraphics g, int cx, int cy, float t) {
            for (int c = -1; c <= 1; c++) {
                float drawn = Mth.clamp(t * 2.2F - (c + 1) * 0.2F, 0, 1);
                for (int i = 0; i < 46 * drawn; i++) {
                    int x = cx + c * 22 + 18 - i, y = cy - 17 + i * 3 / 4;
                    int thick = 1 + (int) (3 * Mth.sin((float) Math.PI * i / 46F));
                    g.fill(x, y, x + thick, y + 1, 0xFFC81818);
                    g.fill(x + thick, y, x + thick + 1, y + 1, 0xFF400404);
                }
            }
            g.fill(0, 0, Minecraft.getInstance().getWindow().getGuiScaledWidth(),
                    Minecraft.getInstance().getWindow().getGuiScaledHeight(),
                    (int) (Mth.clamp(t - 0.35F, 0, 1) * 1.5F * 255) << 24);
        }
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            out |= (int) Mth.lerp(t, a >> shift & 255, b >> shift & 255) << shift;
        }
        return out;
    }
}

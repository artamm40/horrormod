package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.ModListScreen;

/** The main menu: the beast in the pines, moss, old planks to press. */
public class WendigoMenuScreen extends Screen {
    private static final ResourceLocation BACK = art("background"), EYES = art("eyes"), FOG = art("fog"),
            LOGO = art("logo"), BUTTON = art("button");
    private static long fadeFrom;

    private static ResourceLocation art(String name) {
        return new ResourceLocation(HorrorMod.ID, "textures/gui/menu/" + name + ".png");
    }

    static void fadeIn() {
        fadeFrom = System.currentTimeMillis();
    }

    public WendigoMenuScreen() {
        super(Component.literal("Wendigo"));
    }

    private int logoWidth() {
        return Math.min(220, (int) (width * 0.46F));
    }

    private int top() {
        return Math.max(8, height / 12) + logoWidth() * 56 / 220 + 20;
    }

    @Override
    protected void init() {
        int x = Math.max(10, width / 24), w = Mth.clamp((int) (width * 0.36F), 140, 190);
        int gap = Math.min(26, Math.max(21, (height - top() - 16) / 5)), y = top();
        add(x, y, w, "menu.singleplayer", () -> minecraft.setScreen(new SelectWorldScreen(this)));
        add(x, y + gap, w, "menu.multiplayer", () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning
                ? new JoinMultiplayerScreen(this) : new SafetyScreen(this))).active = minecraft.allowsMultiplayer();
        add(x, y + gap * 2, w, "fml.menu.mods", () -> minecraft.setScreen(new ModListScreen(this)));
        add(x, y + gap * 3, w, "menu.options", () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)));
        add(x, y + gap * 4, w, "menu.quit", () -> minecraft.stop());
    }

    private Button add(int x, int y, int w, String key, Runnable press) {
        return addRenderableWidget(new Plank(x, y, w, Component.translatable(key), press));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float t = (System.currentTimeMillis() % 3_600_000L) / 1000F;
        // the picture fills the window and keeps to the right, where the beast is
        float scale = Math.max(width / 960F, height / 540F);
        int w = Mth.ceil(960 * scale), h = Mth.ceil(540 * scale), left = width - w, up = (height - h) / 2;
        g.fill(0, 0, width, height, 0xFF000000);
        g.blit(BACK, left, up, w, h, 0, 0, 960, 540, 960, 540);
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, 0.45F + 0.55F * Math.max(0, Mth.sin(t * 1.3F)));
        g.blit(EYES, left, up, w, h, 0, 0, 960, 540, 960, 540);
        g.setColor(1, 1, 1, 1);
        int band = height / 3, drift = (int) (t * 9) % width;
        for (int i = -1; i <= 0; i++) g.blit(FOG, drift + i * width, height - band, width, band, 0, 0, 512, 128, 512, 128);
        RenderSystem.enableBlend();
        int lw = logoWidth(), x = Math.max(8, width / 32), y = Math.max(8, height / 12);
        g.blit(LOGO, x, y, lw, lw * 56 / 220, 0, 0, 220, 56, 220, 56);
        g.drawString(font, "When the Dying Go", x + 8, y + lw * 56 / 220 + 4, 0xB0BAA6);
        g.drawString(font, "Minecraft " + SharedConstants.getCurrentVersion().getName(), 4, height - 11, 0x96A08C);
        String owner = "Copyright Mojang AB. Do not distribute!";
        g.drawString(font, owner, width - font.width(owner) - 4, height - 11, 0x96A08C);
        super.render(g, mouseX, mouseY, partial);
        float fade = 1 - (System.currentTimeMillis() - fadeFrom) / 1200F;
        if (fade > 0.03F) g.fill(0, 0, width, height, (int) (Math.min(1, fade) * 255) << 24);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private static class Plank extends Button {
        Plank(int x, int y, int w, Component label, Runnable press) {
            super(x, y, w, 20, label, b -> press.run(), DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            boolean over = isHoveredOrFocused() && active;
            RenderSystem.enableBlend();
            g.blit(BUTTON, getX(), getY(), getWidth(), 20, 0, over ? 22 : 0, 180, 22, 180, 44);
            g.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, getMessage(),
                    getX() + getWidth() / 2, getY() + 6, !active ? 0x807868 : over ? 0xFFECC8 : 0xDED6BE);
        }
    }
}

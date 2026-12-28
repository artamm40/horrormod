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

/** The main menu: the beast in the forest, moss, old planks to press. */
public class WendigoMenuScreen extends Screen {
    private static final ResourceLocation LOGO = art("logo"), SUBTITLE = art("subtitle"), BUTTON = art("button");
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
        return Math.max(8, height / 12) + logoWidth() * 56 / 220 + 28;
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
        MenuScene.draw(g, width, height, true);
        RenderSystem.enableBlend();
        int lw = logoWidth(), x = Math.max(8, width / 32), y = Math.max(8, height / 12);
        g.blit(LOGO, x, y, lw, lw * 56 / 220, 0, 0, 1100, 280, 1100, 280);
        int sw = lw * 3 / 4;
        g.blit(SUBTITLE, x + 6, y + lw * 56 / 220 - 3, sw, sw / 5, 0, 0, 880, 176, 880, 176);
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

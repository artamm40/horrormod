package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.fear.Protection;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Bottom right: how lit it is around you, shown by an old flashlight that shines, glimmers or is dead. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class FlashlightHud {
    private static final ResourceLocation SHEET = new ResourceLocation(HorrorMod.ID, "textures/gui/flashlight_hud.png");
    private static final String[] NAMES = {"темно", "полутьма", "светло"};
    private static final int[] COLOURS = {0xFFC0483C, 0xFFC2A878, 0xFFF2E9C8};

    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("light_around", (gui, graphics, partialTick, width, height) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
            int level = Protection.level(mc.player);
            int x = width - 70, y = height - 32;

            RenderSystem.enableBlend();
            graphics.blit(SHEET, x, y, 64, 28, 0, 56 * (2 - level), 128, 56, 128, 168);
            graphics.drawString(mc.font, NAMES[level], x - mc.font.width(NAMES[level]) - 2, y + 10, COLOURS[level], true);
        });
    }
}

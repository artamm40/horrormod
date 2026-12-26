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

/** Bottom right: how lit it is around you, shown by a see-through flashlight with four levels. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class FlashlightHud {
    private static final ResourceLocation SHEET = new ResourceLocation(HorrorMod.ID, "textures/gui/flashlight_hud.png");
    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("light_around", (gui, graphics, partialTick, width, height) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
            int level = Protection.level(mc.player);
            int x = width - 54, y = height - 26;

            RenderSystem.enableBlend();
            graphics.blit(SHEET, x, y, 48, 22, 0, 44 * level, 96, 44, 96, 176);
        });
    }
}

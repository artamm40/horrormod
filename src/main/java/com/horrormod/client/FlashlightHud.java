package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.fear.Protection;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Bottom right: how lit it is around you, shown by a see-through flashlight with four levels. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class FlashlightHud {
    private static final ResourceLocation SHEET = new ResourceLocation(HorrorMod.ID, "textures/gui/flashlight_hud.png");
    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        net.minecraftforge.client.gui.OverlayRegistry.registerOverlayTop("light_around", (gui, pose_, partialTick, width, height) -> {
            com.horrormod.compat.GuiGraphics graphics = new com.horrormod.compat.GuiGraphics(pose_);
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
            int level = Protection.level(mc.player);
            int x = width - 36, y = height - 18;

            RenderSystem.enableBlend();
            graphics.blit(SHEET, x, y, 0, 14 * level, 32, 14, 32, 56);
        });
    }
}

package com.horrormod.client;


import com.horrormod.HorrorMod;
import com.horrormod.fear.Protection;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** Bottom right: how lit it is around you, shown by a see-through flashlight with four levels. */
@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
public class FlashlightHud {
    private static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "textures/gui/flashlight_hud.png");
    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "light_around"), (graphics, delta) -> {
            int width = graphics.guiWidth(), height = graphics.guiHeight();
            float partialTick = delta.getGameTimeDeltaPartialTick(false);
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
            int level = Protection.level(mc.player);
            int x = width - 36, y = height - 18;

            RenderSystem.enableBlend();
            graphics.blit(SHEET, x, y, 0, 14 * level, 32, 14, 32, 56);
        });
    }
}

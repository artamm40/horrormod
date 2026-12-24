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

/** The flame in the bottom right corner: it burns in the light and goes dull in the dark. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class SafetyFlame {
    private static final ResourceLocation SHEET = new ResourceLocation(HorrorMod.ID, "textures/gui/flame.png");

    private static float burn; // 0 dull .. 1 burning, eased so it does not blink

    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("safety_flame", (gui, graphics, partialTick, width, height) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
            boolean lit = Protection.isLit(mc.player);
            burn += ((lit ? 1.0F : 0.0F) - burn) * 0.08F;
            int frame = (mc.player.tickCount / 3) % 4;
            int x = width - 24, y = height - 23; // the lowest flame pixel touches the bottom edge

            RenderSystem.enableBlend();
            graphics.blit(SHEET, x, y, frame * 16, 24, 16, 24, 64, 48); // dull
            graphics.setColor(1.0F, 1.0F, 1.0F, burn);
            graphics.blit(SHEET, x, y, lit ? frame * 16 : 0, 0, 16, 24, 64, 48);
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        });
    }
}

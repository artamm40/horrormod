package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.net.TrapState;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.horrormod.compat.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Top centre: the face (green or red), the campfire or the hiding timer. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class TrapHud {
    private static final ResourceLocation RED = new ResourceLocation(HorrorMod.ID, "textures/gui/trap_red.png");
    private static final ResourceLocation GREEN = new ResourceLocation(HorrorMod.ID, "textures/gui/trap_green.png");
    private static final ResourceLocation FIRE = new ResourceLocation(HorrorMod.ID, "textures/gui/trap_fire.png");
    private static TrapState state = new TrapState(TrapState.NONE, 0, 0);
    private static long heard;

    public static void accept(TrapState now) {
        state = now;
        heard = System.currentTimeMillis();
    }

    private static void big(GuiGraphics graphics, Font font, String text, int centre, int y, float size, int colour) {
        graphics.pose().pushPose();
        graphics.pose().translate(centre, y, 0);
        graphics.pose().scale(size, size, 1);
        graphics.drawCenteredString(font, text, 0, 0, colour);
        graphics.pose().popPose();
    }

    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        net.minecraftforge.client.gui.OverlayRegistry.registerOverlayTop("trap", (gui, pose_, partialTick, width, height) -> {
            com.horrormod.compat.GuiGraphics graphics = new com.horrormod.compat.GuiGraphics(pose_);
            // the server stops talking when the game is over
            if (state.phase() == TrapState.NONE || System.currentTimeMillis() - heard > 3000) return;
            Font font = Minecraft.getInstance().font;
            int centre = width / 2;
            if (state.phase() == TrapState.BLINK) {
                graphics.fill(0, 0, width, height, 0xFF000000); // the blink
            } else if (state.phase() == TrapState.FIRE) {
                graphics.blit(FIRE, centre - 24, 6, 48, 48, 0.0F, 0.0F, 32, 32, 32, 32);
                big(graphics, font, com.horrormod.compat.Text.translatable("trap.horrormod.find_fire").getString(), centre, 58, 1.25F, 0xFFFFA040);
            } else if (state.phase() == TrapState.HIDE || state.phase() == TrapState.SEEK) {
                big(graphics, font, "Hide", centre, 8, 2.5F, 0xFFD02020);
                int s = state.seconds();
                big(graphics, font, String.format("%d:%02d", s / 60, s % 60), centre, 32, 2.0F,
                        state.phase() == TrapState.HIDE ? 0xFFFFFFFF : 0xFFFF6060);
            } else {
                graphics.blit(state.phase() == TrapState.RED ? RED : GREEN, centre - 24, 6, 48, 48,
                        0.0F, 0.0F, 32, 32, 32, 32);
            }
        });
    }
}

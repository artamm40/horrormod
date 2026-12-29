package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.net.CrawlState;
import com.horrormod.net.Net;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public class CrawlKey {
    static final KeyMapping KEY = new KeyMapping("key.horrormod.crawl", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_C, "key.categories.movement");

    @Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class Register {
        @SubscribeEvent
        public static void keys(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
            net.minecraftforge.client.ClientRegistry.registerKeyBinding(KEY);
        }
    }

    @Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
    public static class Press {
        private static LocalPlayer down; // the player who is crawling; a new one after death stands

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            LocalPlayer player = Minecraft.getInstance().player;
            while (KEY.consumeClick()) {
                if (player == null || player.isSpectator()) continue;
                down = down == player ? null : player;
                player.setForcedPose(down == player ? Pose.SWIMMING : null);
                Net.toServer(new CrawlState(down == player));
            }
        }
    }
}

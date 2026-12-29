package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.block.Torches;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.gui.OverlayRegistry;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * The durability bar under a torch that has started burning. 1.18.2 cannot decorate another game's item,
 * so the bar is painted over the hotbar and over open containers.
 */
public class TorchBar {
    private static void bar(PoseStack pose, ItemStack stack, int x, int y) {
        if (!stack.is(Items.TORCH) || !stack.hasTag()) return;
        int burn = stack.getTag().getInt("Burn");
        if (burn <= 0) return;
        float left = Mth.clamp(1.0F - burn / (float) Torches.HAND_STEPS, 0.0F, 1.0F);
        int colour = Mth.hsvToRgb(left / 3.0F, 1.0F, 1.0F) | 0xFF000000;
        RenderSystem.disableDepthTest();
        GuiComponent.fill(pose, x + 2, y + 13, x + 15, y + 15, 0xFF000000);
        GuiComponent.fill(pose, x + 2, y + 13, x + 2 + Math.round(13 * left), y + 14, colour);
        RenderSystem.enableDepthTest();
    }

    @Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class Hotbar {
        @SubscribeEvent
        public static void register(FMLClientSetupEvent event) {
            OverlayRegistry.registerOverlayTop("torch_bar", (gui, pose, partial, width, height) -> {
                Player player = Minecraft.getInstance().player;
                if (player == null || player.isSpectator() || Minecraft.getInstance().options.hideGui) return;
                for (int i = 0; i < 9; i++) {
                    bar(pose, player.getInventory().getItem(i), width / 2 - 90 + i * 20 + 2, height - 19);
                }
                bar(pose, player.getOffhandItem(), player.getMainArm().getOpposite() == net.minecraft.world.entity.HumanoidArm.LEFT
                        ? width / 2 - 91 - 26 : width / 2 + 91 + 10, height - 19);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
    public static class Containers {
        @SubscribeEvent
        public static void draw(ScreenEvent.DrawScreenEvent.Post event) {
            if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
            PoseStack pose = event.getPoseStack();
            for (Slot slot : screen.getMenu().slots) {
                bar(pose, slot.getItem(), screen.getGuiLeft() + slot.x, screen.getGuiTop() + slot.y);
            }
        }
    }
}

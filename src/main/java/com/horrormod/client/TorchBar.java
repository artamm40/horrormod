package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.block.Torches;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The durability bar under a torch that has started burning. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class TorchBar {
    @SubscribeEvent
    public static void register(RegisterItemDecorationsEvent event) {
        event.register(Items.TORCH, (graphics, font, stack, x, y) -> {
            int burn = stack.hasTag() ? stack.getTag().getInt("Burn") : 0;
            if (burn <= 0) return false;
            float left = Mth.clamp(1.0F - burn / (float) Torches.HAND_STEPS, 0.0F, 1.0F);
            int colour = Mth.hsvToRgb(left / 3.0F, 1.0F, 1.0F) | 0xFF000000;
            graphics.fill(RenderType.guiOverlay(), x + 2, y + 13, x + 15, y + 15, 0xFF000000);
            graphics.fill(RenderType.guiOverlay(), x + 2, y + 13, x + 2 + Math.round(13 * left), y + 14, colour);
            return false;
        });
    }
}

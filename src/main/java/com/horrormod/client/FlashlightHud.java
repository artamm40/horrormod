package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.item.FlashlightItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The charge of the flashlight in the bottom right corner: a little flashlight that fills up with energy. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class FlashlightHud {
    private static final ResourceLocation SHEET = new ResourceLocation(HorrorMod.ID, "textures/gui/flashlight_hud.png");
    private static final int CELLS = 17;

    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("flashlight_charge", (gui, graphics, partialTick, width, height) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
            ItemStack torch = find(mc);
            if (torch.isEmpty()) return;
            float charge = FlashlightItem.charge(torch);
            boolean on = FlashlightItem.isOn(torch) && (torch == mc.player.getMainHandItem()
                    || torch == mc.player.getOffhandItem());
            int x = width - 70, y = height - 32;

            RenderSystem.enableBlend();
            graphics.blit(SHEET, x, y, 64, 28, 0, 0, 32, 14, 32, 42);
            int cells = (int) Math.ceil(CELLS * charge);
            if (cells > 0) {
                if (charge < 0.2F) graphics.setColor(1.0F, 0.4F, 0.6F, 1.0F); // nearly empty: red
                graphics.blit(SHEET, x + 8, y, cells * 2, 28, 4, 14, cells, 14, 32, 42);
                graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
            if (on) graphics.blit(SHEET, x, y, 64, 28, 0, 28, 32, 14, 32, 42);
            String percent = Math.round(charge * 100) + "%";
            graphics.drawString(mc.font, percent, x - mc.font.width(percent) - 3, y + 10, 0xFFE6E9F0, true);
        });
    }

    /** The one in hand, or else the first one carried. */
    private static ItemStack find(Minecraft mc) {
        for (ItemStack stack : new ItemStack[]{mc.player.getMainHandItem(), mc.player.getOffhandItem()}) {
            if (stack.getItem() instanceof FlashlightItem) return stack;
        }
        for (ItemStack stack : mc.player.getInventory().items) {
            if (stack.getItem() instanceof FlashlightItem) return stack;
        }
        return ItemStack.EMPTY;
    }
}

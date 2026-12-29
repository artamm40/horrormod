package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.item.SlowPlace;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Vector3f;
import net.minecraft.client.Minecraft;
import com.horrormod.compat.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.client.IItemRenderProperties;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Pouring salt and setting a trap: what the hands do, and the bar under the crosshair. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class SlowPlaceAnim implements IItemRenderProperties {
    public static final SlowPlaceAnim INSTANCE = new SlowPlaceAnim();

    private static float winding;
    private static long woundAt;

    /** A sprung trap being opened again. */
    public static void winding(float part) {
        winding = part;
        woundAt = System.currentTimeMillis();
    }

    @SubscribeEvent
    public static void overlay(FMLClientSetupEvent event) {
        net.minecraftforge.client.gui.OverlayRegistry.registerOverlayTop("slow_place", (gui, pose_, partial, width, height) -> {
            com.horrormod.compat.GuiGraphics graphics = new com.horrormod.compat.GuiGraphics(pose_);
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) return;
            ItemStack used = player.getUseItem();
            if (player.isUsingItem() && used.getItem() instanceof SlowPlace) {
                bar(graphics, width, height, (player.getTicksUsingItem() + partial) / used.getUseDuration());
            } else if (System.currentTimeMillis() - woundAt < 300) {
                bar(graphics, width, height, winding);
            }
        });
    }

    /** The hands and the arm, drawn through the events 1.18.2 has for them. */
    @Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
    public static class Hands {
        @SubscribeEvent
        public static void hand(net.minecraftforge.client.event.RenderHandEvent event) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer player = mc.player;
            ItemStack stack = event.getItemStack();
            if (player == null || !player.isUsingItem() || player.getUsedItemHand() != event.getHand()
                    || player.getUseItem() != stack || !(stack.getItem() instanceof SlowPlace item)) {
                return;
            }
            HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm()
                    : player.getMainArm().getOpposite();
            float side = arm == HumanoidArm.RIGHT ? 1 : -1;
            float time = player.getTicksUsingItem() + event.getPartialTicks();
            float done = Math.min(1, time / stack.getUseDuration());
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            if (item.pours()) { // the bag tipped and shaken, moving along
                pose.translate(side * (0.34F - done * 0.18F), -0.36F + Mth.sin(time * 1.3F) * 0.025F, -0.72F);
                pose.mulPose(Vector3f.ZP.rotationDegrees(side * (55 + Mth.sin(time * 1.3F) * 14)));
            } else { // both thumbs on the jaws, pressing them down
                pose.translate(side * 0.18F + Mth.sin(time * 2.4F) * 0.012F, -0.42F - done * 0.22F, -0.8F);
                pose.mulPose(Vector3f.XP.rotationDegrees(-12 - done * 36));
            }
            boolean left = arm == HumanoidArm.LEFT;
            mc.getItemInHandRenderer().renderItem(player, stack, left
                            ? net.minecraft.client.renderer.block.model.ItemTransforms.TransformType.FIRST_PERSON_LEFT_HAND
                            : net.minecraft.client.renderer.block.model.ItemTransforms.TransformType.FIRST_PERSON_RIGHT_HAND,
                    left, pose, event.getMultiBufferSource(), event.getPackedLight());
            pose.popPose();
            event.setCanceled(true);
        }

        /** The arm held out, as others see it. */
        @SubscribeEvent
        public static void arm(net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
            var who = event.getPlayer();
            if (!who.isUsingItem() || !(who.getUseItem().getItem() instanceof SlowPlace)) return;
            boolean right = (who.getUsedItemHand() == InteractionHand.MAIN_HAND) == (who.getMainArm() == HumanoidArm.RIGHT);
            if (right) event.getRenderer().getModel().rightArmPose = HumanoidModel.ArmPose.BLOCK;
            else event.getRenderer().getModel().leftArmPose = HumanoidModel.ArmPose.BLOCK;
        }
    }

    private static void bar(GuiGraphics graphics, int width, int height, float part) {
        int x = width / 2 - 25, y = height / 2 + 14;
        graphics.fill(x - 1, y - 1, x + 51, y + 4, 0xC0101408);
        graphics.fill(x, y, x + (int) (50 * Mth.clamp(part, 0, 1)), y + 3, 0xFF8A6A3A);
    }
}


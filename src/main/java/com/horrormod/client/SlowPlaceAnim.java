package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.item.SlowPlace;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Vector3f;
import net.minecraft.client.Minecraft;
import com.horrormod.compat.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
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

    /** The arm reaching down, as others see it. */
    private static final HumanoidModel.ArmPose REACH = HumanoidModel.ArmPose.create("HORRORMOD_PLACE", false,
            (model, entity, arm) -> {
                ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
                part.xRot = -0.65F + Mth.sin(entity.tickCount * 0.7F) * 0.18F;
                part.yRot = 0;
            });

    private static float winding;
    private static long woundAt;

    /** A sprung trap being opened again. */
    public static void winding(float part) {
        winding = part;
        woundAt = System.currentTimeMillis();
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity who, InteractionHand hand, ItemStack stack) {
        return who.isUsingItem() && who.getUsedItemHand() == hand ? REACH : null;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                           float partial, float equip, float swing) {
        if (!player.isUsingItem() || player.getUseItem() != stack || !(stack.getItem() instanceof SlowPlace item)) {
            return false;
        }
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float time = player.getTicksUsingItem() + partial;
        float done = Math.min(1, time / stack.getUseDuration());
        if (item.pours()) { // the bag tipped and shaken, moving along
            pose.translate(side * (0.34F - done * 0.18F), -0.36F + Mth.sin(time * 1.3F) * 0.025F, -0.72F);
            pose.mulPose(Vector3f.ZP.rotationDegrees(side * (55 + Mth.sin(time * 1.3F) * 14)));
        } else { // both thumbs on the jaws, pressing them down
            pose.translate(side * 0.18F + Mth.sin(time * 2.4F) * 0.012F, -0.42F - done * 0.22F, -0.8F);
            pose.mulPose(Vector3f.XP.rotationDegrees(-12 - done * 36));
        }
        return true;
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

    private static void bar(GuiGraphics graphics, int width, int height, float part) {
        int x = width / 2 - 25, y = height / 2 + 14;
        graphics.fill(x - 1, y - 1, x + 51, y + 4, 0xC0101408);
        graphics.fill(x, y, x + (int) (50 * Mth.clamp(part, 0, 1)), y + 3, 0xFF8A6A3A);
    }
}

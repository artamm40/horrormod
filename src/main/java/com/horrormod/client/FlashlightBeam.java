package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.item.FlashlightItem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Vanilla light has no colour, so the yellow is painted on: a warm spot where the light lands,
 * added on top of the picture.
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class FlashlightBeam {
    private static final float R = 1.0F, G = 0.82F, B = 0.18F;
    private static final int SIDES = 20;

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || mc.level == null) return;
        Vec3 camera = event.getCamera().getPosition();
        for (Player player : mc.level.players()) {
            if (!FlashlightItem.shines(player) || player.distanceToSqr(camera) > 2304) continue;
            spot(event.getPoseStack(), camera, player, event.getPartialTick());
        }
    }

    private static void spot(PoseStack pose, Vec3 camera, Player player, float partial) {
        Vec3 eye = player.getEyePosition(partial), look = player.getViewVector(partial);
        BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(18)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 end = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(18)) : hit.getLocation();
        double length = end.distanceTo(eye);

        if (hit.getType() == HitResult.Type.MISS) return; // no beam in the air, only the spot where it lands
        float charge = Math.max(FlashlightItem.isOn(player.getMainHandItem())
                ? FlashlightItem.charge(player.getMainHandItem()) : 0, FlashlightItem.isOn(player.getOffhandItem())
                ? FlashlightItem.charge(player.getOffhandItem()) : 0);
        float power = 0.25F + 0.75F * charge;

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f matrix = pose.last().pose();
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        // the yellow spot, lying flat on whatever the beam hits
        {
            Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            Vec3 across = Math.abs(normal.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 along = normal.cross(across);
            Vec3 centre = end.add(normal.scale(0.012));
            double radius = 0.35 + length * 0.15;
            for (int i = 0; i < SIDES; i++) {
                Vec3 a = ring(across, along, i), b = ring(across, along, i + 1);
                Vec3 m1 = centre.add(a.scale(radius * 0.55)), m2 = centre.add(b.scale(radius * 0.55));
                Vec3 o1 = centre.add(a.scale(radius)), o2 = centre.add(b.scale(radius));
                vertex(buffer, matrix, centre, 0.3F * power);
                vertex(buffer, matrix, m1, 0.2F * power);
                vertex(buffer, matrix, m2, 0.2F * power);
                vertex(buffer, matrix, m1, 0.2F * power);
                vertex(buffer, matrix, o1, 0);
                vertex(buffer, matrix, o2, 0);
                vertex(buffer, matrix, m1, 0.2F * power);
                vertex(buffer, matrix, o2, 0);
                vertex(buffer, matrix, m2, 0.2F * power);
            }
        }
        tesselator.end();
        pose.popPose();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static Vec3 ring(Vec3 x, Vec3 y, int i) {
        double a = Math.PI * 2 * i / SIDES;
        return x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
    }

    private static void vertex(BufferBuilder buffer, Matrix4f matrix, Vec3 p, float alpha) {
        buffer.vertex(matrix, (float) p.x, (float) p.y, (float) p.z).color(R, G, B, alpha).endVertex();
    }
}

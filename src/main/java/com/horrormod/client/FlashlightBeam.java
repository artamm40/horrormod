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
 * Vanilla light has no colour, so the yellow is painted on: a soft beam in the air and a warm spot
 * where it lands, both added on top of the picture.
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
            beam(event.getPoseStack(), camera, player, event.getPartialTick(),
                    player == mc.player && mc.options.getCameraType().isFirstPerson());
        }
    }

    private static void beam(PoseStack pose, Vec3 camera, Player player, float partial, boolean own) {
        Vec3 eye = player.getEyePosition(partial), look = player.getViewVector(partial);
        BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(18)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 end = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(18)) : hit.getLocation();
        double length = end.distanceTo(eye);

        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look).normalize();
        Vec3 from = eye.add(side.scale(0.3)).add(up.scale(-0.28)).add(look.scale(0.5));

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

        // the beam: narrow and bright at the lens, wide and faint at the far end
        double wide = 0.2 + length * 0.17;
        float glow = own ? 0.05F : 0.14F; // your own must not fill the screen
        for (int i = 0; i < SIDES; i++) {
            Vec3 a = ring(side, up, i), b = ring(side, up, i + 1);
            Vec3 n1 = from.add(a.scale(0.05)), n2 = from.add(b.scale(0.05));
            Vec3 f1 = end.add(a.scale(wide)), f2 = end.add(b.scale(wide));
            vertex(buffer, matrix, n1, glow);
            vertex(buffer, matrix, f1, 0);
            vertex(buffer, matrix, f2, 0);
            vertex(buffer, matrix, n1, glow);
            vertex(buffer, matrix, f2, 0);
            vertex(buffer, matrix, n2, glow);
        }

        // the yellow spot, lying flat on whatever the beam hits
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            Vec3 across = Math.abs(normal.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 along = normal.cross(across);
            Vec3 centre = end.add(normal.scale(0.012));
            double radius = 0.35 + length * 0.15;
            for (int i = 0; i < SIDES; i++) {
                Vec3 a = ring(across, along, i), b = ring(across, along, i + 1);
                Vec3 m1 = centre.add(a.scale(radius * 0.55)), m2 = centre.add(b.scale(radius * 0.55));
                Vec3 o1 = centre.add(a.scale(radius)), o2 = centre.add(b.scale(radius));
                vertex(buffer, matrix, centre, 0.42F);
                vertex(buffer, matrix, m1, 0.3F);
                vertex(buffer, matrix, m2, 0.3F);
                vertex(buffer, matrix, m1, 0.3F);
                vertex(buffer, matrix, o1, 0);
                vertex(buffer, matrix, o2, 0);
                vertex(buffer, matrix, m1, 0.3F);
                vertex(buffer, matrix, o2, 0);
                vertex(buffer, matrix, m2, 0.3F);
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

package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.fear.Glass;
import com.horrormod.net.GlassCrack;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** Draws the spider web of cracks over struck glass. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class GlassCracks {
    private record Crack(int stage, long until) {
    }

    private static final Map<BlockPos, Crack> CRACKS = new HashMap<>();

    public static void accept(GlassCrack packet) {
        if (packet.stage() <= 0) CRACKS.remove(packet.pos());
        else CRACKS.put(packet.pos(), new Crack(Math.min(3, packet.stage()), System.currentTimeMillis() + 60_000));
    }

    @SubscribeEvent
    public static void drawCracks(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || CRACKS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            CRACKS.clear();
            return;
        }
        long now = System.currentTimeMillis();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        CRACKS.entrySet().removeIf(e -> e.getValue().until() < now);
        for (var entry : CRACKS.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState state = mc.level.getBlockState(pos);
            if (!Glass.is(state) || pos.distToCenterSqr(camera) > 48 * 48) continue;
            RenderType type = RenderType.entityTranslucent(new ResourceLocation(HorrorMod.ID,
                    "textures/misc/glass_crack_" + entry.getValue().stage() + ".png"));
            VertexConsumer out = buffers.getBuffer(type);
            int light = LevelRenderer.getLightColor(mc.level, pos);
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            for (AABB box : state.getShape(mc.level, pos).toAabbs()) {
                AABB b = box.inflate(0.002);
                for (Direction side : Direction.values()) face(pose, out, b, side, light);
            }
            pose.popPose();
            buffers.endBatch(type);
        }
    }

    /** One side of a box; the picture stays put in the block, so it runs on across the parts of a pane. */
    private static void face(PoseStack pose, VertexConsumer out, AABB b, Direction side, int light) {
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
        float[][] c = switch (side) {
            case NORTH -> new float[][]{{x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}};
            case SOUTH -> new float[][]{{x1, y1, z1}, {x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}};
            case WEST -> new float[][]{{x0, y1, z1}, {x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}};
            case EAST -> new float[][]{{x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}};
            case UP -> new float[][]{{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
            case DOWN -> new float[][]{{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}};
        };
        for (float[] p : c) {
            float u = side.getAxis() == Direction.Axis.X ? p[2] : p[0];
            float v = side.getAxis() == Direction.Axis.Y ? p[2] : 1 - p[1];
            out.vertex(pose.last().pose(), p[0], p[1], p[2]).color(255, 255, 255, 255).uv(u, v)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                    .normal(pose.last().normal(), side.getStepX(), side.getStepY(), side.getStepZ()).endVertex();
        }
    }
}

package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import com.blinddweller.entity.Dweller;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;

@Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DwellerRender extends GeoEntityRenderer<Dweller> {

    private DwellerRender(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(new ResourceLocation(BlindDweller.ID, "dweller")));
        shadowRadius = 0.65F;
        withScale(0.82F);
        addRenderLayer(new Eyes(this));
    }

    /** The eyes, lit the way a spider's are: added on top, whatever the light around. */
    private static final class Eyes extends GeoRenderLayer<Dweller> {
        private static final RenderType TYPE =
                RenderType.eyes(new ResourceLocation(BlindDweller.ID, "textures/entity/dweller_eyes.png"));

        private Eyes(GeoRenderer<Dweller> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, Dweller dweller, BakedGeoModel model, RenderType type,
                           MultiBufferSource buffers, VertexConsumer buffer, float partial, int light, int overlay) {
            getRenderer().reRender(model, pose, buffers, dweller, TYPE, buffers.getBuffer(TYPE), partial,
                    15728640, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        }
    }

    private static final RenderType FAR_EYE =
            RenderType.eyes(new ResourceLocation(BlindDweller.ID, "textures/entity/far_eye.png"));

    /** Far off in the dark the model's own eyes are less than a pixel: two points of light that carry. */
    @Override
    public void render(Dweller dweller, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(dweller, yaw, partial, pose, buffers, light);
        double away = Math.sqrt(entityRenderDispatcher.distanceToSqr(dweller));
        if (!dweller.isStanding() || away < 9) return;
        double turn = Math.toRadians(net.minecraft.util.Mth.rotLerp(partial, dweller.yBodyRotO, dweller.yBodyRot));
        double fx = -Math.sin(turn), fz = Math.cos(turn);
        float size = (float) Math.min(0.17, away * 0.006);
        double apart = Math.max(0.097, size * 1.25);
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(fx * 0.3 + fz * apart * side, 2.19, fz * 0.3 - fx * apart * side);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            PoseStack.Pose at = pose.last();
            VertexConsumer out = buffers.getBuffer(FAR_EYE);
            float[][] corners = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
            for (float[] c : corners) {
                out.vertex(at.pose(), c[0] * size, c[1] * size, 0).color(255, 255, 255, 255).uv(c[2], c[3])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728640).normal(at.normal(), 0, 1, 0).endVertex();
            }
            pose.popPose();
        }
    }

    /** The ears are torn thin skin: seen from both sides, holes and all. */
    @Override
    public RenderType getRenderType(Dweller dweller, ResourceLocation texture,
                                    net.minecraft.client.renderer.MultiBufferSource buffers, float partial) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    protected float getDeathMaxRotation(Dweller dweller) {
        return 90;
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BlindDweller.DWELLER.get(), DwellerRender::new);
        event.registerEntityRenderer(BlindDweller.PEBBLE_THROWN.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
    }
}

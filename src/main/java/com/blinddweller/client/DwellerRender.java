package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import com.blinddweller.entity.Dweller;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib3.model.AnimatedGeoModel;
import software.bernie.geckolib3.renderers.geo.GeoEntityRenderer;
import software.bernie.geckolib3.renderers.geo.GeoLayerRenderer;
import software.bernie.geckolib3.renderers.geo.IGeoRenderer;

@Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DwellerRender extends GeoEntityRenderer<Dweller> {

    private static ResourceLocation res(String path) {
        return new ResourceLocation(BlindDweller.ID, path);
    }

    private static final class Model extends AnimatedGeoModel<Dweller> {
        @Override
        public ResourceLocation getModelLocation(Dweller d) {
            return res("geo/entity/dweller.geo.json");
        }

        @Override
        public ResourceLocation getTextureLocation(Dweller d) {
            return res("textures/entity/dweller.png");
        }

        @Override
        public ResourceLocation getAnimationFileLocation(Dweller d) {
            return res("animations/entity/dweller.animation.json");
        }
    }

    private DwellerRender(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = 0.65F;
        addLayer(new Eyes(this));
    }

    /** The eyes, lit the way a spider's are: added on top, whatever the light around. */
    private static final class Eyes extends GeoLayerRenderer<Dweller> {
        private static final RenderType TYPE = RenderType.eyes(res("textures/entity/dweller_eyes.png"));
        private final IGeoRenderer<Dweller> renderer;

        private Eyes(DwellerRender renderer) {
            super(renderer);
            this.renderer = renderer;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Dweller dweller, float swing, float amount,
                           float partial, float age, float yaw, float pitch) {
            renderer.render(getEntityModel().getModel(getEntityModel().getModelLocation(dweller)), dweller, partial, TYPE, pose,
                    buffers, buffers.getBuffer(TYPE), 15728640, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        }
    }

    private static final RenderType FAR_EYE = RenderType.eyes(res("textures/entity/far_eye.png"));

    @Override
    public void render(Dweller dweller, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.scale(0.82F, 0.82F, 0.82F);
        super.render(dweller, yaw, partial, pose, buffers, light);
        pose.popPose();
        // far off in the dark the model's own eyes are less than a pixel: two points of light that carry
        double away = Math.sqrt(entityRenderDispatcher.distanceToSqr(dweller));
        if (!dweller.isStanding() || away < 9) return;
        double turn = Math.toRadians(Mth.rotLerp(partial, dweller.yBodyRotO, dweller.yBodyRot));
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
    public RenderType getRenderType(Dweller dweller, float partial, PoseStack pose, MultiBufferSource buffers,
                                    VertexConsumer buffer, int light, ResourceLocation texture) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    protected float getDeathMaxRotation(Dweller dweller) {
        return 90;
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BlindDweller.DWELLER.get(), DwellerRender::new);
        event.registerEntityRenderer(BlindDweller.PEBBLE_THROWN.get(), PebbleRender::new);
    }
}

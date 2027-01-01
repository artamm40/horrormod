package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import com.blinddweller.entity.Dweller;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;

@net.neoforged.fml.common.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
public final class DwellerRender extends GeoEntityRenderer<Dweller> {

    private DwellerRender(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(ResourceLocation.fromNamespaceAndPath(BlindDweller.ID, "dweller")));
        shadowRadius = 0.65F;
        withScale(0.82F);
        addRenderLayer(new Eyes(this));
    }

    /** The eyes, lit the way a spider's are: added on top, whatever the light around. */
    private static final class Eyes extends GeoRenderLayer<Dweller> {
        private static final RenderType TYPE =
                RenderType.eyes(ResourceLocation.fromNamespaceAndPath(BlindDweller.ID, "textures/entity/dweller_eyes.png"));

        private Eyes(GeoRenderer<Dweller> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, Dweller dweller, BakedGeoModel model, RenderType type,
                           MultiBufferSource buffers, VertexConsumer buffer, float partial, int light, int overlay) {
            getRenderer().reRender(model, pose, buffers, dweller, TYPE, buffers.getBuffer(TYPE), partial,
                    15728640, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
    }

    private static final RenderType FAR_EYE =
            RenderType.eyes(ResourceLocation.fromNamespaceAndPath(BlindDweller.ID, "textures/entity/far_eye.png"));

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
                out.addVertex(at.pose(), c[0] * size, c[1] * size, 0).setColor(255, 255, 255, 255).setUv(c[2], c[3])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728640).setNormal(at, 0, 1, 0);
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
        event.registerEntityRenderer(BlindDweller.PEBBLE_THROWN.get(), PebbleRender::new);
    }
}

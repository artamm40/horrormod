package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.horrormod.entity.MonsterBase;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

@Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(HorrorMod.HOUND.get(), ctx -> new MonsterRenderer(ctx, "hound"));
        event.registerEntityRenderer(HorrorMod.DOUBLE.get(), DoubleRenderer::new);
    }

    private static final float SIZE = 0.5F;

    static class MonsterModel extends GeoModel<MonsterBase> {
        private final String name;

        MonsterModel(String name) {
            this.name = name;
        }

        private ResourceLocation path(String p) {
            return new ResourceLocation(HorrorMod.ID, p);
        }

        @Override
        public ResourceLocation getModelResource(MonsterBase e) {
            return path("geo/" + name + ".geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(MonsterBase e) {
            return path("textures/entity/" + name + ".png");
        }

        @Override
        public ResourceLocation getAnimationResource(MonsterBase e) {
            return path("animations/" + name + ".animation.json");
        }
    }

    static class MonsterRenderer extends GeoEntityRenderer<MonsterBase> {
        MonsterRenderer(EntityRendererProvider.Context ctx, String name) {
            super(ctx, new MonsterModel(name));
            addRenderLayer(new AutoGlowingGeoLayer<>(this)); // glowing eyes
            shadowRadius = 0.6F;
            withScale(SIZE); // overall size of the beast
        }

        @Override
        protected void applyRotations(MonsterBase entity, PoseStack pose, float age, float yaw, float partial) {
            super.applyRotations(entity, pose, age, yaw, partial);
            if (entity.clingsToCeiling()) { // feet on the roof, back to the floor
                pose.translate(0, 0.8F / SIZE, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(180));
            }
        }

        @Override
        protected float getDeathMaxRotation(MonsterBase entity) {
            return 0; // the death animation does the falling
        }
    }
}

package com.horrormod.client;

import software.bernie.geckolib3.renderers.geo.GeoLayerRenderer;
import software.bernie.geckolib3.renderers.geo.GeoEntityRenderer;
import software.bernie.geckolib3.model.AnimatedGeoModel;
import software.bernie.geckolib3.geo.render.built.GeoModel;
import software.bernie.geckolib3.geo.render.built.GeoBone;
import net.minecraft.client.renderer.texture.OverlayTexture;
import com.horrormod.HorrorMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import com.mojang.math.Vector3f;
import com.horrormod.entity.MonsterBase;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(HorrorMod.HOUND.get(), ctx -> new MonsterRenderer(ctx, "hound"));
    }

    @SubscribeEvent
    public static void setup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> net.minecraft.client.gui.screens.MenuScreens.register(
                HorrorMod.FLASHLIGHT_MENU.get(), FlashlightScreen::new));
        // a lit flashlight has its own model, with a glowing lens
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(HorrorMod.FLASHLIGHT.get(),
                new ResourceLocation(HorrorMod.ID, "on"),
                (stack, level, entity, seed) -> com.horrormod.item.FlashlightItem.isOn(stack) ? 1 : 0));
    }

    /** The game's own book, turned to our colours: green for the notes, dried blood for the craft book. */
    @SubscribeEvent
    public static void bookColours(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 ? 0x88A468 : -1, HorrorMod.FOREST_NOTES.get());
        event.register((stack, layer) -> layer == 0 ? 0xC07058 : -1, HorrorMod.CRAFT_BOOK.get());
    }

    private static final float SIZE = 0.5F;

    static class MonsterModel extends AnimatedGeoModel<MonsterBase> {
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

    /** Draws only the parts that shine, a second time and at full brightness. */
    static class EyeGlow extends GeoLayerRenderer<MonsterBase> {
        private final ResourceLocation texture;

        EyeGlow(GeoEntityRenderer<MonsterBase> renderer, String name) {
            super(renderer);
            texture = new ResourceLocation(HorrorMod.ID, "textures/entity/" + name + "_glowmask.png");
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, MonsterBase entity, float limbSwing,
                           float limbSwingAmount, float partial, float age, float headYaw, float headPitch) {
            GeoModel model = getEntityModel().getModel(getEntityModel().getModelResource(entity));
            model.topLevelBones.forEach(b -> only(b, true));
            RenderType type = RenderType.eyes(texture);
            getRenderer().render(model, entity, partial, type, pose, buffers, buffers.getBuffer(type), 15728880,
                    OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            model.topLevelBones.forEach(b -> only(b, false));
        }

        private static void only(GeoBone bone, boolean hide) {
            boolean shines = bone.getName().equals("eyes") || bone.getName().equals("heartglow");
            bone.setHidden(hide && !shines, false);
            bone.childBones.forEach(child -> only(child, hide && !shines));
        }
    }

    static class MonsterRenderer extends GeoEntityRenderer<MonsterBase> {
        MonsterRenderer(EntityRendererProvider.Context ctx, String name) {
            super(ctx, new MonsterModel(name));
            addLayer(new EyeGlow(this, name)); // glowing eyes and heart
            shadowRadius = 0.6F;
        }

        @Override
        public void renderEarly(MonsterBase entity, PoseStack pose, float partial, MultiBufferSource buffers,
                                VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
            super.renderEarly(entity, pose, partial, buffers, buffer, light, overlay, r, g, b, a);
        }

        @Override
        public void render(MonsterBase entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
                           int light) {
            pose.pushPose();
            pose.scale(SIZE, SIZE, SIZE); // overall size of the beast
            super.render(entity, yaw, partial, pose, buffers, light);
            pose.popPose();
        }

        @Override
        protected void applyRotations(MonsterBase entity, PoseStack pose, float age, float yaw, float partial) {
            super.applyRotations(entity, pose, age, yaw, partial);
            if (entity.clingsToCeiling()) { // feet on the roof, back to the floor
                pose.translate(0, 0.8F / SIZE, 0);
                pose.mulPose(Vector3f.ZP.rotationDegrees(180));
            }
        }

        @Override
        public net.minecraft.world.phys.Vec3 getRenderOffset(MonsterBase entity, float partial) {
            return new net.minecraft.world.phys.Vec3(0, -entity.lift(partial), 0);
        }

        @Override
        protected float getDeathMaxRotation(MonsterBase entity) {
            return 0; // the death animation does the falling
        }
    }
}

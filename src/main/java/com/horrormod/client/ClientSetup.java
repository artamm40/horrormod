package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import com.mojang.math.Axis;
import com.horrormod.entity.MonsterBase;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(HorrorMod.HOUND.get(), ctx -> new MonsterRenderer(ctx, "hound"));
    }

    @SubscribeEvent
    public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        // a lit flashlight has its own model, with a glowing lens
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(HorrorMod.FLASHLIGHT.get(),
                ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "on"),
                (stack, level, entity, seed) -> com.horrormod.item.FlashlightItem.isOn(stack) ? 1 : 0));
    }

    @SubscribeEvent
    public static void screens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(HorrorMod.FLASHLIGHT_MENU.get(), FlashlightScreen::new);
    }

    @SubscribeEvent
    public static void hands(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerItem(SlowPlaceAnim.INSTANCE, HorrorMod.SALT.get(), HorrorMod.BEAR_TRAP_ITEM.get());
    }

    /** The game's own book, turned to our colours: green for the notes, dried blood for the craft book. */
    @SubscribeEvent
    public static void bookColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 ? 0xFF88A468 : -1, HorrorMod.FOREST_NOTES.get());
        event.register((stack, layer) -> layer == 0 ? 0xFFC07058 : -1, HorrorMod.CRAFT_BOOK.get());
    }

    private static final float SIZE = 0.5F;

    static class MonsterModel extends GeoModel<MonsterBase> {
        private final String name;

        MonsterModel(String name) {
            this.name = name;
        }

        private ResourceLocation path(String p) {
            return ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, p);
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

    /** The stock glow draws the whole beast a second time; this draws only the parts that shine. */
    static class EyeGlow extends AutoGlowingGeoLayer<MonsterBase> {
        EyeGlow(GeoEntityRenderer<MonsterBase> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, MonsterBase entity, BakedGeoModel model, RenderType type,
                           MultiBufferSource buffers, VertexConsumer buffer, float partial, int light, int overlay) {
            model.topLevelBones().forEach(b -> only(b, true));
            super.render(pose, entity, model, type, buffers, buffer, partial, light, overlay);
            model.topLevelBones().forEach(b -> only(b, false));
        }

        private static void only(GeoBone bone, boolean hide) {
            boolean shines = bone.getName().equals("eyes") || bone.getName().equals("heartglow");
            bone.setHidden(hide && !shines);
            bone.setChildrenHidden(false);
            bone.getChildBones().forEach(child -> only(child, hide));
        }
    }

    static class MonsterRenderer extends GeoEntityRenderer<MonsterBase> {
        MonsterRenderer(EntityRendererProvider.Context ctx, String name) {
            super(ctx, new MonsterModel(name));
            addRenderLayer(new EyeGlow(this)); // glowing eyes and heart
            shadowRadius = 0.6F;
            withScale(SIZE); // overall size of the beast
        }

        @Override
        protected void applyRotations(MonsterBase entity, PoseStack pose, float age, float yaw, float partial,
                                      float scale) {
            super.applyRotations(entity, pose, age, yaw, partial, scale);
            if (entity.clingsToCeiling()) { // feet on the roof, back to the floor
                pose.translate(0, 0.8F / SIZE, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(180));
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

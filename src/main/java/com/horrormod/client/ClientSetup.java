package com.horrormod.client;

import software.bernie.geckolib3.renderers.geo.GeoEntityRenderer;
import software.bernie.geckolib3.model.AnimatedGeoModel;
import software.bernie.geckolib3.geo.render.built.GeoBone;
import com.horrormod.HorrorMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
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
        // 1.18 does not read "render_type" from block models, so the see-through parts are set here
        event.enqueueWork(() -> {
            for (net.minecraftforge.registries.RegistryObject<net.minecraft.world.level.block.Block> block : java.util.List.of(
                    HorrorMod.SCARRED_LOG, HorrorMod.HOOFPRINT, HorrorMod.BLOOD, HorrorMod.SALT_LINE,
                    HorrorMod.WARD_TOTEM, HorrorMod.BEAR_TRAP, HorrorMod.TORCH, HorrorMod.WALL_TORCH)) {
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(block.get(),
                        net.minecraft.client.renderer.RenderType.cutout());
            }
            net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(HorrorMod.CLAW_MARKS.get(),
                    net.minecraft.client.renderer.RenderType.translucent());
        });
        event.enqueueWork(() -> net.minecraft.client.gui.screens.MenuScreens.register(
                HorrorMod.FLASHLIGHT_MENU.get(), FlashlightScreen::new));
        // a lit flashlight has its own model, with a glowing lens
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(HorrorMod.FLASHLIGHT.get(),
                new ResourceLocation(HorrorMod.ID, "on"),
                (stack, level, entity, seed) -> com.horrormod.item.FlashlightItem.isOn(stack) ? 1 : 0));
    }

    /** The game's own book, turned to our colours: green for the notes, dried blood for the craft book. */
    @SubscribeEvent
    public static void bookColours(net.minecraftforge.client.event.ColorHandlerEvent.Item event) {
        event.getItemColors().register((stack, layer) -> layer == 0 ? 0x88A468 : -1, HorrorMod.FOREST_NOTES.get());
        event.getItemColors().register((stack, layer) -> layer == 0 ? 0xC07058 : -1, HorrorMod.CRAFT_BOOK.get());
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
        public ResourceLocation getModelLocation(MonsterBase e) {
            return path("geo/" + name + ".geo.json");
        }

        @Override
        public ResourceLocation getTextureLocation(MonsterBase e) {
            return path("textures/entity/" + name + ".png");
        }

        @Override
        public ResourceLocation getAnimationFileLocation(MonsterBase e) {
            return path("animations/" + name + ".animation.json");
        }
    }

    static class MonsterRenderer extends GeoEntityRenderer<MonsterBase> {
        MonsterRenderer(EntityRendererProvider.Context ctx, String name) {
            super(ctx, new MonsterModel(name));
            shadowRadius = 0.6F;
        }

        /** The eyes and the heart are drawn at full brightness, so they shine in the dark. */
        @Override
        public void renderRecursively(GeoBone bone, PoseStack pose, VertexConsumer buffer, int light, int overlay,
                                      float r, float g, float b, float a) {
            boolean shines = bone.getName().equals("eyes") || bone.getName().equals("heartglow");
            super.renderRecursively(bone, pose, buffer, shines ? 15728880 : light, overlay, r, g, b, a);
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

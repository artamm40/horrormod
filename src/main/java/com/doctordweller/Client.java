package com.doctordweller;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

@Mod.EventBusSubscriber(modid = DoctorDweller.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class Client {
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(DoctorDweller.DOCTOR.get(), Renderer::new);
    }

    static class Model extends DefaultedEntityGeoModel<Doctor> {
        Model() {
            super(new ResourceLocation(DoctorDweller.ID, "doctor"));
        }

        /** The head turns after whoever it watches, keeping its own crooked tilt. */
        @Override
        public void setCustomAnimations(Doctor animatable, long instanceId, AnimationState<Doctor> state) {
            CoreGeoBone head = getAnimationProcessor().getBone("head");
            if (head == null) return;
            EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
            head.setRotX(head.getInitialSnapshot().getRotX() + data.headPitch() * Mth.DEG_TO_RAD);
            head.setRotY(head.getInitialSnapshot().getRotY() + data.netHeadYaw() * Mth.DEG_TO_RAD);
        }
    }

    static class Renderer extends GeoEntityRenderer<Doctor> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model());
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
            withScale(0.75F);
            shadowRadius = 0.5F;
        }
    }
}

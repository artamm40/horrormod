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
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

@Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DwellerRender extends GeoEntityRenderer<Dweller> {

    private DwellerRender(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(new ResourceLocation(BlindDweller.ID, "dweller")));
        shadowRadius = 0.65F;
        withScale(0.82F);
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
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
    }
}

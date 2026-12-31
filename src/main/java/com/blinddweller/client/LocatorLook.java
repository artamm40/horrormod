package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import com.blinddweller.item.LocatorItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** The locator's little window takes the colour of the last answer. */
@Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class LocatorLook {
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(BlindDweller.LOCATOR.get(), new ResourceLocation(BlindDweller.ID, "signal"),
                (stack, level, holder, seed) -> LocatorItem.signal(stack, holder != null ? holder.level() : level)));
    }
}

package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import com.blinddweller.item.LocatorItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** The reader's lamps. */
@net.neoforged.fml.common.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
public final class LocatorLook {
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(BlindDweller.LOCATOR.get(), ResourceLocation.fromNamespaceAndPath(BlindDweller.ID, "signal"),
                (stack, level, holder, seed) -> LocatorItem.signal(stack)));
    }
}

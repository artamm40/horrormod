package com.blinddweller.item;

import com.blinddweller.BlindDweller;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;

/** The lantern and its bell were taken out: worlds that had them load without complaint. */
@Mod.EventBusSubscriber(modid = BlindDweller.ID)
public final class Gone {
    @SubscribeEvent
    public static void missing(MissingMappingsEvent event) {
        event.getMappings(ForgeRegistries.Keys.ITEMS, BlindDweller.ID).forEach(MissingMappingsEvent.Mapping::ignore);
        event.getMappings(ForgeRegistries.Keys.ENTITY_TYPES, BlindDweller.ID).forEach(MissingMappingsEvent.Mapping::ignore);
    }
}

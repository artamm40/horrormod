package com.blinddweller.item;

import com.blinddweller.BlindDweller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The lantern and its bell were taken out: worlds that had them load without complaint. */
@Mod.EventBusSubscriber(modid = BlindDweller.ID)
public final class Gone {
    @SubscribeEvent
    public static void items(RegistryEvent.MissingMappings<Item> event) {
        event.getMappings(BlindDweller.ID).forEach(RegistryEvent.MissingMappings.Mapping::ignore);
    }

    @SubscribeEvent
    public static void entities(RegistryEvent.MissingMappings<EntityType<?>> event) {
        event.getMappings(BlindDweller.ID).forEach(RegistryEvent.MissingMappings.Mapping::ignore);
    }
}

package com.blinddweller;

import com.blinddweller.entity.Dweller;
import net.minecraft.world.item.Item;
import com.blinddweller.net.Net;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(BlindDweller.ID)
public class BlindDweller {
    public static final String ID = "blinddweller";

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registry.ENTITY_TYPE_REGISTRY, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);

    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
            DeferredRegister.create(Registry.FEATURE_REGISTRY, ID);
    public static final RegistryObject<com.blinddweller.world.Ruins> RUINS = FEATURES.register("ruins",
            () -> new com.blinddweller.world.Ruins(net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.CODEC));

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);

    public static final RegistryObject<Item> LOCATOR = ITEMS.register("locator", com.blinddweller.item.LocatorItem::new);

    public static final RegistryObject<Item> JOURNAL = ITEMS.register("journal", com.blinddweller.item.JournalItem::new);

    public static final RegistryObject<Item> PAGE = ITEMS.register("page", com.blinddweller.item.PageItem::new);

    public static final RegistryObject<Item> PEBBLE = ITEMS.register("pebble", com.blinddweller.item.PebbleItem::new);

    public static final RegistryObject<EntityType<com.blinddweller.entity.Pebble>> PEBBLE_THROWN = ENTITIES.register("pebble",
            () -> EntityType.Builder.<com.blinddweller.entity.Pebble>of(com.blinddweller.entity.Pebble::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10).build("pebble"));

    public static final RegistryObject<EntityType<Dweller>> DWELLER = ENTITIES.register("dweller",
            () -> EntityType.Builder.of(Dweller::new, MobCategory.MONSTER).sized(0.8F, 1.65F).clientTrackingRange(8).build("dweller"));

    public static final RegistryObject<SoundEvent> CLICK = sound("click"), LISTEN = sound("listen"), BREATH = sound("breath"),
            SNIFF = sound("sniff"), GROWL = sound("growl"), SCREECH = sound("screech"), ATTACK = sound("attack"), STEP = sound("step"),
            BONES = sound("bones");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> new SoundEvent(new ResourceLocation(ID, name)));
    }

    public BlindDweller() {
        software.bernie.geckolib3.GeckoLib.initialize();
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        ITEMS.register(bus);
        FEATURES.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(DWELLER.get(), Dweller.attributes().build()));
        Net.register();
    }
}

package com.doctordweller;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import software.bernie.geckolib.GeckoLib;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

@Mod(DoctorDweller.ID)
public class DoctorDweller {
    public static final String ID = "doctordweller";

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);

    public static final RegistryObject<EntityType<Doctor>> DOCTOR = ENTITIES.register("doctor",
            () -> EntityType.Builder.of(Doctor::new, MobCategory.MONSTER).sized(0.7F, 2.6F)
                    .clientTrackingRange(10).build(ID + ":doctor"));
    public static final RegistryObject<Item> EGG = ITEMS.register("doctor_spawn_egg",
            () -> new ForgeSpawnEggItem(DOCTOR, 0x42444C, 0xB0AA9A, new Item.Properties()));

    public static final List<RegistryObject<Item>> MEDICINES = Stream.of(Medicine.Kind.values())
            .map(k -> ITEMS.register(k.name().toLowerCase(Locale.ROOT), () -> (Item) new Medicine(k))).toList();

    public DoctorDweller() {
        Disease.register();
        GeckoLib.initialize();
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        ITEMS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(DOCTOR.get(), Doctor.attributes().build()));
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) e.accept(EGG);
            if (e.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) MEDICINES.forEach(e::accept);
        });
    }
}

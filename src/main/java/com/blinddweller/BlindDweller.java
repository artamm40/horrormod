package com.blinddweller;

import com.blinddweller.entity.Bell;
import com.blinddweller.entity.Dweller;
import com.blinddweller.item.LanternItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import com.blinddweller.net.Net;
import net.minecraft.core.registries.Registries;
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

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);

    public static final RegistryObject<Item> LANTERN = ITEMS.register("lantern", LanternItem::new);
    public static final RegistryObject<Item> LOCATOR = ITEMS.register("locator", com.blinddweller.item.LocatorItem::new);
    /** Only what the thrown bell looks like. */
    public static final RegistryObject<Item> LITTLE_BELL = ITEMS.register("little_bell", () -> new Item(new Item.Properties()));
    public static final RegistryObject<EntityType<Bell>> BELL = ENTITIES.register("bell",
            () -> EntityType.Builder.<Bell>of(Bell::new, MobCategory.MISC).sized(0.25F, 0.25F).clientTrackingRange(6).updateInterval(5).build("bell"));

    public static final RegistryObject<EntityType<Dweller>> DWELLER = ENTITIES.register("dweller",
            () -> EntityType.Builder.of(Dweller::new, MobCategory.MONSTER).sized(0.8F, 1.65F).clientTrackingRange(8).build("dweller"));

    public static final RegistryObject<SoundEvent> CLICK = sound("click"), LISTEN = sound("listen"), BREATH = sound("breath"),
            SNIFF = sound("sniff"), GROWL = sound("growl"), SCREECH = sound("screech"), ATTACK = sound("attack"), STEP = sound("step");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ID, name)));
    }

    public BlindDweller() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                e.accept(LANTERN);
                e.accept(LOCATOR);
            }
        });
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(DWELLER.get(), Dweller.attributes().build()));
        Net.register();
    }
}

package com.horrormod;

import com.horrormod.block.BurningTorchBlock;
import com.horrormod.block.BurningWallTorchBlock;
import com.horrormod.block.CarcassBlock;
import com.horrormod.block.Torches;
import com.horrormod.effect.SilenceEffect;
import com.horrormod.block.ScarredLogBlock;
import com.horrormod.effect.MorokEffect;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import com.horrormod.entity.MonsterBase;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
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

@Mod(HorrorMod.ID)
public class HorrorMod {
    public static final String ID = "horrormod";

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);

    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, ID);

    public static final RegistryObject<MobEffect> MOROK = EFFECTS.register("morok", MorokEffect::new);

    public static final RegistryObject<MobEffect> SILENCE = EFFECTS.register("silence", SilenceEffect::new);

    public static final RegistryObject<MobEffect> DREAD = EFFECTS.register("dread",
            com.horrormod.effect.DreadEffect::new);

    public static final RegistryObject<MobEffect> FOG = EFFECTS.register("fog", com.horrormod.effect.FogEffect::new);

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);

    public static final RegistryObject<Block> SCARRED_LOG = BLOCKS.register("scarred_log",
            () -> new ScarredLogBlock(BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.WOOD)));
    public static final RegistryObject<Block> CARCASS = BLOCKS.register("carcass",
            () -> new CarcassBlock(BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.WOOL)
                    .noCollission().noOcclusion()));
    public static final RegistryObject<Block> HOOFPRINT = BLOCKS.register("hoofprint",
            () -> new com.horrormod.block.HoofPrintBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .replaceable().sound(SoundType.GRAVEL)));
    public static final RegistryObject<Block> BLOOD = BLOCKS.register("blood",
            () -> new com.horrormod.block.HoofPrintBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .replaceable().sound(SoundType.SLIME_BLOCK)));
    public static final RegistryObject<Block> CLAW_MARKS = BLOCKS.register("claw_marks",
            () -> new com.horrormod.block.ClawMarkBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .replaceable().sound(SoundType.WOOD)));
    public static final RegistryObject<Block> SALT_LINE = BLOCKS.register("salt_line",
            () -> new com.horrormod.block.SaltBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .sound(SoundType.SAND)));
    public static final RegistryObject<Block> WARD_TOTEM = BLOCKS.register("ward_totem",
            () -> new com.horrormod.block.WardTotemBlock(BlockBehaviour.Properties.of().strength(1.5F)
                    .sound(SoundType.WOOD).noOcclusion()
                    .lightLevel(s -> s.getValue(com.horrormod.block.WardTotemBlock.FUEL) > 0 ? 9 : 0)));
    public static final RegistryObject<Block> BEAR_TRAP = BLOCKS.register("bear_trap",
            () -> new com.horrormod.block.BearTrapBlock(BlockBehaviour.Properties.of().strength(1.5F)
                    .sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Item> SALT = ITEMS.register("salt", () -> new com.horrormod.item
            .SlowPlace(SALT_LINE.get(), new Item.Properties(), 30, true));
    public static final RegistryObject<Item> AMULET = ITEMS.register("bone_amulet",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> WARD_TOTEM_ITEM = ITEMS.register("ward_totem",
            () -> new BlockItem(WARD_TOTEM.get(), new Item.Properties()));
    public static final RegistryObject<Item> BEAR_TRAP_ITEM = ITEMS.register("bear_trap",
            () -> new com.horrormod.item.SlowPlace(BEAR_TRAP.get(),
                    new Item.Properties().stacksTo(4), 50, false) {
                @Override
                public String getDescriptionId() {
                    return getBlock().getDescriptionId();
                }
            });
    public static final RegistryObject<Block> TORCH = BLOCKS.register("burning_torch",
            () -> new BurningTorchBlock(torchProperties()));
    public static final RegistryObject<Block> WALL_TORCH = BLOCKS.register("burning_wall_torch",
            () -> new BurningWallTorchBlock(torchProperties()));

    private static BlockBehaviour.Properties torchProperties() {
        return BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.WOOD)
                .lightLevel(Torches::light);
    }

    public static final RegistryObject<Item> SCARRED_LOG_ITEM = ITEMS.register("scarred_log",
            () -> new BlockItem(SCARRED_LOG.get(), new Item.Properties()));
    public static final RegistryObject<Item> CARCASS_ITEM = ITEMS.register("carcass",
            () -> new BlockItem(CARCASS.get(), new Item.Properties()));

    public static final RegistryObject<EntityType<MonsterBase>> HOUND = monster("hound", 0.6F, 1.95F);

    public static final RegistryObject<Item> FLASHLIGHT = ITEMS.register("flashlight",
            com.horrormod.item.FlashlightItem::new);

    public static final RegistryObject<Item> BATTERY = ITEMS.register("battery",
            com.horrormod.item.BatteryItem::new);

    public static final RegistryObject<Item> FOREST_NOTES = ITEMS.register("forest_notes",
            () -> new com.horrormod.item.ForestBookItem(false));
    public static final RegistryObject<Item> CRAFT_BOOK = ITEMS.register("craft_book",
            () -> new com.horrormod.item.ForestBookItem(true));

    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, ID);
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<com.horrormod.item.FlashlightMenu>>
            FLASHLIGHT_MENU = MENUS.register("flashlight", () -> net.minecraftforge.common.extensions.IForgeMenuType
                    .create((id, inventory, buf) -> new com.horrormod.item.FlashlightMenu(id, inventory, buf.readVarInt())));

    public static final RegistryObject<Item> HOUND_EGG = ITEMS.register("hound_spawn_egg",
            () -> new ForgeSpawnEggItem(HOUND, 0x465034, 0xB2A791, new Item.Properties()));

    private static RegistryObject<EntityType<MonsterBase>> monster(String name, float width, float height) {
        return ENTITIES.register(name, () -> EntityType.Builder.<MonsterBase>of(MonsterBase::new, MobCategory.MONSTER)
                .sized(width, height).clientTrackingRange(10).build(ID + ":" + name));
    }

    public HorrorMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        GeckoLib.initialize();
        BLOCKS.register(bus);
        com.horrormod.net.Net.register();
        ENTITIES.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        EFFECTS.register(bus);
        ModSounds.SOUNDS.register(bus);
        bus.addListener(this::attributes);
        bus.addListener(this::creativeTab);
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(HOUND.get(), MonsterBase.attributes(60, 8).build());
    }

    private void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(FLASHLIGHT);
            event.accept(BATTERY);
            event.accept(SALT);
            event.accept(AMULET);
            event.accept(WARD_TOTEM_ITEM);
            event.accept(BEAR_TRAP_ITEM);
            event.accept(FOREST_NOTES);
            event.accept(CRAFT_BOOK);
        }
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(HOUND_EGG);
            event.accept(SCARRED_LOG_ITEM);
            event.accept(CARCASS_ITEM);
        }
    }
}

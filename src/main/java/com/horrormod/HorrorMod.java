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
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

@Mod(HorrorMod.ID)
public class HorrorMod {
    public static final String ID = "horrormod";

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ID);

    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, ID);

    public static final DeferredHolder<MobEffect, MobEffect> MOROK = EFFECTS.register("morok", MorokEffect::new);

    public static final DeferredHolder<MobEffect, MobEffect> SILENCE = EFFECTS.register("silence", SilenceEffect::new);

    public static final DeferredHolder<MobEffect, MobEffect> DREAD = EFFECTS.register("dread",
            com.horrormod.effect.DreadEffect::new);

    public static final DeferredHolder<MobEffect, MobEffect> FOG = EFFECTS.register("fog", com.horrormod.effect.FogEffect::new);

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, ID);

    public static final DeferredHolder<Block, Block> SCARRED_LOG = BLOCKS.register("scarred_log",
            () -> new ScarredLogBlock(BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.WOOD)));
    public static final DeferredHolder<Block, Block> CARCASS = BLOCKS.register("carcass",
            () -> new CarcassBlock(BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.WOOL)
                    .noCollission().noOcclusion()));
    public static final DeferredHolder<Block, Block> HOOFPRINT = BLOCKS.register("hoofprint",
            () -> new com.horrormod.block.HoofPrintBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .replaceable().sound(SoundType.GRAVEL)));
    public static final DeferredHolder<Block, Block> BLOOD = BLOCKS.register("blood",
            () -> new com.horrormod.block.HoofPrintBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .replaceable().sound(SoundType.SLIME_BLOCK)));
    public static final DeferredHolder<Block, Block> CLAW_MARKS = BLOCKS.register("claw_marks",
            () -> new com.horrormod.block.ClawMarkBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .replaceable().sound(SoundType.WOOD)));
    public static final DeferredHolder<Block, Block> SALT_LINE = BLOCKS.register("salt_line",
            () -> new com.horrormod.block.SaltBlock(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .sound(SoundType.SAND)));
    public static final DeferredHolder<Block, Block> WARD_TOTEM = BLOCKS.register("ward_totem",
            () -> new com.horrormod.block.WardTotemBlock(BlockBehaviour.Properties.of().strength(1.5F)
                    .sound(SoundType.WOOD).noOcclusion()
                    .lightLevel(s -> s.getValue(com.horrormod.block.WardTotemBlock.FUEL) > 0 ? 9 : 0)));
    public static final DeferredHolder<Block, Block> BEAR_TRAP = BLOCKS.register("bear_trap",
            () -> new com.horrormod.block.BearTrapBlock(BlockBehaviour.Properties.of().strength(1.5F)
                    .sound(SoundType.METAL).noOcclusion()));
    public static final DeferredHolder<Item, Item> SALT = ITEMS.register("salt", () -> new com.horrormod.item
            .SlowPlace(SALT_LINE.get(), new Item.Properties(), 30, true));
    public static final DeferredHolder<Item, Item> AMULET = ITEMS.register("bone_amulet",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> WARD_TOTEM_ITEM = ITEMS.register("ward_totem",
            () -> new BlockItem(WARD_TOTEM.get(), new Item.Properties()));
    public static final DeferredHolder<Item, Item> BEAR_TRAP_ITEM = ITEMS.register("bear_trap",
            () -> new com.horrormod.item.SlowPlace(BEAR_TRAP.get(),
                    new Item.Properties().stacksTo(4), 50, false) {
                @Override
                public String getDescriptionId() {
                    return getBlock().getDescriptionId();
                }
            });
    public static final DeferredHolder<Block, Block> TORCH = BLOCKS.register("burning_torch",
            () -> new BurningTorchBlock(torchProperties()));
    public static final DeferredHolder<Block, Block> WALL_TORCH = BLOCKS.register("burning_wall_torch",
            () -> new BurningWallTorchBlock(torchProperties()));

    private static BlockBehaviour.Properties torchProperties() {
        return BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.WOOD)
                .lightLevel(Torches::light);
    }

    public static final DeferredHolder<Item, Item> SCARRED_LOG_ITEM = ITEMS.register("scarred_log",
            () -> new BlockItem(SCARRED_LOG.get(), new Item.Properties()));
    public static final DeferredHolder<Item, Item> CARCASS_ITEM = ITEMS.register("carcass",
            () -> new BlockItem(CARCASS.get(), new Item.Properties()));

    public static final DeferredHolder<EntityType<?>, EntityType<MonsterBase>> HOUND = monster("hound", 0.6F, 1.95F);

    public static final DeferredHolder<Item, Item> FLASHLIGHT = ITEMS.register("flashlight",
            com.horrormod.item.FlashlightItem::new);

    public static final DeferredHolder<Item, Item> BATTERY = ITEMS.register("battery",
            com.horrormod.item.BatteryItem::new);

    public static final DeferredHolder<Item, Item> FOREST_NOTES = ITEMS.register("forest_notes",
            () -> new com.horrormod.item.ForestBookItem(false));
    public static final DeferredHolder<Item, Item> CRAFT_BOOK = ITEMS.register("craft_book",
            () -> new com.horrormod.item.ForestBookItem(true));

    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, ID);
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<com.horrormod.item.FlashlightMenu>>
            FLASHLIGHT_MENU = MENUS.register("flashlight", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension
                    .create((id, inventory, buf) -> new com.horrormod.item.FlashlightMenu(id, inventory, buf.readVarInt())));

    public static final DeferredHolder<Item, Item> HOUND_EGG = ITEMS.register("hound_spawn_egg",
            () -> new DeferredSpawnEggItem(HOUND, 0x465034, 0xB2A791, new Item.Properties()));

    private static DeferredHolder<EntityType<?>, EntityType<MonsterBase>> monster(String name, float width, float height) {
        return ENTITIES.register(name, () -> EntityType.Builder.<MonsterBase>of(MonsterBase::new, MobCategory.MONSTER)
                .sized(width, height).clientTrackingRange(10).build(ID + ":" + name));
    }

    public HorrorMod(IEventBus bus) {
        BLOCKS.register(bus);
        bus.addListener(com.horrormod.net.Net::register);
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
            event.accept(FLASHLIGHT.get());
            event.accept(BATTERY.get());
            event.accept(SALT.get());
            event.accept(AMULET.get());
            event.accept(WARD_TOTEM_ITEM.get());
            event.accept(BEAR_TRAP_ITEM.get());
            event.accept(FOREST_NOTES.get());
            event.accept(CRAFT_BOOK.get());
        }
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(HOUND_EGG.get());
            event.accept(SCARRED_LOG_ITEM.get());
            event.accept(CARCASS_ITEM.get());
        }
    }
}

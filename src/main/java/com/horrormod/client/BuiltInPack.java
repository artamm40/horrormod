package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.server.packs.PackType;
import net.minecraftforge.resource.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Path;

/** The leather menus: a pack that comes with the mod, is always on and lies above the others. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class BuiltInPack {
    @SubscribeEvent
    public static void leatherMenus(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        Path root = ModList.get().getModFileById(HorrorMod.ID).getFile().findResource("resourcepacks", "leather");
        event.addRepositorySource((consumer, constructor) -> {
            Pack pack = Pack.create("horrormod_leather", true, () -> new PathPackResources("horrormod_leather", root),
                    constructor, Pack.Position.TOP, PackSource.BUILT_IN);
            if (pack != null) consumer.accept(pack);
        });
    }
}

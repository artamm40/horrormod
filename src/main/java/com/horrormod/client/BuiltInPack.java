package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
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
        Pack pack = Pack.readMetaAndCreate("horrormod_leather", Component.literal("When the Dying Go: Wendigo"), true,
                id -> new PathPackResources(id, root, true), PackType.CLIENT_RESOURCES, Pack.Position.TOP,
                PackSource.BUILT_IN);
        if (pack != null) event.addRepositorySource(consumer -> consumer.accept(pack));
    }
}

package com.horrormod.client;

import net.minecraft.resources.ResourceLocation;

import com.horrormod.HorrorMod;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;


/** The leather menus: a pack that comes with the mod, is always on and lies above the others. */
@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class BuiltInPack {
    @SubscribeEvent
    public static void leatherMenus(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        event.addPackFinders(ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "resourcepacks/leather"),
                PackType.CLIENT_RESOURCES, Component.literal("When the Dying Go: Wendigo"), PackSource.BUILT_IN, true,
                Pack.Position.TOP);
    }
}

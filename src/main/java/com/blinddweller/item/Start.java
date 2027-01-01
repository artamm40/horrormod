package com.blinddweller.item;

import com.blinddweller.BlindDweller;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** A locator for everyone, the first time they come into the world. */
@net.neoforged.fml.common.EventBusSubscriber(modid = BlindDweller.ID)
public final class Start {
    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.awardRecipesByKey(java.util.stream.Stream.of("locator", "pebble", "pebble_deepslate", "journal")
                .map(name -> ResourceLocation.fromNamespaceAndPath(BlindDweller.ID, name)).toList());
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!kept.getBoolean("blinddweller.journal")) {
            kept.putBoolean("blinddweller.journal", true);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
            ItemStack journal = new ItemStack(BlindDweller.JOURNAL.get());
            if (!player.getInventory().add(journal)) player.drop(journal, false);
        }
        if (kept.getBoolean("blinddweller.locator")) return;
        kept.putBoolean("blinddweller.locator", true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        ItemStack locator = new ItemStack(BlindDweller.LOCATOR.get());
        if (!player.getInventory().add(locator)) player.drop(locator, false);
    }
}

package com.horrormod.item;

import com.horrormod.HorrorMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** What everybody gets the first time they enter the world: a flashlight and the two books. Never again. */
@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID)
public class Welcome {
    private static final String FIRST = "HorrorBook", BOOKS = "HorrorBooks2";

    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag root = player.getPersistentData();
        CompoundTag kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, kept);
        if (!kept.getBoolean(FIRST)) {
            kept.putBoolean(FIRST, true);
            give(player, new ItemStack(HorrorMod.FLASHLIGHT.get()));
        }
        if (!kept.getBoolean(BOOKS)) { // worlds begun with the old written book get the new ones too
            kept.putBoolean(BOOKS, true);
            give(player, new ItemStack(HorrorMod.FOREST_NOTES.get()));
            give(player, new ItemStack(HorrorMod.CRAFT_BOOK.get()));
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }
}

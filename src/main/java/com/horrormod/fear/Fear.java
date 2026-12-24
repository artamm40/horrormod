package com.horrormod.fear;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * How far the horror has gone for one player: the number of nights lived through, 0..5.
 * Kept in the persisted player tag, so it survives death and relog.
 */
public class Fear {
    public static final int MAX = 5;

    private static CompoundTag data(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
        CompoundTag mine = persisted.getCompound("horrormod");
        persisted.put("horrormod", mine);
        return mine;
    }

    private static long day(ServerPlayer player) {
        return player.serverLevel().getDayTime() / 24000L + 1; // never 0, which means "not set"
    }

    public static int stage(ServerPlayer player) {
        return data(player).getInt("stage");
    }

    public static void set(ServerPlayer player, int stage) {
        data(player).putInt("stage", stage);
        data(player).putLong("day", day(player));
    }

    /** One step up for every new night. */
    public static void update(ServerPlayer player) {
        if (!player.serverLevel().isNight() || data(player).getLong("day") == day(player)) return;
        set(player, Math.min(MAX, stage(player) + 1));
    }
}

package com.horrormod.fear;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** What it has learned about how each player gets away. Kept with the player, so it survives death and relog. */
public class Learn {
    public enum Tactic {
        PILLAR,
        HOUSE,
        RUN,
        GAP,
        DODGE;

        public String you() {
            return "learn.horrormod." + name().toLowerCase(java.util.Locale.ROOT) + ".you";
        }

        public String it() {
            return "learn.horrormod." + name().toLowerCase(java.util.Locale.ROOT) + ".it";
        }
    }

    private static final int MAX_LEVEL = 5, MAX_PLACES = 8;
    private static final double PLACE_RADIUS = 7;

    public static int level(ServerPlayer player, Tactic t) {
        return Fear.data(player).getInt("learn_" + t.name());
    }

    public static void add(ServerPlayer player, Tactic t) {
        int before = level(player, t);
        Fear.data(player).putInt("learn_" + t.name(), Math.min(MAX_LEVEL, before + 1));
        if (before == 0) tell(player, "learn.horrormod.noted");
    }

    // ---- what happened between you, and where

    public static int met(ServerPlayer player) {
        return Fear.data(player).getInt("met");
    }

    public static int escapes(ServerPlayer player) {
        return Fear.data(player).getInt("escapes");
    }

    public static void meet(ServerPlayer player) {
        Fear.data(player).putInt("met", met(player) + 1);
        if (met(player) > 1) tell(player, "learn.horrormod.known");
    }

    public static void killed(ServerPlayer player) {
        Fear.data(player).putInt("kills", Fear.data(player).getInt("kills") + 1);
    }

    /** Got away: the place where it lost you is remembered. */
    public static void escaped(ServerPlayer player, boolean hidden) {
        Fear.data(player).putInt("escapes", escapes(player) + 1);
        if (!hidden || knows(player)) return;
        long[] old = places(player);
        int keep = Math.min(old.length, MAX_PLACES - 1);
        long[] all = new long[keep + 1];
        System.arraycopy(old, old.length - keep, all, 0, keep); // the oldest is forgotten first
        all[keep] = player.blockPosition().asLong();
        Fear.data(player).putLongArray("places_" + dimension(player), all);
        tell(player, "learn.horrormod.place");
    }

    /** Is the player in a place that has hidden them before? It will not lose them there again. */
    public static boolean knows(ServerPlayer player) {
        for (long at : places(player)) {
            if (BlockPos.of(at).closerThan(player.blockPosition(), PLACE_RADIUS)) return true;
        }
        return false;
    }

    private static long[] places(ServerPlayer player) {
        return Fear.data(player).getLongArray("places_" + dimension(player));
    }

    private static String dimension(ServerPlayer player) {
        return player.level.dimension().location().toString();
    }

    private static void tell(ServerPlayer player, String text) {
        player.displayClientMessage(com.horrormod.compat.Text.translatable(text), true);
    }

    public static void forget(ServerPlayer player) {
        for (Tactic t : Tactic.values()) Fear.data(player).remove("learn_" + t.name());
        for (String key : new String[]{"met", "escapes", "kills"}) Fear.data(player).remove(key);
        for (String key : Fear.data(player).getAllKeys().toArray(new String[0])) {
            if (key.startsWith("places_")) Fear.data(player).remove(key);
        }
    }

    public static Component describe(ServerPlayer player) {
        if (met(player) == 0) return com.horrormod.compat.Text.translatable("learn.horrormod.nothing");
        var out = com.horrormod.compat.Text.translatable("learn.horrormod.header");
        out.append(com.horrormod.compat.Text.translatable("learn.horrormod.score", met(player), escapes(player),
                Fear.data(player).getInt("kills")));
        for (Tactic t : Tactic.values()) {
            int n = level(player, t);
            if (n > 0) out.append(com.horrormod.compat.Text.translatable("learn.horrormod.line", com.horrormod.compat.Text.translatable(t.you()), n,
                    MAX_LEVEL, com.horrormod.compat.Text.translatable(t.it())));
        }
        for (long at : places(player)) {
            BlockPos p = BlockPos.of(at);
            out.append(com.horrormod.compat.Text.translatable("learn.horrormod.hideout", p.getX(), p.getY(), p.getZ()));
        }
        return out;
    }
}

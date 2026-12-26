package com.horrormod.fear;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** What it has learned about how each player gets away. Kept with the player, so it survives death and relog. */
public class Learn {
    public enum Tactic {
        PILLAR("строишься вверх", "выбивает блок из-под ног"),
        HOUSE("прячешься под крышей", "быстро ломает двери, потом и стёкла"),
        RUN("убегаешь бегом", "быстрее бежит и заходит спереди"),
        GAP("уползаешь в узкие щели", "быстро ползёт следом"),
        DODGE("уворачиваешься от рывка и прыжка", "бьёт на упреждение"),
        STRUGGLE("вырываешься, когда он тащит", "держит крепче");

        public final String you, it;

        Tactic(String you, String it) {
            this.you = you;
            this.it = it;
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
        if (before == 0) tell(player, "§4Оно это запомнило.");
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
        if (met(player) > 1) tell(player, "§4Оно тебя узнало.");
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
        tell(player, "§4Оно запомнило, где ты прятался.");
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
        return player.level().dimension().location().toString();
    }

    private static void tell(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }

    public static void forget(ServerPlayer player) {
        for (Tactic t : Tactic.values()) Fear.data(player).remove("learn_" + t.name());
        for (String key : new String[]{"met", "escapes", "kills"}) Fear.data(player).remove(key);
        for (String key : Fear.data(player).getAllKeys().toArray(new String[0])) {
            if (key.startsWith("places_")) Fear.data(player).remove(key);
        }
    }

    public static String describe(ServerPlayer player) {
        if (met(player) == 0) return "Пока ничего. Он тебя ещё не видел.";
        StringBuilder out = new StringBuilder("Что оно о тебе помнит:");
        out.append("\nохотился: ").append(met(player)).append(", ты ушёл: ").append(escapes(player))
                .append(", поймал: ").append(Fear.data(player).getInt("kills"));
        for (Tactic t : Tactic.values()) {
            int n = level(player, t);
            if (n > 0) out.append("\n- ты ").append(t.you).append(" (").append(n).append("/").append(MAX_LEVEL)
                    .append("): он ").append(t.it);
        }
        for (long at : places(player)) {
            BlockPos p = BlockPos.of(at);
            out.append("\n- твоё укрытие: ").append(p.getX()).append(" ").append(p.getY()).append(" ").append(p.getZ());
        }
        return out.toString();
    }
}

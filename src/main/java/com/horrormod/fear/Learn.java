package com.horrormod.fear;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** What it has learned about how each player gets away. Kept with the player, so it survives death and relog. */
public class Learn {
    public enum Tactic {
        PILLAR("строишься вверх", "выбивает блок из-под ног"),
        HOUSE("прячешься под крышей", "быстро ломает двери, потом и стёкла"),
        WATER("уходишь в воду", "быстро плывёт"),
        RUN("убегаешь бегом", "быстрее бежит и заходит спереди"),
        GAP("уползаешь в узкие щели", "быстро ползёт следом");

        public final String you, it;

        Tactic(String you, String it) {
            this.you = you;
            this.it = it;
        }
    }

    public static int level(ServerPlayer player, Tactic t) {
        return Fear.data(player).getInt("learn_" + t.name());
    }

    public static void add(ServerPlayer player, Tactic t) {
        int before = level(player, t);
        Fear.data(player).putInt("learn_" + t.name(), Math.min(3, before + 1));
        if (before == 0) player.displayClientMessage(Component.literal("§4Оно это запомнило."), true);
    }

    public static void forget(ServerPlayer player) {
        for (Tactic t : Tactic.values()) Fear.data(player).remove("learn_" + t.name());
    }

    public static String describe(ServerPlayer player) {
        StringBuilder out = new StringBuilder("Что оно о тебе знает:");
        for (Tactic t : Tactic.values()) {
            int n = level(player, t);
            if (n > 0) out.append("\n- ты ").append(t.you).append(" (").append(n).append("): он ").append(t.it);
        }
        return out.indexOf("\n") < 0 ? "Пока ничего." : out.toString();
    }
}

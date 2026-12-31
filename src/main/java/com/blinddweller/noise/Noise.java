package com.blinddweller.noise;

import com.blinddweller.net.Net;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How loud every player is right now, from 0 to 10. A loud sound jumps straight up, holds for a
 * moment and then fades. The dweller will hunt by this.
 */
public final class Noise {
    public static final int MAX = 10;
    private static final int HOLD = 8, FADE = 3; // ticks

    public static final class State {
        public int level;
        /** Whether that level is from talking: a voice carries farther than a pickaxe. */
        public boolean voice;
        /** Where the latest loud sound was made. */
        public Vec3 heardAt;
        private int hold, sent = -1;
        public Vec3 last;
        /** How the player is moving, blocks a tick: what gives away where they are heading. */
        public Vec3 drift = Vec3.ZERO;
        public boolean onGround = true, inWater;
        public double fallFrom;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    /** Voice arrives on the voice chat thread and waits here for the server tick. */
    private static final Map<UUID, Integer> VOICE = new ConcurrentHashMap<>();

    public static State of(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> new State());
    }

    public static int level(ServerPlayer player) {
        return of(player).level;
    }

    public static boolean isVoice(ServerPlayer player) {
        return of(player).voice;
    }

    public static Vec3 drift(ServerPlayer player) {
        return of(player).drift;
    }

    public static void make(ServerPlayer player, int level) {
        if (level <= 0 || player.isSpectator()) return;
        level = Math.min(MAX, level);
        State s = of(player);
        if (level >= s.level) {
            s.level = level;
            s.hold = HOLD;
            s.heardAt = player.position();
            s.voice = false;
        }
    }

    public static void voice(UUID player, int level) {
        if (level > 0) VOICE.merge(player, level, Math::max);
    }

    static void tick(ServerPlayer player) {
        State s = of(player);
        Integer spoken = VOICE.remove(player.getUUID());
        if (spoken != null && spoken >= s.level) {
            make(player, spoken);
            s.voice = !player.isSpectator();
        }
        if (s.hold > 0) s.hold--;
        else if (s.level > 0) {
            s.level--;
            s.hold = FADE - 1;
        }
        if (player.isSpectator()) s.level = 0;
        if (s.level != s.sent) {
            s.sent = s.level;
            Net.send(player, s.level);
        }
    }

    static void forget(UUID player) {
        STATES.remove(player);
        VOICE.remove(player);
    }
}

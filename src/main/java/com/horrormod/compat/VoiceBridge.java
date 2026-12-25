package com.horrormod.compat;

import net.minecraft.world.entity.Entity;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** What the game may ask of the voice chat; works without Simple Voice Chat installed. */
public class VoiceBridge {
    public interface Voices {
        /** Makes the entity say one of the phrases remembered from this player. */
        void say(Entity speaker, UUID owner);

        void forget(UUID owner);

        void forgetAll();
    }

    /** Players who do not want their voice remembered. Read by the voice thread. */
    public static final Set<UUID> OPTED_OUT = ConcurrentHashMap.newKeySet();

    private static volatile Voices voices;
    private static final java.util.Map<UUID, Long> SPOKE = new ConcurrentHashMap<>();

    static void spoke(UUID speaker) {
        SPOKE.put(speaker, System.currentTimeMillis());
    }

    /** When this player last made a sound in the voice chat, in ms; 0 if never. */
    public static long lastSpoke(UUID speaker) {
        return SPOKE.getOrDefault(speaker, 0L);
    }

    static void register(Voices v) {
        voices = v;
    }

    public static void say(Entity speaker, UUID owner) {
        Voices v = voices;
        if (v != null && !OPTED_OUT.contains(owner)) v.say(speaker, owner);
    }

    public static void forget(UUID owner) {
        Voices v = voices;
        if (v != null) v.forget(owner);
    }

    public static void forgetAll() {
        Voices v = voices;
        if (v != null) v.forgetAll();
    }
}

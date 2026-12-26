package com.horrormod.compat;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** What the game may ask of the voice chat; works without Simple Voice Chat installed. */
public class VoiceBridge {
    public interface Voices {
        void forget(UUID owner);

        void forgetAll();
    }

    /** Players who do not want their voice remembered. Read by the voice thread. */
    public static final Set<UUID> OPTED_OUT = ConcurrentHashMap.newKeySet();

    private static volatile Voices voices;
    private static final java.util.Map<UUID, Heard> HEARD = new ConcurrentHashMap<>();

    /** A finished phrase: when, and its words (empty without speech recognition). */
    public record Heard(long time, String text) {
    }

    static void heard(UUID speaker, String text) {
        HEARD.put(speaker, new Heard(System.currentTimeMillis(), text));
    }

    public static Heard latest(UUID speaker) {
        return HEARD.get(speaker);
    }

    static void register(Voices v) {
        voices = v;
    }

    public static void forget(UUID owner) {
        HEARD.remove(owner);
        Voices v = voices;
        if (v != null) v.forget(owner);
    }

    public static void forgetAll() {
        Voices v = voices;
        HEARD.clear();
        if (v != null) v.forgetAll();
    }
}

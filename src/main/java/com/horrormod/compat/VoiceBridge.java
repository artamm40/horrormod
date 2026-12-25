package com.horrormod.compat;

import net.minecraft.world.entity.Entity;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** What the game may ask of the voice chat; works without Simple Voice Chat installed. */
public class VoiceBridge {
    public interface Voices {
        /** Answers what was heard with a fitting phrase of this player; false to stay silent. */
        boolean reply(Entity speaker, UUID owner, String heard);

        /** Says something about the given words of its own accord, if the player ever did. */
        boolean remark(Entity speaker, UUID owner, String topic);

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

    public static boolean reply(Entity speaker, UUID owner, String heard) {
        Voices v = voices;
        return v != null && !OPTED_OUT.contains(owner) && v.reply(speaker, owner, heard);
    }

    public static boolean remark(Entity speaker, UUID owner, String topic) {
        Voices v = voices;
        return v != null && !OPTED_OUT.contains(owner) && v.remark(speaker, owner, topic);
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

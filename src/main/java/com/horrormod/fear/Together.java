package com.horrormod.fear;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;

/** Players close to each other hear the same sounds and get the same effects. */
public final class Together {
    private static final double RANGE = 48;

    public static List<ServerPlayer> near(ServerPlayer player) {
        return player.serverLevel().players().stream()
                .filter(p -> p == player || p.isAlive() && !p.isSpectator() && p.distanceTo(player) < RANGE).toList();
    }

    public static void effect(ServerPlayer player, MobEffectInstance effect) {
        for (ServerPlayer p : near(player)) p.addEffect(new MobEffectInstance(effect));
    }

    public static void clear(ServerPlayer player, net.minecraft.core.Holder<MobEffect> effect) {
        for (ServerPlayer p : near(player)) p.removeEffect(effect);
    }

    /** From one spot in the world, loud enough for all of them, however quiet it is meant to be. */
    public static void sound(ServerPlayer player, double x, double y, double z, SoundEvent sound, float volume,
                             float pitch) {
        long seed = player.getRandom().nextLong();
        var holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        for (ServerPlayer p : near(player)) {
            float loud = (float) Math.max(volume, Math.sqrt(p.distanceToSqr(x, y, z)) / 12);
            p.connection.send(new ClientboundSoundPacket(holder, SoundSource.HOSTILE, x, y, z, loud, pitch, seed));
        }
    }

    /** Inside their heads: every one of them hears it right there. */
    public static void inside(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        for (ServerPlayer p : near(player)) p.playNotifySound(sound, SoundSource.HOSTILE, volume, pitch);
    }

    /** Somebody in this company is already living through a scene. */
    public static boolean busy(ServerPlayer player) {
        return near(player).stream().anyMatch(Scares::active);
    }
}

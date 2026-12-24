package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.command.HorrorCommands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "The ring": deer call from one side, then another, closer each time, then silence and it charges.
 * Getting into light before the silence ends breaks the ring.
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Circle {
    private static final int[] WHEN = {1, 80, 150, 210, 260, 300};
    private static final int[] RADIUS = {30, 25, 20, 15, 10, 7};
    private static final int CHARGE = 370;

    private static class Ring {
        int ticks;
        double angle;
    }

    private static final Map<UUID, Ring> RINGS = new HashMap<>();

    public static boolean active(ServerPlayer player) {
        return RINGS.containsKey(player.getUUID());
    }

    /** Only closes around somebody standing in the dark. */
    public static boolean start(ServerPlayer player) {
        if (active(player) || Protection.isLit(player)) return false;
        Ring ring = new Ring();
        ring.angle = player.getRandom().nextDouble() * Math.PI * 2;
        RINGS.put(player.getUUID(), ring);
        return true;
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Ring ring = RINGS.get(player.getUUID());
        if (ring == null) return;
        ServerLevel level = player.serverLevel();
        if (!player.isAlive() || player.isSpectator()) {
            RINGS.remove(player.getUUID());
            return;
        }
        ring.ticks++;
        if (ring.ticks % 10 == 0 && Protection.isLit(player)) { // they reached the light
            level.playSound(null, player.blockPosition(), ModSounds.FLEE.get(), SoundSource.HOSTILE, 1.0F, 0.9F);
            RINGS.remove(player.getUUID());
            return;
        }
        for (int i = 0; i < WHEN.length; i++) {
            if (ring.ticks != WHEN[i]) continue;
            double a = ring.angle + i * 2.4; // never twice from the same side
            level.playSound(null, player.getX() + Math.cos(a) * RADIUS[i], player.getY() + 1.5,
                    player.getZ() + Math.sin(a) * RADIUS[i], ModSounds.CIRCLE.get(), SoundSource.HOSTILE,
                    3.0F, 1.0F - i * 0.03F);
        }
        if (ring.ticks == CHARGE - 30) {
            level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 0.8F);
        }
        if (ring.ticks >= CHARGE) {
            if (HorrorCommands.charge(player) || ring.ticks > CHARGE + 100) RINGS.remove(player.getUUID());
        }
    }
}

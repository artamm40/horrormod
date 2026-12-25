package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.command.HorrorCommands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.Map;
import java.util.UUID;

/**
 * The director. Night 1: only voices. 2: scarred trees and carcasses. 3: peeking and the lure.
 * 4: the face in the window and the ring.
 * 5: the attack from behind.
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Events {
    private static class Lure {
        BlockPos pos;
        int ticks;
        int found = -1;
    }

    private static final Map<UUID, Lure> LURES = new HashMap<>();
    private static final Map<UUID, Integer> QUIET_UNTIL = new HashMap<>();

    public static boolean lureNear(ServerPlayer player) {
        for (Lure other : LURES.values()) {
            if (other.pos.closerThan(player.blockPosition(), 96)) return true;
        }
        return false;
    }

    /** A fawn starts crying out in the trees. */
    public static boolean lure(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (lureNear(player)) return false; // never two fawns crying over each other
        double angle = player.getRandom().nextDouble() * Math.PI * 2;
        int x = (int) Math.floor(player.getX() + Math.cos(angle) * 42);
        int z = (int) Math.floor(player.getZ() + Math.sin(angle) * 42);
        if (!level.hasChunk(x >> 4, z >> 4)) return false;
        Lure lure = new Lure();
        lure.pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1, z);
        LURES.put(player.getUUID(), lure);
        return true;
    }

    private static void sound(ServerLevel level, BlockPos p, net.minecraft.sounds.SoundEvent s, float volume) {
        level.playSound(null, p, s, SoundSource.AMBIENT, volume, 1.0F);
    }

    private static void tickLure(ServerPlayer player, Lure lure) {
        ServerLevel level = player.serverLevel();
        lure.ticks++;
        if (lure.found < 0) {
            if (lure.ticks % 180 == 1) sound(level, lure.pos, ModSounds.LURE.get(), 6.0F); // carries for 96 blocks
            double dx = player.getX() - lure.pos.getX(), dz = player.getZ() - lure.pos.getZ();
            if (dx * dx + dz * dz < 36) {          // there is nobody here, only one last squeak
                sound(level, lure.pos, ModSounds.SQUEAK.get(), 1.0F);
                lure.found = lure.ticks;
            }
            if (lure.ticks > 1800) LURES.remove(player.getUUID());
        } else if (lure.ticks - lure.found > 60) { // and then something comes up from behind
            if (Fear.stage(player) >= 3) HorrorCommands.stalk(player);
            LURES.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.isSpectator() || !player.isAlive()) return;
        if (com.horrormod.trap.Trap.inTrap(player)) return;
        Lure lure = LURES.get(player.getUUID());
        if (lure != null) tickLure(player, lure);

        if (player.tickCount % 200 != 0) return;
        Fear.update(player);
        int stage = Fear.stage(player);
        if (stage < 2 || !player.serverLevel().isNight() || lure != null || Circle.active(player) || Scares.active(player)) return;
        if (player.tickCount < QUIET_UNTIL.getOrDefault(player.getUUID(), 0)) return;
        // every night, light or not; in the dark much more often
        boolean dark = !Protection.isLit(player);
        if (HorrorCommands.nearest(player) != null || player.getRandom().nextInt(dark ? 6 : 14) != 0) return;

        // now and then, instead of anything else, it takes the player away
        if (player.getRandom().nextInt(8) == 0 && !player.isCreative() && !player.isSleeping()
                && com.horrormod.trap.Trap.start(player, player.getRandom().nextInt(3))) {
            QUIET_UNTIL.put(player.getUUID(), player.tickCount + 12000);
            return;
        }

        // the newest step is picked half of the time, otherwise any unlocked one
        int step = player.getRandom().nextBoolean() ? stage : 2 + player.getRandom().nextInt(stage - 1);
        List<BooleanSupplier> options = switch (step) {
            case 2 -> List.<BooleanSupplier>of(() -> Signs.place(player, false));
            case 3 -> List.<BooleanSupplier>of(() -> lure(player),
                    () -> HorrorCommands.peek(player, HorrorMod.HOUND.get()),
                    () -> Scares.silence(player), () -> Scares.eyes(player), () -> Scares.panic(player),
                    () -> Scares.steps(player), () -> Scares.branches(player), () -> Scares.fog(player),
                    () -> Scares.tracks(player), () -> Scares.mimic(player), () -> Scares.stare(player),
                    () -> Scares.dash(player), () -> Scares.breath(player), () -> Scares.knocks(player),
                    () -> Scares.blackout(player));
            case 4 -> List.<BooleanSupplier>of(() -> HorrorCommands.window(player), () -> Scares.roof(player),
                    () -> Scares.lights(player), () -> Circle.start(player), () -> Scares.knock(player),
                    () -> Scares.slam(player), () -> Scares.dark(player), () -> HorrorCommands.watch(player),
                    () -> Scares.scratch(player), () -> Scares.glass(player), () -> Scares.claw(player));
            default -> List.<BooleanSupplier>of(() -> HorrorCommands.stalk(player), () -> Scares.face(player),
                    () -> Circle.start(player));
        };
        List<BooleanSupplier> scenes = new ArrayList<>(options);
        Collections.shuffle(scenes, new Random(player.getRandom().nextLong()));
        boolean done = scenes.stream().anyMatch(BooleanSupplier::getAsBoolean); // the first one that can happen
        if (done) QUIET_UNTIL.put(player.getUUID(), player.tickCount + (dark ? 1800 : 3600)); // calm: longer in the light
    }
}

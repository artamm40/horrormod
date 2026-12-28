package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.command.HorrorCommands;
import com.horrormod.entity.MonsterBase;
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

/** The director: noises at any hour; at night scenes and appearances, one after another. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Events {
    private static class Lure {
        BlockPos pos;
        int ticks;
        int found = -1;
    }

    private static final Map<UUID, Lure> LURES = new HashMap<>();
    private static final Map<UUID, Long> QUIET_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> ATTACKED = new HashMap<>(); // when it last came for the player
    private static final Map<UUID, Long> TRAP_AT = new HashMap<>(); // the earliest next game

    public static boolean lureNear(ServerPlayer player) {
        for (Lure other : LURES.values()) {
            if (other.pos.closerThan(player.blockPosition(), 96)) return true;
        }
        return false;
    }

    /** Something starts clacking its bones out in the trees. */
    public static boolean lure(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (lureNear(player)) return false; // never two at once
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
            if (lure.ticks % 180 == 1) sound(level, lure.pos, ModSounds.RATTLE.get(), 6.0F); // bones clacking, carries for 96 blocks
            double dx = player.getX() - lure.pos.getX(), dz = player.getZ() - lure.pos.getZ();
            if (dx * dx + dz * dz < 36) {          // there is nobody here, only one last squeak
                sound(level, lure.pos, ModSounds.BONES.get(), 1.0F);
                lure.found = lure.ticks;
            }
            if (lure.ticks > 1800) LURES.remove(player.getUUID());
        } else if (lure.ticks - lure.found > 60) { // and then something comes up from behind
            if (Fear.stage(player) >= 3) HorrorCommands.stalk(player);
            else HorrorCommands.fright(player);
            LURES.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.isSpectator() || !player.isAlive()) return;
        if (com.horrormod.trap.Trap.inTrap(player) || Changeling.active() || Procession.active()) return;
        Lure lure = LURES.get(player.getUUID());
        if (lure != null) tickLure(player, lure);

        if (player.tickCount % 100 != 0) return;
        Fear.update(player);
        ServerLevel level = player.serverLevel();
        if (level.dimensionType().hasCeiling() || !level.dimensionType().hasSkyLight()) return;
        boolean night = level.isNight();
        if (lure != null || Circle.active(player) || Together.busy(player)
                || MonsterBase.all(player.server).stream().anyMatch(MonsterBase::busy)) return;

        // a far off sound, but seldom: it is the wendigo itself that should be noticed
        if (player.getRandom().nextInt(night ? 12 : 40) == 0) noise(player);

        // game time, not the player's own tick count: that one starts again after every death
        UUID id = player.getUUID();
        long now = level.getGameTime();
        if (now < QUIET_UNTIL.getOrDefault(id, 0L)) return;
        boolean strong = Fear.stage(player) >= 3; // the first nights terrify but do not hurt
        if (Mines.underground(player)) {
            if (player.getRandom().nextInt(6) == 0) Mines.dig(player, false);
            // now and then it comes for them, through the rock
            if (strong && now - ATTACKED.computeIfAbsent(id, k -> now - 3600) > 9600 && player.getRandom().nextInt(10) == 0
                    && HorrorCommands.charge(player)) {
                ATTACKED.put(id, now);
                quiet(player, now + 1200);
                return;
            }
            if (player.getRandom().nextInt(8) == 0 && first(player, List.of(() -> Mines.ceiling(player),
                    () -> Mines.ceiling(player), () -> Scares.knocks(player),
                    () -> Scares.steps(player)))) {
                quiet(player, now + 900 + player.getRandom().nextInt(900));
            }
            return;
        }
        long attacked = ATTACKED.computeIfAbsent(id, k -> now - 3600);
        if (!night && player.getRandom().nextInt(8) == 0 && Grave.offer(player)) return;
        if (!night) { // by day too, and on the very first one
            if (level.canSeeSky(player.blockPosition().above()) && player.getRandom().nextInt(24) == 0) {
                boolean done = !strong && now - attacked > 9600 && player.getRandom().nextInt(4) == 0
                        && HorrorCommands.fright(player);
                if (done) ATTACKED.put(id, now);
                else done = first(player, List.of(() -> HorrorCommands.watch(player), () -> HorrorCommands.cross(player),
                        () -> HorrorCommands.peek(player, HorrorMod.HOUND.get()), () -> Scares.dash(player),
                        () -> Scares.branches(player)));
                if (done) quiet(player, now + 900);
            }
            return;
        }
        long trapAt = TRAP_AT.computeIfAbsent(id, k -> now + 6000);
        if (player.getRandom().nextInt(2) != 0) return;

        // now and then, instead of anything else, it takes the player away
        if (Fear.stage(player) >= 2 && now > trapAt && player.getRandom().nextInt(10) == 0 && !player.isCreative()
                && !player.isSleeping() && com.horrormod.trap.Trap.start(player, player.getRandom().nextInt(3))) {
            TRAP_AT.put(id, now + 18000);
            return;
        }

        if (player.getRandom().nextInt(10) == 0 && Procession.offer(player)) return;

        // once in a long while, when there are several of them
        if (player.getRandom().nextInt(12) == 0 && Changeling.offer(player)) return;

        // mostly it only shows itself
        List<BooleanSupplier> appear = List.of(() -> HorrorCommands.watch(player), () -> HorrorCommands.watch(player),
                () -> HorrorCommands.cross(player), () -> HorrorCommands.cross(player),
                () -> HorrorCommands.peek(player, HorrorMod.HOUND.get()), () -> HorrorCommands.window(player),
                () -> Scares.dash(player), () -> Scares.flash(player), () -> Scares.blackout(player),
                () -> Scares.orbit(player), () -> Scares.visions(player), () -> Scares.freeze(player));
        // these may end with it coming for the player: eight minutes apart at least
        // these end with it coming for the player, or before that with a fright in the face
        List<BooleanSupplier> attacks = new ArrayList<>(List.of(() -> Scares.silence(player), () -> Scares.eyes(player),
                () -> Scares.dark(player), () -> Scares.lights(player), () -> Scares.roof(player),
                () -> Scares.knock(player), () -> Scares.slam(player), () -> Scares.heartbeat(player)));
        if (strong) {
            attacks.addAll(List.of(() -> HorrorCommands.stalk(player), () -> HorrorCommands.charge(player),
                    () -> HorrorCommands.shadow(player), () -> HorrorCommands.shadow(player),
                    () -> lure(player), () -> Circle.start(player),
                    () -> Scares.face(player)));
        } else {
            attacks.addAll(List.of(() -> HorrorCommands.fright(player), () -> HorrorCommands.fright(player)));
        }
        List<BooleanSupplier> other = List.of(() -> Signs.place(player, false), () -> Scares.panic(player),
                () -> Scares.steps(player), () -> Scares.branches(player), () -> Scares.fog(player),
                () -> Scares.tracks(player), () -> Scares.mimic(player),
                () -> Scares.blood(player), () -> Scares.marks(player), () -> Scares.stare(player),
                () -> Scares.knocks(player), () -> Scares.scratch(player),
                () -> Scares.glass(player), () -> Scares.claw(player), () -> Scares.scream(player),
                () -> Scares.doors(player), () -> Scares.haze(player), () -> Scares.haze(player),
                () -> Scares.call(player), () -> Scares.call(player), () -> Scares.heartbeat(player));
        boolean done;
        if (now - attacked > (strong ? 9600 : 4800) && player.getRandom().nextInt(6) == 0) {
            done = first(player, attacks);
            if (done) ATTACKED.put(id, now);
        } else if (player.getRandom().nextInt(4) != 0) {
            done = first(player, appear) || first(player, other);
        } else {
            done = first(player, other);
        }
        if (done) { // a short calm, longer in the light
            int calm = new int[]{350, 550, 850, 1300}[Protection.level(player)]; // darkest to brightest
            quiet(player, now + calm + player.getRandom().nextInt(600));
        }
    }

    /** The whole company rests together, so two friends are not given two different scenes. */
    private static void quiet(ServerPlayer player, long until) {
        for (ServerPlayer p : Together.near(player)) QUIET_UNTIL.merge(p.getUUID(), until, Math::max);
    }

    /** Runs them in a random order until one of them can happen. */
    private static boolean first(ServerPlayer player, List<BooleanSupplier> options) {
        List<BooleanSupplier> scenes = new ArrayList<>(options);
        Collections.shuffle(scenes, new Random(player.getRandom().nextLong()));
        return scenes.stream().anyMatch(BooleanSupplier::getAsBoolean);
    }

    /** One far off sound, by day as well. */
    private static void noise(ServerPlayer player) {
        double a = player.getRandom().nextDouble() * Math.PI * 2, r = 14 + player.getRandom().nextDouble() * 14;
        net.minecraft.sounds.SoundEvent s = switch (player.getRandom().nextInt(4)) {
            case 0 -> ModSounds.RATTLE.get();
            case 1 -> ModSounds.CIRCLE.get();
            case 2 -> net.minecraft.sounds.SoundEvents.BAMBOO_BREAK;
            default -> ModSounds.FAR.get();
        };
        sound(player.serverLevel(), BlockPos.containing(player.getX() + Math.cos(a) * r, player.getY() + 1,
                player.getZ() + Math.sin(a) * r), s, 2.5F);
    }
}

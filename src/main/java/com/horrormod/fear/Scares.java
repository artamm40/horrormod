package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.block.Torches;
import com.horrormod.command.HorrorCommands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Longer scenes: dead silence, steps on the roof, the torches going out. One at a time per player. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Scares {
    private enum Kind { SILENCE, ROOF, LIGHTS, KNOCK, SLAM, EYES, DARK, PANIC, FACE }

    private static final int SILENCE_TICKS = 400;

    private static class Scene {
        Kind kind;
        int ticks;
        int dark;
        double angle;
        BlockPos door;
        List<BlockPos> doors;
        Vec3 spot;
    }

    private static final Map<UUID, Scene> SCENES = new HashMap<>();

    public static boolean active(ServerPlayer player) {
        return SCENES.containsKey(player.getUUID());
    }

    private static boolean begin(ServerPlayer player, Kind kind) {
        if (active(player)) return false;
        Scene scene = new Scene();
        scene.kind = kind;
        scene.angle = player.getRandom().nextDouble() * Math.PI * 2;
        SCENES.put(player.getUUID(), scene);
        return true;
    }

    /** Every sound dies; twenty seconds later something clicks right behind. */
    public static boolean silence(ServerPlayer player) {
        if (!begin(player, Kind.SILENCE)) return false;
        player.addEffect(new MobEffectInstance(HorrorMod.SILENCE.get(), SILENCE_TICKS, 0, false, false, false));
        return true;
    }

    public static boolean roof(ServerPlayer player) {
        return ceiling(player) != null && begin(player, Kind.ROOF);
    }

    public static boolean lights(ServerPlayer player) {
        return Torches.find(player.serverLevel(), player.blockPosition(), 16, 6, true) != null
                && begin(player, Kind.LIGHTS);
    }

    private static List<BlockPos> doorsAround(ServerPlayer player, int radius) {
        List<BlockPos> found = new ArrayList<>();
        BlockPos at = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-radius, -3, -radius), at.offset(radius, 3, radius))) {
            BlockState state = player.serverLevel().getBlockState(p);
            if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                found.add(p.immutable());
            }
        }
        return found;
    }

    /** Someone knocks. Opening the door is a mistake. */
    public static boolean knock(ServerPlayer player) {
        if (ceiling(player) == null) return false;
        BlockPos door = doorsAround(player, 10).stream()
                .filter(p -> !player.serverLevel().getBlockState(p).getValue(DoorBlock.OPEN))
                .min(Comparator.comparingDouble(p -> p.distSqr(player.blockPosition()))).orElse(null);
        if (door == null || !begin(player, Kind.KNOCK)) return false;
        SCENES.get(player.getUUID()).door = door;
        return true;
    }

    /** The doors of the house start banging on their own. */
    public static boolean slam(ServerPlayer player) {
        List<BlockPos> doors = doorsAround(player, 8);
        if (doors.isEmpty() || !begin(player, Kind.SLAM)) return false;
        SCENES.get(player.getUUID()).doors = doors;
        return true;
    }

    /** Red eyes light up all around. */
    public static boolean eyes(ServerPlayer player) {
        return begin(player, Kind.EYES);
    }

    /** The dark closes in and the heart beats faster and faster. */
    public static boolean dark(ServerPlayer player) {
        if (!begin(player, Kind.DARK)) return false;
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 320, 0, false, false, true));
        return true;
    }

    /** Every animal nearby bolts from something behind the player. */
    public static boolean panic(ServerPlayer player) {
        if (!begin(player, Kind.PANIC)) return false;
        SCENES.get(player.getUUID()).spot = player.position()
                .subtract(player.getLookAngle().multiply(10, 0, 10));
        return true;
    }

    public static boolean face(ServerPlayer player) {
        return begin(player, Kind.FACE);
    }

    private static void heart(ServerPlayer player, float volume) {
        sound(player, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_HEARTBEAT, volume, 1.0F);
    }

    private static boolean tickKnock(ServerPlayer player, Scene scene) {
        ServerLevel level = player.serverLevel();
        BlockPos door = scene.door;
        BlockState state = level.getBlockState(door);
        if (!(state.getBlock() instanceof DoorBlock)) return true;
        if (state.getValue(DoorBlock.OPEN)) {
            Direction facing = state.getValue(DoorBlock.FACING);
            boolean sameSide = player.position().subtract(Vec3.atCenterOf(door))
                    .dot(Vec3.atLowerCornerOf(facing.getNormal())) > 0;
            BlockPos outside = door.relative(sameSide ? facing.getOpposite() : facing);
            if (!HorrorCommands.hunter(player, Vec3.atBottomCenterOf(outside))) HorrorCommands.charge(player);
            return true;
        }
        int t = scene.ticks % 130;
        if (t == 20 || t == 32 || t == 44) {
            sound(player, door.getX() + 0.5, door.getY() + 1, door.getZ() + 0.5,
                    SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.9F, 0.55F);
        }
        return scene.ticks > 400;
    }

    private static boolean tickSlam(ServerPlayer player, Scene scene) {
        ServerLevel level = player.serverLevel();
        boolean last = scene.ticks >= 160;
        if (scene.ticks % 8 == 0 || last) {
            for (BlockPos p : scene.doors) {
                if (!last && player.getRandom().nextInt(2) != 0) continue;
                BlockState state = level.getBlockState(p);
                if (state.getBlock() instanceof DoorBlock door) {
                    door.setOpen(null, level, state, p, last || !state.getValue(DoorBlock.OPEN));
                }
            }
        }
        if (last) HorrorCommands.charge(player);
        return last;
    }

    private static boolean tickEyes(ServerPlayer player, Scene scene) {
        ServerLevel level = player.serverLevel();
        var red = new DustParticleOptions(new Vector3f(1.0F, 0.05F, 0.02F), 0.9F);
        if (scene.ticks % 4 == 0) {
            for (int i = 0; i < 6; i++) {
                if (scene.ticks < i * 24 || (scene.ticks / 12 + i) % 7 == 0) continue; // one by one; they blink
                double a = scene.angle + i * 1.05;
                double r = 13 - scene.ticks / 60.0;
                double x = player.getX() + Math.cos(a) * r, z = player.getZ() + Math.sin(a) * r;
                double y = player.getY() + 1.9;
                for (int eye = -1; eye <= 1; eye += 2) {
                    level.sendParticles(player, red, true, x - Math.sin(a) * 0.17 * eye, y,
                            z + Math.cos(a) * 0.17 * eye, 1, 0, 0, 0, 0);
                }
            }
        }
        if (scene.ticks % 40 == 1) sound(player, player.getX(), player.getY(), player.getZ(), ModSounds.RATTLE.get(), 0.7F, 0.8F);
        if (scene.ticks < 220) return false;
        HorrorCommands.charge(player);
        return true;
    }

    private static boolean tickDark(ServerPlayer player, Scene scene) {
        int gap = Math.max(8, 30 - scene.ticks / 12);
        if (scene.ticks % gap == 0) heart(player, 1.5F);
        if (scene.ticks < 300) return false;
        player.removeEffect(MobEffects.DARKNESS);
        HorrorCommands.charge(player);
        return true;
    }

    private static boolean tickPanic(ServerPlayer player, Scene scene) {
        ServerLevel level = player.serverLevel();
        if (scene.ticks % 20 == 1) {
            for (Animal animal : level.getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(24))) {
                Vec3 away = DefaultRandomPos.getPosAway(animal, 16, 7, scene.spot);
                if (away != null) animal.getNavigation().moveTo(away.x, away.y, away.z, 1.8);
            }
            sound(player, scene.spot.x, scene.spot.y, scene.spot.z, ModSounds.FAR.get(), 2.0F, 0.8F);
        }
        if (scene.ticks < 130) return false;
        HorrorCommands.charge(player);
        return true;
    }

    private static boolean tickFace(ServerPlayer player, Scene scene) {
        if (scene.ticks == 5 || scene.ticks == 25 || scene.ticks == 39) heart(player, 2.0F);
        if (scene.ticks < 50) return false;
        if (!HorrorCommands.face(player)) HorrorCommands.charge(player);
        return true;
    }

    /** The block of the roof over the player's head (leaves do not count), or null. */
    private static BlockPos ceiling(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos head = BlockPos.containing(player.getEyePosition());
        for (int up = 1; up <= 10; up++) {
            BlockPos p = head.above(up);
            BlockState state = level.getBlockState(p);
            if (state.is(BlockTags.LEAVES) || state.getCollisionShape(level, p).isEmpty()) continue;
            return p;
        }
        return null;
    }

    private static void sound(ServerPlayer player, double x, double y, double z, SoundEvent s, float volume, float pitch) {
        player.serverLevel().playSound(null, x, y, z, s, SoundSource.HOSTILE, volume, pitch);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Scene scene = SCENES.get(player.getUUID());
        if (scene == null) return;
        if (!player.isAlive() || player.isSpectator()) {
            SCENES.remove(player.getUUID());
            return;
        }
        scene.ticks++;
        boolean over = switch (scene.kind) {
            case SILENCE -> tickSilence(player, scene);
            case ROOF -> tickRoof(player, scene);
            case LIGHTS -> tickLights(player, scene);
            case KNOCK -> tickKnock(player, scene);
            case SLAM -> tickSlam(player, scene);
            case EYES -> tickEyes(player, scene);
            case DARK -> tickDark(player, scene);
            case PANIC -> tickPanic(player, scene);
            case FACE -> tickFace(player, scene);
        };
        if (over) SCENES.remove(player.getUUID());
    }

    private static boolean tickSilence(ServerPlayer player, Scene scene) {
        if (scene.ticks < SILENCE_TICKS + 5) return false;
        var back = player.position().subtract(player.getLookAngle().multiply(2, 0, 2));
        sound(player, back.x, player.getEyeY(), back.z, ModSounds.RATTLE.get(), 1.6F, 0.85F);
        HorrorCommands.stalk(player, 5);
        return true;
    }

    private static boolean tickRoof(ServerPlayer player, Scene scene) {
        BlockPos roof = ceiling(player);
        if (roof == null) { // they came out to look: it jumps down on them
            if (scene.ticks > 30) {
                HorrorCommands.pounce(player);
                return true;
            }
            return scene.ticks > 500;
        }
        ServerLevel level = player.serverLevel();
        if (scene.ticks % 14 == 1) {
            // the steps wander in a loop over the room
            double a = scene.angle + scene.ticks * 0.03;
            double x = player.getX() + Math.cos(a) * 2.5, z = player.getZ() + Math.sin(a * 1.7) * 2.5;
            sound(player, x, roof.getY() + 1, z, SoundEvents.RAVAGER_STEP, 1.4F, 0.8F);
            level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, level.getBlockState(roof)),
                    x, roof.getY() - 0.1, z, 6, 0.25, 0.0, 0.25, 0.0);
        }
        if (scene.ticks % 90 == 60) {
            sound(player, roof.getX(), roof.getY() + 1, roof.getZ(), SoundEvents.AXE_SCRAPE, 1.5F, 0.6F);
            sound(player, roof.getX(), roof.getY() + 1, roof.getZ(), ModSounds.RATTLE.get(), 1.0F, 0.9F);
        }
        return scene.ticks > 500;
    }

    /** Torches go out from the farthest to the nearest, and then it comes out of the dark. */
    private static boolean tickLights(ServerPlayer player, Scene scene) {
        if (scene.ticks % 30 != 1) return false;
        ServerLevel level = player.serverLevel();
        BlockPos torch = Torches.find(level, player.blockPosition(), 16, 6, true);
        if (torch != null && scene.ticks < 1200) {
            Torches.snuff(level, torch);
            sound(player, torch.getX(), torch.getY(), torch.getZ(), ModSounds.RATTLE.get(), 0.9F, 0.9F);
            scene.dark = 0;
            return false;
        }
        if (++scene.dark < 3) return false; // a moment in the dark first
        if (!Protection.isLit(player)) HorrorCommands.charge(player); // a lamp or a torch in hand saves
        return true;
    }
}

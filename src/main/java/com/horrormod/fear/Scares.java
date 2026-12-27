package com.horrormod.fear;

import net.minecraftforge.common.Tags;
import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.block.Torches;
import com.horrormod.command.HorrorCommands;
import com.horrormod.entity.MonsterBase;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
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
    private enum Kind { SILENCE, ROOF, LIGHTS, KNOCK, SLAM, EYES, DARK, PANIC, FACE, STEPS, BRANCHES, FOG, CLAW, NIGHTMARE, SCRATCH, GLASS, MIMIC, STARE, DASH, BREATH, KNOCKS, BLACKOUT, FLASH, ORBIT, SCREAM, HAZE, VISIONS, CALL, HEART, FREEZE }

    private static final int SILENCE_TICKS = 400;

    public static class Scene {
        Kind kind;
        int ticks;
        int dark;
        double angle;
        BlockPos door;
        List<BlockPos> doors;
        public MonsterBase deer;
        int seen;
        List<Animal> animals;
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
        Together.effect(player, new MobEffectInstance(HorrorMod.SILENCE.get(), SILENCE_TICKS, 0, false, false, false));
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
        Together.effect(player, new MobEffectInstance(MobEffects.DARKNESS, 320, 0, false, false, true));
        return true;
    }

    /** Every animal nearby bolts away from the player. Nothing else happens. */
    public static boolean panic(ServerPlayer player) {
        if (!begin(player, Kind.PANIC)) return false;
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
            if (Fear.stage(player) < 3 || !HorrorCommands.hunter(player, Vec3.atBottomCenterOf(outside))) {
                HorrorCommands.strike(player);
            }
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
        if (last) HorrorCommands.strike(player);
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
                    for (ServerPlayer p : Together.near(player)) {
                        level.sendParticles(p, red, true, x - Math.sin(a) * 0.17 * eye, y,
                                z + Math.cos(a) * 0.17 * eye, 1, 0, 0, 0, 0);
                    }
                }
            }
        }
        if (scene.ticks % 40 == 1) sound(player, player.getX(), player.getY(), player.getZ(), ModSounds.RATTLE.get(), 0.7F, 0.8F);
        if (scene.ticks < 220) return false;
        HorrorCommands.strike(player);
        return true;
    }

    private static boolean tickDark(ServerPlayer player, Scene scene) {
        int gap = Math.max(8, 30 - scene.ticks / 12);
        if (scene.ticks % gap == 0) heart(player, 1.5F);
        if (scene.ticks < 300) return false;
        Together.clear(player, MobEffects.DARKNESS);
        HorrorCommands.strike(player);
        return true;
    }

    private static boolean tickPanic(ServerPlayer player, Scene scene) {
        if (scene.ticks % 20 == 1) {
            for (Animal animal : player.serverLevel().getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(24))) {
                Vec3 away = DefaultRandomPos.getPosAway(animal, 16, 7, player.position());
                if (away != null) animal.getNavigation().moveTo(away.x, away.y, away.z, 1.8);
            }
        }
        return scene.ticks > 130;
    }

    private static boolean tickFace(ServerPlayer player, Scene scene) {
        if (scene.ticks == 5 || scene.ticks == 25 || scene.ticks == 39) heart(player, 2.0F);
        if (scene.ticks == 50) {
            if (!HorrorCommands.face(player)) return true;
            Together.inside(player, ModSounds.SCREAMER.get(), 1.0F, 1.0F);
        }
        if (scene.ticks < 112) return false; // the face is seen first, then the haze falls
        Together.effect(player, new MobEffectInstance(HorrorMod.MOROK.get(), 100, 0, false, false, true));
        return true;
    }

    /** Someone walks behind you, and stops when you look back. */
    public static boolean steps(ServerPlayer player) {
        return begin(player, Kind.STEPS);
    }

    public static boolean branches(ServerPlayer player) {
        return begin(player, Kind.BRANCHES);
    }

    public static boolean fog(ServerPlayer player) {
        if (!begin(player, Kind.FOG)) return false;
        Together.effect(player, new MobEffectInstance(HorrorMod.FOG.get(), 600, 0, false, false, true));
        return true;
    }

    /** Something unseen claws the player's back. */
    public static boolean claw(ServerPlayer player) {
        return begin(player, Kind.CLAW);
    }

    public static boolean nightmare(ServerPlayer player) {
        if (!begin(player, Kind.NIGHTMARE)) return false;
        if (player.isSleeping()) player.stopSleepInBed(true, true);
        Together.effect(player, new MobEffectInstance(MobEffects.DARKNESS, 120, 0, false, false, true));
        return true;
    }

    public static boolean scratch(ServerPlayer player) {
        return ceiling(player) != null && begin(player, Kind.SCRATCH);
    }

    public static boolean glass(ServerPlayer player) {
        List<BlockPos> panes = new ArrayList<>();
        BlockPos at = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-8, -2, -8), at.offset(8, 4, 8))) {
            BlockState state = player.serverLevel().getBlockState(p);
            if (state.is(Tags.Blocks.GLASS) || state.is(Tags.Blocks.GLASS_PANES)) panes.add(p.immutable());
        }
        if (panes.isEmpty() || !begin(player, Kind.GLASS)) return false;
        SCENES.get(player.getUUID()).doors = panes;
        return true;
    }

    /** A line of prints that comes out of the wood and ends close to the player. No scene: they just appear. */
    public static boolean tracks(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        int placed = 0;
        for (int tryNo = 0; tryNo < 6 && placed < 6; tryNo++) {
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            double ox = Math.cos(a), oz = Math.sin(a);
            Direction toward = Direction.getNearest(-ox, 0, -oz);
            for (int i = 0; i < 16; i++) {
                double r = 3 + i * 1.3, side = i % 2 == 0 ? 0.45 : -0.45;
                double x = player.getX() + ox * r - oz * side, z = player.getZ() + oz * r + ox * side;
                for (int dy = 3; dy >= -5; dy--) {
                    BlockPos p = BlockPos.containing(x, player.getY() + dy, z);
                    BlockState there = level.getBlockState(p);
                    if (!(there.isAir() || there.canBeReplaced() && there.getFluidState().isEmpty())) continue;
                    BlockState print = HorrorMod.HOOFPRINT.get().defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, toward);
                    if (!print.canSurvive(level, p)) continue;
                    level.setBlock(p, print, 3);
                    placed++;
                    break;
                }
            }
        }
        if (placed == 0) return false;
        sound(player, player.getX(), player.getY(), player.getZ(), ModSounds.RATTLE.get(), 0.8F, 0.7F);
        return true;
    }

    /** A string of drops leading off into the dark, a pool at the far end. */
    public static boolean blood(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        for (int tryNo = 0; tryNo < 6; tryNo++) {
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            double ox = Math.cos(a), oz = Math.sin(a);
            List<BlockPos> spots = new ArrayList<>();
            double y = player.getY();
            for (int i = 0; i < 14; i++) {
                double r = 2.5 + i * 1.2, side = (player.getRandom().nextDouble() - 0.5) * 0.8;
                BlockPos p = floor(level, player.getX() + ox * r - oz * side, y, player.getZ() + oz * r + ox * side,
                        HorrorMod.BLOOD.get().defaultBlockState());
                if (p == null) break;
                spots.add(p);
                y = p.getY();
            }
            if (spots.size() < 6) continue;
            for (BlockPos p : spots) drop(level, p, player);
            BlockPos end = spots.get(spots.size() - 1);
            for (Direction d : Direction.Plane.HORIZONTAL) {          // the pool
                BlockPos p = end.relative(d);
                if (free(level.getBlockState(p))
                        && HorrorMod.BLOOD.get().defaultBlockState().canSurvive(level, p)) drop(level, p, player);
            }
            sound(player, end.getX(), end.getY(), end.getZ(), ModSounds.BONES.get(), 1.6F, 0.8F);
            return true;
        }
        return false;
    }

    private static void drop(ServerLevel level, BlockPos p, ServerPlayer player) {
        level.setBlock(p, HorrorMod.BLOOD.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING,
                Direction.Plane.HORIZONTAL.getRandomDirection(player.getRandom())), 3);
    }

    /** Only air and grass: never over torches, prints or water. */
    private static boolean free(BlockState there) {
        return there.isAir() || there.is(net.minecraft.world.level.block.Blocks.GRASS);
    }

    private static BlockPos floor(ServerLevel level, double x, double y, double z, BlockState decal) {
        for (int dy = 2; dy >= -3; dy--) {
            BlockPos p = BlockPos.containing(x, y + dy, z);
            if (free(level.getBlockState(p)) && decal.canSurvive(level, p)) return p;
        }
        return null;
    }

    /** Something drags its claws down a wall behind the player's back. */
    public static boolean marks(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        for (int attempt = 0; attempt < 300; attempt++) {
            BlockPos p = player.blockPosition().offset(player.getRandom().nextInt(17) - 8,
                    player.getRandom().nextInt(3), player.getRandom().nextInt(17) - 8);
            Vec3 to = Vec3.atCenterOf(p).subtract(player.position()).multiply(1, 0, 1);
            // by itself it happens behind the back
            if (to.length() < 2.5 || to.normalize().dot(look) > 0.2 || !free(level.getBlockState(p))) continue;
            Direction facing = Direction.Plane.HORIZONTAL.getRandomDirection(player.getRandom());
            // the marked side must be turned to the player
            if (to.x * facing.getStepX() + to.z * facing.getStepZ() >= 0) continue;
            BlockState mark = HorrorMod.CLAW_MARKS.get().defaultBlockState()
                    .setValue(HorizontalDirectionalBlock.FACING, facing);
            if (!mark.canSurvive(level, p)) continue;
            level.setBlock(p, mark, 3);
            sound(player, p.getX(), p.getY(), p.getZ(), SoundEvents.AXE_STRIP, 1.6F, 0.5F);
            return true;
        }
        return false;
    }

    /** It copies the sounds a friend would make somewhere behind the player. */
    public static boolean mimic(ServerPlayer player) {
        return begin(player, Kind.MIMIC);
    }

    private static boolean tickMimic(ServerPlayer player, Scene scene) {
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        if (scene.ticks == 1) scene.angle = Math.atan2(-look.z, -look.x);
        double x = player.getX() + Math.cos(scene.angle) * 7, z = player.getZ() + Math.sin(scene.angle) * 7;
        double y = player.getY() + 1;
        int t = scene.ticks;
        if (t == 10) sound(player, x, y, z, SoundEvents.WOODEN_DOOR_OPEN, 1.2F, 1.0F);
        if (t == 50) sound(player, x, y, z, SoundEvents.CHEST_OPEN, 1.2F, 1.0F);
        if (t > 90 && t < 140 && t % 5 == 0) sound(player, x, y, z, SoundEvents.STONE_HIT, 1.2F, 0.8F);
        if (t == 142) sound(player, x, y, z, SoundEvents.STONE_BREAK, 1.2F, 0.8F);
        if (t > 170 && t < 200 && t % 6 == 0) sound(player, x, y, z, SoundEvents.GENERIC_EAT, 1.3F, 0.7F);
        if (t == 230) sound(player, x, y, z, SoundEvents.PLAYER_HURT, 1.3F, 0.6F); // the voice is not quite right
        if (t < 260) return false;
        sound(player, x, y, z, ModSounds.RATTLE.get(), 1.4F, 0.8F);
        return true;
    }

    /** Every animal stops and stares at the same spot in the trees. */
    public static boolean stare(ServerPlayer player) {
        List<Animal> animals = player.serverLevel().getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(20));
        if (animals.size() < 2 || !begin(player, Kind.STARE)) return false;
        SCENES.get(player.getUUID()).animals = animals;
        return true;
    }

    private static boolean tickStare(ServerPlayer player, Scene scene) {
        double x = player.getX() + Math.cos(scene.angle) * 30, z = player.getZ() + Math.sin(scene.angle) * 30;
        for (Animal animal : scene.animals) {
            if (!animal.isAlive()) continue;
            animal.getNavigation().stop();
            float yaw = (float) Math.toDegrees(Math.atan2(z - animal.getZ(), x - animal.getX())) - 90;
            animal.setYRot(yaw);
            animal.setYBodyRot(yaw);
            animal.setYHeadRot(yaw);
            animal.getLookControl().setLookAt(x, animal.getEyeY(), z);
        }
        if (scene.ticks == 100) sound(player, x, player.getEyeY(), z, ModSounds.FAR.get(), 4.0F, 0.6F);
        if (scene.ticks < 180) return false;
        for (Animal animal : scene.animals) { // and then they run
            Vec3 away = DefaultRandomPos.getPosAway(animal, 16, 7, new Vec3(x, animal.getY(), z));
            if (away != null) animal.getNavigation().moveTo(away.x, away.y, away.z, 1.8);
        }
        return true;
    }

    /** Something runs across the way ahead and is gone. */
    public static boolean dash(ServerPlayer player) {
        if (!begin(player, Kind.DASH)) return false;
        if (HorrorCommands.runner(player, SCENES.get(player.getUUID())) == null) {
            SCENES.remove(player.getUUID());
            return false;
        }
        return true;
    }

    private static boolean tickDash(ServerPlayer player, Scene scene) {
        MonsterBase deer = scene.deer;
        if (deer == null || deer.isRemoved()) return true;
        if (scene.ticks == 2) sound(player, deer.getX(), deer.getY(), deer.getZ(), SoundEvents.SWEET_BERRY_BUSH_BREAK, 2.0F, 0.6F);
        if (scene.ticks < 70 && (scene.ticks < 10 || !deer.getNavigation().isDone())) return false;
        deer.shatter();
        return true;
    }

    /** Heavy breathing at the very back of the neck. */
    public static boolean breath(ServerPlayer player) {
        return begin(player, Kind.BREATH);
    }

    private static boolean tickBreath(ServerPlayer player, Scene scene) {
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        if (scene.ticks == 1) scene.angle = Math.atan2(look.z, look.x);
        double x = player.getX() - Math.cos(scene.angle) * 1.2, z = player.getZ() - Math.sin(scene.angle) * 1.2;
        boolean turned = look.x * Math.cos(scene.angle) + look.z * Math.sin(scene.angle) < -0.2;
        if (turned) { // only a cold puff where it was
            player.serverLevel().sendParticles(ParticleTypes.CLOUD, x, player.getEyeY(), z, 10, 0.2, 0.2, 0.2, 0.01);
            heart(player, 1.5F);
            return true;
        }
        if (scene.ticks % 35 == 5) sound(player, x, player.getEyeY(), z, SoundEvents.WARDEN_SNIFF, 0.8F, 0.6F);
        return scene.ticks > 200;
    }

    /** Knocking on wood from the trees, answered from another side, closer every time. */
    public static boolean knocks(ServerPlayer player) {
        return begin(player, Kind.KNOCKS);
    }

    private static boolean tickKnocks(ServerPlayer player, Scene scene) {
        int round = scene.ticks / 50, t = scene.ticks % 50;
        if (t == 5 || t == 12 || round % 2 == 1 && t == 19) {
            double a = scene.angle + round * 2.2, r = Math.max(5, 30 - round * 5);
            sound(player, player.getX() + Math.cos(a) * r, player.getY() + 1, player.getZ() + Math.sin(a) * r,
                    SoundEvents.WOOD_HIT, 3.0F, 0.6F);
        }
        return round >= 6;
    }

    /** Sight fails for a moment. When it comes back, it is standing there. */
    public static boolean blackout(ServerPlayer player) {
        if (!begin(player, Kind.BLACKOUT)) return false;
        Together.effect(player, new MobEffectInstance(MobEffects.BLINDNESS, 70, 0, false, false, true));
        return true;
    }

    private static boolean tickBlackout(ServerPlayer player, Scene scene) {
        if (scene.ticks % 18 == 1 && scene.ticks < 70) heart(player, 2.0F);
        if (scene.ticks == 40) scene.deer = HorrorCommands.stand(player);
        MonsterBase deer = scene.deer;
        if (deer != null && !deer.isRemoved()) {
            deer.lookAt(player, 30, 30);
            deer.setYBodyRot(deer.getYRot());
            deer.setYHeadRot(deer.getYRot());
        }
        if (scene.ticks < 110) return false;
        if (deer != null) deer.shatter();
        return true;
    }

    /** Lightning without fire, and in its light it is standing there. */
    public static boolean flash(ServerPlayer player) {
        if (!player.serverLevel().canSeeSky(player.blockPosition().above()) || !begin(player, Kind.FLASH)) return false;
        Scene scene = SCENES.get(player.getUUID());
        scene.deer = HorrorCommands.stand(player);
        if (scene.deer == null) {
            SCENES.remove(player.getUUID());
            return false;
        }
        var bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(player.serverLevel());
        Vec3 behind = scene.deer.position().add(scene.deer.position().subtract(player.position()).normalize().scale(6));
        bolt.moveTo(behind);
        bolt.setVisualOnly(true);
        player.serverLevel().addFreshEntity(bolt);
        return true;
    }

    private static boolean tickFlash(ServerPlayer player, Scene scene) {
        MonsterBase deer = scene.deer;
        if (deer == null || deer.isRemoved()) return true;
        deer.lookAt(player, 30, 30);
        deer.setYBodyRot(deer.getYRot());
        deer.setYHeadRot(deer.getYRot());
        if (scene.ticks < 35) return false;
        player.serverLevel().sendParticles(ParticleTypes.LARGE_SMOKE, deer.getX(), deer.getY() + 1, deer.getZ(),
                30, 0.4, 0.8, 0.4, 0.01);
        deer.shatter();
        return true;
    }

    /** It runs rings round the player, and then either leaves or comes in. */
    public static boolean orbit(ServerPlayer player) {
        if (!begin(player, Kind.ORBIT)) return false;
        if (HorrorCommands.runner(player, SCENES.get(player.getUUID())) == null) {
            SCENES.remove(player.getUUID());
            return false;
        }
        return true;
    }

    private static boolean tickOrbit(ServerPlayer player, Scene scene) {
        MonsterBase deer = scene.deer;
        if (deer == null || deer.isRemoved()) return true;
        if (scene.ticks % 8 == 0) {
            double a = Math.atan2(deer.getZ() - player.getZ(), deer.getX() - player.getX()) + 0.7;
            deer.getNavigation().moveTo(player.getX() + Math.cos(a) * 11, player.getY(),
                    player.getZ() + Math.sin(a) * 11, 1.2);
        }
        if (scene.ticks % 40 == 20) sound(player, deer.getX(), deer.getY() + 1, deer.getZ(), ModSounds.RATTLE.get(), 1.5F, 0.8F);
        if (scene.ticks < 200) return false;
        if (player.getRandom().nextInt(4) == 0) {
            deer.discard();
            HorrorCommands.strike(player);
        } else {
            deer.shatter();
        }
        return true;
    }

    /** A roar far off; the answer is closer, and the next one closer still. */
    public static boolean scream(ServerPlayer player) {
        return begin(player, Kind.SCREAM);
    }

    private static boolean tickScream(ServerPlayer player, Scene scene) {
        if (scene.ticks % 60 == 1) {
            double r = 45 - scene.ticks / 60 * 16;
            sound(player, player.getX() + Math.cos(scene.angle) * r, player.getY() + 1,
                    player.getZ() + Math.sin(scene.angle) * r, ModSounds.ROAR.get(), 4.0F, 0.8F);
        }
        return scene.ticks > 130;
    }

    /** Every door nearby swings open at once. */
    public static boolean doors(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        boolean any = false;
        for (BlockPos p : doorsAround(player, 9)) {
            BlockState state = level.getBlockState(p);
            if (state.getBlock() instanceof DoorBlock door && !state.getValue(DoorBlock.OPEN)) {
                door.setOpen(null, level, state, p, true);
                any = true;
            }
        }
        if (any) heart(player, 2.0F);
        return any;
    }

    private static boolean tickSteps(ServerPlayer player, Scene scene) {
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        if (scene.ticks == 1) scene.angle = Math.atan2(look.z, look.x); // where they were looking
        boolean turned = look.x * Math.cos(scene.angle) + look.z * Math.sin(scene.angle) < -0.3;
        if (turned) return true; // silence: nobody there
        if (scene.ticks % 9 == 0) {
            Vec3 behind = player.position().subtract(look.scale(Math.max(2.0, 8.0 - scene.ticks / 30.0)));
            BlockState ground = player.serverLevel().getBlockState(player.blockPosition().below());
            sound(player, behind.x, behind.y, behind.z, ground.getSoundType().getStepSound(), 1.0F, 0.6F);
        }
        return scene.ticks > 220;
    }

    private static boolean tickBranches(ServerPlayer player, Scene scene) {
        if (scene.ticks % 22 == 1) {
            double a = scene.angle + player.getRandom().nextDouble() * 1.2;
            double r = Math.max(4, 18 - scene.ticks / 14.0); // closer every time
            double x = player.getX() + Math.cos(a) * r, z = player.getZ() + Math.sin(a) * r;
            sound(player, x, player.getY(), z, SoundEvents.BAMBOO_BREAK, 2.0F, 0.6F);
            sound(player, x, player.getY(), z, SoundEvents.SWEET_BERRY_BUSH_BREAK, 2.0F, 0.7F);
        }
        return scene.ticks > 200;
    }

    private static boolean tickFog(ServerPlayer player, Scene scene) {
        if (scene.ticks % 110 == 60) {
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            sound(player, player.getX() + Math.cos(a) * 9, player.getEyeY(), player.getZ() + Math.sin(a) * 9,
                    ModSounds.RATTLE.get(), 1.2F, 0.8F);
        }
        return scene.ticks > 600;
    }

    private static boolean tickClaw(ServerPlayer player, Scene scene) {
        if (scene.ticks < 40) return false;
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        sound(player, player.getX() - look.x, player.getEyeY(), player.getZ() - look.z,
                SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.5F);
        if (player.getHealth() > 4) player.hurt(player.damageSources().generic(), 2.0F); // never deadly
        player.knockback(0.4, -look.x, -look.z);
        player.hurtMarked = true;
        heart(player, 1.5F);
        return true;
    }

    private static boolean tickNightmare(ServerPlayer player, Scene scene) {
        ServerLevel level = player.serverLevel();
        if (scene.ticks % 14 == 1) heart(player, 1.5F);
        if (scene.ticks == 5) {
            for (BlockPos p : doorsAround(player, 8)) {
                BlockState state = level.getBlockState(p);
                if (state.getBlock() instanceof DoorBlock door) door.setOpen(null, level, state, p, true);
            }
        }
        if (scene.ticks % 8 == 0 && scene.ticks <= 40) {
            BlockPos torch = Torches.find(level, player.blockPosition(), 10, 4, true);
            if (torch != null) Torches.snuff(level, torch);
        }
        if (scene.ticks == 45) {
            scene.deer = HorrorCommands.stand(player);
            if (scene.deer != null) sound(player, scene.deer.getX(), scene.deer.getY(), scene.deer.getZ(),
                    ModSounds.RATTLE.get(), 1.2F, 0.7F);
        }
        MonsterBase deer = scene.deer;
        if (deer == null) return scene.ticks > 100;
        if (deer.isRemoved()) return true;
        deer.lookAt(player, 30, 30);
        deer.setYBodyRot(deer.getYRot());
        deer.setYHeadRot(deer.getYRot());
        Vec3 to = deer.getEyePosition().subtract(player.getEyePosition()).normalize();
        if (player.getLookAngle().dot(to) > 0.7) scene.seen++;
        boolean close = deer.distanceTo(player) < 2.5;
        if (close || scene.seen > 50 || scene.ticks > 240) {
            if (close) { // walking up to it was a mistake
                deer.discard();
                HorrorCommands.strike(player);
            } else {
                deer.shatter();
                heart(player, 2.0F);
            }
            return true;
        }
        return false;
    }

    private static boolean tickScratch(ServerPlayer player, Scene scene) {
        if (scene.ticks % 24 == 1) {
            double a = scene.angle + scene.ticks * 0.02; // claws go slowly round the house
            sound(player, player.getX() + Math.cos(a) * 5, player.getY() + 1, player.getZ() + Math.sin(a) * 5,
                    SoundEvents.AXE_SCRAPE, 1.6F, 0.5F);
        }
        return scene.ticks > 240;
    }

    private static boolean tickGlass(ServerPlayer player, Scene scene) {
        if (scene.ticks % 14 == 1 || scene.ticks % 14 == 5) {
            BlockPos p = scene.doors.get((scene.ticks / 14) % scene.doors.size());
            sound(player, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, SoundEvents.GLASS_HIT, 1.6F, 0.5F);
        }
        return scene.ticks > 170;
    }

    /** Sleeping is not quite safe either. */
    @SubscribeEvent
    public static void sleep(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.isSleeping() && player.getSleepTimer() == 60 && Fear.stage(player) >= 3
                && player.getRandom().nextInt(4) == 0) {
            nightmare(player);
        }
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

    private static void morok(ServerPlayer player, int ticks) {
        Together.effect(player, new MobEffectInstance(HorrorMod.MOROK.get(), ticks, 0, false, false, true));
    }

    private static void dread(ServerPlayer player, int ticks) {
        Together.effect(player, new MobEffectInstance(HorrorMod.DREAD.get(), ticks, 0, false, false, true));
    }

    private static void face(MonsterBase deer, ServerPlayer player) {
        deer.lookAt(player, 30, 30);
        deer.setYBodyRot(deer.getYRot());
        deer.setYHeadRot(deer.getYRot());
    }

    private static void vanish(ServerPlayer player, MonsterBase deer) {
        player.serverLevel().sendParticles(ParticleTypes.LARGE_SMOKE, deer.getX(), deer.getY() + 1, deer.getZ(),
                25, 0.4, 0.8, 0.4, 0.01);
        deer.discard();
    }

    /** Haze: heavy steps go round inside it, closer and closer. When it lifts, there it stands. */
    public static boolean haze(ServerPlayer player) {
        if (!begin(player, Kind.HAZE)) return false;
        morok(player, 170);
        return true;
    }

    private static boolean tickHaze(ServerPlayer player, Scene scene) {
        if (scene.ticks < 140 && scene.ticks % 14 == 1) {
            double a = scene.angle + scene.ticks * 0.05, r = 11 - scene.ticks / 18.0;
            sound(player, player.getX() + Math.cos(a) * r, player.getY(), player.getZ() + Math.sin(a) * r,
                    ModSounds.STEP.get(), 1.0F, 1.0F);
        }
        if (scene.ticks == 150) scene.deer = HorrorCommands.stand(player);
        if (scene.deer != null) face(scene.deer, player);
        if (scene.ticks < 215) return false;
        if (scene.deer != null) scene.deer.shatter();
        return true;
    }

    /** Haze: it is here, and there, and there, never for longer than a blink. */
    public static boolean visions(ServerPlayer player) {
        if (!begin(player, Kind.VISIONS)) return false;
        morok(player, 180);
        return true;
    }

    private static boolean tickVisions(ServerPlayer player, Scene scene) {
        int t = scene.ticks % 40;
        if (scene.deer != null) face(scene.deer, player);
        if (t == 10 && scene.ticks < 140) { // not on the very last tick: nobody would take it away
            scene.deer = HorrorCommands.stand(player);
            if (scene.deer != null) {
                sound(player, scene.deer.getX(), scene.deer.getY() + 1, scene.deer.getZ(), ModSounds.RATTLE.get(), 1.0F, 0.8F);
            }
        }
        if (t == 32 && scene.deer != null) {
            vanish(player, scene.deer);
            scene.deer = null;
        }
        return scene.ticks >= 170;
    }

    /** Haze, bones calling from one side, and the heads of all turn there by themselves. */
    public static boolean call(ServerPlayer player) {
        if (!begin(player, Kind.CALL)) return false;
        morok(player, 130);
        return true;
    }

    private static boolean tickCall(ServerPlayer player, Scene scene) {
        double x = player.getX() + Math.cos(scene.angle) * 12, z = player.getZ() + Math.sin(scene.angle) * 12;
        double y = player.getEyeY();
        if (scene.ticks % 30 == 1) sound(player, x, y, z, ModSounds.RATTLE.get(), 1.6F, 0.6F);
        if (scene.ticks > 25 && scene.ticks < 90 && scene.ticks % 2 == 0) {
            for (ServerPlayer p : Together.near(player)) {
                Vec3 eye = p.getEyePosition(), to = new Vec3(x, y, z).subtract(eye).normalize();
                Vec3 next = p.getLookAngle().scale(0.88).add(to.scale(0.12)).normalize(); // a slow pull
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, eye.add(next.scale(8)));
            }
        }
        if (scene.ticks < 120) return false;
        sound(player, x, y, z, ModSounds.ROAR.get(), 2.0F, 0.8F);
        return true;
    }

    /** Dread: the heart runs faster and faster, and then it roars right behind. */
    public static boolean heartbeat(ServerPlayer player) {
        if (!begin(player, Kind.HEART)) return false;
        dread(player, 240);
        return true;
    }

    private static boolean tickHeart(ServerPlayer player, Scene scene) {
        if (scene.ticks % Math.max(7, 28 - scene.ticks / 10) == 0) heart(player, 2.0F);
        if (scene.ticks < 220) return false;
        Vec3 back = player.position().subtract(player.getLookAngle().multiply(2, 0, 2));
        sound(player, back.x, player.getEyeY(), back.z, ModSounds.ROAR.get(), 2.0F, 0.85F);
        if (Fear.stage(player) >= 3) HorrorCommands.strike(player);
        return true;
    }

    /** Dread that roots to the spot, while it walks up slowly, looks, and breaks apart. */
    public static boolean freeze(ServerPlayer player) {
        if (!begin(player, Kind.FREEZE)) return false;
        Scene scene = SCENES.get(player.getUUID());
        scene.deer = HorrorCommands.stand(player);
        if (scene.deer == null) {
            SCENES.remove(player.getUUID());
            return false;
        }
        dread(player, 130);
        Together.effect(player, new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 110, 5, false, false, false));
        return true;
    }

    private static boolean tickFreeze(ServerPlayer player, Scene scene) {
        MonsterBase deer = scene.deer;
        if (deer == null || deer.isRemoved()) return true;
        face(deer, player);
        Vec3 way = player.position().subtract(deer.position()).multiply(1, 0, 1);
        if (way.length() > 2.2 && scene.ticks > 20) {
            Vec3 step = way.normalize().scale(0.07);
            if (player.serverLevel().noCollision(deer, deer.getBoundingBox().move(step))) {
                deer.setPos(deer.getX() + step.x, deer.getY(), deer.getZ() + step.z);
                if (scene.ticks % 18 == 0) {
                    sound(player, deer.getX(), deer.getY(), deer.getZ(), ModSounds.STEP.get(), 1.0F, 0.9F);
                }
            }
        }
        if (scene.ticks % 20 == 0) heart(player, 1.5F);
        if (scene.ticks < 120) return false;
        deer.shatter();
        return true;
    }

    private static void sound(ServerPlayer player, double x, double y, double z, SoundEvent s, float volume, float pitch) {
        if (s == ModSounds.RATTLE.get()) s = ModSounds.BREATH.get();
        Together.sound(player, x, y, z, s, volume, pitch);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Scene scene = SCENES.get(player.getUUID());
        if (scene == null) return;
        if (!player.isAlive() || player.isSpectator()) {
            drop(player.getUUID());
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
            case STEPS -> tickSteps(player, scene);
            case BRANCHES -> tickBranches(player, scene);
            case FOG -> tickFog(player, scene);
            case CLAW -> tickClaw(player, scene);
            case NIGHTMARE -> tickNightmare(player, scene);
            case SCRATCH -> tickScratch(player, scene);
            case GLASS -> tickGlass(player, scene);
            case MIMIC -> tickMimic(player, scene);
            case STARE -> tickStare(player, scene);
            case DASH -> tickDash(player, scene);
            case BREATH -> tickBreath(player, scene);
            case KNOCKS -> tickKnocks(player, scene);
            case BLACKOUT -> tickBlackout(player, scene);
            case FLASH -> tickFlash(player, scene);
            case ORBIT -> tickOrbit(player, scene);
            case SCREAM -> tickScream(player, scene);
            case HAZE -> tickHaze(player, scene);
            case VISIONS -> tickVisions(player, scene);
            case CALL -> tickCall(player, scene);
            case HEART -> tickHeart(player, scene);
            case FREEZE -> tickFreeze(player, scene);
        };
        if (over) SCENES.remove(player.getUUID());
    }

    private static void drop(UUID player) {
        Scene scene = SCENES.remove(player);
        if (scene != null && scene.deer != null) scene.deer.discard();
    }

    @SubscribeEvent
    public static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        drop(event.getEntity().getUUID());
    }

    private static boolean tickSilence(ServerPlayer player, Scene scene) {
        if (scene.ticks < SILENCE_TICKS + 5) return false;
        var back = player.position().subtract(player.getLookAngle().multiply(2, 0, 2));
        sound(player, back.x, player.getEyeY(), back.z, ModSounds.RATTLE.get(), 1.6F, 0.85F);
        if (Fear.stage(player) >= 3) HorrorCommands.stalk(player, 5);
        else HorrorCommands.fright(player);
        return true;
    }

    private static boolean tickRoof(ServerPlayer player, Scene scene) {
        BlockPos roof = ceiling(player);
        if (roof == null) { // they came out to look: it jumps down on them
            if (scene.ticks > 30) {
                if (Fear.stage(player) >= 3) HorrorCommands.pounce(player);
                else HorrorCommands.fright(player);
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
        HorrorCommands.strike(player);
        return true;
    }
}

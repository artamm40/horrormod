package com.horrormod.fear;

import com.horrormod.command.HorrorCommands;
import com.horrormod.entity.Activity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Underground: crawlways one block high that lead from one cave or mine into another. */
public class Mines {
    /** Which parts of the world already have their crawlways. */
    private static class Dug extends SavedData {
        final Set<Long> areas = new HashSet<>();

        static Dug load(CompoundTag tag) {
            Dug d = new Dug();
            for (long a : tag.getLongArray("areas")) d.areas.add(a);
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            tag.putLongArray("areas", areas.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
    }

    public static boolean underground(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        return player.getY() < level.getSeaLevel() - 8 && !level.canSeeSky(player.blockPosition().above());
    }

    /** Stone and earth with no water or lava against it, and no chest or anything built. */
    private static boolean diggable(ServerLevel level, BlockPos p) {
        if (!Activity.natural(level.getBlockState(p))) return false;
        for (Direction d : Direction.values()) {
            if (!level.getFluidState(p.relative(d)).isEmpty()) return false;
        }
        return true;
    }

    private static boolean air(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).isAir();
    }

    private static boolean solid(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).isSolidRender(level, p);
    }

    /** The cells of a tunnel from here in one direction that comes out into open space, or null. */
    private static List<BlockPos> line(ServerLevel level, BlockPos from, Direction dir) {
        List<BlockPos> cells = new ArrayList<>();
        BlockPos p = from.relative(dir);
        for (int i = 0; i < 18; i++, p = p.relative(dir)) {
            if (!level.hasChunkAt(p)) return null;
            if (air(level, p)) return cells.size() >= 4 && (solid(level, p.below()) || solid(level, p.below(2))) ? cells : null;
            if (!diggable(level, p) || !solid(level, p.below()) || !solid(level, p.above())) return null;
            cells.add(p);
        }
        return null;
    }

    private static void carve(ServerLevel level, List<BlockPos> cells) {
        for (BlockPos p : cells) {
            BlockState state = level.getBlockState(p);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), p.getX() + 0.5, p.getY() + 0.5,
                    p.getZ() + 0.5, 4, 0.2, 0.2, 0.2, 0.01);
            level.setBlock(p, net.minecraft.world.level.block.Blocks.CAVE_AIR.defaultBlockState(), 3);
        }
    }

    /** By itself: one or two per stretch of cave, never right next to the player. With the command: straight ahead. */
    public static boolean dig(ServerPlayer player, boolean forced) {
        ServerLevel level = player.serverLevel();
        if (forced) {
            Direction dir = player.getDirection();
            BlockPos p = player.blockPosition();
            for (int i = 0; i < 4; i++, p = p.relative(dir)) {
                List<BlockPos> cells = line(level, p, dir);
                if (cells != null) {
                    carve(level, cells);
                    return true;
                }
            }
            return false;
        }
        if (!net.neoforged.neoforge.event.EventHooks.canEntityGrief(level, player)) return false;
        Dug dug = level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Dug::new, (tag, registries) -> Dug.load(tag)), "horrormod_crawlways");
        long area = BlockPos.asLong(player.getBlockX() >> 5, player.getBlockY() >> 4, player.getBlockZ() >> 5);
        if (dug.areas.contains(area)) return false;
        for (int i = 0; i < 300; i++) {
            BlockPos from = player.blockPosition().offset(player.getRandom().nextInt(33) - 16,
                    player.getRandom().nextInt(9) - 4, player.getRandom().nextInt(33) - 16);
            if (from.closerThan(player.blockPosition(), 6) || !air(level, from) || !solid(level, from.below())) continue;
            List<BlockPos> cells = line(level, from, Direction.Plane.HORIZONTAL.getRandomDirection(player.getRandom()));
            if (cells == null) continue;
            carve(level, cells);
            dug.areas.add(area);
            dug.setDirty();
            return true;
        }
        return false;
    }

    /** It crawls about on the roof of the cave, clicking. */
    public static boolean ceiling(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < 200; i++) {
            BlockPos p = player.blockPosition().offset(player.getRandom().nextInt(25) - 12,
                    player.getRandom().nextInt(7) + 2, player.getRandom().nextInt(25) - 12);
            double flat = Math.hypot(p.getX() + 0.5 - player.getX(), p.getZ() + 0.5 - player.getZ());
            if (flat < 6 || flat > 14) continue;
            // p is the air cell just under the roof, with room to fall below it
            if (!solid(level, p.above()) || !air(level, p) || !air(level, p.below()) || !air(level, p.below(2))) continue;
            if (level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(),
                    net.minecraft.world.phys.Vec3.atCenterOf(p), net.minecraft.world.level.ClipContext.Block.VISUAL,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType()
                    != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            return HorrorCommands.ceiling(player, p);
        }
        return false;
    }
}

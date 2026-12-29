package com.horrormod.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.saveddata.SavedData;

/** A wild taiga for one game: hills and hollows, mixed ground, undergrowth, stones and spruces. */
class Arena {
    private static final int FLOOR = 64;                 // the level the flat world is at
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final BlockState LEAVES = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    private static final BlockState LOG = Blocks.SPRUCE_LOG.defaultBlockState();

    private final ServerLevel level;
    private final BlockPos start;
    private final RandomSource random;
    private final long seed;
    private final boolean path; // the path is level from side to side

    private Arena(ServerLevel level, BlockPos start, RandomSource random, boolean path) {
        this.level = level;
        this.start = start;
        this.random = random;
        this.seed = start.asLong();
        this.path = path;
    }

    /** Which of the three places has already been built in this world. */
    private static class Built extends SavedData {
        int games;

        static Built load(CompoundTag tag) {
            Built built = new Built();
            built.games = tag.getInt("games");
            return built;
        }

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            tag.putInt("games", games);
            return tag;
        }
    }

    /**
     * The place for this game. It is built the first time only and then used again: building a new
     * one every time made the world slower and bigger with every game.
     */
    static Arena of(ServerLevel level, int game, int length, RandomSource random) {
        BlockPos start = new BlockPos(game * 3000, FLOOR, 0);
        Arena arena = new Arena(level, start, random, game == Trap.LIGHT_GAME);
        Built built = level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Built::new, (tag, registries) -> Built.load(tag)), "horrormod_arenas");
        if ((built.games & 1 << game) == 0) {
            if (game == Trap.HIDE_GAME) arena.hiding();
            else if (game == Trap.LIGHT_GAME) arena.path(length);
            else arena.wood();
            built.games |= 1 << game;
            built.setDirty();
        }
        return arena;
    }

    BlockPos start() {
        return start;
    }

    // ---- the shape of the land

    private double lattice(int x, int z, long salt) {
        long h = (x * 341873128712L) ^ (z * 132897987541L) ^ seed ^ salt;
        h = (h ^ (h >>> 27)) * 0x3C79AC492BA7B653L;
        return ((h >>> 33) & 0xFFFF) / 65535.0;
    }

    /** Smooth noise, 0..1. */
    private double noise(int x, int z, int size, long salt) {
        int gx = Math.floorDiv(x, size), gz = Math.floorDiv(z, size);
        double fx = Math.floorMod(x, size) / (double) size, fz = Math.floorMod(z, size) / (double) size;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = lattice(gx, gz, salt) * (1 - fx) + lattice(gx + 1, gz, salt) * fx;
        double b = lattice(gx, gz + 1, salt) * (1 - fx) + lattice(gx + 1, gz + 1, salt) * fx;
        return a * (1 - fz) + b * fz;
    }

    /** Where feet stand in this column. */
    int ground(int x, int z) {
        if (path && Math.abs(x - start.getX()) <= 3) x = start.getX();
        double h = (noise(x, z, 14, 1) - 0.5) * 7.0 + (noise(x, z, 6, 2) - 0.5) * 1.4;
        return FLOOR + (int) Math.round(Math.max(-3, Math.min(4, h)));
    }

    int ground(double x, double z) {
        return ground((int) Math.floor(x), (int) Math.floor(z));
    }

    private void set(BlockPos p, BlockState state) {
        level.setBlock(p, state, FLAGS);
    }

    private BlockState soil(int x, int z) {
        double a = noise(x, z, 7, 3) + (lattice(x, z, 4) - 0.5) * 0.3;
        if (a < 0.28) return Blocks.COARSE_DIRT.defaultBlockState();
        if (a < 0.48) return Blocks.PODZOL.defaultBlockState();
        if (a < 0.70) return Blocks.GRASS_BLOCK.defaultBlockState();
        if (a < 0.80) return Blocks.MOSS_BLOCK.defaultBlockState();
        return lattice(x, z, 5) < 0.6 ? Blocks.ROOTED_DIRT.defaultBlockState() : Blocks.PODZOL.defaultBlockState();
    }

    /** Lays the ground of one column and wipes whatever stood there. */
    private void column(int x, int z) {
        int feet = ground(x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = FLOOR - 5; y < FLOOR + 18; y++) {
            p.set(x, y, z);
            BlockState want = y >= feet ? Blocks.AIR.defaultBlockState()
                    : y == feet - 1 ? soil(x, z) : Blocks.DIRT.defaultBlockState();
            if (level.getBlockState(p) != want) set(p, want);
        }
    }

    private void tall(BlockPos p, Block plant) {
        set(p, plant.defaultBlockState());
        set(p.above(), plant.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /** Grass, ferns, mushrooms, dead bushes, moss. */
    private void plant(int x, int z) {
        BlockPos p = new BlockPos(x, ground(x, z), z);
        if (!level.getBlockState(p).isAir()) return;
        BlockState under = level.getBlockState(p.below());
        boolean green = under.is(Blocks.GRASS_BLOCK) || under.is(Blocks.PODZOL) || under.is(Blocks.MOSS_BLOCK);
        float r = random.nextFloat();
        if (green) {
            if (r < 0.14F) set(p, Blocks.FERN.defaultBlockState());
            else if (r < 0.25F) set(p, Blocks.SHORT_GRASS.defaultBlockState());
            else if (r < 0.29F) tall(p, Blocks.LARGE_FERN);
            else if (r < 0.31F) tall(p, Blocks.TALL_GRASS);
            else if (r < 0.325F) set(p, Blocks.BROWN_MUSHROOM.defaultBlockState());
            else if (r < 0.332F) set(p, Blocks.RED_MUSHROOM.defaultBlockState());
            else if (r < 0.345F) set(p, Blocks.AZALEA.defaultBlockState());
            else if (r < 0.40F) set(p, Blocks.MOSS_CARPET.defaultBlockState());
        } else if (r < 0.06F) {
            set(p, Blocks.DEAD_BUSH.defaultBlockState());
        }
    }

    private void spruce(BlockPos foot, int height) {
        for (int y = 2; y <= height + 1; y++) {
            int r = y > height - 1 ? 0 : y % 2 == 0 ? (y < height / 2 ? 3 : 2) : 1;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= r && level.getBlockState(foot.offset(dx, y, dz)).isAir()) {
                        set(foot.offset(dx, y, dz), LEAVES);
                    }
                }
            }
        }
        for (int y = 0; y < height; y++) set(foot.above(y), LOG);
    }

    private BlockPos at(int x, int z) {
        return new BlockPos(x, ground(x, z), z);
    }

    private void boulder(int x, int z) {
        BlockState stone = (random.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState();
        set(at(x, z), stone);
        set(at(x + 1, z), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        if (random.nextBoolean()) set(at(x, z + 1), stone);
        if (random.nextInt(3) == 0) set(at(x, z).above(), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
    }

    private void trunk(int x, int z, int length, int height) {
        boolean alongX = random.nextBoolean();
        for (int k = 0; k < length; k++) {
            int cx = alongX ? x + k : x, cz = alongX ? z : z + k;
            for (int y = 0; y < height; y++) set(at(cx, cz).above(y), LOG.setValue(
                    net.minecraft.world.level.block.RotatedPillarBlock.AXIS,
                    alongX ? net.minecraft.core.Direction.Axis.X : net.minecraft.core.Direction.Axis.Z));
        }
    }

    private interface Area {
        boolean free(int x, int z);
    }

    /** Ground over the whole rectangle, then trees, stones, stumps and plants where `free` allows. */
    private void wild(int x0, int z0, int x1, int z1, Area inside, Area free) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (inside.free(x, z)) column(x, z);
            }
        }
        for (int cx = x0; cx <= x1; cx += 5) {
            for (int cz = z0; cz <= z1; cz += 5) {
                int x = cx + random.nextInt(4), z = cz + random.nextInt(4);
                if (!inside.free(x, z) || !free.free(x, z)) continue;
                float r = random.nextFloat();
                if (r < 0.55F) spruce(at(x, z), 7 + random.nextInt(6));
                else if (r < 0.61F) boulder(x, z);
                else if (r < 0.65F) set(at(x, z), LOG);                       // stump
                else if (r < 0.68F) trunk(x, z, 3 + random.nextInt(3), 1);
            }
        }
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (inside.free(x, z) && (!path || Math.abs(x - start.getX()) > 1)) plant(x, z);
            }
        }
    }

    private static boolean near(int x, int z, BlockPos p, int r) {
        return (x - p.getX()) * (x - p.getX()) + (z - p.getZ()) * (z - p.getZ()) <= r * r;
    }

    private void round(int radius, Area free) {
        wild(start.getX() - radius, start.getZ() - radius, start.getX() + radius, start.getZ() + radius,
                (x, z) -> near(x, z, start, radius), free);
    }

    // ---- the three games

    /** A long trodden path through the wild wood, towards +Z. */
    private void path(int length) {
        int sx = start.getX(), sz = start.getZ();
        wild(sx - 22, sz - 10, sx + 22, sz + length + 14, (x, z) -> true, (x, z) -> Math.abs(x - sx) > 6);
        for (int z = sz - 3; z <= sz + length + 4; z++) {
            for (int x = sx - 1; x <= sx + 1; x++) set(at(x, z).below(), Blocks.DIRT_PATH.defaultBlockState());
        }
        for (int z = sz - 2; z <= sz + length + 4; z += 5) { // the wall of trees beside it
            spruce(at(sx - 5 - random.nextInt(2), z), 8 + random.nextInt(4));
            spruce(at(sx + 5 + random.nextInt(2), z + 2), 8 + random.nextInt(4));
        }
    }

    private static final int SPOTS = 8;

    /** The places where the campfire can burn, all round the start. */
    private BlockPos spot(int i) {
        double a = i * Math.PI * 2 / SPOTS;
        return start.offset((int) Math.round(Math.cos(a) * 55), 0, (int) Math.round(Math.sin(a) * 55));
    }

    private void wood() {
        round(68, (x, z) -> {
            if (near(x, z, start, 4)) return false;
            for (int i = 0; i < SPOTS; i++) {
                if (near(x, z, spot(i), 5)) return false;
            }
            return true;
        });
    }

    /** Lights a tall-smoked campfire in one of the places, puts the others out, and says where it is. */
    BlockPos campfire() {
        int chosen = random.nextInt(SPOTS);
        BlockPos fire = null;
        for (int i = 0; i < SPOTS; i++) {
            BlockPos foot = at(spot(i).getX(), spot(i).getZ());
            if (i == chosen) {
                set(foot.below(), Blocks.HAY_BLOCK.defaultBlockState()); // makes the smoke rise high
                set(foot, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
                fire = foot;
            } else if (level.getBlockState(foot).is(Blocks.CAMPFIRE)) {
                set(foot, Blocks.AIR.defaultBlockState());
                set(foot.below(), soil(foot.getX(), foot.getZ()));
            }
        }
        return fire;
    }

    /** Hiding places all around: thickets to crouch in and fallen trunks to get behind. */
    private void hiding() {
        round(40, (x, z) -> !near(x, z, start, 4));
        for (int i = 0; i < 40; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = 6 + random.nextDouble() * 24;
            int px = start.getX() + (int) (Math.cos(a) * r), pz = start.getZ() + (int) (Math.sin(a) * r);
            if (i % 3 == 0) {
                trunk(px, pz, 5, 2);
                continue;
            }
            int gap = random.nextInt(4); // a ring of leaves with one gap to slip in through
            int[][] sides = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
            BlockPos p = at(px, pz);
            for (int y = 0; y < 3; y++) set(p.above(y), Blocks.AIR.defaultBlockState());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean opening = dx == sides[gap][0] && dz == sides[gap][1];
                    if (dx == 0 && dz == 0 || opening) continue;
                    for (int y = -1; y <= 1; y++) set(p.offset(dx, y, dz), LEAVES);
                }
            }
            set(p.above(2), LEAVES);
        }
    }
}

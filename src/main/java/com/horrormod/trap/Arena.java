package com.horrormod.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Shapes the ground for the games. */
class Arena {
    private static final BlockState LEAVES = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    private static final BlockState LOG = Blocks.SPRUCE_LOG.defaultBlockState();

    private static void set(ServerLevel level, BlockPos p, BlockState state) {
        level.setBlock(p, state, Block.UPDATE_CLIENTS);
    }

    private static void clear(ServerLevel level, BlockPos p, int height) {
        for (int y = 0; y < height; y++) {
            if (!level.getBlockState(p.above(y)).isAir()) set(level, p.above(y), Blocks.AIR.defaultBlockState());
        }
    }

    private static void spruce(ServerLevel level, BlockPos foot, int height) {
        for (int y = 2; y <= height + 1; y++) {
            int r = y > height - 1 ? 0 : y % 2 == 0 ? 2 : 1;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= r && level.getBlockState(foot.offset(dx, y, dz)).isAir()) {
                        set(level, foot.offset(dx, y, dz), LEAVES);
                    }
                }
            }
        }
        for (int y = 0; y < height; y++) set(level, foot.above(y), LOG);
    }

    /** A straight path through the trees, towards +Z. */
    static void path(ServerLevel level, BlockPos start, int length) {
        for (int z = -3; z <= length + 5; z++) {
            for (int x = -3; x <= 3; x++) {
                clear(level, start.offset(x, 0, z), 16);
                if (Math.abs(x) <= 1) set(level, start.offset(x, -1, z), Blocks.DIRT_PATH.defaultBlockState());
            }
        }
        for (int z = -2; z <= length + 4; z += 4) {
            spruce(level, start.offset(-5, 0, z), 7);
            spruce(level, start.offset(5, 0, z + 2), 7);
        }
    }

    /** A tall-smoked campfire in a small clearing; a clear spot to begin from. */
    static void campfire(ServerLevel level, BlockPos start, BlockPos fire) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                clear(level, start.offset(x, 0, z), 12);
                clear(level, fire.offset(x, 0, z), 32);
            }
        }
        set(level, fire.below(), Blocks.HAY_BLOCK.defaultBlockState()); // makes the smoke rise high
        set(level, fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
    }

    /** Hiding places all around: thickets to crouch in and fallen trunks to get behind. */
    static void hiding(ServerLevel level, BlockPos start, RandomSource random) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) clear(level, start.offset(x, 0, z), 12);
        }
        for (int i = 0; i < 46; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = 6 + random.nextDouble() * 24;
            BlockPos p = start.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r));
            if (i % 3 == 0) { // fallen trunk, two high
                boolean alongX = random.nextBoolean();
                for (int k = -2; k <= 2; k++) {
                    for (int y = 0; y < 2; y++) set(level, p.offset(alongX ? k : 0, y, alongX ? 0 : k), LOG);
                }
            } else {          // a ring of leaves with one gap to slip in through
                int gap = random.nextInt(4);
                int[][] sides = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
                clear(level, p, 3);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        boolean opening = dx == sides[gap][0] && dz == sides[gap][1];
                        if (dx == 0 && dz == 0 || opening) continue;
                        set(level, p.offset(dx, 0, dz), LEAVES);
                        set(level, p.offset(dx, 1, dz), LEAVES);
                    }
                }
                set(level, p.above(2), LEAVES);
            }
        }
    }
}

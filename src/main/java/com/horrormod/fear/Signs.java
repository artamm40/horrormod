package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.block.CarcassBlock;
import com.horrormod.block.ScarredLogBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Leaves marks on real trees only, where the player is not looking. */
public class Signs {
    public static boolean place(ServerPlayer player, boolean forceView) {
        ServerLevel level = player.serverLevel();
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return false;
        RandomSource random = player.getRandom();
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        for (int attempt = 0; attempt < 600; attempt++) {
            BlockPos p = player.blockPosition().offset(random.nextInt(49) - 24, random.nextInt(9) - 4,
                    random.nextInt(49) - 24);
            Vec3 to = Vec3.atCenterOf(p).subtract(player.position()).multiply(1, 0, 1);
            if (to.length() < 8) continue;
            double dot = to.normalize().dot(look);
            if (forceView ? dot < 0.7 : dot > 0.3) continue; // commands put it in front, the story behind
            // the foot of a trunk: ground below, more trunk above, wild leaves over it
            if (!level.getBlockState(p).is(BlockTags.LOGS) || level.getBlockState(p.below()).is(BlockTags.LOGS)) continue;
            ScarredLogBlock.Wood wood = wood(level.getBlockState(p.above()).getBlock());
            if (wood == null || !level.getBlockState(p.above(2)).is(BlockTags.LOGS) || !wildTree(level, p)) continue;

            level.setBlockAndUpdate(p.above(), HorrorMod.SCARRED_LOG.get().defaultBlockState()
                    .setValue(ScarredLogBlock.WOOD, wood));
            if (random.nextBoolean()) nail(level, p.above(), player, random);
            return true;
        }
        return false;
    }

    /** Nails a carcass to the side of the trunk that faces the player. */
    private static void nail(ServerLevel level, BlockPos trunk, ServerPlayer player, RandomSource random) {
        Direction side = Direction.getNearest(player.getX() - trunk.getX() - 0.5, 0,
                player.getZ() - trunk.getZ() - 0.5);
        BlockPos spot = trunk.relative(side);
        if (!level.getBlockState(spot).isAir()) return;
        level.setBlockAndUpdate(spot, HorrorMod.CARCASS.get().defaultBlockState()
                .setValue(CarcassBlock.FACING, side)
                .setValue(CarcassBlock.KIND, CarcassBlock.Kind.values()[random.nextInt(3)]));
    }

    private static ScarredLogBlock.Wood wood(Block log) {
        if (log == Blocks.OAK_LOG) return ScarredLogBlock.Wood.OAK;
        if (log == Blocks.SPRUCE_LOG) return ScarredLogBlock.Wood.SPRUCE;
        if (log == Blocks.BIRCH_LOG) return ScarredLogBlock.Wood.BIRCH;
        if (log == Blocks.DARK_OAK_LOG) return ScarredLogBlock.Wood.DARK_OAK;
        return null; // already scarred, or a kind we have no model for
    }

    /** Leaves that grew by themselves mean this is not somebody's house. */
    private static boolean wildTree(ServerLevel level, BlockPos foot) {
        for (BlockPos p : BlockPos.betweenClosed(foot.offset(-1, 3, -1), foot.offset(1, 9, 1))) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT)) return true;
        }
        return false;
    }
}

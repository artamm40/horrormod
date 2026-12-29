package com.horrormod.entity;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

/** Which blocks are safe to break. */
public class Activity {
    /** Blocks the world makes by itself. */
    public static boolean natural(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)
                || s.is(Tags.Blocks.ORES) || s.is(Blocks.GRAVEL);
    }

    /** Cheap enough that losing one does no harm. */
    public static boolean cheap(BlockState s) {
        return s.is(BlockTags.PLANKS) || s.is(BlockTags.LOGS) || s.is(BlockTags.DIRT) || s.is(Blocks.COBBLESTONE)
                || s.is(Blocks.COBBLED_DEEPSLATE) || s.is(Blocks.STONE);
    }
}

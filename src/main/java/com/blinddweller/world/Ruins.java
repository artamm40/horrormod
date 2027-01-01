package com.blinddweller.world;

import com.blinddweller.BlindDweller;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.concurrent.atomic.AtomicInteger;

/** What was left behind in the caves by those who were loud: camps, shafts, hiding places, its own lair. */
public final class Ruins extends Feature<NoneFeatureConfiguration> {
    public static final String[] KINDS = {"camp", "shaft", "shelter", "lair"};
    /** How many the world has made since it started. */
    public static final AtomicInteger MADE = new AtomicInteger();
    public static final AtomicInteger TRIES = new AtomicInteger(), CAVES = new AtomicInteger(), SKY = new AtomicInteger();
    private static final int R = 4;

    public Ruins(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos at = context.origin();
        boolean air = level.getBlockState(at).isAir(), floor = level.getBlockState(at.below()).getMaterial().isSolid();
        int sky = level.getBrightness(LightLayer.SKY, at);
        TRIES.incrementAndGet();
        if (air && floor) {
            CAVES.incrementAndGet();
            if (sky > 0) SKY.incrementAndGet();
        }
        if (!fits(level, at)) return false;
        build(level, at, KINDS[context.random().nextInt(KINDS.length)], context.random());
        MADE.incrementAndGet();
        return true;
    }

    /** A cave floor, deep and dry, with nothing already built there. */
    private static boolean fits(WorldGenLevel level, BlockPos at) {
        if (!level.getBlockState(at).isAir() || !level.getBlockState(at.below()).getMaterial().isSolid()) return false;
        if (level.getBrightness(LightLayer.SKY, at) > 0 || at.getY() > level.getSeaLevel() - 10) return false;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-R - 1, -2, -R - 1), at.offset(R + 1, 5, R + 1))) {
            BlockState s = level.getBlockState(p);
            if (!s.getFluidState().isEmpty() || s.hasBlockEntity() || s.is(BlockTags.FEATURES_CANNOT_REPLACE)
                    || s.is(BlockTags.PLANKS) || s.is(BlockTags.RAILS)) return false;
        }
        return true;
    }

    /** Hollows out a small chamber with its floor under {@code at}, and furnishes it. */
    public static void build(WorldGenLevel level, BlockPos at, String kind, RandomSource r) {
        for (int x = -R; x <= R; x++) {
            for (int z = -R; z <= R; z++) {
                int round = x * x + z * z;
                if (round > R * R + 4) continue;
                int top = round > 9 ? 2 : 3;
                for (int y = 0; y <= top; y++) set(level, at.offset(x, y, z), Blocks.CAVE_AIR);
                set(level, at.offset(x, -1, z), pick(r, Blocks.STONE, Blocks.STONE, Blocks.MOSSY_COBBLESTONE, Blocks.GRAVEL, Blocks.MOSS_BLOCK));
            }
        }
        switch (kind) {
            case "camp" -> camp(level, at, r);
            case "shaft" -> shaft(level, at, r);
            case "shelter" -> shelter(level, at, r);
            default -> lair(level, at, r);
        }
    }

    private static void camp(WorldGenLevel level, BlockPos at, RandomSource r) {
        level.setBlock(at, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false), 2);
        chest(level, at.offset(-3, 0, 0), Direction.EAST, "camp", r);
        set(level, at.offset(-3, 0, 1), Blocks.CRAFTING_TABLE);
        set(level, at.offset(-3, 0, -1), Blocks.BARREL);
        set(level, at.offset(2, 0, 2), Blocks.OAK_LOG);
        set(level, at.offset(2, 0, -2), Blocks.OAK_LOG);
        set(level, at.offset(3, 0, 1), Blocks.COBWEB);
        sign(level, at.offset(0, 0, 3), Direction.NORTH, "blinddweller.ruin.camp");
    }

    private static void shaft(WorldGenLevel level, BlockPos at, RandomSource r) {
        for (int x = -2; x <= 2; x += 4) {
            for (int z = -2; z <= 2; z++) {
                if (Math.abs(z) == 2) {
                    for (int y = 0; y < 3; y++) set(level, at.offset(x, y, z), Blocks.OAK_FENCE);
                }
                if (r.nextFloat() < 0.8F) set(level, at.offset(x, 3, z), Blocks.OAK_PLANKS);
            }
        }
        for (int z = -3; z <= 3; z++) {
            if (r.nextFloat() < 0.75F) set(level, at.offset(0, 0, z), Blocks.RAIL);
        }
        // where the roof came down
        for (int i = 0; i < 14; i++) set(level, at.offset(r.nextInt(5) - 2, r.nextInt(2), 3), Blocks.GRAVEL);
        for (int x = -2; x <= 2; x++) set(level, at.offset(x, 0, 3), pick(r, Blocks.GRAVEL, Blocks.COBBLESTONE));
        chest(level, at.offset(3, 0, -1), Direction.WEST, "shaft", r);
        sign(level, at.offset(1, 0, -3), Direction.SOUTH, "blinddweller.ruin.shaft");
    }

    /** Walls and floor of wool: here steps make less noise. */
    private static void shelter(WorldGenLevel level, BlockPos at, RandomSource r) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                set(level, at.offset(x, -1, z), pick(r, Blocks.GRAY_WOOL, Blocks.GRAY_WOOL, Blocks.BROWN_WOOL));
                set(level, at.offset(x, 3, z), Blocks.SPRUCE_PLANKS);
                boolean wall = Math.abs(x) == 2 || Math.abs(z) == 2;
                boolean door = x == 0 && z == 2;
                for (int y = 0; y < 3; y++) {
                    if (wall && !(door && y < 2)) set(level, at.offset(x, y, z), pick(r, Blocks.GRAY_WOOL, Blocks.BROWN_WOOL, Blocks.SPRUCE_PLANKS));
                }
            }
        }
        chest(level, at.offset(-1, 0, -1), Direction.SOUTH, "shelter", r);
        set(level, at.offset(1, 0, -1), Blocks.COBWEB);
        sign(level, at.offset(1, 0, 0), Direction.SOUTH, "blinddweller.ruin.shelter");
    }

    private static void lair(WorldGenLevel level, BlockPos at, RandomSource r) {
        for (int i = 0; i < 26; i++) {
            BlockPos p = at.offset(r.nextInt(7) - 3, 0, r.nextInt(7) - 3);
            if (!level.getBlockState(p).isAir()) continue;
            float what = r.nextFloat();
            if (what < 0.3F) set(level, p, Blocks.BONE_BLOCK);
            else if (what < 0.5F) level.setBlock(p, Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, r.nextInt(16)), 2);
            else if (what < 0.75F) set(level, p, Blocks.COBWEB);
            else set(level, p, Blocks.MOSS_CARPET);
        }
        for (int i = 0; i < 10; i++) set(level, at.offset(r.nextInt(7) - 3, 3, r.nextInt(7) - 3), Blocks.COBWEB);
        chest(level, at.offset(0, 0, -3), Direction.SOUTH, "lair", r);
    }

    private static Block pick(RandomSource r, Block... from) {
        return from[r.nextInt(from.length)];
    }

    private static void set(WorldGenLevel level, BlockPos p, Block block) {
        level.setBlock(p, block.defaultBlockState(), 2);
    }

    private static void chest(WorldGenLevel level, BlockPos p, Direction facing, String loot, RandomSource r) {
        level.setBlock(p, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2);
        RandomizableContainerBlockEntity.setLootTable(level, r, p, new ResourceLocation(BlindDweller.ID, "chests/" + loot));
    }

    /** Written by loading it, as a saved sign would be: there is no live world yet while the caves are made. */
    private static void sign(WorldGenLevel level, BlockPos p, Direction facing, String key) {
        level.setBlock(p, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION,
                (int) (facing.toYRot() / 22.5F)), 2);
        BlockEntity found = level.getBlockEntity(p);
        if (!(found instanceof SignBlockEntity)) return;
        SignBlockEntity sign = (SignBlockEntity) found;
        CompoundTag tag = sign.saveWithoutMetadata();
        tag.putString("Text2", Component.Serializer.toJson(Component.translatable(key + ".1")));
        tag.putString("Text3", Component.Serializer.toJson(Component.translatable(key + ".2")));
        tag.putString("Color", DyeColor.RED.getName());
        tag.putBoolean("GlowingText", true);
        sign.load(tag);
    }
}

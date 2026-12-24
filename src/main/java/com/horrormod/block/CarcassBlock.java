package com.horrormod.block;

import com.horrormod.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A dead animal nailed to a trunk. FACING points away from the trunk. */
public class CarcassBlock extends HorizontalDirectionalBlock {
    public enum Kind implements StringRepresentable {
        RABBIT, FOX, FAWN;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);

    public CarcassBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, Kind.FOX));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, KIND);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (face.getAxis().isVertical()) return null;
        BlockState state = defaultBlockState().setValue(FACING, face)
                .setValue(KIND, Kind.values()[context.getLevel().random.nextInt(3)]);
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos trunk = pos.relative(facing.getOpposite());
        return level.getBlockState(trunk).isFaceSturdy(level, trunk, facing);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction from, BlockState other, LevelAccessor level,
                                  BlockPos pos, BlockPos otherPos) {
        return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> Block.box(4, 0, 0, 12, 16, 5);
            case WEST -> Block.box(11, 0, 4, 16, 16, 12);
            case EAST -> Block.box(0, 0, 4, 5, 16, 12);
            default -> Block.box(4, 0, 11, 12, 16, 16);
        };
    }

    /** Client side: now and then a faint squeak when somebody stands close. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(8) == 0 && level.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 7, false) != null) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    ModSounds.SQUEAK.get(), SoundSource.AMBIENT, 0.5F, 1.0F, false);
        }
    }
}

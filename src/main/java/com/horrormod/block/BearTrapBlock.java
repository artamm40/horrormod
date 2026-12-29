package com.horrormod.block;


import com.horrormod.HorrorMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.WeakHashMap;

/** Iron jaws. Holds the wendigo for five seconds; bites a careless player too. Right click sets it again. */
public class BearTrapBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty ARMED = BooleanProperty.create("armed");

    /** How far it has been pried open again. */
    public static final IntegerProperty WIND = IntegerProperty.create("wind", 0, 2);
    private static final int OPENING = 60;

    private record Pry(BlockPos pos, long at, int ticks) {
    }

    private final Map<Player, Pry> client = new WeakHashMap<>(), server = new WeakHashMap<>();

    public BearTrapBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ARMED, true).setValue(WIND, 0));
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(BearTrapBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ARMED, WIND);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Block.box(1, 0, 1, 15, 3, 15);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level,
                                  BlockPos pos, BlockPos otherPos) {
        return canSurvive(state, level, pos) ? state : Blocks.AIR.defaultBlockState();
    }

    public static void snap(Level level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state.setValue(ARMED, false).setValue(WIND, 0), 3);
        level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7F, 1.8F);
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || !state.getValue(ARMED) || !(entity instanceof LivingEntity living)) return;
        if (entity instanceof com.horrormod.entity.MonsterBase) return; // it has its own way of being caught
        if (entity instanceof Player p && (p.isCreative() || p.isSpectator())) return;
        snap(level, pos, state);
        living.hurt(level.damageSources().generic(), 4.0F);
    }

    /** Held for three seconds: the game calls this every few ticks while the button is down. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                              Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult done = use(state, level, pos, player, hand, hit);
        return done == InteractionResult.PASS ? net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                : net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                 BlockHitResult hit) {
        if (state.getValue(ARMED)) return InteractionResult.PASS;
        Map<Player, Pry> prying = level.isClientSide ? client : server;
        Pry old = prying.get(player);
        long now = level.getGameTime();
        boolean goingOn = old != null && old.pos().equals(pos) && now - old.at() <= 8;
        int ticks = goingOn ? old.ticks() + (int) (now - old.at()) : 0;
        prying.put(player, new Pry(pos.immutable(), now, ticks));
        if (level.isClientSide) {
            com.horrormod.client.SlowPlaceAnim.winding(ticks / (float) OPENING);
            return InteractionResult.SUCCESS;
        }
        if (ticks >= OPENING) {
            prying.remove(player);
            level.setBlock(pos, state.setValue(ARMED, true).setValue(WIND, 0), 3);
            level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.0F, 0.8F);
        } else {
            int stage = ticks * 3 / OPENING;
            if (stage != state.getValue(WIND) || !goingOn) {
                level.setBlock(pos, state.setValue(WIND, stage), 3);
                level.playSound(null, pos, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 1.0F, 0.6F + stage * 0.15F);
            }
            level.scheduleTick(pos, this, 10);
        }
        return InteractionResult.SUCCESS;
    }

    /** Let go half way and the jaws close again. */
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(ARMED)) return;
        for (Pry pry : server.values()) {
            if (pry.pos().equals(pos) && level.getGameTime() - pry.at() <= 8) {
                level.scheduleTick(pos, this, 10);
                return;
            }
        }
        if (state.getValue(WIND) > 0) {
            level.setBlock(pos, state.setValue(WIND, 0), 3);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.3F, 2.0F);
        }
    }
}

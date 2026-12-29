package com.horrormod.block;

import com.horrormod.compat.Nbt;
import net.minecraft.world.entity.LivingEntity;

import com.horrormod.HorrorMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/**
 * Torches last five minutes. A placed torch goes through ten stages of half a minute, growing dimmer.
 * In the hand the item keeps its wear in the "Burn" tag (the same ten steps). They do not stack.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID)
public class Torches {
    public static final int BURNT = 10;
    public static final int STAGE_TICKS = 600;
    public static final int HAND_STEPS = 10;
    private static final int HAND_STEP_TICKS = 600;
    private static final int[] LIGHT = {14, 14, 13, 13, 11, 11, 10, 10, 9, 9, 0};

    public static final IntegerProperty BURN = IntegerProperty.create("burn", 0, BURNT);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public static boolean isOurs(BlockState state) {
        return state.getBlock() instanceof BurningTorchBlock || state.getBlock() instanceof BurningWallTorchBlock;
    }

    public static boolean burning(BlockState state) {
        return state.getValue(LIT) && state.getValue(BURN) < BURNT;
    }

    public static int light(BlockState state) {
        return burning(state) ? LIGHT[state.getValue(BURN)] : 0;
    }

    static void burnDown(Block block, BlockState state, ServerLevel level, BlockPos pos) {
        if (!burning(state)) return; // a snuffed torch keeps what is left of it
        int next = state.getValue(BURN) + 1;
        level.setBlock(pos, state.setValue(BURN, next), 3);
        if (next < BURNT) level.scheduleTick(pos, block, STAGE_TICKS);
        else level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.6F);
    }

    /** Puts a torch out, with a hiss and smoke. */
    public static void snuff(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!isOurs(state) || !burning(state)) return;
        level.setBlock(pos, state.setValue(LIT, false), 3);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.8F, 1.0F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                8, 0.1, 0.15, 0.1, 0.01);
    }

    /** The nearest (or the farthest) burning torch around a spot, or null. */
    public static BlockPos find(ServerLevel level, BlockPos around, int radius, int height, boolean farthest) {
        BlockPos best = null;
        double bestDistance = farthest ? -1 : Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(around.offset(-radius, -height, -radius),
                around.offset(radius, height, radius))) {
            BlockState state = level.getBlockState(p);
            if (!isOurs(state) || !burning(state)) continue;
            double d = p.distSqr(around);
            if (farthest ? d > bestDistance : d < bestDistance) {
                bestDistance = d;
                best = p.immutable();
            }
        }
        return best;
    }

    /** Flint or flint and steel relights a snuffed torch; coal renews a worn one; an empty hand shows what is left. */
    static InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack held = player.getMainHandItem();
        int burn = state.getValue(BURN);
        boolean coal = (held.is(Items.COAL) || held.is(Items.CHARCOAL)) && burn > 0;
        boolean flint = (held.is(Items.FLINT_AND_STEEL) || held.is(Items.FLINT))
                && !state.getValue(LIT) && burn < BURNT;
        if (!coal && !flint && !held.isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (coal) {
            if (!player.isCreative()) held.shrink(1);
            level.setBlock(pos, state.setValue(BURN, 0).setValue(LIT, true), 3);
            level.scheduleTick(pos, state.getBlock(), STAGE_TICKS);
        } else if (flint) {
            if (!player.isCreative()) {
                if (held.is(Items.FLINT)) held.shrink(1);
                else held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            }
            level.setBlock(pos, state.setValue(LIT, true), 3);
            level.scheduleTick(pos, state.getBlock(), STAGE_TICKS);
        } else {
            player.displayClientMessage(Component.translatable("message.horrormod.torch",
                    (BURNT - burn) * 100 / BURNT), true); // a snuffed one needs flint
            return InteractionResult.SUCCESS;
        }
        level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    static ItemStack drop(BlockState state) {
        int burn = state.getValue(BURN) + 1; // having stood at all costs a step: it never comes back new
        if (burn >= HAND_STEPS) return new ItemStack(Items.STICK);
        ItemStack torch = new ItemStack(Items.TORCH);
        Nbt.edit(torch, t -> t.putInt("Burn", burn));
        return torch;
    }

    /** An ordinary torch placed by hand or by a mob becomes a burning one, as worn as it was. */
    @SubscribeEvent
    public static void placed(BlockEvent.EntityPlaceEvent event) {
        BlockState state = event.getPlacedBlock();
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockState ours;
        if (state.is(Blocks.TORCH)) ours = HorrorMod.TORCH.get().defaultBlockState();
        else if (state.is(Blocks.WALL_TORCH)) ours = HorrorMod.WALL_TORCH.get().defaultBlockState()
                .setValue(WallTorchBlock.FACING, state.getValue(WallTorchBlock.FACING));
        else return;
        if (event.getEntity() instanceof ServerPlayer player) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack held = player.getItemInHand(hand);
                if (!held.is(Items.TORCH)) continue;
                int burn = Nbt.of(held).getInt("Burn");
                ours = ours.setValue(BURN, Math.min(burn, BURNT - 1));
                break;
            }
        }
        level.setBlock(event.getPos(), ours, 3);
    }

    /** Torches that arrived as a pile are laid out one to a slot. */
    private static void unstack(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(Items.TORCH)) continue;
            while (stack.getCount() > 1) {
                ItemStack one = stack.split(1);
                int free = inventory.getFreeSlot();
                if (free >= 0) inventory.setItem(free, one);
                else player.drop(one, false);
            }
        }
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var data = player.getPersistentData();
        if (!player.isCreative() && player.tickCount % 10 == 0) unstack(player);
        if (player.isCreative() || player.isSpectator()) return;
        ItemStack torch = player.getMainHandItem().is(Items.TORCH) ? player.getMainHandItem() : player.getOffhandItem();
        if (!torch.is(Items.TORCH)) return;
        int ticks = data.getInt("HorrorTorchTicks") + 1;
        if (ticks >= HAND_STEP_TICKS) {
            ticks = 0;
            int burn = Nbt.of(torch).getInt("Burn") + 1;
            if (burn >= HAND_STEPS) {
                Nbt.edit(torch, t -> t.remove("Burn"));
                torch.shrink(1);
                player.level().playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                        SoundSource.PLAYERS, 0.5F, 1.6F);
            } else {
                Nbt.edit(torch, t -> t.putInt("Burn", burn));
            }
        }
        data.putInt("HorrorTorchTicks", ticks);
    }
}

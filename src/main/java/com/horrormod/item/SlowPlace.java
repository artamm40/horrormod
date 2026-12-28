package com.horrormod.item;

import com.horrormod.client.SlowPlaceAnim;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Salt and the trap are not slapped down: the button is held while it is poured or set. */
public class SlowPlace extends ItemNameBlockItem {
    private final Map<Player, BlockHitResult> client = new WeakHashMap<>(), server = new WeakHashMap<>();
    private final int ticks;
    private final boolean pours;

    public SlowPlace(Block block, Properties properties, int ticks, boolean pours) {
        super(block, properties);
        this.ticks = ticks;
        this.pours = pours;
    }

    public boolean pours() {
        return pours;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return super.useOn(context);
        if (com.horrormod.fear.Changeling.isProof(context.getItemInHand())) return InteractionResult.FAIL;
        BlockPlaceContext place = new BlockPlaceContext(context);
        BlockState state = getBlock().getStateForPlacement(place);
        if (!place.canPlace() || state == null || !state.canSurvive(context.getLevel(), place.getClickedPos())) {
            return InteractionResult.FAIL;
        }
        (context.getLevel().isClientSide ? client : server).put(player, new BlockHitResult(context.getClickLocation(),
                context.getClickedFace(), context.getClickedPos(), context.isInside()));
        player.startUsingItem(context.getHand());
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return ticks;
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (!(level instanceof ServerLevel world) || !(who instanceof Player player)) return;
        BlockHitResult hit = server.get(player);
        if (hit == null || hit.getLocation().distanceToSqr(player.getEyePosition()) > 30) {
            player.stopUsingItem();
            return;
        }
        if (left % 5 != 0) return;
        BlockPos at = hit.getBlockPos().relative(hit.getDirection());
        int amount = 3 + (ticks - left) / 5;
        world.sendParticles(pours ? new BlockParticleOption(ParticleTypes.FALLING_DUST,
                        net.minecraft.world.level.block.Blocks.WHITE_CONCRETE_POWDER.defaultBlockState())
                        : ParticleTypes.CRIT, at.getX() + 0.5, at.getY() + (pours ? 0.5 : 0.15), at.getZ() + 0.5,
                amount, 0.25, 0.05, 0.25, 0.01);
        SoundEvent sound = pours ? net.minecraft.sounds.SoundEvents.SAND_PLACE : net.minecraft.sounds.SoundEvents.CHAIN_STEP;
        world.playSound(null, at, sound, SoundSource.PLAYERS, 0.7F, pours ? 1.5F : 0.7F);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (!level.isClientSide && who instanceof Player player) {
            BlockHitResult hit = server.remove(player);
            if (hit != null) {
                BlockPlaceContext place = new BlockPlaceContext(player, player.getUsedItemHand(), stack, hit);
                if (place(place).consumesAction()) {
                    level.playSound(null, place.getClickedPos(), getBlock().defaultBlockState().getSoundType().getPlaceSound(),
                            SoundSource.BLOCKS, 1.0F, 0.9F);
                }
            }
        }
        return stack;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(SlowPlaceAnim.INSTANCE);
    }
}

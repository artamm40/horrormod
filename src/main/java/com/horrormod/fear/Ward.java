package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.block.SaltBlock;
import com.horrormod.block.WardTotemBlock;
import com.horrormod.entity.MonsterBase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Everything that keeps the wendigo off: salt, the ward post, the bone amulet. */
@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID)
public class Ward {
    private static final int RING = 8;

    /** Salt in this column, at this height or a little below (so that a jump does not clear it). */
    public static BlockPos salt(Level level, double x, double y, double z) {
        BlockPos p = BlockPos.containing(x, y + 0.1, z);
        for (int down = 0; down <= 2; down++) {
            BlockPos at = p.below(down);
            if (level.getBlockState(at).getBlock() instanceof SaltBlock) return at;
        }
        return null;
    }

    /** Salt under a body of this half width standing there. */
    public static BlockPos saltUnder(Level level, Vec3 at, double half) {
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                BlockPos found = salt(level, at.x + i * half, at.y, at.z + j * half);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Is there salt anywhere on the straight line between the two? */
    public static boolean saltBetween(Level level, Vec3 a, Vec3 b) {
        int steps = (int) Math.ceil(a.distanceTo(b) * 4) + 1;
        for (int i = 0; i <= steps; i++) {
            Vec3 p = a.lerp(b, i / (double) steps);
            if (salt(level, p.x, p.y, p.z) != null) return true;
        }
        return false;
    }

    /** A closed ring of salt around this spot: no way out on foot without stepping over it. */
    public static boolean ringed(Level level, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(from);
        seen.add(from);
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = at.relative(side);
                if (!seen.add(next) || salt(level, next.getX() + 0.5, next.getY() + 1, next.getZ() + 0.5) != null) continue;
                if (Math.abs(next.getX() - from.getX()) > RING || Math.abs(next.getZ() - from.getZ()) > RING) return false;
                queue.add(next);
            }
        }
        return true;
    }

    /** The nearest burning ward post within its reach of this spot, or null. */
    public static BlockPos totem(Level level, BlockPos around) {
        int r = WardTotemBlock.RADIUS;
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(around.offset(-r, -3, -r), around.offset(r, 3, r))) {
            BlockState state = level.getBlockState(p);
            if (!(state.getBlock() instanceof WardTotemBlock) || state.getValue(WardTotemBlock.FUEL) == 0) continue;
            double dx = p.getX() - around.getX(), dz = p.getZ() - around.getZ();
            if (dx * dx + dz * dz <= r * r && (best == null || p.distSqr(around) < best.distSqr(around))) {
                best = p.immutable();
            }
        }
        return best;
    }

    /** Somewhere it must not appear right beside the player. */
    public static boolean guarded(ServerPlayer player) {
        return totem(player.level(), player.blockPosition()) != null || ringed(player.level(), player.blockPosition());
    }

    @SubscribeEvent
    public static void attacked(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getSource().getEntity() instanceof MonsterBase wendigo) || wendigo.scripted()) return;
        Level level = player.level();
        if (totem(level, player.blockPosition()) != null || !wendigo.reaching() && saltBetween(level, wendigo.position(), player.position())) {
            event.setCanceled(true);
            return;
        }
        ItemStack amulet = player.getItemInHand(InteractionHand.OFF_HAND);
        if (amulet.is(HorrorMod.AMULET.get()) && !player.getCooldowns().isOnCooldown(HorrorMod.AMULET.get())) {
            event.setCanceled(true);
            player.getCooldowns().addCooldown(HorrorMod.AMULET.get(), 6000); // a second one waits five minutes
            amulet.shrink(1);
            player.displayClientMessage(Component.translatable("message.horrormod.amulet"), true);
            level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.6F, 0.6F);
            wendigo.shatter();
        }
    }
}

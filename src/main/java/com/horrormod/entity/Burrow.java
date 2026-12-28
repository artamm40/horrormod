package com.horrormod.entity;

import com.horrormod.block.WardTotemBlock;
import com.horrormod.fear.Ward;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Creeping to somebody under cover: a way one block high that uses every hole there is and digs the rest,
 * under the floor rather than through the walls.
 */
class Burrow {
    private static final double SPEED = 0.09;
    private static final float TOO_HARD = 3.5F;

    private final MonsterBase it;
    private List<BlockPos> path;
    private BlockPos digging;
    private int step, digTicks, rest, ticks;
    private boolean deep; // in a mine: straight through the rock to them

    Burrow(MonsterBase it) {
        this.it = it;
    }

    boolean active() {
        return path != null;
    }

    private Level level() {
        return it.level();
    }

    boolean start(ServerPlayer player) {
        if (active() || it.tickCount < rest || !net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level(), it)) {
            return false;
        }
        BlockPos goal = player.blockPosition();
        if (goal.getY() > it.getY() + 2.5 || it.distanceTo(player) > 24
                || level().canSeeSky(BlockPos.containing(player.getEyePosition()))) return false;
        // salt and the ward post hold below ground too
        if (Ward.ringed(level(), goal) || Ward.totem(level(), goal) != null) return false;
        rest = it.tickCount + 100; // a search is costly, found or not
        path = route(it.blockPosition(), goal);
        if (path == null) return false;
        step = 0;
        ticks = 0;
        it.getNavigation().stop();
        it.stopClimbing();
        it.setNoGravity(true);
        it.setPose(Pose.SWIMMING);
        it.play("crawl", 0);
        return true;
    }

    /** From a pocket in the rock, through it, however long the way. */
    boolean startDeep(ServerPlayer player) {
        deep = true;
        rest = 0;
        if (start(player)) return true;
        deep = false;
        return false;
    }

    void stop() {
        if (path == null) return;
        if (digging != null) level().destroyBlockProgress(it.getId(), digging, -1);
        digging = null;
        path = null;
        deep = false;
        rest = it.tickCount + 160;
        it.setNoGravity(false);
        it.play("", 0);
        it.standUp();
    }

    void tick(ServerPlayer player) {
        if (path == null) return;
        if (player == null || !player.isAlive() || player.level() != level() || it.distanceTo(player) > 40
                || ++ticks > 900) {
            stop();
            return;
        }
        it.setDeltaMovement(Vec3.ZERO);
        it.fallDistance = 0;
        it.setPose(Pose.SWIMMING);
        BlockPos next = path.get(step);
        if (!open(next)) {
            dig(next);
            return;
        }
        Vec3 to = Vec3.atBottomCenterOf(next), by = to.subtract(it.position());
        if (by.horizontalDistanceSqr() > 0.001) {
            float yaw = (float) Math.toDegrees(Math.atan2(by.z, by.x)) - 90;
            it.setYRot(yaw);
            it.setYBodyRot(yaw);
            it.setYHeadRot(yaw);
        }
        if (by.length() > SPEED) {
            it.setPos(it.position().add(by.normalize().scale(SPEED)));
        } else {
            it.setPos(to);
            if (++step >= path.size()) { // through
                boolean fromRock = deep;
                stop();
                if (fromRock) it.emerge();
            }
        }
    }

    private void dig(BlockPos p) {
        if (!breakable(p)) {
            stop();
            return;
        }
        BlockState state = level().getBlockState(p);
        if (digging == null) {
            digging = p;
            digTicks = 0;
        }
        int need = Math.max(12, (int) (state.getDestroySpeed(level(), p) * 14));
        if (digTicks % 10 == 0) { // muffled scraping: the only warning
            level().playSound(null, p, state.getSoundType(level(), p, it).getHitSound(), SoundSource.HOSTILE, 0.9F, 0.6F);
        }
        level().destroyBlockProgress(it.getId(), p, Math.min(9, digTicks * 10 / need));
        if (++digTicks >= need) {
            level().destroyBlockProgress(it.getId(), p, -1);
            level().destroyBlock(p, true, it);
            digging = null;
        }
    }

    private boolean open(BlockPos p) {
        return level().getBlockState(p).getCollisionShape(level(), p).isEmpty() && level().getFluidState(p).isEmpty();
    }

    private boolean breakable(BlockPos p) {
        BlockState state = level().getBlockState(p);
        if (state.hasBlockEntity() || state.getBlock() instanceof WardTotemBlock) return false;
        float hard = state.getDestroySpeed(level(), p);
        if (hard < 0 || hard > TOO_HARD || !state.getFluidState().isEmpty()) return false;
        for (Direction side : Direction.values()) { // never lets water or lava in
            if (side != Direction.DOWN && !level().getFluidState(p.relative(side)).isEmpty()) return false;
        }
        return true;
    }

    /** Something to hold on to: it does not crawl through thin air. */
    private boolean held(BlockPos p) {
        for (Direction side : Direction.values()) {
            if (!open(p.relative(side))) return true;
        }
        return false;
    }

    private record Node(BlockPos pos, int cost) {
    }

    private List<BlockPos> route(BlockPos start, BlockPos goal) {
        Map<BlockPos, BlockPos> from = new HashMap<>();
        Map<BlockPos, Integer> costs = new HashMap<>();
        PriorityQueue<Node> queue = new PriorityQueue<>((a, b) -> Integer.compare(a.cost(), b.cost()));
        costs.put(start, 0);
        queue.add(new Node(start, 0));
        for (int looked = 0; !queue.isEmpty() && looked < 5000; looked++) {
            Node node = queue.poll();
            BlockPos at = node.pos();
            if (node.cost() > costs.get(at)) continue;
            if (at.getY() == goal.getY() && Math.abs(at.getX() - goal.getX()) + Math.abs(at.getZ() - goal.getZ()) <= 1
                    && open(at)) {
                List<BlockPos> found = new ArrayList<>();
                for (BlockPos p = at; !p.equals(start); p = from.get(p)) found.add(p);
                found.add(start);
                Collections.reverse(found);
                return found.size() > 45 ? null : found;
            }
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (next.distSqr(start) > 28 * 28 || next.getY() < goal.getY() - 8) continue;
                int price;
                if (open(next)) {
                    if (!held(next)) continue;
                    price = deep ? 6 : 2;
                } else {
                    if (!breakable(next)) continue;
                    // under the floor, not through the wall; in a mine the wall is the way
                    price = deep ? 4 : next.getY() < goal.getY() ? 9 : 70;
                }
                if (Ward.salt(level(), next.getX() + 0.5, next.getY(), next.getZ() + 0.5) != null) continue;
                int cost = node.cost() + price;
                if (cost >= costs.getOrDefault(next, Integer.MAX_VALUE)) continue;
                costs.put(next, cost);
                from.put(next, at);
                queue.add(new Node(next, cost));
            }
        }
        return null;
    }
}

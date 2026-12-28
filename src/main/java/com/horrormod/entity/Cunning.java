package com.horrormod.entity;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.block.SaltBlock;
import com.horrormod.block.WardTotemBlock;
import com.horrormod.fear.Noise;
import com.horrormod.fear.Ward;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The hunting tricks: getting round salt, waiting out a ward post, digging, high leaps, flanking. */
class Cunning {
    /** Anything harder than this holds it: iron blocks, obsidian. */
    private static final float TOO_HARD = 3.5F;

    private final MonsterBase it;
    private BlockPos digging;
    private int detours;
    private int digTicks, digNeed, checkTicks, stuck, leapWait, pressTicks, pathWait, siege, charge;
    private double best = 999;
    private int side;
    private List<BlockPos> way;
    private Vec3 homeAim;
    private Vec3 preyWas;

    Cunning(MonsterBase it) {
        this.it = it;
    }

    void reset() {
        stopDigging();
        way = null;
        best = 999;
        stuck = 0;
        siege = 0;
        detours = 0;
        side = it.getRandom().nextBoolean() ? 1 : -1;
    }

    boolean working() {
        return digging != null;
    }

    private Level level() {
        return it.level();
    }

    // ---- what keeps it off

    /** Salt or a ward post between it and the prey: walks round instead of butting into it. */
    boolean outflank(ServerPlayer prey) {
        BlockPos post = Ward.totem(level(), prey.blockPosition());
        if (post != null) { // circles in the dark until the candles go out
            circle(Vec3.atBottomCenterOf(post), WardTotemBlock.RADIUS + 3, 0.55);
            if (it.tickCount % 90 == 0) it.playSound(ModSounds.RATTLE.get(), 1.6F, 0.7F);
            return true;
        }
        if (!Ward.saltBetween(level(), it.position(), prey.position())) {
            way = null;
            return false;
        }
        if (atTheEdge(prey)) return true;
        if (way == null && --pathWait <= 0) {
            pathWait = 20;
            way = around(prey.blockPosition());
        }
        if (way != null) { // there is a gap: go through it
            while (!way.isEmpty() && Vec3.atBottomCenterOf(way.get(0)).subtract(it.position()).horizontalDistanceSqr() < 0.04) {
                way.remove(0);
            }
            if (way.isEmpty() || pathWait-- < -200) {
                way = null;
                pathWait = 0;
                return true;
            }
            BlockPos next = way.get(0);
            it.getNavigation().stop();
            it.getMoveControl().setWantedPosition(next.getX() + 0.5, next.getY(), next.getZ() + 0.5, it.pace() * 0.8);
            if (next.getY() > it.getY() + 0.5 && it.onGround()) it.getJumpControl().jump();
            return true;
        }
        // a closed ring: walks round it, and now and then throws itself at the line
        if (++siege > 1100) { // the salt held long enough
            it.shatter();
            return true;
        }
        BlockPos weak = ++pressTicks < 40 ? null : weakest(prey.blockPosition());
        if (weak != null) {
            // comes round to stand square in front of the weak spot, then goes straight at it
            Vec3 spot = Vec3.atBottomCenterOf(weak);
            Vec3 out = spot.subtract(Vec3.atBottomCenterOf(prey.blockPosition()));
            out = Math.abs(out.x) > Math.abs(out.z) ? new Vec3(Math.signum(out.x), 0, 0) : new Vec3(0, 0, Math.signum(out.z));
            Vec3 front = spot.add(out.scale(1.6));
            double off = front.subtract(it.position()).horizontalDistanceSqr();
            boolean lined = Math.abs((it.getX() - spot.x) * out.z) + Math.abs((it.getZ() - spot.z) * out.x) < 0.3
                    && it.position().subtract(spot).dot(out) > 0 && off < 4;
            if (lined || off < 0.1) {
                it.getNavigation().stop();
                it.getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, it.pace());
                if (++charge > 20) {
                    charge = 0;
                    pressTicks = 0;
                }
                return true;
            }
            if (off < 6) { // nearly there
                it.getNavigation().stop();
                it.getMoveControl().setWantedPosition(front.x, front.y, front.z, 0.8);
                return true;
            }
        }
        circle(prey.position(), reach(prey.blockPosition()) * 1.45 + 1.8, 0.6);
        return true;
    }

    /** Somebody right beside the line: it comes up to the other side of it, within arm's length. */
    private boolean atTheEdge(ServerPlayer prey) {
        if (it.distanceTo(prey) > 16) return false;
        BlockPos at = prey.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 0, 1))) {
            if (!(level().getBlockState(p).getBlock() instanceof SaltBlock)) continue;
            double ox = p.getX() + 0.5 - prey.getX(), oz = p.getZ() + 0.5 - prey.getZ();
            if (ox * ox + oz * oz > 2.25) continue;
            Vec3 out = Math.abs(ox) > Math.abs(oz) ? new Vec3(Math.signum(ox), 0, 0) : new Vec3(0, 0, Math.signum(oz));
            Vec3 spot = new Vec3(p.getX() + 0.5 + out.x * 0.85, p.getY(), p.getZ() + 0.5 + out.z * 0.85);
            if (Ward.saltUnder(level(), spot, 0.25) != null || !clear(BlockPos.containing(spot))
                    || Ward.saltBetween(level(), it.position(), spot)) continue;
            it.getNavigation().stop();
            it.getLookControl().setLookAt(prey, 60, 60);
            if (spot.subtract(it.position()).horizontalDistanceSqr() > 0.05) {
                it.getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, 0.7);
            }
            return true;
        }
        return false;
    }

    private void circle(Vec3 middle, double radius, double speed) {
        it.prowled = true; // its own gait, not the chase run
        if (it.animation().isEmpty()) it.play("prowl", 0);
        double angle = Math.atan2(it.getZ() - middle.z, it.getX() - middle.x) + side * 0.45;
        Vec3 to = new Vec3(middle.x + Math.cos(angle) * radius, it.getY(), middle.z + Math.sin(angle) * radius);
        if (it.horizontalCollision) {
            if (it.onGround()) it.getJumpControl().jump();
            if (it.tickCount % 30 == 0) side = -side;
        }
        it.getNavigation().stop();
        it.getMoveControl().setWantedPosition(to.x, to.y, to.z, speed);
    }

    /** How far out the salt goes, square-wise. */
    private int reach(BlockPos middle) {
        int far = 2;
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-8, -2, -8), middle.offset(8, 2, 8))) {
            if (level().getBlockState(p).getBlock() instanceof SaltBlock) {
                far = Math.max(far, Math.max(Math.abs(p.getX() - middle.getX()), Math.abs(p.getZ() - middle.getZ())));
            }
        }
        return far;
    }

    /** The salt nearest to giving way. */
    private BlockPos weakest(BlockPos middle) {
        BlockPos found = null;
        double score = -1e9;
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-8, -2, -8), middle.offset(8, 2, 8))) {
            BlockState state = level().getBlockState(p);
            // a corner gives him nothing: only a piece of straight line is a way in
            if (!(state.getBlock() instanceof SaltBlock) || !(state.getValue(SaltBlock.NORTH) && state.getValue(SaltBlock.SOUTH)
                    || state.getValue(SaltBlock.EAST) && state.getValue(SaltBlock.WEST))) continue;
            double s = state.getValue(SaltBlock.WEAR) * 100 - Math.sqrt(p.distSqr(it.blockPosition()));
            if (s > score) {
                score = s;
                found = p.immutable();
            }
        }
        return found;
    }

    private boolean clear(BlockPos p) {
        return level().getBlockState(p).getCollisionShape(level(), p).isEmpty() && level().getFluidState(p).isEmpty();
    }

    /** A walk to the prey that never touches salt, or null. */
    private List<BlockPos> around(BlockPos goal) {
        BlockPos start = it.blockPosition();
        Map<BlockPos, BlockPos> from = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        from.put(start, start);
        queue.add(start);
        while (!queue.isEmpty() && from.size() < 1500) {
            BlockPos at = queue.poll();
            if (Math.abs(at.getX() - goal.getX()) + Math.abs(at.getZ() - goal.getZ()) <= 1
                    && Math.abs(at.getY() - goal.getY()) <= 1) {
                List<BlockPos> found = new ArrayList<>();
                for (BlockPos p = at; !p.equals(start); p = from.get(p)) found.add(p);
                found.add(start); // from the middle of its own cell first
                Collections.reverse(found);
                return found;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos next = at.relative(d);
                BlockPos to = null;
                for (BlockPos p : new BlockPos[]{next, next.below(), next.above()}) {
                    if (clear(p) && clear(p.above()) && !clear(p.below())) {
                        to = p;
                        break;
                    }
                }
                if (to == null || from.containsKey(to) || to.distSqr(goal) > 900
                        || Ward.salt(level(), to.getX() + 0.5, to.getY(), to.getZ() + 0.5) != null) continue;
                from.put(to, at);
                queue.add(to);
            }
        }
        return null;
    }

    // ---- digging

    boolean breakable(BlockPos p) {
        BlockState state = level().getBlockState(p);
        if (state.getCollisionShape(level(), p).isEmpty() || !state.getFluidState().isEmpty()) return false;
        if (state.hasBlockEntity() || state.getBlock() instanceof WardTotemBlock) return false;
        float hard = state.getDestroySpeed(level(), p);
        return hard >= 0 && hard <= TOO_HARD;
    }

    private BlockPos inTheWay(Vec3 from, Vec3 to) {
        BlockHitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, it));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos p = hit.getBlockPos();
        return Vec3.atCenterOf(p).distanceToSqr(it.position().add(0, it.getBbHeight() * 0.6, 0)) <= 20 && breakable(p)
                && p.getY() >= floor ? p : null;
    }

    private int floor;

    private BlockPos obstacle(ServerPlayer prey) {
        floor = prey.getY() > it.getY() + 2 ? prey.blockPosition().getY() : -10000; // climbs rather than fells
        Vec3 feet = it.position(), eye = feet.add(0, it.getBbHeight() * 0.85, 0);
        Vec3 low = prey.position().add(0, 0.4, 0);
        BlockPos p = inTheWay(eye, prey.getEyePosition());
        if (p == null) p = inTheWay(feet.add(0, 0.4, 0), low);
        if (p == null) {
            Vec3 to = new Vec3(prey.getX() - feet.x, 0, prey.getZ() - feet.z);
            if (to.lengthSqr() > 0.01) {
                Vec3 ahead = to.normalize().scale(1.3);
                p = inTheWay(feet.add(0, 0.4, 0), feet.add(ahead.x, 0.4, ahead.z));
                if (p == null && it.getBbHeight() > 1) p = inTheWay(feet.add(0, 1.5, 0), feet.add(ahead.x, 1.5, ahead.z));
            }
        }
        if (p == null && prey.getY() > it.getY() + 1.5) p = inTheWay(eye, eye.add(0, 2.0, 0));
        return p;
    }

    /** When it gets no closer it tears its way through. True while it is busy with a block. */
    boolean dig(ServerPlayer prey) {
        if (!net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level(), it)) return false;
        if (digging == null) {
            if (++checkTicks < 10) return false;
            checkTicks = 0;
            double now = it.distanceTo(prey);
            if (now < 2.3 && it.hasLineOfSight(prey)) {
                stuck = 0;
                return false;
            }
            if (now < best - 0.7) {
                best = now;
                stuck = 0;
                detours = 0;
                return false;
            }
            best = Math.min(best, now);
            if (++stuck < 2 || now > 24) return false;
            // a way under or round first: no point pulling down a tree it can slip under
            if (detours < 3 && it.takeWay(prey)) {
                detours++;
                stuck = 0;
                return false;
            }
            if (it.burrow.start(prey)) {
                stuck = 0;
                return true;
            }
            if (now > 12) return false;
            digging = obstacle(prey);
            if (digging == null) return false;
            digTicks = 0;
            digNeed = Math.max(12, (int) (level().getBlockState(digging).getDestroySpeed(level(), digging) * 18));
        }
        if (!breakable(digging) || Vec3.atCenterOf(digging).distanceToSqr(it.position().add(0, 1, 0)) > 20) {
            stopDigging();
            return false;
        }
        BlockState state = level().getBlockState(digging);
        it.getNavigation().stop();
        it.getLookControl().setLookAt(Vec3.atCenterOf(digging));
        Vec3 v = it.getDeltaMovement(); // clings where it is while it works
        if (!it.onGround()) it.setDeltaMovement(0, Math.max(0, v.y), 0);
        it.fallDistance = 0;
        if (com.horrormod.fear.Glass.is(state)) { // glass cracks, it is not mined away
            if (digTicks++ % 9 == 4) {
                it.play("attack", 7);
                com.horrormod.fear.Glass.hit((net.minecraft.server.level.ServerLevel) level(), digging, it);
                if (!com.horrormod.fear.Glass.is(level().getBlockState(digging))) stopDigging();
            }
            return true;
        }
        if (digTicks % 8 == 0) {
            level().playSound(null, digging, state.getSoundType(level(), digging, it).getHitSound(),
                    SoundSource.HOSTILE, 1.6F, 0.7F);
            if (it.getPose() == net.minecraft.world.entity.Pose.STANDING) it.play("attack", 7);
        }
        level().destroyBlockProgress(it.getId(), digging, Math.min(9, digTicks * 10 / digNeed));
        if (++digTicks >= digNeed) {
            level().destroyBlock(digging, true, it);
            stopDigging();
            stuck = 1; // the next one needs less thought
        }
        return true;
    }

    /** Something over its head while it climbs: that goes first. */
    boolean digAbove() {
        if (!net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level(), it)) return false;
        BlockPos over = BlockPos.containing(it.getX(), it.getBoundingBox().maxY + 0.2, it.getZ());
        if (!breakable(over)) return false;
        digging = over;
        digTicks = 0;
        digNeed = Math.max(12, (int) (level().getBlockState(over).getDestroySpeed(level(), over) * 18));
        return true;
    }

    void stopDigging() {
        if (digging != null) level().destroyBlockProgress(it.getId(), digging, -1);
        digging = null;
    }

    // ---- leaping up

    /** Straight up at somebody standing high. */
    boolean leap(ServerPlayer prey, double dx, double dy, double dz, double flat) {
        if (leapWait > 0) leapWait--;
        if (leapWait > 0 || !it.onGround() || it.getPose() != net.minecraft.world.entity.Pose.STANDING
                || dy < 2.2 || dy > 9 || flat > 6 || !it.hasLineOfSight(prey)) return false;
        for (int up = 1; up <= dy; up++) {
            if (!level().noCollision(it, it.getBoundingBox().move(0, up, 0))) return false;
        }
        leapWait = 70;
        double length = Math.max(0.1, flat), push = Math.min(0.5, flat / 14);
        it.getNavigation().stop();
        it.setDeltaMovement(dx / length * push, 0.42 + 0.11 * dy, dz / length * push);
        it.hasImpulse = true;
        it.play("pounce", 20);
        it.playSound(ModSounds.SCREAMER.get(), 1.3F, 1.2F);
        return true;
    }

    // ---- the line of attack

    /** Comes in from the side while not watched, and heads off somebody running for home. */
    Vec3 aim(ServerPlayer prey) {
        Vec3 at = prey.position();
        Vec3 moved = preyWas == null ? Vec3.ZERO : at.subtract(preyWas);
        preyWas = at;
        double far = it.distanceTo(prey);
        if (far < 9) return null;
        BlockPos home = prey.getRespawnPosition();
        if (home != null && prey.getRespawnDimension() == level().dimension() && prey.isSprinting()) {
            Vec3 way = new Vec3(home.getX() + 0.5 - at.x, 0, home.getZ() + 0.5 - at.z);
            if (way.length() > 14 && moved.horizontalDistanceSqr() > 0.01 && moved.normalize().dot(way.normalize()) > 0.7) {
                return at.add(way.normalize().scale(9));
            }
        }
        Vec3 to = it.position().subtract(at).multiply(1, 0, 1).normalize();
        if (prey.getLookAngle().multiply(1, 0, 1).normalize().dot(to) > 0.5) return null; // seen: straight at them
        Vec3 across = new Vec3(-to.z, 0, to.x).scale(side * Math.min(7, far * 0.35));
        return at.add(across);
    }

    /** The one furthest from friends is the easiest to take. */
    static double score(MonsterBase it, ServerPlayer p, List<ServerPlayer> everybody) {
        double alone = 24;
        for (ServerPlayer other : everybody) {
            if (other != p && other.isAlive() && !other.isSpectator()) alone = Math.min(alone, other.distanceTo(p));
        }
        return it.distanceTo(p) - 1.5 * alone;
    }
}

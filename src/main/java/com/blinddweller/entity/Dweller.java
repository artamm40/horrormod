package com.blinddweller.entity;

import com.blinddweller.Blocks192;
import com.blinddweller.BlindDweller;
import com.blinddweller.mine.Mine;
import com.blinddweller.noise.Noise;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.minecraftforge.event.ForgeEventFactory;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.builder.AnimationBuilder;
import software.bernie.geckolib3.core.builder.ILoopType;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;
import software.bernie.geckolib3.util.GeckoLibUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The blind dweller. It never looks for anyone: all it knows of the world is what it has heard.
 * Wander, freeze and listen, creep or charge to the sound, sniff about, give up.
 */
public class Dweller extends Monster implements IAnimatable {
    public enum State { WANDER, LISTEN, SEEK, CHARGE, SNIFF }

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ATTACKING = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CLIMBING = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LEAPING = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WATCHING = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LEAVING = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ALERT = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDimensions CRAWLING = EntityDimensions.scalable(0.6F, 0.8F);
    private static final double WALK = 0.6, CREEP = 0.55, RUN = 1.4;

    private final AnimationFactory factory = GeckoLibUtil.createFactory(this);

    /** The last thing it heard, and how long ago. */
    private Vec3 heard;
    /** Someone else it heard while busy with a louder one. */
    private Vec3 also;
    private int alsoTick;
    private int fooled, heardAgo = 10_000, stateTicks, cooldown, stuck, digTicks, climbTicks, crawlStep, crawlTicks;
    private BlockPos digging;
    private List<BlockPos> crawlPath;
    private Vec3 lastPos = Vec3.ZERO;
    /** Which way the last sound was moving, and the places still to be searched. */
    private Vec3 trail = Vec3.ZERO;
    private final ArrayDeque<Vec3> spots = new ArrayDeque<>();
    private int riled, leapTicks, pounceWait, spotTicks, listenTicks, inspectTicks, inspectWait;
    private boolean struck;
    /** Came by itself in the mines: it leaves again when there is nothing left to hear. */
    private boolean visitor;
    /** Since the last real sound; brushing against someone who holds still does not count. */
    private int quiet;
    /** Ticks into digging itself away. */
    private int leaving;
    /** Only come to stand far off and look. Stays set while it digs itself away. */
    private boolean stalker;
    private int stareTicks, stareLasts, noticed;
    private BlockPos tunnelTo;
    private boolean tunnelling;
    private int tunnelTicks;
    /** While above zero it is coming straight at a sound through the rock, very fast. */
    private int rush;
    private ServerPlayer inspected;

    public Dweller(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        maxUpStep = 1.1F;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 100).add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8);
    }

    @Override
    protected void registerGoals() {
        // no vanilla goals: every one of them would let it see
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(STATE, 0);
        entityData.define(ATTACKING, 0);
        entityData.define(CLIMBING, false);
        entityData.define(LEAPING, false);
        entityData.define(ALERT, false);
        entityData.define(LEAVING, false);
        entityData.define(WATCHING, false);
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void enter(State next) {
        if (next == state()) return;
        entityData.set(STATE, next.ordinal());
        stateTicks = 0;
        crawlPath = null;
        endTunnel();
        stopDigging();
        getNavigation().stop();
        entityData.set(ALERT, false);
        inspected = null;
        if (next == State.CHARGE) riled = 600;
        // now and then, in the deep, it does not bother with the way round at all
        if (next == State.CHARGE && heard != null && random.nextFloat() < 0.3F && canRush(heard)) rush();
        if (next == State.SNIFF) planSearch();
        if (next == State.LISTEN) playSound(BlindDweller.LISTEN.get(), 1.6F, pitch());
        if (next == State.CHARGE) playSound(BlindDweller.SCREECH.get(), 3.0F, pitch());
        if (next == State.SNIFF) playSound(BlindDweller.SNIFF.get(), 1.0F, pitch());
    }

    private float pitch() {
        return 0.94F + random.nextFloat() * 0.12F;
    }

    // ---- hearing ----

    /** How far a noise of this loudness carries to its ears, in blocks. Creeping only right beside it. */
    public static double reach(int loudness) {
        return loudness <= 1 ? 2.5 : loudness * 4.5;
    }

    /** A sound that does not come from a player's body: something thrown landing. */
    public static void noiseAt(ServerLevel level, Vec3 at, int loudness) {
        for (Entity e : level.getAllEntities()) {
            if (e instanceof Dweller d && d.position().distanceTo(at) <= reach(loudness)) d.hear(at, loudness);
        }
    }

    /** A thrown pebble: for a few seconds it is sure that is where someone is. */
    public static void lureTo(ServerLevel level, Vec3 at) {
        for (Entity e : level.getAllEntities()) {
            if (e instanceof Dweller d && d.position().distanceTo(at) <= reach(9)) {
                d.hear(at, 9);
                d.fooled = 80;
            }
        }
    }

    public void hear(Vec3 at, int loudness) {
        if (leaving > 0 || stalker) return; // its mind is made up
        hear(at, loudness, Vec3.ZERO);
    }

    private void hear(Vec3 at, int loudness, Vec3 drift) {
        if (isNoAi() || !isAlive()) return;
        boolean again = heardAgo > 15 && heardAgo < 200; // a second sound, not the same one going on
        // it runs to where the sound is going, not where it was
        Vec3 lead = drift.scale(8);
        if (lead.length() > 2.5) lead = lead.normalize().scale(2.5);
        heard = at;
        if (loudness >= 2) quiet = 0;
        if (drift.lengthSqr() > 0.001) trail = drift.normalize();
        if (state() == State.CHARGE && level.clip(new net.minecraft.world.level.ClipContext(at.add(0, 0.5, 0), at.add(lead).add(0, 0.5, 0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this))
                .getType() == net.minecraft.world.phys.HitResult.Type.MISS) heard = at.add(lead);
        heardAgo = 0;
        State s = state();
        if (s == State.CHARGE) return;
        if (loudness >= 7 || (again && s != State.LISTEN && loudness >= 3) || s == State.SEEK && loudness >= 5
                || entityData.get(ALERT) && loudness >= 3) enter(State.CHARGE);
        else if (s == State.WANDER || s == State.SNIFF) enter(State.LISTEN);
    }

    private void listenToPlayers() {
        ServerPlayer loudest = null, second = null;
        double best = 0, next = 0;
        for (ServerPlayer p : ((ServerLevel) level).players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            int level = Noise.level(p);
            if (level <= 0 || fooled > 0 && level < 7) continue; // only real din turns it from the pebble
            // standing still with its ears up, it catches fainter things; a voice carries farther
            double range = reach(level) * (Noise.isVoice(p) ? 1.6 : 1) * (entityData.get(ALERT) ? 1.4 : 1);
            double left = 1 - p.position().distanceTo(position()) / range;
            if (left < 0) continue;
            // a shout from far off beats shuffling feet close by
            double score = level + left * 3;
            if (loudest == null || score > best) {
                second = loudest;
                next = best;
                loudest = p;
                best = score;
            } else if (second == null || score > next) {
                second = p;
                next = score;
            }
        }
        if (second != null && Noise.level(second) >= 3) { // not forgotten: it goes there later
            also = second.position();
            alsoTick = tickCount;
        }
        if (loudest != null) hear(loudest.position(), Noise.level(loudest), Noise.drift(loudest));
        // a scream through the rock: straight at it, as fast as claws go
        if (loudest != null && rush == 0 && Noise.isVoice(loudest) && Noise.level(loudest) >= 8
                && state() == State.CHARGE && canRush(loudest.position())) rush();
    }

    // ---- behaviour ----

    @Override
    public void aiStep() {
        super.aiStep();
        if (level.isClientSide || !isAlive()) return;
        if (leaving > 0) {
            burrowAway();
            return;
        }
        if (stalker) {
            stare();
            return;
        }
        if (isNoAi()) return;
        heardAgo++;
        if (fooled > 0) fooled--;
        quiet++;
        if (rush > 0) rush--;
        stateTicks++;
        if (cooldown > 0) cooldown--;
        if (riled > 0) riled--;
        if (pounceWait > 0) pounceWait--;
        if (inspectWait > 0) inspectWait--;
        int swing = entityData.get(ATTACKING);
        if (swing > 0) {
            entityData.set(ATTACKING, swing - 1);
        }
        listenToPlayers();
        if (outOfReach()) return;
        tearWebs();
        boolean moving = position().distanceToSqr(lastPos) > 0.0025;
        lastPos = position();

        switch (state()) {
            case WANDER -> wander();
            case LISTEN -> {
                face(heard);
                if (stateTicks > (riled > 0 ? 12 : 30)) enter(State.SEEK);
            }
            case SEEK -> {
                go(heard, CREEP, moving);
                if (arrived() || stateTicks > 400 && !tunnelling) enter(State.SNIFF);
            }
            case CHARGE -> {
                if (leapTicks > 0) flying();
                else if (!pounce()) go(heard, RUN, moving);
                if (arrived() && heardAgo > 15 || stateTicks > 400 && heardAgo > 100 && !tunnelling) enter(State.SNIFF);
            }
            case SNIFF -> search();
        }
        maybeAttack(); // in whatever state: a noise right beside it is answered at once
        if (state() != State.CHARGE && leapTicks > 0) flying();
        if (state() != State.SEEK && state() != State.CHARGE) {
            stopClimbing();
            standUp();
        }
        if (visitor) mayLeave();
    }

    public void visit() {
        visitor = true;
    }

    /** Over a minute of silence, or nobody left anywhere near: back into the rock. */
    private void mayLeave() {
        if (tickCount % 20 != 0 || state() == State.SEEK || state() == State.CHARGE || leapTicks > 0) return;
        ServerLevel level = (ServerLevel) this.level;
        double nearest = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.isAlive()) nearest = Math.min(nearest, distanceTo(p));
        }
        if (nearest < 48 && quiet < 1500) return;
        if (nearest < 48) leave();
        else discard(); // nobody to see it go
    }

    /** Seen by the client too: it is standing and looking. */
    public boolean isStanding() {
        return entityData.get(WATCHING);
    }

    public boolean isWatcher() {
        return stalker;
    }

    /** Stand up, far off, and look. It does nothing else: come close, or keep looking, and it goes. */
    public void watch(ServerPlayer who) {
        stalker = true;
        visitor = true;
        stareLasts = 20 * (14 + random.nextInt(12));
        entityData.set(WATCHING, true);
        turnTo(who);
    }

    private void turnTo(ServerPlayer who) {
        float yaw = (float) Math.toDegrees(Math.atan2(who.getZ() - getZ(), who.getX() - getX())) - 90;
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    private void stare() {
        getNavigation().stop();
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        ServerPlayer nearest = null;
        for (ServerPlayer p : ((ServerLevel) level).players()) {
            if (!p.isSpectator() && p.isAlive() && (nearest == null || distanceTo(p) < distanceTo(nearest))) nearest = p;
        }
        if (nearest == null) {
            discard();
            return;
        }
        turnTo(nearest);
        // being looked at for a few seconds sends it off
        Vec3 to = position().add(0, 1.4, 0).subtract(nearest.getEyePosition()).normalize();
        if (nearest.getViewVector(1).dot(to) > 0.985 && nearest.hasLineOfSight(this)) noticed++;
        if (++stareTicks > stareLasts || noticed > 80 || distanceTo(nearest) < 14 || hurtTime > 0) leave();
    }

    /** Down into the floor, head first, bones cracking. */
    public void leave() {
        if (leaving > 0) return;
        enter(State.WANDER);
        getNavigation().stop();
        stopClimbing();
        entityData.set(ATTACKING, 0);
        entityData.set(LEAPING, false);
        leapTicks = 0;
        entityData.set(LEAVING, true);
        entityData.set(WATCHING, false);
        leaving = 1;
    }

    private void burrowAway() {
        ServerLevel level = (ServerLevel) this.level;
        getNavigation().stop();
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        int t = leaving++;
        if (t == 1 || t == 14 || t == 30) playSound(BlindDweller.BONES.get(), 2.0F, 1.0F - t * 0.003F);
        if (t == 2) playSound(BlindDweller.CLICK.get(), 1.2F, 0.7F);
        BlockPos under = getOnPos();
        var floor = level.getBlockState(under);
        if (t >= 16 && !floor.isAir()) {
            double yaw = Math.toRadians(yBodyRot), x = getX() - Math.sin(yaw) * 0.6, z = getZ() + Math.cos(yaw) * 0.6;
            if (t % 2 == 0) {
                level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, floor),
                        x, getY() + 0.1, z, t < 50 ? 14 : 30, 0.45, 0.12, 0.45, 0.15);
            }
            if (t % 5 == 0) playSound(floor.getSoundType().getBreakSound(), 1.3F, 0.6F);
        }
        if (t >= 62) discard();
    }

    @Override
    public boolean shouldBeSaved() {
        return !visitor && super.shouldBeSaved(); // a visit does not outlive the chunk it was in
    }

    private void wander() {
        if (getNavigation().isDone() && stateTicks % 80 == 0) {
            Vec3 to = LandRandomPos.getPos(this, 12, 5);
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, WALK);
        }
        if (tickCount % 110 == 40) playSound(BlindDweller.CLICK.get(), 1.8F, pitch()); // finding its way by echo
        if (tickCount % 170 == 120) playSound(BlindDweller.BREATH.get(), 0.6F, pitch());
    }

    private boolean arrived() {
        if (heard == null) return true;
        double dx = heard.x - getX(), dz = heard.z - getZ();
        return dx * dx + dz * dz < 2.0 && Math.abs(heard.y - getY()) < 2.2;
    }

    private void face(Vec3 at) {
        if (at == null) return;
        getNavigation().stop();
        float yaw = (float) Math.toDegrees(Math.atan2(at.z - getZ(), at.x - getX())) - 90;
        setYRot(rotlerp(getYRot(), yaw, 8));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }

    private static float rotlerp(float from, float to, float max) {
        float d = net.minecraft.util.Mth.wrapDegrees(to - from);
        return from + net.minecraft.util.Mth.clamp(d, -max, max);
    }

    /** The blow lands at once, without any wind-up to step away from. It does not need to see them. */
    private void maybeAttack() {
        if (cooldown > 0) return;
        ServerPlayer near = within(2.8);
        if (near == null || !hasLineOfSight(near)) return;
        boolean loud = Noise.level(near) > 1;
        boolean bumped = distanceTo(near) < 1.15;
        if (!loud && !bumped && !(state() == State.CHARGE && distanceTo(near) < 2.3)) return;
        strike(near);
    }

    private void strike(ServerPlayer p) {
        float yaw = (float) Math.toDegrees(Math.atan2(p.getZ() - getZ(), p.getX() - getX())) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        doHurtTarget(p);
        entityData.set(ATTACKING, 14);
        cooldown = 24;
        struck = true;
    }

    private ServerPlayer within(double range) {
        ServerPlayer found = null;
        for (ServerPlayer p : ((ServerLevel) level).players()) {
            if (p.isSpectator() || p.isCreative() || !p.isAlive() || distanceTo(p) > range) continue;
            if (found == null || distanceTo(p) < distanceTo(found)) found = p;
        }
        return found;
    }

    /** From a few blocks off it throws itself at a sound it has just heard. */
    private boolean pounce() {
        if (heard == null || pounceWait > 0 || !isOnGround() || heardAgo > 8 || getPose() == Pose.SWIMMING) return false;
        double dx = heard.x - getX(), dy = heard.y - getY(), dz = heard.z - getZ(), flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 3.5 || flat > 8 || Math.abs(dy) > 1.6) return false;
        if (level.clip(new net.minecraft.world.level.ClipContext(getEyePosition(), heard.add(0, 1, 0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this))
                .getType() != net.minecraft.world.phys.HitResult.Type.MISS) return false;
        getNavigation().stop();
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        double push = Math.min(1.1, flat / 7.0);
        setDeltaMovement(dx / flat * push, 0.45, dz / flat * push);
        leapTicks = 14;
        pounceWait = 90;
        struck = false;
        entityData.set(LEAPING, true);
        playSound(BlindDweller.GROWL.get(), 2.0F, 1.15F);
        return true;
    }

    private int blocked;

    /**
     * The one it hunts has jumped into water, or stands across a drop or high up where it cannot walk:
     * then it either throws itself at them or gives up and digs away.
     */
    private boolean outOfReach() {
        if (tickCount % 10 != 0 || leapTicks > 0 || entityData.get(CLIMBING) || heard == null
                || state() != State.CHARGE && state() != State.SEEK) return false;
        ServerPlayer p = within(32);
        if (p == null || p.position().distanceTo(heard) > 6) {
            blocked = 0;
            return false;
        }
        boolean wet = p.isInWater(), seen = hasLineOfSight(p);
        boolean cut = !wet && seen && (Math.abs(p.getY() - getY()) >= 3 || drop(p));
        if (cut) {
            Path walk = getNavigation().createPath(p.blockPosition(), 1);
            cut = walk == null || !walk.canReach();
        }
        if (!wet && !cut) {
            blocked = 0;
            return false;
        }
        if (++blocked < 2) return false; // a second look before deciding
        blocked = 0;
        if (seen && distanceTo(p) <= 18 && p.getY() - getY() < 7 && random.nextFloat() < 0.7F) {
            leapAt(p);
            return false;
        }
        leave();
        return true;
    }

    /** Is there a deep gap somewhere between here and there? */
    private boolean drop(ServerPlayer p) {
        Vec3 way = p.position().subtract(position());
        for (int i = 1; i < (int) way.horizontalDistance(); i++) {
            BlockPos at = Blocks192.at(position().add(way.scale(i / way.horizontalDistance())));
            if (open(at.below()) && open(at.below(2)) && open(at.below(3))) return true;
        }
        return false;
    }

    /** One long jump, worked out so that it comes down on them. */
    private void leapAt(ServerPlayer p) {
        double dx = p.getX() - getX(), dy = p.getY() - getY(), dz = p.getZ() - getZ();
        int t = Mth.clamp((int) (Math.sqrt(dx * dx + dz * dz) * 1.3) + (int) Math.max(0, dy * 2), 12, 30);
        double along = 0.09 / (1 - Math.pow(0.91, t)); // what the air takes, sideways and up and down
        double up = (dy + 3.92 * t) * 0.02 / (1 - Math.pow(0.98, t)) - 3.92;
        getNavigation().stop();
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        setDeltaMovement(dx * along, up, dz * along);
        setOnGround(false); // or the ground takes half the jump in the first tick
        leapTicks = t + 6;
        pounceWait = 90;
        struck = false;
        entityData.set(LEAPING, true);
        playSound(BlindDweller.SCREECH.get(), 3.0F, 1.1F);
    }

    private void flying() {
        getNavigation().stop();
        fallDistance = 0;
        ServerPlayer near = within(2.2);
        if (!struck && near != null) strike(near);
        if (--leapTicks <= 0 || leapTicks < 8 && isOnGround()) {
            leapTicks = 0;
            entityData.set(LEAPING, false);
        }
    }

    // ---- searching ----

    /** A few places worth a look: further the way the sound was going, then to either side. */
    private void planSearch() {
        spots.clear();
        spotTicks = 0;
        listenTicks = 30;
        entityData.set(ALERT, true);
        Vec3 from = heard != null ? heard : position();
        Vec3 way = trail.lengthSqr() > 0.01 ? trail : Vec3.directionFromRotation(0, getYRot());
        Vec3 side = new Vec3(-way.z, 0, way.x);
        spots.add(from.add(way.scale(5)));
        spots.add(from.add(side.scale(random.nextBoolean() ? 4 : -4)));
        spots.add(from.add(way.scale(-3)).add(side.scale(random.nextInt(7) - 3)));
    }

    private void search() {
        if (inspect()) return;
        if (listenTicks > 0) { // stock still, ears turning
            getNavigation().stop();
            entityData.set(ALERT, true);
            if (listenTicks == 20) playSound(BlindDweller.CLICK.get(), 1.8F, pitch());
            listenTicks--;
            return;
        }
        entityData.set(ALERT, false);
        Vec3 spot = spots.peek();
        if (spot == null) {
            if (also != null && tickCount - alsoTick < 20 * 20) { // and there was that other sound
                heard = also;
                also = null;
                enter(State.SEEK);
                return;
            }
            enter(State.WANDER);
            return;
        }
        if (spotTicks == 0) {
            getNavigation().moveTo(spot.x, spot.y, spot.z, WALK);
            playSound(BlindDweller.SNIFF.get(), 0.9F, pitch());
        }
        if (++spotTicks > 8 && getNavigation().isDone() || spotTicks > 70) {
            spots.poll();
            spotTicks = 0;
            listenTicks = 25 + random.nextInt(20);
        }
    }

    /** Someone holding their breath close by: it comes right up and smells them. A sound now is the end. */
    private boolean inspect() {
        if (inspected == null) {
            if (inspectWait > 0) return false;
            for (ServerPlayer p : ((ServerLevel) level).players()) {
                if (!p.isSpectator() && p.isAlive() && distanceTo(p) < 5 && Math.abs(p.getY() - getY()) < 2 && Noise.level(p) <= 1 && hasLineOfSight(p)) {
                    inspected = p;
                    inspectTicks = 0;
                }
            }
            if (inspected == null) return false;
        }
        inspectTicks++;
        if (!inspected.isAlive() || inspected.level != level || distanceTo(inspected) > 7 || Math.abs(inspected.getY() - getY()) >= 2 || inspectTicks > 110) {
            inspected = null;
            inspectWait = 500;
            return false;
        }
        entityData.set(ALERT, false);
        if (distanceTo(inspected) > 1.8) {
            getNavigation().stop();
            getMoveControl().setWantedPosition(inspected.getX(), inspected.getY(), inspected.getZ(), CREEP);
        } else {
            face(inspected.position());
            if (inspectTicks % 45 == 20) playSound(BlindDweller.SNIFF.get(), 1.0F, pitch());
            if (inspectTicks % 45 == 40) playSound(BlindDweller.BREATH.get(), 0.9F, pitch());
        }
        return true;
    }

    // ---- getting there: walk, climb, squeeze through, break ----

    private void go(Vec3 to, double speed, boolean moving) {
        if (to == null || entityData.get(ATTACKING) > 0) return;
        double dx = to.x - getX(), dy = to.y - getY(), dz = to.z - getZ(), flat = Math.sqrt(dx * dx + dz * dz);
        if (digging != null) {
            dig();
            return;
        }
        if (tunnelling && tunnel(to, speed)) return;
        if (climb(dx, dy, dz, flat, speed)) return;
        if (crawl(to, speed)) return;
        if (startTunnel(to)) return;
        if (stateTicks % 10 == 1 || getNavigation().isDone()) getNavigation().moveTo(to.x, to.y, to.z, speed);
        if (getNavigation().isDone() && flat > 0.5) {
            // no path: straight on, but not over the edge of a drop
            BlockPos next = Blocks192.at(getX() + dx / flat, getY() + 0.2, getZ() + dz / flat);
            if (dy > -2 && isOnGround() && open(next) && open(next.below()) && open(next.below(2)) && open(next.below(3))) {
                setDeltaMovement(0, getDeltaMovement().y, 0);
                getMoveControl().setWantedPosition(getX(), getY(), getZ(), speed);
            } else getMoveControl().setWantedPosition(to.x, to.y, to.z, speed);
        }
        stuck = moving ? 0 : stuck + 1;
        if (stuck > 12) {
            stuck = 0;
            startDigging(dx, dy, dz);
        }
    }

    /** Up a pillar or a wall towards a sound from above. */
    private boolean climb(double dx, double dy, double dz, double flat, double speed) {
        boolean climbing = entityData.get(CLIMBING);
        if (!climbing) {
            if (dy <= 1.8 || flat > 4) return false;
            if (!horizontalCollision) return false; // walk to the foot of it first
            entityData.set(CLIMBING, true);
            climbTicks = 0;
        }
        boolean roofed = verticalCollision && !verticalCollisionBelow;
        if (roofed || flat > 5 || dy < -1.5 || isOnGround() && dy <= 0.8 || ++climbTicks > 200) {
            stopClimbing();
            if (roofed) startDigging(0, 3, 0);
            return false;
        }
        getNavigation().stop();
        double push = flat > 0.1 ? 0.1 / flat : 0;
        setDeltaMovement(dx * push, dy > 0.8 ? 0.16 : 0.0, dz * push);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        fallDistance = 0;
        if (tickCount % 8 == 0) {
            BlockState at = level.getBlockState(blockPosition().relative(getDirection()));
            if (!at.isAir()) playSound(at.getSoundType().getStepSound(), 1.4F, 0.7F);
        }
        return true;
    }

    private void stopClimbing() {
        entityData.set(CLIMBING, false);
    }

    private boolean open(BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty();
    }

    private boolean floor(BlockPos p) {
        return !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty();
    }

    /** A way that leads through at least one gap only one block high; null if there is none. */
    private List<BlockPos> gapWay(BlockPos goal) {
        BlockPos start = blockPosition();
        Map<BlockPos, BlockPos> from = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        from.put(start, start);
        queue.add(start);
        while (!queue.isEmpty() && from.size() < 900) {
            BlockPos at = queue.poll();
            if (Math.abs(at.getX() - goal.getX()) + Math.abs(at.getZ() - goal.getZ()) <= 1
                    && Math.abs(at.getY() - goal.getY()) <= 1) {
                List<BlockPos> way = new ArrayList<>();
                boolean low = false;
                for (BlockPos p = at; !p.equals(start); p = from.get(p)) {
                    way.add(p);
                    low |= !open(p.above());
                }
                Collections.reverse(way);
                return low ? way : null;
            }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = at.relative(side);
                BlockPos to = null;
                if (open(next)) {
                    if (floor(next)) to = next;
                    else if (open(next.below()) && floor(next.below())) to = next.below();
                } else if (open(at.above()) && open(next.above())) {
                    to = next.above();
                }
                if (to == null || from.containsKey(to) || to.distSqr(start) > 256) continue;
                from.put(to, at);
                queue.add(to);
            }
        }
        return null;
    }

    private boolean crawl(Vec3 target, double speed) {
        if (crawlPath == null) {
            if (stateTicks % 10 != 2 || position().distanceTo(target) > 16) return false;
            Path walk = getNavigation().createPath(Blocks192.at(target), 1);
            if (walk != null && walk.canReach()) return false;
            crawlPath = gapWay(Blocks192.at(target));
            crawlStep = 0;
            crawlTicks = 0;
            if (crawlPath == null) return false;
        }
        if (crawlStep < crawlPath.size()) {
            Vec3 next = Vec3.atBottomCenterOf(crawlPath.get(crawlStep));
            double ox = next.x - getX(), oz = next.z - getZ();
            if (ox * ox + oz * oz < 0.06 && Math.abs(next.y - getY()) < 0.7) {
                crawlStep++;
                crawlTicks = 0;
            }
        }
        if (crawlStep >= crawlPath.size() || ++crawlTicks > 40) {
            crawlPath = null;
            standUp();
            return false;
        }
        BlockPos cell = crawlPath.get(crawlStep);
        boolean low = !open(cell.above()) || !open(blockPosition().above());
        if (low) setPose(Pose.SWIMMING);
        else standUp();
        getNavigation().stop();
        getMoveControl().setWantedPosition(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, low ? CREEP : speed);
        return true;
    }

    // ---- tunnelling: in the deep it does not go round, it goes through ----

    private boolean canRush(Vec3 to) {
        double away = position().distanceTo(to);
        return away > 6 && away < 48 && ForgeEventFactory.getMobGriefingEvent(level, this)
                && Mine.under((ServerLevel) level, blockPosition())
                && level.clip(new net.minecraft.world.level.ClipContext(getEyePosition(), to.add(0, 1, 0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this))
                .getType() != net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Head first into the rock: a hole one block wide, straight at the sound. */
    public void rush() {
        if (leaving > 0) return;
        stopDigging();
        stopClimbing();
        tunnelling = true;
        tunnelTo = null;
        rush = 200;
        playSound(BlindDweller.GROWL.get(), 2.5F, 1.1F);
    }

    public boolean isDigging() {
        return tunnelling || digging != null;
    }

    private boolean startTunnel(Vec3 to) {
        if (stateTicks % 10 != 4 || !ForgeEventFactory.getMobGriefingEvent(level, this)
                || !Mine.under((ServerLevel) level, blockPosition()) || position().distanceTo(to) > 64) return false;
        Path walk = getNavigation().createPath(Blocks192.at(to), 1);
        if (walk != null && walk.canReach()) return false;
        tunnelling = true;
        tunnelTo = null;
        stopClimbing();
        return true;
    }

    private void endTunnel() {
        tunnelling = false;
        tunnelTo = null;
        rush = 0;
    }

    /** Safe to claw through: not too hard, nothing inside, and no water or lava behind it. */
    private boolean diggable(BlockPos p) {
        if (!breakable(p)) return false;
        for (Direction d : Direction.values()) {
            if (!level.getFluidState(p.relative(d)).isEmpty()) return false;
        }
        return true;
    }

    /** The blocks that must go to step from here one over to the side d, and up, level or down. */
    private BlockPos[] step(BlockPos at, Direction d, int up) {
        BlockPos side = at.relative(d);
        BlockPos cell = side.above(up);
        BlockPos[] clear = up > 0 ? new BlockPos[]{at.above(), cell} : up < 0 ? new BlockPos[]{side, cell} : new BlockPos[]{cell};
        for (BlockPos p : clear) {
            if (!open(p) && !diggable(p)) return null;
        }
        return floor(cell) ? clear : null;
    }

    private boolean tunnel(Vec3 target, double speed) {
        BlockPos goal = Blocks192.at(target), at = Blocks192.at(getX(), getY() + 0.2, getZ());
        if (++tunnelTicks % 30 == 0 && rush == 0) {
            Path walk = getNavigation().createPath(goal, 1);
            if (walk != null && walk.canReach()) {
                endTunnel();
                return false;
            }
        }
        if (tunnelTo == null || at.equals(tunnelTo) && position().distanceToSqr(Vec3.atBottomCenterOf(tunnelTo)) < 0.12
                || at.distManhattan(tunnelTo) > 2) {
            int dx = goal.getX() - at.getX(), dy = goal.getY() - at.getY(), dz = goal.getZ() - at.getZ();
            if (Math.abs(dx) + Math.abs(dz) <= 1 && Math.abs(dy) <= 1) {
                endTunnel();
                return false;
            }
            Direction x = dx >= 0 ? Direction.EAST : Direction.WEST, z = dz >= 0 ? Direction.SOUTH : Direction.NORTH;
            Direction first = Math.abs(dx) >= Math.abs(dz) ? x : z, second = first == x ? z : x;
            int up = Integer.signum(dy);
            tunnelTo = null;
            for (Direction d : new Direction[]{first, second, second.getOpposite()}) {
                for (int rise : up == 0 ? new int[]{0} : new int[]{up, 0}) {
                    if (tunnelTo == null && step(at, d, rise) != null) tunnelTo = at.relative(d).above(rise);
                }
                if (tunnelTo != null) break;
            }
            if (tunnelTo == null) { // obsidian, water or a long drop: no way through here
                endTunnel();
                return false;
            }
        }
        Direction d = Direction.getNearest(tunnelTo.getX() - at.getX(), 0, tunnelTo.getZ() - at.getZ());
        BlockPos[] clear = at.equals(tunnelTo) ? new BlockPos[0] : step(at, d, Integer.signum(tunnelTo.getY() - at.getY()));
        if (clear == null) {
            tunnelTo = null;
            return true;
        }
        for (BlockPos p : clear) {
            if (!open(p)) {
                digging = p;
                digTicks = 0;
                return true;
            }
        }
        if (!open(tunnelTo.above()) || !open(at.above())) setPose(Pose.SWIMMING);
        else standUp();
        getNavigation().stop();
        getMoveControl().setWantedPosition(tunnelTo.getX() + 0.5, tunnelTo.getY(), tunnelTo.getZ() + 0.5, speed);
        return true;
    }

    private void standUp() {
        if (getPose() == Pose.SWIMMING && level.noCollision(this,
                super.getDimensions(Pose.STANDING).makeBoundingBox(position()).deflate(1.0E-4))) {
            setPose(Pose.STANDING);
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return pose == Pose.SWIMMING ? CRAWLING : super.getDimensions(pose);
    }

    private boolean breakable(BlockPos p) {
        BlockState s = level.getBlockState(p);
        float hard = s.getDestroySpeed(level, p);
        return !s.getCollisionShape(level, p).isEmpty() && hard >= 0 && hard <= 5 && !s.hasBlockEntity();
    }

    /** Something stands between it and the sound: the nearest block in the way. */
    private void startDigging(double dx, double dy, double dz) {
        if (!ForgeEventFactory.getMobGriefingEvent(level, this)) return;
        Direction d = dx == 0 && dz == 0 ? getDirection() : Direction.getNearest(dx, 0, dz);
        BlockPos feet = blockPosition(), front = feet.relative(d);
        BlockPos[] tries = dy > 2
                ? new BlockPos[]{feet.above(2), front.above(2), front.above(), front}
                : new BlockPos[]{front.above(), front, feet.above(2), front.above(2)};
        for (BlockPos p : tries) {
            if (breakable(p)) {
                digging = p;
                digTicks = 0;
                return;
            }
        }
    }

    private void dig() {
        if (!breakable(digging)) {
            stopDigging();
            return;
        }
        BlockState s = level.getBlockState(digging);
        int need = rush > 0 ? 3 : Math.max(8, (int) (s.getDestroySpeed(level, digging) * (tunnelling ? 10 : 18)));
        getNavigation().stop();
        face(Vec3.atCenterOf(digging));
        if (rush > 0) { // no pause to swing: claws going all the time
            if (digTicks == 0) playSound(s.getSoundType().getHitSound(), 2.5F, 1.0F);
        } else if (digTicks % 8 == 0) {
            playSound(s.getSoundType().getHitSound(), tunnelling ? 2.0F : 1.4F, 0.7F);
            entityData.set(ATTACKING, 8); // swings at it; too short to reach the strike frame
        }
        level.destroyBlockProgress(getId(), digging, Math.min(9, ++digTicks * 10 / need));
        if (digTicks >= need) {
            level.destroyBlock(digging, true, this);
            stopDigging();
        }
    }

    private void stopDigging() {
        if (digging != null) level.destroyBlockProgress(getId(), digging, -1);
        digging = null;
    }

    private void tearWebs() {
        if (tickCount % 3 != 0 || !ForgeEventFactory.getMobGriefingEvent(level, this)) return;
        var box = getBoundingBox().inflate(0.5, 0.1, 0.5);
        for (BlockPos p : BlockPos.betweenClosed(Blocks192.at(box.minX, box.minY, box.minZ),
                Blocks192.at(box.maxX, box.maxY, box.maxZ))) {
            if (level.getBlockState(p).is(Blocks.COBWEB)) level.destroyBlock(p, true, this);
        }
    }

    @Override
    public void makeStuckInBlock(BlockState state, Vec3 slow) {
        if (!state.is(Blocks.COBWEB)) super.makeStuckInBlock(state, slow);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level.isClientSide && source.getEntity() != null) hear(source.getEntity().position(), 10);
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        stopDigging();
        super.die(source);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return BlindDweller.GROWL.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return BlindDweller.GROWL.get();
    }

    @Override
    protected float nextStep() {
        return moveDist + 1.2F;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        State s = state();
        playSound(BlindDweller.STEP.get(), s == State.CHARGE ? 1.3F : s == State.SEEK ? 0.35F : 0.7F, pitch());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setPersistenceRequired();
    }

    // ---- animation ----

    private static final AnimationBuilder IDLE = loop("idle");
    private static final AnimationBuilder WALKING = loop("walk");
    private static final AnimationBuilder CREEPING = loop("creep");
    private static final AnimationBuilder RUNNING = loop("run");
    private static final AnimationBuilder LISTENING = loop("listen");
    private static final AnimationBuilder SNIFFING = loop("sniff");
    private static final AnimationBuilder CLIMB = loop("climb");
    private static final AnimationBuilder CRAWL = loop("crawl");
    private static final AnimationBuilder STAND = loop("stand");
    private static final AnimationBuilder BITE = new AnimationBuilder().addAnimation("attack", ILoopType.EDefaultLoopTypes.PLAY_ONCE);
    private static final AnimationBuilder POUNCE = new AnimationBuilder().addAnimation("leap", ILoopType.EDefaultLoopTypes.HOLD_ON_LAST_FRAME);
    private static final AnimationBuilder DIG_AWAY = new AnimationBuilder().addAnimation("dig_away", ILoopType.EDefaultLoopTypes.HOLD_ON_LAST_FRAME);

    private static AnimationBuilder loop(String name) {
        return new AnimationBuilder().addAnimation(name, ILoopType.EDefaultLoopTypes.LOOP);
    }

    private static PlayState play(AnimationEvent<Dweller> a, AnimationBuilder what) {
        a.getController().setAnimation(what);
        return PlayState.CONTINUE;
    }

    private boolean rewind;

    private PlayState animate(AnimationEvent<Dweller> a) {
        if (entityData.get(LEAVING)) {
            a.getController().setAnimationSpeed(1);
            return play(a, DIG_AWAY);
        }
        if (entityData.get(WATCHING)) {
            a.getController().setAnimationSpeed(1);
            return play(a, STAND);
        }
        boolean bite = entityData.get(ATTACKING) > 0, leap = entityData.get(LEAPING);
        if (bite || leap) {
            rewind = true;
            a.getController().setAnimationSpeed(1);
            return play(a, bite ? BITE : POUNCE);
        }
        if (rewind) {
            a.getController().markNeedsReload();
            rewind = false;
        }
        State s = state();
        AnimationBuilder next;
        double speed = 1;
        if (entityData.get(CLIMBING)) next = CLIMB;
        else if (getPose() == Pose.SWIMMING) next = CRAWL;
        else if (a.isMoving()) {
            // paced so the paws keep up with the ground
            if (s == State.CHARGE) next = RUNNING;
            else if (s == State.SEEK) {
                next = CREEPING;
                speed = 1.9;
            } else {
                next = WALKING;
                speed = 1.35;
            }
        } else next = entityData.get(ALERT) || s == State.LISTEN ? LISTENING : s == State.SNIFF ? SNIFFING : IDLE;
        a.getController().setAnimationSpeed(speed);
        return play(a, next);
    }

    @Override
    public void registerControllers(AnimationData data) {
        data.addAnimationController(new AnimationController<>(this, "body", 3, this::animate));
    }

    @Override
    public AnimationFactory getFactory() {
        return factory;
    }
}

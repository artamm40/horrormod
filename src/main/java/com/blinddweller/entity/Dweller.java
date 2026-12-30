package com.blinddweller.entity;

import com.blinddweller.BlindDweller;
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
import net.minecraftforge.event.ForgeEventFactory;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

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
public class Dweller extends Monster implements GeoEntity {
    public enum State { WANDER, LISTEN, SEEK, CHARGE, SNIFF }

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ATTACKING = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CLIMBING = SynchedEntityData.defineId(Dweller.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDimensions CRAWLING = EntityDimensions.scalable(0.6F, 0.8F);
    private static final double WALK = 0.6, CREEP = 0.8, RUN = 1.35;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** The last thing it heard, and how long ago. */
    private Vec3 heard;
    private int heardAgo = 10_000, stateTicks, cooldown, stuck, digTicks, climbTicks, crawlStep, crawlTicks;
    private BlockPos digging;
    private List<BlockPos> crawlPath;
    private Vec3 lastPos = Vec3.ZERO;

    public Dweller(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setMaxUpStep(1.1F);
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
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void enter(State next) {
        if (next == state()) return;
        entityData.set(STATE, next.ordinal());
        stateTicks = 0;
        crawlPath = null;
        stopDigging();
        getNavigation().stop();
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

    public void hear(Vec3 at, int loudness) {
        if (isNoAi() || !isAlive()) return;
        boolean again = heardAgo > 15 && heardAgo < 200; // a second sound, not the same one going on
        heard = at;
        heardAgo = 0;
        State s = state();
        if (s == State.CHARGE) return;
        if (loudness >= 7 || (again && s != State.LISTEN && loudness >= 3) || s == State.SEEK && loudness >= 5) enter(State.CHARGE);
        else if (s == State.WANDER || s == State.SNIFF) enter(State.LISTEN);
    }

    private void listenToPlayers() {
        ServerPlayer loudest = null;
        double best = 0;
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            int level = Noise.level(p);
            if (level <= 0) continue;
            double left = 1 - p.position().distanceTo(position()) / reach(level);
            if (left >= 0 && (loudest == null || left > best)) {
                loudest = p;
                best = left;
            }
        }
        if (loudest != null) hear(loudest.position(), Noise.level(loudest));
    }

    // ---- behaviour ----

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || isNoAi() || !isAlive()) return;
        heardAgo++;
        stateTicks++;
        if (cooldown > 0) cooldown--;
        int swing = entityData.get(ATTACKING);
        if (swing > 0) {
            entityData.set(ATTACKING, swing - 1);
            if (swing == 9) strike();
        }
        listenToPlayers();
        tearWebs();
        boolean moving = position().distanceToSqr(lastPos) > 0.0025;
        lastPos = position();

        switch (state()) {
            case WANDER -> wander();
            case LISTEN -> {
                face(heard);
                if (stateTicks > 34) enter(State.SEEK);
            }
            case SEEK -> {
                go(heard, CREEP, moving);
                if (arrived() || stateTicks > 400) enter(State.SNIFF);
            }
            case CHARGE -> {
                go(heard, RUN, moving);
                if (arrived() && heardAgo > 15 || stateTicks > 400 && heardAgo > 100) enter(State.SNIFF);
            }
            case SNIFF -> {
                if (stateTicks % 60 == 59) playSound(BlindDweller.SNIFF.get(), 1.0F, pitch());
                if (stateTicks > 40 && stateTicks % 40 == 0) { // shuffles about, nose to the ground
                    Vec3 to = LandRandomPos.getPos(this, 4, 2);
                    if (to != null) getNavigation().moveTo(to.x, to.y, to.z, WALK);
                }
                if (stateTicks > 160) enter(State.WANDER);
            }
        }
        if (state() == State.SEEK || state() == State.CHARGE || state() == State.SNIFF) maybeAttack();
        if (state() != State.SEEK && state() != State.CHARGE) {
            stopClimbing();
            standUp();
        }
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

    /** Whoever it runs into after hearing something, it goes for; it does not need to see them. */
    private void maybeAttack() {
        if (cooldown > 0 || entityData.get(ATTACKING) > 0) return;
        ServerPlayer near = within(2.4);
        if (near == null) return;
        boolean loud = Noise.level(near) > 1;
        boolean bumped = distanceTo(near) < 1.25;
        if (!loud && !bumped && !(state() == State.CHARGE && distanceTo(near) < 1.9)) return;
        face(near.position());
        entityData.set(ATTACKING, 16);
        cooldown = 30;
        playSound(BlindDweller.ATTACK.get(), 2.0F, pitch());
    }

    private ServerPlayer within(double range) {
        ServerPlayer found = null;
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            if (p.isSpectator() || p.isCreative() || !p.isAlive() || distanceTo(p) > range) continue;
            if (found == null || distanceTo(p) < distanceTo(found)) found = p;
        }
        return found;
    }

    private void strike() {
        ServerPlayer p = within(2.8);
        if (p != null) doHurtTarget(p);
    }

    // ---- getting there: walk, climb, squeeze through, break ----

    private void go(Vec3 to, double speed, boolean moving) {
        if (to == null || entityData.get(ATTACKING) > 0) return;
        double dx = to.x - getX(), dy = to.y - getY(), dz = to.z - getZ(), flat = Math.sqrt(dx * dx + dz * dz);
        if (digging != null) {
            dig();
            return;
        }
        if (climb(dx, dy, dz, flat, speed)) return;
        if (crawl(to, speed)) return;
        if (stateTicks % 10 == 1 || getNavigation().isDone()) getNavigation().moveTo(to.x, to.y, to.z, speed);
        if (getNavigation().isDone() && flat > 0.5) getMoveControl().setWantedPosition(to.x, to.y, to.z, speed);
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
        if (roofed || flat > 5 || dy < -1.5 || onGround() && dy <= 0.8 || ++climbTicks > 200) {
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
            BlockState at = level().getBlockState(blockPosition().relative(getDirection()));
            if (!at.isAir()) playSound(at.getSoundType().getStepSound(), 1.4F, 0.7F);
        }
        return true;
    }

    private void stopClimbing() {
        entityData.set(CLIMBING, false);
    }

    private boolean open(BlockPos p) {
        return level().getBlockState(p).getCollisionShape(level(), p).isEmpty() && level().getFluidState(p).isEmpty();
    }

    private boolean floor(BlockPos p) {
        return !level().getBlockState(p.below()).getCollisionShape(level(), p.below()).isEmpty();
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
            Path walk = getNavigation().createPath(BlockPos.containing(target), 1);
            if (walk != null && walk.canReach()) return false;
            crawlPath = gapWay(BlockPos.containing(target));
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

    private void standUp() {
        if (getPose() == Pose.SWIMMING && level().noCollision(this,
                super.getDimensions(Pose.STANDING).makeBoundingBox(position()).deflate(1.0E-4))) {
            setPose(Pose.STANDING);
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return pose == Pose.SWIMMING ? CRAWLING : super.getDimensions(pose);
    }

    private boolean breakable(BlockPos p) {
        BlockState s = level().getBlockState(p);
        float hard = s.getDestroySpeed(level(), p);
        return !s.getCollisionShape(level(), p).isEmpty() && hard >= 0 && hard <= 5 && !s.hasBlockEntity();
    }

    /** Something stands between it and the sound: the nearest block in the way. */
    private void startDigging(double dx, double dy, double dz) {
        if (!ForgeEventFactory.getMobGriefingEvent(level(), this)) return;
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
        BlockState s = level().getBlockState(digging);
        int need = Math.max(12, (int) (s.getDestroySpeed(level(), digging) * 18));
        getNavigation().stop();
        face(Vec3.atCenterOf(digging));
        if (digTicks % 8 == 0) {
            playSound(s.getSoundType().getHitSound(), 1.4F, 0.7F);
            entityData.set(ATTACKING, 8); // swings at it; too short to reach the strike frame
        }
        level().destroyBlockProgress(getId(), digging, Math.min(9, ++digTicks * 10 / need));
        if (digTicks >= need) {
            level().destroyBlock(digging, true, this);
            stopDigging();
        }
    }

    private void stopDigging() {
        if (digging != null) level().destroyBlockProgress(getId(), digging, -1);
        digging = null;
    }

    private void tearWebs() {
        if (tickCount % 3 != 0 || !ForgeEventFactory.getMobGriefingEvent(level(), this)) return;
        var box = getBoundingBox().inflate(0.5, 0.1, 0.5);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (level().getBlockState(p).is(Blocks.COBWEB)) level().destroyBlock(p, true, this);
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
        if (hurt && !level().isClientSide && source.getEntity() != null) hear(source.getEntity().position(), 10);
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

    private static final RawAnimation IDLE = loop("idle"), WALKING = loop("walk"), CREEPING = loop("creep"), RUNNING = loop("run"),
            LISTENING = loop("listen"), SNIFFING = loop("sniff"), CLIMB = loop("climb"), CRAWL = loop("crawl"),
            BITE = RawAnimation.begin().thenPlay("attack");

    private static RawAnimation loop(String name) {
        return RawAnimation.begin().thenLoop(name);
    }

    private boolean biting;

    private PlayState animate(AnimationState<Dweller> a) {
        if (entityData.get(ATTACKING) > 0) {
            biting = true;
            return a.setAndContinue(BITE);
        }
        if (biting) {
            a.getController().forceAnimationReset();
            biting = false;
        }
        State s = state();
        if (entityData.get(CLIMBING)) return a.setAndContinue(CLIMB);
        if (getPose() == Pose.SWIMMING) return a.setAndContinue(CRAWL);
        if (a.isMoving()) return a.setAndContinue(s == State.CHARGE ? RUNNING : s == State.SEEK ? CREEPING : WALKING);
        return a.setAndContinue(s == State.LISTEN ? LISTENING : s == State.SNIFF ? SNIFFING : IDLE);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 5, this::animate));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}

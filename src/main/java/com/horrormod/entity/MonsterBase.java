package com.horrormod.entity;

import java.util.List;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import java.util.ArrayList;
import net.minecraft.server.MinecraftServer;
import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.block.Torches;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import java.util.EnumSet;
import com.horrormod.fear.Fear;
import com.horrormod.fear.Learn;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.common.Tags;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The antlered hound. */
public class MonsterBase extends Monster implements GeoEntity {
    /** Forced animation (command, attack, peeking). Empty = choose by movement. */
    private static final EntityDataAccessor<String> ANIM =
            SynchedEntityData.defineId(MonsterBase.class, EntityDataSerializers.STRING);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int animTicks;

    // hunting: once it has seen somebody it does not let go easily
    private static final int SIGHT = 48;
    private static final double SPEED = 1.25; // faster than a sprint: get out of its sight
    private boolean hunted;
    private int lostTicks;
    private ServerPlayer prey;
    private int farTicks;
    private int attackWait;
    private int chaseTicks;
    private int stuckTicks;
    private int pathTicks;
    private int doorTicks;
    private boolean temporary; // brought by an event: disappears when the hunt is over

    private boolean watching;
    private Vec3 stroll;      // an omen that walks past instead of standing
    private int shatterTicks; // its bones are breaking: a moment later it is gone
    private int huntTicks;

    // showing off: a scream in the face, sitting by the bed, the roof of a cave
    private int fright;
    private boolean sitting, onRoof;
    private int roofFall;

    // what the prey does to get away, noted during this hunt
    private final EnumSet<Learn.Tactic> noticed = EnumSet.noneOf(Learn.Tactic.class);
    private final int[] doing = new int[Learn.Tactic.values().length];
    private boolean ambushed;

    // going up after somebody who builds upwards, and squeezing through one-block gaps
    private boolean climbing;
    // client: climbing onto or off a block, spread over STEP ticks instead of the game's instant hop
    private static final int STEP = 12;
    private int stepAge = STEP, stepCount, stepShown;
    private boolean stepUp;
    private float stepRise, lift, liftOld;
    private int stepSlow; // server: it does not sprint while pulling itself up
    final Burrow burrow = new Burrow(this);
    private boolean reaching;
    private int breathIn;

    /** A swipe over the salt line is going on. */
    public boolean reaching() {
        return reaching;
    }

    /** Hunting or sneaking: it keeps its voice down. */
    private boolean quiet() {
        return prey != null || stalking || shadowing || peeking || atWindow || watching;
    }

    @Override
    public void playSound(SoundEvent sound, float volume, float pitch) {
        if (!level().isClientSide && quiet() && (sound == ModSounds.RATTLE.get() || sound == ModSounds.ROAR.get()
                || sound == ModSounds.HURT.get() || sound == ModSounds.ATTACK.get()
                || sound == ModSounds.SCREAMER.get())) return;
        super.playSound(sound, volume, pitch);
    }

    private void breathe() {
        // heard only while it digs its way to somebody, and from where it is
        if (!burrow.active() && !cunning.working() || shatterTicks > 0 || isDeadOrDying()) {
            breathIn = 0;
            return;
        }
        if (--breathIn > 0) return;
        boolean near = prey != null && distanceTo(prey) < 10;
        playSound(ModSounds.BREATH.get(), 1.0F, (near ? 1.05F : 0.93F) + random.nextFloat() * 0.05F);
        breathIn = near ? 52 : 68;
    }

    @Override
    public void makeStuckInBlock(BlockState state, Vec3 slow) {
        if (!state.is(Blocks.COBWEB)) super.makeStuckInBlock(state, slow); // webs do not hold it
    }

    private void tearWebs() {
        if (tickCount % 3 != 0 || !net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(), this)) return;
        var box = getBoundingBox().inflate(0.5, 0.1, 0.5);
        boolean torn = false;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (level().getBlockState(p).is(Blocks.COBWEB)) torn |= level().destroyBlock(p, true, this);
        }
        if (torn && entityData.get(ANIM).isEmpty()) play("attack", 9);
    }

    /** A way on foot or on its belly, without breaking anything. */
    boolean takeWay(ServerPlayer player) {
        List<BlockPos> way = findWay(player, false);
        if (way == null || way.isEmpty()) return false;
        crawlPath = way;
        crawlStep = 0;
        crawlTicks = 0;
        return true;
    }
    boolean prowled; // circling something this tick
    private final Cunning cunning = new Cunning(this);
    private int climbBan, underTicks;
    private List<BlockPos> crawlPath;
    private int crawlStep, crawlTicks;
    private static final EntityDimensions STANDING = EntityDimensions.scalable(0.6F, 1.95F);
    private static final EntityDimensions CRAWLING = EntityDimensions.scalable(0.6F, 0.8F);
    private boolean scripted; // a game in the trap dimension tells it what to do

    public void startScript() {
        scripted = true;
        temporary = true;
        setPersistenceRequired();
        // no idle glances: while searching it must not turn its head to a hidden player by itself
        goalSelector.removeAllGoals(g -> g instanceof LookAtPlayerGoal || g instanceof RandomLookAroundGoal
                || g instanceof WaterAvoidingRandomStrollGoal);
    }

    public boolean scripted() {
        return scripted;
    }

    private int expiry;

    public void expireIn(int ticks) {
        expiry = ticks;
    }

    public boolean hunting() {
        return prey != null;
    }

    public void chase(ServerPlayer player) {
        hunt(player);
    }

    public void loseTrail() {
        prey = null;
        setTarget(null);
        getNavigation().stop();
    }

    /** Every wendigo in every dimension. There is meant to be one. */
    public static List<MonsterBase> all(MinecraftServer server) {
        List<MonsterBase> found = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            found.addAll(level.getEntities(HorrorMod.HOUND.get(), m -> !m.isRemoved() && !m.isDeadOrDying()));
        }
        return found;
    }

    /** In the middle of something: an event must not take it away. */
    public boolean busy() {
        return prey != null || stalking || peeking || atWindow || watching || scripted || shatterTicks > 0
                || fright > 0 || sitting || onRoof || scared > 0 || shadowing;
    }

    /** Shows itself far off, standing or walking past. It never attacks: seen for long enough, it breaks apart. */
    public void startWatch(ServerPlayer player, Vec3 walkTo) {
        temporary = true;
        watching = true;
        victim = player;
        peekTicks = 0;
        seenTicks = 0;
        stroll = walkTo;
        if (walkTo == null) {
            setNoAi(true);
        } else {
            goalSelector.disableControlFlag(Goal.Flag.MOVE);
            goalSelector.disableControlFlag(Goal.Flag.LOOK);
        }
    }

    private void tickWatch() {
        if (victim == null || !victim.isAlive() || victim.level() != level()) {
            discard();
            return;
        }
        peekTicks++;
        if (stroll != null && peekTicks % 10 == 1 && position().distanceToSqr(stroll) > 4) {
            getNavigation().moveTo(stroll.x, stroll.y, stroll.z, 0.45);
        }
        if (stroll == null || getNavigation().isDone()) { // stands and stares
            lookAt(victim, 30, 30);
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        Vec3 to = getEyePosition().subtract(victim.getEyePosition()).normalize();
        if (victim.getLookAngle().dot(to) > 0.93 && victim.hasLineOfSight(this)) seenTicks++;
        boolean near = ((ServerLevel) level()).players().stream().anyMatch(p -> huntable(p) && distanceTo(p) < 14);
        if (seenTicks > 50 || near || peekTicks > 600) shatter();
    }

    /** The way it leaves: bone after bone snaps and it folds into the ground. */
    public void shatter() {
        if (level().isClientSide || isRemoved() || shatterTicks > 0) return;
        cunning.stopDigging();
        shadowing = false;
        shatterTicks = 1;
        scared = move = 0;
        temporary = true;
        learn();
        watching = stalking = peeking = atWindow = sitting = onRoof = false;
        fright = 0;
        setNoGravity(false);
        prey = null;
        setTarget(null);
        getNavigation().stop();
        setNoAi(true);
        setDeltaMovement(Vec3.ZERO);
        climbing = false;
        crawlPath = null;
        play("break", 0);
    }

    /** Right in the face with a scream, and then its bones give way. Harms nobody. */
    public void startFright(ServerPlayer player) {
        temporary = true;
        victim = player;
        fright = 1;
        setNoAi(true);
        play("appear", 0);
    }

    private void tickFright() {
        lookAt(victim, 60, 60);
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        if (fright == 2) playSound(ModSounds.BONES.get(), 2.0F, 0.7F);
        if (fright == 30) { // as the skull comes forward
            playSound(ModSounds.ROAR.get(), 3.0F, 0.85F);
            playSound(ModSounds.SCREAMER.get(), 1.6F, 1.0F);
            com.horrormod.fear.Together.effect(victim, new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, false));
        }
        if (fright++ > 64) shatter();
    }

    /** Sits and looks at whoever has just woken up. */
    public void startSit(ServerPlayer player) {
        temporary = true;
        victim = player;
        sitting = true;
        peekTicks = 0;
        seenTicks = 0;
        setNoAi(true);
        play("sit", 0);
    }

    private boolean lookedAtBy(Player p) {
        Vec3 to = getEyePosition().subtract(p.getEyePosition()).normalize();
        return p.getLookAngle().dot(to) > 0.9 && p.hasLineOfSight(this);
    }

    private void tickSit() {
        lookAt(victim, 4, 30);
        setYHeadRot(getYRot());
        setYBodyRot(getYRot());
        if (++peekTicks % 70 == 30) playSound(ModSounds.RATTLE.get(), 0.7F, 0.7F);
        if (lookedAtBy(victim)) seenTicks++;
        if (seenTicks > 40 || distanceTo(victim) < 2.5) {
            if (Fear.stage(victim) >= 3 && random.nextInt(3) == 0 && huntable(victim)) {
                sitting = false;
                setNoAi(false);
                play("", 0);
                startHunt(victim);
            } else {
                shatter();
            }
        } else if (peekTicks > 600) {
            shatter();
        }
    }

    /** Clings under the roof of a cave, on all fours, upside down. */
    public void startCeiling(ServerPlayer player) {
        temporary = true;
        victim = player;
        onRoof = true;
        peekTicks = 0;
        seenTicks = 0;
        roofFall = 0;
        setNoAi(true);
        setNoGravity(true);
        setPose(Pose.SWIMMING);
        play("ceiling", 0);
    }

    private void tickRoof() {
        peekTicks++;
        if (roofFall > 0) { // dropping down
            if (entityData.get(ANIM).equals("ceiling")) play("", 0);
            if (level().noCollision(this, getBoundingBox().move(0, -0.45, 0))) {
                setPos(getX(), getY() - 0.45, getZ());
                return;
            }
            onRoof = false;
            setNoGravity(false);
            playSound(ModSounds.BONES.get(), 2.0F, 0.7F);
            standUp();
            shatter(); // only a fright: underground it attacks by digging through
            return;
        }
        double dx = victim.getX() - getX(), dz = victim.getZ() - getZ(), flat = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        if (lookedAtBy(victim)) seenTicks++;
        else if (flat > 0.5) { // creeps closer only while nobody looks
            Vec3 step = new Vec3(dx / flat * 0.09, 0, dz / flat * 0.09);
            BlockPos next = BlockPos.containing(getX() + step.x * 6, getY() + 0.4, getZ() + step.z * 6);
            if (open(next) && !open(next.above())) setPos(getX() + step.x, getY(), getZ() + step.z);
        }
        if (peekTicks % 34 == 5) playSound(ModSounds.RATTLE.get(), 1.3F, 1.2F);
        if (seenTicks > 30 || flat < 4) roofFall = 1;
        else if (peekTicks > 500) discard();
    }

    // ---- learning

    private int learned(Learn.Tactic t) {
        return prey == null || scripted ? 0 : Learn.level(prey, t);
    }

    private void see(Learn.Tactic t, boolean now, int enough) {
        if (now && ++doing[t.ordinal()] > enough) noticed.add(t);
    }

    private void observe() {
        see(Learn.Tactic.PILLAR, prey.getY() - getY() > 2.5 && distanceTo(prey) < 10, 20);
        see(Learn.Tactic.HOUSE, tickCount % 5 == 0 && !level().canSeeSky(prey.blockPosition().above())
                && !hasLineOfSight(prey), 6);
        see(Learn.Tactic.GAP, prey.getPose() == Pose.SWIMMING && !prey.isInWater(), 10);
        see(Learn.Tactic.RUN, prey.isSprinting() && distanceTo(prey) > 10, 60);
    }

    private void learn() {
        if (prey != null) noticed.forEach(t -> Learn.add(prey, t));
        noticed.clear();
        java.util.Arrays.fill(doing, 0);
    }

    /** What it does differently once it knows the trick. */
    private void outwit(double dy, double flat) {
        boolean grief = net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(), this);
        if (grief && learned(Learn.Tactic.PILLAR) > 0 && dy > 1.5 && dy < 4.5 && flat < 2.5 && tickCount % (28 - 3 * learned(Learn.Tactic.PILLAR)) == 0) {
            BlockPos under = prey.getOnPos();
            BlockState state = level().getBlockState(under);
            if (Activity.cheap(state) || Activity.natural(state)) level().destroyBlock(under, true);
        }
        if (grief && learned(Learn.Tactic.HOUSE) > 1 && horizontalCollision && tickCount % 20 == 0) {
            BlockPos glass = blockPosition().relative(getDirection()).above();
            BlockState state = level().getBlockState(glass);
            if (com.horrormod.fear.Glass.is(state)) com.horrormod.fear.Glass.hit((ServerLevel) level(), glass, this);
        }
        if (!ambushed && learned(Learn.Tactic.RUN) > 0 && !com.horrormod.fear.Ward.guarded(prey)
                && prey.isSprinting() && distanceTo(prey) > 18
                && !hasLineOfSight(prey)) {
            Vec3 ahead = prey.position().add(Vec3.directionFromRotation(0, prey.getYRot()).scale(14));
            for (int up = 4; up >= -4; up--) {
                BlockPos p = BlockPos.containing(ahead.x, prey.getY() + up, ahead.z);
                Vec3 spot = Vec3.atBottomCenterOf(p);
                if (!floor(p) || !level().noCollision(this, STANDING.makeBoundingBox(spot))) continue;
                if (level().clip(new ClipContext(prey.getEyePosition(), spot.add(0, 1.6, 0), ClipContext.Block.VISUAL,
                        ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS) continue; // not before their eyes
                ambushed = true;
                setPos(spot.x, spot.y, spot.z);
                playSound(ModSounds.ROAR.get(), 3.0F, 0.9F);
                break;
            }
        }
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return pose == Pose.SWIMMING ? CRAWLING.scale(getScale()) : super.getDefaultDimensions(pose);
    }

    private boolean canStand() {
        return level().noCollision(this, STANDING.makeBoundingBox(position()).deflate(1.0E-4));
    }

    void standUp() {
        if (getPose() == Pose.SWIMMING && canStand()) setPose(Pose.STANDING);
    }

    void stopClimbing() {
        climbing = false;
        if (entityData.get(ANIM).equals("climb")) play("", 0);
    }

    /** One tick of going up a pillar or a wall. False when it is not climbing. */
    private boolean climb(double dx, double dy, double dz, double flat) {
        if (climbBan > 0) {
            climbBan--;
            return false;
        }
        boolean above = dy > 1.8 && flat < 6;
        if (!climbing) {
            if (!above) {
                underTicks = 0;
                return false;
            }
            if (!horizontalCollision) { // walk up to the foot of it first
                if (++underTicks > 60) { // nothing to climb here: look for stairs instead
                    underTicks = 0;
                    climbBan = 100;
                    return false;
                }
                getNavigation().stop();
                getMoveControl().setWantedPosition(getX() + dx, getY(), getZ() + dz, SPEED);
                return true;
            }
            climbing = true;
            underTicks = 0;
        }
        boolean roofed = verticalCollision && !verticalCollisionBelow && dy > 1.2;
        if (roofed && !scripted && cunning.digAbove()) {
            setDeltaMovement(0, 0, 0);
            return true;
        }
        if (roofed) climbBan = 100; // an overhang: try another way for a while
        if (roofed || flat > 4 || dy < -1.5 || onGround() && dy <= 0.6) {
            stopClimbing();
            return false;
        }
        getNavigation().stop();
        double push = flat > 0.1 ? 0.1 / flat : 0;
        setDeltaMovement(dx * push, dy > 1.0 ? 0.13 : 0.0, dz * push); // hangs just below and strikes
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        fallDistance = 0;
        if (entityData.get(ANIM).isEmpty()) play("climb", 0);
        if (tickCount % 8 == 0) climbSound();
        return true;
    }

    @Override
    protected float nextStep() {
        return moveDist + 1.5F; // long strides: fewer, heavier steps
    }

    /** Heavy hooves. Much softer while it sneaks up. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ModSounds.STEP.get(), stalking ? 0.3F : 1.4F, 0.94F + random.nextFloat() * 0.08F);
    }

    /** The sound of the block it is going up: the one it clings to, in front of it or beside it. */
    private void climbSound() {
        BlockPos at = blockPosition();
        List<BlockPos> spots = new ArrayList<>(List.of(at, at.relative(getDirection()), at.above().relative(getDirection())));
        for (Direction side : Direction.Plane.HORIZONTAL) spots.add(at.relative(side));
        spots.add(at.below());
        if (prey != null) spots.add(prey.getOnPos()); // the underside of what they stand on
        for (BlockPos p : spots) {
            BlockState state = level().getBlockState(p);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            playSound(state.getSoundType(level(), p, this).getStepSound(), 1.6F, 0.7F + random.nextFloat() * 0.15F);
            return;
        }
    }

    private boolean open(BlockPos p) {
        return level().getBlockState(p).getCollisionShape(level(), p).isEmpty() && level().getFluidState(p).isEmpty();
    }

    private boolean floor(BlockPos p) {
        return !level().getBlockState(p.below()).getCollisionShape(level(), p.below()).isEmpty();
    }

    /** A way to the prey that leads through at least one gap only one block high; null if there is none. */
    private List<BlockPos> findWay(ServerPlayer player, boolean onlyGaps) {
        BlockPos start = blockPosition(), goal = player.blockPosition();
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
                return low || !onlyGaps ? way : null;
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

    /** Follows that way, dropping onto its belly where the ceiling is low. */
    private boolean crawl(double flat, double dy) {
        if (crawlPath == null) {
            if (tickCount % 10 != 0 || flat > 16 || Math.abs(dy) > 5 || straightWayTo(prey)) return false;
            crawlPath = findWay(prey, true);
            crawlStep = 0;
            crawlTicks = 0;
            if (crawlPath == null) return false;
        }
        if (crawlStep < crawlPath.size()) {
            Vec3 next = Vec3.atBottomCenterOf(crawlPath.get(crawlStep));
            double ox = next.x - getX(), oz = next.z - getZ();
            if (ox * ox + oz * oz < 0.05 && Math.abs(next.y - getY()) < 0.7) {
                crawlStep++;
                crawlTicks = 0;
            }
        }
        if (crawlStep >= crawlPath.size() || ++crawlTicks > 40) { // there, or stuck
            crawlPath = null;
            standUp();
            return false;
        }
        BlockPos cell = crawlPath.get(crawlStep);
        boolean low = !open(cell.above()) || !open(blockPosition().above());
        if (low) setPose(Pose.SWIMMING);
        else standUp();
        getNavigation().stop();
        getMoveControl().setWantedPosition(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5,
                getPose() == Pose.SWIMMING ? creep() : pace());
        if (low && tickCount % 9 == 0) playSound(SoundEvents.GRAVEL_STEP, 0.8F, 0.5F);
        return true;
    }

    private void tickShatter() {
        ServerLevel level = (ServerLevel) level();
        shatterTicks++;
        if (shatterTicks % 10 == 3) playSound(ModSounds.BONES.get(), 3.0F, 0.9F + random.nextFloat() * 0.2F);
        if (shatterTicks % 5 == 3 && shatterTicks < 30) { // in step with the snaps of the animation
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()),
                    getX(), getY() + 2.0 - shatterTicks * 0.05, getZ(), 14, 0.3, 0.4, 0.3, 0.05);
        }
        if (shatterTicks < 37) return;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.3, getZ(), 20, 0.5, 0.2, 0.5, 0.01);
        discard();
    }

    // peeking from behind a tree
    private boolean peeking;
    private int peekTicks;
    private int seenTicks;
    private String side = "right";
    private ServerPlayer victim;

    // looking in through a window
    private boolean atWindow;
    private Vec3 pane;

    // sneaking up from behind
    private boolean stalking;
    private int stalkTicks;
    private int windup;

    public MonsterBase(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true); // paths lead through closed doors
    }

    public static AttributeSupplier.Builder attributes(double health, double damage) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, 0.31)
                .add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.STEP_HEIGHT, 1.0); // a ledge must not stop the chase
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Chase());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ANIM, "");
    }

    String animation() {
        return entityData.get(ANIM);
    }

    /** ticks of 0 keeps the animation until it is replaced. */
    public void play(String name, int ticks) {
        entityData.set(ANIM, name);
        animTicks = ticks;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        play("attack", 14);
        playSound(ModSounds.ATTACK.get(), 1.2F, 1.0F);
        return super.doHurtTarget(target);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return stalking || shadowing || peeking || atWindow || watching || shatterTicks > 0 ? null : ModSounds.RATTLE.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.DEATH.get();
    }

    public void startPeek(ServerPlayer player, String side) {
        this.peeking = true;
        this.side = side;
        this.victim = player;
        this.peekTicks = 0;
        setNoAi(true);
        play("peek_out_" + side, 0);
    }

    public void startWindow(ServerPlayer player, Vec3 glass) {
        atWindow = true;
        victim = player;
        pane = glass;
        peekTicks = 0;
        seenTicks = 0;
        setNoAi(true);
        play("window", 0);
    }

    /** Clicks, taps on the glass, stares; gone after being looked at for a few seconds. */
    private int breakIn; // ticks since it started on the glass
    private boolean comesIn;
    private Vec3 from, sill, inward, landing;

    /** The command: this one always comes through. */
    public void comesThrough() {
        comesIn = true;
    }

    private void tickWindow() {
        if (victim == null || !victim.isAlive() || victim.level() != level()) {
            discard();
            return;
        }
        if (breakIn > 0) {
            tickBreakIn();
            return;
        }
        peekTicks++;
        if (peekTicks == 20) playSound(ModSounds.RATTLE.get(), 1.2F, 0.9F);
        if (peekTicks == 80 || peekTicks == 88 || peekTicks == 96) {
            if (peekTicks == 88) {
                level().playSound(null, BlockPos.containing(pane), SoundEvents.GLASS_HIT, getSoundSource(), 1.4F, 0.6F);
            } else {
                com.horrormod.fear.Glass.tap((ServerLevel) level(), BlockPos.containing(pane), this);
            }
        }
        Vec3 eye = victim.getEyePosition();
        if (victim.getLookAngle().dot(pane.subtract(eye).normalize()) > 0.93) seenTicks++;
        boolean cameOut = level().canSeeSky(victim.blockPosition().above());
        if (seenTicks > 40 || cameOut || comesIn && peekTicks > 200) { // seen: once in five it comes through the glass
            if (!comesIn && random.nextInt(5) != 0) {
                shatter();
                return;
            }
            if (!cameOut && net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(), this)) {
                breakIn = 1;
                Vec3 to = pane.subtract(position());
                inward = Math.abs(to.x) > Math.abs(to.z) ? new Vec3(Math.signum(to.x), 0, 0)
                        : new Vec3(0, 0, Math.signum(to.z));
                playSound(ModSounds.ROAR.get(), 2.0F, 1.1F);
                play("window_break", 0);
            } else {
                huntFromWindow();
            }
        } else if (peekTicks > 400) {
            discard();
        }
    }

    /** Four blows on the glass, then over the sill and inside; only then the chase. */
    private void tickBreakIn() {
        ServerLevel level = (ServerLevel) level();
        BlockPos glass = BlockPos.containing(pane);
        int k = breakIn++;
        float yaw = (float) Math.toDegrees(Math.atan2(inward.z, inward.x)) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        if (k == 4 || k == 22) {
            level.playSound(null, glass, SoundEvents.GLASS_HIT, getSoundSource(), 1.8F, 0.5F);
        } else if (k == 13) {
            com.horrormod.fear.Glass.hit(level, glass, this);
        } else if (k == 31) {
            BlockPos low = glass;
            while (glass.getY() - low.getY() < 2 && com.horrormod.fear.Glass.is(level.getBlockState(low.below()))) {
                low = low.below();
            }
            for (int up = 0; up <= glass.getY() - low.getY() + 1; up++) com.horrormod.fear.Glass.burst(level, low.above(up), this);
            from = position();
            sill = new Vec3(glass.getX() + 0.5, low.getY(), glass.getZ() + 0.5);
            BlockPos in = BlockPos.containing(sill.add(inward));
            for (int down = 0; down < 3 && free(in.below()); down++) in = in.below();
            landing = free(in) ? Vec3.atBottomCenterOf(in) : sill;
            noPhysics = true;
            play("window_climb", 0);
        } else if (k > 31) {
            double t = Math.min(1, (k - 31) / 28.0);
            Vec3 before = sill.subtract(inward.scale(0.5)), after = sill.add(inward.scale(0.4));
            Vec3 at = t < 0.35 ? from.lerp(before, t / 0.35)
                    : t < 0.65 ? before.lerp(after, (t - 0.35) / 0.3) : after.lerp(landing, (t - 0.65) / 0.35);
            setPos(at.x, at.y, at.z);
            setDeltaMovement(Vec3.ZERO);
            if (k == 38) playSound(ModSounds.RATTLE.get(), 1.4F, 0.8F);
            if (t >= 1) {
                noPhysics = false;
                breakIn = 0;
                huntFromWindow();
            }
        }
    }

    private boolean free(BlockPos p) {
        return level().getBlockState(p).getCollisionShape(level(), p).isEmpty();
    }

    private void huntFromWindow() {
        atWindow = false;
        setNoAi(false);
        play("", 0);
        startHunt(victim);
        noReach = -40; // it chases first; walls go only if they keep it running round them
    }

    /** Creep up behind the player; if anybody notices, the haze falls and the chase begins. */
    public void startStalk(ServerPlayer player) {
        temporary = true;
        stalking = true;
        stalkTicks = 0;
        windup = 0;
        victim = player;
        // switch off the normal brain: only this behaviour steers now (navigation still works)
        goalSelector.disableControlFlag(Goal.Flag.MOVE);
        goalSelector.disableControlFlag(Goal.Flag.LOOK);
        setTarget(null);
    }

    private boolean shadowing;
    private int shadowTicks, watched;

    public boolean shadowing() {
        return shadowing;
    }

    /** Follows far behind, hides when looked at, and closes in when the player is busy. */
    public void startShadow(ServerPlayer player) {
        temporary = true;
        shadowing = true;
        shadowTicks = 0;
        watched = 0;
        victim = player;
        goalSelector.disableControlFlag(Goal.Flag.MOVE);
        goalSelector.disableControlFlag(Goal.Flag.LOOK);
        setTarget(null);
    }

    private void tickShadow() {
        if (victim == null || !victim.isAlive() || victim.level() != level() || ++shadowTicks > 1800
                || victim.isCreative() || victim.isSpectator()) {
            shatter();
            return;
        }
        double far = distanceTo(victim);
        boolean seen = lookedAtBy(victim);
        watched = seen ? watched + 1 : Math.max(0, watched - 1);
        if (far < 7 || watched > 70) { // no hiding from that
            shatter();
            return;
        }
        getLookControl().setLookAt(victim);
        if (seen) { // behind something, quickly
            if (watched > 8 && (getNavigation().isDone() || watched % 20 == 9)) {
                Vec3 spot = cover();
                if (spot != null) getNavigation().moveTo(spot.x, spot.y, spot.z, 1.3);
            }
            return;
        }
        if (shadowTicks % 10 == 1) {
            if (far > 22) getNavigation().moveTo(victim, far > 34 ? 1.1 : 0.6);
            else if (far < 14) {
                Vec3 away = DefaultRandomPos.getPosAway(this, 10, 4, victim.position());
                if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 0.7);
            } else getNavigation().stop();
        }
        if (shadowTicks % 200 == 100) playSound(ModSounds.RATTLE.get(), 0.8F, 0.8F);
        // head down over a chest or a block: that is the moment
        boolean busy = victim.containerMenu != victim.inventoryMenu || com.horrormod.fear.Noise.working(victim);
        if (shadowTicks > 100 && (busy || shadowTicks > 900) && Fear.stage(victim) >= 2) {
            shadowing = false;
            startStalk(victim);
        }
    }

    /** A spot close by that the player cannot see. */
    private Vec3 cover() {
        for (int i = 0; i < 30; i++) {
            Vec3 spot = DefaultRandomPos.getPos(this, 8, 3);
            if (spot == null || spot.distanceTo(victim.position()) < 10) continue;
            if (level().clip(new ClipContext(victim.getEyePosition(), spot.add(0, 1.6, 0), ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) return spot;
        }
        return null;
    }

    /** Something made a noise: it goes to look. */
    public void hear(Vec3 at) {
        if (!busy() && !isNoAi()) getNavigation().moveTo(at.x, at.y, at.z, 0.9);
    }

    private long rattled = -1000;

    /** Somebody is talking: an idle one comes to the voice, and one that is hunting them does not lose them. */
    public void hearVoice(ServerPlayer player, boolean shout) {
        if (isNoAi() || isDeadOrDying() || shatterTicks > 0) return;
        if (prey != null) {
            if (prey == player) lostTicks = 0;
            return;
        }
        if (busy()) return;
        getNavigation().moveTo(player.getX(), player.getY(), player.getZ(), shout ? 1.2 : 0.8);
        if (level().getGameTime() - rattled > 100) {
            rattled = level().getGameTime();
            playSound(ModSounds.RATTLE.get(), 1.6F, shout ? 1.1F : 0.85F);
        }
    }

    /** Comes running straight at the player. */
    public void startHunt(ServerPlayer player) {
        temporary = true;
        hunt(player);
    }

    /** In a mine it never steps out behind anybody: it digs to them, and they can hear it coming. */
    public boolean startTunnel(ServerPlayer player) {
        startHunt(player);
        setPose(Pose.SWIMMING);
        return burrow.startDeep(player);
    }

    /** Out of the rock: it rears and roars first, which is the time to run. */
    void emerge() {
        play("howl", 50);
        level().playSound(null, blockPosition(), ModSounds.ROAR.get(), getSoundSource(), 2.5F, 0.9F);
    }

    private void endStalk() {
        stalking = false;
        goalSelector.enableControlFlag(Goal.Flag.MOVE);
        goalSelector.enableControlFlag(Goal.Flag.LOOK);
        play("", 0);
    }

    /** Appears face to face, roars, and only then moves. */
    public void startAmbush(ServerPlayer player) {
        startStalk(player);
        windup = 55;
        play("appear", 55);
        playSound(ModSounds.ROAR.get(), 3.0F, 1.0F);
    }

    private void hunt(ServerPlayer player) {
        if (prey != player && !scripted) Learn.meet(player);
        if (prey != player) cunning.reset();
        prey = player;
        farTicks = 0;
        chaseTicks = 0;
        setTarget(player);
        playSound(ModSounds.ROAR.get(), 2.5F, 1.0F);
    }

    private void tickStalk() {
        stalkTicks++;
        if (victim == null || !victim.isAlive() || victim.level() != level() || stalkTicks > 1200) {
            discard();
            return;
        }
        if (windup > 0) { // noticed: a short head start for the player
            getNavigation().stop();
            getLookControl().setLookAt(victim);
            if (--windup == 0) {
                endStalk();
                hunt(victim);
            }
            return;
        }
        ServerPlayer witness = findWitness();
        if (witness != null) {
            burrow.stop();
            noticed(witness);
            return;
        }
        if (distanceTo(victim) < 2.8 && hasLineOfSight(victim)) { // got there unnoticed: bite, then fight normally
            burrow.stop();
            endStalk();
            hunt(victim);
            doHurtTarget(victim);
            return;
        }
        if (burrow.active()) return;
        if (stalkTicks % 20 == 11) {
            var route = getNavigation().createPath(victim, 1);
            if ((route == null || !route.canReach()) && burrow.start(victim)) return;
        }
        if (!entityData.get(ANIM).equals("stalk")) play("stalk", 0);
        if (stalkTicks % 90 == 30) playSound(ModSounds.RATTLE.get(), 0.6F, 1.0F);
        if (stalkTicks % 10 == 1) getNavigation().moveTo(victim, 0.55);
        getLookControl().setLookAt(victim);
    }

    /** Any player, the victim or somebody else, who has the deer on screen. */
    private ServerPlayer findWitness() {
        if (stalkTicks < 20) return null;
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            if (p.isSpectator() || !p.isAlive() || distanceTo(p) > 32) continue;
            Vec3 to = position().add(0, getBbHeight() * 0.6, 0).subtract(p.getEyePosition()).normalize();
            if (p.getLookAngle().dot(to) > 0.64 && p.hasLineOfSight(this)) return p;
        }
        return null;
    }

    /** Noticed: Morok for 5 seconds on everyone nearby, it rises with a roar and then gives chase. */
    private void noticed(ServerPlayer witness) {
        ServerLevel level = (ServerLevel) level();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            if (p != witness && p != victim && distanceTo(p) > 48) continue;
            p.addEffect(new MobEffectInstance(HorrorMod.MOROK, 100, 0, false, false, true));
            level.sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1.2, p.getZ(),
                    35, 1.2, 1.0, 1.2, 0.01); // few: particles near the camera are costly
        }
        level.playSound(null, witness.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, getSoundSource(), 2.0F, 0.8F);
        windup = 80;
        play("howl", 80);
        playSound(ModSounds.ROAR.get(), 2.5F, 0.9F);
    }

    private int scared, wetTicks;
    private Vec3 dreaded; // where the water was

    // ---- water, the one thing it fears

    private boolean watchForWater() {
        if (scripted || scared > 0 || shatterTicks > 0 || isDeadOrDying()) return false;
        ServerPlayer who = prey != null ? prey : victim;
        boolean wet = isInWater() || who != null && who.isAlive() && who.level() == level() && who.isInWater()
                && distanceTo(who) < 48;
        wetTicks = wet ? wetTicks + 1 : 0;
        if (wetTicks < 8) return false;
        dreaded = isInWater() ? position() : who.position();
        learn();
        watching = stalking = peeking = atWindow = sitting = onRoof = false;
        fright = move = 0;
        shadowing = false;
        cunning.stopDigging();
        prey = null;
        victim = null;
        setTarget(null);
        setNoAi(false);
        setNoGravity(false);
        goalSelector.enableControlFlag(Goal.Flag.MOVE);
        goalSelector.enableControlFlag(Goal.Flag.LOOK);
        stopClimbing();
        crawlPath = null;
        standUp();
        getNavigation().stop();
        temporary = true;
        scared = 1;
        play("howl", 45);
        playSound(ModSounds.HURT.get(), 3.0F, 0.7F);
        return true;
    }

    private void tickScared() {
        scared++;
        if (scared > 20 && (scared % 10 == 1 || getNavigation().isDone())) {
            Vec3 to = DefaultRandomPos.getPosAway(this, 20, 7, dreaded);
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, pace());
        }
        if (scared > 80) shatter();
    }

    // ---- the dash and the pounce

    private int move, moveTicks, dashWait = 60, pounceWait = 100, thrownTicks;
    private Vec3 aim = Vec3.ZERO, preyStep = Vec3.ZERO, preyWas;
    private ServerPlayer thrown;

    private boolean startMove(double flat, double dy) {
        if (scripted || !onGround() || getPose() == Pose.SWIMMING || Math.abs(dy) > 3 || !hasLineOfSight(prey)) return false;
        if (pounceWait == 0 && flat > 4 && flat < 11) move = 3;
        else if (dashWait == 0 && flat > 6 && flat < 16 && straightWayTo(prey)) move = 1;
        else return false;
        moveTicks = 0;
        getNavigation().stop();
        play("windup", 0);
        playSound(ModSounds.ATTACK.get(), 2.0F, move == 1 ? 0.6F : 0.8F); // the warning
        return true;
    }

    private void endMove() {
        if (move == 1 || move == 2) dashWait = 160;
        else pounceWait = 200;
        move = 0;
        play("", 0);
    }

    private void tickMove(double dx, double dz, double dy, double flat) {
        moveTicks++;
        getNavigation().stop();
        if (move == 1 || move == 3) { // coiling up, eyes on the prey
            float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
            int skill = learned(Learn.Tactic.DODGE);
            if (moveTicks < (move == 1 ? 12 : 14) - skill) return;
            // knows you step aside: aims where you are heading
            double lead = Math.min(5, skill) * 1.6;
            double ax = dx + preyStep.x * lead, az = dz + preyStep.z * lead, length = Math.max(0.1, Math.hypot(ax, az));
            aim = new Vec3(ax / length, 0, az / length);
            if (move == 1) {
                move = 2;
                play("dash", 0);
                playSound(ModSounds.ROAR.get(), 2.0F, 1.3F);
            } else {
                move = 4;
                play("pounce", 0);
                double speed = Math.max(0.45, Math.min(1.1, flat / 10));
                aim = aim.scale(speed);
                setDeltaMovement(aim.x, 0.5 + Math.max(0, Math.min(0.3, dy * 0.12)), aim.z);
                playSound(ModSounds.SCREAMER.get(), 1.2F, 1.3F);
            }
            moveTicks = 0;
            return;
        }
        boolean close = flat < 2.0 && Math.abs(dy) < 2.5
                && !com.horrormod.fear.Ward.saltBetween(level(), position(), prey.position())
                && com.horrormod.fear.Ward.totem(level(), prey.blockPosition()) == null;
        if (move == 2) { // straight ahead: step aside and it goes past
            setDeltaMovement(aim.x * 0.85, getDeltaMovement().y, aim.z * 0.85);
            if (moveTicks % 3 == 0) playSound(SoundEvents.GRAVEL_BREAK, 1.5F, 0.6F);
            if (close) {
                if (prey.hurt(damageSources().mobAttack(this), 6)) {
                    prey.knockback(0.9, -aim.x, -aim.z);
                    prey.hurtMarked = true;
                }
                if (prey == null || shatterTicks > 0) return;
                attackWait = 20;
                endMove();
            } else if (moveTicks > 16 || horizontalCollision) {
                if (moveTicks > 16) noticed.add(Learn.Tactic.DODGE);
                endMove();
            }
            return;
        }
        setDeltaMovement(aim.x, getDeltaMovement().y, aim.z); // in the air
        if (close) {
            throwPrey(prey);
            if (prey == null || shatterTicks > 0) return;
            setDeltaMovement(aim.x * 0.2, getDeltaMovement().y, aim.z * 0.2);
            attackWait = 30;
            endMove();
        } else if (moveTicks > 4 && onGround() || moveTicks > 30) {
            noticed.add(Learn.Tactic.DODGE);
            endMove();
        }
    }

    /** Flings the prey into the nearest wall there is. */
    private void throwPrey(ServerPlayer player) {
        // the amulet takes the blow: nothing is thrown anywhere
        if (!player.hurt(damageSources().mobAttack(this), 5) || shatterTicks > 0) return;
        if (player.isPassenger()) player.stopRiding();
        Vec3 best = null;
        double near = 11;
        for (int i = 0; i < 16; i++) {
            Vec3 d = new Vec3(Math.cos(i * Math.PI / 8), 0, Math.sin(i * Math.PI / 8));
            for (double r = 1; r < near; r += 0.5) {
                Vec3 p = player.position().add(d.scale(r));
                if (open(BlockPos.containing(p.x, p.y + 0.4, p.z)) && open(BlockPos.containing(p.x, p.y + 1.4, p.z))) continue;
                best = d;
                near = r;
                break;
            }
        }
        if (best == null) { // open ground: simply thrown away from it
            best = aim.normalize();
            near = 6;
        } else {
            thrown = player;
            thrownTicks = 0;
        }
        double speed = Math.min(2.2, 0.35 + near * 0.18);
        player.setDeltaMovement(best.x * speed, 0.42, best.z * speed);
        player.hurtMarked = true;
        playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2.0F, 0.6F);
    }

    private void tickThrown() {
        if (thrown == null) return;
        if (++thrownTicks > 25 || !thrown.isAlive() || thrown.level() != level()) {
            thrown = null;
            return;
        }
        if (level().noCollision(thrown, thrown.getBoundingBox().inflate(0.2, -0.15, 0.2))) return;
        thrown.invulnerableTime = 0;
        thrown.hurt(damageSources().mobAttack(this), 4);
        level().playSound(null, thrown.blockPosition(), ModSounds.BONES.get(), getSoundSource(), 1.8F, 1.2F);
        ((ServerLevel) level()).sendParticles(ParticleTypes.POOF, thrown.getX(), thrown.getY() + 1, thrown.getZ(),
                20, 0.3, 0.5, 0.3, 0.05);
        thrown = null;
    }

    private void stepVisual() {
        double rise = getY() - yo;
        liftOld = lift;
        if (stepAge < STEP) stepAge++;
        if (!entityData.get(ANIM).isEmpty() || isInWater() || isDeadOrDying()) {
            stepAge = STEP;
        } else if (Math.abs(rise) > 0.07 && Math.abs(rise) <= 1.2) {
            boolean up = rise > 0;
            if (stepAge < STEP && up == stepUp && stepAge <= 4) {
                stepRise += (float) rise;
            } else {
                if (stepAge >= STEP || up != stepUp) stepCount++;
                stepRise = lift + (float) rise;
                stepAge = 0;
                stepUp = up;
            }
            stepRise = Math.max(-1.2F, Math.min(1.2F, stepRise));
        }
        lift = stepAge < STEP ? stepRise * held(stepAge / (float) STEP) : 0;
    }

    /** How much of the step the body has not made yet. */
    private static float held(float p) {
        float x = Math.max(0, Math.min(1, (p - 0.15F) / 0.7F));
        return 1 - x * x * (3 - 2 * x);
    }

    /** How far below its real place the client draws it, in blocks. */
    public float lift(float partial) {
        return liftOld + (lift - liftOld) * partial;
    }

    @Override
    public void move(net.minecraft.world.entity.MoverType type, Vec3 by) {
        if (stepSlow > 0 && !level().isClientSide && !climbing) by = new Vec3(by.x * 0.35, by.y, by.z * 0.35);
        super.move(type, by);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            stepVisual();
            return;
        }
        if (stepSlow > 0) stepSlow--;
        if (!climbing && entityData.get(ANIM).isEmpty() && getY() - yo > 0.6 && getY() - yo <= 1.2) stepSlow = 9;
        if (expiry > 0 && --expiry == 0) shatter();
        if (entityData.get(ANIM).equals("prowl") && !prowled) play("", 0);
        prowled = false;
        if (!scripted && shatterTicks == 0 && !isNoAi()) wards();
        breathe();
        tearWebs();
        if (burrow.active()) {
            if (shatterTicks > 0 || isNoAi() || prey == null && !stalking) burrow.stop();
            else burrow.tick(prey != null ? prey : victim);
        }
        leavePrints();
        if (prey == null) {
            if (climbing) stopClimbing();
            crawlPath = null;
            if (!isNoAi() && !burrow.active()) standUp();
        }
        if (animTicks > 0 && --animTicks == 0 && !peeking && !atWindow) entityData.set(ANIM, "");
        tickThrown();
        watchForWater();
        if (shatterTicks > 0) tickShatter();
        else if (scared > 0) tickScared();
        else if (fright > 0 || sitting || onRoof) {
            if (victim == null || !victim.isAlive() || victim.level() != level()) discard();
            else if (fright > 0) tickFright();
            else if (sitting) tickSit();
            else tickRoof();
        } else if (watching) tickWatch();
        else if (peeking) tickPeek();
        else if (atWindow) tickWindow();
        else if (isDeadOrDying()) return;
        else if (stalking) tickStalk();
        else if (shadowing) tickShadow();
        else if (!isNoAi()) tickBehaviour();
    }

    private int saltWait, wardTicks, trapped;

    /** Salt and the ward post stop it where it is; a trap holds it. */
    private void wards() {
        if (saltWait > 0) saltWait--;
        if (trapped > 0) {
            trapped--;
            stay();
            return;
        }
        BlockPos jaws = blockPosition();
        BlockState there = level().getBlockState(jaws);
        if (there.getBlock() instanceof com.horrormod.block.BearTrapBlock
                && there.getValue(com.horrormod.block.BearTrapBlock.ARMED)) {
            com.horrormod.block.BearTrapBlock.snap(level(), jaws, there);
            trapped = 100;
            if (move != 0) endMove();
            stopClimbing();
            play("howl", 60);
            playSound(ModSounds.HURT.get(), 3.0F, 0.8F);
            stay();
            return;
        }
        Vec3 before = new Vec3(xo, yo, zo);
        double half = 0.25;
        BlockPos salt = com.horrormod.fear.Ward.saltUnder(level(), position(), half);
        if (salt != null && com.horrormod.fear.Ward.saltUnder(level(), before, half) == null) {
            if (com.horrormod.fear.Ward.saltUnder(level(), new Vec3(getX(), getY(), zo), half) == null) {
                setPos(getX(), getY(), zo);
            } else if (com.horrormod.fear.Ward.saltUnder(level(), new Vec3(xo, getY(), getZ()), half) == null) {
                setPos(xo, getY(), getZ());
            } else {
                setPos(xo, getY(), zo);
                stay();
            }
            BlockState line = level().getBlockState(salt);
            if (saltWait == 0 && line.getBlock() instanceof com.horrormod.block.SaltBlock) {
                saltWait = 60; // three tries and this spot is open
                com.horrormod.block.SaltBlock.wear((ServerLevel) level(), salt, line);
            }
        }
        if (tickCount % 5 == 0) {
            warded = com.horrormod.fear.Ward.totem(level(), blockPosition());
            if (prey != null && com.horrormod.fear.Ward.totem(level(), prey.blockPosition()) != null) wardTicks += 5;
        }
        if (warded != null) {
            Vec3 post = Vec3.atBottomCenterOf(warded);
            double now = position().subtract(post).horizontalDistanceSqr();
            if (now < before.subtract(post).horizontalDistanceSqr()) { // not one step closer
                setPos(xo, getY(), zo);
                stay();
                wardTicks++;
            }
        }
        if (wardTicks > 900) { // three quarters of a minute, and it has had enough
            wardTicks = 0;
            shatter();
        }
    }

    private BlockPos warded;

    private void stay() {
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        getNavigation().stop();
    }

    private Vec3 lastPrint;
    private boolean leftFoot;

    /** A print every couple of blocks, left and right in turn. */
    private void leavePrints() {
        if (!onGround() || isInWater() || isInvisible() || isDeadOrDying()) return;
        if (lastPrint == null) { lastPrint = position(); return; }
        double dx = getX() - lastPrint.x, dz = getZ() - lastPrint.z;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.8) return;
        lastPrint = position();
        if (length > 6) return; // it was moved, not walking
        leftFoot = !leftFoot;
        double side = leftFoot ? 0.4 : -0.4;
        BlockPos p = BlockPos.containing(getX() - dz / length * side, getY() + 0.1, getZ() + dx / length * side);
        var there = level().getBlockState(p);
        var print = HorrorMod.HOOFPRINT.get().defaultBlockState().setValue(
                net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING,
                net.minecraft.core.Direction.getNearest(dx, 0, dz));
        if ((there.isAir() || there.is(net.minecraft.world.level.block.Blocks.SHORT_GRASS))
                && print.canSurvive(level(), p)) level().setBlock(p, print, 3);
    }

    private boolean huntable(Player p) {
        return p.isAlive() && p.level() == level() && !p.isCreative() && !p.isSpectator();
    }

    /** The nearest player it can see; light does not stop it. */
    private ServerPlayer findPrey() {
        ServerPlayer best = null;
        double score = 1e9;
        List<ServerPlayer> everybody = ((ServerLevel) level()).players();
        for (ServerPlayer p : everybody) {
            double d = distanceTo(p);
            if (!huntable(p) || p.isInWater() || d > (p.isCrouching() ? 14 : SIGHT) || !hasLineOfSight(p)) continue;
            double s = Cunning.score(this, p, everybody);
            if (s < score) {
                score = s;
                best = p;
            }
        }
        return best;
    }

    /** It never runs away. Only death or a very long head start ends the hunt. */
    private void tickHunt() {
        if (prey == null) {
            if (tickCount % 4 == 0) {
                ServerPlayer seen = findPrey();
                if (seen != null) hunt(seen);
                else if (temporary && tickCount % 200 == 0 && level().getNearestPlayer(this, 48) == null) discard();
            }
            return;
        }
        if (tickCount % 100 == 0 && !cunning.working()) { // somebody has strayed from the others
            ServerPlayer other = findPrey();
            List<ServerPlayer> everybody = ((ServerLevel) level()).players();
            if (other != null && other != prey
                    && Cunning.score(this, other, everybody) < Cunning.score(this, prey, everybody) - 12) hunt(other);
        }
        farTicks = distanceTo(prey) > 80 ? farTicks + 1 : 0;
        if (!huntable(prey) || farTicks >= 200) {
            learn();
            prey = null;
            setTarget(null);
        } else if (getTarget() != prey) {
            setTarget(prey);
        }
    }

    /** Runs straight at the prey where it can, finds a way round where it cannot, leaps and strikes. */
    private class Chase extends Goal {
        Chase() {
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return prey != null && huntable(prey);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            setAggressive(true);
            pathTicks = 0;
        }

        @Override
        public void stop() {
            setAggressive(false);
            getNavigation().stop();
            stopClimbing();
            cunning.stopDigging();
            crawlPath = null;
            if (move != 0) endMove();
        }

        @Override
        public void tick() {
            if (prey == null || burrow.active()) return;
            getLookControl().setLookAt(prey, 60, 60);
            if (attackWait > 0) attackWait--;
            // players' own speed is not known to the server: measure it
            Vec3 now = prey.position();
            preyStep = preyWas == null || preyWas.distanceToSqr(now) > 4 ? Vec3.ZERO : now.subtract(preyWas);
            preyWas = now;
            if (dashWait > 0) dashWait--;
            if (pounceWait > 0) pounceWait--;
            double dx = prey.getX() - getX(), dz = prey.getZ() - getZ(), dy = prey.getY() - getY();
            double flat = Math.sqrt(dx * dx + dz * dz);
            if (entityData.get(ANIM).equals("howl")) { // stops to roar: the only breathing space
                getNavigation().stop();
                return;
            }
            if (entityData.get(ANIM).equals("pounce") && move == 0 && !onGround()) return;
            if (move != 0) {
                tickMove(dx, dz, dy, flat);
                return;
            }
            if (++chaseTicks > 400 && flat > 8) {
                chaseTicks = 0;
                play("howl", 65);
                playSound(ModSounds.ROAR.get(), 3.0F, 0.9F);
                return;
            }
            if (!scripted && attackWait == 0 && flat < 2.6 && Math.abs(dy) < 1.5 && hasLineOfSight(prey)
                    && com.horrormod.fear.Ward.saltBetween(level(), position(), prey.position())
                    && com.horrormod.fear.Ward.totem(level(), prey.blockPosition()) == null) {
                attackWait = 35; // only its fingertips get there: less than a full bite
                reaching = true;
                play("attack", 14);
                prey.hurt(damageSources().mobAttack(MonsterBase.this), 3);
                reaching = false;
                if (prey == null || shatterTicks > 0) return;
            }
            if (flat < 2.3 && dy > -2 && dy < 3 && attackWait == 0 && hasLineOfSight(prey)) {
                attackWait = 14;
                doHurtTarget(prey);
                if (prey == null || shatterTicks > 0) return; // the amulet sent it away
            }
            if (!scripted && breach(dy, flat)) return;
            if (!scripted) outwit(dy, flat);
            breakDoor();
            if (!scripted) {
                if (cunning.outflank(prey)) {
                    stopClimbing();
                    crawlPath = null;
                    return;
                }
                if (crawlPath == null && cunning.dig(prey)) {
                    if (climbing) setDeltaMovement(0, 0, 0);
                    return;
                }
                if (!climbing && cunning.leap(prey, dx, dy, dz, flat)) return;
            }
            if (crawlPath == null && getPose() != Pose.SWIMMING && climb(dx, dy, dz, flat)) return;
            if (!climbing && crawl(flat, dy)) return;
            standUp();
            if (getPose() == Pose.SWIMMING) { // still under something: keep creeping towards the prey
                getMoveControl().setWantedPosition(prey.getX(), prey.getY(), prey.getZ(), creep());
                return;
            }
            if (startMove(flat, dy)) return;
            stuckTicks = flat > 2 && getDeltaMovement().horizontalDistanceSqr() < 0.002 ? stuckTicks + 1 : 0;
            if (stuckTicks > 12) {
                stuckTicks = 0;
                pathTicks = 40;
                if (onGround()) getJumpControl().jump();
            }
            if (pathTicks > 0) pathTicks--;
            Vec3 round = scripted ? null : cunning.aim(prey);
            if (round != null && pathTicks == 0 && straightWayTo(prey)) {
                getNavigation().stop();
                getMoveControl().setWantedPosition(round.x, round.y, round.z, pace());
                if (horizontalCollision && onGround()) getJumpControl().jump();
            } else if (pathTicks == 0 && straightWayTo(prey)) {
                getNavigation().stop();
                getMoveControl().setWantedPosition(prey.getX(), prey.getY(), prey.getZ(), pace());
                if (horizontalCollision && onGround()) getJumpControl().jump();
            } else if (tickCount % (getNavigation().isDone() ? 10 : 5) == 0) { // a path is costly
                if (!getNavigation().moveTo(prey, pace())) {
                    getMoveControl().setWantedPosition(prey.getX(), prey.getY(), prey.getZ(), pace());
                }
            }
        }
    }

    double pace() {
        return SPEED + learned(Learn.Tactic.RUN) * 0.03;
    }

    private double creep() {
        return 0.6 + learned(Learn.Tactic.GAP) * 0.08;
    }

    /** Nothing in the way and solid ground all along: no need for a zigzag path. */
    private boolean straightWayTo(Player p) {
        if (Math.abs(p.getY() - getY()) > 1.2 || isInWater()) return false;
        Vec3 from = position(), to = new Vec3(p.getX(), getY(), p.getZ());
        for (double h : new double[]{0.6, 1.6}) {
            if (level().clip(new ClipContext(from.add(0, h, 0), to.add(0, h, 0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) return false;
        }
        double length = from.distanceTo(to);
        for (double d = 1; d < length; d += 1) {
            BlockPos at = BlockPos.containing(from.lerp(to, d / length));
            if (!level().getFluidState(at.below()).isEmpty()) return false;
            if (level().getBlockState(at.below()).getCollisionShape(level(), at.below()).isEmpty()
                    && level().getBlockState(at.below(2)).getCollisionShape(level(), at.below(2)).isEmpty()) return false;
        }
        return true;
    }

    /** A wooden door holds it for a couple of seconds. */
    // ---- when something is really in the way, it goes through it
    private int noReach, breaching, smashTicks;
    private BlockPos smashing;

    /**
     * A few seconds close by without getting at them - running round the walls, in and out of windows - and it
     * stops looking for a way: straight at them, breaking whatever stands in the line.
     */
    private boolean breach(double dy, double flat) {
        if (flat < 2.4 && Math.abs(dy) < 2.5 && hasLineOfSight(prey)) {
            noReach = breaching = 0;
            stopSmashing();
            return false;
        }
        if (besieging() || !net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(), this)) return false;
        if (breaching == 0) {
            if (distanceTo(prey) > 16 || Math.abs(dy) > 2.5) {
                noReach = Math.max(0, noReach - 1);
                return false;
            }
            if (++noReach < 70 || inTheLine(flat) == null) return false;
            breaching = 200;
            stopClimbing();
            crawlPath = null;
            cunning.stopDigging();
        }
        if (--breaching == 0 || Math.abs(dy) > 3.5) {
            noReach = breaching = 0;
            stopSmashing();
            return false;
        }
        getNavigation().stop();
        standUp();
        if (smashing != null && (!cunning.breakable(smashing)
                || Vec3.atCenterOf(smashing).distanceToSqr(position().add(0, 1, 0)) > 9)) stopSmashing();
        BlockPos wall = smashing != null ? smashing : inTheLine(flat);
        if (wall != null) {
            smash(wall);
            setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
            return true;
        }
        getMoveControl().setWantedPosition(prey.getX(), getY(), prey.getZ(), pace());
        if (horizontalCollision && onGround()) getJumpControl().jump(); // a step, not a wall
        return true;
    }

    /** The nearest block between it and them that it would walk into, at the height of its head or its legs. */
    private BlockPos inTheLine(double flat) {
        Vec3 to = new Vec3(prey.getX() - getX(), 0, prey.getZ() - getZ());
        if (to.lengthSqr() < 0.01) return null;
        Vec3 ahead = to.normalize(), side = new Vec3(-ahead.z, 0, ahead.x);
        for (double r = 0.4; r <= Math.min(2.2, flat); r += 0.3) {
            for (double height : new double[]{1.4, 0.4}) {
                for (double across : new double[]{0, 0.3, -0.3}) {
                    BlockPos p = BlockPos.containing(position().add(ahead.scale(r)).add(side.scale(across)).add(0, height, 0));
                    if (level().getBlockState(p).getCollisionShape(level(), p).isEmpty() || !cunning.breakable(p)) continue;
                    // a single step with room above is hopped onto, unless they are no higher
                    if (height < 1 && prey.getY() > getY() + 0.6 && level().getBlockState(p.above())
                            .getCollisionShape(level(), p.above()).isEmpty()) continue;
                    return p;
                }
            }
        }
        return null;
    }

    private void smash(BlockPos p) {
        if (!p.equals(smashing)) {
            stopSmashing();
            smashing = p;
            smashTicks = 0;
        }
        getLookControl().setLookAt(Vec3.atCenterOf(p));
        float yaw = (float) Math.toDegrees(Math.atan2(p.getZ() + 0.5 - getZ(), p.getX() + 0.5 - getX())) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        BlockState state = level().getBlockState(p);
        if (com.horrormod.fear.Glass.is(state)) play("window_break", 12);
        else if (smashTicks % 9 == 0) play("attack", 7);
        if (com.horrormod.fear.Glass.is(state)) {
            if (smashTicks++ % 9 == 4) {
                com.horrormod.fear.Glass.hit((ServerLevel) level(), p, this);
                if (!com.horrormod.fear.Glass.is(level().getBlockState(p))) smashing = null;
            }
            return;
        }
        if (smashTicks % 9 == 4) {
            level().playSound(null, p, state.getSoundType(level(), p, this).getBreakSound(), getSoundSource(), 1.6F, 0.6F);
        }
        int need = Mth.clamp((int) (state.getDestroySpeed(level(), p) * 9), 10, 36);
        level().destroyBlockProgress(getId(), p, Math.min(9, smashTicks * 10 / need));
        if (++smashTicks >= need) {
            level().destroyBlock(p, true, this);
            stopSmashing();
        }
    }

    private void stopSmashing() {
        if (smashing != null) level().destroyBlockProgress(getId(), smashing, -1);
        smashing = null;
        smashTicks = 0;
    }

    private void breakDoor() {
        BlockPos ahead = blockPosition().relative(getDirection());
        for (BlockPos p : new BlockPos[]{blockPosition(), ahead}) {
            BlockState state = level().getBlockState(p);
            if (!state.is(BlockTags.WOODEN_DOORS) || state.getValue(DoorBlock.OPEN)) continue;
            if (++doorTicks % 12 == 1) playSound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1.5F, 0.7F);
            if (doorTicks > (learned(Learn.Tactic.HOUSE) > 0 ? 24 - 4 * learned(Learn.Tactic.HOUSE) : 45) && net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(), this)) {
                level().destroyBlock(p, true);
                doorTicks = 0;
            }
            return;
        }
        doorTicks = 0;
    }

    /** Kept off by salt or a ward post, and waiting. */
    private boolean besieging() {
        return prey != null && (com.horrormod.fear.Ward.totem(level(), prey.blockPosition()) != null && wardTicks > 0
                || com.horrormod.fear.Ward.saltBetween(level(), position(), prey.position()));
    }

    /** Once it has hunted: three seconds without seeing anybody near, and it is gone. */
    private boolean gaveUp() {
        if (prey != null) hunted = true;
        if (!hunted || tickCount % 5 != 0) return false;
        boolean sees = ((ServerLevel) level()).players().stream()
                .anyMatch(p -> huntable(p) && distanceTo(p) <= 32 && hasLineOfSight(p));
        sees |= climbing || crawlPath != null || cunning.working() || burrow.active() || breaching > 0;
        sees |= prey != null && distanceTo(prey) < 24 && besieging();
        sees |= prey != null && distanceTo(prey) < 14
                && net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(), this);
        // it has lost you here before: this time it knows where to look
        sees |= prey != null && distanceTo(prey) <= 32 && Learn.knows(prey);
        lostTicks = sees ? 0 : lostTicks + 5;
        if (lostTicks < 60) return false;
        if (prey != null && huntable(prey)) Learn.escaped(prey, true);
        shatter();
        return true;
    }

    /** Hunts; sniffs the ground now and then while standing. */
    private void tickBehaviour() {
        if (!scripted) {
            // it does not kill on and on: one death, or half a minute of chasing, and it leaves
            // the more often you have got away, the longer it keeps at it
            if (prey != null && (prey.isDeadOrDying()
                    || !besieging() && ++huntTicks > 600 + 80 * Math.min(5, Learn.escapes(prey)))) {
                if (prey.isDeadOrDying()) Learn.killed(prey);
                else Learn.escaped(prey, false);
                shatter();
                return;
            }
            tickHunt();
            if (prey != null) observe();
            if (gaveUp()) return;
        }
        if (prey != null && tickCount % 20 == 0) { // it snuffs the torches it gets close to
            ServerLevel level = (ServerLevel) level();
            BlockPos torch = Torches.find(level, blockPosition(), 6, 3, false);
            if (torch != null) Torches.snuff(level, torch);
        }
        boolean hasTarget = getTarget() != null;
        String anim = entityData.get(ANIM);
        if (anim.equals("sniff")) {
            if (hasTarget || !getNavigation().isDone()) play("", 0);
        } else if (anim.isEmpty() && !hasTarget && getNavigation().isDone() && !isInWater()
                && random.nextInt(300) == 0) {
            play("sniff", 64);
        }
    }

    /** Nothing can hurt it; only /kill and the void get rid of it. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(source);
    }

    private void tickPeek() {
        if (victim == null || !victim.isAlive() || victim.level() != level()) {
            discard();
            return;
        }
        peekTicks++;
        String anim = entityData.get(ANIM);
        if (anim.startsWith("peek_hide")) {
            if (animTicks == 0) discard();
            return;
        }
        if (peekTicks == 60) {
            play("peek_idle_" + side, 0);
            playSound(ModSounds.RATTLE.get(), 1.0F, 1.0F);
        }
        if (peekTicks > 60 && isSeenBy(victim)) seenTicks++;
        if (seenTicks > 15 || distanceTo(victim) < 8) { // spotted: it breaks apart behind the trunk
            shatter();
        } else if (peekTicks > 260) {
            play("peek_hide_" + side, 18);
        }
    }

    /** Is the player looking at the head that sticks out of the tree? */
    private boolean isSeenBy(Player player) {
        Vec3 forward = Vec3.directionFromRotation(0, getYRot());
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 head = position().add(right.scale(side.equals("right") ? 0.85 : -0.85))
                .add(0, 2.0, 0);
        Vec3 eye = player.getEyePosition();
        if (player.getLookAngle().dot(head.subtract(eye).normalize()) < 0.96) return false;
        return level().clip(new ClipContext(eye, head, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return getTarget() == null && super.removeWhenFarAway(distance); // never vanishes mid-hunt
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= 45 && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Burrowing", burrow.active());
        tag.putBoolean("Peeking", peeking || watching);
        tag.putBoolean("Stalking", stalking || shadowing);
        tag.putBoolean("AtWindow", atWindow);
        tag.putBoolean("Temporary", temporary);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("Burrowing")) setNoGravity(false);
        if (tag.getBoolean("Peeking") || tag.getBoolean("Stalking") || tag.getBoolean("AtWindow") || tag.getBoolean("Temporary")) discard(); // events do not survive a reload
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            String prefix = "animation.hound.";
            String forced = entityData.get(ANIM);
            RawAnimation anim = RawAnimation.begin();
            if (isDeadOrDying()) {
                anim.thenPlayAndHold(prefix + "death");
            } else if (forced.equals("ceiling")) {
                anim.thenLoop(prefix + "crawl");
            } else if (getPose() == Pose.SWIMMING && !forced.equals("break")) {
                anim.thenLoop(prefix + "crawl");
            } else if (!forced.isEmpty()) {
                // "loop" / "hold" behaviour comes from the animation file itself
                anim.thenPlay(prefix + forced);
            } else if (isInWater()) {
                anim.thenLoop(prefix + "swim");
            } else if (stepAge < STEP) {
                if (stepShown != stepCount) { // a second block: start the pull again
                    stepShown = stepCount;
                    state.getController().forceAnimationReset();
                }
                anim.thenPlayAndHold(prefix + (stepUp ? "step_up" : "step_down"));
            } else if (state.isMoving()) {
                anim.thenLoop(prefix + (isAggressive() ? "run" : "walk"));
            } else {
                anim.thenLoop(prefix + "idle");
            }
            return state.setAndContinue(anim);
        }));
    }

    public boolean clingsToCeiling() {
        return entityData.get(ANIM).equals("ceiling");
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}

package com.horrormod.entity;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.fear.Protection;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The antlered hound. */
public class MonsterBase extends Monster implements GeoEntity {
    /** Forced animation (command, attack, peeking). Empty = choose by movement. */
    private static final EntityDataAccessor<String> ANIM =
            SynchedEntityData.defineId(MonsterBase.class, EntityDataSerializers.STRING);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int animTicks;
    private boolean hadTarget;
    private int litTicks;
    private int howlWait;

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
    private int fleeTicks;
    private Vec3 fleeFrom;

    public MonsterBase(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes(double health, double damage) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, 0.31)
                .add(Attributes.FOLLOW_RANGE, 64);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.4, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 10, false, false,
                p -> p == getLastHurtByMob() || !Protection.isLit(p)));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ANIM, "");
    }

    /** ticks of 0 keeps the animation until it is replaced. */
    public void play(String name, int ticks) {
        entityData.set(ANIM, name);
        animTicks = ticks;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        play("attack", 22);
        playSound(ModSounds.ATTACK.get(), 1.2F, 1.0F);
        return super.doHurtTarget(target);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return stalking || peeking || atWindow ? null : ModSounds.RATTLE.get();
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
    private void tickWindow() {
        if (victim == null || !victim.isAlive() || victim.level() != level()) {
            discard();
            return;
        }
        peekTicks++;
        if (peekTicks == 20) playSound(ModSounds.RATTLE.get(), 1.2F, 0.9F);
        if (peekTicks == 80 || peekTicks == 88 || peekTicks == 96) {
            level().playSound(null, net.minecraft.core.BlockPos.containing(pane), SoundEvents.GLASS_HIT,
                    getSoundSource(), 1.4F, 0.6F);
        }
        Vec3 eye = victim.getEyePosition();
        if (victim.getLookAngle().dot(pane.subtract(eye).normalize()) > 0.93) seenTicks++;
        boolean cameOut = level().canSeeSky(victim.blockPosition().above());
        if (seenTicks > 50 || cameOut || peekTicks > 400) {
            if (seenTicks > 50) playSound(ModSounds.SQUEAK.get(), 0.8F, 0.8F);
            discard();
        }
    }

    /** Creep up behind the player; vanish in the haze if anybody notices. */
    public void startStalk(ServerPlayer player) {
        stalking = true;
        stalkTicks = 0;
        fleeTicks = 0;
        victim = player;
        // switch off the normal brain: only this behaviour steers now (navigation still works)
        goalSelector.disableControlFlag(Goal.Flag.MOVE);
        goalSelector.disableControlFlag(Goal.Flag.LOOK);
        targetSelector.disableControlFlag(Goal.Flag.TARGET);
        setTarget(null);
    }

    private void tickStalk() {
        stalkTicks++;
        if (fleeTicks > 0) {
            if (getNavigation().isDone()) runAway();
            if (--fleeTicks == 0) discard();
            return;
        }
        if (victim == null || !victim.isAlive() || victim.level() != level() || stalkTicks > 1200) {
            discard();
            return;
        }
        ServerPlayer witness = findWitness();
        if (witness != null || hurtTime > 0) {
            vanish(witness != null ? witness : victim);
            return;
        }
        if ((stalkTicks % 10 == 0 || distanceTo(victim) < 2.8) && distanceTo(victim) < 14 && Protection.isLit(victim)) {
            retreat(victim.position()); // it will not step into the light
            return;
        }
        if (distanceTo(victim) < 2.8) { // got there unnoticed: bite, then fight normally
            stalking = false;
            goalSelector.enableControlFlag(Goal.Flag.MOVE);
            goalSelector.enableControlFlag(Goal.Flag.LOOK);
            targetSelector.enableControlFlag(Goal.Flag.TARGET);
            hadTarget = true;
            setTarget(victim);
            doHurtTarget(victim);
            return;
        }
        if (!entityData.get(ANIM).equals("stalk")) play("stalk", 0);
        if (stalkTicks % 90 == 30) playSound(ModSounds.RATTLE.get(), 0.6F, 1.0F);
        if (stalkTicks % 10 == 1) getNavigation().moveTo(victim, 0.8);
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

    /** Noticed: Morok for 5 seconds on the witness, the victim and every other player nearby; then run. */
    private void vanish(ServerPlayer witness) {
        ServerLevel level = (ServerLevel) level();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            if (p != witness && p != victim && distanceTo(p) > 48) continue;
            p.addEffect(new MobEffectInstance(HorrorMod.MOROK.get(), 100, 0, false, false, true));
            level.sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1.2, p.getZ(),
                    35, 1.2, 1.0, 1.2, 0.01); // few: particles near the camera are costly
        }
        level.playSound(null, witness.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, getSoundSource(), 2.0F, 0.8F);
        retreat(witness.position());
    }

    private void retreat(Vec3 from) {
        playSound(ModSounds.FLEE.get(), 2.0F, 1.0F);
        fleeTicks = 100;
        fleeFrom = from;
        setTarget(null);
        play("run", 0);
        runAway();
    }

    private void runAway() {
        Vec3 spot = DefaultRandomPos.getPosAway(this, 16, 7, fleeFrom);
        if (spot != null) getNavigation().moveTo(spot.x, spot.y, spot.z, 1.7);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        if (animTicks > 0 && --animTicks == 0 && !peeking && !atWindow) entityData.set(ANIM, "");
        if (peeking) tickPeek();
        else if (atWindow) tickWindow();
        else if (stalking && !isDeadOrDying()) tickStalk();
        else if (!isNoAi() && !isDeadOrDying()) tickBehaviour();
    }

    /** Howls when it first notices a player; sniffs the ground now and then while standing. */
    private void tickBehaviour() {
        LivingEntity prey = getTarget();
        // a short step into the light is not enough: it gives up after three seconds of it
        litTicks = prey != null && prey != getLastHurtByMob() && Protection.isLit(prey) ? litTicks + 1 : 0;
        if (prey != null && litTicks >= 60) {
            litTicks = 0;
            setTarget(null);
            playSound(ModSounds.FLEE.get(), 1.5F, 1.0F);
            Vec3 away = DefaultRandomPos.getPosAway(this, 16, 7, prey.position());
            if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 1.5);
        }
        boolean hasTarget = getTarget() != null;
        if (howlWait > 0) howlWait--;
        if (hasTarget && !hadTarget && howlWait == 0) {
            howlWait = 600; // roars once, not every time it finds the prey again
            play("howl", 24);
            playSound(ModSounds.ROAR.get(), 2.5F, 1.0F);
        }
        hadTarget = hasTarget;
        String anim = entityData.get(ANIM);
        if (anim.equals("howl")) {
            getNavigation().stop();
            if (hasTarget) getLookControl().setLookAt(getTarget());
        } else if (anim.equals("sniff")) {
            if (hasTarget || !getNavigation().isDone()) play("", 0);
        } else if (anim.isEmpty() && !hasTarget && getNavigation().isDone() && !isInWater()
                && random.nextInt(300) == 0) {
            play("sniff", 64);
        }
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
        if (seenTicks > 30 || distanceTo(victim) < 6 || peekTicks > 260) play("peek_hide_" + side, 18);
    }

    /** Is the player looking at the head that sticks out of the tree? */
    private boolean isSeenBy(Player player) {
        Vec3 forward = Vec3.directionFromRotation(0, getYRot());
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 head = position().add(right.scale(side.equals("right") ? 0.77 : -0.77))
                .add(0, 1.89, 0);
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
        tag.putBoolean("Peeking", peeking);
        tag.putBoolean("Stalking", stalking);
        tag.putBoolean("AtWindow", atWindow);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("Peeking") || tag.getBoolean("Stalking") || tag.getBoolean("AtWindow")) discard(); // events do not survive a reload
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, state -> {
            String prefix = "animation.hound.";
            String forced = entityData.get(ANIM);
            RawAnimation anim = RawAnimation.begin();
            if (isDeadOrDying()) {
                anim.thenPlayAndHold(prefix + "death");
            } else if (!forced.isEmpty()) {
                // "loop" / "hold" behaviour comes from the animation file itself
                anim.thenPlay(prefix + forced);
            } else if (isInWater()) {
                anim.thenLoop(prefix + "swim");
            } else if (state.isMoving()) {
                anim.thenLoop(prefix + (isAggressive() ? "run" : "walk"));
            } else {
                anim.thenLoop(prefix + "idle");
            }
            return state.setAndContinue(anim);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}

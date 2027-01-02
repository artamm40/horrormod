package com.doctordweller;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/**
 * The dead doctor who still treats the sick. One that the {@link Director} sends has a patient, and what it
 * does depends on how sick that patient is. One from a spawn egg only stands and watches.
 */
public class Doctor extends Monster implements GeoEntity {
    public static final int CALM = 0, HUNT = 1, STARE = 2, INJECT = 3;

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(Doctor.class, EntityDataSerializers.INT);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation STARING = RawAnimation.begin().thenPlayAndHold("stare");
    private static final RawAnimation INJECTING = RawAnimation.begin().thenPlayAndHold("inject");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private UUID patient;
    /** The stage this visit was made for: if the patient gets better than this, the doctor goes. */
    private int visit;
    private int age, seen, operating, leaving, stuck;
    private Vec3 last = Vec3.ZERO;

    public Doctor(EntityType<? extends Doctor> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        setMaxUpStep(1.1F);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 64);
    }

    void visit(ServerPlayer player, int stage) {
        patient = player.getUUID();
        visit = stage;
    }

    public void diagMode(int m) { mode(m); }

    public int mode() {
        return entityData.get(MODE);
    }

    private void mode(int mode) {
        entityData.set(MODE, mode);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(MODE, CALM);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 48.0F, 1.0F));
    }

    /** A visit does not survive leaving the world; one placed by hand does. */
    @Override
    public boolean shouldBeSaved() {
        return patient == null && super.shouldBeSaved();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        // it is already dead: a blow only sends it away
        if (!level().isClientSide && patient != null && source.getEntity() instanceof Player) vanish();
        return false;
    }

    void vanish() {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 30, .25, .7, .25, .01);
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 2.0F, 0.6F);
        }
        discard();
    }

    private boolean isSeenBy(Player player) {
        Vec3 to = position().add(0, 1.6, 0).subtract(player.getEyePosition()).normalize();
        return player.getViewVector(1).dot(to) > 0.86 && player.hasLineOfSight(this);
    }

    private void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (patient == null) return;
        ServerPlayer player = level().getPlayerByUUID(patient) instanceof ServerPlayer p ? p : null;
        if (player == null || !player.isAlive() || player.isCreative() || player.isSpectator()) {
            discard();
            return;
        }
        if (Disease.isProtected(player)) {   // the serum drives it off
            vanish();
            return;
        }
        age++;
        int stage = Director.stage(Disease.get(player));
        double distance = distanceTo(player);
        boolean watched = isSeenBy(player);
        getLookControl().setLookAt(player, 30, 30);

        // the patient has taken something and is better: it looks a moment longer and goes
        if (stage < visit && operating == 0) {
            getNavigation().stop();
            mode(STARE);
            if (++leaving > 40) vanish();
            return;
        }
        leaving = 0;
        visit = stage;

        if (stage <= 1) watch(distance, watched, stage);
        else if (stage == 2) stalk(player, distance, watched);
        else hunt(player, distance, watched, stage);
    }

    /** Healthy or barely ill: it only stands far off, and is gone once noticed. */
    private void watch(double distance, boolean watched, int stage) {
        getNavigation().stop();
        mode(watched ? STARE : CALM);
        if (watched) seen++;
        if (seen > (stage == 0 ? 15 : 50) || distance < (stage == 0 ? 20 : 12) || age > 20 * 40) vanish();
    }

    /** Ill: it comes nearer while unwatched, freezes when seen, and may leave medicine behind. */
    private void stalk(ServerPlayer player, double distance, boolean watched) {
        if (watched) {
            getNavigation().stop();
            mode(STARE);
            seen++;
            if (seen > 80 || distance < 6 && seen > 25) vanish();
        } else {
            mode(CALM);
            if (age % 10 == 0 || getNavigation().isDone()) getNavigation().moveTo(player, 0.9);
            if (distance < 3.2 && hasLineOfSight(player)) {
                String dose = random.nextBoolean() ? "tincture" : "pills";
                ItemStack gift = new ItemStack(DoctorDweller.MEDICINES.get(dose.equals("tincture") ? 0 : 1).get());
                ItemEntity item = new ItemEntity(level(), getX(), getY() + 1, getZ(), gift, 0, 0.1, 0);
                level().addFreshEntity(item);
                sound(player, SoundEvents.BOTTLE_EMPTY, 1.0F, 0.6F);
                vanish();
                return;
            }
        }
        if (age > 20 * 70) vanish();
    }

    /** Badly ill: it has decided to treat, and comes to do it. */
    private void hunt(ServerPlayer player, double distance, boolean watched, int stage) {
        if (operating > 0) {
            operate(player, distance, stage);
            return;
        }
        mode(HUNT);
        // at the third stage a look still slows it; at the last nothing does
        double speed = stage >= 4 ? 1.45 : watched ? 0.8 : 1.25;
        if (age % 5 == 0 || getNavigation().isDone()) getNavigation().moveTo(player, speed);
        if (age % 30 == 0 && distance < 24) sound(player, SoundEvents.WARDEN_HEARTBEAT, 1.5F, stage >= 4 ? 1.3F : 1.0F);
        if (distance < 2.3 && hasLineOfSight(player)) {
            operating = 1;
            return;
        }
        // walls, water or a pillar of blocks: when nobody is looking it finds another way
        if (age % 20 == 0) {
            stuck = distance > 5 && position().distanceToSqr(last) < 1.5 ? stuck + 1 : 0;
            last = position();
            if (stuck >= 4 && !watched) {
                var spot = Director.spot(player, 8, 16, true);
                if (spot != null) teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
                stuck = 0;
            }
        }
        if (age > 20 * (stage >= 4 ? 150 : 75) || distance > 60) vanish();
    }

    private void operate(ServerPlayer player, double distance, int stage) {
        getNavigation().stop();
        mode(INJECT);
        if (distance > 4) {   // slipped away
            operating = 0;
            return;
        }
        operating++;
        if (operating == 2) effect(player, MobEffects.MOVEMENT_SLOWDOWN, 30, 5);
        if (operating == 20) {
            sound(player, SoundEvents.BEE_STING, 1.5F, 0.6F);
            Disease.set(player, Disease.get(player) - Disease.MAX / 100 * (stage >= 4 ? 50 : 30));
            // his treatment helps, and it hurts: only the last stage can kill
            float damage = stage >= 4 ? 10 : Math.min(6, player.getHealth() - 1);
            if (damage > 0) player.hurt(damageSources().magic(), damage);
            effect(player, MobEffects.BLINDNESS, 20 * 5, 0);
            effect(player, MobEffects.CONFUSION, 20 * 9, 0);
            effect(player, MobEffects.WEAKNESS, 20 * 30, 0);
        }
        if (operating > 32) vanish();
    }

    private static void effect(Player player, MobEffect effect, int ticks, int level) {
        player.addEffect(new MobEffectInstance(effect, ticks, level));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 5, state -> {
            if (mode() == INJECT) return state.setAndContinue(INJECTING);
            if (mode() == 10) return state.setAndContinue(WALK);
            if (mode() == 11) return state.setAndContinue(RUN);
            if (state.isMoving()) return state.setAndContinue(mode() == HUNT ? RUN : WALK);
            return state.setAndContinue(mode() == STARE ? STARING : IDLE);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}

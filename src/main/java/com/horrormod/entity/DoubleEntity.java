package com.horrormod.entity;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.compat.VoiceBridge;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.UUID;

/**
 * What stands in the place of somebody who was taken: their skin, their things, their voice.
 * It follows the friends about and greets them as a player would. Hitting it gives it away.
 */
public class DoubleEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(DoubleEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private int speakIn = 100;
    private int crouch;
    private int prank;   // running up to give a friend a shove
    private int payback; // hit a moment ago: hits back
    private int hits;
    private long lastHit;

    public DoubleEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) setDropChance(slot, 0.0F);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    /** Takes on the looks of the player, where the player is standing now. */
    public static DoubleEntity of(ServerPlayer player) {
        DoubleEntity copy = HorrorMod.DOUBLE.get().create(player.serverLevel());
        copy.entityData.set(OWNER, Optional.of(player.getUUID()));
        copy.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
        copy.setYHeadRot(player.getYRot());
        copy.setYBodyRot(player.getYRot());
        copy.setCustomName(player.getName().copy());
        copy.setCustomNameVisible(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            copy.setItemSlot(slot, player.getItemBySlot(slot).copy()); // never dropped, see above
        }
        player.serverLevel().addFreshEntity(copy);
        return copy;
    }

    public UUID owner() {
        return entityData.get(OWNER).orElse(null);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(OWNER, Optional.empty());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (level().isClientSide) return;
        Player friend = level().getNearestPlayer(this, 24);
        if (friend != null && friend.isSpectator()) friend = null;
        if (friend != null && prank == 0 && random.nextInt(300) == 0) prank = 100;
        if (friend != null && tickCount % 10 == 0) { // tags along, like a player would
            double d = distanceTo(friend);
            if (prank > 0) getNavigation().moveTo(friend, 1.3);
            else if (d > 4) getNavigation().moveTo(friend, d > 10 ? 1.3 : 1.0);
            else if (d < 2.5) getNavigation().stop();
        }
        if (prank > 0) {
            prank--;
            if (friend != null && distanceTo(friend) < 2.2 && hasLineOfSight(friend)) shove(friend);
        }
        if (payback > 0 && --payback == 0 && friend != null && distanceTo(friend) < 3.5) shove(friend);
        if (friend != null) getLookControl().setLookAt(friend, 30, 30);
        // the little things people do: sneaking "hello", a swing of the arm, a hop
        if (crouch > 0) {
            crouch--;
            setPose(crouch / 5 % 2 == 1 ? Pose.CROUCHING : Pose.STANDING);
        } else if (friend != null && random.nextInt(240) == 0) {
            crouch = 20;
        }
        if (random.nextInt(160) == 0) swing(InteractionHand.MAIN_HAND);
        if (onGround() && !getNavigation().isDone() && random.nextInt(60) == 0) getJumpControl().jump();
        if (friend != null && --speakIn <= 0) {
            speakIn = 160 + random.nextInt(240);
            if (owner() != null) VoiceBridge.say(this, owner());
        }
    }

    /** A friendly punch: it pushes, it does not wound. Then a "just joking" sneak. */
    private void shove(Player friend) {
        prank = 0;
        swing(InteractionHand.MAIN_HAND);
        friend.knockback(0.35, getX() - friend.getX(), getZ() - friend.getZ());
        friend.hurtMarked = true;
        level().playSound(null, friend.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS,
                0.8F, 1.1F);
        crouch = 30;
    }

    private void vanish() {
        ((ServerLevel) level()).sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(),
                30, 0.3, 0.8, 0.3, 0.01);
        discard();
    }

    /** The real one is back. */
    public void leave() {
        if (!isRemoved() && !level().isClientSide) vanish();
    }

    /** A hit or two passes for a game between friends; the third one gives it away. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (!level().isClientSide && source.getEntity() instanceof ServerPlayer player) {
            long now = level().getGameTime();
            if (now - lastHit < 10) return false; // one swing counts once
            if (now - lastHit > 600) hits = 0;
            lastHit = now;
            if (++hits < 3) {
                knockback(0.4, player.getX() - getX(), player.getZ() - getZ());
                playSound(SoundEvents.PLAYER_ATTACK_WEAK, 1.0F, 1.0F);
                payback = 12;
                return false;
            }
            playSound(ModSounds.SCREAMER.get(), 2.0F, 1.0F);
            player.addEffect(new MobEffectInstance(HorrorMod.MOROK.get(), 100, 0, false, false, true));
            vanish();
        }
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}

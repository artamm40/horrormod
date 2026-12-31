package com.blinddweller.entity;

import com.blinddweller.BlindDweller;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.gameevent.GameEvent;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A thrown bell. Where it lands it rings on for a few seconds, and the dweller goes to it. */
public class Bell extends ThrowableItemProjectile {
    private static final EntityDataAccessor<Boolean> RINGING = SynchedEntityData.defineId(Bell.class, EntityDataSerializers.BOOLEAN);
    private static final int LASTS = 20 * 7;
    private int rung;

    public Bell(EntityType<? extends Bell> type, Level level) {
        super(type, level);
    }

    public Bell(LivingEntity thrower, Level level) {
        super(BlindDweller.BELL.get(), thrower, level);
    }

    @Override
    protected Item getDefaultItem() {
        return BlindDweller.LITTLE_BELL.get();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(RINGING, false);
    }

    @Override
    protected void onHit(HitResult hit) {
        Vec3 way = getDeltaMovement();
        if (way.lengthSqr() > 0) way = way.normalize().scale(0.25);
        setPos(hit.getLocation().subtract(way));
        setDeltaMovement(Vec3.ZERO);
        if (!level().isClientSide) entityData.set(RINGING, true);
    }

    /** The throw itself makes no sound: otherwise it would be on the thrower before the bell ever landed. */
    @Override
    public void gameEvent(GameEvent event, @Nullable Entity by) {
        if (event != GameEvent.PROJECTILE_SHOOT) super.gameEvent(event, by);
    }

    @Override
    public void tick() {
        if (!entityData.get(RINGING)) {
            super.tick();
            if (tickCount > 200) discard();
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        if (!(level() instanceof ServerLevel level)) return;
        if (rung % 14 == 0) {
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 2.5F, 1.6F);
            level.sendParticles(ParticleTypes.NOTE, getX(), getY() + 0.5, getZ(), 1, 0.2, 0.1, 0.2, 0);
            Dweller.lureAt(level, position());
        }
        if (++rung > LASTS) discard();
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}

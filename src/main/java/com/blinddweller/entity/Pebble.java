package com.blinddweller.entity;

import com.blinddweller.BlindDweller;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A pebble in flight. Where it lands it clatters, and lies there to be picked up again. */
public final class Pebble extends ThrowableItemProjectile {
    public Pebble(EntityType<? extends Pebble> type, Level level) {
        super(type, level);
    }

    public Pebble(Level level, LivingEntity thrower) {
        super(BlindDweller.PEBBLE_THROWN.get(), thrower, level);
    }

    @Override
    protected Item getDefaultItem() {
        return BlindDweller.PEBBLE.get();
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level().isClientSide) return;
        Vec3 at = hit.getLocation().subtract(getDeltaMovement().normalize().scale(0.2));
        level().playSound(null, at.x, at.y, at.z, SoundEvents.STONE_HIT, SoundSource.NEUTRAL, 2.0F, 1.5F);
        level().playSound(null, at.x, at.y, at.z, SoundEvents.STONE_PLACE, SoundSource.NEUTRAL, 1.6F, 1.8F);
        ItemEntity lying = new ItemEntity(level(), at.x, at.y, at.z, getItem().copy(), 0, 0.1, 0);
        lying.setPickUpDelay(20);
        level().addFreshEntity(lying);
        discard();
    }
}

package com.horrormod.entity;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.compat.VoiceBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * What stands in the place of somebody who was taken: their skin, their things, their voice.
 * It lives a life of its own as a player would (walks, chops wood, looks into chests, eats,
 * answers when spoken to, runs after a friend who runs) and fights like one when attacked.
 * Killing it shows what it was.
 */
public class DoubleEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(DoubleEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final double WALK = 1.05, SPRINT = 0.93; // with sprinting on: the pace of a player

    private enum Act { STAND, WALK, VISIT, FOLLOW, CHOP, CHEST, EAT, FIGHT, FLEE }

    private Act act = Act.STAND;
    private int actTicks, actLength = 40;
    private BlockPos block;       // the log or the chest it is busy with
    private Vec3 goal;
    private Player friend;        // whoever the current act is about
    private final List<ItemStack> hotbar = new ArrayList<>();
    private ItemStack usual = ItemStack.EMPTY;

    // the "mouse": where it wants to look, and how fast the view is turning
    private float wantYaw, wantPitch, yawSpeed, pitchSpeed;
    private int lookHold, glance, crouch, replyIn = -1, talking, friendRunning;
    private long heard;           // the last thing it answered
    private int swingCooldown;

    public DoubleEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) setDropChance(slot, 0.0F);
        xpReward = 0;
        lookControl = new HumanLook(this);
        moveControl = new HumanMove(this);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.ATTACK_DAMAGE, 1)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    /** Takes on the looks of the player, where the player is standing now. */
    public static DoubleEntity of(ServerPlayer player) {
        DoubleEntity copy = HorrorMod.DOUBLE.get().create(player.serverLevel());
        copy.entityData.set(OWNER, Optional.of(player.getUUID()));
        copy.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        copy.setYHeadRot(player.getYRot());
        copy.setYBodyRot(player.getYRot());
        copy.wantYaw = player.getYRot();
        copy.setCustomName(player.getName().copy());
        copy.setCustomNameVisible(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            copy.setItemSlot(slot, player.getItemBySlot(slot).copy()); // never dropped, see above
        }
        for (int i = 0; i < 9; i++) copy.hotbar.add(player.getInventory().getItem(i).copy());
        copy.usual = player.getMainHandItem().copy();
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
    }

    // ---- hands and feet like a person's

    /** Turns with a little inertia: speeds up, slows down, sometimes overshoots and comes back. */
    private static final class HumanLook extends LookControl {
        private final DoubleEntity me;

        HumanLook(DoubleEntity me) {
            super(me);
            this.me = me;
        }

        @Override
        public void tick() {
            float dy = Mth.wrapDegrees(me.wantYaw - me.yHeadRot);
            float dp = me.wantPitch - me.getXRot();
            me.yawSpeed = me.yawSpeed * 0.62F + dy * 0.11F;
            me.pitchSpeed = me.pitchSpeed * 0.62F + dp * 0.09F;
            float jitterY = (me.random.nextFloat() - 0.5F) * (Math.abs(dy) > 8 ? 2.4F : 0.35F);
            float jitterP = (me.random.nextFloat() - 0.5F) * (Math.abs(dy) > 8 ? 1.4F : 0.25F);
            me.yHeadRot += Mth.clamp(me.yawSpeed, -17, 17) + jitterY;
            me.setXRot(Mth.clamp(me.getXRot() + Mth.clamp(me.pitchSpeed, -9, 9) + jitterP, -80, 80));
            // standing still, the body comes round only when the head has turned far enough
            if (me.getNavigation().isDone()) {
                float off = Mth.wrapDegrees(me.yHeadRot - me.getYRot());
                if (Math.abs(off) > 45) me.setYRot(me.getYRot() + (off - Math.signum(off) * 45) * 0.5F);
            } else {
                me.yHeadRot = Mth.rotateIfNecessary(me.yHeadRot, me.getYRot(), 70);
            }
        }
    }

    /** Takes corners in a curve instead of snapping round. */
    private static final class HumanMove extends MoveControl {
        HumanMove(DoubleEntity me) {
            super(me);
        }

        @Override
        public void tick() {
            float before = mob.getYRot();
            super.tick();
            float turn = Mth.clamp(Mth.wrapDegrees(mob.getYRot() - before), -22, 22);
            mob.setYRot(before + turn);
        }
    }

    private void lookTo(Vec3 at) {
        Vec3 d = at.subtract(getEyePosition());
        wantYaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
        wantPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
    }

    private void lookAtFace(LivingEntity who) {
        // nobody aims exactly: a little off, and it changes now and then
        double wobble = Math.sin(tickCount * 0.07) * 0.15;
        lookTo(who.getEyePosition().add(wobble, Math.cos(tickCount * 0.05) * 0.12, wobble));
    }

    private boolean go(Vec3 to, boolean run) {
        setSprinting(run);
        return getNavigation().moveTo(to.x, to.y, to.z, run ? SPRINT : WALK);
    }

    private void halt() {
        getNavigation().stop();
        setSprinting(false);
    }

    private void start(Act next, int length) {
        if (act == Act.CHOP && block != null) level().destroyBlockProgress(getId(), block, -1);
        if (isUsingItem()) stopUsingItem();
        setItemInHand(InteractionHand.MAIN_HAND, usual.copy());
        act = next;
        actTicks = 0;
        actLength = length;
        halt();
    }

    private void say() {
        if (talking > 0 || owner() == null) return;
        talking = 80;
        VoiceBridge.say(this, owner());
    }

    // ---- the mind

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    protected void customServerAiStep() {
        actTicks++;
        if (talking > 0) talking--;
        if (swingCooldown > 0) swingCooldown--;
        Player near = level().getNearestPlayer(this, 24);
        if (near != null && (near.isSpectator() || !near.isAlive())) near = null;

        listen(near);
        notice(near);

        switch (act) {
            case STAND -> stand(near);
            case WALK -> walk();
            case VISIT -> visit();
            case FOLLOW -> follow();
            case CHOP -> chop();
            case CHEST -> chest();
            case EAT -> eat();
            case FIGHT -> fight();
            case FLEE -> flee();
        }

        if (crouch > 0) setPose(--crouch % 8 > 3 ? Pose.CROUCHING : Pose.STANDING);
        // now and then a sprint-jump on the way, as players do
        if (isSprinting() && onGround() && !getNavigation().isDone() && random.nextInt(14) == 0) getJumpControl().jump();
    }

    /** Answers a friend who has just said something, after a moment of thought. */
    private void listen(Player near) {
        if (near == null || distanceTo(near) > 18 || act == Act.FIGHT || act == Act.FLEE) return;
        long spoke = VoiceBridge.lastSpoke(near.getUUID());
        if (spoke > heard && System.currentTimeMillis() - spoke > 700) { // they have finished
            heard = spoke;
            if (replyIn < 0 && random.nextInt(4) != 0) {
                replyIn = 8 + random.nextInt(30);
                friend = near;
            }
        }
        if (replyIn > 0 && --replyIn == 0) {
            replyIn = -1;
            if (act == Act.STAND || act == Act.WALK) {
                start(Act.VISIT, 60 + random.nextInt(80));
                friend = near;
            }
            say();
        }
    }

    /** Things that break into whatever it is doing. */
    private void notice(Player near) {
        if (act == Act.FIGHT || act == Act.FLEE) return;
        if (tickCount % 10 == 0 && !level().getEntitiesOfClass(MonsterBase.class,
                getBoundingBox().inflate(12)).isEmpty()) {
            start(Act.FLEE, 100);
            return;
        }
        // a friend breaks into a run nearby: after them
        friendRunning = near != null && near.isSprinting() && distanceTo(near) > 5 ? friendRunning + 1 : 0;
        if (friendRunning > 20 + random.nextInt(20) && act != Act.FOLLOW) {
            start(Act.FOLLOW, 400);
            friend = near;
        }
    }

    private void next(Player near) {
        int r = random.nextInt(100);
        if (r < 40) {
            Vec3 to = DefaultRandomPos.getPos(this, 20, 7);
            if (to != null) {
                start(Act.WALK, 400);
                goal = to;
                go(to, random.nextInt(3) == 0);
                return;
            }
        } else if (r < 58) {
            BlockPos log = find(true);
            if (log != null) {
                start(Act.CHOP, 300);
                block = log;
                for (ItemStack stack : hotbar) {
                    if (stack.getItem() instanceof AxeItem) setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
                }
                return;
            }
        } else if (r < 68) {
            BlockPos box = find(false);
            if (box != null) {
                start(Act.CHEST, 300);
                block = box;
                return;
            }
        } else if (r < 76) {
            for (ItemStack stack : hotbar) {
                if (stack.isEdible()) {
                    start(Act.EAT, 40);
                    setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
                    startUsingItem(InteractionHand.MAIN_HAND);
                    return;
                }
            }
        } else if (r < 88 && near != null) {
            start(Act.VISIT, 100 + random.nextInt(140));
            friend = near;
            return;
        }
        start(Act.STAND, 30 + random.nextInt(110));
    }

    private void stand(Player near) {
        if (--lookHold <= 0) { // looks about: mostly level, sometimes at the ground or the sky
            lookHold = 12 + random.nextInt(50);
            if (near != null && random.nextInt(4) == 0) {
                lookAtFace(near);
            } else {
                wantYaw += random.nextInt(4) == 0 ? random.nextInt(240) - 120 : random.nextInt(70) - 35;
                wantPitch = random.nextInt(8) == 0 ? 30 + random.nextInt(35) : random.nextInt(24) - 10;
            }
        }
        if (actTicks >= actLength) next(near);
    }

    /** Eyes on the way ahead, with a glance to the side from time to time. */
    private void watchTheWay() {
        if (glance > 0) {
            glance--;
            return;
        }
        var path = getNavigation().getPath();
        if (path != null && !path.isDone()) {
            int i = Math.min(path.getNodeCount() - 1, path.getNextNodeIndex() + 3);
            lookTo(path.getEntityPosAtNode(this, i).add(0, getEyeHeight() - 0.2, 0));
        }
        if (random.nextInt(70) == 0) {
            glance = 10 + random.nextInt(18);
            wantYaw += random.nextBoolean() ? 55 + random.nextInt(50) : -55 - random.nextInt(50);
            wantPitch = random.nextInt(20) - 8;
        }
    }

    private void walk() {
        watchTheWay();
        if (random.nextInt(260) == 0) { // stops halfway, as if something caught its eye
            start(Act.STAND, 20 + random.nextInt(60));
        } else if (getNavigation().isDone() || actTicks >= actLength) {
            start(Act.STAND, 20 + random.nextInt(80));
        }
    }

    private boolean gone(Player p) {
        return p == null || !p.isAlive() || p.level() != level() || distanceTo(p) > 48;
    }

    /** Comes over, stops an arm's length or two away, has a look, and goes about its business. */
    private void visit() {
        if (gone(friend) || actTicks >= actLength) {
            start(Act.STAND, 20);
            return;
        }
        double d = distanceTo(friend);
        if (d > 3.8) {
            if (tickCount % 10 == 0) go(friend.position(), d > 12);
            watchTheWay();
        } else {
            if (!getNavigation().isDone()) {
                halt();
                if (random.nextInt(5) == 0) crouch = 16; // a quick double sneak: "hi"
                if (random.nextInt(3) == 0) say();
            }
            lookAtFace(friend);
        }
    }

    private void follow() {
        if (gone(friend) || actTicks >= actLength) {
            start(Act.STAND, 40);
            return;
        }
        double d = distanceTo(friend);
        if (d > 3.5) {
            if (tickCount % 8 == 0) go(friend.position(), d > 6);
            if (d > 6) watchTheWay(); else lookAtFace(friend);
        } else {
            halt();
            lookAtFace(friend);
            if (!friend.isSprinting() && random.nextInt(30) == 0) {
                say();
                start(Act.STAND, 40 + random.nextInt(60));
            }
        }
    }

    /** A trunk of a wild tree, or else a chest, table or furnace close by. */
    private BlockPos find(boolean log) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        BlockPos at = blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-9, -1, -9), at.offset(9, 2, 9))) {
            BlockState state = level().getBlockState(p);
            boolean wanted = log ? state.is(BlockTags.LOGS) && wild(p)
                    : state.is(Blocks.CHEST) || state.is(Blocks.CRAFTING_TABLE) || state.is(Blocks.FURNACE)
                    || state.is(Blocks.BARREL);
            double d = p.distSqr(at);
            if (wanted && d < bestDistance) {
                best = p.immutable();
                bestDistance = d;
            }
        }
        return best;
    }

    /** Leaves that grew by themselves above: a tree, not somebody's house. */
    private boolean wild(BlockPos log) {
        for (BlockPos p : BlockPos.betweenClosed(log.offset(-1, 1, -1), log.offset(1, 7, 1))) {
            BlockState s = level().getBlockState(p);
            if (s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT)) return true;
        }
        return false;
    }

    /** Walks up to the block. True once it is within reach. */
    private boolean reach() {
        if (block == null || actTicks >= actLength) {
            start(Act.STAND, 30);
            return false;
        }
        Vec3 centre = Vec3.atCenterOf(block);
        if (getEyePosition().distanceTo(centre) > 2.9) {
            if (tickCount % 10 == 0) go(Vec3.atBottomCenterOf(block), false);
            watchTheWay();
            return false;
        }
        halt();
        lookTo(centre);
        return true;
    }

    private int work;

    private void chop() {
        if (actTicks == 1) work = 0;
        if (!reach()) return;
        if (!level().getBlockState(block).is(BlockTags.LOGS)) {
            start(Act.STAND, 20);
            return;
        }
        work++;
        if (work % 5 == 1) {
            swing(InteractionHand.MAIN_HAND);
            sound(SoundEvents.WOOD_HIT, 0.6F, 0.8F);
        }
        level().destroyBlockProgress(getId(), block, Math.min(9, work / 5));
        if (work < 50) return;
        level().destroyBlockProgress(getId(), block, -1);
        if (level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) level().destroyBlock(block, true, this);
        BlockPos above = block.above();
        work = 0;
        if (level().getBlockState(above).is(BlockTags.LOGS) && random.nextInt(4) != 0) {
            block = above;
            actTicks = 2;
        } else {
            start(Act.STAND, 20 + random.nextInt(30));
        }
    }

    private void chest() {
        if (work < 0 || actTicks == 1) work = 0;
        if (!reach()) return;
        if (work++ == 0) {
            sound(SoundEvents.CHEST_OPEN, 0.6F, 1.0F);
            actLength = actTicks + 60 + random.nextInt(80);
        }
        if (actTicks >= actLength - 1) {
            sound(SoundEvents.CHEST_CLOSE, 0.6F, 1.0F);
            start(Act.STAND, 20);
        }
    }

    private void eat() {
        if (actTicks % 4 == 0) sound(SoundEvents.GENERIC_EAT, 0.7F, 0.9F + random.nextFloat() * 0.2F);
        if (actTicks >= 30) start(Act.STAND, 30); // stops before the food would be used up
    }

    /** Sprints at whoever hit it, circles a little, swings when in reach. */
    private void fight() {
        if (gone(friend) || actTicks >= actLength || friend.isCreative() && actTicks > 100) {
            start(Act.STAND, 40);
            return;
        }
        double d = distanceTo(friend);
        lookAtFace(friend);
        if (d > 2.8) {
            if (tickCount % 5 == 0) go(friend.position(), true);
        } else if (tickCount % 12 == 0) {
            Vec3 to = position().subtract(friend.position()).multiply(1, 0, 1).normalize()
                    .yRot(random.nextBoolean() ? 0.9F : -0.9F).scale(2.2).add(friend.position());
            go(to, false);
        }
        if (d < 2.9 && swingCooldown == 0 && hasLineOfSight(friend)) {
            swingCooldown = 11 + random.nextInt(6);
            swing(InteractionHand.MAIN_HAND);
            if (random.nextInt(5) != 0) doHurtTarget(friend); // people miss too
            if (onGround() && random.nextInt(3) == 0) getJumpControl().jump();
        }
    }

    private void flee() {
        if (getNavigation().isDone()) {
            Vec3 to = DefaultRandomPos.getPos(this, 20, 7);
            if (to != null) go(to, true);
        }
        watchTheWay();
        if (actTicks >= actLength) start(Act.STAND, 40);
    }

    // ---- being hit

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive() && source.getEntity() instanceof Player attacker
                && !attacker.isSpectator()) {
            if (getHealth() < 7) {
                start(Act.FLEE, 160);
            } else {
                if (act != Act.FIGHT) start(Act.FIGHT, 200);
                friend = attacker;
                actTicks = 0;
            }
        }
        return hurt;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.SCREAMER.get(); // and now they know
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 40, 0.3, 0.8, 0.3, 0.02);
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** The real one is back. */
    public void leave() {
        if (isRemoved() || level().isClientSide) return;
        if (act == Act.CHOP && block != null) level().destroyBlockProgress(getId(), block, -1);
        ((ServerLevel) level()).sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(),
                30, 0.3, 0.8, 0.3, 0.01);
        discard();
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

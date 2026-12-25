package com.horrormod.entity;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.compat.Speech;
import com.horrormod.compat.VoiceBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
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

    private enum Act { STAND, WALK, VISIT, FOLLOW, CHOP, MINE, BUILD, CHEST, EAT, ALONG, GIVE, REPLAY, FIGHT, FLEE }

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
    private String words = "";
    private int swingCooldown;
    private int faceTime;         // a short look at somebody, then back to its own business
    private int beside = 1;       // which side of the friend it walks on
    private List<Activity.Frame> route = List.of(); // the last three minutes of the real one
    private int frame, frameEnd;
    private boolean replaying, eats;
    private int nextEat = 1800, nextChest, nextGift = 600;
    private Activity.Done routine; // what the real one was doing before being taken
    private final List<ItemStack> bag = new ArrayList<>();   // what it has dug up itself
    private final List<BlockPos> built = new ArrayList<>();  // taken down again when it goes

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
        copy.routine = Activity.of(player);
        copy.route = Activity.route(player);
        copy.eats = Activity.ateLately(player);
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
            me.yawSpeed = me.yawSpeed * 0.66F + dy * 0.055F;
            me.pitchSpeed = me.pitchSpeed * 0.66F + dp * 0.05F;
            me.yHeadRot += Mth.clamp(me.yawSpeed, -9, 9);
            me.setXRot(Mth.clamp(me.getXRot() + Mth.clamp(me.pitchSpeed, -5, 5), -80, 80));
            // standing still, the body comes round only when the head has turned far enough
            if (me.getNavigation().isDone() && !me.replaying) {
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
            float turn = Mth.clamp(Mth.wrapDegrees(mob.getYRot() - before), -14, 14);
            mob.setYRot(before + turn);
        }
    }

    private void lookTo(Vec3 at) {
        Vec3 d = at.subtract(getEyePosition());
        wantYaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
        wantPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
    }

    private void lookAtFace(LivingEntity who) {
        lookTo(who.getEyePosition().add(0, -0.1, 0));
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
        if (replaying) {
            replaying = false;
            setPose(Pose.STANDING);
        }
        setItemInHand(InteractionHand.MAIN_HAND, usual.copy());
        act = next;
        actTicks = 0;
        actLength = length;
        halt();
    }

    /** Words it may say of its own accord, by what it is doing. */
    private String topic() {
        return switch (act) {
            case CHOP -> "дерев* руб* бревн*";
            case MINE -> "коп* камен* руд* шахт* алмаз* желез*";
            case BUILD -> "стро* дом* блок*";
            case CHEST -> "сундук* вещ* где";
            case EAT -> "ед* кушать голод*";
            case GIVE -> "держи лови на";
            default -> "смотри* пошли слушай*";
        };
    }

    private void say() {
        if (talking > 0 || owner() == null) return;
        talking = 200;
        VoiceBridge.remark(this, owner(), topic());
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
            case MINE -> mine();
            case BUILD -> build();
            case CHEST -> chest();
            case EAT -> eat();
            case ALONG -> along();
            case GIVE -> give();
            case REPLAY -> replay();
            case FIGHT -> fight();
            case FLEE -> flee();
        }

        if (crouch > 0) setPose(--crouch % 8 > 3 ? Pose.CROUCHING : Pose.STANDING);
        // now and then a sprint-jump on the way, as players do
        if (isSprinting() && onGround() && !getNavigation().isDone() && random.nextInt(45) == 0) getJumpControl().jump();
    }

    /** Listens to a friend: understands what is wanted, does it, and answers with a fitting phrase. */
    private void listen(Player near) {
        if (near != null && distanceTo(near) <= 18 && act != Act.FIGHT && act != Act.FLEE) {
            VoiceBridge.Heard last = VoiceBridge.latest(near.getUUID());
            if (last != null && last.time() > heard) {
                heard = last.time();
                if (System.currentTimeMillis() - last.time() < 6000 && !near.getUUID().equals(owner())) {
                    words = last.text();
                    friend = near;
                    replyIn = 6 + random.nextInt(14); // a moment of thought
                }
            }
        }
        if (replyIn > 0 && --replyIn == 0) {
            replyIn = -1;
            if (!gone(friend)) {
                understood(Speech.intent(words));
                if (owner() != null) VoiceBridge.reply(this, owner(), words);
                faceTime = 25 + random.nextInt(25);
                talking = 100;
            }
        }
        if (faceTime > 0 && !gone(friend)) {
            faceTime--;
            if (getNavigation().isDone() && !replaying) lookAtFace(friend);
        }
    }

    private void understood(Speech.Intent intent) {
        Player who = friend;
        switch (intent) {
            case COME -> start(Act.VISIT, 160);
            case FOLLOW -> start(Act.FOLLOW, 900);
            case STAY -> {
                start(Act.STAND, 200);
                lookHold = 20;
            }
            case GIVE -> start(Act.GIVE, 200);
            case DANGER -> start(Act.FLEE, 80);
            case HELLO -> crouch = 24;
            default -> {
            }
        }
        friend = who;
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
        // above all: do again what the real one really did here
        if (random.nextInt(100) < 45 && beginReplay()) return;
        if (routine != null && random.nextInt(100) < 40 && begin(routine.kind())) return;
        if (eats && tickCount > nextEat) {
            for (ItemStack stack : hotbar) {
                if (stack.isEdible()) {
                    nextEat = tickCount + 6000 + random.nextInt(3000); // a meal, not a habit
                    start(Act.EAT, 40);
                    setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
                    startUsingItem(InteractionHand.MAIN_HAND);
                    return;
                }
            }
        }
        int r = random.nextInt(100);
        if (near != null && r < 25) {
            start(Act.ALONG, 300 + random.nextInt(500));
            friend = near;
            beside = random.nextBoolean() ? 1 : -1;
            return;
        }
        if (near != null && r < 32 && !bag.isEmpty() && tickCount > nextGift) {
            nextGift = tickCount + 2400;
            start(Act.GIVE, 200);
            friend = near;
            return;
        }
        if (r < 55 && begin(Activity.Kind.CHOP)) return;
        if (r < 62 && tickCount > nextChest && begin(Activity.Kind.CHEST)) {
            nextChest = tickCount + 1800;
            return;
        }
        Vec3 to = DefaultRandomPos.getPos(this, 16, 6);
        if (to != null && r < 96) {
            start(Act.WALK, 300);
            goal = to;
            go(to, random.nextInt(4) == 0);
            return;
        }
        start(Act.STAND, 15 + random.nextInt(30));
    }

    /** Picks a stretch of the recorded route that starts close by and actually goes somewhere. */
    private boolean beginReplay() {
        for (int i = 0; i < 40 && route.size() > 120; i++) {
            int from = random.nextInt(route.size() - 100);
            Activity.Frame a = route.get(from), b = route.get(from + 80);
            double near = distanceToSqr(a.x(), a.y(), a.z());
            double moved = new Vec3(a.x(), a.y(), a.z()).distanceToSqr(b.x(), b.y(), b.z());
            if (near > 144 || moved < 9) continue;
            start(Act.REPLAY, 900);
            frame = from;
            frameEnd = Math.min(route.size(), from + 100 + random.nextInt(250));
            return true;
        }
        return false;
    }

    private void replay() {
        if (frame >= frameEnd || actTicks >= actLength) {
            start(Act.STAND, 10 + random.nextInt(20));
            return;
        }
        Activity.Frame f = route.get(frame);
        double off = distanceToSqr(f.x(), f.y(), f.z());
        if (!replaying) { // first walk to where that stretch begins
            if (off > 1.5) {
                if (tickCount % 10 == 0 || getNavigation().isDone()) go(new Vec3(f.x(), f.y(), f.z()), off > 64);
                watchTheWay();
                if (actTicks > 200) start(Act.STAND, 10);
                return;
            }
            halt();
            replaying = true;
        }
        if (off > 25) { // the way is no longer there
            start(Act.STAND, 10);
            return;
        }
        Activity.Frame ahead = route.get(Math.min(frameEnd - 1, frame + 3));
        if (distanceToSqr(ahead.x(), getY(), ahead.z()) > 0.12) {
            setSprinting(f.sprint());
            getMoveControl().setWantedPosition(ahead.x(), ahead.y(), ahead.z(), f.sprint() ? SPRINT : WALK);
        } else {
            setSprinting(false);
        }
        if (faceTime <= 0) {
            wantYaw = f.yaw();
            wantPitch = f.pitch();
        }
        setPose(f.crouch() ? Pose.CROUCHING : Pose.STANDING);
        if (f.swing() && tickCount % 6 == 0) swing(InteractionHand.MAIN_HAND);
        if (tickCount % 2 == 0) {
            frame++;
            // a long stand-still (away from the keyboard) is not worth repeating
            if (frame + 60 < frameEnd) {
                Activity.Frame later = route.get(frame + 60);
                if (new Vec3(f.x(), f.y(), f.z()).distanceToSqr(later.x(), later.y(), later.z()) < 0.05) frame += 45;
            }
        }
    }

    private boolean begin(Activity.Kind kind) {
        BlockPos at = null;
        Act next;
        switch (kind) {
            case CHOP -> {
                next = Act.CHOP;
                at = find(true);
            }
            case MINE -> {
                next = Act.MINE;
                at = findRock();
            }
            case BUILD -> {
                next = Act.BUILD;
                at = built.size() < 8 ? buildSpot() : null;
            }
            case CHEST -> {
                next = Act.CHEST;
                at = find(false);
            }
            default -> {
                return false;
            }
        }
        if (at == null) return false;
        start(next, next == Act.MINE || next == Act.CHOP ? 400 : 250);
        block = at;
        if (next == Act.CHOP) hold(AxeItem.class);
        if (next == Act.MINE) hold(PickaxeItem.class);
        if (next == Act.BUILD) setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(routine.block()));
        return true;
    }

    private void hold(Class<?> tool) {
        for (ItemStack stack : hotbar) {
            if (tool.isInstance(stack.getItem())) {
                setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
                return;
            }
        }
    }

    /** The same kind of rock or earth the real one was digging, with a side open to the air. */
    private BlockPos findRock() {
        BlockPos at = blockPosition(), best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-8, 0, -8), at.offset(8, 2, 8))) {
            BlockState state = level().getBlockState(p);
            if (!state.is(routine.block()) || !Activity.natural(state)) continue;
            boolean open = false;
            for (Direction side : Direction.values()) open |= level().getBlockState(p.relative(side)).isAir();
            double d = p.distSqr(at);
            if (open && d < bestDistance) {
                best = p.immutable();
                bestDistance = d;
            }
        }
        return best;
    }

    /** A free place on the ground, by the spot where the real one was building if that is near. */
    private BlockPos buildSpot() {
        BlockPos centre = routine.pos().closerThan(blockPosition(), 20) ? routine.pos() : blockPosition();
        for (int i = 0; i < 30; i++) {
            BlockPos p = centre.offset(random.nextInt(7) - 3, random.nextInt(3) - 1, random.nextInt(7) - 3);
            if (p.distSqr(blockPosition()) < 4) continue;
            if (level().getBlockState(p).isAir() && level().getBlockState(p.below()).isFaceSturdy(level(), p.below(), Direction.UP)
                    && level().getEntitiesOfClass(LivingEntity.class, new AABB(p)).isEmpty()) return p;
        }
        return null;
    }

    private void build() {
        if (!reach()) return;
        if (++work < 12) return;
        work = 0;
        if (level().getBlockState(block).isAir() && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && level().getEntitiesOfClass(LivingEntity.class, new AABB(block)).isEmpty()) {
            swing(InteractionHand.MAIN_HAND);
            level().setBlockAndUpdate(block, routine.block().defaultBlockState());
            sound(routine.block().defaultBlockState().getSoundType().getPlaceSound(), 1.0F, 0.9F);
            built.add(block);
        }
        start(Act.STAND, 15 + random.nextInt(25));
        if (random.nextInt(3) != 0) begin(Activity.Kind.BUILD);
    }

    private void mine() {
        if (actTicks == 1) work = 0;
        if (!reach()) return;
        BlockState state = level().getBlockState(block);
        if (!Activity.natural(state)) {
            start(Act.STAND, 20);
            return;
        }
        if (++work % 5 == 1) {
            swing(InteractionHand.MAIN_HAND);
            sound(state.getSoundType().getHitSound(), 0.6F, 0.8F);
        }
        level().destroyBlockProgress(getId(), block, Math.min(9, work / 5));
        if (work < 50) return;
        dig(state);
        start(Act.STAND, 10 + random.nextInt(30));
        if (random.nextInt(4) != 0) begin(Activity.Kind.MINE);
    }

    /** Breaks the block and keeps what falls out of it. */
    private void dig(BlockState state) {
        level().destroyBlockProgress(getId(), block, -1);
        if (!level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        bag.addAll(Block.getDrops(state, (ServerLevel) level(), block, null, this, getMainHandItem()));
        level().destroyBlock(block, false, this);
    }

    /** Keeps the friend company: walks a few steps to one side, stops when they stop. */
    private void along() {
        if (gone(friend) || actTicks >= actLength) {
            start(Act.STAND, 30);
            return;
        }
        double d = distanceTo(friend);
        if (d > 6.5) {
            if (tickCount % 20 == 0 || getNavigation().isDone()) {
                Vec3 side = Vec3.directionFromRotation(0, friend.getYRot() + 90 * beside).scale(3);
                go(friend.position().add(side), friend.isSprinting() || d > 14);
            }
            watchTheWay();
        } else if (d < 4.5 && !getNavigation().isDone()) {
            halt();
        } else if (getNavigation().isDone()) {
            idleLook(null);
            if (random.nextInt(80) == 0) {
                Vec3 spot = DefaultRandomPos.getPos(this, 4, 2);
                if (spot != null && spot.distanceTo(friend.position()) < 6.5) go(spot, false);
            }
        } else {
            watchTheWay();
        }
    }

    /** Comes up and throws the friend a few blocks, as people do. */
    private void give() {
        if (gone(friend) || actTicks >= actLength) {
            start(Act.STAND, 30);
            return;
        }
        if (distanceTo(friend) > 4) {
            if (tickCount % 20 == 0 || getNavigation().isDone()) go(friend.position(), distanceTo(friend) > 12);
            watchTheWay();
            work = 0;
            return;
        }
        halt();
        lookAtFace(friend);
        if (actTicks < 2) work = 0;
        if (++work == 10) {
            ItemStack gift = gift();
            if (gift.isEmpty()) {
                start(Act.STAND, 30);
                return;
            }
            setItemInHand(InteractionHand.MAIN_HAND, gift.copy());
            work = 100;
            actLength = actTicks + 80;
        } else if (work == 115) {
            toss(getMainHandItem().copy());
            setItemInHand(InteractionHand.MAIN_HAND, usual.copy());
            if (random.nextBoolean()) say();
            if (random.nextInt(3) == 0) crouch = 24;
        } else if (work > 140) {
            start(Act.STAND, 40);
        }
    }

    /** Something it dug itself; failing that, a few of the cheap blocks the real one carries. */
    private ItemStack gift() {
        if (!bag.isEmpty()) return bag.remove(random.nextInt(bag.size()));
        for (ItemStack stack : hotbar) {
            if (stack.getItem() instanceof BlockItem item && Activity.cheap(item.getBlock().defaultBlockState())) {
                return new ItemStack(item, 1 + random.nextInt(3));
            }
        }
        return new ItemStack(random.nextBoolean() ? Blocks.DIRT : Blocks.OAK_PLANKS, 1 + random.nextInt(3));
    }

    private void toss(ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemEntity item = new ItemEntity(level(), getX(), getEyeY() - 0.3, getZ(), stack);
        item.setDeltaMovement(friend.position().subtract(position()).normalize().scale(0.28).add(0, 0.14, 0));
        item.setPickUpDelay(20);
        level().addFreshEntity(item);
        swing(InteractionHand.MAIN_HAND);
    }

    private void stand(Player near) {
        idleLook(near);
        if (actTicks >= actLength) next(near);
    }

    private void idleLook(Player near) {
        if (faceTime > 0 || --lookHold > 0) return;
        lookHold = 40 + random.nextInt(80);
        if (near != null && random.nextInt(9) == 0) {
            friend = near;
            faceTime = 15 + random.nextInt(20);
        } else {
            wantYaw += random.nextInt(5) == 0 ? random.nextInt(180) - 90 : random.nextInt(50) - 25;
            wantPitch = random.nextInt(8) == 0 ? 25 + random.nextInt(25) : random.nextInt(14) - 4;
        }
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
        if (random.nextInt(160) == 0) {
            glance = 10 + random.nextInt(18);
            wantYaw += random.nextBoolean() ? 55 + random.nextInt(50) : -55 - random.nextInt(50);
            wantPitch = random.nextInt(20) - 8;
        }
    }

    private void walk() {
        watchTheWay();
        if (random.nextInt(700) == 0) { // stops halfway, as if something caught its eye
            start(Act.STAND, 10 + random.nextInt(25));
        } else if (getNavigation().isDone() || actTicks >= actLength) {
            start(Act.STAND, 5 + random.nextInt(20));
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
            if (tickCount % 20 == 0 || getNavigation().isDone()) go(friend.position(), d > 12);
            watchTheWay();
        } else {
            if (!getNavigation().isDone()) {
                halt();
                faceTime = 30;
                if (random.nextInt(10) == 0) crouch = 24;
                if (random.nextInt(3) == 0) say();
            }
            idleLook(null);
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
            watchTheWay();
        } else {
            halt();
            idleLook(null);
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
        dig(level().getBlockState(block));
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
        pack();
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
        pack();
        discard();
    }

    private void pack() {
        if (level().isClientSide) return;
        bag.forEach(this::spawnAtLocation);
        bag.clear();
        for (BlockPos p : built) {
            if (routine != null && level().getBlockState(p).is(routine.block())) level().removeBlock(p, false);
        }
        built.clear();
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

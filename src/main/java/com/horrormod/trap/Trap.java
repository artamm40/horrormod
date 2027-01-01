package com.horrormod.trap;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.entity.MonsterBase;
import com.horrormod.net.Net;
import com.horrormod.net.TrapState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Taken to another place: a flat night taiga of its own. Hide and seek (30 seconds to hide,
 * one minute to stay alive), red light, green light down a forest path, or "don't blink":
 * find the campfire while it moves only when it is not being looked at.
 * One game at a time, since there is only one wendigo.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID)
public class Trap {
    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, "trap"));
    private static final int FLOOR = 64;            // where the player stands on the flat world
    private static final int HIDE_TICKS = 600, SEEK_TICKS = 1200, PATH = 180;
    public static final int HIDE_GAME = 0, LIGHT_GAME = 1, FIRE_GAME = 2;
    private static final String BACK = "HorrorTrapBack";

    // read by the voice chat thread
    private static volatile UUID voiceListener;
    private static volatile Vec3 voiceAt;

    public static UUID voiceListener() {
        return voiceListener;
    }

    public static Vec3 voiceListenerAt() {
        return voiceAt;
    }

    private static Session session;
    private static final Set<UUID> DOOMED = new HashSet<>();
    private static final Set<UUID> CAUGHT = new HashSet<>();

    private static class Session {
        UUID player;
        int game;                  // which of the three
        BlockPos start;
        Arena arena;
        MonsterBase deer;
        int ticks;
        // hide and seek
        int unseen;
        // red light, green light
        boolean red;
        int phaseLeft = 80, grace;
        Vec3 anchor;
        // don't blink
        BlockPos fire;
        int blinkIn = 200, dark;
    }

    public static boolean inTrap(Player player) {
        return player.level().dimension() == DIMENSION;
    }

    /** Snatches the player away. `game` picks the game. False if it cannot happen now. */
    public static boolean start(ServerPlayer player, int game) {
        ServerLevel level = player.server.getLevel(DIMENSION);
        if (session != null || level == null || inTrap(player)) return false;
        if (MonsterBase.all(player.server).stream().anyMatch(MonsterBase::busy)) return false;
        MonsterBase.all(player.server).forEach(MonsterBase::discard);

        CompoundTag back = new CompoundTag();
        back.putString("dim", player.level().dimension().location().toString());
        back.putDouble("x", player.getX());
        back.putDouble("y", player.getY());
        back.putDouble("z", player.getZ());
        player.getPersistentData().put(BACK, back);
        Stash.take(player);

        Session s = new Session();
        s.player = player.getUUID();
        s.game = game;
        s.arena = Arena.of(level, game, PATH, player.getRandom());
        s.start = s.arena.start();
        if (game == FIRE_GAME) s.fire = s.arena.campfire();
        player.stopRiding();
        player.teleportTo(level, s.start.getX() + 0.5,
                s.arena.ground(s.start.getX(), s.start.getZ()), s.start.getZ() + 0.5,
                game == LIGHT_GAME ? 0 : player.getRandom().nextInt(360), 0); // the path leads towards +Z
        player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 0.7F);
        session = s;
        if (game == HIDE_GAME) {
            player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Hide")));
        } else if (game == LIGHT_GAME) {
            spawnAtEnd(level, s);
        } else {
            player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("trap.horrormod.blink")));
        }
        return true;
    }

    private static void spawnAtEnd(ServerLevel level, Session s) {
        MonsterBase deer = HorrorMod.HOUND.get().create(level);
        int z = s.start.getZ() + 35;
        deer.moveTo(s.start.getX() + 0.5, s.arena.ground(s.start.getX(), z), z + 0.5, 180, 0);
        deer.startScript();
        deer.setNoAi(true);
        level.addFreshEntity(deer);
        s.deer = deer;
    }

    private static void sendBack(ServerPlayer player) {
        sendBack(player, false);
    }

    private static void sendBack(ServerPlayer player, boolean lost) {
        CompoundTag back = player.getPersistentData().getCompound(BACK);
        ServerLevel level = back.isEmpty() ? null : player.server.getLevel(
                ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(back.getString("dim"))));
        if (level != null) {
            player.teleportTo(level, back.getDouble("x"), back.getDouble("y"), back.getDouble("z"), player.getYRot(), 0);
        } else {
            ServerLevel home = player.server.overworld();
            BlockPos p = home.getSharedSpawnPos();
            player.teleportTo(home, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 0, 0);
        }
        player.getPersistentData().remove(BACK);
        Net.send(player, new TrapState(TrapState.NONE, 0, 0));
        Stash.tell(player, lost);
    }

    /** Ends the game; `message` is shown to the player once they are home. */
    public static void finish(ServerPlayer player, Component message) {
        finish(player, message, false);
    }

    private static void finish(ServerPlayer player, Component message, boolean lost) {
        if (session != null && session.player.equals(player.getUUID())) {
            if (session.deer != null) session.deer.discard();
            session = null;
            voiceListener = null;
        }
        if (inTrap(player)) sendBack(player, lost);
        if (message != null) player.displayClientMessage(message, true);
    }

    /** Lost: thrown back first, so that the things they drop are not left in the other world. */
    private static void lose(ServerPlayer player) {
        player.playNotifySound(ModSounds.SCREAMER.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
        finish(player, null, true);
        if (!player.isCreative()) DOOMED.add(player.getUUID());
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (DOOMED.remove(player.getUUID())) {
            player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
            return;
        }
        if (CAUGHT.remove(player.getUUID())) {
            lose(player);
            return;
        }
        Session s = session;
        if (s == null || !s.player.equals(player.getUUID())) {
            if (inTrap(player) && !player.isCreative() && !player.isSpectator()) sendBack(player); // left over
            return;
        }
        if (!inTrap(player)) { // got out some other way
            finish(player, null);
            Net.send(player, new TrapState(TrapState.NONE, 0, 0));
            return;
        }
        s.ticks++;
        voiceAt = player.position();
        voiceListener = player.getUUID();
        if (s.game == HIDE_GAME) tickHide(player, s);
        else if (s.game == LIGHT_GAME) tickLight(player, s);
        else tickFire(player, s);
    }

    private static void tickHide(ServerPlayer player, Session s) {
        ServerLevel level = player.serverLevel();
        boolean seeking = s.ticks > HIDE_TICKS;
        int left = seeking ? HIDE_TICKS + SEEK_TICKS - s.ticks : HIDE_TICKS - s.ticks;
        if (s.ticks % 20 == 1) {
            player.playNotifySound((s.ticks / 20) % 2 == 0 ? ModSounds.TICK.get() : ModSounds.TOCK.get(),
                    SoundSource.MASTER, 1.0F, 1.0F);
        }
        if (s.ticks == HIDE_TICKS + 1) { // time to hide is over: he starts looking
            player.playNotifySound(ModSounds.BELL.get(), SoundSource.MASTER, 1.0F, 1.0F);
        }
        if (s.ticks % 5 == 0) {
            Net.send(player, new TrapState(seeking ? TrapState.SEEK : TrapState.HIDE, (left + 19) / 20, 0));
        }
        // no running off to the edge of the world
        Vec3 centre = Vec3.atBottomCenterOf(s.start);
        if (player.position().subtract(centre).horizontalDistance() > 34) {
            Vec3 in = centre.add(player.position().subtract(centre).normalize().scale(32));
            player.teleportTo(in.x, s.arena.ground(in.x, in.z), in.z);
        }
        if (!seeking) return;
        if (s.deer == null || s.deer.isRemoved()) { // it arrives, somewhere away from the player
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            MonsterBase deer = HorrorMod.HOUND.get().create(level);
            double x = player.getX() + Math.cos(a) * 24, z = player.getZ() + Math.sin(a) * 24;
            deer.moveTo(x, s.arena.ground(x, z), z, 0, 0);
            deer.startScript();
            level.addFreshEntity(deer);
            s.deer = deer;
            deer.playSound(ModSounds.ROAR.get(), 3.0F, 0.9F);
        }
        if (left <= 0) {
            finish(player, Component.translatable("trap.horrormod.survived"));
            return;
        }
        MonsterBase deer = s.deer;
        boolean sees = sees(deer, player);
        int voice = com.horrormod.fear.Noise.speaking(player);
        boolean heard = voice > 0 && deer.distanceTo(player) < com.horrormod.fear.Noise.reach(voice);
        if (!sees && !deer.hunting() && heard) { // the voice gives the hiding place away
            if (s.ticks % 10 == 0) deer.getNavigation().moveTo(player.getX(), player.getY(), player.getZ(), 1.0);
        } else if (deer.hunting()) {
            s.unseen = sees || heard ? 0 : s.unseen + 1;
            if (s.unseen > 80) deer.loseTrail(); // hidden again for four seconds
        } else if (sees && !player.isCreative()) {
            s.unseen = 0;
            deer.chase(player);
        } else if (s.ticks % 60 == 0 || deer.getNavigation().isDone() && s.ticks % 20 == 0) {
            // it searches: wanders towards the player's part of the wood, but not straight to them
            Vec3 near = player.position().add((player.getRandom().nextDouble() - 0.5) * 24, 0,
                    (player.getRandom().nextDouble() - 0.5) * 24);
            Vec3 goal = DefaultRandomPos.getPosTowards(deer, 14, 4, near, Math.PI / 2);
            if (goal != null) deer.getNavigation().moveTo(goal.x, goal.y, goal.z, 0.9);
        }
    }

    /** In front of it, close enough and not behind anything. Sneaking makes the player harder to spot. */
    private static boolean sees(MonsterBase deer, ServerPlayer player) {
        double distance = deer.distanceTo(player);
        boolean sneaking = player.isCrouching();
        if (distance > (sneaking ? 9 : 20)) return false;
        Vec3 eye = deer.position().add(0, 1.8, 0);
        Vec3 to = player.getEyePosition().subtract(eye);
        boolean heard = player.isSprinting() && distance < 12 || distance < (sneaking ? 1.6 : 3);
        if (!heard && Vec3.directionFromRotation(0, deer.getYHeadRot()).dot(to.normalize()) < 0.45) return false;
        return deer.level().clip(new ClipContext(eye, player.getEyePosition(), ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, deer)).getType() == HitResult.Type.MISS;
    }

    private static void tickLight(ServerPlayer player, Session s) {
        ServerLevel level = player.serverLevel();
        // stay on the path
        double x = s.start.getX() + 0.5, off = player.getX() - x;
        if (Math.abs(off) > 3.4 || player.getZ() < s.start.getZ() - 2) {
            player.teleportTo(x + Math.signum(off) * Math.min(3.0, Math.abs(off)), player.getY(),
                    Math.max(player.getZ(), s.start.getZ()));
            s.anchor = null;
        }
        if (player.getZ() >= s.start.getZ() + PATH - 2) {
            finish(player, Component.translatable("trap.horrormod.reached"));
            return;
        }
        if (--s.phaseLeft <= 0) {
            s.red = !s.red;
            s.anchor = null;
            s.grace = 12; // time to react
            s.phaseLeft = s.red ? 40 + player.getRandom().nextInt(40) : 35 + player.getRandom().nextInt(55);
            if (!s.red && s.deer != null) { // while turned away it moves on ahead, always in sight
                double z = Math.min(s.start.getZ() + PATH + 2.5, player.getZ() + 35);
                s.deer.setPos(s.start.getX() + 0.5, s.arena.ground(s.start.getX() + 0.5, z), z);
            }
            player.playNotifySound(s.red ? ModSounds.LIGHT_RED.get() : ModSounds.LIGHT_GREEN.get(),
                    SoundSource.MASTER, 1.0F, 1.0F);
        }
        if (s.deer != null) { // on green it turns its back, on red it stares
            float yaw = s.red ? 180 : 0;
            s.deer.setYRot(yaw);
            s.deer.setYBodyRot(yaw);
            s.deer.setYHeadRot(yaw);
        }
        if (s.red) {
            if (s.grace > 0) s.grace--;
            else if (s.anchor == null) s.anchor = player.position();
            else if (player.position().distanceTo(s.anchor) > 0.2) {
                lose(player); // one mistake is enough
                return;
            }
        }
        if (s.ticks % 3 == 0) {
            Net.send(player, new TrapState(s.red ? TrapState.RED : TrapState.GREEN, 0, 0));
        }
    }

    /** It stands while looked at and runs while not; now and then the player has to blink. */
    private static void tickFire(ServerPlayer player, Session s) {
        ServerLevel level = player.serverLevel();
        Vec3 centre = Vec3.atBottomCenterOf(s.start);
        if (player.position().subtract(centre).horizontalDistance() > 64) {
            Vec3 in = centre.add(player.position().subtract(centre).normalize().scale(62));
            player.teleportTo(in.x, s.arena.ground(in.x, in.z), in.z);
        }
        Vec3 fire = Vec3.atBottomCenterOf(s.fire);
        if (player.position().subtract(fire).horizontalDistance() < 3.5) {
            finish(player, Component.translatable("trap.horrormod.fire"));
            return;
        }
        if (s.ticks % 40 == 1) { // heard from far off
            level.playSound(null, s.fire, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 4.0F, 1.0F);
        }
        if (s.dark > 0) s.dark--;
        if (s.ticks % 3 == 0) {
            Net.send(player, new TrapState(s.dark > 0 ? TrapState.BLINK : TrapState.FIRE, 0, 0));
        }
        if (s.ticks < 100) return; // a few seconds to look around
        if (s.deer == null || s.deer.isRemoved()) {
            MonsterBase deer = HorrorMod.HOUND.get().create(level);
            Vec3 at = behind(player, s.arena, 26);
            deer.moveTo(at.x, at.y, at.z, 0, 0);
            deer.startScript();
            level.addFreshEntity(deer);
            s.deer = deer;
            deer.playSound(ModSounds.ROAR.get(), 3.0F, 0.9F);
        }
        MonsterBase deer = s.deer;

        if (--s.blinkIn == 20) { // a warning just before the eyes close
            player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 1.0F);
        }
        if (s.blinkIn <= 0) {
            s.blinkIn = 160 + player.getRandom().nextInt(80);
            s.dark = 12;
            Net.send(player, new TrapState(TrapState.BLINK, 0, 0));
            Vec3 to = player.position().subtract(deer.position());
            double gap = to.horizontalDistance();
            double jump = Math.min(4.0, gap - 2.5); // never a kill out of the dark, only very close
            if (jump > 0) {
                Vec3 p = deer.position().add(to.x / gap * jump, 0, to.z / gap * jump);
                if (level.noCollision(deer, deer.getBoundingBox().move(p.subtract(deer.position())))) {
                    deer.teleportTo(p.x, p.y, p.z);
                }
            }
        }

        if (deer.distanceTo(player) < 1.8) {
            lose(player);
            return;
        }
        Vec3 middle = deer.position().add(0, deer.getBbHeight() * 0.6, 0);
        boolean watched = s.dark == 0 && deer.distanceTo(player) < 48
                && player.getLookAngle().dot(middle.subtract(player.getEyePosition()).normalize()) > 0.5
                && player.hasLineOfSight(deer);
        if (watched) {
            if (!deer.isNoAi()) { // frozen where it is
                deer.getNavigation().stop();
                deer.setDeltaMovement(Vec3.ZERO);
                deer.setNoAi(true);
            }
            return;
        }
        deer.setNoAi(false);
        if (deer.distanceTo(player) > 40) { // left too far behind: it turns up again, unseen
            Vec3 at = behind(player, s.arena, 24);
            deer.teleportTo(at.x, at.y, at.z);
        }
        if (s.ticks % 10 == 0) {
            if (deer.distanceTo(player) < 3.5 || !deer.getNavigation().moveTo(player, 1.16)) {
                deer.getMoveControl().setWantedPosition(player.getX(), player.getY(), player.getZ(), 1.16);
            }
        }
    }

    /** A free spot on the ground somewhere behind the player's back. */
    private static Vec3 behind(ServerPlayer player, Arena arena, double distance) {
        Vec3 at = player.position();
        for (int i = 0; i < 12; i++) {
            double yaw = Math.toRadians(player.getYRot() + 180 + (player.getRandom().nextDouble() - 0.5) * 100);
            double x = player.getX() - Math.sin(yaw) * distance, z = player.getZ() + Math.cos(yaw) * distance;
            at = new Vec3(x, arena.ground(x, z), z);
            if (player.serverLevel().noCollision(HorrorMod.HOUND.get().getSpawnAABB(at.x, at.y, at.z))) break;
        }
        return at;
    }

    /** Killed by it while hiding: the same as losing. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && session != null
                && session.player.equals(player.getUUID()) && inTrap(player)) {
            event.setCanceled(true);
            player.setHealth(1.0F);
            CAUGHT.add(player.getUUID()); // moved home on the next tick, not in the middle of the blow
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (session != null && session.player.equals(event.getEntity().getUUID())) {
            if (session.deer != null) session.deer.discard();
            session = null;
            voiceListener = null; // they are sent home when they come back
        }
    }

    @SubscribeEvent
    public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        session = null;
            voiceListener = null;
        DOOMED.clear();
        CAUGHT.clear();
    }

    @SubscribeEvent
    public static void breaking(BlockEvent.BreakEvent event) {
        if (inTrap(event.getPlayer()) && !event.getPlayer().isCreative()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void placing(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player p && inTrap(p) && !p.isCreative()) event.setCanceled(true);
    }

    /** Stops the game from even trying to spawn animals and monsters there. */
    @SubscribeEvent
    public static void spawning(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.SpawnPlacementCheck event) {
        if (event.getLevel().getLevel().dimension() == DIMENSION) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    /** Nothing else lives there. */
    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().dimension() == DIMENSION && event.getEntity() instanceof Mob
                && !(event.getEntity() instanceof MonsterBase)) {
            event.setCanceled(true);
        }
    }
}

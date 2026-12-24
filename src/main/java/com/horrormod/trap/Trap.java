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
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Taken to another place: a flat night taiga of its own. Either hide and seek (30 seconds to hide,
 * one minute to stay alive) or red light, green light down a forest path.
 * One game at a time, since there is only one wendigo.
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Trap {
    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(HorrorMod.ID, "trap"));
    private static final int FLOOR = 64;            // where the player stands on the flat world
    private static final int HIDE_TICKS = 600, SEEK_TICKS = 1200, PATH = 60;
    private static final String BACK = "HorrorTrapBack";

    private static Session session;
    private static final Set<UUID> DOOMED = new HashSet<>();
    private static final Set<UUID> CAUGHT = new HashSet<>();

    private static class Session {
        UUID player;
        boolean hiding;            // which of the two games
        BlockPos start;
        MonsterBase deer;
        int ticks;
        // hide and seek
        int unseen;
        // red light, green light
        boolean red;
        int phaseLeft = 80, grace, strikes;
        boolean struck;
        Vec3 anchor;
    }

    public static boolean inTrap(Player player) {
        return player.level().dimension() == DIMENSION;
    }

    /** Snatches the player away. `hide` picks the game. False if it cannot happen now. */
    public static boolean start(ServerPlayer player, boolean hide) {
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

        Session s = new Session();
        s.player = player.getUUID();
        s.hiding = hide;
        s.start = new BlockPos(player.getRandom().nextInt(200000) - 100000, FLOOR,
                player.getRandom().nextInt(200000) - 100000);
        if (hide) Arena.hiding(level, s.start, player.getRandom());
        else Arena.path(level, s.start, PATH);
        player.stopRiding();
        player.teleportTo(level, s.start.getX() + 0.5, FLOOR, s.start.getZ() + 0.5, 0, 0); // facing +Z
        player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 0.7F);
        session = s;
        if (hide) player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Hide")));
        else spawnAtEnd(level, s);
        return true;
    }

    private static void spawnAtEnd(ServerLevel level, Session s) {
        MonsterBase deer = HorrorMod.HOUND.get().create(level);
        deer.moveTo(s.start.getX() + 0.5, FLOOR, s.start.getZ() + PATH + 2.5, 180, 0);
        deer.startScript();
        deer.setNoAi(true);
        level.addFreshEntity(deer);
        s.deer = deer;
    }

    private static void sendBack(ServerPlayer player) {
        CompoundTag back = player.getPersistentData().getCompound(BACK);
        ServerLevel level = back.isEmpty() ? null : player.server.getLevel(
                ResourceKey.create(Registries.DIMENSION, new ResourceLocation(back.getString("dim"))));
        if (level != null) {
            player.teleportTo(level, back.getDouble("x"), back.getDouble("y"), back.getDouble("z"), player.getYRot(), 0);
        } else {
            ServerLevel home = player.server.overworld();
            BlockPos p = home.getSharedSpawnPos();
            player.teleportTo(home, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 0, 0);
        }
        player.getPersistentData().remove(BACK);
        Net.send(player, new TrapState(TrapState.NONE, 0, 0));
    }

    /** Ends the game; `message` is shown to the player once they are home. */
    public static void finish(ServerPlayer player, String message) {
        if (session != null && session.player.equals(player.getUUID())) {
            if (session.deer != null) session.deer.discard();
            session = null;
        }
        if (inTrap(player)) sendBack(player);
        if (message != null) player.displayClientMessage(Component.literal(message), true);
    }

    /** Lost: thrown back first, so that the things they drop are not left in the other world. */
    private static void lose(ServerPlayer player) {
        player.playNotifySound(ModSounds.SCREAMER.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
        finish(player, null);
        if (!player.isCreative()) DOOMED.add(player.getUUID());
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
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
        if (s.hiding) tickHide(player, s);
        else tickLight(player, s);
    }

    private static void tickHide(ServerPlayer player, Session s) {
        ServerLevel level = player.serverLevel();
        boolean seeking = s.ticks > HIDE_TICKS;
        int left = seeking ? HIDE_TICKS + SEEK_TICKS - s.ticks : HIDE_TICKS - s.ticks;
        if (s.ticks % 20 == 1) {
            player.playNotifySound(ModSounds.TICK.get(), SoundSource.MASTER, 1.0F, (s.ticks / 20) % 2 == 0 ? 1.0F : 0.8F);
        }
        if (s.ticks % 5 == 0) {
            Net.send(player, new TrapState(seeking ? TrapState.SEEK : TrapState.HIDE, (left + 19) / 20, 0));
        }
        // no running off to the edge of the world
        Vec3 centre = Vec3.atBottomCenterOf(s.start);
        if (player.position().subtract(centre).horizontalDistance() > 34) {
            Vec3 in = centre.add(player.position().subtract(centre).normalize().scale(32));
            player.teleportTo(in.x, FLOOR, in.z);
        }
        if (!seeking) return;
        if (s.deer == null || s.deer.isRemoved()) { // it arrives, somewhere away from the player
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            MonsterBase deer = HorrorMod.HOUND.get().create(level);
            deer.moveTo(player.getX() + Math.cos(a) * 24, FLOOR, player.getZ() + Math.sin(a) * 24, 0, 0);
            deer.startScript();
            level.addFreshEntity(deer);
            s.deer = deer;
            deer.playSound(ModSounds.ROAR.get(), 3.0F, 0.9F);
        }
        if (left <= 0) {
            finish(player, "Ты выжил. Он тебя отпустил...");
            return;
        }
        MonsterBase deer = s.deer;
        boolean sees = sees(deer, player);
        if (deer.hunting()) {
            s.unseen = sees ? 0 : s.unseen + 1;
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
            finish(player, "Ты дошёл. Он тебя отпустил...");
            return;
        }
        if (--s.phaseLeft <= 0) {
            s.red = !s.red;
            s.struck = false;
            s.anchor = null;
            s.grace = 12; // time to react
            s.phaseLeft = s.red ? 40 + player.getRandom().nextInt(40) : 35 + player.getRandom().nextInt(55);
            player.playNotifySound(s.red ? ModSounds.ROAR.get() : ModSounds.RATTLE.get(), SoundSource.HOSTILE,
                    s.red ? 0.7F : 1.0F, 1.0F);
        }
        if (s.deer != null) { // on green it turns its back, on red it stares
            float yaw = s.red ? 180 : 0;
            s.deer.setYRot(yaw);
            s.deer.setYBodyRot(yaw);
            s.deer.setYHeadRot(yaw);
        }
        if (s.red && !s.struck) {
            if (s.grace > 0) s.grace--;
            else if (s.anchor == null) s.anchor = player.position();
            else if (player.position().distanceTo(s.anchor) > 0.2) {
                s.struck = true;
                s.strikes++;
                player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 1.2F);
                if (s.strikes >= 3) {
                    lose(player);
                    return;
                }
            }
        }
        if (s.ticks % 3 == 0) {
            Net.send(player, new TrapState(s.red ? TrapState.RED : TrapState.GREEN, 0, s.strikes));
        }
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
            session = null; // they are sent home when they come back
        }
    }

    @SubscribeEvent
    public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        session = null;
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

    /** Nothing else lives there. */
    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().dimension() == DIMENSION && event.getEntity() instanceof Mob
                && !(event.getEntity() instanceof MonsterBase)) {
            event.setCanceled(true);
        }
    }
}

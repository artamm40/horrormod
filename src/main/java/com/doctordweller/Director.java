package com.doctordweller;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Decides when the doctor calls on each player: the sicker, the sooner. */
@Mod.EventBusSubscriber(modid = DoctorDweller.ID)
public class Director {
    /** Seconds between visits for each stage, shortest and longest. */
    private static final int[][] PAUSE = {{420, 600}, {240, 360}, {150, 240}, {80, 140}, {45, 80}};
    private static final class State {
        int stage = -1;
        long next;
        Doctor doctor;
    }
    private static final Map<UUID, State> STATES = new HashMap<>();

    /** 0 under a quarter, 1 under half, 2 under three quarters, 3 below full, 4 full. */
    public static int stage(int disease) {
        return Math.min(4, disease * 4 / Disease.MAX);
    }

    private static long pause(ServerPlayer player, int stage) {
        return 20L * (PAUSE[stage][0] + player.getRandom().nextInt(PAUSE[stage][1] - PAUSE[stage][0]));
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 20 != 0 || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        long now = player.level().getGameTime();
        int stage = stage(Disease.get(player));
        State s = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        if (s.stage < 0) {
            s.stage = stage;
            s.next = now + pause(player, stage);
        } else if (stage != s.stage) {
            player.displayClientMessage(Component.translatable(stage > s.stage
                    ? "msg.doctordweller.stage" + stage : "msg.doctordweller.better"), true);
            // worse: he hurries; better: he waits again
            s.next = stage > s.stage ? Math.min(s.next, now + pause(player, stage) / 3) : now + pause(player, stage);
            s.stage = stage;
        }
        if (s.doctor != null) {
            if (!s.doctor.isRemoved()) return;
            s.doctor = null;
            s.next = now + pause(player, stage);
        }
        if (player.level().getDifficulty() == Difficulty.PEACEFUL || Disease.isProtected(player)) return;
        if (now >= s.next && !send(player, s)) s.next = now + 200;
    }

    private static boolean send(ServerPlayer player, State s) {
        ServerLevel level = player.serverLevel();
        int stage = stage(Disease.get(player));
        if (!level.getEntitiesOfClass(Doctor.class, new AABB(player.blockPosition()).inflate(64), d -> !d.shouldBeSaved()).isEmpty())
            return false;   // one visit at a time in one place
        // when he only watches he must be in view; when he comes for you, out of it
        BlockPos pos = stage <= 1 ? spot(player, stage == 0 ? 28 : 18, stage == 0 ? 40 : 28, false)
                : spot(player, 12, 24, true);
        if (pos == null) return false;
        Doctor doctor = DoctorDweller.DOCTOR.get().create(level);
        if (doctor == null) return false;
        double dx = player.getX() - pos.getX() - 0.5, dz = player.getZ() - pos.getZ() - 0.5;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        doctor.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        doctor.setYHeadRot(yaw);
        doctor.setYBodyRot(yaw);
        doctor.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null, null);
        doctor.visit(player, stage);
        level.addFreshEntity(doctor);
        s.doctor = doctor;
        if (stage >= 2) level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 1.0F, 0.7F);
        return true;
    }

    /** Somewhere to stand, ahead of the player or behind, between two distances. */
    static BlockPos spot(ServerPlayer player, int near, int far, boolean behind) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getViewVector(1);
        double facing = Math.atan2(look.z, look.x) + (behind ? Math.PI : 0);
        for (int i = 0; i < 80; i++) {
            // the first tries keep to the wanted side; after that anywhere will do
            double angle = i < 55 ? facing + (player.getRandom().nextDouble() - 0.5) * (behind ? 2.4 : 1.2)
                    : player.getRandom().nextDouble() * Math.PI * 2;
            double r = near + player.getRandom().nextDouble() * (far - near);
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * r), z = (int) Math.floor(player.getZ() + Math.sin(angle) * r);
            for (int y = player.getBlockY() + 7; y >= player.getBlockY() - 8; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                if (!level.isLoaded(pos) || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP))
                    continue;
                if (!free(level, pos) || !free(level, pos.above()) || !free(level, pos.above(2))) continue;
                if (!behind && i < 40 && !visible(player, pos)) continue;
                return pos;
            }
        }
        return null;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
    }

    private static boolean visible(ServerPlayer player, BlockPos pos) {
        var hit = player.level().clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(),
                Vec3.atBottomCenterOf(pos).add(0, 1.7, 0), net.minecraft.world.level.ClipContext.Block.VISUAL,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** /doctor visit, for testing; needs cheats. */
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("doctor").requires(c -> c.hasPermission(2))
                .then(Commands.literal("visit").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    State s = STATES.computeIfAbsent(player.getUUID(), id -> new State());
                    if (s.doctor != null && !s.doctor.isRemoved()) s.doctor.discard();
                    s.doctor = null;
                    if (send(player, s)) return 1;
                    ctx.getSource().sendFailure(Component.translatable("msg.doctordweller.nospot"));
                    return 0;
                })));
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        STATES.clear();
    }
}

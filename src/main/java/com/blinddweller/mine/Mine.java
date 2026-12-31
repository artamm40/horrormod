package com.blinddweller.mine;

import com.blinddweller.BlindDweller;
import com.blinddweller.entity.Dweller;
import com.blinddweller.noise.Noise;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The mines. Time spent down there, and noise above all, draw it closer: first only signs of it,
 * then it digs its way in. One visit at a time, with a long quiet after.
 */
@Mod.EventBusSubscriber(modid = BlindDweller.ID)
public final class Mine {
    public static final GameRules.Key<GameRules.BooleanValue> HUNTS =
            GameRules.register("dwellerHunts", GameRules.Category.MOBS, GameRules.BooleanValue.create(true));
    public static final String[] EVENTS = {"clicks", "grit", "echo", "scratch", "torch", "breath", "scream", "arrive", "burrow", "stare"};

    private static final float ARRIVES = 100;
    private static final int REST = 20 * 60 * 3;

    private static final class Watch {
        float pressure;
        int rest, nextSign = 20 * 25, under;
        /** Ticks of open night still to pass before it next stands and looks. */
        int nextStare = -1;
        String lastSign = "";
    }

    private record Later(int[] left, Runnable run) {}

    private static final Map<UUID, Watch> WATCHED = new HashMap<>();
    private static final List<Later> LATER = new ArrayList<>();
    private static boolean visiting, coming;

    /** Deep enough and roofed over: no sky at all. */
    public static boolean under(ServerLevel level, BlockPos p) {
        return level.dimensionType().hasSkyLight() && p.getY() < level.getSeaLevel() - 6
                && level.getBrightness(LightLayer.SKY, p) == 0;
    }

    public static void addPressure(ServerPlayer p, float amount) {
        watch(p).pressure += amount;
    }

    private static Watch watch(ServerPlayer p) {
        return WATCHED.computeIfAbsent(p.getUUID(), id -> new Watch());
    }

    public static void later(int ticks, Runnable run) {
        LATER.add(new Later(new int[]{ticks}, run));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (Later l : new ArrayList<>(LATER)) {
            if (--l.left()[0] <= 0) {
                LATER.remove(l);
                l.run().run();
            }
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 0) return;
        boolean there = coming || exists(server);
        if (visiting && !there) {
            WATCHED.values().forEach(w -> {
                w.pressure = 0;
                w.rest = REST;
            });
        }
        visiting = there;
        if (!server.getGameRules().getBoolean(HUNTS)) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
            Watch w = watch(p);
            night(p, w);
            if (w.rest > 0) {
                w.rest -= 20;
                continue;
            }
            ServerLevel level = p.serverLevel();
            if (!under(level, p.blockPosition())) {
                w.under = 0;
                w.pressure = Math.max(0, w.pressure - 1.5F);
                continue;
            }
            w.under += 20;
            if (there) { // here already: no more signs, but now and then it takes the short way
                if (Noise.level(p) >= 3 && p.getRandom().nextFloat() < 0.02F) rushAt(p);
                continue;
            }
            // about three minutes for a quiet one, one for someone mining away
            w.pressure += 0.55F + Noise.level(p) * 0.25F;
            if (w.pressure >= ARRIVES) {
                boolean fast = p.getRandom().nextFloat() < 0.35F && play(p, "burrow");
                if (fast || play(p, "arrive")) w.pressure = 0;
                else w.pressure = ARRIVES - 10;
            } else if ((w.nextSign -= 20) <= 0 && w.under > 20 * 20) {
                String sign = pick(p.getRandom(), w.pressure);
                if (!sign.equals(w.lastSign) && play(p, sign)) w.lastSign = sign;
                w.nextSign = 20 * (18 + p.getRandom().nextInt(22));
            }
        }
    }

    private static String pick(RandomSource random, float pressure) {
        String[] from = pressure < 35 ? new String[]{"clicks", "grit", "echo"}
                : pressure < 70 ? new String[]{"echo", "scratch", "torch", "grit"}
                : new String[]{"scratch", "torch", "breath", "scream"};
        return from[random.nextInt(from.length)];
    }

    private static boolean exists(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (var e : level.getAllEntities()) if (e instanceof Dweller d && d.isAlive() && !d.isWatcher()) return true;
        }
        return false;
    }

    // ---- at night, under the open sky ----

    public static void dueStare(ServerPlayer p) {
        watch(p).nextStare = 0;
    }

    private static void night(ServerPlayer p, Watch w) {
        ServerLevel level = p.serverLevel();
        if (!level.dimensionType().hasSkyLight() || !level.isNight() || !level.canSeeSky(p.blockPosition())) return;
        if (w.nextStare < 0) w.nextStare = 20 * (50 + p.getRandom().nextInt(80));
        if ((w.nextStare -= 20) > 0) return;
        // once or twice a night; if there is nowhere to stand just now, try again shortly
        w.nextStare = stare(p) ? 20 * (150 + p.getRandom().nextInt(180)) : 20 * 10;
    }

    private static boolean anyDweller(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (var e : level.getAllEntities()) if (e instanceof Dweller d && d.isAlive()) return true;
        }
        return false;
    }

    /** Sends off the one only looking, so that another can come for real. */
    private static void dropWatchers(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            List<net.minecraft.world.entity.Entity> gone = new ArrayList<>();
            for (var e : level.getAllEntities()) if (e instanceof Dweller d && d.isWatcher()) gone.add(e);
            gone.forEach(net.minecraft.world.entity.Entity::discard);
        }
    }

    /** Somewhere far, within sight, a little to one side of where you face. */
    private static boolean stare(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (coming || anyDweller(level.getServer())) return false;
        RandomSource r = p.getRandom();
        for (int i = 0; i < 300; i++) {
            double a = Math.toRadians(p.getYRot() + (r.nextDouble() * 140 - 70)), away = 22 + r.nextDouble() * 10;
            int x = (int) Math.floor(p.getX() - Math.sin(a) * away), z = (int) Math.floor(p.getZ() + Math.cos(a) * away);
            if (!level.isLoaded(new BlockPos(x, p.getBlockY(), z))) continue;
            BlockPos at = new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (Math.abs(at.getY() - p.getBlockY()) > 12 || !room(level, at)) continue;
            Vec3 chest = new Vec3(x + 0.5, at.getY() + 1.5, z + 0.5);
            if (level.clip(new ClipContext(p.getEyePosition(), chest, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p))
                    .getType() != HitResult.Type.MISS) continue;
            Dweller d = BlindDweller.DWELLER.get().create(level);
            d.moveTo(x + 0.5, at.getY(), z + 0.5, 0, 0);
            d.watch(p);
            level.addFreshEntity(d);
            return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        WATCHED.clear();
        LATER.clear();
        visiting = coming = false;
    }

    // ---- the signs ----

    public static boolean play(ServerPlayer p, String event) {
        return switch (event) {
            case "clicks" -> clicks(p);
            case "grit" -> grit(p);
            case "echo" -> echo(p);
            case "scratch" -> scratch(p);
            case "torch" -> torch(p);
            case "breath" -> breath(p);
            case "scream" -> scream(p);
            case "arrive" -> arrive(p);
            case "burrow" -> burrow(p);
            case "stare" -> stare(p);
            default -> false;
        };
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static Vec3 around(ServerPlayer p, double away) {
        double a = p.getRandom().nextDouble() * Math.PI * 2;
        return p.position().add(Math.cos(a) * away, 1, Math.sin(a) * away);
    }

    /** It is feeling its way about, a long way off, then nearer. */
    private static boolean clicks(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 way = around(p, 1).subtract(p.position());
        for (int i = 0; i < 3; i++) {
            Vec3 at = p.position().add(way.x * (24 - i * 7), 1, way.z * (24 - i * 7));
            later(1 + i * 30, () -> sound(level, at, BlindDweller.CLICK.get(), 2.0F, 0.95F));
        }
        return true;
    }

    /** Grit sifting from the roof, as if something heavy moved above. */
    private static boolean grit(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        BlockPos roof = p.blockPosition().above();
        for (int i = 0; i < 6 && level.getBlockState(roof).isAir(); i++) roof = roof.above();
        BlockPos from = roof.below();
        for (int i = 0; i < 5; i++) {
            later(1 + i * 7, () -> {
                level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.GRAVEL.defaultBlockState()),
                        from.getX() + 0.5, from.getY() + 0.9, from.getZ() + 0.5, 14, 0.7, 0.05, 0.7, 0);
                sound(level, Vec3.atCenterOf(from), SoundEvents.GRAVEL_STEP, 0.9F, 0.6F);
            });
        }
        return true;
    }

    /** Your own pickaxe, answering out of the dark. */
    private static boolean echo(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 at = around(p, 12);
        int hits = 3 + p.getRandom().nextInt(3);
        for (int i = 0; i < hits; i++) later(20 + i * 6, () -> sound(level, at, SoundEvents.STONE_HIT, 1.6F, 0.8F));
        later(20 + hits * 6 + 4, () -> sound(level, at, SoundEvents.STONE_BREAK, 1.4F, 0.8F));
        later(20 + hits * 6 + 60, () -> sound(level, at, BlindDweller.CLICK.get(), 1.4F, 1.0F));
        return true;
    }

    /** Claws inside the rock, coming closer, then nothing. */
    private static boolean scratch(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 way = around(p, 1).subtract(p.position());
        for (int i = 0; i < 14; i++) {
            double away = 15 - i * 0.85;
            Vec3 at = p.position().add(way.x * away, 1, way.z * away);
            later(1 + i * 8, () -> {
                sound(level, at, SoundEvents.STONE_HIT, 1.5F, 0.55F + level.random.nextFloat() * 0.15F);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
                        at.x, at.y, at.z, 8, 0.3, 0.4, 0.3, 0.05);
            });
        }
        return true;
    }

    /** One of your torches goes, not the one at your feet. */
    private static boolean torch(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        BlockPos found = null;
        double best = 0;
        for (BlockPos at : BlockPos.betweenClosed(p.blockPosition().offset(-12, -4, -12), p.blockPosition().offset(12, 4, 12))) {
            if (!(level.getBlockState(at).getBlock() instanceof TorchBlock)) continue;
            double away = at.distSqr(p.blockPosition());
            if (away > 12 && away > best) {
                best = away;
                found = at.immutable();
            }
        }
        if (found == null || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return false;
        sound(level, Vec3.atCenterOf(found), BlindDweller.STEP.get(), 1.0F, 1.1F);
        level.destroyBlock(found, true);
        BlockPos gone = found;
        later(25, () -> sound(level, Vec3.atCenterOf(gone), BlindDweller.STEP.get(), 0.7F, 0.9F));
        return true;
    }

    private static boolean breath(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getViewVector(1);
        Vec3 behind = p.position().add(-look.x * 5, 1.2, -look.z * 5);
        sound(level, behind, BlindDweller.BREATH.get(), 0.9F, 0.9F);
        later(45, () -> sound(level, behind, BlindDweller.SNIFF.get(), 0.8F, 0.9F));
        return true;
    }

    private static boolean scream(ServerPlayer p) {
        sound(p.serverLevel(), around(p, 30), BlindDweller.SCREECH.get(), 3.0F, 0.8F);
        later(50, () -> grit(p));
        return true;
    }

    // ---- the short way ----

    /** Sends the one that is already here straight through the rock at this player. */
    private static boolean rushAt(ServerPlayer p) {
        for (var e : p.serverLevel().getAllEntities()) {
            if (e instanceof Dweller d && d.isAlive() && !d.isWatcher() && !d.isDigging() && d.distanceTo(p) > 5 && d.distanceTo(p) < 28
                    && under(p.serverLevel(), d.blockPosition())) {
                d.hear(p.position(), 10);
                d.rush();
                return true;
            }
        }
        return false;
    }

    /** Claws in the rock, very fast, and then it is out of a hole one block wide. */
    private static boolean burrow(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        dropWatchers(level.getServer());
        if (!under(level, p.blockPosition()) || !ForgeEventFactory.getMobGriefingEvent(level, null)) return false;
        if (coming) return false;
        if (exists(level.getServer())) return rushAt(p);
        BlockPos at = search(p, 8, 14, a -> Math.abs(a.getY() - p.getBlockY()) <= 1 && rock(level, a)
                && !level.getBlockState(a.below()).getCollisionShape(level, a.below()).isEmpty()
                && !level.getBlockState(a.above()).getCollisionShape(level, a.above()).isEmpty());
        if (at == null) return false;
        coming = true;
        for (int t = 1; t < 30; t += 4) {
            later(t, () -> sound(level, Vec3.atCenterOf(at), SoundEvents.STONE_HIT, 2.5F, 1.0F));
        }
        later(30, () -> {
            coming = false;
            if (exists(level.getServer())) return;
            level.destroyBlock(at, true);
            Dweller d = BlindDweller.DWELLER.get().create(level);
            d.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            d.setPose(net.minecraft.world.entity.Pose.SWIMMING);
            d.visit();
            level.addFreshEntity(d);
            if (p.isAlive() && p.level() == level) {
                d.hear(p.position(), 10);
                d.rush();
            }
        });
        return true;
    }

    // ---- arriving ----

    private static boolean rock(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (!(s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(Blocks.GRAVEL) || s.is(Blocks.COBBLESTONE))) {
            return false;
        }
        for (Direction d : Direction.values()) {
            if (!level.getFluidState(p.relative(d)).isEmpty()) return false;
        }
        return true;
    }

    private static boolean room(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty()
                && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && level.getFluidState(p.above()).isEmpty()
                && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty();
    }

    private static boolean seen(ServerPlayer p, BlockPos at) {
        return p.level().clip(new ClipContext(p.getEyePosition(), Vec3.atCenterOf(at.above()), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    private static BlockPos search(ServerPlayer p, int min, int max, java.util.function.Predicate<BlockPos> good) {
        RandomSource r = p.getRandom();
        for (int i = 0; i < 1500; i++) {
            BlockPos at = p.blockPosition().offset(r.nextInt(max * 2 + 1) - max, r.nextInt(7) - 3, r.nextInt(max * 2 + 1) - max);
            double away = Math.sqrt(at.distSqr(p.blockPosition()));
            if (away >= min && away <= max && p.level().isLoaded(at) && good.test(at)) return at;
        }
        return null;
    }

    private static List<BlockPos> walls(ServerLevel level, BlockPos at) {
        List<BlockPos> out = new ArrayList<>();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos w = at.relative(d);
            if (rock(level, w) && rock(level, w.above())) out.add(w);
        }
        return out;
    }

    /**
     * It claws its way out of a wall you are not looking at. In a tight tunnel with no hidden room,
     * it starts in a pocket inside the rock and digs the rest of the way.
     */
    private static boolean arrive(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        dropWatchers(level.getServer());
        if (coming || exists(level.getServer())) return false;
        boolean grief = ForgeEventFactory.getMobGriefingEvent(level, null);
        BlockPos open = search(p, 8, 18, at -> room(level, at) && !seen(p, at) && !walls(level, at).isEmpty());
        BlockPos pocket = open != null || !grief ? null
                : search(p, 6, 11, at -> rock(level, at) && rock(level, at.above())
                && !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty());
        if (open == null && pocket == null) open = search(p, 8, 18, at -> room(level, at));
        if (open == null && pocket == null) return false;

        BlockPos from = open;
        List<BlockPos> wall = open == null ? List.of() : walls(level, open);
        BlockPos hole = pocket != null ? pocket : wall.isEmpty() || !grief ? null : wall.get(p.getRandom().nextInt(wall.size()));
        BlockPos spawn = hole != null ? hole : from;
        coming = true;
        for (int t = 1; t <= 80; t += 8) {
            int stage = t / 9;
            later(t, () -> {
                sound(level, Vec3.atCenterOf(spawn), SoundEvents.STONE_HIT, 2.0F, 0.6F);
                if (hole == null) return;
                level.destroyBlockProgress(-7001, hole, stage);
                level.destroyBlockProgress(-7002, hole.above(), stage);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(hole.above())),
                        hole.getX() + 0.5, hole.getY() + 1, hole.getZ() + 0.5, 12, 0.45, 0.6, 0.45, 0.05);
            });
        }
        later(90, () -> {
            coming = false;
            if (exists(level.getServer())) return;
            if (hole != null) {
                level.destroyBlockProgress(-7001, hole, -1);
                level.destroyBlockProgress(-7002, hole.above(), -1);
                level.destroyBlock(hole, true);
                level.destroyBlock(hole.above(), true);
            }
            Dweller d = BlindDweller.DWELLER.get().create(level);
            float yaw = (float) Math.toDegrees(Math.atan2(p.getZ() - spawn.getZ(), p.getX() - spawn.getX())) - 90;
            d.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, yaw, 0);
            d.visit();
            level.addFreshEntity(d);
            sound(level, d.position(), BlindDweller.GROWL.get(), 2.0F, 0.9F);
            if (p.isAlive() && p.level() == level) d.hear(p.position(), 3); // it turns its head your way
        });
        return true;
    }
}

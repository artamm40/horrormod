package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.entity.MonsterBase;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The night the animals leave. They come out of the dark in single file and walk past without a sound, and it
 * walks last. Where it draws level with someone, everything stops and looks. Stand still and it goes on.
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Procession {
    private static final String WALKER = "HorrorWalker", AT = "HorrorProcessionAt";
    private static final double SPEED = 0.085, HALF = 30, SPACING = 3.1;
    private static final int STARE = 160;

    private static final class Walk {
        ServerLevel level;
        UUID host;
        Vec3 from, way;
        final Mob[] walkers = new Mob[13];
        final boolean[] done = new boolean[14];
        MonsterBase deer;
        double gone;              // how far the head of the line has come
        int ticks, stare = -1;
        boolean stared;
        final Map<UUID, Vec3> stood = new HashMap<>();
    }

    private static Walk walk;

    public static boolean active() {
        return walk != null;
    }

    /** At night in the open, from the second day, and seldom: once in six days. */
    static boolean offer(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        CompoundTag kept = kept(player);
        if (Fear.stage(player) < 2 || kept.contains(AT) && now - kept.getLong(AT) < 144000) return false;
        return start(player);
    }

    public static boolean start(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (walk != null || Changeling.active() || level.dimension() != Level.OVERWORLD
                || !level.canSeeSky(player.blockPosition().above())) return false;
        if (MonsterBase.all(player.server).stream().anyMatch(MonsterBase::busy)) return false;
        MonsterBase.all(player.server).forEach(MonsterBase::discard);

        Walk w = new Walk();
        w.level = level;
        w.host = player.getUUID();
        // passes in front of them; of several roads the clearest one
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        int best = Integer.MAX_VALUE;
        for (int turn : new int[]{0, 45, -45, 90, -90, 180}) {
            Vec3 ahead = look.yRot((float) Math.toRadians(turn));
            Vec3 way = new Vec3(-ahead.z, 0, ahead.x);
            Vec3 from = player.position().add(ahead.scale(6)).subtract(way.scale(HALF));
            int blocked = blocked(level, from, way);
            if (blocked < best) {
                best = blocked;
                w.from = from;
                w.way = way;
            }
        }
        walk = w;
        for (ServerPlayer p : Together.near(player)) {
            kept(p).putLong(AT, level.getGameTime());
            p.playNotifySound(ModSounds.BELL.get(), SoundSource.HOSTILE, 0.6F, 0.5F);
        }
        Together.effect(player, new MobEffectInstance(HorrorMod.SILENCE.get(), 1600, 0, false, false));
        return true;
    }

    private static int blocked(ServerLevel level, Vec3 from, Vec3 way) {
        int n = 0;
        double y = from.y;
        for (double d = 0; d <= HALF * 2; d += 1) {
            Vec3 at = from.add(way.scale(d));
            double next = ground(level, at.x, y, at.z);
            if (solid(level, BlockPos.containing(at.x, next + 0.5, at.z))) n += 2;
            if (Math.abs(next - y) > 1.1) n++;
            if (level.getFluidState(BlockPos.containing(at.x, next - 0.5, at.z)).is(FluidTags.WATER)) n++;
            y = next;
        }
        return n;
    }

    private static boolean solid(ServerLevel level, BlockPos p) {
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    /** The floor under a spot, at most one step above where it was. */
    private static double ground(ServerLevel level, double x, double was, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, was + 1.2, z);
        for (int i = 0; i < 8; i++) {
            if ((solid(level, p) || !level.getFluidState(p).isEmpty()) && !solid(level, p.above())) return p.getY() + 1;
            p.move(0, -1, 0);
        }
        return was;
    }

    private static List<ServerPlayer> watchers(Walk w) {
        return w.level.players().stream().filter(p -> p.isAlive() && !p.isSpectator()
                && p.position().distanceTo(w.from.add(w.way.scale(HALF))) < 48).toList();
    }

    private static void place(Walk w, Entity e, double along) {
        Vec3 at = w.from.add(w.way.scale(along));
        double was = e.tickCount == 0 ? w.from.y : e.getY();
        double floor = ground(w.level, at.x, was, at.z);
        float yaw = (float) Math.toDegrees(Math.atan2(w.way.z, w.way.x)) - 90;
        e.setPos(at.x, was + Math.max(-0.25, Math.min(0.25, floor - was)), at.z);
        e.setYRot(yaw);
        e.setYBodyRot(yaw);
    }

    private static void turnHead(Entity e, Vec3 to) {
        e.setYHeadRot((float) Math.toDegrees(Math.atan2(to.z - e.getZ(), to.x - e.getX())) - 90);
    }

    private static Mob animal(Walk w, int i) {
        EntityType<?>[] kinds = {EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.SHEEP, EntityType.COW,
                EntityType.CHICKEN, EntityType.PIG, EntityType.FOX, EntityType.SHEEP, EntityType.WOLF,
                EntityType.COW, EntityType.RABBIT, EntityType.SHEEP};
        Mob mob = (Mob) kinds[i].create(w.level);
        mob.setNoAi(true);
        mob.setSilent(true);
        mob.getPersistentData().putBoolean(WALKER, true);
        mob.setPos(w.from.x, ground(w.level, w.from.x, w.from.y, w.from.z), w.from.z);
        w.level.addFreshEntity(mob);
        return mob;
    }

    @SubscribeEvent
    public static void processionTick(TickEvent.ServerTickEvent event) {
        Walk w = walk;
        if (event.phase != TickEvent.Phase.END || w == null) return;
        List<ServerPlayer> near = watchers(w);
        if (near.isEmpty() || ++w.ticks > 3000 || w.deer != null && w.deer.isRemoved()) {
            end();
            return;
        }
        if (w.stare >= 0) {
            stare(w, near);
            return;
        }
        w.gone += SPEED;
        if (w.ticks == 100) {
            near.forEach(p -> p.sendSystemMessage(Component.literal("§8§oОни уходят. Не стой на пути.")));
        }
        for (int i = 0; i < w.walkers.length; i++) {
            double along = w.gone - i * SPACING;
            if (along < 0 || w.done[i]) continue;
            if (w.walkers[i] == null) w.walkers[i] = animal(w, i);
            Mob mob = w.walkers[i];
            if (along > HALF * 2 || mob.isRemoved()) {
                mob.discard();
                w.done[i] = true;
                continue;
            }
            place(w, mob, along);
            Player close = w.level.getNearestPlayer(mob, 9);
            if (close != null) turnHead(mob, close.position()); // each one looks as it goes by
            else mob.setYHeadRot(mob.getYRot());
        }
        double along = w.gone - w.walkers.length * SPACING - 3;
        if (along < 0) return;
        if (w.deer == null) {
            w.deer = HorrorMod.HOUND.get().create(w.level);
            w.deer.startScript();
            w.deer.setNoAi(true);
            w.deer.setPos(w.from.x, ground(w.level, w.from.x, w.from.y, w.from.z), w.from.z);
            w.deer.play("walk", 0);
            w.level.addFreshEntity(w.deer);
        }
        if (along > HALF * 2) {
            end();
            return;
        }
        place(w, w.deer, along);
        w.deer.setYHeadRot(w.deer.getYRot());
        if (w.ticks % 9 == 0) print(w, w.deer);
        if (!w.stared && along >= HALF) { // level with them
            w.stared = true;
            w.stare = 0;
            w.deer.play("idle", 0);
        }
    }

    private static void print(Walk w, Entity e) {
        BlockPos at = e.blockPosition();
        BlockState print = HorrorMod.HOOFPRINT.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, e.getDirection());
        if (w.level.getBlockState(at).isAir() && print.canSurvive(w.level, at)) w.level.setBlock(at, print, 3);
    }

    /** Everything has stopped and is looking. Who runs, is followed. */
    private static void stare(Walk w, List<ServerPlayer> near) {
        int k = w.stare++;
        ServerPlayer first = near.get(0);
        for (ServerPlayer p : near) if (p.distanceTo(w.deer) < first.distanceTo(w.deer)) first = p;
        for (Mob mob : w.walkers) {
            if (mob != null && !mob.isRemoved()) turnHead(mob, first.position());
        }
        Vec3 to = first.position().subtract(w.deer.position());
        float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90;
        if (k > 20) {
            w.deer.setYRot(yaw);
            w.deer.setYBodyRot(yaw);
            w.deer.setYHeadRot(yaw);
        }
        if (k % 30 == 10) {
            for (ServerPlayer p : near) p.playNotifySound(ModSounds.BREATH.get(), SoundSource.HOSTILE, 1.0F, 0.7F);
        }
        if (k == 40) near.forEach(p -> w.stood.put(p.getUUID(), p.position()));
        if (k > 40) {
            for (ServerPlayer p : near) {
                Vec3 stood = w.stood.get(p.getUUID());
                if (stood != null && !p.isCreative() && p.position().distanceTo(stood) > (p.isCrouching() ? 3.0 : 1.2)) {
                    anger(p);
                    return;
                }
            }
        }
        if (k == 100) w.deer.play("sniff", 0);
        if (k >= STARE) { // it lets them be, and leaves something
            give(first);
            w.stare = -1;
            w.deer.play("walk", 0);
        }
    }

    private static void give(ServerPlayer player) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "Мокрый лист");
        tag.putString("author", "Лесник");
        ListTag pages = new ListTag();
        pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(
                "Звери уходят, когда лес больше не их.\n\nЯ стоял и смотрел, как он идёт последним. Не как охотник."
                        + "\n\nКак пастух."))));
        pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(
                "Он остановился возле меня. Я не побежал.\n\nМне кажется, он считал. Всех, кто ещё здесь."))));
        tag.put("pages", pages);
        for (ItemStack gift : new ItemStack[]{new ItemStack(HorrorMod.AMULET.get()), book}) {
            if (!player.getInventory().add(gift)) player.drop(gift, false);
        }
    }

    private static void anger(ServerPlayer who) {
        Walk w = walk;
        Vec3 at = w.deer == null ? null : w.deer.position();
        end();
        if (at == null || who.isCreative()) return;
        who.serverLevel().playSound(null, BlockPos.containing(at), ModSounds.ROAR.get(), SoundSource.HOSTILE, 3.0F, 0.9F);
        MonsterBase deer = HorrorMod.HOUND.get().create(who.serverLevel());
        deer.moveTo(at.x, at.y, at.z, 0, 0);
        who.serverLevel().addFreshEntity(deer);
        deer.startHunt(who);
    }

    private static void end() {
        Walk w = walk;
        walk = null;
        if (w == null) return;
        for (Mob mob : w.walkers) if (mob != null) mob.discard();
        if (w.deer != null) w.deer.discard();
        w.level.players().forEach(p -> p.removeEffect(HorrorMod.SILENCE.get()));
    }

    private static boolean ours(Entity e) {
        return walk != null && (e == walk.deer || e.getPersistentData().getBoolean(WALKER));
    }

    @SubscribeEvent
    public static void processionStruck(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && ours(event.getTarget())) {
            event.setCanceled(true);
            anger(player);
        }
    }

    /** Arrows and the like do not touch them either. */
    @SubscribeEvent
    public static void processionShot(LivingAttackEvent event) {
        LivingEntity hurt = event.getEntity();
        if (!hurt.level().isClientSide && hurt.getPersistentData().getBoolean(WALKER)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void processionHandled(PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide && event.getTarget().getPersistentData().getBoolean(WALKER)) {
            event.setCanceled(true);
        }
    }

    /** One left over in a saved chunk does not come back. */
    @SubscribeEvent
    public static void processionLeftover(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk()
                && event.getEntity().getPersistentData().getBoolean(WALKER)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void processionStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        walk = null;
    }

    private static CompoundTag kept(Player p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }
}

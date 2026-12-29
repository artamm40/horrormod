package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.block.Torches;
import com.horrormod.entity.MonsterBase;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * "One of you did not come back." Played by friends together: one of them may now be it. It touches them from
 * behind when they are alone; they watch for what gives it away and have one pinch of salt each to prove it.
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Changeling {
    private static final String PROOF = "HorrorProof", AT = "HorrorChangelingAt", CHAPTER = "HorrorChapter";
    private static final int LENGTH = 20 * 60 * 7, ALONE = 10;

    private static final class Game {
        final List<UUID> players = new ArrayList<>();
        final Set<UUID> touched = new HashSet<>(), spent = new HashSet<>();
        UUID it; // null: nobody was taken, and the salt is the trap
        int ticks, touchWait;
    }

    private static Game game;

    public static boolean active() {
        return game != null;
    }

    public static UUID taken() {
        return game == null ? null : game.it;
    }

    private static List<ServerPlayer> company(ServerPlayer around) {
        return Together.near(around).stream()
                .filter(p -> p.isAlive() && !p.isSpectator() && !com.horrormod.trap.Trap.inTrap(p)).toList();
    }

    /** At night, not before the second day, and no oftener than once in three days. */
    static boolean offer(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        if (player.serverLevel().dimension() != Level.OVERWORLD || Fear.stage(player) < 2) return false;
        List<ServerPlayer> all = company(player);
        if (all.size() < 2 || all.stream().anyMatch(p -> p.isCreative()
                || kept(p).contains(AT) && now - kept(p).getLong(AT) < 72000)) return false;
        return start(player);
    }

    public static boolean start(ServerPlayer player) {
        List<ServerPlayer> all = company(player);
        if (game != null || Procession.active() || all.size() < 2) return false;
        MonsterBase.all(player.server).forEach(MonsterBase::discard);
        Game g = new Game();
        all.forEach(p -> g.players.add(p.getUUID()));
        // now and then nobody is: with only two, half the time
        boolean nobody = player.getRandom().nextInt(all.size() == 2 ? 2 : 5) == 0;
        g.it = nobody ? null : all.get(player.getRandom().nextInt(all.size())).getUUID();
        game = g;
        for (ServerPlayer p : all) {
            kept(p).putLong(AT, p.serverLevel().getGameTime());
            p.playNotifySound(ModSounds.BELL.get(), SoundSource.HOSTILE, 1.0F, 0.6F);
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
            p.sendSystemMessage(Component.translatable("game.horrormod.changeling.intro"));
            p.sendSystemMessage(Component.translatable("game.horrormod.changeling.rules"));
            if (p.getUUID().equals(g.it)) {
                title(p, Component.translatable("game.horrormod.changeling.it.title"), Component.translatable("game.horrormod.changeling.it.sub"));
                p.sendSystemMessage(Component.translatable("game.horrormod.changeling.it.how"));
            } else {
                title(p, Component.translatable("game.horrormod.changeling.you.title"), Component.translatable("game.horrormod.changeling.you.sub"));
                p.sendSystemMessage(Component.translatable("game.horrormod.changeling.you.chat"));
            }
            ItemStack salt = new ItemStack(HorrorMod.SALT.get());
            salt.getOrCreateTag().putBoolean(PROOF, true);
            salt.setHoverName(Component.translatable("game.horrormod.changeling.salt"));
            if (!p.getInventory().add(salt)) p.drop(salt, false);
        }
        return true;
    }

    public static boolean isProof(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(PROOF);
    }

    /** Salt thrown at a friend. */
    public static void accuse(ServerPlayer who, ServerPlayer whom, ItemStack salt) {
        Game g = game;
        if (g == null || !g.players.contains(who.getUUID()) || !g.players.contains(whom.getUUID())) return;
        salt.shrink(1);
        g.spent.add(who.getUUID());
        ServerLevel level = whom.serverLevel();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.WHITE_ASH, whom.getX(), whom.getY() + 1.2,
                whom.getZ(), 60, 0.4, 0.5, 0.4, 0.02);
        level.playSound(null, whom.blockPosition(), ModSounds.SALT.get(), SoundSource.PLAYERS, 1.4F, 1.0F);
        List<ServerPlayer> all = online(who.server, g);
        String a = who.getGameProfile().getName(), b = whom.getGameProfile().getName();
        if (whom.getUUID().equals(g.it)) {
            all.forEach(p -> p.sendSystemMessage(Component.translatable("game.horrormod.changeling.right", a, b)));
            burst(whom, null);
            if (!who.getInventory().add(new ItemStack(HorrorMod.AMULET.get()))) {
                who.drop(new ItemStack(HorrorMod.AMULET.get()), false);
            }
            end(who.server, Component.translatable("game.horrormod.changeling.gone", b));
            return;
        }
        all.forEach(p -> p.sendSystemMessage(Component.translatable("game.horrormod.changeling.wrong", a, b)));
        who.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0, false, false));
        who.playNotifySound(ModSounds.RATTLE.get(), SoundSource.HOSTILE, 2.0F, 0.6F);
        if (g.it == null) { // there was nobody among them: it was behind the accuser all along
            end(who.server, Component.translatable("game.horrormod.changeling.end.behind"));
            hunt(who);
        } else if (all.stream().filter(p -> !p.getUUID().equals(g.it)).allMatch(p -> g.spent.contains(p.getUUID()))) {
            lost(who.server, Component.translatable("game.horrormod.changeling.end.nosalt"));
        }
    }

    /** A cold hand on the back. */
    public static boolean touch(ServerPlayer it, ServerPlayer victim) {
        Game g = game;
        if (g == null || !it.getUUID().equals(g.it) || !g.players.contains(victim.getUUID())
                || g.touched.contains(victim.getUUID()) || g.touchWait > 0) return false;
        Vec3 facing = Vec3.directionFromRotation(0, victim.getYRot());
        Vec3 to = it.position().subtract(victim.position()).multiply(1, 0, 1).normalize();
        List<ServerPlayer> all = online(it.server, g);
        if (facing.dot(to) > -0.2) {
            it.displayClientMessage(Component.translatable("game.horrormod.changeling.from_behind"), true);
            return false;
        }
        if (all.stream().anyMatch(p -> p != it && p != victim && p.distanceTo(victim) < ALONE)) {
            it.displayClientMessage(Component.translatable("game.horrormod.changeling.not_alone"), true);
            return false;
        }
        g.touched.add(victim.getUUID());
        g.touchWait = 300;
        victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0, false, false));
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 2, false, false));
        victim.playNotifySound(ModSounds.BONES.get(), SoundSource.HOSTILE, 1.0F, 0.7F);
        victim.sendSystemMessage(Component.translatable("game.horrormod.changeling.touched"));
        it.displayClientMessage(Component.translatable("game.horrormod.changeling.count", g.touched.size(), g.players.size() - 1), true);
        if (g.touched.size() >= g.players.size() - 1) lost(it.server, Component.translatable("game.horrormod.changeling.end.all"));
        return true;
    }

    /** It wins: it tears out of the friend it wore and goes for one of the others. */
    private static void lost(MinecraftServer server, Component why) {
        Game g = game;
        ServerPlayer it = g.it == null ? null : server.getPlayerList().getPlayer(g.it);
        List<ServerPlayer> others = new ArrayList<>(online(server, g));
        if (it != null) others.remove(it);
        Collections.shuffle(others);
        end(server, why);
        if (it != null && !others.isEmpty()) burst(it, others.get(0));
    }

    /** It comes out of them: and either goes, or starts on somebody. */
    private static void burst(ServerPlayer host, ServerPlayer prey) {
        ServerLevel level = host.serverLevel();
        host.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false));
        host.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3, false, false));
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, host.getX(), host.getY() + 1,
                host.getZ(), 80, 0.4, 0.7, 0.4, 0.05);
        level.playSound(null, host.blockPosition(), ModSounds.ROAR.get(), SoundSource.HOSTILE, 3.0F, 0.9F);
        MonsterBase deer = HorrorMod.HOUND.get().create(level);
        deer.moveTo(host.getX(), host.getY(), host.getZ(), host.getYRot(), 0);
        level.addFreshEntity(deer);
        if (prey != null && prey.level() == level && !prey.isCreative()) deer.startHunt(prey);
        else deer.shatter();
    }

    private static void hunt(ServerPlayer prey) {
        if (!prey.isCreative()) com.horrormod.command.HorrorCommands.charge(prey);
    }

    private static List<ServerPlayer> online(MinecraftServer server, Game g) {
        return g.players.stream().map(id -> server.getPlayerList().getPlayer(id)).filter(p -> p != null).toList();
    }

    private static void end(MinecraftServer server, Component message) {
        Game g = game;
        game = null;
        if (g == null) return;
        for (ServerPlayer p : online(server, g)) {
            clearSalt(p);
            if (message == null) continue;
            title(p, Component.empty(), message);
            p.sendSystemMessage(message.copy().withStyle(net.minecraft.ChatFormatting.GRAY));
            chapter(p);
        }
    }

    private static void clearSalt(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (isProof(p.getInventory().getItem(i))) p.getInventory().setItem(i, ItemStack.EMPTY);
        }
    }

    private static final String[] LEAF_TITLES = {"First leaf", "Second leaf", "Third leaf"};

    /** Each time it is over, one more leaf of the forester's story. */
    private static void chapter(ServerPlayer p) {
        int n = kept(p).getInt(CHAPTER);
        if (n >= LEAF_TITLES.length) return;
        kept(p).putInt(CHAPTER, n + 1);
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", LEAF_TITLES[n]);
        book.setHoverName(Component.translatable("book.horrormod.leaf." + n + ".title").withStyle(x -> x.withItalic(false)));
        tag.putString("author", "Forester");
        ListTag pages = new ListTag();
        for (int i = 1; i <= 2; i++) {
            pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.translatable("book.horrormod.leaf." + n + "." + i))));
        }
        tag.put("pages", pages);
        if (!p.getInventory().add(book)) p.drop(book, false);
    }

    /** Kept through death. */
    private static CompoundTag kept(Player p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static void title(ServerPlayer p, Component big, Component small) {
        p.connection.send(new ClientboundSetSubtitleTextPacket(small));
        p.connection.send(new ClientboundSetTitleTextPacket(big));
    }

    @SubscribeEvent
    public static void changelingTick(TickEvent.ServerTickEvent event) {
        Game g = game;
        if (event.phase != TickEvent.Phase.END || g == null) return;
        MinecraftServer server = event.getServer();
        if (++g.ticks >= LENGTH) {
            if (g.it == null) end(server, Component.translatable("game.horrormod.changeling.end.allback"));
            else lost(server, Component.translatable("game.horrormod.changeling.end.time"));
            return;
        }
        if (g.touchWait > 0) g.touchWait--;
        ServerPlayer it = g.it == null ? null : server.getPlayerList().getPlayer(g.it);
        if (it == null) return;
        ServerLevel level = it.serverLevel();
        // what gives it away, if anybody is looking
        if (g.ticks % 50 == 0 && it.onGround() && it.getRandom().nextBoolean()) {
            BlockPos at = it.blockPosition();
            BlockState print = HorrorMod.HOOFPRINT.get().defaultBlockState()
                    .setValue(HorizontalDirectionalBlock.FACING, it.getDirection());
            if (level.getBlockState(at).isAir() && print.canSurvive(level, at)) level.setBlock(at, print, 3);
        }
        if (g.ticks % 200 == 0) {
            BlockPos torch = Torches.find(level, it.blockPosition(), 4, 2, false);
            if (torch != null) Torches.snuff(level, torch);
        }
        if (g.ticks % 700 == 350) {
            level.playSound(null, it.blockPosition(), ModSounds.BREATH.get(), SoundSource.PLAYERS, 0.8F, 0.8F);
        }
    }

    @SubscribeEvent
    public static void changelingUse(PlayerInteractEvent.EntityInteract event) {
        Game g = game;
        if (g == null || !(event.getEntity() instanceof ServerPlayer who)
                || !(event.getTarget() instanceof ServerPlayer whom) || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack held = who.getMainHandItem();
        if (isProof(held)) {
            accuse(who, whom, held);
        } else if (!held.isEmpty() || !touch(who, whom)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public static void changelingDeath(LivingDeathEvent event) {
        if (game != null && event.getEntity() instanceof ServerPlayer p && game.players.contains(p.getUUID())) {
            end(p.server, Component.translatable("game.horrormod.changeling.end.death"));
        }
    }

    @SubscribeEvent
    public static void changelingLeft(PlayerEvent.PlayerLoggedOutEvent event) {
        if (game != null && event.getEntity() instanceof ServerPlayer p && game.players.contains(p.getUUID())) {
            clearSalt(p);
            end(p.server, Component.translatable("game.horrormod.changeling.end.left"));
        }
    }

    @SubscribeEvent
    public static void changelingStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        game = null;
    }
}

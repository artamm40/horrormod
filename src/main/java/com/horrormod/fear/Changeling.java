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
            p.sendSystemMessage(Component.literal("§4Один из вас не вернулся из леса.§7 То, что идёт рядом, "
                    + "только похоже на него. А может, вернулись все, и он хочет, чтобы вы так подумали."));
            p.sendSystemMessage(Component.literal("§7У каждого одна щепоть соли: §fПКМ по тому, кого подозреваешь§7. "
                    + "Следите за следами, факелами и дыханием. У вас 7 минут."));
            if (p.getUUID().equals(g.it)) {
                title(p, "§4Ты — не ты", "Коснись всех со спины (ПКМ пустой рукой), пока никто не видит");
                p.sendSystemMessage(Component.literal("§4Ты — не ты.§c Не выдавай себя. Подойди к другу со спины, "
                        + "когда рядом никого, и нажми ПКМ пустой рукой. Коснись всех или продержись 7 минут."));
            } else {
                title(p, "Ты — всё ещё ты", "Найди того, кто нет");
                p.sendSystemMessage(Component.literal("§aТы — всё ещё ты."));
            }
            ItemStack salt = new ItemStack(HorrorMod.SALT.get());
            salt.getOrCreateTag().putBoolean(PROOF, true);
            salt.setHoverName(Component.literal("§fЩепоть соли на правду"));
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
            all.forEach(p -> p.sendSystemMessage(Component.literal("§a" + a + " не ошибся. Это был не " + b + ".")));
            burst(whom, null);
            if (!who.getInventory().add(new ItemStack(HorrorMod.AMULET.get()))) {
                who.drop(new ItemStack(HorrorMod.AMULET.get()), false);
            }
            end(who.server, "Он ушёл. " + b + " снова с вами.");
            return;
        }
        all.forEach(p -> p.sendSystemMessage(Component.literal("§7" + a + " бросил соль в " + b + ". Ничего.")));
        who.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0, false, false));
        who.playNotifySound(ModSounds.RATTLE.get(), SoundSource.HOSTILE, 2.0F, 0.6F);
        if (g.it == null) { // there was nobody among them: it was behind the accuser all along
            end(who.server, "Среди вас его не было. Он был за спиной.");
            hunt(who);
        } else if (all.stream().filter(p -> !p.getUUID().equals(g.it)).allMatch(p -> g.spent.contains(p.getUUID()))) {
            lost(who.server, "Соль кончилась. Он всё это время был рядом.");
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
            it.displayClientMessage(Component.literal("§cТолько со спины"), true);
            return false;
        }
        if (all.stream().anyMatch(p -> p != it && p != victim && p.distanceTo(victim) < ALONE)) {
            it.displayClientMessage(Component.literal("§cРядом кто-то есть"), true);
            return false;
        }
        g.touched.add(victim.getUUID());
        g.touchWait = 300;
        victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0, false, false));
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 2, false, false));
        victim.playNotifySound(ModSounds.BONES.get(), SoundSource.HOSTILE, 1.0F, 0.7F);
        victim.sendSystemMessage(Component.literal("§8Что-то холодное коснулось твоей спины."));
        it.displayClientMessage(Component.literal("§4Ещё один. " + g.touched.size() + " из "
                + (g.players.size() - 1)), true);
        if (g.touched.size() >= g.players.size() - 1) lost(it.server, "Он коснулся всех.");
        return true;
    }

    /** It wins: it tears out of the friend it wore and goes for one of the others. */
    private static void lost(MinecraftServer server, String why) {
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

    private static void end(MinecraftServer server, String message) {
        Game g = game;
        game = null;
        if (g == null) return;
        for (ServerPlayer p : online(server, g)) {
            clearSalt(p);
            if (message == null) continue;
            title(p, "", message);
            p.sendSystemMessage(Component.literal("§7" + message));
            chapter(p);
        }
    }

    private static void clearSalt(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (isProof(p.getInventory().getItem(i))) p.getInventory().setItem(i, ItemStack.EMPTY);
        }
    }

    private static final String[][] STORY = {
            {"Лист первый", "Нас было трое, когда мы ушли за дровами. Вернулись трое.\n\nЯ пересчитал дважды.",
                    "Вечером Илья спросил, где у нас соль. Спросил так, будто не хотел к ней подходить."},
            {"Лист второй", "Это был не Илья. Илью я нашёл весной, у старого дерева с содранной корой.\n\n"
                    + "Он сидел там с осени.", "А тот, что спал с нами под одной крышей всю зиму, знал мою собаку по "
                    + "имени. Собака его - нет."},
            {"Лист третий", "Я понял, зачем он это делает. Он не голоден.\n\nОн хочет, чтобы его позвали в дом.",
                    "Прошлой ночью в дверь стучал мой голос. Жена открыла.\n\nЯ пишу это из леса. Я уже не уверен, "
                    + "кто из нас остался там."}};

    /** Each time it is over, one more leaf of the forester's story. */
    private static void chapter(ServerPlayer p) {
        int n = kept(p).getInt(CHAPTER);
        if (n >= STORY.length) return;
        kept(p).putInt(CHAPTER, n + 1);
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", STORY[n][0]);
        tag.putString("author", "Лесник");
        ListTag pages = new ListTag();
        for (int i = 1; i < STORY[n].length; i++) {
            pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(STORY[n][i]))));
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

    private static void title(ServerPlayer p, String big, String small) {
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(small)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(big)));
    }

    @SubscribeEvent
    public static void changelingTick(TickEvent.ServerTickEvent event) {
        Game g = game;
        if (event.phase != TickEvent.Phase.END || g == null) return;
        MinecraftServer server = event.getServer();
        if (++g.ticks >= LENGTH) {
            if (g.it == null) end(server, "Вы все вернулись. Никто не поддался.");
            else lost(server, "Время вышло. Он всё ещё один из вас.");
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
            end(p.server, "Смерть всё оборвала. Он ушёл в лес.");
        }
    }

    @SubscribeEvent
    public static void changelingLeft(PlayerEvent.PlayerLoggedOutEvent event) {
        if (game != null && event.getEntity() instanceof ServerPlayer p && game.players.contains(p.getUUID())) {
            clearSalt(p);
            end(p.server, "Кто-то ушёл. Он вместе с ним.");
        }
    }

    @SubscribeEvent
    public static void changelingStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        game = null;
    }
}

package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.command.HorrorCommands;
import com.horrormod.entity.MonsterBase;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** It hears: voices, breaking blocks, doors and lids, running. Crouching is quiet. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Noise {
    private static class Heard {
        float loud;
        long dug = -1000, called = -100000, spoke = -1000, answered = -100000;
        int voice; // how loud they last spoke, 0 to 10
    }

    private static final Map<UUID, Heard> HEARD = new HashMap<>();
    /** How much racket at night brings it. */
    private static final float ENOUGH = 100;
    /** Quieter talk than this it does not catch; this loud is a shout. */
    private static final int AUDIBLE = 3, SHOUT = 8;
    /** Voice arrives on the voice chat thread and waits here for the server tick. */
    private static final Map<UUID, Integer> VOICE = new ConcurrentHashMap<>();

    public static void voice(UUID player, int level) {
        if (level >= AUDIBLE) VOICE.merge(player, level, Math::max);
    }

    /** How loud the player has been speaking in the last second; 0 if they have not. */
    public static int speaking(ServerPlayer player) {
        Heard heard = of(player);
        return player.level().getGameTime() - heard.spoke <= 20 ? heard.voice : 0;
    }

    /** How many blocks away a voice of this level is heard. */
    public static double reach(int level) {
        return level >= SHOUT ? 64 : level * 5;
    }

    /** Twice a second: the loudest thing said since the last time. */
    private static void listen(ServerPlayer player) {
        Integer level = VOICE.remove(player.getUUID());
        if (level == null || player.isCreative() || player.isSpectator()) return;
        Heard heard = of(player);
        ServerLevel world = player.serverLevel();
        long now = world.getGameTime();
        heard.voice = level;
        heard.spoke = now;
        boolean shout = level >= SHOUT;
        heard.loud = Math.min(ENOUGH * 1.5F, heard.loud + (shout ? 5 : 1)); // shouting at night brings it
        boolean about = false;
        for (MonsterBase m : MonsterBase.all(player.server)) {
            if (m.level() != world) continue;
            about = true;
            if (m.distanceTo(player) < reach(level)) m.hearVoice(player, shout);
        }
        // nothing near yet: sometimes a shout in the night is answered from far off
        if (about || !shout || now - heard.answered < 1200 || !world.isNight() || world.dimensionType().hasCeiling()
                || com.horrormod.trap.Trap.inTrap(player) || Ward.guarded(player)) return;
        heard.answered = now;
        double a = player.getRandom().nextDouble() * Math.PI * 2;
        world.playSound(null, player.getX() + Math.cos(a) * 28, player.getY() + 2, player.getZ() + Math.sin(a) * 28,
                ModSounds.ROAR.get(), SoundSource.HOSTILE, 2.5F, 0.75F);
    }

    private static Heard of(ServerPlayer player) {
        return HEARD.computeIfAbsent(player.getUUID(), k -> new Heard());
    }

    /** Has just been breaking something: not looking round. */
    public static boolean working(ServerPlayer player) {
        return player.level().getGameTime() - of(player).dug < 40;
    }

    public static float loudness(ServerPlayer player) {
        return of(player).loud;
    }

    public static void make(ServerPlayer player, float loud) {
        if (player.isCreative() || player.isSpectator()) return;
        if (player.isCrouching()) loud *= 0.2F;
        Heard heard = of(player);
        heard.loud = Math.min(ENOUGH * 1.5F, heard.loud + loud);
        ServerLevel level = player.serverLevel();
        for (MonsterBase m : MonsterBase.all(player.server)) { // one that is idle comes to look
            if (m.level() == level && m.distanceTo(player) < loud * 8) m.hear(player.position());
        }
    }

    @SubscribeEvent
    public static void broke(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        of(player).dug = player.level().getGameTime();
        make(player, 4);
    }

    @SubscribeEvent
    public static void used(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS) || state.is(BlockTags.FENCE_GATES)
                || state.hasBlockEntity()) make(player, 3);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 10 == 0 && player.isAlive()) listen(player);
        if (player.tickCount % 20 != 0 || !player.isAlive()) return;
        if (player.isSprinting()) make(player, 3);
        Heard heard = of(player);
        heard.loud = Math.max(0, heard.loud - 1.5F); // it dies away
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (heard.loud < ENOUGH || now - heard.called < 9600 || !level.isNight() || level.dimensionType().hasCeiling()
                || com.horrormod.trap.Trap.inTrap(player) || Ward.guarded(player)
                || MonsterBase.all(player.server).stream().anyMatch(MonsterBase::busy)) return;
        boolean came = Fear.stage(player) >= 3 ? HorrorCommands.charge(player) : HorrorCommands.watch(player);
        if (came) {
            heard.called = now;
            heard.loud = 0;
        }
    }
}

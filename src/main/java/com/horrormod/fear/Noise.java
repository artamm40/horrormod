package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.command.HorrorCommands;
import com.horrormod.entity.MonsterBase;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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

/** It hears: breaking blocks, doors and lids, running. Crouching is quiet. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Noise {
    private static class Heard {
        float loud;
        long dug = -1000, called = -100000;
    }

    private static final Map<UUID, Heard> HEARD = new HashMap<>();
    /** How much racket at night brings it. */
    private static final float ENOUGH = 100;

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

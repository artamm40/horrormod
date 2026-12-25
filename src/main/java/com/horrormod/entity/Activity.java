package com.horrormod.entity;

import com.horrormod.HorrorMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What each player has been doing lately, so that the double can carry on with it. In memory only. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Activity {
    public enum Kind { NONE, CHOP, MINE, BUILD, CHEST }

    public record Done(Kind kind, Block block, BlockPos pos, long time) {
    }

    private static final Done NOTHING = new Done(Kind.NONE, Blocks.AIR, BlockPos.ZERO, 0);
    private static final Map<UUID, Deque<Done>> LOG = new HashMap<>();

    private static void note(Object who, Kind kind, BlockState state, BlockPos pos) {
        if (!(who instanceof ServerPlayer player)) return;
        Deque<Done> done = LOG.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
        done.addLast(new Done(kind, state.getBlock(), pos.immutable(), player.server.overworld().getGameTime()));
        if (done.size() > 12) done.removeFirst();
    }

    /** The thing done most among the latest ones of the past five minutes. */
    public static Done of(ServerPlayer player) {
        long now = player.server.overworld().getGameTime();
        Map<Kind, Integer> count = new HashMap<>();
        Done best = NOTHING;
        int most = 0;
        for (Done d : LOG.getOrDefault(player.getUUID(), new ArrayDeque<>())) {
            if (now - d.time() > 6000) continue;
            int n = count.merge(d.kind(), 1, Integer::sum);
            if (n >= most) {
                most = n;
                best = d;
            }
        }
        return best;
    }

    /** Blocks the world makes by itself: safe for the double to dig. */
    public static boolean natural(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)
                || s.is(Tags.Blocks.ORES) || s.is(Blocks.GRAVEL);
    }

    /** Cheap enough that a few extra ones do no harm. */
    public static boolean cheap(BlockState s) {
        return s.is(BlockTags.PLANKS) || s.is(BlockTags.LOGS) || s.is(BlockTags.DIRT) || s.is(Blocks.COBBLESTONE)
                || s.is(Blocks.COBBLED_DEEPSLATE) || s.is(Blocks.STONE);
    }

    @SubscribeEvent
    public static void broke(BlockEvent.BreakEvent event) {
        BlockState state = event.getState();
        if (state.is(BlockTags.LOGS)) note(event.getPlayer(), Kind.CHOP, state, event.getPos());
        else if (natural(state)) note(event.getPlayer(), Kind.MINE, state, event.getPos());
    }

    @SubscribeEvent
    public static void placed(BlockEvent.EntityPlaceEvent event) {
        if (cheap(event.getPlacedBlock())) note(event.getEntity(), Kind.BUILD, event.getPlacedBlock(), event.getPos());
    }

    @SubscribeEvent
    public static void opened(PlayerInteractEvent.RightClickBlock event) {
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL) || state.is(Blocks.FURNACE)) {
            note(event.getEntity(), Kind.CHEST, state, event.getPos());
        }
    }
}

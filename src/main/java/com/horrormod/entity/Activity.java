package com.horrormod.entity;

import com.horrormod.HorrorMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What each player has been doing lately, so that the double can carry on with it. In memory only. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Activity {
    public enum Kind { NONE, CHOP, MINE, BUILD, CHEST, EAT }

    public record Done(Kind kind, Block block, BlockPos pos, long time) {
    }

    private static final Done NOTHING = new Done(Kind.NONE, Blocks.AIR, BlockPos.ZERO, 0);
    private static final Map<UUID, Deque<Done>> LOG = new HashMap<>();

    /** One tenth of a second of a player's life. */
    public record Frame(double x, double y, double z, float yaw, float pitch, boolean crouch, boolean sprint,
                        boolean swing) {
    }

    private static final Map<UUID, Deque<Frame>> ROUTES = new HashMap<>();
    private static final int THREE_MINUTES = 1800;

    /** How the player moved and looked during the last three minutes. */
    public static List<Frame> route(ServerPlayer player) {
        return new ArrayList<>(ROUTES.getOrDefault(player.getUUID(), new ArrayDeque<>()));
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        if (p.tickCount % 2 != 0 || p.isSpectator() || !p.isAlive() || p.isPassenger()
                || com.horrormod.trap.Trap.inTrap(p)) return;
        Deque<Frame> route = ROUTES.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
        route.addLast(new Frame(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.isCrouching(),
                p.isSprinting(), p.swinging));
        if (route.size() > THREE_MINUTES) route.removeFirst();
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        ROUTES.remove(event.getEntity().getUUID());
        LOG.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void moved(PlayerEvent.PlayerChangedDimensionEvent event) {
        ROUTES.remove(event.getEntity().getUUID()); // the places no longer exist here
    }

    @SubscribeEvent
    public static void ate(LivingEntityUseItemEvent.Finish event) {
        if (event.getItem().isEdible() && event.getEntity() instanceof ServerPlayer p) {
            note(p, Kind.EAT, Blocks.AIR.defaultBlockState(), p.blockPosition());
        }
    }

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
            if (d.kind() == Kind.EAT) continue; // eating is not a job
            int n = count.merge(d.kind(), 1, Integer::sum);
            if (n >= most) {
                most = n;
                best = d;
            }
        }
        return best;
    }

    public static boolean ateLately(ServerPlayer player) {
        return LOG.getOrDefault(player.getUUID(), new ArrayDeque<>()).stream().anyMatch(d -> d.kind() == Kind.EAT);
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

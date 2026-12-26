package com.horrormod.item;

import com.horrormod.HorrorMod;
import com.horrormod.trap.Trap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.ClipContext;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The light of the flashlight: invisible light blocks that follow where its owner is looking. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class FlashlightLight {
    private record Lamp(ServerLevel level, BlockPos pos) {
    }

    private static final Map<UUID, List<Lamp>> LAMPS = new HashMap<>();

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                ||  false) return;
        if (!FlashlightItem.shines(player) || Trap.inTrap(player)) { // the games in the dark stay dark
            put(player.getUUID(), new ArrayList<>());
            return;
        }
        float charge = 0;
        for (var stack : new net.minecraft.world.item.ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            if (FlashlightItem.isOn(stack)) charge = Math.max(charge, FlashlightItem.charge(stack));
        }
        // where the camera looks: lamps along the line of sight, the far end as bright as a lamp gets
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        double reach = 18 + 14 * charge;
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        double far = hit.getType() == HitResult.Type.MISS ? reach : Math.max(0, hit.getLocation().distanceTo(eye) - 0.4);
        int strong = 11 + Math.round(4 * charge); // the less charge, the darker
        Map<BlockPos, Integer> spots = new LinkedHashMap<>();
        spots.put(BlockPos.containing(eye.add(look.scale(far))), strong);
        for (double d = 4.5; d < far - 2; d += 4.5) spots.putIfAbsent(BlockPos.containing(eye.add(look.scale(d))), strong);
        spots.putIfAbsent(BlockPos.containing(eye), strong - 4);
        List<Lamp> want = new ArrayList<>();
        spots.forEach((pos, strength) -> light(player, want, pos, strength));
        put(player.getUUID(), want);
    }

    private static void light(ServerPlayer player, List<Lamp> want, BlockPos pos, int strength) {
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && !state.is(Blocks.LIGHT)) { // grass, a fence, a flower: just above it
            pos = pos.above();
            state = level.getBlockState(pos);
        }
        Lamp lamp = new Lamp(level, pos);
        // only into air, or into a lamp of our own: never over anything the world already has
        if (!state.isAir() && !(state.is(Blocks.LIGHT) && ours(lamp))) return;
        if (!state.is(Blocks.LIGHT) || state.getValue(LightBlock.LEVEL) != strength) {
            level.setBlock(pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, strength), 2);
        }
        want.add(lamp);
    }

    private static boolean ours(Lamp lamp) {
        return LAMPS.values().stream().anyMatch(list -> list.contains(lamp));
    }

    private static void put(UUID player, List<Lamp> now) {
        List<Lamp> before = now.isEmpty() ? LAMPS.remove(player) : LAMPS.put(player, now);
        if (before == null) return;
        for (Lamp lamp : before) {
            if (now.contains(lamp) || ours(lamp)) continue;
            if (lamp.level().getBlockState(lamp.pos()).is(Blocks.LIGHT)) {
                lamp.level().setBlock(lamp.pos(), Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        put(event.getEntity().getUUID(), new ArrayList<>());
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) { // before the world is saved
        for (UUID player : new ArrayList<>(LAMPS.keySet())) put(player, new ArrayList<>());
    }
}

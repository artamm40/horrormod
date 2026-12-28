package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.command.HorrorCommands;
import com.horrormod.entity.MonsterBase;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Waking up: the door stands open, there are tracks on the floor, and it is sitting in the corner. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Nights {
    private static final Map<UUID, Integer> WAKING = new HashMap<>();

    @SubscribeEvent
    public static void wake(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getSleepTimer() < 100) return;
        if (player.getRandom().nextInt(10) < 6) WAKING.put(player.getUUID(), 30);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Integer left = WAKING.get(player.getUUID());
        if (left == null) return;
        if (left > 0) WAKING.put(player.getUUID(), left - 1);
        else {
            WAKING.remove(player.getUUID());
            visit(player);
        }
    }

    /** True if it could be seen sitting there; otherwise only the door and the tracks remain. */
    public static boolean visit(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos at = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-8, -2, -8), at.offset(8, 2, 8))) {
            BlockState state = level.getBlockState(p);
            if (state.getBlock() instanceof DoorBlock door && !state.getValue(DoorBlock.OPEN)) {
                door.setOpen(null, level, state, p, true);
            }
        }
        Scares.tracks(player);
        MonsterBase it = HorrorCommands.stand(player);
        if (it == null) {
            level.playSound(null, at, ModSounds.STEP.get(), SoundSource.HOSTILE, 1.5F, 0.6F);
            return false;
        }
        it.startSit(player);
        Together.effect(player, new MobEffectInstance(HorrorMod.MOROK.get(), 140, 0, false, false, true));
        return true;
    }
}

package com.horrormod;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Deer calls somewhere in the forest, with no deer to be seen. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class ForestCalls {
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 200 != 0 || player.isSpectator()) return;
        if (com.horrormod.fear.Events.lureNear(player)) return;
        ServerLevel level = player.serverLevel();
        var biome = level.getBiome(player.blockPosition());
        if (!biome.is(BiomeTags.IS_FOREST) && !biome.is(BiomeTags.IS_TAIGA)) return;
        RandomSource random = player.getRandom();
        boolean night = level.isNight();
        if (random.nextInt(night ? 8 : 24) != 0) return; // about every 80 s at night, 4 min by day

        SoundEvent sound = night && random.nextInt(5) == 0 ? ModSounds.FAWN.get() : ModSounds.FAR.get();
        double angle = random.nextDouble() * Math.PI * 2;
        double distance = 28 + random.nextInt(12);
        // volume 3 carries for 48 blocks, so it arrives quiet and from one side
        level.playSound(null, player.getX() + Math.cos(angle) * distance, player.getY() + 2,
                player.getZ() + Math.sin(angle) * distance, sound, SoundSource.AMBIENT, 3.0F,
                0.95F + random.nextFloat() * 0.1F);
    }
}

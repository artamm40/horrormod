package com.horrormod.fear;

import com.horrormod.net.GlassCrack;
import com.horrormod.net.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

import java.util.HashMap;
import java.util.Map;

/** Glass under its blows does not wear like something mined: it cracks, spreads, and then bursts. */
public final class Glass {
    private record Crack(int stage, long at) {
    }

    private static final Map<GlobalPos, Crack> CRACKS = new HashMap<>();

    private Glass() {
    }

    public static boolean is(BlockState state) {
        return state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES);
    }

    /** One blow. The fourth bursts it. */
    public static void hit(ServerLevel level, BlockPos pos, Entity by) {
        strike(level, pos, by, 4);
    }

    /** Straight out of the frame. */
    public static void burst(ServerLevel level, BlockPos pos, Entity by) {
        for (int i = 0; i < 4 && is(level.getBlockState(pos)); i++) hit(level, pos, by);
    }

    /** A warning tap: cracks it, but never past the second crack. */
    public static void tap(ServerLevel level, BlockPos pos, Entity by) {
        strike(level, pos, by, 2);
    }

    private static void strike(ServerLevel level, BlockPos pos, Entity by, int limit) {
        BlockState state = level.getBlockState(pos);
        if (!is(state)) return;
        long now = level.getGameTime();
        GlobalPos key = GlobalPos.of(level.dimension(), pos.immutable());
        CRACKS.values().removeIf(c -> now - c.at() > 1200 || c.at() > now);
        Crack old = CRACKS.get(key);
        int stage = Math.min(limit, (old == null ? 0 : old.stage()) + 1);
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        BlockParticleOption shards = new BlockParticleOption(ParticleTypes.BLOCK, state);
        if (stage >= 4) {
            CRACKS.remove(key);
            Net.near(level, pos, new GlassCrack(pos, 0));
            level.destroyBlock(pos, false, by);
            level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.0F, 0.7F);
            level.sendParticles(shards, x, y, z, 60, 0.35, 0.35, 0.35, 0.15);
            return;
        }
        CRACKS.put(key, new Crack(stage, now));
        Net.near(level, pos, new GlassCrack(pos, stage));
        level.playSound(null, pos, SoundEvents.GLASS_HIT, SoundSource.HOSTILE, 1.6F, 0.55F);
        level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.35F, 1.7F + stage * 0.1F);
        level.sendParticles(shards, x, y, z, 6, 0.3, 0.3, 0.3, 0.02);
    }
}

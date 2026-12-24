package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.block.Torches;
import com.horrormod.command.HorrorCommands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Longer scenes: dead silence, steps on the roof, the torches going out. One at a time per player. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Scares {
    private enum Kind { SILENCE, ROOF, LIGHTS }

    private static final int SILENCE_TICKS = 400;

    private static class Scene {
        Kind kind;
        int ticks;
        int dark;
        double angle;
    }

    private static final Map<UUID, Scene> SCENES = new HashMap<>();

    public static boolean active(ServerPlayer player) {
        return SCENES.containsKey(player.getUUID());
    }

    private static boolean begin(ServerPlayer player, Kind kind) {
        if (active(player)) return false;
        Scene scene = new Scene();
        scene.kind = kind;
        scene.angle = player.getRandom().nextDouble() * Math.PI * 2;
        SCENES.put(player.getUUID(), scene);
        return true;
    }

    /** Every sound dies; twenty seconds later something clicks right behind. */
    public static boolean silence(ServerPlayer player) {
        if (!begin(player, Kind.SILENCE)) return false;
        player.addEffect(new MobEffectInstance(HorrorMod.SILENCE.get(), SILENCE_TICKS, 0, false, false, false));
        return true;
    }

    public static boolean roof(ServerPlayer player) {
        return ceiling(player) != null && begin(player, Kind.ROOF);
    }

    public static boolean lights(ServerPlayer player) {
        return Torches.find(player.serverLevel(), player.blockPosition(), 16, 6, true) != null
                && begin(player, Kind.LIGHTS);
    }

    /** The block of the roof over the player's head (leaves do not count), or null. */
    private static BlockPos ceiling(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos head = BlockPos.containing(player.getEyePosition());
        for (int up = 1; up <= 10; up++) {
            BlockPos p = head.above(up);
            BlockState state = level.getBlockState(p);
            if (state.is(BlockTags.LEAVES) || state.getCollisionShape(level, p).isEmpty()) continue;
            return p;
        }
        return null;
    }

    private static void sound(ServerPlayer player, double x, double y, double z, SoundEvent s, float volume, float pitch) {
        player.serverLevel().playSound(null, x, y, z, s, SoundSource.HOSTILE, volume, pitch);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Scene scene = SCENES.get(player.getUUID());
        if (scene == null) return;
        if (!player.isAlive() || player.isSpectator()) {
            SCENES.remove(player.getUUID());
            return;
        }
        scene.ticks++;
        boolean over = switch (scene.kind) {
            case SILENCE -> tickSilence(player, scene);
            case ROOF -> tickRoof(player, scene);
            case LIGHTS -> tickLights(player, scene);
        };
        if (over) SCENES.remove(player.getUUID());
    }

    private static boolean tickSilence(ServerPlayer player, Scene scene) {
        if (scene.ticks < SILENCE_TICKS + 5) return false;
        var back = player.position().subtract(player.getLookAngle().multiply(2, 0, 2));
        sound(player, back.x, player.getEyeY(), back.z, ModSounds.RATTLE.get(), 1.6F, 0.85F);
        HorrorCommands.stalk(player, 5);
        return true;
    }

    private static boolean tickRoof(ServerPlayer player, Scene scene) {
        BlockPos roof = ceiling(player);
        if (roof == null) { // they came out to look: it jumps down on them
            if (scene.ticks > 30) {
                HorrorCommands.pounce(player);
                return true;
            }
            return scene.ticks > 500;
        }
        ServerLevel level = player.serverLevel();
        if (scene.ticks % 14 == 1) {
            // the steps wander in a loop over the room
            double a = scene.angle + scene.ticks * 0.03;
            double x = player.getX() + Math.cos(a) * 2.5, z = player.getZ() + Math.sin(a * 1.7) * 2.5;
            sound(player, x, roof.getY() + 1, z, SoundEvents.RAVAGER_STEP, 1.4F, 0.8F);
            level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, level.getBlockState(roof)),
                    x, roof.getY() - 0.1, z, 6, 0.25, 0.0, 0.25, 0.0);
        }
        if (scene.ticks % 90 == 60) {
            sound(player, roof.getX(), roof.getY() + 1, roof.getZ(), SoundEvents.AXE_SCRAPE, 1.5F, 0.6F);
            sound(player, roof.getX(), roof.getY() + 1, roof.getZ(), ModSounds.RATTLE.get(), 1.0F, 0.9F);
        }
        return scene.ticks > 500;
    }

    /** Torches go out from the farthest to the nearest, and then it comes out of the dark. */
    private static boolean tickLights(ServerPlayer player, Scene scene) {
        if (scene.ticks % 30 != 1) return false;
        ServerLevel level = player.serverLevel();
        BlockPos torch = Torches.find(level, player.blockPosition(), 16, 6, true);
        if (torch != null && scene.ticks < 1200) {
            Torches.snuff(level, torch);
            sound(player, torch.getX(), torch.getY(), torch.getZ(), ModSounds.RATTLE.get(), 0.9F, 0.9F);
            scene.dark = 0;
            return false;
        }
        if (++scene.dark < 3) return false; // a moment in the dark first
        if (!Protection.isLit(player)) HorrorCommands.charge(player); // a lamp or a torch in hand saves
        return true;
    }
}

package com.blinddweller.noise;

import com.blinddweller.BlindDweller;
import com.blinddweller.entity.Dweller;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Everything a player does that can be heard, and how loud it is. */
@Mod.EventBusSubscriber(modid = BlindDweller.ID)
public final class Listeners {

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        movement(player);
        // digging and hitting blocks: the arm keeps swinging at a block
        if (player.swinging && player.pick(5, 0, false).getType() == HitResult.Type.BLOCK) Noise.make(player, 4);
        Noise.tick(player);
    }

    private static void movement(ServerPlayer player) {
        Noise.State s = Noise.of(player);
        Vec3 now = player.position();
        Vec3 last = s.last == null ? now : s.last;
        s.last = now;
        double dx = now.x - last.x, dy = now.y - last.y, dz = now.z - last.z;
        double speed = Math.sqrt(dx * dx + dz * dz);
        s.drift = speed > 4 ? Vec3.ZERO : new Vec3(dx, 0, dz);
        boolean ground = player.isOnGround(), water = player.isInWater();
        if (speed > 4 || Math.abs(dy) > 8) { // teleported
            s.onGround = ground;
            s.inWater = water;
            s.fallFrom = now.y;
            return;
        }
        boolean flying = player.getAbilities().flying || player.isFallFlying() || player.isPassenger();
        if (ground || water || flying || player.onClimbable()) {
            double fell = s.fallFrom - now.y;
            if (!s.onGround && ground && !water && !flying && fell > 0.6) {
                Noise.make(player, soften(player, 4 + Math.max(0, (int) fell - 1)));
            }
            s.fallFrom = now.y;
        } else if (now.y > s.fallFrom) {
            s.fallFrom = now.y;
        }
        if (water && !s.inWater) Noise.make(player, speed > 0.2 || dy < -0.2 ? 7 : 4);
        s.onGround = ground;
        s.inWater = water;
        if (flying) return;
        if (water) {
            if (speed > 0.02 || Math.abs(dy) > 0.05) Noise.make(player, player.isSwimming() ? 5 : 3);
        } else if (player.onClimbable()) {
            if (Math.abs(dy) > 0.05) Noise.make(player, player.isShiftKeyDown() ? 1 : 3);
        } else if (ground && speed > 0.02) {
            // below 0.1 a player is only creeping or sliding to a stop
            int level = player.isShiftKeyDown() || player.isCrouching() || speed < 0.1 ? 1 : player.isSprinting() ? 6 : 3;
            Noise.make(player, soften(player, level));
        }
    }

    /** Wool and carpet swallow steps and landings. */
    private static int soften(ServerPlayer player, int level) {
        BlockState under = player.level.getBlockState(new net.minecraft.core.BlockPos(player.getX(), player.getY() - 0.2, player.getZ()));
        BlockState at = player.level.getBlockState(player.blockPosition());
        boolean soft = under.is(BlockTags.WOOL) || at.is(BlockTags.CARPETS) || under.is(BlockTags.CARPETS);
        return soft ? Math.max(1, level - 2) : level;
    }

    @SubscribeEvent
    public static void jump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Noise.make(player, soften(player, player.isSprinting() ? 6 : 4));
        }
    }

    private static int blockLoudness(BlockState state) {
        SoundType sound = state.getSoundType();
        if (state.is(BlockTags.WOOL) || state.is(BlockTags.CARPETS) || sound == SoundType.SNOW) return 3;
        if (sound == SoundType.GLASS) return 9;
        if (sound == SoundType.METAL || sound == SoundType.ANVIL || sound == SoundType.CHAIN) return 9;
        if (sound == SoundType.STONE || sound == SoundType.DEEPSLATE) return 8;
        if (sound == SoundType.WOOD) return 7;
        if (sound == SoundType.GRASS || sound == SoundType.CROP) return 4;
        return 6;
    }

    @SubscribeEvent
    public static void broke(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) Noise.make(player, blockLoudness(event.getState()));
    }

    @SubscribeEvent
    public static void placed(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Noise.make(player, Math.max(2, blockLoudness(event.getPlacedBlock()) - 2));
        }
    }

    /** Doors, chests, buttons, buckets, bows, explosions: the game announces these itself. */
    @SubscribeEvent
    public static void game(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        GameEvent what = event.getVanillaEvent();
        if (what == GameEvent.EXPLODE) {
            Vec3 at = Vec3.atCenterOf(event.getEventPosition());
            for (ServerPlayer near : level.players()) {
                if (near.position().distanceTo(at) < 8) Noise.make(near, 10);
            }
            return;
        }
        if (!(event.getCause() instanceof ServerPlayer player)) return;
        int loud = 0;
        if (what == GameEvent.BLOCK_OPEN || what == GameEvent.BLOCK_CLOSE) loud = 6;
        else if (what == GameEvent.CONTAINER_OPEN || what == GameEvent.CONTAINER_CLOSE) loud = 4;
        else if (what == GameEvent.BLOCK_PRESS || what == GameEvent.BLOCK_UNPRESS
                || what == GameEvent.BLOCK_SWITCH) loud = 4;
        else if (what == GameEvent.PROJECTILE_SHOOT) loud = 5;
        else if (what == GameEvent.FLUID_PICKUP || what == GameEvent.FLUID_PLACE) loud = 5;
        else if (what == GameEvent.SHEAR || what == GameEvent.EQUIP) loud = 3;
        Noise.make(player, loud);
    }

    @SubscribeEvent
    public static void music(net.minecraftforge.event.world.NoteBlockEvent.Play event) {
        if (!(event.getWorld() instanceof ServerLevel level)) return;
        Vec3 at = Vec3.atCenterOf(event.getPos());
        for (ServerPlayer near : level.players()) {
            if (near.position().distanceTo(at) < 8) Noise.make(near, 10);
        }
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Noise.make(player, 5);
    }

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Noise.make(player, 7);
    }

    @SubscribeEvent
    public static void eating(LivingEntityUseItemEvent.Tick event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UseAnim use = event.getItem().getUseAnimation();
        if (use == UseAnim.EAT || use == UseAnim.DRINK) Noise.make(player, 3);
    }

    @SubscribeEvent
    public static void toss(ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) Noise.make(player, 2);
    }

    /** A thrown thing makes noise where it lands, not where it was thrown from: that lures the dweller away. */
    @SubscribeEvent
    public static void landed(ProjectileImpactEvent event) {
        if (event.getProjectile().level instanceof ServerLevel level) {
            if (event.getProjectile() instanceof com.blinddweller.entity.Pebble) {
                Dweller.lureTo(level, event.getRayTraceResult().getLocation());
            } else Dweller.noiseAt(level, event.getRayTraceResult().getLocation(), 7);
        }
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        Noise.forget(event.getEntity().getUUID());
    }
}

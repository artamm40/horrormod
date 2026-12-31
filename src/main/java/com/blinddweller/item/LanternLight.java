package com.blinddweller.item;

import com.blinddweller.BlindDweller;
import com.blinddweller.entity.Dweller;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Unseen light blocks that follow a lantern: one by its bearer, one where they are looking. */
@Mod.EventBusSubscriber(modid = BlindDweller.ID)
public final class LanternLight {
    /** Bright, but one short of melting the ice beside it. */
    private static final int BRIGHT = 11;
    private static final Map<UUID, Set<GlobalPos>> LIT = new HashMap<>();

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 2 != 0) return;
        Set<GlobalPos> now = new HashSet<>();
        if (player.isAlive() && !player.isSpectator()
                && (LanternItem.lit(player.getMainHandItem()) || LanternItem.lit(player.getOffhandItem()))) {
            ServerLevel level = player.serverLevel();
            int bright = BRIGHT;
            // the flame gutters when it is near
            if (!level.getEntitiesOfClass(Dweller.class, player.getBoundingBox().inflate(16)).isEmpty()) {
                bright = (player.tickCount / 4 * 7 % 11) < 5 ? 6 : BRIGHT;
            }
            Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
            place(level, BlockPos.containing(eye), bright, now);
            BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(14)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            Vec3 far = hit.getType() == HitResult.Type.MISS ? hit.getLocation() : hit.getLocation().subtract(look.scale(0.6));
            place(level, BlockPos.containing(far), bright, now);
        }
        Set<GlobalPos> before = now.isEmpty() ? LIT.remove(player.getUUID()) : LIT.put(player.getUUID(), now);
        if (before != null) {
            for (GlobalPos old : before) if (!now.contains(old)) clear(player.server, old);
        }
    }

    private static void place(ServerLevel level, BlockPos at, int bright, Set<GlobalPos> now) {
        var state = level.getBlockState(at);
        if (!state.isAir() && !state.is(Blocks.LIGHT)) return;
        var light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, bright);
        if (state != light) level.setBlock(at, light, 2);
        now.add(GlobalPos.of(level.dimension(), at.immutable()));
    }

    private static void clear(MinecraftServer server, GlobalPos where) {
        for (Set<GlobalPos> others : LIT.values()) if (others.contains(where)) return;
        ServerLevel level = server.getLevel(where.dimension());
        if (level != null && level.getBlockState(where.pos()).is(Blocks.LIGHT)) {
            level.setBlock(where.pos(), Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private static void drop(MinecraftServer server, UUID id) {
        Set<GlobalPos> before = LIT.remove(id);
        if (before != null) before.forEach(p -> clear(server, p));
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) drop(player.server, player.getUUID());
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        for (UUID id : new HashSet<>(LIT.keySet())) drop(event.getServer(), id);
    }

    /** A lantern and a locator for everyone, the first time they come into the world. */
    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.awardRecipesByKey(new ResourceLocation[]{new ResourceLocation(BlindDweller.ID, "lantern"),
                new ResourceLocation(BlindDweller.ID, "locator")});
        give(player, "blinddweller.lantern", new ItemStack(BlindDweller.LANTERN.get()));
        give(player, "blinddweller.locator", new ItemStack(BlindDweller.LOCATOR.get()));
    }

    private static void give(ServerPlayer player, String mark, ItemStack stack) {
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.getBoolean(mark)) return;
        kept.putBoolean(mark, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }
}

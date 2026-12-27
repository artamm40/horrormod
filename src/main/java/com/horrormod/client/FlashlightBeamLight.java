package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.item.FlashlightItem;
import com.horrormod.trap.Trap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * The beam of every flashlight in sight, drawn by putting unseen lamps into this client's copy of the world.
 * The server never has them: no melted ice, no changed crops or spawning.
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class FlashlightBeamLight {
    private static final Map<BlockPos, Integer> LIT = new HashMap<>();
    private static ClientLevel world;
    private static int ticks;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) { // another world: the old one is gone with its lamps
            world = mc.level;
            LIT.clear();
        }
        if (world == null || mc.player == null || mc.isPaused() || ++ticks % 2 != 0) return;
        Map<BlockPos, Integer> want = new HashMap<>();
        for (Player player : world.players()) {
            if (player.distanceToSqr(mc.player) < 48 * 48) beam(player, want);
        }
        for (Map.Entry<BlockPos, Integer> old : LIT.entrySet()) {
            if (want.containsKey(old.getKey())) continue;
            if (world.getBlockState(old.getKey()).is(Blocks.LIGHT)) {
                world.setBlock(old.getKey(), Blocks.AIR.defaultBlockState(), 18);
            }
        }
        for (Map.Entry<BlockPos, Integer> lamp : want.entrySet()) {
            BlockState there = world.getBlockState(lamp.getKey());
            boolean ours = there.is(Blocks.LIGHT) && LIT.containsKey(lamp.getKey());
            if (!there.isAir() && !ours) continue;
            if (!ours || there.getValue(LightBlock.LEVEL).intValue() != lamp.getValue()) {
                world.setBlock(lamp.getKey(), Blocks.LIGHT.defaultBlockState()
                        .setValue(LightBlock.LEVEL, lamp.getValue()), 18);
            }
        }
        LIT.keySet().retainAll(want.keySet());
        for (Map.Entry<BlockPos, Integer> lamp : want.entrySet()) {
            if (world.getBlockState(lamp.getKey()).is(Blocks.LIGHT)) LIT.put(lamp.getKey(), lamp.getValue());
        }
    }

    /** A cone: weak and narrow at the hand, brighter and so wider the further out it goes. */
    private static void beam(Player player, Map<BlockPos, Integer> want) {
        if (!FlashlightItem.shines(player) || Trap.inTrap(player)) return;
        float charge = 0;
        for (ItemStack stack : new ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            if (FlashlightItem.isOn(stack)) charge = Math.max(charge, FlashlightItem.charge(stack));
        }
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        double reach = 20 + 12 * charge;
        BlockHitResult hit = world.clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        double far = hit.getType() == HitResult.Type.MISS ? reach : Math.max(0, hit.getLocation().distanceTo(eye) - 0.6);
        int strong = 12 + Math.round(3 * charge);
        for (double d = 1.5; d < far; d += 2.0) lamp(want, eye.add(look.scale(d)), Math.min(strong, 7 + (int) (d * 0.8)));
        Vec3 end = eye.add(look.scale(far));
        int last = Math.min(strong, 9 + (int) (far * 0.8));
        lamp(want, end, last);
        if (far > 4) { // a round spot where it lands
            Vec3 side = look.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
            Vec3 over = side.cross(look).normalize();
            double r = Math.min(3, far * 0.16);
            for (Vec3 off : new Vec3[]{side, side.scale(-1), over, over.scale(-1)}) {
                lamp(want, end.add(off.scale(r)).subtract(look.scale(0.5)), last - 3);
            }
        }
    }

    private static void lamp(Map<BlockPos, Integer> want, Vec3 at, int level) {
        BlockPos pos = BlockPos.containing(at);
        BlockState there = world.getBlockState(pos);
        if (!there.isAir() && !there.is(Blocks.LIGHT)) pos = pos.above(); // grass, a fence: just over it
        want.merge(pos.immutable(), level, Math::max);
    }
}

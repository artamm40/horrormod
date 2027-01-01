package com.blinddweller.item;

import com.blinddweller.entity.Dweller;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The EMF reader. Held and switched on, it shows one to five lamps: more the nearer the dweller is,
 * one more when pointed at it, and they jump about while it digs.
 */
public class LocatorItem extends Item {
    public LocatorItem() {
        super(new Item.Properties().stacksTo(1).tab(net.minecraft.world.item.CreativeModeTab.TAB_TOOLS));
    }

    /** Lamps lit: 0 when switched off or put away. */
    public static int signal(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getInt("Signal") : 0;
    }

    private static boolean on(ItemStack stack) {
        return !(stack.hasTag() && stack.getTag().getBoolean("Off"));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            stack.getOrCreateTag().putBoolean("Off", on(stack));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.4F, 1.7F);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!(holder instanceof ServerPlayer p) || p.tickCount % 2 != 0) return;
        boolean held = p.getMainHandItem() == stack || p.getOffhandItem() == stack;
        int signal = held && on(stack) ? read(p) : 0;
        if (signal != signal(stack)) stack.getOrCreateTag().putInt("Signal", signal);
        if (signal < 2 || signal >= 5) return; // at the top of the scale it holds its breath
        int every = signal == 2 ? 24 : signal == 3 ? 14 : signal == 4 ? 8 : 4;
        if (p.tickCount % every == 0) { // heard by whoever stands near, not by the dweller
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BIT, SoundSource.PLAYERS,
                    0.35F, 0.8F + signal * 0.22F);
        }
    }

    /** What the field reads where this player stands and looks. */
    public static int read(ServerPlayer p) {
        ServerLevel level = p.getLevel();
        Dweller near = null;
        for (var e : level.getAllEntities()) {
            if (e instanceof Dweller d && d.isAlive() && (near == null || p.distanceTo(d) < p.distanceTo(near))) near = d;
        }
        if (near == null) return 1;
        double away = p.distanceTo(near);
        int signal = away <= 10 ? 5 : away <= 20 ? 4 : away <= 32 ? 3 : away <= 48 ? 2 : 1;
        Vec3 to = near.position().add(0, 0.8, 0).subtract(p.getEyePosition()).normalize();
        if (signal > 1 && p.getViewVector(1).dot(to) > 0.9) signal = Math.min(5, signal + 1); // pointed at it
        if (near.isDigging() && away <= 40) signal = p.tickCount / 4 % 2 == 0 ? 5 : Math.min(signal, 3);
        return signal;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || old.getItem() != now.getItem();
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack old, ItemStack now) {
        return old.getItem() != now.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) {
            lines.add(new net.minecraft.network.chat.TranslatableComponent("item.blinddweller.locator.tip" + i).withStyle(ChatFormatting.GRAY));
        }
    }
}

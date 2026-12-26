package com.horrormod.item;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Shines while held; right click switches it. A full charge lasts about eight minutes and the light grows
 * weaker with it; switched off or put away, it charges again in about two.
 */
public class FlashlightItem extends Item {
    private static final int FULL = 1000, DRAIN = 2, CHARGE = 8; // per second

    public FlashlightItem() {
        super(new Item.Properties().stacksTo(1));
    }

    public static boolean isOn(ItemStack stack) {
        return stack.getItem() instanceof FlashlightItem
                && !(stack.hasTag() && stack.getTag().getBoolean("Off")) && charge(stack) > 0;
    }

    /** 0..1. A new one is full. */
    public static float charge(ItemStack stack) {
        return energy(stack) / (float) FULL;
    }

    private static int energy(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains("Energy") ? stack.getTag().getInt("Energy") : FULL;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level.isClientSide || holder.tickCount % 20 != 0 || !(holder instanceof Player player)) return;
        boolean held = stack == player.getMainHandItem() || stack == player.getOffhandItem();
        int before = energy(stack);
        boolean shining = held && isOn(stack) && !player.isSpectator();
        int now = Mth.clamp(before + (shining ? -DRAIN : held && isOn(stack) ? 0 : CHARGE), 0, FULL);
        if (now == before) return;
        stack.getOrCreateTag().putInt("Energy", now);
        if (now == 0) { // flat: switches itself off and starts charging
            stack.getTag().putBoolean("Off", true);
            level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.6F, 0.7F);
        }
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return oldStack.getItem() != newStack.getItem(); // the charge ticking down must not stop mining
    }

    /** Is a lit one in either hand? */
    public static boolean shines(Player player) {
        return player.isAlive() && !player.isSpectator()
                && (isOn(player.getMainHandItem()) || isOn(player.getOffhandItem()));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            stack.getOrCreateTag().putBoolean("Off", isOn(stack));
            if (charge(stack) <= 0) player.displayClientMessage(Component.literal("§cФонарик разряжен"), true);
            level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS,
                    0.6F, isOn(stack) ? 1.5F : 1.1F);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }
}

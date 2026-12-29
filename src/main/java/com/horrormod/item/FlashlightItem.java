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
 * Shines while held; right click switches it. Runs on two batteries (five minutes each), and the light grows
 * weaker as they run down. Shift and right click on it in the inventory opens the battery compartment.
 */
public class FlashlightItem extends Item {
    public static final int CELLS = 2;
    private static final String TAG = "Cells";

    public FlashlightItem() {
        super(new Properties().tab(net.minecraft.world.item.CreativeModeTab.TAB_TOOLS).stacksTo(1));
    }

    public static boolean isOn(ItemStack stack) {
        return stack.getItem() instanceof FlashlightItem
                && !(stack.hasTag() && stack.getTag().getBoolean("Off")) && charge(stack) > 0;
    }

    /** Seconds left in each battery, -1 for an empty place. A new flashlight has two full ones. */
    public static int[] cells(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains(TAG)) {
            int[] saved = stack.getTag().getIntArray(TAG);
            if (saved.length == CELLS) return saved.clone();
        }
        return new int[]{BatteryItem.FULL, BatteryItem.FULL};
    }

    public static void setCells(ItemStack stack, int[] cells) {
        stack.getOrCreateTag().putIntArray(TAG, cells);
    }

    /** 0..1 of what two full batteries hold. */
    public static float charge(ItemStack stack) {
        int sum = 0;
        for (int c : cells(stack)) sum += Math.max(0, c);
        return sum / (float) (CELLS * BatteryItem.FULL);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) { // what is left in the batteries
        return charge(stack) < 1;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13 * charge(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(charge(stack) / 3.0F, 1.0F, 1.0F);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level.isClientSide || holder.tickCount % 20 != 0 || !(holder instanceof Player player)) return;
        if (player.containerMenu instanceof FlashlightMenu || player.isSpectator() || !isOn(stack)) return;
        if (stack != player.getMainHandItem() && stack != player.getOffhandItem()) return;
        int[] cells = cells(stack);
        for (int i = 0; i < CELLS; i++) {
            if (cells[i] <= 0) continue;
            if (--cells[i] == 0) cells[i] = -1; // a spent battery is gone
            break;
        }
        setCells(stack, cells);
        if (charge(stack) <= 0) {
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
            if (charge(stack) <= 0) player.displayClientMessage(com.horrormod.compat.Text.translatable("message.horrormod.no_batteries"), true);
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

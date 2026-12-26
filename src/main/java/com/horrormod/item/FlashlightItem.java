package com.horrormod.item;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Shines while held; right click switches it. A new one is on. */
public class FlashlightItem extends Item {
    public FlashlightItem() {
        super(new Item.Properties().stacksTo(1));
    }

    public static boolean isOn(ItemStack stack) {
        return stack.getItem() instanceof FlashlightItem
                && !(stack.hasTag() && stack.getTag().getBoolean("Off"));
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

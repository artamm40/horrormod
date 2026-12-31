package com.blinddweller.item;

import com.blinddweller.BlindDweller;
import com.blinddweller.entity.Bell;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** The ringer's lantern: light for you, and a little bell to throw for something that cannot see it. */
public class LanternItem extends Item {
    public static final int COOLDOWN = 20 * 30;

    public LanternItem() {
        super(new Item.Properties().stacksTo(1));
    }

    public static boolean lit(ItemStack stack) {
        return stack.getItem() instanceof LanternItem && !(stack.hasTag() && stack.getTag().getBoolean("Off"));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) { // shutter it, or open it again
            if (!level.isClientSide) {
                stack.getOrCreateTag().putBoolean("Off", lit(stack));
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.3F, 1.4F);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide) {
            Bell bell = new Bell(player, level);
            bell.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 1.3F, 0.5F);
            level.addFreshEntity(bell);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 0.5F, 0.6F);
        }
        player.getCooldowns().addCooldown(this, COOLDOWN);
        player.swing(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || old.getItem() != now.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) {
            lines.add(Component.translatable("item.blinddweller.lantern.tip" + i).withStyle(ChatFormatting.GRAY));
        }
    }
}

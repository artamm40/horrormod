package com.blinddweller.item;

import com.blinddweller.entity.Pebble;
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

/** Thrown quietly: all the noise is made where it comes down. */
public final class PebbleItem extends Item {
    public PebbleItem() {
        super(new Properties().stacksTo(16).tab(net.minecraft.world.item.CreativeModeTab.TAB_TOOLS));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.3F, 0.6F);
        player.getCooldowns().addCooldown(this, 20);
        if (!level.isClientSide) {
            Pebble pebble = new Pebble(level, player);
            ItemStack one = stack.copy();
            one.setCount(1);
            pebble.setItem(one);
            pebble.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 1.3F, 0.5F);
            level.addFreshEntity(pebble);
        }
        if (!player.getAbilities().instabuild) stack.shrink(1);
        // no arm swing: a swing at a nearby block would count as noise made by the thrower
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(new net.minecraft.network.chat.TranslatableComponent("item.blinddweller.pebble.tip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}

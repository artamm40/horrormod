package com.blinddweller.item;

import com.blinddweller.net.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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

/**
 * A page torn out of somebody's notes. Used, it is glued into the reader's journal. Which one it turns out
 * to be is always the next they are missing, so the story comes in order and never twice.
 */
public final class PageItem extends Item {
    public static final int ALL = 6;
    private static final String KEPT = "blinddweller.pages";

    public PageItem() {
        super(new Properties().stacksTo(16).tab(net.minecraft.world.item.CreativeModeTab.TAB_TOOLS));
    }

    public static int found(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(KEPT);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer reader) {
            int have = found(reader);
            if (have >= ALL) {
                reader.displayClientMessage(new net.minecraft.network.chat.TranslatableComponent("blinddweller.page.all"), true);
                return InteractionResultHolder.consume(stack);
            }
            CompoundTag kept = reader.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            kept.putInt(KEPT, ++have);
            reader.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
            if (!reader.getAbilities().instabuild) stack.shrink(1);
            level.playSound(null, reader.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 0.8F);
            reader.displayClientMessage(new net.minecraft.network.chat.TranslatableComponent("blinddweller.page.glued", have, ALL), true);
            Net.journal(reader, have, true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(new net.minecraft.network.chat.TranslatableComponent("item.blinddweller.page.tip").withStyle(ChatFormatting.GRAY));
    }
}

package com.blinddweller.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import com.blinddweller.net.Net;
import net.minecraft.server.level.ServerPlayer;

/** What somebody managed to write down about it. Right click reads it. */
public final class JournalItem extends Item {
    public JournalItem() {
        super(new Properties().stacksTo(1).tab(net.minecraft.world.item.CreativeModeTab.TAB_TOOLS));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer reader) Net.journal(reader, PageItem.found(reader), false);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}

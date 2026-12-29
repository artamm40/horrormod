package com.horrormod.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** One of the two books; right click reads it. */
public class ForestBookItem extends Item {
    private final boolean craft;

    public ForestBookItem(boolean craft) {
        super(new Item.Properties().tab(net.minecraft.world.item.CreativeModeTab.TAB_TOOLS).stacksTo(1));
        this.craft = craft;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.horrormod.client.ForestBookScreen.open(craft));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}

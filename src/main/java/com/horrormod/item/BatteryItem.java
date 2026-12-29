package com.horrormod.item;

import com.horrormod.compat.Nbt;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Five minutes of light. A used one keeps what is left in the "Energy" tag. */
public class BatteryItem extends Item {
    public static final int FULL = 300; // seconds

    public BatteryItem() {
        super(new Properties().stacksTo(16));
    }

    public static int energy(ItemStack stack) {
        return Nbt.of(stack).contains("Energy") ? Nbt.of(stack).getInt("Energy") : FULL;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return energy(stack) < FULL;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * energy(stack) / FULL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(energy(stack) / (float) FULL / 3.0F, 1.0F, 1.0F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.horrormod.charge", 100 * energy(stack) / FULL));
    }
}

package com.blinddweller.item;

import com.blinddweller.entity.Dweller;
import com.blinddweller.mine.Mine;
import com.blinddweller.noise.Noise;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** The echo locator: one tick into the dark, and what comes back says whether something is there. */
public class LocatorItem extends Item {
    private static final int COOLDOWN = 20 * 5, SHOWS = 20 * 4;

    public LocatorItem() {
        super(new Item.Properties().stacksTo(1));
    }

    /** 0 nothing, 1 far, 2 near, 3 right here. */
    public static int signal(ItemStack stack, @Nullable Level level) {
        if (level == null || !stack.hasTag() || level.getGameTime() > stack.getTag().getLong("Until")) return 0;
        return stack.getTag().getInt("Signal");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        player.getCooldowns().addCooldown(this, COOLDOWN);
        if (player instanceof ServerPlayer p) {
            Noise.make(p, 2); // its own tick is heard, but only from close by
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.6F, 1.6F);
            Mine.later(14, () -> answer(p, stack));
        }
        return InteractionResultHolder.consume(stack);
    }

    /** What the echo brought back. */
    public static Component answer(ServerPlayer p, ItemStack stack) {
        ServerLevel level = p.serverLevel();
        Dweller near = null;
        for (var e : level.getAllEntities()) {
            if (e instanceof Dweller d && d.isAlive() && (near == null || p.distanceTo(d) < p.distanceTo(near))) near = d;
        }
        double away = near == null ? 1000 : p.distanceTo(near);
        int signal = away <= 14 ? 3 : away <= 32 ? 2 : away <= 64 ? 1 : 0;
        stack.getOrCreateTag().putInt("Signal", signal);
        stack.getOrCreateTag().putLong("Until", level.getGameTime() + SHOWS);

        MutableComponent text = Component.translatable("locator.blinddweller." + signal);
        if (signal > 0) {
            text.append(" · ").append(Component.translatable("locator.blinddweller." + side(p, near)));
            double up = near.getY() - p.getY();
            if (Math.abs(up) > 3) text.append(", ").append(Component.translatable("locator.blinddweller." + (up > 0 ? "above" : "below")));
            if (near.isDigging()) text.append(" · ").append(Component.translatable("locator.blinddweller.digging"));
        }
        text.withStyle(signal == 3 ? ChatFormatting.RED : signal == 2 ? ChatFormatting.GOLD
                : signal == 1 ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
        p.displayClientMessage(text, true);
        for (int i = 0; i < signal; i++) { // the closer, the more blips and the higher
            float pitch = 0.7F + signal * 0.3F;
            Mine.later(1 + i * (8 - signal), () -> p.playNotifySound(SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.7F, pitch));
        }
        return text;
    }

    private static String side(ServerPlayer p, Dweller d) {
        float to = (float) Math.toDegrees(Math.atan2(d.getZ() - p.getZ(), d.getX() - p.getX())) - 90;
        float turn = Mth.wrapDegrees(to - p.getYRot());
        return Math.abs(turn) <= 45 ? "ahead" : Math.abs(turn) >= 135 ? "behind" : turn > 0 ? "right" : "left";
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || old.getItem() != now.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 2; i++) {
            lines.add(Component.translatable("item.blinddweller.locator.tip" + i).withStyle(ChatFormatting.GRAY));
        }
    }
}

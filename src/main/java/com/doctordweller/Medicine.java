package com.doctordweller;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Right click takes one dose and drains the flask. */
public class Medicine extends Item {
    public enum Kind {
        TINCTURE(10, SoundEvents.GENERIC_DRINK),
        PILLS(25, SoundEvents.GENERIC_EAT),
        SYRINGE(50, SoundEvents.BEE_STING),
        SERUM(100, SoundEvents.GENERIC_DRINK);

        final int percent;
        final SoundEvent sound;

        Kind(int percent, SoundEvent sound) {
            this.percent = percent;
            this.sound = sound;
        }
    }

    private final Kind kind;

    public Medicine(Kind kind) {
        super(new Item.Properties().stacksTo(kind == Kind.SERUM ? 4 : 16));
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int value = level.isClientSide ? Disease.shown : Disease.get(player);
        if (value < Disease.MAX / 100) return InteractionResultHolder.pass(stack);   // under 1%: do not waste one
        if (player instanceof ServerPlayer server) {
            Disease.set(server, value - Disease.MAX / 100 * kind.percent);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), kind.sound, SoundSource.PLAYERS, 0.8F, 1.2F);
            if (kind == Kind.SYRINGE) {
                server.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20 * 20));
                server.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 20));
            }
            if (kind == Kind.SERUM) {
                Disease.protect(server, 20 * 60 * 5);
                server.displayClientMessage(Component.translatable("msg.doctordweller.immune"), true);
            }
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        // one pause for all of them, so they are not swallowed in a row by accident
        for (var item : DoctorDweller.MEDICINES) player.getCooldowns().addCooldown(item.get(), 40);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return kind == Kind.SERUM;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable(getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
    }
}

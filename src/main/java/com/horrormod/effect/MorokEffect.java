package com.horrormod.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** "Morok": short black haze and blurred vision. The visuals are in client/MorokClient. */
public class MorokEffect extends MobEffect {
    public MorokEffect() {
        super(MobEffectCategory.HARMFUL, 0x1A0E14);
    }
}

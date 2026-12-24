package com.horrormod.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** Thick fog around one player; the client draws it. */
public class FogEffect extends MobEffect {
    public FogEffect() {
        super(MobEffectCategory.HARMFUL, 0xA0A0A8);
    }
}

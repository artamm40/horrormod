package com.horrormod.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** Blood beats at the edges of sight and the view closes in with every beat. Drawn by the client. */
public class DreadEffect extends MobEffect {
    public DreadEffect() {
        super(MobEffectCategory.HARMFUL, 0x6B0B0B);
    }
}

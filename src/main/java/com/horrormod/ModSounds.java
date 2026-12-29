package com.horrormod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, HorrorMod.ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> BONES = register("deer.bones");
    public static final DeferredHolder<SoundEvent, SoundEvent> FAR = register("deer.far");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROAR = register("deer.roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> RATTLE = register("deer.rattle");
    public static final DeferredHolder<SoundEvent, SoundEvent> ATTACK = register("deer.attack");
    public static final DeferredHolder<SoundEvent, SoundEvent> HURT = register("deer.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLEE = register("deer.flee");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEATH = register("deer.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP = register("deer.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CIRCLE = register("deer.circle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCREAMER = register("deer.screamer");
    public static final DeferredHolder<SoundEvent, SoundEvent> TICK = register("deer.tick");

    public static final DeferredHolder<SoundEvent, SoundEvent> TOCK = register("deer.tock");
    public static final DeferredHolder<SoundEvent, SoundEvent> BELL = register("deer.bell");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIGHT_RED = register("deer.light_red");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIGHT_GREEN = register("deer.light_green");

    public static final DeferredHolder<SoundEvent, SoundEvent> SALT = register("salt");

    public static final DeferredHolder<SoundEvent, SoundEvent> BREATH = register("breath");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, name)));
    }
}

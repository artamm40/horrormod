package com.horrormod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, HorrorMod.ID);

    public static final RegistryObject<SoundEvent> FAR = register("deer.far");
    public static final RegistryObject<SoundEvent> FAWN = register("deer.fawn");
    public static final RegistryObject<SoundEvent> ROAR = register("deer.roar");
    public static final RegistryObject<SoundEvent> RATTLE = register("deer.rattle");
    public static final RegistryObject<SoundEvent> ATTACK = register("deer.attack");
    public static final RegistryObject<SoundEvent> HURT = register("deer.hurt");
    public static final RegistryObject<SoundEvent> FLEE = register("deer.flee");
    public static final RegistryObject<SoundEvent> DEATH = register("deer.death");
    public static final RegistryObject<SoundEvent> LURE = register("deer.lure");
    public static final RegistryObject<SoundEvent> SQUEAK = register("deer.squeak");
    public static final RegistryObject<SoundEvent> CIRCLE = register("deer.circle");
    public static final RegistryObject<SoundEvent> SCREAMER = register("deer.screamer");
    public static final RegistryObject<SoundEvent> TICK = register("deer.tick");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(HorrorMod.ID, name)));
    }
}

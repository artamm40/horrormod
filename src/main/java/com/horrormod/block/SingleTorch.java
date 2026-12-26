package com.horrormod.block;

import com.horrormod.HorrorMod;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/** The ordinary torch stops stacking. The game has no setting for it, so the number is changed in place. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class SingleTorch {
    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            try {
                for (Field field : Item.class.getDeclaredFields()) {
                    if (field.getType() != int.class || Modifier.isStatic(field.getModifiers())) continue;
                    field.setAccessible(true);
                    if (field.getInt(Items.TORCH) == 64) field.setInt(Items.TORCH, 1); // the stack size
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("could not stop torches stacking", e);
            }
        });
    }
}

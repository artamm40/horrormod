package com.horrormod.block;

import com.horrormod.HorrorMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/** The ordinary torch stops stacking. */
@EventBusSubscriber(modid = HorrorMod.ID, bus = EventBusSubscriber.Bus.MOD)
public class SingleTorch {
    @SubscribeEvent
    public static void components(ModifyDefaultComponentsEvent event) {
        event.modify(Items.TORCH, builder -> builder.set(DataComponents.MAX_STACK_SIZE, 1));
    }
}

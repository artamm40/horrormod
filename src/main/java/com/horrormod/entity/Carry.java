package com.horrormod.entity;

import com.horrormod.HorrorMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Whoever it carries cannot simply get off: they have to struggle free, or a friend has to beat it off. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Carry {
    @SubscribeEvent
    public static void dismount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof MonsterBase it && it.isDragging()
                && !it.isRemoved() && !it.level().isClientSide && event.getEntityMounting() instanceof Player p
                && p.isAlive()) {
            it.struggle(1);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void blow(AttackEntityEvent event) {
        if (event.getTarget() instanceof MonsterBase it && it.isDragging() && !it.level().isClientSide) {
            it.struggle(event.getEntity().getVehicle() == it ? 1 : 4);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getVehicle() instanceof MonsterBase it) it.release();
    }
}

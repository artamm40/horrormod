package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.entity.MonsterBase;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** There is one wendigo in the world: a second one never appears. */
@net.neoforged.fml.common.EventBusSubscriber(modid = HorrorMod.ID)
public class OnlyOne {
    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof MonsterBase arriving)) return;
        if (MonsterBase.all(level.getServer()).stream().anyMatch(other -> other != arriving)) event.setCanceled(true);
    }
}

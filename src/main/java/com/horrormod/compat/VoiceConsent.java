package com.horrormod.compat;

import com.horrormod.HorrorMod;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import static net.minecraft.commands.Commands.literal;

/** Everybody is told that voices are remembered, and anybody may say no: /horrorvoice off. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class VoiceConsent {
    private static final String OFF = "HorrorVoiceOff", TOLD = "HorrorVoiceTold";

    private static CompoundTag persisted(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        CompoundTag tag = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, tag);
        return tag;
    }

    private static int choose(CommandSourceStack source, boolean off)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        persisted(player).putBoolean(OFF, off);
        if (off) {
            VoiceBridge.OPTED_OUT.add(player.getUUID());
            VoiceBridge.forget(player.getUUID());
        } else {
            VoiceBridge.OPTED_OUT.remove(player.getUUID());
        }
        source.sendSuccess(() -> Component.literal(off ? "Твой голос не запоминается, записанное стёрто."
                : "Двойник снова может говорить твоим голосом."), false);
        return 1;
    }

    private static volatile boolean downloading;

    /** The speech model fetches itself in the background: nobody has to type anything. */
    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (!ModList.get().isLoaded("voicechat") || downloading || Ears.ready()) return;
        downloading = true;
        Thread t = new Thread(() -> {
            try {
                Ears.download();
                LogUtils.getLogger().info("Speech model downloaded");
            } catch (java.io.IOException e) { // tried again at the next start
                LogUtils.getLogger().warn("Speech model download failed", e);
            }
            downloading = false;
        }, "horrormod-download");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("horrorvoice") // no cheats needed
                .then(literal("off").executes(c -> choose(c.getSource(), true)))
                .then(literal("on").executes(c -> choose(c.getSource(), false))));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (persisted(player).getBoolean(OFF)) VoiceBridge.OPTED_OUT.add(player.getUUID());
        else VoiceBridge.OPTED_OUT.remove(player.getUUID());
        if (ModList.get().isLoaded("voicechat") && !persisted(player).getBoolean(TOLD)) {
            persisted(player).putBoolean(TOLD, true); // said once, not at every login
            player.sendSystemMessage(Component.literal("§8Хоррор-мод может запоминать и повторять голоса из "
                    + "голосового чата. Отключить: /horrorvoice off"));
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        VoiceBridge.forget(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        VoiceBridge.forgetAll();
        VoiceBridge.OPTED_OUT.clear();
    }
}

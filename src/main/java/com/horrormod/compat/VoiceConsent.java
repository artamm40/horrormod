package com.horrormod.compat;

import com.horrormod.HorrorMod;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import static net.minecraft.commands.Commands.literal;

/** Everybody is told that voices are remembered, and anybody may say no: /horrorvoice off. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class VoiceConsent {
    private static final String OFF = "HorrorVoiceOff";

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

    private static int download(CommandSourceStack source) {
        if (Ears.ready()) {
            source.sendSuccess(() -> Component.literal("Модель распознавания уже стоит."), false);
            return 1;
        }
        if (downloading) return 0;
        downloading = true;
        source.sendSuccess(() -> Component.literal("Качаю русскую модель распознавания (около 45 МБ)..."), false);
        Thread t = new Thread(() -> {
            String result = "Готово: двойник теперь понимает речь.";
            try {
                Ears.download();
            } catch (java.io.IOException e) {
                result = "Не удалось скачать модель: " + e.getMessage();
            }
            downloading = false;
            String text = result;
            source.getServer().execute(() -> source.sendSuccess(() -> Component.literal(text), false));
        }, "horrormod-download");
        t.setDaemon(true);
        t.start();
        return 1;
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("horrorvoice") // no cheats needed
                .then(literal("off").executes(c -> choose(c.getSource(), true)))
                .then(literal("on").executes(c -> choose(c.getSource(), false)))
                .then(literal("download").requires(s -> s.hasPermission(2)).executes(c -> download(c.getSource()))));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (persisted(player).getBoolean(OFF)) VoiceBridge.OPTED_OUT.add(player.getUUID());
        else VoiceBridge.OPTED_OUT.remove(player.getUUID());
        if (ModList.get().isLoaded("voicechat")) {
            player.sendSystemMessage(Component.literal("Хоррор-мод запоминает фразы из голосового чата (до выхода из игры) "
                    + "и распознаёт их в текст на компьютере сервера, чтобы двойник повторял их. Отключить: /horrorvoice off"));
            if (!Ears.ready() && player.hasPermissions(2)) {
                player.sendSystemMessage(Component.literal("Чтобы двойник понимал речь, один раз напиши: /horrorvoice download"));
            }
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

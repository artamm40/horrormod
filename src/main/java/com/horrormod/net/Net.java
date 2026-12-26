package com.horrormod.net;

import com.horrormod.HorrorMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class Net {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(HorrorMod.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    public static void register() {
        CHANNEL.registerMessage(0, TrapState.class, TrapState::write, TrapState::read, TrapState::handle);
        CHANNEL.registerMessage(1, CrawlState.class, CrawlState::write, CrawlState::read, CrawlState::handle);
        CHANNEL.registerMessage(2, OpenFlashlight.class, OpenFlashlight::write, OpenFlashlight::read,
                OpenFlashlight::handle);
    }

    public static void toServer(CrawlState state) {
        CHANNEL.sendToServer(state);
    }

    public static void toServer(OpenFlashlight packet) {
        CHANNEL.sendToServer(packet);
    }

    public static void send(ServerPlayer player, TrapState state) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
    }
}

package com.blinddweller.net;

import com.blinddweller.BlindDweller;
import com.blinddweller.client.NoiseHud;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public final class Net {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(BlindDweller.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    public record NoiseLevel(int level) {}
    /** Open the journal: how many torn pages this player has glued in, and whether to turn to the newest. */
    public record Journal(int pages, boolean newest) {}

    public static void register() {
        CHANNEL.registerMessage(0, NoiseLevel.class,
                (m, buf) -> buf.writeByte(m.level),
                buf -> new NoiseLevel(buf.readByte()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NoiseHud.set(m.level)));
                    ctx.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, Journal.class,
                (m, buf) -> {
                    buf.writeByte(m.pages);
                    buf.writeBoolean(m.newest);
                },
                buf -> new Journal(buf.readByte(), buf.readBoolean()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> com.blinddweller.client.JournalScreen.open(m.pages, m.newest)));
                    ctx.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void journal(ServerPlayer player, int pages, boolean newest) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Journal(pages, newest));
    }

    public static void send(ServerPlayer player, int level) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new NoiseLevel(level));
    }
}

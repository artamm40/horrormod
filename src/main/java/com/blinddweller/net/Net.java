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

    public static void register() {
        CHANNEL.registerMessage(0, NoiseLevel.class,
                (m, buf) -> buf.writeByte(m.level),
                buf -> new NoiseLevel(buf.readByte()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NoiseHud.set(m.level)));
                    ctx.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayer player, int level) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new NoiseLevel(level));
    }
}

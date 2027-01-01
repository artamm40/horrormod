package com.blinddweller.net;

import com.blinddweller.BlindDweller;
import com.blinddweller.client.NoiseHud;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class Net {
    public record NoiseLevel(int level) implements CustomPacketPayload {
        public static final Type<NoiseLevel> TYPE = id("noise");
        static final StreamCodec<ByteBuf, NoiseLevel> CODEC = ByteBufCodecs.VAR_INT.map(NoiseLevel::new, NoiseLevel::level);

        @Override
        public Type<NoiseLevel> type() {
            return TYPE;
        }
    }

    /** Open the journal: how many torn pages this player has glued in, and whether to turn to the newest. */
    public record Journal(int pages, boolean newest) implements CustomPacketPayload {
        public static final Type<Journal> TYPE = id("journal");
        static final StreamCodec<ByteBuf, Journal> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Journal::pages,
                ByteBufCodecs.BOOL, Journal::newest, Journal::new);

        @Override
        public Type<Journal> type() {
            return TYPE;
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(BlindDweller.ID, name));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(NoiseLevel.TYPE, NoiseLevel.CODEC, (m, ctx) -> NoiseHud.set(m.level()));
        registrar.playToClient(Journal.TYPE, Journal.CODEC,
                (m, ctx) -> com.blinddweller.client.JournalScreen.open(m.pages(), m.newest()));
    }

    public static void journal(ServerPlayer player, int pages, boolean newest) {
        PacketDistributor.sendToPlayer(player, new Journal(pages, newest));
    }

    public static void send(ServerPlayer player, int level) {
        PacketDistributor.sendToPlayer(player, new NoiseLevel(level));
    }
}

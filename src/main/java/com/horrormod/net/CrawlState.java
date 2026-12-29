package com.horrormod.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;


/** The player pressed the crawl key: down on the belly, or up again when there is room. */
public record CrawlState(boolean down) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
    public static final Type<CrawlState> TYPE = Net.type("crawl");
    public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, CrawlState> CODEC =
            net.minecraft.network.codec.StreamCodec.of((buf, p) -> p.write(buf), CrawlState::read);

    @Override
    public Type<CrawlState> type() {
        return TYPE;
    }

    void write(FriendlyByteBuf buf) {
        buf.writeBoolean(down);
    }

    static CrawlState read(FriendlyByteBuf buf) {
        return new CrawlState(buf.readBoolean());
    }

    static void handle(CrawlState s, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && !player.isSpectator()) player.setForcedPose(s.down ? Pose.SWIMMING : null);
        });
    }
}

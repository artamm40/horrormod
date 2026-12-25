package com.horrormod.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** The player pressed the crawl key: down on the belly, or up again when there is room. */
public record CrawlState(boolean down) {
    static void write(CrawlState s, FriendlyByteBuf buf) {
        buf.writeBoolean(s.down);
    }

    static CrawlState read(FriendlyByteBuf buf) {
        return new CrawlState(buf.readBoolean());
    }

    static void handle(CrawlState s, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> {
            ServerPlayer player = context.get().getSender();
            if (player != null && !player.isSpectator()) player.setForcedPose(s.down ? Pose.SWIMMING : null);
        });
        context.get().setPacketHandled(true);
    }
}

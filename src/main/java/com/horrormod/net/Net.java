package com.horrormod.net;

import com.horrormod.HorrorMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public class Net {
    static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HorrorMod.ID, name));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar net = event.registrar("1");
        net.playToClient(TrapState.TYPE, TrapState.CODEC, TrapState::handle);
        net.playToClient(GlassCrack.TYPE, GlassCrack.CODEC, GlassCrack::handle);
        net.playToServer(CrawlState.TYPE, CrawlState.CODEC, CrawlState::handle);
        net.playToServer(OpenFlashlight.TYPE, OpenFlashlight.CODEC, OpenFlashlight::handle);
    }

    public static void toServer(CustomPacketPayload packet) {
        PacketDistributor.sendToServer(packet);
    }

    public static void near(ServerLevel level, BlockPos pos, GlassCrack packet) {
        PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(pos), packet);
    }

    public static void send(ServerPlayer player, TrapState state) {
        PacketDistributor.sendToPlayer(player, state);
    }
}

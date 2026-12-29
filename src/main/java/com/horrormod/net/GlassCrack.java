package com.horrormod.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;


/** How badly a piece of glass is cracked; 0 takes the cracks away. */
public record GlassCrack(BlockPos pos, int stage) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
    public static final Type<GlassCrack> TYPE = Net.type("glass");
    public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, GlassCrack> CODEC =
            net.minecraft.network.codec.StreamCodec.of((buf, p) -> p.write(buf), GlassCrack::read);

    @Override
    public Type<GlassCrack> type() {
        return TYPE;
    }

    void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(stage);
    }

    static GlassCrack read(FriendlyByteBuf buf) {
        return new GlassCrack(buf.readBlockPos(), buf.readByte());
    }

    static void handle(GlassCrack p, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> com.horrormod.client.GlassCracks.accept(p));
    }
}

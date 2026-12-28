package com.horrormod.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** How badly a piece of glass is cracked; 0 takes the cracks away. */
public record GlassCrack(BlockPos pos, int stage) {
    void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(stage);
    }

    static GlassCrack read(FriendlyByteBuf buf) {
        return new GlassCrack(buf.readBlockPos(), buf.readByte());
    }

    void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.horrormod.client.GlassCracks.accept(this)));
        context.get().setPacketHandled(true);
    }
}

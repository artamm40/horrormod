package com.horrormod.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** What the screen of a trapped player shows. */
public record TrapState(int phase, int seconds, int strikes) {
    public static final int NONE = 0, HIDE = 1, SEEK = 2, GREEN = 3, RED = 4, FIRE = 5, BLINK = 6;

    void write(FriendlyByteBuf buf) {
        buf.writeByte(phase);
        buf.writeShort(seconds);
        buf.writeByte(strikes);
    }

    static TrapState read(FriendlyByteBuf buf) {
        return new TrapState(buf.readByte(), buf.readShort(), buf.readByte());
    }

    void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.horrormod.client.TrapHud.accept(this)));
        context.get().setPacketHandled(true);
    }
}

package com.horrormod.net;

import net.minecraft.network.FriendlyByteBuf;


/** What the screen of a trapped player shows. */
public record TrapState(int phase, int seconds, int strikes) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
    public static final Type<TrapState> TYPE = Net.type("trap");
    public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, TrapState> CODEC =
            net.minecraft.network.codec.StreamCodec.of((buf, p) -> p.write(buf), TrapState::read);

    @Override
    public Type<TrapState> type() {
        return TYPE;
    }

    public static final int NONE = 0, HIDE = 1, SEEK = 2, GREEN = 3, RED = 4, FIRE = 5, BLINK = 6;

    void write(FriendlyByteBuf buf) {
        buf.writeByte(phase);
        buf.writeShort(seconds);
        buf.writeByte(strikes);
    }

    static TrapState read(FriendlyByteBuf buf) {
        return new TrapState(buf.readByte(), buf.readShort(), buf.readByte());
    }

    static void handle(TrapState p, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> com.horrormod.client.TrapHud.accept(p));
    }
}

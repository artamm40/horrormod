package com.horrormod.net;

import com.horrormod.item.FlashlightItem;
import com.horrormod.item.FlashlightMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;


/** Shift and right click on the flashlight in that inventory slot. */
public record OpenFlashlight(int slot) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
    public static final Type<OpenFlashlight> TYPE = Net.type("flashlight");
    public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, OpenFlashlight> CODEC =
            net.minecraft.network.codec.StreamCodec.of((buf, p) -> p.write(buf), OpenFlashlight::read);

    @Override
    public Type<OpenFlashlight> type() {
        return TYPE;
    }

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(slot);
    }

    static OpenFlashlight read(FriendlyByteBuf buf) {
        return new OpenFlashlight(buf.readVarInt());
    }

    static void handle(OpenFlashlight s, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator() || s.slot < 0
                    || s.slot >= player.getInventory().getContainerSize()
                    || !(player.getInventory().getItem(s.slot).getItem() instanceof FlashlightItem)) return;
            player.openMenu(new SimpleMenuProvider(
                    (id, inventory, p) -> new FlashlightMenu(id, inventory, s.slot),
                    Component.translatable("item.horrormod.flashlight")), buf -> buf.writeVarInt(s.slot));
        });
    }
}

package com.horrormod.net;

import com.horrormod.item.FlashlightItem;
import com.horrormod.item.FlashlightMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;

import java.util.function.Supplier;

/** Shift and right click on the flashlight in that inventory slot. */
public record OpenFlashlight(int slot) {
    static void write(OpenFlashlight s, FriendlyByteBuf buf) {
        buf.writeVarInt(s.slot);
    }

    static OpenFlashlight read(FriendlyByteBuf buf) {
        return new OpenFlashlight(buf.readVarInt());
    }

    static void handle(OpenFlashlight s, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> {
            ServerPlayer player = context.get().getSender();
            if (player == null || player.isSpectator() || s.slot < 0
                    || s.slot >= player.getInventory().getContainerSize()
                    || !(player.getInventory().getItem(s.slot).getItem() instanceof FlashlightItem)) return;
            NetworkHooks.openScreen(player, new SimpleMenuProvider(
                    (id, inventory, p) -> new FlashlightMenu(id, inventory, s.slot),
                    com.horrormod.compat.Text.translatable("item.horrormod.flashlight")), buf -> buf.writeVarInt(s.slot));
        });
        context.get().setPacketHandled(true);
    }
}

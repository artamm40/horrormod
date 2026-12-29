package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.item.FlashlightItem;
import com.horrormod.net.Net;
import com.horrormod.net.OpenFlashlight;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Shift and right click on the flashlight in the inventory. */
@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class FlashlightOpen {
    @SubscribeEvent
    public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != 1 || !Screen.hasShiftDown()) return;
        Slot slot;
        if (event.getScreen() instanceof InventoryScreen screen) slot = screen.getSlotUnderMouse();
        else if (event.getScreen() instanceof CreativeModeInventoryScreen screen) slot = screen.getSlotUnderMouse();
        else return;
        if (slot == null || !(slot.container instanceof Inventory)
                || !(slot.getItem().getItem() instanceof FlashlightItem)) return;
        int index = slot.getContainerSlot();
        // the inventory tab of the creative screen counts its slots like the menu does
        if (event.getScreen() instanceof CreativeModeInventoryScreen creative && creative.getSelectedTab() == net.minecraft.world.item.CreativeModeTab.TAB_INVENTORY.getId()) {
            if (index >= 36 && index < 45) index -= 36;
            else if (index == 45) index = 40;
        }
        event.setCanceled(true);
        Net.toServer(new OpenFlashlight(index));
    }
}

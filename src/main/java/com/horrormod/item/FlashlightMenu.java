package com.horrormod.item;

import com.horrormod.compat.Nbt;

import com.horrormod.HorrorMod;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The battery compartment of the flashlight lying in one slot of the player's inventory. */
public class FlashlightMenu extends AbstractContainerMenu {
    private final Inventory inventory;
    private final int torchSlot;
    private final SimpleContainer batteries = new SimpleContainer(FlashlightItem.CELLS) {
        @Override
        public int getMaxStackSize() {
            return 1;
        }
    };

    public FlashlightMenu(int id, Inventory inventory, int torchSlot) {
        super(HorrorMod.FLASHLIGHT_MENU.get(), id);
        this.inventory = inventory;
        this.torchSlot = torchSlot;
        int[] cells = FlashlightItem.cells(inventory.getItem(torchSlot));
        for (int i = 0; i < FlashlightItem.CELLS; i++) {
            if (cells[i] > 0) batteries.setItem(i, battery(cells[i]));
        }
        batteries.addListener(c -> save());
        for (int i = 0; i < FlashlightItem.CELLS; i++) {
            addSlot(new Slot(batteries, i, 56 + i * 34, 35) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof BatteryItem;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) own(col + row * 9 + 9, 8 + col * 18, 98 + row * 18);
        }
        for (int col = 0; col < 9; col++) own(col, 8 + col * 18, 156);
    }

    private void own(int index, int x, int y) {
        addSlot(new Slot(inventory, index, x, y) {
            @Override
            public boolean mayPickup(Player player) {
                return index != torchSlot; // the open flashlight stays where it is
            }
        });
    }

    private static ItemStack battery(int energy) {
        ItemStack stack = new ItemStack(HorrorMod.BATTERY.get());
        if (energy < BatteryItem.FULL) Nbt.edit(stack, t -> t.putInt("Energy", energy));
        return stack;
    }

    private void save() {
        ItemStack torch = inventory.getItem(torchSlot);
        if (!(torch.getItem() instanceof FlashlightItem)) return;
        int[] cells = new int[FlashlightItem.CELLS];
        for (int i = 0; i < cells.length; i++) {
            ItemStack battery = batteries.getItem(i);
            cells[i] = battery.isEmpty() ? -1 : BatteryItem.energy(battery);
        }
        FlashlightItem.setCells(torch, cells);
    }

    /** 0..1, for the screen. */
    public float charge() {
        return FlashlightItem.charge(inventory.getItem(torchSlot));
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (type == ClickType.SWAP && button == torchSlot) return; // number keys and F
        super.clicked(slot, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), before = stack.copy();
        boolean moved = index < FlashlightItem.CELLS
                ? moveItemStackTo(stack, FlashlightItem.CELLS, slots.size(), true)
                : moveItemStackTo(stack, 0, FlashlightItem.CELLS, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return inventory.getItem(torchSlot).getItem() instanceof FlashlightItem;
    }
}

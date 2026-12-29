package com.horrormod.trap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Nothing goes with them into the other place. Everything they carried is shut in chests somewhere within
 * 300 blocks, and they are told where: in the chat and in a book left by the bed.
 */
final class Stash {
    private static final String TAG = "HorrorStash";

    private Stash() {
    }

    /** Puts the inventory away. If no good spot is found, the things stay with the player. */
    static void take(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) return;
        player.closeContainer(); // whatever hangs on the cursor goes back first
        Inventory inventory = player.getInventory();
        if (inventory.isEmpty()) return;
        ServerLevel level = player.serverLevel().dimension() == Level.OVERWORLD ? player.serverLevel()
                : player.server.overworld();
        BlockPos around = level == player.serverLevel() ? player.blockPosition() : level.getSharedSpawnPos();
        for (int attempt = 0; attempt < 48; attempt++) {
            double angle = player.getRandom().nextDouble() * Math.PI * 2;
            double far = 60 + player.getRandom().nextInt(220);
            BlockPos first = ground(level, around.getX() + (int) (Math.cos(angle) * far),
                    around.getZ() + (int) (Math.sin(angle) * far));
            if (first == null) continue;
            BlockPos second = null;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = first.relative(side);
                if (free(level, next)) {
                    second = next;
                    break;
                }
            }
            if (second == null) continue;
            fill(player, level, first, second);
            return;
        }
    }

    private static BlockPos ground(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4); // brought into being if nobody has been there
        BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        return level.getWorldBorder().isWithinBounds(p) && free(level, p) ? p : null;
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        BlockState at = level.getBlockState(p);
        return p.getY() < level.getMaxBuildHeight() - 2 && at.canBeReplaced() && at.getFluidState().isEmpty()
                && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)
                && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
    }

    private static void fill(ServerPlayer player, ServerLevel level, BlockPos first, BlockPos second) {
        BlockPos[] spots = {first, second};
        ChestBlockEntity[] chests = new ChestBlockEntity[2];
        for (int i = 0; i < 2; i++) {
            level.setBlock(spots[i], Blocks.CHEST.defaultBlockState(), 3);
            if (!(level.getBlockEntity(spots[i]) instanceof ChestBlockEntity chest)) return;
            ItemStack named = new ItemStack(Items.CHEST);
            named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.translatable("stash.horrormod.chest", player.getGameProfile().getName()));
            chest.applyComponentsFromItemStack(named);
            chests[i] = chest;
        }
        Inventory inventory = player.getInventory();
        int put = 0;
        for (int slot = 0; slot < inventory.getContainerSize() && put < 54; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            chests[put / 27].setItem(put % 27, inventory.removeItemNoUpdate(slot));
            put++;
        }
        for (ChestBlockEntity chest : chests) chest.setChanged();
        player.inventoryMenu.broadcastChanges();
        CompoundTag where = new CompoundTag();
        where.putInt("x", first.getX());
        where.putInt("y", first.getY());
        where.putInt("z", first.getZ());
        player.getPersistentData().put(TAG, where);
    }

    /** Once they are home again: the chat line and the book. */
    static void tell(ServerPlayer player, boolean lost) {
        CompoundTag where = player.getPersistentData().getCompound(TAG);
        if (where.isEmpty()) return;
        player.getPersistentData().remove(TAG);
        String spot = "X " + where.getInt("x") + ", Y " + where.getInt("y") + ", Z " + where.getInt("z");
        player.sendSystemMessage(Component.translatable("stash.horrormod.message", spot));

        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.translatable("book.horrormod.stash.title").withStyle(x -> x.withItalic(false)));
        book.set(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT, new net.minecraft.world.item.component.WrittenBookContent(
                net.minecraft.server.network.Filterable.passThrough("Where your things are"), "Forester", 0,
                java.util.List.of(net.minecraft.server.network.Filterable.passThrough(
                        Component.translatable("book.horrormod.stash.page", spot))), true));

        BlockPos bed = player.getRespawnPosition();
        ServerLevel home = player.server.getLevel(player.getRespawnDimension());
        if (bed != null && home != null) {
            home.getChunk(bed.getX() >> 4, bed.getZ() >> 4);
            drop(home, bed, book);
        } else if (lost) { // no bed, and about to die: the book waits where the world begins
            ServerLevel start = player.server.overworld();
            drop(start, start.getSharedSpawnPos(), book);
        } else if (!player.getInventory().add(book)) {
            drop(player.serverLevel(), player.blockPosition(), book);
        }
    }

    private static void drop(ServerLevel level, BlockPos at, ItemStack book) {
        ItemEntity item = new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, book, 0, 0, 0);
        item.setUnlimitedLifetime();
        level.addFreshEntity(item);
    }
}

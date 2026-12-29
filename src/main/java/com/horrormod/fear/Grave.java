package com.horrormod.fear;

import com.horrormod.HorrorMod;
import com.horrormod.ModSounds;
import com.horrormod.entity.MonsterBase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * In the morning there is a grave dug near the bed, with their name on it. Nothing else happens all day.
 * If it is still open when night comes, something has to lie in it.
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class Grave {
    private static final String TAG = "HorrorGrave", AT = "HorrorGraveAt";
    private static final int OPEN = 1, KNOCKING = 2, RISING = 3;

    /** In the morning, from the third day, and no oftener than once in eight days. */
    static boolean offer(ServerPlayer player) {
        ServerLevel level = player.getLevel();
        long now = level.getGameTime();
        CompoundTag kept = kept(player);
        if (Fear.stage(player) < 2 || level.getDayTime() % 24000 > 4000
                || kept.contains(AT) && now - kept.getLong(AT) < 192000) return false;
        return dig(player);
    }

    public static boolean dig(ServerPlayer player) {
        ServerLevel level = player.getLevel();
        if (level.dimension() != Level.OVERWORLD || kept(player).contains(TAG)) return false;
        BlockPos bed = player.getRespawnPosition();
        BlockPos around = bed != null && player.getRespawnDimension() == Level.OVERWORLD
                && bed.closerThan(player.blockPosition(), 64) ? bed : player.blockPosition();
        for (int attempt = 0; attempt < 80; attempt++) {
            double angle = player.getRandom().nextDouble() * Math.PI * 2, far = 5 + player.getRandom().nextInt(9);
            int x = around.getX() + (int) Math.round(Math.cos(angle) * far);
            int z = around.getZ() + (int) Math.round(Math.sin(angle) * far);
            BlockPos head = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
            Direction along = Direction.Plane.HORIZONTAL.getRandomDirection(player.getRandom());
            if (!fits(level, head, along)) continue;
            BlockPos foot = head.relative(along.getOpposite()), post = head.relative(along).above();
            for (BlockPos p : new BlockPos[]{head, foot}) {
                level.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 3); // grass and flowers
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 3);
            }
            level.setBlock(post, Blocks.DARK_OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION,
                    (int) (along.getOpposite().toYRot() / 22.5F) & 15), 3);
            write(level, post, com.horrormod.compat.Text.translatable("sign.horrormod.here"), com.horrormod.compat.Text.literal(player.getGameProfile().getName()),
                    com.horrormod.compat.Text.translatable("sign.horrormod.day", level.getDayTime() / 24000 + 1), com.horrormod.compat.Text.empty());
            CompoundTag grave = new CompoundTag();
            grave.putLong("head", head.asLong());
            grave.putLong("foot", foot.asLong());
            grave.putLong("post", post.asLong());
            grave.putInt("state", OPEN);
            kept(player).put(TAG, grave);
            kept(player).putLong(AT, level.getGameTime());
            return true;
        }
        return false;
    }

    /** Only plain earth is ever dug: nothing anybody built, and no water beside it. */
    private static boolean fits(ServerLevel level, BlockPos head, Direction along) {
        BlockPos foot = head.relative(along.getOpposite());
        for (BlockPos p : new BlockPos[]{head, foot}) {
            if (!earth(level, p) || !earth(level, p.below())) return false;
            BlockState over = level.getBlockState(p.above());
            if (!over.getMaterial().isReplaceable() || !over.getFluidState().isEmpty()) return false;
            if (level.getBlockState(p.below(2)).getCollisionShape(level, p.below(2)).isEmpty()) return false;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (!level.getFluidState(p.relative(side)).isEmpty()
                        || !level.getFluidState(p.below().relative(side)).isEmpty()) return false;
            }
        }
        BlockPos post = head.relative(along).above();
        return level.getBlockState(post).getMaterial().isReplaceable() && level.getFluidState(post).isEmpty()
                && level.getBlockState(post.below()).isFaceSturdy(level, post.below(), Direction.UP);
    }

    private static boolean earth(ServerLevel level, BlockPos p) {
        BlockState state = level.getBlockState(p);
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL);
    }

    private static boolean filled(ServerLevel level, BlockPos p) {
        for (BlockPos q : new BlockPos[]{p, p.below()}) {
            if (level.getBlockState(q).getCollisionShape(level, q).isEmpty()) return false;
        }
        return true;
    }

    private static void write(ServerLevel level, BlockPos post, Component... lines) {
        if (!(level.getBlockEntity(post) instanceof SignBlockEntity sign)) return;
        for (int i = 0; i < 4; i++) sign.setMessage(i, lines[i]);
        sign.setChanged();
        level.sendBlockUpdated(post, sign.getBlockState(), sign.getBlockState(), 3);
    }

    @SubscribeEvent
    public static void graveTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 10 != 0 || !player.isAlive() || player.isSpectator()) return;
        CompoundTag kept = kept(player);
        if (!kept.contains(TAG)) return;
        CompoundTag grave = kept.getCompound(TAG);
        ServerLevel level = player.getLevel();
        BlockPos head = BlockPos.of(grave.getLong("head")), foot = BlockPos.of(grave.getLong("foot"));
        BlockPos post = BlockPos.of(grave.getLong("post"));
        if (level.dimension() != Level.OVERWORLD || !head.closerThan(player.blockPosition(), 80)) return; // it waits
        int state = grave.getInt("state");
        if (state == OPEN) {
            long time = level.getDayTime() % 24000;
            boolean night = time >= 13500 && time < 23000;
            if (!night && !player.isSleeping()) return;
            if (MonsterBase.all(player.server).stream().anyMatch(MonsterBase::busy)) return;
            boolean shut = filled(level, head) && filled(level, foot);
            if (player.isSleeping()) {
                if (shut) return; // sleep in peace; the answer comes the next night
                player.stopSleepInBed(true, true);
            }
            grave.putInt("state", shut ? KNOCKING : RISING);
            grave.putInt("step", 0);
            return;
        }
        int step = grave.getInt("step") + 1; // one step is half a second
        grave.putInt("step", step);
        if (state == KNOCKING) {
            if (step == 4 || step == 7 || step == 10) { // from under the earth
                level.playSound(null, head.below(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE,
                        2.5F, 0.5F);
            }
            if (step == 20) {
                Direction out = Direction.fromNormal(head.getX() - foot.getX(), 0, head.getZ() - foot.getZ());
                write(level, post, com.horrormod.compat.Text.translatable("sign.horrormod.not_today"), com.horrormod.compat.Text.literal(player.getGameProfile().getName()), com.horrormod.compat.Text.empty(), com.horrormod.compat.Text.empty());
                for (int i = 2; i < 9; i++) { // something walks away from it
                    BlockPos at = foot.relative(out.getOpposite(), i).above();
                    BlockState print = HorrorMod.HOOFPRINT.get().defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, out.getOpposite());
                    if (level.getBlockState(at).getMaterial().isReplaceable() && print.canSurvive(level, at)) {
                        level.setBlock(at, print, 3);
                    }
                }
                gift(level, post);
                kept.remove(TAG);
            }
        } else if (step == 2) {
            level.playSound(null, head, ModSounds.BONES.get(), SoundSource.HOSTILE, 2.0F, 0.6F);
            write(level, post, com.horrormod.compat.Text.translatable("sign.horrormod.here"), com.horrormod.compat.Text.literal(player.getGameProfile().getName()), com.horrormod.compat.Text.translatable("sign.horrormod.tonight"), com.horrormod.compat.Text.empty());
        } else if (step == 6) {
            MonsterBase.all(player.server).forEach(MonsterBase::discard);
            MonsterBase deer = HorrorMod.HOUND.get().create(level);
            deer.moveTo(head.getX() + 0.5, head.getY() - 1, head.getZ() + 0.5, player.getYRot() + 180, 0);
            deer.setNoAi(true);
            deer.play("appear", 0);
            level.addFreshEntity(deer);
            level.playSound(null, head, ModSounds.ROAR.get(), SoundSource.HOSTILE, 3.0F, 0.8F);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                    net.minecraft.core.particles.ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()),
                    head.getX() + 0.5, head.getY() + 1, head.getZ() + 0.5, 90, 0.6, 0.3, 0.6, 0.15);
            grave.putUUID("deer", deer.getUUID());
        } else if (step >= 14) {
            if (grave.hasUUID("deer") && level.getEntity(grave.getUUID("deer")) instanceof MonsterBase deer) {
                deer.setPos(head.getX() + 0.5, head.getY() + 1, head.getZ() + 0.5);
                deer.setNoAi(false);
                deer.play("", 0);
                if (!player.isCreative()) deer.startHunt(player);
                else deer.shatter();
            }
            kept.remove(TAG);
        }
    }

    private static void gift(ServerLevel level, BlockPos post) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "From the ground");
        tag.putString("author", "Forester");
        book.setHoverName(com.horrormod.compat.Text.translatable("book.horrormod.grave.title").withStyle(x -> x.withItalic(false)));
        ListTag pages = new ListTag();
        pages.add(StringTag.valueOf(Component.Serializer.toJson(com.horrormod.compat.Text.translatable("book.horrormod.grave.1"))));
        tag.put("pages", pages);
        for (ItemStack stack : new ItemStack[]{new ItemStack(HorrorMod.AMULET.get()), book}) {
            ItemEntity item = new ItemEntity(level, post.getX() + 0.5, post.getY() + 0.5, post.getZ() + 0.5, stack,
                    0, 0.1, 0);
            item.setUnlimitedLifetime();
            level.addFreshEntity(item);
        }
    }

    private static CompoundTag kept(Player p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }
}

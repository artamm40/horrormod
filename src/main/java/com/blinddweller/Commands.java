package com.blinddweller;

import com.blinddweller.Blocks192;
import com.blinddweller.entity.Dweller;
import com.blinddweller.mine.Mine;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** /dweller spawn and /dweller remove. There is only ever one in the world. */
@Mod.EventBusSubscriber(modid = BlindDweller.ID)
public final class Commands {

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("dweller").requires(s -> s.hasPermission(2))
                .then(net.minecraft.commands.Commands.literal("spawn").executes(Commands::spawn))
                .then(events())
                .then(structures())
                .then(net.minecraft.commands.Commands.literal("leave").executes(c -> {
                    int n = 0;
                    for (ServerLevel level : c.getSource().getServer().getAllLevels()) {
                        for (Entity e : level.getAllEntities()) {
                            if (e instanceof Dweller d) {
                                d.leave();
                                n++;
                            }
                        }
                    }
                    int gone = n;
                    c.getSource().sendSuccess(new net.minecraft.network.chat.TranslatableComponent("blinddweller.cmd.leaving", gone), false);
                    return n;
                }))
                .then(net.minecraft.commands.Commands.literal("remove").executes(c -> {
                    int n = remove(c.getSource());
                    c.getSource().sendSuccess(new net.minecraft.network.chat.TranslatableComponent("blinddweller.cmd.removed", n), false);
                    return n;
                })));
    }

    /** /dweller structure name: builds one of the cave places a few blocks ahead. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> structures() {
        var structure = net.minecraft.commands.Commands.literal("structure");
        for (String kind : com.blinddweller.world.Ruins.KINDS) {
            structure.then(net.minecraft.commands.Commands.literal(kind).executes(c -> {
                var p = c.getSource().getPlayerOrException();
                var at = p.blockPosition().relative(p.getDirection(), 7);
                com.blinddweller.world.Ruins.build(p.getLevel(), at, kind, p.getRandom());
                return 1;
            }));
        }
        structure.then(net.minecraft.commands.Commands.literal("find").executes(c -> find(c.getSource())));
        return structure;
    }

    /** Where the nearest unopened chest of the cave places is, among the chunks that are loaded. */
    private static int find(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = source.getPlayerOrException();
        var level = p.getLevel();
        net.minecraft.core.BlockPos best = null;
        var here = p.chunkPosition();
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                var chunk = level.getChunkSource().getChunkNow(here.x + x, here.z + z);
                if (chunk == null) continue;
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    if (entry.getValue() instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest
                            && chest.saveWithoutMetadata().getString("LootTable").startsWith(BlindDweller.ID + ":")
                            && (best == null || entry.getKey().distSqr(p.blockPosition()) < best.distSqr(p.blockPosition()))) {
                        best = entry.getKey().immutable();
                    }
                }
            }
        }
        if (best == null) {
            source.sendFailure(new net.minecraft.network.chat.TranslatableComponent("blinddweller.cmd.no_ruin"));
            return 0;
        }
        var at = best;
        source.sendSuccess(new net.minecraft.network.chat.TranslatableComponent("blinddweller.cmd.ruin", at.getX(), at.getY(), at.getZ()), false);
        return 1;
    }

    /** /dweller event name: each sign of it, and its arrival, on demand. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> events() {
        var event = net.minecraft.commands.Commands.literal("event");
        for (String name : Mine.EVENTS) {
            event.then(net.minecraft.commands.Commands.literal(name).executes(c -> {
                boolean done = Mine.play(c.getSource().getPlayerOrException(), name);
                if (done) c.getSource().sendSuccess(new net.minecraft.network.chat.TranslatableComponent("blinddweller.cmd.event", name), false);
                else c.getSource().sendFailure(new net.minecraft.network.chat.TranslatableComponent("blinddweller.cmd.event_fail"));
                return done ? 1 : 0;
            }));
        }
        return event;
    }

    private static int remove(CommandSourceStack source) {
        List<Entity> old = new ArrayList<>();
        for (ServerLevel level : source.getServer().getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof Dweller) old.add(e);
            }
        }
        old.forEach(Entity::discard);
        return old.size();
    }

    private static int spawn(CommandContext<CommandSourceStack> c) {
        CommandSourceStack source = c.getSource();
        ServerLevel level = source.getLevel();
        Vec3 from = source.getPosition();
        float yaw = source.getRotation().y * ((float) Math.PI / 180F);
        remove(source);
        // a free spot ahead, as far as there is room for it
        for (int away = 12; away >= 3; away--) {
            for (int up = 3; up >= -6; up--) {
                BlockPos p = Blocks192.at(from.x - Math.sin(yaw) * away, from.y + up, from.z + Math.cos(yaw) * away);
                Vec3 at = Vec3.atBottomCenterOf(p);
                if (level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()
                        || !level.noCollision(BlindDweller.DWELLER.get().getDimensions().makeBoundingBox(at))) continue;
                Dweller d = BlindDweller.DWELLER.get().create(level);
                d.moveTo(at.x, at.y, at.z, source.getRotation().y + 180, 0);
                level.addFreshEntity(d);
                source.sendSuccess(new net.minecraft.network.chat.TranslatableComponent("blinddweller.cmd.spawned"), false);
                return 1;
            }
        }
        source.sendFailure(new net.minecraft.network.chat.TranslatableComponent("blinddweller.cmd.no_room"));
        return 0;
    }
}

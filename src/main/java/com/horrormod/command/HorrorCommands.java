package com.horrormod.command;

import com.horrormod.fear.Mines;
import com.horrormod.HorrorMod;
import com.horrormod.entity.MonsterBase;
import com.horrormod.fear.Events;
import com.horrormod.fear.Fear;
import com.horrormod.fear.Signs;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.Tags;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.List;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * /horror spawn hound           - spawn one with AI disabled (to look at it)
 * /horror window                - a face in the window (stand indoors)
 * /horror lure                  - bones clack somewhere in the trees
 * /horror sign                  - scar a tree in front of you
 * /horror stage [0-5]           - show or set how far the horror has gone
 * /horror stalk                  - sneak up on you from behind
 * /horror blood, /horror marks   - a blood trail; claw marks on a wall behind you
 * /horror silence                - every sound dies
 * /horror roof                   - steps on the roof (be indoors)
 * /horror lights                 - the torches go out one by one
 * /horror knock | slam | eyes | dark | panic | face - further scenes
 * /horror watch | steps | branches | fog | claw | nightmare | scratch | glass
 * /horror circle                 - calls close in from all sides, then it charges
 * /horror anim NAME             - play an animation on the nearest monster
 * /horror ai                    - turn AI back on for the nearest monster
 * /horror peek hound            - peek from behind a tree in front of you
 */
@Mod.EventBusSubscriber(modid = HorrorMod.ID)
public class HorrorCommands {
    private static final String[] ANIMS = {"idle", "walk", "run", "swim", "attack", "death", "stalk", "howl", "sniff", "peek_out_right", "peek_idle_right", "peek_hide_right",
            "peek_out_left", "peek_idle_left", "peek_hide_left", "window", "window_break", "window_climb", "break", "crawl", "climb", "sit", "windup", "dash", "pounce"};

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("horror").requires(s -> s.hasPermission(2))
                .then(kinds("spawn", false))
                .then(kinds("peek", true))
                .then(literal("stalk").executes(c -> stalk(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Позади тебя нет свободного места")))
                .then(literal("window").executes(c -> window(c.getSource().getPlayerOrException(), true)
                        ? 1 : fail(c.getSource(), "Нужно быть в доме с окном, за которым есть свободное место")))
                .then(literal("lure").executes(c -> Events.lure(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Оленёнок уже плачет неподалёку")))
                .then(literal("circle").executes(c -> com.horrormod.fear.Circle.start(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Они уже кружат вокруг тебя")))
                .then(literal("silence").executes(c -> com.horrormod.fear.Scares.silence(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт")))
                .then(literal("roof").executes(c -> com.horrormod.fear.Scares.roof(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нужно быть под крышей, и чтобы не шёл другой ивент")))
                .then(literal("lights").executes(c -> com.horrormod.fear.Scares.lights(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Рядом нет горящих факелов, поставленных после обновления")))
                .then(literal("knock").executes(c -> com.horrormod.fear.Scares.knock(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нужно быть под крышей рядом с закрытой дверью, и чтобы не шёл другой ивент")))
                .then(literal("slam").executes(c -> com.horrormod.fear.Scares.slam(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Рядом нет дверей, или идёт другой ивент")))
                .then(literal("eyes").executes(c -> com.horrormod.fear.Scares.eyes(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("dark").executes(c -> com.horrormod.fear.Scares.dark(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("panic").executes(c -> com.horrormod.fear.Scares.panic(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("grave").executes(c -> com.horrormod.fear.Grave.dig(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нужна открытая земля рядом, и чтобы прошлая могила уже сыграла")))
                .then(literal("procession").executes(c -> com.horrormod.fear.Procession.start(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нужно быть под открытым небом, и чтобы не шёл другой ивент")))
                .then(literal("changeling").executes(c -> com.horrormod.fear.Changeling.start(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нужны хотя бы двое рядом, и чтобы это уже не шло")))
                .then(literal("face").executes(c -> com.horrormod.fear.Scares.face(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("steps").executes(c -> com.horrormod.fear.Scares.steps(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("branches").executes(c -> com.horrormod.fear.Scares.branches(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("fog").executes(c -> com.horrormod.fear.Scares.fog(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("claw").executes(c -> com.horrormod.fear.Scares.claw(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("nightmare").executes(c -> com.horrormod.fear.Scares.nightmare(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Идёт другой ивент")))
                .then(literal("scratch").executes(c -> com.horrormod.fear.Scares.scratch(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нужно быть под крышей, и чтобы не шёл другой ивент")))
                .then(literal("glass").executes(c -> com.horrormod.fear.Scares.glass(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Рядом нет стекла, или идёт другой ивент")))
                .then(literal("watch").executes(c -> watch(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Негде показаться вдали (20-38 блоков), или Вендиго занят")))
                .then(literal("cross").executes(c -> cross(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Негде пройти вдали, или Вендиго занят")))
                .then(literal("fright").executes(c -> fright(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нет места, или Вендиго занят")))
                .then(literal("sleep").executes(c -> com.horrormod.fear.Nights.visit(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Негде ему сесть, или он занят")))
                .then(literal("ceiling").executes(c -> com.horrormod.fear.Mines.ceiling(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нужна пещера повыше (потолок в 3+ блоках над полом)")))
                .then(literal("tunnel").executes(c -> com.horrormod.fear.Mines.dig(c.getSource().getPlayerOrException(), true)
                        ? 1 : fail(c.getSource(), "Перед тобой нет каменной стены, за которой есть пустота (4-18 блоков)")))
                .then(literal("memory").executes(c -> {
                    String text = com.horrormod.fear.Learn.describe(c.getSource().getPlayerOrException());
                    c.getSource().sendSuccess(() -> Component.literal(text), false);
                    return 1;
                }).then(literal("clear").executes(c -> {
                    com.horrormod.fear.Learn.forget(c.getSource().getPlayerOrException());
                    return 1;
                })))
                .then(literal("trap")
                        .executes(c -> trap(c, c.getSource().getPlayerOrException().getRandom().nextInt(3)))
                        .then(literal("changeling").executes(c -> com.horrormod.fear.Changeling.start(c.getSource().getPlayerOrException())
                                ? 1 : fail(c.getSource(), "Нужны хотя бы двое рядом, и чтобы это уже не шло")))
                        .then(literal("hide").executes(c -> trap(c, com.horrormod.trap.Trap.HIDE_GAME)))
                        .then(literal("light").executes(c -> trap(c, com.horrormod.trap.Trap.LIGHT_GAME)))
                        .then(literal("fire").executes(c -> trap(c, com.horrormod.trap.Trap.FIRE_GAME)))
                        .then(literal("exit").executes(c -> {
                            com.horrormod.trap.Trap.finish(c.getSource().getPlayerOrException(), null);
                            return 1;
                        })))
                .then(literal("tracks").executes(c -> com.horrormod.fear.Scares.tracks(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Вокруг негде оставить следы")))
                .then(literal("blood").executes(c -> com.horrormod.fear.Scares.blood(c.getSource().getPlayerOrException()) ? 1 : 0))
                .then(literal("marks").executes(c -> com.horrormod.fear.Scares.marks(c.getSource().getPlayerOrException()) ? 1 : 0))
                .then(literal("shadow").executes(c -> shadow(c.getSource().getPlayerOrException()) ? 1 : 0))
                .then(literal("mimic").executes(c -> com.horrormod.fear.Scares.mimic(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт")))
                .then(literal("stare").executes(c -> com.horrormod.fear.Scares.stare(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Рядом нужно хотя бы два животных, и чтобы не шёл другой ивент")))
                .then(literal("dash").executes(c -> com.horrormod.fear.Scares.dash(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нет места, чтобы он пробежал, или идёт другой ивент")))
                .then(literal("knocks").executes(c -> com.horrormod.fear.Scares.knocks(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт")))
                .then(literal("blackout").executes(c -> com.horrormod.fear.Scares.blackout(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт")))
                .then(literal("flash").executes(c -> com.horrormod.fear.Scares.flash(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нужно быть под открытым небом и рядом должно быть место")))
                .then(literal("orbit").executes(c -> com.horrormod.fear.Scares.orbit(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нет места, или идёт другой ивент")))
                .then(literal("scream").executes(c -> com.horrormod.fear.Scares.scream(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт")))
                .then(literal("haze").executes(c -> com.horrormod.fear.Scares.haze(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт, или нет места")))
                .then(literal("visions").executes(c -> com.horrormod.fear.Scares.visions(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт, или нет места")))
                .then(literal("call").executes(c -> com.horrormod.fear.Scares.call(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт, или нет места")))
                .then(literal("heart").executes(c -> com.horrormod.fear.Scares.heartbeat(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт, или нет места")))
                .then(literal("freeze").executes(c -> com.horrormod.fear.Scares.freeze(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Другой ивент ещё идёт, или нет места")))
                .then(literal("doors").executes(c -> com.horrormod.fear.Scares.doors(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Рядом нет закрытых дверей")))
                .then(literal("hunt").executes(c -> charge(c.getSource().getPlayerOrException())
                        ? 1 : fail(c.getSource(), "Нет места, или Вендиго занят")))
                .then(literal("say").then(net.minecraft.commands.Commands.argument("words",
                                com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                        .executes(c -> com.horrormod.fear.Whispers.test(c.getSource().getPlayerOrException(),
                                com.mojang.brigadier.arguments.StringArgumentType.getString(c, "words"))
                                ? 1 : fail(c.getSource(), "Ему нечего ответить или некуда поставить табличку"))))
                .then(literal("sign").executes(c -> Signs.place(c.getSource().getPlayerOrException(), true)
                        ? 1 : fail(c.getSource(), "Перед тобой нет подходящего дерева")))
                .then(literal("stage")
                        .executes(c -> {
                            int stage = Fear.stage(c.getSource().getPlayerOrException());
                            c.getSource().sendSuccess(() -> Component.literal("Стадия страха: " + stage), false);
                            return 1;
                        })
                        .then(argument("n", IntegerArgumentType.integer(0, Fear.MAX)).executes(c -> {
                            Fear.set(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "n"));
                            return 1;
                        })))
                .then(literal("anim").then(argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(ANIMS, b))
                        .executes(c -> {
                            MonsterBase m = nearest(c.getSource().getPlayerOrException());
                            if (m == null) return fail(c.getSource(), "Рядом нет монстра");
                            m.play(StringArgumentType.getString(c, "name"), 200);
                            return 1;
                        })))
                .then(literal("ai").executes(c -> {
                    MonsterBase m = nearest(c.getSource().getPlayerOrException());
                    if (m == null) return fail(c.getSource(), "Рядом нет монстра");
                    m.setNoAi(false);
                    m.play("", 0);
                    return 1;
                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> kinds(String name, boolean peek) {
        LiteralArgumentBuilder<CommandSourceStack> root = literal(name);
        for (String kind : new String[]{"hound"}) {
            root.then(literal(kind).executes(c -> {
                ServerPlayer player = c.getSource().getPlayerOrException();
                EntityType<MonsterBase> type = HorrorMod.HOUND.get();
                if (peek) {
                    return peek(player, type) ? 1 : fail(c.getSource(), "Перед тобой нет подходящего дерева (8-28 блоков)");
                }
                Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
                Vec3 pos = player.position().add(look.scale(5));
                MonsterBase.all(player.getServer()).forEach(MonsterBase::discard); // the command moves it
                place(player, type, pos, look.scale(-1)).setNoAi(true);
                return 1;
            }));
        }
        return root;
    }

    private static int trap(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, int game)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return com.horrormod.trap.Trap.start(c.getSource().getPlayerOrException(), game)
                ? 1 : fail(c.getSource(), "Сейчас нельзя: игра уже идёт, Вендиго занят или мир не перезагружен");
    }

    private static int fail(CommandSourceStack source, String text) {
        source.sendFailure(Component.literal(text));
        return 0;
    }

    public static MonsterBase nearest(ServerPlayer player) {
        List<MonsterBase> list = player.level().getEntitiesOfClass(MonsterBase.class, player.getBoundingBox().inflate(32));
        return list.stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
    }

    /** Brings the one wendigo here, or returns null while it is busy elsewhere. */
    private static MonsterBase place(ServerPlayer player, EntityType<MonsterBase> type, Vec3 pos, Vec3 facing) {
        ServerLevel level = player.serverLevel();
        List<MonsterBase> existing = MonsterBase.all(level.getServer());
        if (player.isInWater() || existing.stream().anyMatch(MonsterBase::busy)) return null;
        existing.forEach(MonsterBase::discard);
        MonsterBase m = type.create(level);
        float yaw = (float) Math.toDegrees(Math.atan2(-facing.x, facing.z));
        m.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        m.setYBodyRot(yaw);
        m.setYHeadRot(yaw);
        level.addFreshEntity(m);
        return m;
    }

    /** Puts it off to one side ahead of the player and sends it running to the other side. */
    public static MonsterBase runner(ServerPlayer player, com.horrormod.fear.Scares.Scene scene) {
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-look.z, 0, look.x).scale(player.getRandom().nextBoolean() ? 1 : -1);
        for (int distance = 16; distance >= 8; distance -= 2) {
            Vec3 ahead = player.position().add(look.scale(distance));
            Vec3 from = ground(level, type, ahead.add(side.scale(9)), player.getY());
            Vec3 to = ground(level, type, ahead.subtract(side.scale(9)), player.getY());
            if (from == null || to == null) continue;
            MonsterBase m = place(player, type, from, to.subtract(from).normalize());
            if (m == null) return null;
            m.startScript();
            if (!m.getNavigation().moveTo(to.x, to.y, to.z, 1.5)) {
                m.discard();
                continue;
            }
            scene.deer = m;
            return m;
        }
        return null;
    }

    private static Vec3 ground(ServerLevel level, EntityType<MonsterBase> type, Vec3 at, double y) {
        for (int dy = 4; dy >= -4; dy--) {
            BlockPos p = BlockPos.containing(at.x, y + dy, at.z);
            if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)) continue;
            Vec3 spot = Vec3.atBottomCenterOf(p);
            if (level.noCollision(type.getDimensions().makeBoundingBox(spot))) return spot;
        }
        return null;
    }

    /** It simply stands a few steps away, where the player can see it. Null if there is no room. */
    public static MonsterBase stand(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        for (int i = 0; i < 60; i++) {
            double a = player.getRandom().nextDouble() * Math.PI * 2, r = 4 + player.getRandom().nextDouble() * 5;
            BlockPos p = BlockPos.containing(player.getX() + Math.cos(a) * r, player.getY() + 0.5,
                    player.getZ() + Math.sin(a) * r);
            Vec3 spot = Vec3.atBottomCenterOf(p);
            if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)) continue;
            if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) continue;
            if (level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(), spot.add(0, 1.6, 0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                    player)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            MonsterBase m = place(player, type, spot, player.position().subtract(spot).normalize());
            if (m == null) return null;
            m.startScript();
            m.setNoAi(true);
            m.expireIn(700); // whatever happens to the scene, it does not stay
            return m;
        }
        return null;
    }

    /** Finds a tree trunk in front of the player and puts the monster behind it. */
    public static boolean peek(ServerPlayer player, EntityType<MonsterBase> type) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        // distance from the trunk centre, matched to the length of the model
        double behind = 1.0;
        BlockPos origin = player.blockPosition();
        Vec3 best = null;
        Vec3 bestFacing = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-28, -4, -28), origin.offset(28, 4, 28))) {
            if (!level.getBlockState(p).is(BlockTags.LOGS) || level.getBlockState(p.below()).is(BlockTags.LOGS)) continue;
            if (!level.getBlockState(p.above()).is(BlockTags.LOGS) || !level.getBlockState(p.above(2)).is(BlockTags.LOGS)) continue;
            Vec3 trunk = Vec3.atBottomCenterOf(p);
            Vec3 to = trunk.subtract(player.position()).multiply(1, 0, 1);
            double dist = to.length();
            if (dist < 8 || dist > 28) continue;
            Vec3 dir = to.normalize();
            if (dir.dot(look) < 0.8) continue;
            Vec3 spot = trunk.add(dir.scale(behind));
            BlockPos s = BlockPos.containing(spot);
            if (!level.getBlockState(s.below()).isSolidRender(level, s.below())) continue;
            if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) continue;
            double score = dist * (2 - dir.dot(look));
            if (score < bestScore) {
                bestScore = score;
                best = spot;
                bestFacing = dir.scale(-1);
            }
        }
        if (best == null) return false;
        MonsterBase m = place(player, type, best, bestFacing);
        if (m == null) return false;
        m.startPeek(player, level.random.nextBoolean() ? "right" : "left");
        return true;
    }

    /** Puts the deer about 14 blocks behind the player and starts the sneak attack. */
    public static boolean stalk(ServerPlayer player) {
        return stalk(player, 14);
    }

    public static boolean stalk(ServerPlayer player, int distance) {
        if (Mines.underground(player)) return tunnel(player);
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        Vec3 back = Vec3.directionFromRotation(0, player.getYRot()).scale(-1);
        for (float turn : new float[]{0, 20, -20, 40, -40}) {
            Vec3 dir = back.yRot((float) Math.toRadians(turn));
            Vec3 flat = player.position().add(dir.scale(distance));
            for (int dy = 5; dy >= -6; dy--) {
                BlockPos s = BlockPos.containing(flat.x, player.getY() + dy, flat.z);
                Vec3 spot = Vec3.atBottomCenterOf(s);
                if (!level.getBlockState(s.below()).isSolidRender(level, s.below())) continue;
                if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) continue;
                MonsterBase m = place(player, type, spot, dir.scale(-1));
                if (m == null) return false;
                m.startStalk(player);
                return true;
            }
        }
        return false;
    }

    /** It trails the player from far behind. */
    public static boolean shadow(ServerPlayer player) {
        if (Mines.underground(player)) return tunnel(player);
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        Vec3 back = Vec3.directionFromRotation(0, player.getYRot()).scale(-1);
        for (float turn : new float[]{0, 30, -30, 60, -60, 90, -90}) {
            Vec3 dir = back.yRot((float) Math.toRadians(turn));
            Vec3 flat = player.position().add(dir.scale(20));
            for (int dy = 5; dy >= -6; dy--) {
                BlockPos s = BlockPos.containing(flat.x, player.getY() + dy, flat.z);
                Vec3 spot = Vec3.atBottomCenterOf(s);
                if (!level.getBlockState(s.below()).isSolidRender(level, s.below())) continue;
                if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) continue;
                MonsterBase m = place(player, type, spot, dir.scale(-1));
                if (m == null) return false;
                m.startShadow(player);
                return true;
            }
        }
        return false;
    }

    /** It bursts out from behind or from a side and runs straight at the player. */
    public static boolean charge(ServerPlayer player) {
        return charge(player, player.getRandom().nextBoolean() ? 90 : -90);
    }

    public static boolean charge(ServerPlayer player, float first) {
        if (Mines.underground(player)) return tunnel(player);
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        Vec3 back = Vec3.directionFromRotation(0, player.getYRot()).scale(-1);
        for (float turn : new float[]{first, -first, 45, -45, 0, 135, -135, 180}) {
            Vec3 dir = back.yRot((float) Math.toRadians(turn));
            Vec3 flat = player.position().add(dir.scale(16));
            for (int dy = 5; dy >= -6; dy--) {
                BlockPos s = BlockPos.containing(flat.x, player.getY() + dy, flat.z);
                Vec3 spot = Vec3.atBottomCenterOf(s);
                if (!level.getBlockState(s.below()).isSolidRender(level, s.below())) continue;
                if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) continue;
                MonsterBase m = place(player, type, spot, dir.scale(-1));
                if (m == null) return false;
                m.startHunt(player);
                return true;
            }
        }
        return false;
    }

    /** Walled up in a pocket of rock some way off, it digs towards the player. */
    private static boolean tunnel(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level, player)) return false;
        int tried = 0;
        for (int i = 0; i < 400 && tried < 3; i++) {
            double a = player.getRandom().nextDouble() * Math.PI * 2, r = 7 + player.getRandom().nextDouble() * 7;
            BlockPos p = BlockPos.containing(player.getX() + Math.cos(a) * r, player.getY() + 0.2,
                    player.getZ() + Math.sin(a) * r);
            if (!level.hasChunkAt(p) || !rock(level, p)) continue;
            boolean closed = true; // nothing to be seen of it until it breaks through
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                closed &= level.getBlockState(p.relative(side)).isSolidRender(level, p.relative(side));
            }
            if (!closed) continue;
            tried++;
            Vec3 spot = Vec3.atBottomCenterOf(p);
            MonsterBase m = place(player, HorrorMod.HOUND.get(), spot,
                    player.position().subtract(spot).multiply(1, 0, 1).normalize());
            if (m == null) return false;
            net.minecraft.world.level.block.state.BlockState was = level.getBlockState(p);
            level.setBlock(p, net.minecraft.world.level.block.Blocks.CAVE_AIR.defaultBlockState(), 3);
            if (m.startTunnel(player)) return true;
            level.setBlock(p, was, 3);
            m.discard();
        }
        return false;
    }

    private static boolean rock(ServerLevel level, BlockPos p) {
        return com.horrormod.entity.Activity.natural(level.getBlockState(p)) && level.getBlockState(p).isSolidRender(level, p);
    }

    /** For events: hunts for real only after a couple of nights, before that it just terrifies. */
    public static boolean strike(ServerPlayer player) {
        return Fear.stage(player) >= 3 ? charge(player) : fright(player);
    }

    /** A step or two in front of the player, screaming, and gone. */
    public static boolean fright(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        for (double d = 3; d >= 1.5; d -= 0.5) {
            Vec3 spot = player.position().add(look.scale(d));
            if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) continue;
            MonsterBase m = place(player, type, spot, look.scale(-1));
            if (m == null) return false;
            m.startFright(player);
            return true;
        }
        MonsterBase m = stand(player);
        if (m == null) return false;
        m.startFright(player);
        return true;
    }

    public static boolean ceiling(ServerPlayer player, BlockPos under) {
        Vec3 spot = new Vec3(under.getX() + 0.5, under.getY() + 0.19, under.getZ() + 0.5);
        MonsterBase m = place(player, HorrorMod.HOUND.get(), spot, player.position().subtract(spot).multiply(1, 0, 1).normalize());
        if (m == null) return false;
        m.startCeiling(player);
        return true;
    }

    /** It comes for the player, and instead of biting takes them away. */
    /** It stands a long way off, in plain sight, and stares. */
    public static boolean watch(ServerPlayer player) {
        return omen(player, false);
    }

    /** It walks slowly past, far away. */
    public static boolean cross(ServerPlayer player) {
        return omen(player, true);
    }

    /** A far spot the player can see, mostly somewhere in front of them. */
    private static boolean omen(ServerPlayer player, boolean walking) {
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        for (int i = 0; i < 90; i++) {
            double spread = i < 70 ? 60 : 180;
            Vec3 dir = look.yRot((float) Math.toRadians((player.getRandom().nextDouble() * 2 - 1) * spread));
            double distance = 20 + player.getRandom().nextDouble() * 18;
            Vec3 flat = player.position().add(dir.scale(distance));
            if (!level.hasChunk((int) Math.floor(flat.x) >> 4, (int) Math.floor(flat.z) >> 4)) continue;
            Vec3 spot = ground(level, type, flat, player.getY() + 3);
            if (spot == null) spot = ground(level, type, flat, player.getY() - 4);
            if (spot == null || !level.getFluidState(BlockPos.containing(spot).below()).isEmpty()) continue;
            if (level.clip(new ClipContext(player.getEyePosition(), spot.add(0, 1.9, 0), ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            Vec3 walkTo = null;
            if (walking) {
                Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(player.getRandom().nextBoolean() ? 12 : -12);
                walkTo = ground(level, type, spot.add(side), spot.y);
                if (walkTo == null) continue;
            }
            Vec3 facing = (walking ? walkTo.subtract(spot) : player.position().subtract(spot)).multiply(1, 0, 1).normalize();
            MonsterBase m = place(player, type, spot, facing);
            if (m == null) return false;
            m.startWatch(player, walkTo);
            return true;
        }
        return false;
    }

    /** One that starts hunting from a given spot, if there is room for it. */
    public static boolean hunter(ServerPlayer player, Vec3 spot) {
        if (Mines.underground(player)) return tunnel(player);
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) return false;
        MonsterBase m = place(player, type, spot, player.position().subtract(spot).multiply(1, 0, 1).normalize());
        if (m == null) return false;
        m.startHunt(player);
        return true;
    }

    /** Right in front of the player's face. */
    public static boolean face(ServerPlayer player) {
        if (com.horrormod.fear.Ward.guarded(player)) return false;
        if (Mines.underground(player)) return fright(player); // no ambush in the mine
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        for (double d = 3; d >= 1.5; d -= 0.5) {
            Vec3 spot = player.position().add(look.scale(d));
            if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) continue;
            MonsterBase m = place(player, type, spot, look.scale(-1));
            if (m == null) return false;
            m.startAmbush(player);
            return true;
        }
        return false;
    }

    /** Drops from above just in front of somebody who has stepped outside. */
    public static void pounce(ServerPlayer player) {
        if (com.horrormod.fear.Ward.guarded(player)) return;
        if (Mines.underground(player)) {
            tunnel(player);
            return;
        }
        ServerLevel level = player.serverLevel();
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        for (int up = 5; up >= 2; up--) {
            Vec3 spot = player.position().add(look.scale(3)).add(0, up, 0);
            if (!level.noCollision(type.getDimensions().makeBoundingBox(spot))) continue;
            MonsterBase m = place(player, type, spot, look.scale(-1));
            if (m == null) return;
            m.startHunt(player);
            return;
        }
        charge(player);
    }

    /** A head at the window: the deer stands outside and looks in. */
    public static boolean window(ServerPlayer player) {
        return window(player, false);
    }

    public static boolean window(ServerPlayer player, boolean always) {
        ServerLevel level = player.serverLevel();
        BlockPos origin = player.blockPosition();
        if (level.canSeeSky(origin.above())) return false; // only when the player is under a roof
        EntityType<MonsterBase> type = HorrorMod.HOUND.get();
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-10, 0, -10), origin.offset(10, 2, 10))) {
            BlockState glass = level.getBlockState(p);
            if (!glass.is(Tags.Blocks.GLASS) && !glass.is(Tags.Blocks.GLASS_PANES)) continue;
            for (Direction out : Direction.Plane.HORIZONTAL) {
                Vec3 centre = Vec3.atCenterOf(p);
                Vec3 dir = Vec3.atLowerCornerOf(out.getNormal());
                if (dir.dot(centre.subtract(player.getEyePosition())) <= 0.5) continue; // the far side of the glass
                if (!level.getBlockState(p.relative(out)).isAir() || !level.getBlockState(p.relative(out, 2)).isAir()
                        || !level.canSeeSky(p.relative(out, 2))) continue;
                BlockPos ground = p.relative(out, 2).below();
                if (level.getBlockState(ground).isAir()) ground = ground.below();
                if (!level.getBlockState(ground).isSolidRender(level, ground)) continue;
                Vec3 spot = new Vec3(centre.x + dir.x * 1.25, ground.getY() + 1, centre.z + dir.z * 1.25);
                if (level.clip(new ClipContext(player.getEyePosition(), centre.add(dir), ClipContext.Block.VISUAL,
                        ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
                MonsterBase m = place(player, type, spot, dir.scale(-1));
                if (m == null) return false;
                m.startWindow(player, centre);
                if (always) m.comesThrough();
                return true;
            }
        }
        return false;
    }
}

package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import com.blinddweller.entity.Dweller;
import com.blinddweller.noise.Noise;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT)
public class DiagShot {
    private record Step(int ticks, Runnable run) {}
    private static final List<Step> script = new ArrayList<>();
    private static int wait, at;
    private static boolean built, creating;
    private static volatile String test = "";
    private static int serverTicks;

    private static void add(int ticks, Runnable r) { script.add(new Step(ticks, r)); }

    private static void server(Consumer<ServerPlayer> what) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> what.accept(s.getPlayerList().getPlayers().get(0)));
    }

    private static void cmd(String c) {
        server(p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(), c));
    }

    private static Dweller find(ServerPlayer p) {
        for (var e : p.serverLevel().getAllEntities()) if (e instanceof Dweller d) return d;
        return null;
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    /** Once a second, what it is doing. */
    @SubscribeEvent
    public static void watch(ServerTickEvent.Post event) {
        if (test.isEmpty() || ++serverTicks % 10 != 0) return;
        var p = event.getServer().getPlayerList().getPlayers().get(0);
        Dweller d = find(p);
        if (d == null) { System.out.println("DIAG " + test + " no dweller"); return; }
        System.out.printf("DIAG %s t=%d %s dist=%.1f pos=%.1f,%.1f,%.1f pose=%s hp=%.0f%n", test, serverTicks,
                d.state(), d.distanceTo(p), d.getX(), d.getY(), d.getZ(), d.getPose(), p.getHealth());
    }

    private static void scene(String name, Vec3 player, Vec3 dweller) {
        add(5, () -> test = "");
        add(10, () -> { cmd("dweller remove"); cmd("fill -20 200 -20 20 208 20 minecraft:air"); cmd("kill @e[type=item]"); });
        add(10, () -> cmd("effect give @s minecraft:instant_health 1 10"));
        add(10, () -> cmd("tp @s " + player.x + " " + player.y + " " + player.z + " 0 10"));
        add(20, () -> cmd("summon blinddweller:dweller " + dweller.x + " " + dweller.y + " " + dweller.z));
        add(5, () -> { serverTicks = 0; test = name; });
    }

    private static void noise(int loudness) {
        server(p -> Noise.make(p, loudness));
    }

    private static void cave(String name, Runnable extra) {
        add(5, () -> test = "");
        add(10, () -> { cmd("dweller remove"); cmd("gamemode creative"); cmd("fill -20 -30 -14 20 -20 14 minecraft:stone"); cmd("kill @e[type=item]"); });
        add(30, extra);
        add(5, () -> { serverTicks = 0; test = name; });
    }

    private static void event(String name) {
        server(p -> System.out.println("DIAG at " + p.position() + " yaw " + p.getYRot() + " behind3 "
                + p.level().getBlockState(p.blockPosition().relative(p.getDirection().getOpposite(), 3)) + " below "
                + p.level().getBlockState(p.blockPosition().relative(p.getDirection().getOpposite(), 3).below())));
        server(p -> System.out.println("DIAG event " + name + " -> " + com.blinddweller.mine.Mine.play(p, name)));
    }



    private static void made(String where) {
        server(p -> System.out.println("DIAG natural " + where + " structures " + com.blinddweller.world.Ruins.MADE.get()));
    }

    private static void build() {
        add(20, () -> { cmd("gamemode creative"); cmd("gamerule doMobSpawning false"); cmd("gamerule dwellerHunts false"); cmd("time set noon"); cmd("tp @s 0.5 151 0.5 0 5"); });
        add(40, () -> cmd("fill -10 149 -10 10 149 20 minecraft:smooth_stone"));
        add(20, () -> { cmd("tp @s 0.5 150 0.5 0 5"); cmd("clear @s"); String[] ids = {"locator", "journal", "pebble 8", "page 3"};
            for (int i = 0; i < ids.length; i++) cmd("item replace entity @s hotbar." + i + " with blinddweller:" + ids[i]); cmd("gamemode survival"); });
        add(20, () -> server(p -> Noise.make(p, 8)));
        add(5, () -> shot("06hud_hotbar"));
        add(5, () -> Minecraft.getInstance().execute(() -> JournalScreen.open(0, false)));
        add(20, () -> shot("07journal"));
        add(5, () -> { if (Minecraft.getInstance().screen instanceof JournalScreen j) j.turn(5); });
        add(10, () -> shot("08journal_craft"));
        add(5, () -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(null)));
        add(5, () -> Minecraft.getInstance().player.getInventory().selected = 3);
        add(10, () -> server(p -> p.gameMode.useItem(p, p.serverLevel(), p.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND)));
        add(20, () -> { shot("09page"); server(p -> System.out.println("DIAG pages " + com.blinddweller.item.PageItem.found(p))); });
        add(5, () -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(null)));
        add(5, () -> { cmd("gamemode creative"); cmd("time set 18000"); cmd("summon blinddweller:dweller 0.5 150 6.5 {NoAI:1b,Rotation:[150f,0f]}"); });
        add(60, () -> shot("10night"));
        add(5, () -> { cmd("dweller remove"); cmd("time set noon"); });
        int x = 0;
        for (String kind : com.blinddweller.world.Ruins.KINDS) {
            int at = x += 40;
            add(10, () -> cmd("forceload add " + (at - 12) + " -12 " + (at + 12) + " 20"));
            add(10, () -> { cmd("tp @s " + at + ".5 120 0.5 0 20"); cmd("fill " + (at - 9) + " 99 -2 " + (at + 9) + " 99 18 minecraft:stone"); });
            add(40, () -> cmd("tp @s " + at + ".5 100 0.5 0 20"));
            add(20, () -> cmd("dweller structure " + kind));
            add(10, () -> cmd("tp @s " + at + ".5 102 1.5 0 30"));
            add(40, () -> shot("30structure_" + kind));
        }
        add(20, () -> { System.out.println("DIAGDONE"); Minecraft.getInstance().stop(); });
    }

    private static void press(Screen screen, String... keys) {
        for (var child : screen.children()) {
            if (child instanceof Button b) {
                for (String k : keys) {
                    if (b.getMessage().getString().equals(net.minecraft.network.chat.Component.translatable(k).getString())) {
                        b.onPress();
                        return;
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        if (wait > 0) { wait--; return; }
        if (mc.level == null) {
            if (mc.screen instanceof TitleScreen t && !creating) { creating = true; CreateWorldScreen.openFresh(mc, t); }
            else if (mc.screen instanceof CreateWorldScreen w) press(w, "selectWorld.create");
            else if (mc.screen != null) press(mc.screen, "gui.yes", "gui.proceed");
            wait = 100;
            return;
        }
        if (mc.player == null) return;
        if (mc.screen != null && !(mc.screen instanceof JournalScreen)) mc.setScreen(null); // a death screen or a pause must not stop the run
        if (!built) { built = true; build(); wait = 100; return; }
        if (at < script.size()) {
            Step s = script.get(at++);
            s.run.run();
            wait = s.ticks;
        }
    }
}

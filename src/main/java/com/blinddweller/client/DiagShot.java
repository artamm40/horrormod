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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = BlindDweller.ID, value = Dist.CLIENT)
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
    public static void watch(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || test.isEmpty() || ++serverTicks % 10 != 0) return;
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
        server(p -> System.out.println("DIAG event " + name + " -> " + com.blinddweller.mine.Mine.play(p, name)));
    }



    private static void build() {
        add(20, () -> cmd("gamerule doMobSpawning false"));
        add(10, () -> cmd("gamerule sendCommandFeedback false"));
        add(10, () -> cmd("gamemode creative"));
        add(10, () -> cmd("forceload add -32 -32 32 32"));
        add(100, () -> cmd("tp @s 0 100 0"));
        add(100, () -> cmd("time set noon"));

        add(5, () -> { cmd("dweller remove"); cmd("gamerule dwellerHunts false"); cmd("tp @s 0.5 151 0.5 -90 5"); });
        add(40, () -> cmd("fill -12 140 -8 30 149 8 minecraft:air"));
        add(10, () -> cmd("fill -12 140 -8 30 140 8 minecraft:stone"));
        add(10, () -> cmd("fill -12 149 -8 3 149 8 minecraft:smooth_stone"));
        add(10, () -> { cmd("fill 12 149 -8 30 149 8 minecraft:smooth_stone"); cmd("time set noon"); cmd("item replace entity @s weapon.mainhand with blinddweller:journal"); });
        add(60, () -> {});
        add(10, () -> Minecraft.getInstance().execute(() -> JournalScreen.open()));
        add(20, () -> {});
        add(2, () -> shot("50book"));
        add(10, () -> { if (Minecraft.getInstance().screen instanceof JournalScreen j) j.turn(4); });
        add(2, () -> shot("51craft"));
        add(5, () -> Minecraft.getInstance().setScreen(null));
        // across a nine wide drop
        for (int n = 1; n <= 4; n++) {
            int i = n;
            add(10, () -> { cmd("dweller remove"); cmd("gamemode creative"); cmd("tp @s 0.5 150 0.5 -90 5"); cmd("effect give @s minecraft:resistance 600 4 true"); });
            add(20, () -> { cmd("summon blinddweller:dweller 15.5 150 0.5"); cmd("gamemode survival"); });
            add(10, () -> {});
            for (int k = 0; k < 8; k++) add(20, () -> noise(8));
            add(10, () -> server(p -> { var d = find(p); System.out.println("DIAG gap " + i + (d == null ? " it left" : " dist " + d.distanceTo(p) + " y " + d.getY())); }));
        }
        // in the water
        add(10, () -> { cmd("dweller remove"); cmd("fill -12 149 -8 30 149 8 minecraft:smooth_stone"); cmd("fill -3 147 -3 3 149 3 minecraft:water"); });
        for (int n = 1; n <= 4; n++) {
            int i = n;
            add(10, () -> { cmd("dweller remove"); cmd("gamemode creative"); cmd("tp @s 0.5 148 0.5 -90 5"); });
            add(20, () -> { cmd("summon blinddweller:dweller 10.5 150 0.5"); cmd("gamemode survival"); });
            add(10, () -> {});
            for (int k = 0; k < 6; k++) add(20, () -> noise(8));
            add(10, () -> server(p -> { var d = find(p); System.out.println("DIAG water " + i + (d == null ? " it left" : " dist " + d.distanceTo(p)) + " hp " + p.getHealth()); }));
        }

        add(5, () -> test = "");
        add(40, () -> { System.out.println("DIAGDONE"); Minecraft.getInstance().stop(); });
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
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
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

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
        if (event.phase != TickEvent.Phase.END || test.isEmpty() || ++serverTicks % 20 != 0) return;
        var p = event.getServer().getPlayerList().getPlayers().get(0);
        Dweller d = find(p);
        if (d == null) { System.out.println("DIAG " + test + " no dweller"); return; }
        System.out.printf("DIAG %s t=%d %s dist=%.1f pos=%.1f,%.1f,%.1f pose=%s hp=%.0f%n", test, serverTicks / 20,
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

    private static void build() {
        add(20, () -> cmd("gamerule doMobSpawning false"));
        add(10, () -> cmd("time set noon"));
        add(10, () -> cmd("gamerule sendCommandFeedback false"));
        add(10, () -> cmd("fill -20 199 -20 20 199 20 minecraft:stone"));
        add(10, () -> cmd("gamemode survival"));

        // pictures of it first
        scene("look", new Vec3(0, 200, -5), new Vec3(0, 200, 0));
        add(60, () -> shot("1idle"));
        add(1, () -> server(p -> find(p).hear(p.position().add(3, 0, 0), 3)));
        add(25, () -> shot("2listen"));
        add(20, () -> shot("3creep"));

        scene("silent", new Vec3(0, 200, -8), new Vec3(0, 200, 8));
        add(300, () -> {});

        scene("walknoise", new Vec3(0, 200, -4), new Vec3(0, 200, 6));
        add(10, () -> noise(3));
        add(200, () -> {});

        scene("shout", new Vec3(0, 200, -12), new Vec3(0, 200, 12));
        add(10, () -> noise(10));
        add(120, () -> shot("4charge"));
        add(40, () -> {});

        add(40, () -> Minecraft.getInstance().player.respawn());
        add(60, () -> cmd("gamemode creative"));
        scene("lure", new Vec3(0, 200, -8), new Vec3(0, 200, 4));
        add(10, () -> server(p -> Dweller.noiseAt(p.serverLevel(), new Vec3(10, 200, 8), 7)));
        add(140, () -> {});

        scene("wall", new Vec3(0, 200, -8), new Vec3(0, 200, 6));
        add(10, () -> cmd("fill -20 200 -2 20 203 -2 minecraft:oak_planks"));
        add(20, () -> noise(10));
        add(100, () -> noise(10));
        add(200, () -> server(p -> {
            int gone = 0;
            for (int x = -20; x <= 20; x++) for (int y = 200; y <= 203; y++)
                if (p.serverLevel().getBlockState(new net.minecraft.core.BlockPos(x, y, -2)).isAir()) gone++;
            System.out.println("DIAG wall holes=" + gone);
        }));

        scene("pillar", new Vec3(0.5, 200, -6.5), new Vec3(0.5, 200, 6));
        add(5, () -> { cmd("fill 0 200 -7 0 205 -7 minecraft:stone"); cmd("tp @s 0.5 206 -6.5"); });
        add(20, () -> noise(10));
        add(80, () -> noise(10));
        add(80, () -> noise(10));
        add(80, () -> {});

        scene("gap", new Vec3(0.5, 200, -8), new Vec3(0.5, 200, 6));
        add(5, () -> { cmd("fill -20 200 -3 20 204 -1 minecraft:obsidian"); cmd("fill 0 200 -3 0 200 -1 minecraft:air"); });
        add(20, () -> noise(10));
        add(100, () -> noise(10));
        add(200, () -> {});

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
        if (mc.screen != null) mc.setScreen(null); // a death screen or a pause must not stop the run
        if (!built) { built = true; build(); wait = 100; return; }
        if (at < script.size()) {
            Step s = script.get(at++);
            s.run.run();
            wait = s.ticks;
        }
    }
}

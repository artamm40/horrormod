package com.blinddweller.client;

import com.blinddweller.BlindDweller;
import com.blinddweller.noise.Loudness;
import com.blinddweller.noise.Noise;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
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
    private static int wait, at, peak;
    private static boolean built, creating, watching;

    private static void add(int ticks, Runnable r) { script.add(new Step(ticks, r)); }

    private static void server(Consumer<ServerPlayer> what) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> what.accept(s.getPlayerList().getPlayers().get(0)));
    }

    private static void cmd(String c) {
        server(p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), c));
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    /** Waits, then records the loudest level seen during the action. */
    private static void measure(String name, Runnable start, int ticks, Runnable stop) {
        add(70, () -> {});
        add(1, () -> System.out.println("DIAG quiet-before " + name + " level=" + NoiseHud.level()));
        add(1, () -> { peak = 0; watching = true; start.run(); });
        add(ticks, () -> shot(name));
        add(2, () -> { stop.run(); });
        add(8, () -> { watching = false; System.out.println("DIAG " + name + " peak=" + peak); });
    }

    private static void build() {
        var o = Minecraft.getInstance().options;
        add(20, () -> cmd("gamerule doMobSpawning false"));
        add(10, () -> cmd("time set noon"));
        add(10, () -> cmd("fill -20 199 -20 20 199 40 minecraft:stone"));
        add(40, () -> cmd("tp @s 0 200 -10 0 15"));
        add(80, () -> { System.out.println("DIAG idle level=" + NoiseHud.level()); shot("00idle"); });
        measure("1sneak", () -> { o.keyShift.setDown(true); o.keyUp.setDown(true); }, 25, () -> { o.keyShift.setDown(false); o.keyUp.setDown(false); });
        measure("2walk", () -> o.keyUp.setDown(true), 20, () -> o.keyUp.setDown(false));
        measure("3sprint", () -> { o.keyUp.setDown(true); Minecraft.getInstance().player.setSprinting(true); }, 15, () -> o.keyUp.setDown(false));
        measure("4jump", () -> o.keyJump.setDown(true), 4, () -> o.keyJump.setDown(false));
        measure("5break", () -> server(p -> {
            BlockPos pos = p.blockPosition().offset(0, 0, 2);
            p.serverLevel().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            p.gameMode.destroyBlock(pos);
        }), 5, () -> {});
        measure("6door", () -> {
            cmd("setblock ~ ~ ~2 minecraft:oak_door[half=lower]");
            server(p -> p.serverLevel().gameEvent(p, net.minecraft.world.level.gameevent.GameEvent.BLOCK_OPEN, p.blockPosition()));
        }, 5, () -> cmd("setblock ~ ~ ~2 minecraft:air"));
        measure("7voice", () -> server(p -> Noise.voice(p.getUUID(), 9)), 5, () -> {});
        add(20, () -> {
            short[] quiet = new short[960], loud = new short[960], none = new short[960];
            for (int i = 0; i < 960; i++) { quiet[i] = (short) (300 * Math.sin(i / 5.0)); loud[i] = (short) (20000 * Math.sin(i / 5.0)); }
            System.out.println("DIAG loudness silence=" + Loudness.of(none) + " quiet=" + Loudness.of(quiet) + " loud=" + Loudness.of(loud));
        });
        add(100, () -> { System.out.println("DIAG faded level=" + NoiseHud.level()); shot("99faded"); });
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
        if (watching) peak = Math.max(peak, NoiseHud.level());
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
        if (!built) { built = true; build(); wait = 100; return; }
        if (at < script.size()) {
            Step s = script.get(at++);
            s.run.run();
            wait = s.ticks;
        }
    }
}

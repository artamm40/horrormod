package com.horrormod.client;

import com.horrormod.HorrorMod;
import com.horrormod.entity.MonsterBase;
import com.horrormod.fear.Noise;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class DiagShot {
    private record Step(int ticks, Runnable run) {}
    private static final List<Step> script = new ArrayList<>();
    private static int wait, at;
    private static boolean built, creating;
    private static volatile String test = "";
    private static volatile int voice;
    private static int serverTicks;

    private static void add(int ticks, Runnable r) { script.add(new Step(ticks, r)); }

    private static void server(Consumer<ServerPlayer> what) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> what.accept(s.getPlayerList().getPlayers().get(0)));
    }

    private static void cmd(String c) {
        server(p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(), c));
    }

    @SubscribeEvent
    public static void sound(PlaySoundEvent event) {
        if (!test.isEmpty() && event.getName().contains("roar")) System.out.println("DIAG " + test + " sound " + event.getName());
    }

    @SubscribeEvent
    public static void watch(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || test.isEmpty()) return;
        var p = event.getServer().getPlayerList().getPlayers().get(0);
        serverTicks++;
        if (voice > 0 && serverTicks % 8 == 0) Noise.voice(p.getUUID(), voice);
        if (serverTicks % 20 != 0) return;
        var all = MonsterBase.all(event.getServer());
        StringBuilder s = new StringBuilder("DIAG " + test + " t=" + serverTicks + " speaking=" + Noise.speaking(p)
                + " loud=" + Noise.loudness(p) + " n=" + all.size());
        for (MonsterBase m : all) s.append(String.format(" [dist=%.1f z=%.1f hunting=%b busy=%b]", m.distanceTo(p), m.getZ(), m.hunting(), m.busy()));
        System.out.println(s);
    }

    private static void scene(String name, int level, String mode, int time, boolean deer) {
        add(5, () -> { test = ""; voice = 0; });
        add(10, () -> cmd("kill @e[type=horrormod:hound]"));
        add(40, () -> { cmd("gamemode " + mode); cmd("tp @s 0.5 150 0.5 0 0"); cmd("time set " + time);
            cmd("effect give @s minecraft:resistance 1000 4 true"); });
        if (deer) add(10, () -> cmd("summon horrormod:hound 0.5 150 20.5"));
        add(20, () -> { serverTicks = 0; voice = level; test = name; });
        add(deer ? 240 : 500, () -> {});
    }

    private static void build() {
        add(20, () -> cmd("gamerule doMobSpawning false"));
        add(10, () -> cmd("gamerule mobGriefing false"));
        add(10, () -> cmd("gamerule doDaylightCycle false"));
        add(10, () -> cmd("gamemode creative"));
        add(100, () -> cmd("tp @s 0.5 151 0.5"));
        add(100, () -> cmd("forceload add -48 -48 48 48"));
        add(40, () -> cmd("fill -40 149 -40 40 149 40 minecraft:stone"));
        add(20, () -> cmd("fill -12 150 9 12 156 9 minecraft:stone"));
        scene("silent", 0, "survival", 6000, true);
        scene("talk", 5, "survival", 6000, true);
        scene("shout", 10, "survival", 6000, true);
        scene("creative", 10, "creative", 6000, true);
        scene("night", 10, "survival", 18000, false);
        add(5, () -> test = "");
        add(40, () -> { System.out.println("DIAGDONE"); Minecraft.getInstance().stop(); });
    }

    private static void press(Screen screen, String key) {
        for (var child : screen.children()) {
            if (child instanceof Button b && b.getMessage().getString().equals(
                    net.minecraft.network.chat.Component.translatable(key).getString())) {
                b.onPress();
                return;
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
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof WendigoMenuScreen) && !creating) {
                creating = true;
                CreateWorldScreen.openFresh(mc, mc.screen);
            } else if (mc.screen instanceof CreateWorldScreen w) press(w, "selectWorld.create");
            else if (mc.screen != null) { press(mc.screen, "gui.yes"); press(mc.screen, "gui.proceed"); }
            wait = 100;
            return;
        }
        if (mc.player == null) return;
        if (mc.screen != null) mc.setScreen(null);
        if (!built) { built = true; build(); wait = 100; return; }
        if (at < script.size()) {
            Step s = script.get(at++);
            s.run.run();
            wait = s.ticks;
        }
    }
}

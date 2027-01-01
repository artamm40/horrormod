package com.horrormod.client;

import com.horrormod.HorrorMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
public class DiagShot {
    private static long next;
    private static int step = 0;
    private static List<Object[]> script;
    private static boolean creating;

    private static void cmd(String c) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            System.out.println("DIAGCMD /" + c);
            server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), c);
            System.out.println("DIAGCMD result dim " + p.level().dimension().location());
        });
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        System.out.println("DIAGSHOT " + name + " screen=" + mc.screen + (mc.level == null ? "" : " dim=" + mc.level.dimension().location() + " pos=" + mc.player.position()));
        if (mc.getSingleplayerServer() != null && name.startsWith("a")) cmd("data get entity @e[type=horrormod:hound,limit=1] Pos");
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    private static void add(long wait, Runnable r) {
        script.add(new Object[]{wait, r});
    }

    private static void step(String c, long after) {
        add(after, () -> cmd(c));
    }

    private static void snap(String n) {
        add(600, () -> shot(n));
    }

    private static void open(java.util.function.Supplier<Screen> screen, String n) {
        add(1500, () -> Minecraft.getInstance().setScreen(screen.get()));
        snap(n);
        add(500, () -> Minecraft.getInstance().setScreen(null));
    }

    private static volatile String test = "";
    private static volatile int voice;
    private static int serverTicks;

    @SubscribeEvent
    public static void sound(net.neoforged.neoforge.client.event.sound.PlaySoundEvent event) {
        if (!test.isEmpty() && event.getName().contains("roar")) System.out.println("DIAG " + test + " sound " + event.getName());
    }

    static void serverTick(MinecraftServer server) {
        if (test.isEmpty() || server.getPlayerList().getPlayers().isEmpty()) return;
        var p = server.getPlayerList().getPlayers().get(0);
        serverTicks++;
        if (voice > 0 && serverTicks % 8 == 0) com.horrormod.fear.Noise.voice(p.getUUID(), voice);
        if (serverTicks % 20 != 0) return;
        var all = com.horrormod.entity.MonsterBase.all(server);
        StringBuilder s = new StringBuilder("DIAG " + test + " t=" + serverTicks + " speaking="
                + com.horrormod.fear.Noise.speaking(p) + " loud=" + com.horrormod.fear.Noise.loudness(p) + " n=" + all.size());
        for (var m : all) s.append(String.format(" [dist=%.1f z=%.1f hunting=%b busy=%b]", m.distanceTo(p), m.getZ(), m.hunting(), m.busy()));
        System.out.println(s);
    }

    private static void scene(String name, int level, String mode, int time, boolean deer) {
        add(200, () -> { test = ""; voice = 0; });
        step("kill @e[type=horrormod:hound]", 500);
        step("gamemode " + mode, 2000);
        step("tp @s 0.5 150 0.5 0 0", 500);
        step("time set " + time, 500);
        step("effect give @s minecraft:resistance 1000 4 true", 500);
        if (deer) step("summon horrormod:hound 0.5 150 20.5", 500);
        add(1000, () -> { serverTicks = 0; voice = level; test = name; });
        add(deer ? 14000 : 25000, () -> {});
    }

    private static void build() {
        script = new ArrayList<>();
        step("gamerule doMobSpawning false", 500);
        step("gamerule mobGriefing false", 500);
        step("gamerule doDaylightCycle false", 500);
        step("gamemode creative", 500);
        step("tp @s 0.5 151 0.5", 4000);
        step("forceload add -48 -48 48 48", 4000);
        step("fill -40 149 -40 40 149 40 minecraft:stone", 2000);
        step("fill -12 150 9 12 156 9 minecraft:stone", 1000);
        scene("silent", 0, "survival", 6000, true);
        scene("talk", 5, "survival", 6000, true);
        scene("shout", 10, "survival", 6000, true);
        scene("creative", 10, "creative", 6000, true);
        scene("night", 10, "survival", 18000, false);
        add(1000, () -> {
            test = "";
            System.out.println("DIAGDONE");
            Minecraft.getInstance().stop();
        });
    }

    private static boolean press(Screen screen, String... keys) {
        for (var child : screen.children()) {
            if (child instanceof Button b) {
                for (String k : keys) {
                    if (b.getMessage().getString().equals(net.minecraft.network.chat.Component.translatable(k).getString())) {
                        b.onPress();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void diagShotTick(RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        long now = System.currentTimeMillis();
        if (now < next) return;
        if (mc.level == null) {
            if (mc.screen instanceof WendigoIntroScreen) { next = now + 2500; shot("00intro"); return; }
            if (mc.screen instanceof WendigoMenuScreen menu) {
                if (next == 0) { next = now + 4000; return; }
                shot("00menu");
                CreateWorldScreen.openFresh(mc, menu);
                next = now + 5000;
                return;
            }
            if (mc.screen instanceof CreateWorldScreen w) {
                if (!creating) { shot("00create"); creating = true; next = now + 1000; return; }
                press(w, "selectWorld.create");
                next = now + 5000;
                return;
            }
            if (mc.screen != null) {
                System.out.println("DIAGSCREEN " + mc.screen.getClass().getName() + " " + mc.screen.getTitle().getString());
                press(mc.screen, "gui.yes", "gui.proceed", "selectWorld.backupSkipButton");
            }
            next = now + 3000;
            return;
        }
        if (script == null) { if (mc.player == null) return; build(); next = now + 8000; return; }
        if (step < script.size()) {
            Object[] s = script.get(step++);
            next = now + (Long) s[0];
            ((Runnable) s[1]).run();
        }
    }
}

package com.doctordweller;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = DoctorDweller.ID, value = Dist.CLIENT)
public class DiagShot {
    private record Step(int ticks, Runnable run) {}
    private static final List<Step> script = new ArrayList<>();
    private static int wait, at;
    private static boolean built, creating;

    private static void add(int ticks, Runnable r) { script.add(new Step(ticks, r)); }

    private static void cmd(String c) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            s.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(), c);
        });
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        System.out.println("DIAGSHOT " + name);
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> {});
    }

    private static void view(String name, String time, String tp) {
        add(10, () -> cmd("time set " + time));
        add(40, () -> cmd("tp @s " + tp));
        add(10, () -> shot(name));
    }

    private static void build() {
        add(10, () -> cmd("gamerule doMobSpawning false"));
        add(10, () -> cmd("gamerule doDaylightCycle false"));
        add(10, () -> cmd("gamemode creative"));
        add(60, () -> cmd("tp @s 0.5 151 0.5"));
        add(100, () -> cmd("forceload add -32 -32 32 32"));
        add(20, () -> cmd("fill -10 149 -10 10 149 10 minecraft:stone_bricks"));
        add(20, () -> cmd("gamemode spectator"));
        add(20, () -> cmd("summon doctordweller:doctor 0.5 150 0.5 {NoAI:1b,Rotation:[0f,0f]}"));
        add(20, () -> Minecraft.getInstance().options.hideGui = true);
        view("0close", "midnight", "0.5 151.2 2.6 180 4");
        view("1front", "noon", "0.5 150.2 5 180 0");
        view("2quarter", "noon", "3.6 150.2 3.4 133 0");
        view("3side", "noon", "5 150.2 0.5 90 0");
        view("4back", "noon", "-2.5 150.2 -4 -34 0");
        view("5night", "midnight", "1.6 150.4 3.4 155 -4");
        add(20, () -> cmd("kill @e[type=doctordweller:doctor]"));
        add(20, () -> cmd("summon doctordweller:doctor 0.5 150 0.5 {Rotation:[0f,0f]}"));
        add(10, () -> cmd("gamemode creative"));
        view("6looks", "noon", "3 150 3.5 140 -8");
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
            if (mc.screen instanceof TitleScreen t && !creating) { creating = true; CreateWorldScreen.openFresh(mc, t); }
            else if (mc.screen instanceof CreateWorldScreen w) press(w, "selectWorld.create");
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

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

    private static void log(String tag) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            var list = p.serverLevel().getEntitiesOfClass(Doctor.class, p.getBoundingBox().inflate(80));
            StringBuilder d = new StringBuilder();
            for (Doctor doc : list) d.append(String.format(java.util.Locale.ROOT, " [dist=%.1f mode=%d]", doc.distanceTo(p), doc.mode()));
            StringBuilder items = new StringBuilder();
            for (var it : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(20)))
                items.append(it.getItem()).append(';');
            System.out.println("DIAGV " + tag + " disease=" + Disease.get(p) * 100 / Disease.MAX + " hp=" + p.getHealth()
                    + " doctors=" + list.size() + d + " items=" + items + " inv=" + p.getInventory().items.stream().filter(x -> !x.isEmpty()).toList()
                    + " effects=" + p.getActiveEffectsMap().keySet().stream().map(e -> e.getDescriptionId().replace("effect.minecraft.", "")).toList());
        });
    }

    private static void swallow() {
        Minecraft mc = Minecraft.getInstance();
        mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    private static void dose(String name, int percent) {
        add(5, () -> cmd("disease " + percent));
        add(5, () -> cmd("item replace entity @s weapon.mainhand with doctordweller:" + name + " 3"));
        add(60, () -> log(name + "_before"));
        add(5, DiagShot::swallow);
        add(15, () -> { log(name + "_after"); shot(name); });
    }

    private static void face(float yaw, float pitch) { cmd("tp @s 0.5 150 0.5 " + yaw + " " + pitch); }

    private static void reset(int percent, float yaw) {
        add(5, () -> cmd("kill @e[type=!player]"));
        add(5, () -> cmd("effect clear @s"));
        add(5, () -> cmd("effect give @s instant_health 1 10"));
        add(5, () -> cmd("clear @s"));
        add(5, () -> face(yaw, 8));
        add(20, () -> cmd("disease " + percent));
    }

    /** Photographs the doctor from the side while a given animation plays. */
    private static void pose(String name, int mode, int after) {
        add(5, () -> cmd("kill @e[type=!player]"));
        add(5, () -> cmd("summon doctordweller:doctor 0.5 150 5.5 {NoAI:1b,Rotation:[90f,0f]}"));
        add(30, () -> {
            var server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                for (Doctor d : p.serverLevel().getEntitiesOfClass(Doctor.class, p.getBoundingBox().inflate(30))) d.diagMode(mode);
            });
        });
        add(after, () -> shot(name));
    }

    private static void build() {
        add(10, () -> cmd("gamerule doMobSpawning false"));
        add(10, () -> cmd("gamerule naturalRegeneration false"));
        add(10, () -> cmd("difficulty normal"));
        add(10, () -> cmd("gamemode creative"));
        add(60, () -> cmd("tp @s 0.5 151 0.5"));
        add(100, () -> cmd("forceload add -48 -48 48 48"));
        add(40, () -> cmd("fill -40 149 -40 40 149 40 minecraft:stone_bricks"));
        add(40, () -> cmd("time set noon"));
        add(20, () -> cmd("tp @s 0.5 150 0.5 0 8"));
        add(10, () -> cmd("gamemode survival"));

        // stage 0: seen far off, gone once looked at
        reset(5, 0);
        add(10, () -> cmd("doctor visit"));
        add(3, () -> { log("s0_start"); shot("s0"); });
        add(40, () -> log("s0_after_look"));

        // stage 2, unwatched: he creeps up and leaves medicine
        reset(60, 0);
        add(10, () -> cmd("doctor visit"));
        add(5, () -> log("s2_start"));
        add(100, () -> log("s2_5s"));
        add(300, () -> log("s2_20s"));

        // stage 2, watched: he freezes, then goes
        reset(60, 0);
        add(10, () -> cmd("doctor visit"));
        add(2, () -> face(180, 5));
        add(30, () -> { log("s2_watched"); shot("s2_stare"); });
        add(100, () -> log("s2_watched_gone"));

        // stage 3: runs in and treats
        reset(85, 0);
        add(10, () -> cmd("doctor visit"));
        add(30, () -> { log("s3_start"); face(180, 5); });
        add(25, () -> { log("s3_run"); shot("s3_run"); });
        for (int i = 0; i < 12; i++) { final int n = i; add(20, () -> { log("s3_t" + n); shot("s3_" + n); }); }

        // stage 3, then the patient takes a remedy: he leaves
        reset(85, 0);
        add(10, () -> cmd("doctor visit"));
        add(20, () -> cmd("disease 40"));
        add(10, () -> log("cured_1"));
        add(60, () -> log("cured_2"));

        // last stage
        reset(100, 0);
        add(10, () -> cmd("doctor visit"));
        add(200, () -> log("s4"));

        // on his own, by the timer
        reset(100, 0);
        add(1900, () -> log("timer"));

        add(5, () -> cmd("gamemode creative"));
        add(5, () -> cmd("tp @s 0.5 150 0.5 0 5"));
        pose("p_walk", 10, 8);
        pose("p_run", 11, 8);
        pose("p_stare", 2, 50);
        pose("p_inject_a", 3, 13);
        pose("p_inject_b", 3, 40);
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
        if (mc.screen != null && !(mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen)) mc.setScreen(null);
        if (!built) { built = true; build(); wait = 100; return; }
        if (at < script.size()) {
            Step s = script.get(at++);
            s.run.run();
            wait = s.ticks;
        }
    }
}

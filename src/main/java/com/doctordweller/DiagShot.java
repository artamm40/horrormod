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
            System.out.println("DIAGV " + tag + " server=" + Disease.get(p) + " client=" + Disease.shown
                    + " pills=" + p.getInventory().countItem(DoctorDweller.PILLS.get())
                    + " recipe=" + s.getRecipeManager().byKey(new net.minecraft.resources.ResourceLocation("doctordweller:pills")).isPresent());
        });
    }

    private static void swallow() {
        Minecraft mc = Minecraft.getInstance();
        mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    private static void build() {
        add(10, () -> cmd("gamerule doMobSpawning false"));
        add(10, () -> cmd("gamerule doDaylightCycle false"));
        add(10, () -> cmd("time set noon"));
        add(10, () -> cmd("gamemode creative"));
        add(60, () -> cmd("tp @s 0.5 151 0.5"));
        add(100, () -> cmd("fill -6 149 -6 6 149 6 minecraft:stone_bricks"));
        add(20, () -> cmd("tp @s 0.5 150 0.5 0 20"));
        add(40, () -> log("creative_start"));
        add(10, () -> cmd("gamemode survival"));
        add(10, () -> cmd("disease 0"));
        add(40, () -> shot("a0"));
        add(5, () -> log("zero"));
        add(200, () -> log("after10s"));
        add(10, () -> cmd("disease 25"));
        add(30, () -> shot("a25"));
        add(5, () -> cmd("disease 60"));
        add(30, () -> shot("a60"));
        add(5, () -> cmd("disease 100"));
        add(30, () -> shot("a100"));
        add(5, () -> cmd("item replace entity @s weapon.mainhand with doctordweller:pills 5"));
        add(20, () -> shot("b_name"));
        add(20, () -> log("before_pill"));
        add(5, DiagShot::swallow);
        add(30, () -> { log("after_pill"); shot("c_pill"); });
        add(5, DiagShot::swallow);
        add(5, DiagShot::swallow);
        add(60, () -> log("double_click"));
        add(5, () -> cmd("item replace entity @s armor.chest with minecraft:iron_chestplate"));
        add(5, () -> cmd("xp set @s 27 levels"));
        add(5, () -> cmd("fill -1 150 -1 1 152 1 minecraft:water"));
        add(80, () -> shot("d_water"));
        add(5, () -> cmd("fill -1 150 -1 1 152 1 minecraft:air"));
        add(20, () -> cmd("disease 0"));
        add(10, DiagShot::swallow);
        add(40, () -> log("healthy_pill"));
        add(5, () -> cmd("disease 80"));
        add(20, () -> cmd("spawnpoint @s 0 150 0"));
        add(20, () -> cmd("kill @s"));
        add(40, () -> Minecraft.getInstance().player.respawn());
        add(60, () -> { log("respawned"); shot("e_respawn"); });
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

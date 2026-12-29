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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = HorrorMod.ID, value = Dist.CLIENT)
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
            int r = server.getCommands().performCommand(p.createCommandSourceStack().withPermission(4), c);
            System.out.println("DIAGCMD result " + r + " dim " + p.level.dimension().location());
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

    private static void build() {
        script = new ArrayList<>();
        step("gamerule doMobSpawning false", 500);
        step("gamerule doDaylightCycle false", 500);
        step("time set noon", 500);
        step("locate horrormod:cabin", 3000);
        step("locate horrormod:lair", 3000);
        step("tp @s 0 200 0 0 0", 500);
        step("fill -7 199 -3 7 199 12 minecraft:grass_block", 500);
        step("tp @s 0 200 0 0 5", 4000);
        step("summon horrormod:hound ~ ~ ~4 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b}", 6000);
        snap("01hound_day");
        step("time set midnight", 4000);
        snap("02hound_night");
        step("time set noon", 1000);
        for (String a : new String[]{"howl", "crawl", "sit", "attack", "pounce"}) {
            step("horror anim " + a, 1800);
            snap("03anim_" + a);
        }
        step("kill @e[type=horrormod:hound]", 5000);
        step("setblock -2 200 4 horrormod:ward_totem", 300);
        step("setblock -1 200 4 horrormod:bear_trap", 300);
        step("setblock 0 200 4 horrormod:salt_line", 300);
        step("setblock 1 200 4 horrormod:burning_torch", 300);
        step("setblock 2 200 4 horrormod:carcass", 300);
        step("setblock 3 200 4 horrormod:scarred_log", 300);
        step("tp @s 0 200 0 0 25", 3000);
        snap("04blocks");
        step("clear @s", 500);
        for (String i : new String[]{"flashlight", "salt 3", "bear_trap", "forest_notes", "craft_book", "battery 3"}) {
            step("give @s horrormod:" + i, 300);
        }
        step("give @s minecraft:torch{Burn:30} 1", 1500);
        snap("05hotbar");
        step("gamemode survival", 1000);
        open(() -> new InventoryScreen(Minecraft.getInstance().player), "06inventory");
        open(() -> new ForestBookScreen(false), "07notes");
        open(() -> new ForestBookScreen(true), "08craft");
        add(1500, () -> {
            MinecraftServer s = Minecraft.getInstance().getSingleplayerServer();
            s.execute(() -> net.minecraftforge.network.NetworkHooks.openGui(s.getPlayerList().getPlayers().get(0),
                    new net.minecraft.world.SimpleMenuProvider(
                            (id, inv, who) -> new com.horrormod.item.FlashlightMenu(id, inv, inv.selected),
                            new net.minecraft.network.chat.TextComponent("f")), buf -> buf.writeVarInt(0)));
        });
        snap("09flashlight");
        add(500, () -> Minecraft.getInstance().setScreen(null));
        step("gamemode creative", 500);
        step("time set midnight", 500);
        for (String e : new String[]{"stalk", "window", "lure", "circle", "silence", "roof", "lights", "knock", "slam",
                "eyes", "dark", "panic", "grave", "face", "steps", "fog", "claw", "nightmare", "scratch", "glass",
                "watch", "fright", "sleep", "memory", "tracks", "blood", "marks", "shadow", "stare", "dash", "flash",
                "orbit", "scream", "haze", "call", "heart", "freeze", "sign", "stage 3", "hunt"}) {
            step("horror " + e, 1500);
            add(100, () -> Minecraft.getInstance().setScreen(null));
            step("kill @e[type=horrormod:hound]", 200);
        }
        snap("10after_events");
        for (String t : new String[]{"light", "hide", "fire"}) {
            step("horror trap " + t, 15000);
            snap("11trap_" + t);
            step("horror trap exit", 8000);
        }
        add(1000, () -> {
            System.out.println("DIAGDONE");
            Minecraft.getInstance().stop();
        });
    }

    private static boolean press(Screen screen, String... keys) {
        for (var child : screen.children()) {
            if (child instanceof Button b) {
                for (String k : keys) {
                    if (b.getMessage().getString().equals(new net.minecraft.network.chat.TranslatableComponent(k).getString())) {
                        b.onPress();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void diagShotTick(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.getOverlay() != null) return;
        long now = System.currentTimeMillis();
        if (now < next) return;
        if (mc.level == null) {
            if (mc.screen instanceof WendigoIntroScreen) { next = now + 2500; shot("00intro"); return; }
            if (mc.screen instanceof WendigoMenuScreen menu) {
                if (next == 0) { next = now + 4000; return; }
                shot("00menu");
                mc.setScreen(CreateWorldScreen.createFresh(menu));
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

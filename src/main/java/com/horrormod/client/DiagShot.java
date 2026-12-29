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
            int r = server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), c);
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

    private static void build() {
        script = new ArrayList<>();
        add(8000L, () -> shot("01world"));
        add(500, () -> { cmd("gamerule doMobSpawning false"); cmd("gamerule doDaylightCycle false"); cmd("time set noon");
            cmd("tp @s ~ ~ ~ 0 5"); });
        add(1500, () -> cmd("fill ~-6 ~-1 ~-3 ~6 ~-1 ~12 minecraft:grass_block"));
        add(500, () -> cmd("fill ~-6 ~ ~-3 ~6 ~7 ~12 minecraft:air"));
        add(500, () -> cmd("summon horrormod:hound ~ ~ ~5 {NoAI:1b,Rotation:[150f,0f],PersistenceRequired:1b}"));
        add(5000, () -> shot("02hound_day"));
        add(500, () -> cmd("time set midnight"));
        add(4000, () -> shot("03hound_night"));
        add(500, () -> { cmd("kill @e[type=horrormod:hound]"); cmd("time set noon"); });
        add(3000, () -> shot("04death"));
        add(1000, () -> {
            cmd("setblock ~-2 ~ ~3 horrormod:ward_totem"); cmd("setblock ~-1 ~ ~3 horrormod:bear_trap");
            cmd("setblock ~ ~ ~3 horrormod:salt_line"); cmd("setblock ~1 ~ ~3 horrormod:burning_torch");
            cmd("setblock ~2 ~ ~3 horrormod:carcass"); cmd("setblock ~3 ~ ~3 horrormod:scarred_log");
            cmd("setblock ~-3 ~ ~3 horrormod:hoofprint"); cmd("tp @s ~ ~ ~ 0 35"); });
        add(4000, () -> shot("05blocks"));
        add(500, () -> { cmd("clear @s");
            for (String i : new String[]{"flashlight", "battery 3", "salt 3", "bone_amulet", "ward_totem", "bear_trap",
                    "forest_notes", "craft_book", "hound_spawn_egg"}) cmd("give @s horrormod:" + i);
            cmd("give @s minecraft:torch{Burn:30} 1"); });
        add(2000, () -> shot("06hotbar"));
        add(500, () -> cmd("gamemode survival"));
        add(1000, () -> Minecraft.getInstance().setScreen(new InventoryScreen(Minecraft.getInstance().player)));
        add(1500, () -> shot("07inventory"));
        add(500, () -> Minecraft.getInstance().setScreen(new ForestBookScreen(false)));
        add(1500, () -> shot("08notes"));
        add(500, () -> Minecraft.getInstance().setScreen(new ForestBookScreen(true)));
        add(1500, () -> shot("09craft"));
        add(500, () -> Minecraft.getInstance().setScreen(null));
        add(500, () -> {
            MinecraftServer s = Minecraft.getInstance().getSingleplayerServer();
            s.execute(() -> {
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                net.minecraftforge.network.NetworkHooks.openScreen(p, new net.minecraft.world.SimpleMenuProvider(
                        (id, inv, who) -> new com.horrormod.item.FlashlightMenu(id, inv, inv.selected),
                        net.minecraft.network.chat.Component.literal("f")), buf -> buf.writeVarInt(0));
            });
        });
        add(2000, () -> shot("10flashlightmenu"));
        add(500, () -> { Minecraft.getInstance().setScreen(null); cmd("gamemode creative"); cmd("time set midnight"); });
        add(500, () -> {
            var files = software.bernie.geckolib3.resource.GeckoLibCache.getInstance().getAnimations();
            files.forEach((k, v) -> {
                System.out.println("DIAGANIM " + k + " " + v.getAllAnimations().size());
                v.getAllAnimations().forEach(x -> System.out.println("DIAGANIMNAME " + x.animationName + " " + x.animationLength));
            });
        });
        add(500, () -> { cmd("kill @e[type=horrormod:hound]"); cmd("fill ~-6 ~ ~-3 ~6 ~7 ~12 minecraft:air"); cmd("clear @s");
            cmd("tp @s 0 200 0 0 0"); cmd("fill -7 199 -3 7 199 12 minecraft:grass_block"); cmd("tp @s 0 200 0 0 0"); });
        add(8000, () -> cmd("summon horrormod:hound ~ ~ ~4 {NoAI:1b,Rotation:[135f,0f],PersistenceRequired:1b}"));
        add(6000, () -> shot("a0idle_night"));
        add(500, () -> cmd("time set noon"));
        add(3000, () -> shot("a1idle"));
        for (String a : new String[]{"howl", "crawl", "sit", "peek_idle_right", "attack", "pounce", "window"}) {
            add(500, () -> cmd("horror anim " + a));
            add(1500, () -> shot("a_" + a));
        }
        add(500, () -> cmd("kill @e[type=horrormod:hound]"));
        add(1500, () -> shot("a_zdeath"));
        add(2000, () -> cmd("execute in minecraft:the_nether run tp @s 0 90 0"));
        add(45000, () -> shot("n1nether"));
        add(500, () -> cmd("execute in minecraft:overworld run tp @s 0 200 0 0 0"));
        add(20000, () -> shot("n2back"));
        add(2000, () -> cmd("horror trap hide"));
        add(45000, () -> shot("t1hide"));
        add(500, () -> cmd("horror trap exit"));
        add(5000, () -> cmd("horror trap light"));
        add(45000, () -> shot("t2light"));
        add(500, () -> cmd("horror trap exit"));
        add(30000, () -> shot("t3back"));
        add(1000, () -> { System.out.println("DIAGDONE"); Minecraft.getInstance().stop(); });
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

package com.doctordweller;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.resources.ResourceLocation;

/** How sick each player is: counted in ticks of play, kept on the server, shown on the client. */
@Mod.EventBusSubscriber(modid = DoctorDweller.ID)
public class Disease {
    /** From healthy to fully sick: one hour of survival play. */
    public static final int MAX = 20 * 60 * 60;
    private static final String KEY = "doctordweller_disease";
    private static final String IMMUNE = "doctordweller_immune";

    private static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(DoctorDweller.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** The local player's value, for the HUD. */
    public static int shown;

    public static void register() {
        NET.messageBuilder(Sync.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, buf) -> buf.writeVarInt(m.value))
                .decoder(buf -> new Sync(buf.readVarInt()))
                .consumerMainThread((m, ctx) -> shown = m.value)
                .add();
    }

    private record Sync(int value) {}

    private static CompoundTag data(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static int get(Player player) {
        return data(player).getInt(KEY);
    }

    public static void set(ServerPlayer player, int value) {
        data(player).putInt(KEY, Math.max(0, Math.min(MAX, value)));
        sync(player);
    }

    /** Keeps the disease from growing for this many ticks of survival play. */
    public static void protect(ServerPlayer player, int ticks) {
        data(player).putInt(IMMUNE, ticks);
    }

    public static boolean isProtected(Player player) {
        return data(player).getInt(IMMUNE) > 0;
    }

    private static void sync(ServerPlayer player) {
        NET.sendTo(new Sync(get(player)), player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        int value = get(player);
        int immune = data(player).getInt(IMMUNE);
        if (immune > 0) {
            data(player).putInt(IMMUNE, immune - 1);
            if (immune == 1) player.displayClientMessage(Component.translatable("msg.doctordweller.immune_over"), true);
        } else if (value < MAX) {
            data(player).putInt(KEY, value + 1);
        }
        if (player.tickCount % 20 == 0) sync(player);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sync(p);
    }

    /** A new life starts healthy; coming back from the End keeps what you had. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            data(event.getEntity()).putInt(KEY, 0);
            data(event.getEntity()).putInt(IMMUNE, 0);
        }
    }

    /** /disease <0-100>, for testing; needs cheats. */
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("disease").requires(s -> s.hasPermission(2))
                .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100)).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    int percent = IntegerArgumentType.getInteger(ctx, "percent");
                    protect(p, 0);
                    set(p, MAX / 100 * percent);
                    ctx.getSource().sendSuccess(() -> Component.translatable("msg.doctordweller.disease", percent), false);
                    return 1;
                })));
    }
}

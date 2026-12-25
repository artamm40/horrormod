package com.horrormod.compat;

import com.horrormod.HorrorMod;
import com.horrormod.trap.Trap;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.packets.LocationalSoundPacket;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Simple Voice Chat, if it is installed: whoever is in a game hears their friends as if they were
 * calling from somewhere among the trees. Only Simple Voice Chat ever loads this class.
 */
@ForgeVoicechatPlugin
public class VoicePlugin implements VoicechatPlugin {
    private static final long MOVE_EVERY = 8000; // ms: a voice stays in one place for a while

    private record Spot(Vec3 at, long until) {}

    private final Map<UUID, Spot> spots = new ConcurrentHashMap<>();
    private volatile VoicechatServerApi api;

    @Override
    public String getPluginId() {
        return HorrorMod.ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, e -> api = e.getVoicechat());
        registration.registerEvent(MicrophonePacketEvent.class, this::spoken);
        registration.registerEvent(StaticSoundPacketEvent.class, this::group);
    }

    private static boolean sameGroup(VoicechatConnection a, VoicechatConnection b) {
        Group x = a.getGroup(), y = b.getGroup();
        return x != null && y != null && x.getId().equals(y.getId());
    }

    /** A point somewhere around the player in the game, its own for every speaker. */
    private Vec3 spot(UUID speaker, Vec3 around) {
        long now = System.currentTimeMillis();
        Spot spot = spots.get(speaker);
        if (spot == null || now > spot.until || spot.at.distanceTo(around) > 34) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            double a = random.nextDouble() * Math.PI * 2, r = 12 + random.nextDouble() * 12;
            spot = new Spot(around.add(Math.cos(a) * r, 1.6, Math.sin(a) * r), now + MOVE_EVERY);
            spots.put(speaker, spot);
        }
        return spot.at;
    }

    /** Friends who are not in a group with the player: the game's other world is out of their earshot. */
    private void spoken(MicrophonePacketEvent event) {
        VoicechatServerApi server = api;
        UUID trapped = Trap.voiceListener();
        Vec3 where = Trap.voiceListenerAt();
        VoicechatConnection sender = event.getSenderConnection();
        if (server == null || trapped == null || where == null || sender == null) return;
        UUID speaker = sender.getPlayer().getUuid();
        if (speaker.equals(trapped)) return;
        VoicechatConnection listener = server.getConnectionOf(trapped);
        if (listener == null || sameGroup(sender, listener)) return;
        Vec3 at = spot(speaker, where);
        LocationalSoundPacket packet = event.getPacket().locationalSoundPacketBuilder()
                .position(server.createPosition(at.x, at.y, at.z)).distance(48.0F).build();
        server.sendLocationalSoundPacketTo(listener, packet);
    }

    /** Group talk would sound as if from inside the head; in a game it comes from the trees instead. */
    private void group(StaticSoundPacketEvent event) {
        VoicechatServerApi server = api;
        UUID trapped = Trap.voiceListener();
        Vec3 where = Trap.voiceListenerAt();
        VoicechatConnection listener = event.getReceiverConnection(), sender = event.getSenderConnection();
        if (server == null || trapped == null || where == null || listener == null || sender == null) return;
        if (!listener.getPlayer().getUuid().equals(trapped)) return;
        Vec3 at = spot(sender.getPlayer().getUuid(), where);
        LocationalSoundPacket packet = event.getPacket().locationalSoundPacketBuilder()
                .position(server.createPosition(at.x, at.y, at.z)).distance(48.0F).build();
        if (event.cancel()) server.sendLocationalSoundPacketTo(listener, packet);
    }
}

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
import de.maxhenkel.voicechat.api.audiochannel.EntityAudioChannel;
import de.maxhenkel.voicechat.api.packets.LocationalSoundPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.function.BiFunction;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Simple Voice Chat, if it is installed: whoever is in a game hears their friends as if they were
 * calling from somewhere among the trees. Only Simple Voice Chat ever loads this class.
 */
@ForgeVoicechatPlugin
public class VoicePlugin implements VoicechatPlugin, VoiceBridge.Voices {
    // phrases are kept in memory only, never written to disk
    private static final int KEEP = 60, SHORTEST = 18, LONGEST = 300; // packets of 20 ms
    private static final long PAUSE = 600;                            // ms of quiet ends a phrase

    private static final class Phrase {
        final List<byte[]> audio;
        final long start;
        volatile String text = "", prompt = "";
        long said; // when the double last used it

        Phrase(List<byte[]> audio, long start) {
            this.audio = audio;
            this.start = start;
        }
    }

    private static final class Recording {
        List<byte[]> now = new ArrayList<>();
        long last, start;
        final ArrayDeque<Phrase> phrases = new ArrayDeque<>();

        /** The phrase that has just ended, or null if it was only a noise. */
        Phrase finish() {
            Phrase done = null;
            if (now.size() >= SHORTEST) {
                done = new Phrase(now, start);
                phrases.add(done);
                while (phrases.size() > KEEP) phrases.poll();
            }
            now = new ArrayList<>();
            return done;
        }
    }

    private final Map<UUID, Recording> recordings = new ConcurrentHashMap<>();
    private final ScheduledExecutorService player = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "horrormod-voice");
        t.setDaemon(true);
        return t;
    });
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
        VoiceBridge.register(this);
        registration.registerEvent(VoicechatServerStartedEvent.class, e -> api = e.getVoicechat());
        player.scheduleWithFixedDelay(this::endPhrases, 1000, 300, TimeUnit.MILLISECONDS);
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

    private void remember(UUID speaker, byte[] opus) {
        if (VoiceBridge.OPTED_OUT.contains(speaker)) return;
        Recording r = recordings.computeIfAbsent(speaker, k -> new Recording());
        synchronized (r) {
            long now = System.currentTimeMillis();
            if (now - r.last > PAUSE) understand(speaker, r.finish());
            r.last = now;
            if (opus.length == 0) understand(speaker, r.finish()); // the key was let go
            else {
                if (r.now.isEmpty()) r.start = now;
                if (r.now.size() < LONGEST) r.now.add(opus.clone());
            }
        }
    }

    // recognition is slow work: its own thread, so that playing a phrase never stutters
    private final ExecutorService ears = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "horrormod-ears");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private void endPhrases() {
        long now = System.currentTimeMillis();
        recordings.forEach((speaker, r) -> {
            synchronized (r) {
                if (!r.now.isEmpty() && now - r.last > PAUSE) understand(speaker, r.finish());
            }
        });
    }

    private void understand(UUID speaker, Phrase phrase) {
        VoicechatServerApi server = api;
        if (phrase == null || server == null) return;
        ears.execute(() -> {
            if (Ears.ready()) {
                OpusDecoder decoder = server.createDecoder();
                List<short[]> parts = new ArrayList<>();
                int length = 0;
                for (byte[] packet : phrase.audio) {
                    short[] part = decoder.decode(packet);
                    parts.add(part);
                    length += part.length;
                }
                decoder.close();
                short[] pcm = new short[length];
                int at = 0;
                for (short[] part : parts) {
                    System.arraycopy(part, 0, pcm, at, part.length);
                    at += part.length;
                }
                phrase.text = Ears.words(pcm);
                phrase.prompt = saidBefore(speaker, phrase.start);
            }
            if (recordings.containsKey(speaker)) VoiceBridge.heard(speaker, phrase.text);
        });
    }

    /** What somebody else said in the eight seconds before this moment: the question to this answer. */
    private String saidBefore(UUID speaker, long moment) {
        String text = "";
        long closest = 8000;
        for (Map.Entry<UUID, Recording> other : recordings.entrySet()) {
            if (other.getKey().equals(speaker)) continue;
            synchronized (other.getValue()) {
                for (Phrase p : other.getValue().phrases) {
                    long gap = moment - p.start;
                    if (gap > 0 && gap < closest && !p.text.isEmpty()) {
                        closest = gap;
                        text = p.text;
                    }
                }
            }
        }
        return text;
    }

    @Override
    public boolean reply(Entity speaker, UUID owner, String heard) {
        return choose(speaker, owner, (lines, skip) -> {
            if (!heard.isEmpty()) return Speech.answer(heard, lines, skip);
            // without recognition all it can do is say something
            return lines.size() > skip.size() ? ThreadLocalRandom.current().nextInt(lines.size()) : -1;
        });
    }

    @Override
    public boolean remark(Entity speaker, UUID owner, String topic) {
        return choose(speaker, owner, (lines, skip) -> Speech.remark(topic, lines, skip));
    }

    private boolean choose(Entity speaker, UUID owner, BiFunction<List<Speech.Line>, Set<Integer>, Integer> pick) {
        VoicechatServerApi server = api;
        Recording r = recordings.get(owner);
        if (server == null || r == null) return false;
        List<byte[]> phrase;
        synchronized (r) {
            List<Phrase> all = new ArrayList<>(r.phrases);
            List<Speech.Line> lines = new ArrayList<>();
            Set<Integer> skip = new HashSet<>();
            long now = System.currentTimeMillis();
            for (Phrase p : all) {
                if (now - p.said < 90_000) skip.add(lines.size()); // never the same thing over and over
                lines.add(new Speech.Line(p.text, p.prompt));
            }
            int i = pick.apply(lines, skip);
            if (i < 0 || i >= all.size() || skip.contains(i)) return false;
            all.get(i).said = now;
            phrase = all.get(i).audio;
        }
        EntityAudioChannel channel = server.createEntityAudioChannel(UUID.randomUUID(), server.fromEntity(speaker));
        if (channel == null) return false;
        channel.setDistance(40.0F);
        AtomicInteger next = new AtomicInteger();
        AtomicReference<ScheduledFuture<?>> task = new AtomicReference<>();
        task.set(player.scheduleAtFixedRate(() -> {
            int i = next.getAndIncrement();
            if (i < phrase.size() && !VoiceBridge.OPTED_OUT.contains(owner)) {
                channel.send(phrase.get(i));
            } else {
                ScheduledFuture<?> running = task.get();
                if (running != null) running.cancel(false);
            }
        }, 0, 20, TimeUnit.MILLISECONDS));
        return true;
    }

    @Override
    public void forget(UUID owner) {
        recordings.remove(owner);
    }

    @Override
    public void forgetAll() {
        recordings.clear();
    }

    /** Friends who are not in a group with the player: the game's other world is out of their earshot. */
    private void spoken(MicrophonePacketEvent event) {
        VoicechatServerApi server = api;
        UUID trapped = Trap.voiceListener();
        Vec3 where = Trap.voiceListenerAt();
        VoicechatConnection sender = event.getSenderConnection();
        if (sender != null) remember(sender.getPlayer().getUuid(), event.getPacket().getOpusEncodedData());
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

package com.blinddweller.compat;

import com.blinddweller.BlindDweller;
import com.blinddweller.noise.Loudness;
import com.blinddweller.noise.Noise;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple Voice Chat, if it is installed: the louder a player talks, the more noise they make.
 * Nothing is recorded. Only Simple Voice Chat ever loads this class.
 */
@ForgeVoicechatPlugin
public class VoicePlugin implements VoicechatPlugin {
    private final Map<UUID, OpusDecoder> decoders = new ConcurrentHashMap<>();
    private volatile VoicechatApi api;

    @Override
    public String getPluginId() {
        return BlindDweller.ID;
    }

    @Override
    public void initialize(VoicechatApi api) {
        this.api = api;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::spoken);
        registration.registerEvent(PlayerDisconnectedEvent.class, e -> {
            OpusDecoder old = decoders.remove(e.getPlayerUuid());
            if (old != null) old.close();
        });
    }

    private void spoken(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        if (api == null || sender == null) return;
        UUID id = sender.getPlayer().getUuid();
        OpusDecoder decoder = decoders.computeIfAbsent(id, k -> api.createDecoder());
        byte[] data = event.getPacket().getOpusEncodedData();
        if (data.length == 0) { // the player stopped talking
            decoder.resetState();
            return;
        }
        int level = Loudness.of(decoder.decode(data));
        if (event.getPacket().isWhispering()) level = Math.min(level, 3);
        Noise.voice(id, level);
    }
}

package com.blinddweller.noise;

/** Turns a slice of microphone sound into a noise level. */
public final class Loudness {
    private static final double SILENT = -48, SCREAM = -18; // decibels below full volume

    public static int of(short[] samples) {
        if (samples == null || samples.length == 0) return 0;
        double sum = 0;
        for (short s : samples) sum += (double) s * s;
        double rms = Math.sqrt(sum / samples.length) / 32768.0;
        if (rms <= 0) return 0;
        double db = 20 * Math.log10(rms);
        double level = (db - SILENT) / (SCREAM - SILENT) * Noise.MAX;
        return (int) Math.max(0, Math.min(Noise.MAX, Math.round(level)));
    }
}

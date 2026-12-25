package com.horrormod.compat;

import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Speech to text on this computer (Vosk); nothing is sent anywhere. Needs a model folder in config/horrormod. */
public final class Ears {
    private static final String MODEL = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip";

    private static org.vosk.Model model;
    private static boolean broken;

    private Ears() {
    }

    private static Path home() {
        return FMLPaths.CONFIGDIR.get().resolve("horrormod");
    }

    private static Path folder() {
        if (!Files.isDirectory(home())) return null;
        try (Stream<Path> all = Files.list(home())) {
            return all.filter(p -> Files.isDirectory(p.resolve("am"))).findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    public static boolean ready() {
        return !broken && folder() != null;
    }

    /** The words in a mono 48 kHz recording; empty if they cannot be made out. */
    static synchronized String words(short[] pcm) {
        if (broken) return "";
        Thread thread = Thread.currentThread();
        ClassLoader before = thread.getContextClassLoader();
        thread.setContextClassLoader(Ears.class.getClassLoader()); // the native library is inside the mod
        try {
            if (model == null) {
                Path folder = folder();
                if (folder == null) return "";
                model = new org.vosk.Model(folder.toString());
            }
            try (org.vosk.Recognizer recognizer = new org.vosk.Recognizer(model, 48000F)) {
                recognizer.acceptWaveForm(pcm, pcm.length);
                return JsonParser.parseString(recognizer.getFinalResult()).getAsJsonObject().get("text").getAsString();
            }
        } catch (Exception | LinkageError e) {
            broken = true; // say so once and carry on without it
            com.mojang.logging.LogUtils.getLogger().warn("Speech recognition is not available", e);
            return "";
        } finally {
            thread.setContextClassLoader(before);
        }
    }

    /** Fetches the Russian model (about 45 MB). Blocks: call it off the game thread. */
    static void download() throws IOException {
        Path home = home();
        Files.createDirectories(home);
        try (InputStream in = new URL(MODEL).openStream(); ZipInputStream zip = new ZipInputStream(in)) {
            Path part = Files.createTempDirectory(home, "download");
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                Path out = part.resolve(entry.getName()).normalize();
                if (!out.startsWith(part)) throw new IOException("bad path in the archive");
                if (entry.isDirectory()) Files.createDirectories(out);
                else {
                    Files.createDirectories(out.getParent());
                    Files.copy(zip, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            try (Stream<Path> top = Files.list(part)) { // moved into place only when complete
                for (Path p : top.toList()) Files.move(p, home.resolve(p.getFileName()));
            }
            Files.delete(part);
        }
        broken = false;
    }
}

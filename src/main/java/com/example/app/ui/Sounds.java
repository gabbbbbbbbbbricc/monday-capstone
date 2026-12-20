package com.example.app.ui;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * A soft "water drop" sound for reminders. It is made right here from a few sine waves,
 * so Monday needs no sound files and no extra library.
 */
final class Sounds {

    private static final float RATE = 44100;

    private Sounds() {
    }

    /** Plays in the background; if the computer has no sound, nothing happens. */
    static void drop() {
        Thread player = new Thread(Sounds::play, "monday-sound");
        player.setDaemon(true);
        player.start();
    }

    private static void play() {
        byte[] samples = dropSamples();
        AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
        try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
            line.open(format);
            line.start();
            line.write(samples, 0, samples.length);
            line.drain();
        } catch (Exception | LinkageError e) {
            // No sound card, or it is busy: a reminder without sound is fine.
        }
    }

    /** Two quick drops: the pitch rises fast and fades, like a drop falling into water. */
    static byte[] dropSamples() {
        double seconds = 0.55;
        int count = (int) (RATE * seconds);
        byte[] bytes = new byte[count * 2];
        for (int i = 0; i < count; i++) {
            double t = i / RATE;
            double value = 0;
            double[][] drops = {{0, 1.0}, {0.18, 0.55}}; // start time, loudness
            for (double[] drop : drops) {
                double local = t - drop[0];
                if (local >= 0) {
                    double pitch = 520 + 900 * (1 - Math.exp(-local * 45));
                    value += drop[1] * Math.sin(2 * Math.PI * pitch * local) * Math.exp(-local * 16)
                            * Math.min(1, local * 400); // no click at the start
                }
            }
            short sample = (short) (value * 0.22 * Short.MAX_VALUE);
            bytes[2 * i] = (byte) sample;
            bytes[2 * i + 1] = (byte) (sample >> 8);
        }
        return bytes;
    }
}

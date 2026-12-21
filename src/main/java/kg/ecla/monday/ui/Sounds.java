package kg.ecla.monday.ui;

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

    /**
     * One soft, round "bloom": a single low note that glides up a little at the start, like a
     * bubble, and then fades slowly. Only one sine wave, so it is one note and never sharp.
     */
    static byte[] dropSamples() {
        int count = (int) (RATE * 0.6);
        byte[] bytes = new byte[count * 2];
        double phase = 0;
        for (int i = 0; i < count; i++) {
            double t = i / RATE;
            double pitch = 330 + 190 * (1 - Math.exp(-t * 30)); // from about 330 up to 520 Hz
            phase += 2 * Math.PI * pitch / RATE; // adding up the phase keeps the glide smooth
            double fadeIn = Math.min(1, t * 120); // a soft start, no click
            double value = Math.sin(phase) * fadeIn * Math.exp(-t * 7);
            short sample = (short) (value * 0.35 * Short.MAX_VALUE);
            bytes[2 * i] = (byte) sample;
            bytes[2 * i + 1] = (byte) (sample >> 8);
        }
        return bytes;
    }
}

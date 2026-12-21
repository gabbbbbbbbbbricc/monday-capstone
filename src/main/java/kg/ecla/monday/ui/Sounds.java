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
     * One drop falling into water: "plink". A real drop makes a tiny air bubble whose note
     * jumps up within a few hundredths of a second and dies away just as fast. So: a short,
     * high tone sliding from about 900 to 2600 Hz, with a quieter, higher ring after it.
     */
    static byte[] dropSamples() {
        int count = (int) (RATE * 0.32);
        byte[] bytes = new byte[count * 2];
        double phase = 0;
        double ringPhase = 0;
        for (int i = 0; i < count; i++) {
            double t = i / RATE;
            double pitch = 900 + 1700 * (1 - Math.exp(-t * 70)); // the bubble's note rises
            phase += 2 * Math.PI * pitch / RATE; // adding up the phase keeps the slide smooth
            ringPhase += 2 * Math.PI * pitch * 1.5 / RATE;
            double fadeIn = Math.min(1, t * 1500); // no click at the start
            double value = Math.sin(phase) * Math.exp(-t * 38)
                    + 0.18 * Math.sin(ringPhase) * Math.exp(-t * 60);
            short sample = (short) (value * fadeIn * 0.30 * Short.MAX_VALUE);
            bytes[2 * i] = (byte) sample;
            bytes[2 * i + 1] = (byte) (sample >> 8);
        }
        return bytes;
    }
}

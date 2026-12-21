package kg.ecla.monday.ui;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * A calm "deep bowl" sound for reminders. It is made right here from two sine waves,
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
     * A deep bowl wrapped in felt: a low, round note (G3, 196 Hz) that swells in softly, hums
     * a little and fades slowly. A low-pass filter takes away everything bright, so it is calm.
     */
    static byte[] dropSamples() {
        int count = (int) (RATE * 2.2);
        double[] wave = new double[count];
        double smoothing = 1 - Math.exp(-2 * Math.PI * 500 / RATE); // lets only sounds below ~500 Hz through
        double first = 0;
        double second = 0;
        double peak = 0;
        for (int i = 0; i < count; i++) {
            double t = i / RATE;
            double volume = t < 0.08 ? Math.sin(Math.PI / 2 * t / 0.08) : Math.exp(-(t - 0.08) * 1.6);
            double hum = 1 + 0.08 * Math.sin(2 * Math.PI * 3 * t);
            double note = Math.sin(2 * Math.PI * 196 * t)
                    + 0.25 * Math.sin(2 * Math.PI * 196 * 2.01 * t) * Math.exp(-t * 2);
            first += smoothing * (volume * hum * note - first);
            second += smoothing * (first - second); // filtered twice, for an even softer sound
            wave[i] = second;
            peak = Math.max(peak, Math.abs(second));
        }
        byte[] bytes = new byte[count * 2];
        for (int i = 0; i < count; i++) {
            double fadeOut = Math.min(1, (count - i) / (RATE * 0.15)); // no click at the end
            short sample = (short) (wave[i] / peak * fadeOut * 0.33 * Short.MAX_VALUE);
            bytes[2 * i] = (byte) sample;
            bytes[2 * i + 1] = (byte) (sample >> 8);
        }
        return bytes;
    }
}

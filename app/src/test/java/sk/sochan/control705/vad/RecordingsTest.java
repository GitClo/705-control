package sk.sochan.control705.vad;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;

import org.junit.Assume;
import org.junit.Test;

/**
 * Runs the voice detector over real recordings (16 bit mono WAV, e.g. from
 * REC) and prints a timeline: one character per 32 ms window, V = voice,
 * . = audio without voice, _ = silence. Only with VAD_WAV_DIR set.
 */
public class RecordingsTest {

    @Test
    public void report() throws Exception {
        String dir = System.getenv("VAD_WAV_DIR");
        Assume.assumeTrue("set VAD_WAV_DIR to a folder of WAV files", dir != null);
        try (SileroVad model = new SileroVad(Files.readAllBytes(Paths.get("src/main/assets/silero_vad.onnx")))) {
            File[] files = new File(dir).listFiles((d, name) -> name.endsWith(".wav"));
            Arrays.sort(files);
            for (File f : files) {
                report(f, model);
            }
        }
    }

    private static void report(File f, SileroVad model) throws Exception {
        byte[] wav = Files.readAllBytes(f.toPath());
        int rate = (wav[24] & 0xff) | (wav[25] & 0xff) << 8 | (wav[26] & 0xff) << 16;
        model.reset();
        VoiceDetector d = new VoiceDetector(rate, model);
        StringBuilder line = new StringBuilder();
        int windows = 0;
        int voice = 0;
        float maxP = 0;
        float classic = 0;
        for (int at = 44; at + 1364 <= wav.length; at += 1364) {
            VoiceDetector.Result r = d.process(Arrays.copyOfRange(wav, at, at + 1364));
            if (r == null) {
                continue;
            }
            line.append(!r.audio ? '_' : r.voice ? 'V' : '.');
            if (r.audio) {
                windows++;
                voice += r.voice ? 1 : 0;
                maxP = Math.max(maxP, r.probability);
                classic += r.classic;
            }
        }
        System.out.printf(Locale.US, "%s: %d Hz, voice %.0f %% of audio, max p %.2f, classic %.2f%n",
                f.getName(), rate, windows > 0 ? 100f * voice / windows : 0, maxP, windows > 0 ? classic / windows : 0);
        for (int i = 0; i < line.length(); i += 100) {
            System.out.println("  " + line.substring(i, Math.min(line.length(), i + 100)));
        }
    }
}

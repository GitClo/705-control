package sk.sochan.control705.civ;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Cuts the CI-V byte stream into frames. A frame may span several packets. */
public final class FrameSplitter {

    private static final int MAX_FRAME = 1024;

    private final ByteArrayOutputStream partial = new ByteArrayOutputStream();

    public List<CivFrame> feed(byte[] data) {
        List<CivFrame> frames = new ArrayList<>();
        for (byte b : data) {
            if (partial.size() == 0 && (b & 0xff) != CivFrame.PREAMBLE) {
                continue; // wait for the next frame start
            }
            partial.write(b);
            if ((b & 0xff) == CivFrame.END) {
                CivFrame f = CivFrame.parse(partial.toByteArray());
                if (f != null) {
                    frames.add(f);
                }
                partial.reset();
            } else if (partial.size() > MAX_FRAME) {
                partial.reset();
            }
        }
        return frames;
    }
}

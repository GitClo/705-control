package sk.sochan.control705.audio;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import sk.sochan.control705.log.DiagLog;

/**
 * Records the receive audio to a WAV file in Downloads/705 Control. The
 * file stays hidden (pending) until the recording ends. Disk writes run on
 * their own thread, so audio packets never wait for storage.
 */
public final class RxRecorder {

    private static final String TAG = "audio";
    private static final String FOLDER = Environment.DIRECTORY_DOWNLOADS + "/705 Control";

    private final ContentResolver resolver;
    private final ExecutorService disk = Executors.newSingleThreadExecutor();
    private volatile WavWriter writer;
    private Uri file;
    private String name;

    public RxRecorder(Context context) {
        resolver = context.getContentResolver();
    }

    public boolean isRecording() {
        return writer != null;
    }

    /** Main thread. name without extension. */
    public void start(String name, int sampleRate) throws IOException {
        if (writer != null) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, name + ".wav");
        values.put(MediaStore.Downloads.MIME_TYPE, "audio/wav");
        values.put(MediaStore.Downloads.RELATIVE_PATH, FOLDER);
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new IOException("Downloads is not available");
        }
        ParcelFileDescriptor fd = resolver.openFileDescriptor(uri, "rw");
        if (fd == null) {
            resolver.delete(uri, null, null);
            throw new IOException("Cannot open " + name);
        }
        file = uri;
        this.name = name;
        // Closing the channel closes the descriptor too
        writer = new WavWriter(new ParcelFileDescriptor.AutoCloseOutputStream(fd).getChannel(), sampleRate);
        DiagLog.i(TAG, "recording " + name);
    }

    /** From the network thread, for every audio packet. */
    public void write(final byte[] pcm) {
        final WavWriter w = writer;
        if (w == null) {
            return; // not recording, or closed
        }
        disk.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    w.write(pcm);
                } catch (IOException e) {
                    DiagLog.i(TAG, "recording failed: " + e.getMessage());
                }
            }
        });
    }

    /** Main thread. Returns the file name, or null if nothing was recording. */
    public String stop() {
        final WavWriter w = writer;
        if (w == null) {
            return null;
        }
        writer = null;
        final Uri uri = file;
        disk.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    w.close();
                } catch (IOException e) {
                    DiagLog.i(TAG, "recording failed: " + e.getMessage());
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.Downloads.IS_PENDING, 0);
                resolver.update(uri, done, null, null);
                DiagLog.i(TAG, "recorded " + w.seconds() + " s");
            }
        });
        return name + ".wav";
    }

    /** For good: finishes the file being written, then lets the disk thread go. */
    public void close() {
        stop();
        disk.shutdown();
    }
}

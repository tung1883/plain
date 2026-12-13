package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Plays real files through {@link RecorderService}. It replaces the recording list, so it
 * belongs on an emulator, never on a phone holding real recordings.
 */
@RunWith(AndroidJUnit4.class)
public class RecorderPlaybackTest {

    private static final int RATE = 8000;
    private static final int SECONDS = 2;
    private static final long TIMEOUT_MS = 20_000;

    private Context context;
    private Recording newer;
    private Recording older;

    @Before
    public void saveTwoRecordings() throws IOException {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        newer = silentRecording("Newer", 2_000);
        older = silentRecording("Older", 1_000);
        Recorder.save(context, new ArrayList<>(Arrays.asList(newer, older)));
    }

    @After
    public void stopAndDelete() {
        if (RecorderService.isActive(context)) {
            context.stopService(new Intent(context, RecorderService.class));
        }
        Recorder.fileFor(context, newer).delete();
        Recorder.fileFor(context, older).delete();
        Recorder.save(context, new ArrayList<>());
    }

    @Test
    public void finishedRecordingAdvancesThenStopsAtEndOfQueue() {
        List<String> played = new ArrayList<>();
        RecorderService.startPlayback(context, newer.id, null, newer.name, newer.format);
        waitFor("playback to start", () -> RecorderService.isActive(context));

        waitFor("playback to stop", () -> {
            String id = RecorderService.activePlayRecId();
            if (id != null && (played.isEmpty() || !played.get(played.size() - 1).equals(id))) {
                played.add(id);
            }
            return !RecorderService.isActive(context);
        });

        assertEquals(Arrays.asList(newer.id, older.id), played);
    }

    private static void waitFor(String what, BooleanSupplier done) {
        long end = SystemClock.elapsedRealtime() + TIMEOUT_MS;
        while (!done.getAsBoolean()) {
            if (SystemClock.elapsedRealtime() > end) fail("Timed out waiting for " + what);
            SystemClock.sleep(50);
        }
    }

    /** A 16-bit mono WAV of silence, registered with the given creation time (queue order). */
    private Recording silentRecording(String name, long createdAt) throws IOException {
        Recording r = Recording.create(name, "wav", RATE, SECONDS * 1000L, "");
        r.createdAt = createdAt;
        int dataBytes = RATE * SECONDS * 2;
        ByteBuffer wav = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + dataBytes);
        wav.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        wav.putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2);
        wav.putShort((short) 2).putShort((short) 16);
        wav.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(dataBytes);
        File file = Recorder.fileFor(context, r);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(wav.array());
        }
        return r;
    }
}

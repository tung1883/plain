package com.plainphone.app;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * Joins recordings into one without re-encoding: the compressed audio frames of each file are
 * copied in order into a new MP4/M4A. Only files in the same format and sample rate can be joined.
 */
final class RecorderMerge {

    private RecorderMerge() {}

    /** @return the total length in microseconds, or -1 when the files cannot be joined. */
    static long join(List<File> inputs, File out) {
        MediaMuxer muxer = null;
        try {
            muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int track = -1;
            long offset = 0;
            MediaFormat first = null;
            ByteBuffer buf = ByteBuffer.allocate(1 << 18);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            for (File f : inputs) {
                MediaExtractor ex = new MediaExtractor();
                try {
                    ex.setDataSource(f.getPath());
                    int src = -1;
                    for (int i = 0; i < ex.getTrackCount(); i++) {
                        String mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                        if (mime != null && mime.startsWith("audio/")) { src = i; break; }
                    }
                    if (src < 0) return -1;
                    MediaFormat format = ex.getTrackFormat(src);
                    if (first == null) {
                        first = format;
                        track = muxer.addTrack(format);
                        muxer.start();
                    } else if (!sameKind(first, format)) {
                        return -1;
                    }
                    ex.selectTrack(src);
                    long last = 0;
                    while (true) {
                        buf.clear();
                        int size = ex.readSampleData(buf, 0);
                        if (size < 0) break;
                        info.set(0, size, offset + ex.getSampleTime(), ex.getSampleFlags());
                        muxer.writeSampleData(track, buf, info);
                        last = ex.getSampleTime();
                        ex.advance();
                    }
                    offset += last + 23_220;   // one AAC frame of silence between the pieces
                } finally {
                    ex.release();
                }
            }
            muxer.stop();
            return offset;
        } catch (Exception e) {
            return -1;
        } finally {
            if (muxer != null) {
                try { muxer.release(); } catch (Exception ignored) { }
            }
        }
    }

    private static boolean sameKind(MediaFormat a, MediaFormat b) {
        try {
            return a.getString(MediaFormat.KEY_MIME).equals(b.getString(MediaFormat.KEY_MIME))
                    && a.getInteger(MediaFormat.KEY_SAMPLE_RATE) == b.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    && a.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == b.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        } catch (Exception e) {
            return false;
        }
    }
}

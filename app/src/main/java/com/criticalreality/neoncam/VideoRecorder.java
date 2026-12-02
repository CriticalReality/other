package com.criticalreality.neoncam;

import android.content.ContentValues;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Surface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Records the processed (filtered) frames to MP4: H.264 video fed by an input Surface that the
 * renderer draws into, plus optional AAC microphone audio, muxed together.
 *
 * Threading: start() and drainVideo() run on the GL thread, audio runs on its own thread,
 * finish() runs on a background thread after the final drainVideo(true).
 */
public class VideoRecorder {
    public interface Listener {
        void onRecordingSaved(String where);
        void onRecordingError(String msg);
    }

    private static class Pending {
        boolean audio;
        ByteBuffer data;
        MediaCodec.BufferInfo info;
    }

    private static final int SAMPLE_RATE = 44100;

    private final Context ctx;
    private final Listener listener;

    private MediaCodec video;
    private Surface inputSurface;
    private MediaMuxer muxer;
    private File outFile;
    private long startNanos;

    private final Object muxLock = new Object();
    private int videoTrack = -1;
    private int audioTrack = -1;
    private int expectedTracks = 1;
    private boolean muxStarted = false;
    private final List<Pending> pending = new ArrayList<>();

    private Thread audioThread;
    private volatile boolean audioRunning = false;
    private final MediaCodec.BufferInfo vInfo = new MediaCodec.BufferInfo();

    public VideoRecorder(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
    }

    public long getStartNanos() { return startNanos; }

    /** GL thread. Returns the Surface to render frames into. */
    public Surface start(int w, int h, boolean withAudio) throws IOException {
        File dir = ctx.getExternalCacheDir();
        if (dir == null) dir = ctx.getCacheDir();
        outFile = new File(dir, "rec_" + System.currentTimeMillis() + ".mp4");

        MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        f.setInteger(MediaFormat.KEY_BIT_RATE, Math.min(20_000_000, w * h * 10));
        f.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        video = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        try {
            video.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        } catch (RuntimeException e) {
            video.release();
            video = null;
            throw new IOException("Encoder rejected " + w + "x" + h + " (try a lower quality)");
        }
        inputSurface = video.createInputSurface();
        video.start();

        muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        expectedTracks = withAudio ? 2 : 1;
        startNanos = System.nanoTime();
        if (withAudio) {
            audioRunning = true;
            audioThread = new Thread(this::audioLoop, "rec-audio");
            audioThread.start();
        }
        return inputSurface;
    }

    /** GL thread. Pull encoded video out of the codec; with eos=true, finish the stream. */
    public void drainVideo(boolean eos) {
        if (video == null) return;
        if (eos) {
            try {
                video.signalEndOfInputStream();
            } catch (RuntimeException ignored) { }
        }
        int spins = 0;
        while (true) {
            int idx;
            try {
                idx = video.dequeueOutputBuffer(vInfo, eos ? 10_000 : 0);
            } catch (RuntimeException e) {
                break;
            }
            if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!eos || ++spins > 150) break;
            } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                addTrack(false, video.getOutputFormat());
            } else if (idx >= 0) {
                ByteBuffer b = video.getOutputBuffer(idx);
                if ((vInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) vInfo.size = 0;
                if (vInfo.size > 0 && b != null) write(false, b, vInfo);
                video.releaseOutputBuffer(idx, false);
                if ((vInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
        }
    }

    /** Background thread, after drainVideo(true). Finalizes the file and saves it to the gallery. */
    public void finish() {
        audioRunning = false;
        if (audioThread != null) {
            try {
                audioThread.join(3000);
            } catch (InterruptedException ignored) { }
        }
        try {
            if (video != null) {
                video.stop();
                video.release();
            }
        } catch (RuntimeException ignored) { }
        if (inputSurface != null) inputSurface.release();

        boolean ok;
        synchronized (muxLock) {
            ok = muxStarted && muxer != null;
            try {
                if (ok) muxer.stop();
            } catch (RuntimeException e) {
                ok = false;
            }
            try {
                if (muxer != null) muxer.release();
            } catch (RuntimeException ignored) { }
        }
        if (!ok) {
            if (outFile != null) outFile.delete();
            listener.onRecordingError("Recording too short or encoder failed");
            return;
        }
        try {
            String where = publish();
            listener.onRecordingSaved(where);
        } catch (Exception e) {
            listener.onRecordingError("Save failed: " + e.getMessage());
        } finally {
            outFile.delete();
        }
    }

    // ---------------------------------------------------------------- muxer
    private void addTrack(boolean audio, MediaFormat fmt) {
        synchronized (muxLock) {
            if (muxStarted) return;
            if (audio) {
                if (audioTrack < 0) audioTrack = muxer.addTrack(fmt);
            } else {
                if (videoTrack < 0) videoTrack = muxer.addTrack(fmt);
            }
            maybeStart();
        }
    }

    private void maybeStart() {
        if (muxStarted || videoTrack < 0) return;
        if (expectedTracks == 2 && audioTrack < 0) return;
        muxer.start();
        muxStarted = true;
        for (Pending p : pending) {
            int t = p.audio ? audioTrack : videoTrack;
            if (t >= 0) muxer.writeSampleData(t, p.data, p.info);
        }
        pending.clear();
    }

    private void write(boolean audio, ByteBuffer buf, MediaCodec.BufferInfo info) {
        buf.position(info.offset);
        buf.limit(info.offset + info.size);
        synchronized (muxLock) {
            if (!muxStarted) {
                if (pending.size() > 600) return; // safety cap
                Pending p = new Pending();
                p.audio = audio;
                p.data = ByteBuffer.allocateDirect(info.size);
                p.data.put(buf);
                p.data.flip();
                p.info = new MediaCodec.BufferInfo();
                p.info.set(0, info.size, info.presentationTimeUs, info.flags);
                pending.add(p);
                return;
            }
            int t = audio ? audioTrack : videoTrack;
            if (t >= 0) muxer.writeSampleData(t, buf, info);
        }
    }

    // ---------------------------------------------------------------- audio
    private void audioLoop() {
        AudioRecord rec = null;
        MediaCodec enc = null;
        try {
            int min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min * 4, 16384));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("mic unavailable");
            MediaFormat af = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1);
            af.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            af.setInteger(MediaFormat.KEY_BIT_RATE, 128_000);
            af.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
            enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            enc.configure(af, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            enc.start();
            rec.startRecording();

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long lastPts = -1;
            boolean eosSent = false;
            while (true) {
                if (!eosSent) {
                    int in = enc.dequeueInputBuffer(10_000);
                    if (in >= 0) {
                        ByteBuffer ib = enc.getInputBuffer(in);
                        int n = 0;
                        if (ib != null) {
                            ib.clear();
                            n = rec.read(ib, Math.min(ib.capacity(), 4096));
                            if (n < 0) n = 0;
                        }
                        long pts = (System.nanoTime() - startNanos) / 1000L - (n / 2) * 1_000_000L / SAMPLE_RATE;
                        if (pts <= lastPts) pts = lastPts + 1;
                        lastPts = pts;
                        boolean last = !audioRunning;
                        enc.queueInputBuffer(in, 0, n, pts, last ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                        if (last) eosSent = true;
                    }
                }
                int out = enc.dequeueOutputBuffer(info, 10_000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    addTrack(true, enc.getOutputFormat());
                } else if (out >= 0) {
                    ByteBuffer ob = enc.getOutputBuffer(out);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                    if (info.size > 0 && ob != null) write(true, ob, info);
                    enc.releaseOutputBuffer(out, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
        } catch (Exception e) {
            // no audio: continue as a video-only file
            synchronized (muxLock) {
                if (audioTrack < 0 && !muxStarted) {
                    expectedTracks = 1;
                    if (videoTrack >= 0) maybeStart();
                }
            }
        } finally {
            if (rec != null) {
                try { rec.stop(); } catch (RuntimeException ignored) { }
                rec.release();
            }
            if (enc != null) {
                try { enc.stop(); } catch (RuntimeException ignored) { }
                enc.release();
            }
        }
    }

    // ---------------------------------------------------------------- save
    private String publish() throws IOException {
        String name = "NeonCam_" + System.currentTimeMillis() + ".mp4";
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Video.Media.DISPLAY_NAME, name);
            cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            cv.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/NeonCam");
            cv.put(MediaStore.Video.Media.IS_PENDING, 1);
            Uri uri = ctx.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new IOException("MediaStore insert failed");
            try (OutputStream os = ctx.getContentResolver().openOutputStream(uri);
                 InputStream in = new FileInputStream(outFile)) {
                if (os == null) throw new IOException("No output stream");
                copy(in, os);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Video.Media.IS_PENDING, 0);
            ctx.getContentResolver().update(uri, done, null, null);
        } else {
            @SuppressWarnings("deprecation")
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "NeonCam");
            if (!dir.exists()) dir.mkdirs();
            File dst = new File(dir, name);
            try (OutputStream os = new FileOutputStream(dst); InputStream in = new FileInputStream(outFile)) {
                copy(in, os);
            }
            MediaScannerConnection.scanFile(ctx, new String[]{dst.getAbsolutePath()}, new String[]{"video/mp4"}, null);
        }
        return "Movies/NeonCam";
    }

    private static void copy(InputStream in, OutputStream os) throws IOException {
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
    }
}

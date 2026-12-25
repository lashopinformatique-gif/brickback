package io.github.brickback;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Plays a sound in a loop without any gap: one continuous audio stream, fed in circles.
 * (MediaPlayer.setLooping leaves an audible hole at every turn.)
 */
final class LoopPlayer extends Thread {
    private static final int MAX_SECONDS = 90;

    private final Context ctx;
    private final Uri source;
    /** Built-in loop (16-bit mono WAV, already seamless), or 0 to use the source. */
    private final int raw;
    private volatile boolean running = true;

    private short[] pcm;
    private int channels = 1, rate = 44100;

    LoopPlayer(Context ctx, Uri source, int raw) {
        super("sound-loop");
        this.ctx = ctx;
        this.source = source;
        this.raw = raw;
    }

    void finish() { running = false; }

    @Override
    public void run() {
        AudioTrack track = null;
        try {
            if (raw != 0) {
                readWav();
            } else {
                decode(source);
                pcm = LoopMath.seamless(pcm, channels, rate);
            }
            if (!running) return;
            int mask = channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
            int min = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT);
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setChannelMask(mask)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(Math.max(min * 2, rate * channels * 2 / 5))
                    .build();
            track.play();
            short[] block = new short[rate / 50 * channels]; // 20 ms
            int pos = 0;
            while (running) {
                pos = LoopMath.fill(pcm, pos, block);
                if (track.write(block, 0, block.length) < 0) return;
            }
            track.pause(); // stop now, without playing what is buffered
            track.flush();
        } catch (Exception e) {
            Log.w("BrickBack", "Loop", e);
        } finally {
            if (track != null) track.release();
        }
    }

    private void readWav() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = ctx.getResources().openRawResource(raw)) {
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        }
        byte[] wav = out.toByteArray();
        rate = (wav[24] & 0xFF) | (wav[25] & 0xFF) << 8 | (wav[26] & 0xFF) << 16;
        pcm = shorts(wav, 44);
    }

    private static short[] shorts(byte[] b, int skip) {
        short[] s = new short[(b.length - skip) / 2];
        ByteBuffer.wrap(b, skip, s.length * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
        return s;
    }

    /** Decodes an audio file (mp3, m4a, ogg, wav…) into raw samples. */
    private void decode(Uri uri) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        try {
            ex.setDataSource(ctx, uri, null);
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount() && fmt == null; i++) {
                MediaFormat f = ex.getTrackFormat(i);
                if (f.getString(MediaFormat.KEY_MIME).startsWith("audio/")) { ex.selectTrack(i); fmt = f; }
            }
            if (fmt == null) throw new IllegalArgumentException("no audio track");
            channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
            codec.configure(fmt, null, null, 0);
            codec.start();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            while (running && out.size() < (long) MAX_SECONDS * rate * channels * 2) {
                if (!inputDone) {
                    int i = codec.dequeueInputBuffer(10_000);
                    if (i >= 0) {
                        int n = ex.readSampleData(codec.getInputBuffer(i), 0);
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int o = codec.dequeueOutputBuffer(info, 10_000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat f = codec.getOutputFormat();
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            && f.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT) {
                        throw new IllegalArgumentException("unsupported sample format");
                    }
                } else if (o >= 0) {
                    byte[] b = new byte[info.size];
                    ByteBuffer bb = codec.getOutputBuffer(o);
                    bb.position(info.offset);
                    bb.get(b);
                    out.write(b, 0, b.length);
                    codec.releaseOutputBuffer(o, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
            if (channels > 2) throw new IllegalArgumentException("more than 2 channels");
            pcm = shorts(out.toByteArray(), 0);
            if (running && pcm.length < rate * channels / 10) throw new IllegalArgumentException("too short");
        } finally {
            if (codec != null) codec.release();
            ex.release();
        }
    }
}

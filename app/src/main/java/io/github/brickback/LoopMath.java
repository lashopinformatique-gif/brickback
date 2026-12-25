package io.github.brickback;

/** Maths on audio samples. */
final class LoopMath {
    /**
     * Prepares any sound for a seamless loop: removes the silence at both ends, then fades the
     * end into the beginning.
     */
    static short[] seamless(short[] in, int channels, int rate) {
        int frames = in.length / channels, first = 0, last = frames - 1;
        while (first < last && quiet(in, first, channels)) first++;
        while (last > first && quiet(in, last, channels)) last--;
        int len = last - first + 1;
        int fade = Math.min(rate * 15 / 100, len / 4);
        int outLen = len - fade;
        if (outLen < rate / 10) return in; // too short or silent: left as is
        short[] out = new short[outLen * channels];
        System.arraycopy(in, first * channels, out, 0, out.length);
        for (int f = 0; f < fade; f++) {
            double a = (f + 0.5) / fade * Math.PI / 2;
            double up = Math.sin(a), down = Math.cos(a);
            for (int c = 0; c < channels; c++) {
                double v = in[(first + f) * channels + c] * up + in[(first + outLen + f) * channels + c] * down;
                out[f * channels + c] = (short) Math.max(-32768, Math.min(32767, Math.round(v)));
            }
        }
        return out;
    }

    private static boolean quiet(short[] s, int frame, int channels) {
        for (int c = 0; c < channels; c++) if (Math.abs(s[frame * channels + c]) > 200) return false;
        return true;
    }

    /** Copies the next block, going round in circles; returns the new position. */
    static int fill(short[] pcm, int pos, short[] block) {
        int done = 0;
        while (done < block.length) {
            int n = Math.min(block.length - done, pcm.length - pos);
            System.arraycopy(pcm, pos, block, done, n);
            done += n;
            pos += n;
            if (pos == pcm.length) pos = 0;
        }
        return pos;
    }
}

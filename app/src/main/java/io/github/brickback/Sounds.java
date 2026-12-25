package io.github.brickback;

import android.content.Context;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;
import io.github.brickback.core.Engine;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Built-in sounds, plus the audio files added by the user ("file:name"). */
final class Sounds implements Engine.Speaker {
    static final String[] BUILT_IN = {"whistle", "train", "departure", "brakes", "bell", "horn", "engine", "siren"};
    private static final int[] RAW = {R.raw.snd_whistle, R.raw.snd_train, R.raw.snd_departure, R.raw.snd_brakes,
            R.raw.snd_bell, R.raw.snd_horn, R.raw.snd_engine, R.raw.snd_siren};
    private static final int[] NAMES = {R.string.snd_whistle, R.string.snd_train, R.string.snd_departure,
            R.string.snd_brakes, R.string.snd_bell, R.string.snd_horn, R.string.snd_engine, R.string.snd_siren};
    private static final String FILE = "file:";
    private static final long MAX_FILE = 30_000_000;

    private final Context ctx;
    private final File dir;
    private final Map<String, MediaPlayer> players = new HashMap<>();
    private final Map<String, LoopPlayer> loops = new HashMap<>();

    Sounds(Context ctx) {
        this.ctx = ctx;
        dir = new File(ctx.getFilesDir(), "sounds");
        if (!dir.exists() && !dir.mkdirs()) Log.w("BrickBack", "Cannot create " + dir);
    }

    List<String> all() {
        List<String> out = new ArrayList<>(Arrays.asList(BUILT_IN));
        String[] files = dir.list();
        if (files != null) {
            Arrays.sort(files);
            for (String f : files) if (!f.endsWith(".tmp")) out.add(FILE + f);
        }
        return out;
    }

    static String name(Context screen, String id) {
        int i = Arrays.asList(BUILT_IN).indexOf(id);
        return i >= 0 ? screen.getString(NAMES[i]) : id.substring(id.indexOf(':') + 1);
    }

    private Uri uri(String id) {
        if (id.startsWith(FILE)) {
            File f = new File(dir, new File(id.substring(FILE.length())).getName());
            if (f.isFile()) return Uri.fromFile(f);
        }
        int i = Math.max(0, Arrays.asList(BUILT_IN).indexOf(id)); // missing file: whistle
        return Uri.parse("android.resource://" + ctx.getPackageName() + "/" + RAW[i]);
    }

    private static int builtInLoop(String id) {
        int i = Arrays.asList(BUILT_IN).indexOf(id);
        return i == 1 || i == 6 || i == 7 ? RAW[i] : 0; // train, engine, siren
    }

    /** Copies the file into the app, so the sound survives if the original is moved. Returns its id. */
    String add(Uri source) throws IOException {
        String name = null;
        try (Cursor c = ctx.getContentResolver().query(source, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        }
        if (name == null) name = "sound";
        name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        File tmp = new File(dir, "import.tmp");
        try (InputStream in = ctx.getContentResolver().openInputStream(source); FileOutputStream out = new FileOutputStream(tmp)) {
            if (in == null) throw new IOException("empty");
            byte[] buf = new byte[65536];
            long total = 0;
            for (int n; (n = in.read(buf)) > 0; ) {
                total += n;
                if (total > MAX_FILE) throw new IOException("too large");
                out.write(buf, 0, n);
            }
        }
        if (!tmp.renameTo(new File(dir, name))) throw new IOException("rename");
        return FILE + name;
    }

    @Override
    public void play(final String key, String sound, boolean loop) {
        stop(key);
        if (loop) {
            LoopPlayer l = new LoopPlayer(ctx, uri(sound), builtInLoop(sound));
            loops.put(key, l);
            l.start();
            return;
        }
        MediaPlayer p = MediaPlayer.create(ctx, uri(sound));
        if (p == null) return;
        players.put(key, p);
        p.setOnCompletionListener(done -> { if (players.get(key) == done) stop(key); });
        p.start();
    }

    @Override
    public void stop(String key) {
        MediaPlayer p = players.remove(key);
        if (p != null) p.release();
        LoopPlayer l = loops.remove(key);
        if (l != null) l.finish();
    }

    void stopAll() {
        for (String k : new ArrayList<>(players.keySet())) stop(k);
        for (String k : new ArrayList<>(loops.keySet())) stop(k);
    }
}

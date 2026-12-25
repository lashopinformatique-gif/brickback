package io.github.brickback;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import io.github.brickback.core.Profile;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Everything the app remembers. It all stays on the device. */
final class Store {
    private static final String TAG = "BrickBack";
    final SharedPreferences prefs;
    private final File dir;

    Store(Context ctx) {
        prefs = ctx.getSharedPreferences("brickback", Context.MODE_PRIVATE);
        dir = new File(ctx.getFilesDir(), "profiles");
        if (!dir.exists() && !dir.mkdirs()) Log.w(TAG, "Cannot create " + dir);
    }

    // ---- SBricks ----

    Map<String, Brick> loadBricks() {
        Map<String, Brick> out = new LinkedHashMap<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("bricks", "[]"));
            for (int i = 0; i < a.length(); i++) {
                Brick b = Brick.fromJson(a.getJSONObject(i));
                out.put(b.address, b);
            }
        } catch (JSONException e) {
            Log.w(TAG, "bricks", e);
        }
        return out;
    }

    void saveBricks(Iterable<Brick> bricks) {
        try {
            JSONArray a = new JSONArray();
            for (Brick b : bricks) a.put(b.toJson());
            prefs.edit().putString("bricks", a.toString()).apply();
        } catch (JSONException e) {
            Log.w(TAG, "bricks", e);
        }
    }

    // ---- profiles ----

    List<Profile> loadProfiles() {
        List<Profile> out = new ArrayList<>();
        File[] files = dir.listFiles((d, n) -> n.endsWith(".json"));
        if (files != null) {
            for (File f : files) {
                try (InputStream in = new FileInputStream(f)) {
                    out.add(Profile.fromJson(new JSONObject(readText(in))));
                } catch (IOException | JSONException | IllegalArgumentException e) {
                    Log.w(TAG, "Unreadable profile " + f, e);
                }
            }
        }
        Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    Profile loadProfile(String id) {
        for (Profile p : loadProfiles()) if (p.id.equals(id)) return p;
        return null;
    }

    /** Writes to a temporary file first, so a crash never leaves a half-written profile. */
    boolean save(Profile p) {
        File tmp = new File(dir, p.id + ".tmp"), dst = new File(dir, p.id + ".json");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(p.toJson(true).toString(2).getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (IOException | JSONException e) {
            Log.w(TAG, "save", e);
            return false;
        }
        return tmp.renameTo(dst);
    }

    void delete(Profile p) {
        if (!new File(dir, p.id + ".json").delete()) Log.w(TAG, "Cannot delete " + p.id);
    }

    static String readText(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) {
            out.write(buf, 0, n);
            if (out.size() > 4_000_000) throw new IOException("File too large");
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}

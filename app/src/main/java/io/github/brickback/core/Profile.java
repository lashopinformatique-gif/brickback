package io.github.brickback.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A model and its control board.
 *
 * Outputs refer to "slots" (first SBrick, second SBrick…) rather than to a Bluetooth address, so a
 * profile can be shared: whoever receives it only picks which of their own SBricks fills each slot.
 */
public final class Profile {
    public static final int FORMAT = 1;
    public static final int MAX_SLOTS = 6;

    public String id = newId();
    public String name = "";
    public boolean portrait;
    /** Bluetooth address filling each slot; empty when not chosen yet. */
    public final List<String> bricks = new ArrayList<>();
    public final List<Control> controls = new ArrayList<>();
    public final List<Sequence> sequences = new ArrayList<>();

    public Profile() { bricks.add(""); }

    public static String newId() { return UUID.randomUUID().toString().substring(0, 8); }

    public int cols() { return portrait ? 12 : 24; }
    public int rows() { return portrait ? 20 : 12; }

    public Sequence sequence(String id) {
        for (Sequence s : sequences) if (s.id.equals(id)) return s;
        return null;
    }

    /** Puts a control in the first free spot, shrinking it if needed. Returns false when the board is full. */
    public boolean place(Control c) {
        int w0 = Math.min(c.w, cols()), h0 = Math.min(c.h, rows());
        for (int shrink = 0; shrink < 8; shrink++) {
            c.w = Math.max(3, w0 - shrink);
            c.h = Math.max(2, h0 - shrink);
            for (c.y = 0; c.y + c.h <= rows(); c.y++) {
                for (c.x = 0; c.x + c.w <= cols(); c.x++) if (free(c)) return true;
            }
        }
        return false;
    }

    public boolean free(Control c) {
        if (c.x < 0 || c.y < 0 || c.x + c.w > cols() || c.y + c.h > rows()) return false;
        for (Control o : controls) if (c.overlaps(o)) return false;
        return true;
    }

    /** @param withBricks false when the profile is meant for someone else. */
    public JSONObject toJson(boolean withBricks) throws JSONException {
        JSONArray b = new JSONArray(), c = new JSONArray(), s = new JSONArray();
        for (String a : bricks) b.put(withBricks ? a : "");
        for (Control x : controls) c.put(x.toJson());
        for (Sequence x : sequences) s.put(x.toJson());
        return new JSONObject().put("brickback", FORMAT).put("id", id).put("name", name)
                .put("portrait", portrait).put("bricks", b).put("controls", c).put("sequences", s);
    }

    public static Profile fromJson(JSONObject o) throws JSONException {
        int format = o.getInt("brickback");
        if (format < 1 || format > FORMAT) throw new JSONException("Unsupported format " + format);
        Profile p = new Profile();
        // The id becomes a file name: never trust the one found in a shared file.
        String id = o.optString("id");
        if (id.matches("[0-9a-f]{8}")) p.id = id;
        p.name = o.optString("name");
        p.portrait = o.optBoolean("portrait");
        JSONArray b = o.optJSONArray("bricks");
        p.bricks.clear();
        for (int i = 0; b != null && i < Math.min(b.length(), MAX_SLOTS); i++) p.bricks.add(b.optString(i));
        if (p.bricks.isEmpty()) p.bricks.add("");
        JSONArray c = o.optJSONArray("controls");
        for (int i = 0; c != null && i < c.length(); i++) {
            Control k = Control.fromJson(c.getJSONObject(i));
            k.w = Math.min(k.w, p.cols());
            k.h = Math.min(k.h, p.rows());
            k.x = Math.min(k.x, p.cols() - k.w);
            k.y = Math.min(k.y, p.rows() - k.h);
            p.controls.add(k);
        }
        JSONArray s = o.optJSONArray("sequences");
        for (int i = 0; s != null && i < s.length(); i++) p.sequences.add(Sequence.fromJson(s.getJSONObject(i)));
        return p;
    }
}
